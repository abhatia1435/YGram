package org.telegram.ui.ygram;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.ygram.ChatArchive;
import org.telegram.messenger.ygram.ProfileIds;
import org.telegram.messenger.ygram.YGramOption;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.messenger.ygram.SafetyPolicy;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SlideChooseView;

import java.io.*;
import java.lang.ref.WeakReference;
import java.text.DateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Per-chat export with Telegram Android's native history and file loaders.
 * Flow inspired by Fahad Ali Javed's XGram and Telegram Desktop. */
public final class ChatExport {
    static final AtomicReference<ChatExport> active = new AtomicReference<>();
    final String token = java.util.UUID.randomUUID().toString();
    private Uri destination;
    private boolean custom;
    private volatile String status;
    private ExportService service;
    private static final int[] LIMITS = {8, 32, 100, 500};
    private final WeakReference<ChatActivity> screen;
    private final int account;
    private final BatchGuard guard;
    private long mediaBytes;
    private int historyPages;
    private boolean budgetExceeded;

    private void checkBudget(long bytes) throws IOException {
        if (historyPages > SafetyPolicy.HISTORY_PAGES || !SafetyPolicy.canAddMedia(mediaBytes, bytes)) {
            budgetExceeded = true;
            throw new IOException();
        }
    }
    private final long owner, dialog;
    private final String title, type;
    private final long id;
    private final TLRPC.InputPeer peer;
    private final MessagesController controller;
    private final FileLoader loader;
    private final Context app = ApplicationLoader.applicationContext;
    private int topic;
    private boolean onlyTopic, photos = true, videos, files, audio = true, fetch;
    private int limit = 1;
    private long start, end;
    private int written, attachments, skipped, excluded, unsupported, tooLarge, unavailable;

    private String summary() {
        String text = app.getString(R.string.YGramProgress, written, attachments, skipped);
        if (budgetExceeded) text += "\n" + app.getString(R.string.YGramBudget);
        if (skipped > 0) text += "\n" + app.getString(R.string.YGramSkipReasons, excluded, unsupported, tooLarge, unavailable);
        return text;
    }
    private volatile boolean cancelled, finished;
    private volatile Thread worker;
    private AlertDialog progress;
    private boolean choosing;
    private org.telegram.messenger.ygram.ExportFilter filter;

    private android.widget.EditText input(LinearLayout list, int hint) {
        android.widget.EditText field = new org.telegram.ui.Components.EditTextBoldCursor(list.getContext());
        field.setHint(app.getString(hint));
        field.setTextSize(15);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray));
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(256)});
        field.setMaxLines(3);
        list.addView(field, LayoutHelper.createLinear(-1, -2, 20, 4, 20, 4));
        return field;
    }

    public static boolean allowed(ChatActivity chat) {
        return YGramOption.available() && MessageTools.localTools(chat) && chat.getCurrentEncryptedChat() == null
                && !DialogObject.isEncryptedDialog(chat.getDialogId()) && chat.getDialogId() != UserObject.VERIFY
                && chat.getDialogId() != 0 && !chat.isPeerNoForwards()
                && !chat.getMessagesController().isPeerNoForwards(chat.getDialogId());
    }

    public ChatExport(ChatActivity chat, int topicId) {
        screen = new WeakReference<>(chat);
        account = chat.getCurrentAccount();
        guard = new BatchGuard(account);
        owner = chat.getUserConfig().getClientUserId();
        dialog = chat.getDialogId();
        controller = chat.getMessagesController();
        loader = FileLoader.getInstance(account);
        peer = controller.getInputPeer(dialog);
        topic = topicId;
        onlyTopic = topic > 0;
        long[] range = org.telegram.messenger.ygram.ExportDefaults.week(Calendar.getInstance());
        start = range[0];
        end = range[1];
        TLRPC.Chat group = chat.getCurrentChat();
        boolean channel = ChatObject.isChannel(group);
        type = dialog == owner ? "saved_messages" : dialog > 0 ? "personal_chat" :
                channel && !group.megagroup ? "channel" : channel ? "supergroup" : "group";
        title = group != null ? group.title : chat.getCurrentUser() != null ? UserObject.getUserName(chat.getCurrentUser()) : "Chat";
        id = ProfileIds.number(dialog > 0 ? dialog : 0, -dialog, channel);
    }

    private interface Toggle { void set(boolean value); }

    private void option(LinearLayout list, int label, boolean initial, Toggle update) {
        TextCheckCell cell = new TextCheckCell(list.getContext());
        cell.setTextAndCheck(app.getString(label), initial, true);
        cell.setOnClickListener(v -> {
            boolean value = !cell.isChecked();
            cell.setChecked(value);
            update.set(value);
        });
        list.addView(cell, LayoutHelper.createLinear(-1, -2));
    }

    private void date(LinearLayout list, boolean from) {
        TextSettingsCell row = new TextSettingsCell(list.getContext());
        String label = app.getString(from ? R.string.YGramFrom : R.string.YGramUntil);
        row.setTextAndValue(label, DateFormat.getDateInstance().format(new java.util.Date(
                from ? start * 1000L : end * 1000L - 1)), true);
        row.setOnClickListener(v -> {
            Calendar day = Calendar.getInstance();
            long current = from ? start : end;
            if (current != 0) day.setTimeInMillis(current * 1000L - (from ? 0 : 1));
            DatePickerDialog picker = new DatePickerDialog(v.getContext(), (p, year, month, date) -> {
                day.clear();
                day.set(year, month, date);
                row.setTextAndValue(label, DateFormat.getDateInstance().format(day.getTime()), true);
                if (from) start = day.getTimeInMillis() / 1000;
                else {
                    day.add(Calendar.DATE, 1);
                    end = day.getTimeInMillis() / 1000;
                }
            }, day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        });
        list.addView(row, LayoutHelper.createLinear(-1, -2));
    }

    public void show(int requestCode) {
        ChatActivity chat = screen.get();
        if (chat == null || !allowed(chat) || chat.getParentActivity() == null) return;
        if (active.get() != null) {
            ExportService.showProgress(chat.getParentActivity());
            return;
        }
        Context context = chat.getParentActivity();
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);
        if (topic > 0) option(list, R.string.YGramTopicOnly, true, on -> onlyTopic = on);
        date(list, true);
        date(list, false);
        option(list, R.string.YGramPhotos, photos, on -> photos = on);
        option(list, R.string.YGramVideos, videos, on -> videos = on);
        option(list, R.string.YGramAudio, audio, on -> audio = on);
        option(list, R.string.YGramFiles, files, on -> files = on);
        option(list, R.string.YGramFetch, fetch, on -> fetch = on);
        custom = android.os.Build.VERSION.SDK_INT < 29;
        if (!custom) option(list, R.string.YGramCustomPath, false, on -> custom = on);
        LinearLayout advanced = new LinearLayout(context);
        advanced.setOrientation(LinearLayout.VERTICAL);
        android.widget.EditText senders = input(advanced, R.string.YGramExportSenders);
        android.widget.EditText contains = input(advanced, R.string.YGramExportMatch);
        advanced.setVisibility(View.GONE);
        option(list, R.string.YGramAdvanced, false, enabled -> {
            if (!enabled) {
                AndroidUtilities.hideKeyboard(advanced);
                advanced.clearFocus();
            }
            advanced.setVisibility(enabled ? View.VISIBLE : View.GONE);
        });
        list.addView(advanced, LayoutHelper.createLinear(-1, -2));
        TextView hint = new TextView(context);
        int pad = AndroidUtilities.dp(20);
        hint.setTextColor(Theme.getColor(Theme.key_dialogTextGray, chat.getResourceProvider()));
        hint.setPadding(pad, pad / 2, pad, 0);
        hint.setText(app.getString(R.string.YGramExportHint));
        list.addView(hint, LayoutHelper.createLinear(-1, -2));
        TextView size = new TextView(context);
        size.setTextColor(Theme.getColor(Theme.key_dialogTextGray, chat.getResourceProvider()));
        size.setPadding(pad, pad / 2, pad, 0);
        size.setText(app.getString(R.string.YGramMaxFileSize));
        list.addView(size, LayoutHelper.createLinear(-1, -2));
        SlideChooseView slider = new SlideChooseView(context, chat.getResourceProvider());
        slider.setOptions(limit, "8 MB", "32 MB", "100 MB", "500 MB");
        slider.setCallback(i -> limit = i);
        list.addView(slider, LayoutHelper.createLinear(-1, 72));
        chat.showDialog(new AlertDialog.Builder(context, chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                .setTitle(app.getString(R.string.YGramExportChat)).setView(scroll)
                .setNegativeButton(app.getString(R.string.Cancel), null)
                .setPositiveButton(app.getString(R.string.Next), (d, which) -> {
                    try {
                        boolean useFilters = advanced.getVisibility() == View.VISIBLE;
                        filter = new org.telegram.messenger.ygram.ExportFilter(useFilters ? senders.getText().toString() : "",
                                useFilters ? contains.getText().toString() : "");
                    } catch (IllegalArgumentException invalid) {
                        BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.YGramExportInvalid)).show();
                        return;
                    }
                    if (end != 0 && start >= end) {
                        BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.YGramInvalidDates)).show();
                        return;
                    }
                    if (!custom) {
                        choosing = true;
                        destination(null);
                        return;
                    }
                    Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/zip").putExtra(Intent.EXTRA_TITLE, fileName());
                    try {
                        choosing = true;
                        chat.startActivityForResult(create, requestCode);
                    } catch (RuntimeException noPicker) {
                        choosing = false;
                        BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.ErrorOccurred)).show();
                    }
                }).create());
    }

    private String fileName() {
        return org.telegram.messenger.ygram.ExportDefaults.name(title, Calendar.getInstance());
    }

    public void destination(Uri uri) {
        ChatActivity chat = screen.get();
        if (!choosing || chat == null) return;
        choosing = false;
        if (custom && (uri == null || !"content".equals(uri.getScheme())
                || (ApplicationLoader.getApplicationId() + ".provider").equals(uri.getAuthority()))) return;
        destination = uri;
        if (!allowed(chat) || cancelled || chat.getParentActivity() == null || !active.compareAndSet(null, this)) {
            org.telegram.messenger.Utilities.globalQueue.postRunnable(this::deletePartial);
            BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.YGramUnavailable)).show();
            return;
        }
        if (!guard.begin(1)) {
            active.compareAndSet(this, null);
            org.telegram.messenger.Utilities.globalQueue.postRunnable(this::deletePartial);
            return;
        }
        status = app.getString(R.string.YGramPreparing);
        Intent startService = new Intent(app, ExportService.class).putExtra("token", token);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) app.startForegroundService(startService);
            else app.startService(startService);
        } catch (RuntimeException denied) {
            failedStart();
            return;
        }
        progress = new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                .setTitle(app.getString(R.string.YGramExportChat)).setMessage(status)
                .setPositiveButton(app.getString(R.string.YGramExportBackground), null)
                .setNegativeButton(app.getString(R.string.Cancel), (d, i) -> cancel()).create();
        if (chat.showDialog(progress, d -> progress = null) == null) progress = null;
    }

    void failedStart() {
        guard.end();
        active.compareAndSet(this, null);
        finished = true;
        org.telegram.messenger.Utilities.globalQueue.postRunnable(this::deletePartial);
        if (progress != null) progress.dismiss();
        ChatActivity chat = screen.get();
        if (chat != null && !chat.isPaused()) BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.YGramFailed)).show();
    }

    void begin(ExportService owner) {
        if (worker != null || finished) return;
        service = owner;
        worker = new Thread(this::run, "YGramChatExport");
        worker.start();
    }

    String status() { return status; }

    private void deletePartial() {
        if (destination == null) return;
        try {
            if (custom && android.provider.DocumentsContract.isDocumentUri(app, destination)
                    && android.provider.DocumentsContract.deleteDocument(app.getContentResolver(), destination)) return;
        } catch (Exception ignored) {}
        try {
            app.getContentResolver().delete(destination, null, null);
        } catch (Exception ignored) {}
    }

    @android.annotation.TargetApi(29)
    private Uri createDownload() throws IOException {
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName());
        values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/zip");
        values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/YGram");
        values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1);
        Uri file = app.getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (file == null) throw new IOException();
        return file;
    }

    public void cancel() {
        if (finished) return;
        cancelled = true;
        Thread running = worker;
        if (running != null) running.interrupt();
    }

    private void check() throws IOException {
        if (cancelled || Thread.currentThread().isInterrupted() || account != UserConfig.selectedAccount
                || owner == 0 || UserConfig.getInstance(account).getClientUserId() != owner
                || controller.isPeerNoForwards(dialog)) throw new InterruptedIOException();
    }

    private void update() {
        status = app.getString(R.string.YGramProgress, written, attachments, skipped);
        AndroidUtilities.runOnUIThread(() -> {
            if (finished) return;
            if (progress != null && progress.isShowing()) progress.setMessage(status);
            if (service != null) service.update(this);
        });
    }

    private void run() {
        File dir = new File(app.getCacheDir(), "ygram-export-" + java.util.UUID.randomUUID());
        File archive = new File(dir, "chat.zip");
        boolean success = false;
        try {
            check();
            if (!dir.mkdir()) throw new IOException();
            try (OutputStream output = new FileOutputStream(archive);
                 ChatArchive writer = new ChatArchive(dir, output, title == null ? "Chat" : title, id, type)) {
                export(writer);
                check();
                writer.finish();
            }
            check();
            update();
            if (!custom) destination = createDownload();
            try (InputStream input = new FileInputStream(archive);
                 OutputStream out = app.getContentResolver().openOutputStream(destination, "wt")) {
                if (out == null) throw new IOException();
                byte[] bytes = new byte[65536];
                int n;
                while ((n = input.read(bytes)) != -1) {
                    check();
                    out.write(bytes, 0, n);
                }
            }
            check();
            if (!custom && android.os.Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues published = new android.content.ContentValues();
                published.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
                if (app.getContentResolver().update(destination, published, null, null) != 1) throw new IOException();
            }
            success = true;
        } catch (Exception ignored) {
            // Never put chat content, filenames or provider URIs in logs.
        } finally {
            finished = true;
            worker = null;
            Thread.interrupted();
            archive.delete();
            new File(dir, "messages.html").delete();
            new File(dir, "result.json").delete();
            dir.delete();
            if (!success) deletePartial();
            if (budgetExceeded) status += "\n" + app.getString(R.string.YGramBudget);
            boolean complete = success;
            AndroidUtilities.runOnUIThread(() -> {
                guard.end();
                active.compareAndSet(this, null);
                if (service != null) service.complete(this, complete, cancelled);
                service = null;
                if (progress != null && progress.isShowing()) progress.dismiss();
                progress = null;
                ChatActivity chat = screen.get();
                if (chat == null || chat.isPaused() || chat.getParentActivity() == null || cancelled || account != UserConfig.selectedAccount) return;
                chat.showDialog(new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                        .setTitle(app.getString(complete ? R.string.YGramFinished : R.string.YGramFailed))
                        .setMessage(summary())
                        .setPositiveButton(app.getString(R.string.Close), null).create());
            });
        }
    }

    private TLRPC.messages_Messages history(int offset) throws Exception {
        historyPages++;
        checkBudget(0);
        if (!guard.ready()) throw new InterruptedIOException();
        int before = offset == 0 && end > 0 && end < Integer.MAX_VALUE ? (int) end : 0;
        TLObject request;
        if (onlyTopic) {
            TLRPC.TL_messages_getReplies req = new TLRPC.TL_messages_getReplies();
            req.peer = peer;
            req.msg_id = topic;
            req.offset_id = offset;
            req.offset_date = before;
            req.limit = 100;
            request = req;
        } else {
            TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
            req.peer = peer;
            req.offset_id = offset;
            req.offset_date = before;
            req.limit = 100;
            request = req;
        }
        AtomicReference<TLRPC.messages_Messages> page = new AtomicReference<>();
        CountDownLatch ready = new CountDownLatch(1);
        ConnectionsManager network = ConnectionsManager.getInstance(account);
        network.resumeNetworkMaybe();
        int token = network.sendRequest(request, (response, error) -> {
            guard.error(error);
            if (error == null && response instanceof TLRPC.messages_Messages) {
                page.set((TLRPC.messages_Messages) response);
            }
            ready.countDown();
        });
        try {
            if (!ready.await(60, TimeUnit.SECONDS) || page.get() == null) throw new IOException();
            return page.get();
        } finally {
            if (ready.getCount() != 0) network.cancelRequest(token, true);
        }
    }

    private void export(ChatArchive writer) throws Exception {
        int offset = 0;
        while (true) {
            check();
            TLRPC.messages_Messages page = history(offset);
            for (TLRPC.Chat c : page.chats) if (-c.id == dialog && c.noforwards) throw new IOException();
            if (page.messages.isEmpty()) return;
            HashMap<Long, String> names = new HashMap<>();
            HashMap<Long, String> usernames = new HashMap<>();
            for (TLRPC.User u : page.users) usernames.put(u.id, u.username);
            for (TLRPC.Chat c : page.chats) usernames.put(-c.id, c.username);
            for (TLRPC.User u : page.users) names.put(u.id, UserObject.getUserName(u));
            for (TLRPC.Chat c : page.chats) names.put(-c.id, c.title);
            java.util.Collections.sort(page.messages, (a, b) -> Integer.compare(b.id, a.id));
            int previous = offset;
            for (TLRPC.Message m : page.messages) {
                check();
                if (m.id <= 0 || offset != 0 && m.id >= offset) continue;
                offset = m.id;
                if (m.date > 0 && m.date < start) return;
                if (end != 0 && m.date >= end) continue;
                if (!MessageTools.canKeep(m)) {
                    excluded++;
                    skipped++;
                    continue;
                }
                long from = m.from_id == null ? (m.out ? owner : dialog) : DialogObject.getPeerDialogId(m.from_id);
                if (!filter.accepts(from, usernames.get(from), m.message)) continue;
                String sender = names.get(from);
                if (TextUtils.isEmpty(sender)) sender = Long.toString(from);
                if (!TextUtils.isEmpty(m.post_author)) sender += " · " + m.post_author;
                String text = m.message == null ? "" : m.message;
                if (m.action != null && text.isEmpty()) text = "[Service message]";
                TLRPC.MessageMedia media = MessageObject.getMedia(m);
                String kind = "", file = null, name = "";
                if (media instanceof TLRPC.TL_messageMediaPhoto && media.photo != null) {
                    kind = "photo";
                    if (photos) {
                        TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(media.photo.sizes,
                                Integer.MAX_VALUE, false, null, true);
                        file = attachment(writer, m, null, size, "jpg");
                    }
                } else if (media instanceof TLRPC.TL_messageMediaDocument && media.document != null) {
                    TLRPC.Document doc = media.document;
                    boolean voice = MessageObject.isVoiceDocument(doc);
                    boolean sound = voice || MessageObject.isMusicDocument(doc);
                    boolean video = MessageObject.isVideoDocument(doc);
                    kind = voice ? "voice" : sound ? "audio" : video ? "video" : "file";
                    if (sound ? audio : video ? videos : files) {
                        String original = FileLoader.getDocumentFileName(doc);
                        if (original != null) name = original;
                        String ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(doc.mime_type);
                        if (ext == null || !ext.matches("jpg|jpeg|png|gif|webp|mp4|m4a|mp3|ogg|oga|opus|webm|wav|flac|mkv|pdf|txt|zip")) {
                            ext = "bin";
                        }
                        file = attachment(writer, m, doc, null, ext);
                    }
                } else if (media instanceof TLRPC.TL_messageMediaPoll && ((TLRPC.TL_messageMediaPoll) media).poll != null) {
                    TLRPC.Poll poll = ((TLRPC.TL_messageMediaPoll) media).poll;
                    StringBuilder body = new StringBuilder(poll.question.text);
                    for (TLRPC.PollAnswer answer : poll.answers) body.append("\n• ").append(answer.text.text);
                    text = body.toString();
                } else if (media instanceof TLRPC.TL_messageMediaContact) {
                    text = (media.first_name + " " + media.last_name).trim() + "\n" + media.phone_number;
                } else if (media instanceof TLRPC.TL_messageMediaDice) {
                    TLRPC.TL_messageMediaDice dice = (TLRPC.TL_messageMediaDice) media;
                    text = dice.emoticon + " " + dice.value;
                } else if (media != null && !(media instanceof TLRPC.TL_messageMediaEmpty)
                        && !(media instanceof TLRPC.TL_messageMediaWebPage)) {
                    kind = "other";
                    unsupported++;
                    skipped++;
                }
                writer.message(m.id, m.date, sender, Long.toString(from), text, kind, file, name,
                        m.reply_to == null ? 0 : m.reply_to.reply_to_msg_id, m.edit_date);
                written++;
            }
            update();
            if (offset == previous) return;
            Thread.sleep(300);
        }
    }

    private File local(TLRPC.Message m, TLRPC.PhotoSize size) {
        if (size != null) {
            File photo = loader.getPathToAttach(size, "jpg", false, true);
            if (!photo.isFile()) photo = loader.getPathToAttach(size, "jpg", true, true);
            return photo.isFile() && photo.length() > 0 ? photo : null;
        }
        File path = loader.getPathToMessage(m, false, true);
        if (path.isFile() && path.length() > 0) return path;
        path = loader.getPathToMessage(m, true, true);
        return path.isFile() && path.length() > 0 ? path : null;
    }

    private String attachment(ChatArchive writer, TLRPC.Message m, TLRPC.Document doc,
                              TLRPC.PhotoSize size, String extension) throws Exception {
        long maximum = LIMITS[limit] * 1024L * 1024;
        long bytes = doc != null ? doc.size : size == null ? 0 : size.size;
        if ((doc != null || size != null) && bytes <= maximum) {
            File file = local(m, size);
            if (file == null && fetch && bytes > 0) {
                checkBudget(bytes);
                file = download(m, doc, size);
            }
            if (file != null && file.length() <= maximum) {
                check();
                checkBudget(file.length());
                mediaBytes += file.length();
                String path = writer.media(m.id, file, extension);
                attachments++;
                return path;
            }
            if (file != null) tooLarge++; else unavailable++;
        } else if (bytes > maximum) tooLarge++;
        else unavailable++;
        skipped++;
        return null;
    }

    private File download(TLRPC.Message m, TLRPC.Document doc, TLRPC.PhotoSize size) throws Exception {
        String key = doc != null ? FileLoader.getAttachFileName(doc) : FileLoader.getAttachFileName(size);
        if (TextUtils.isEmpty(key)) return null;
        update();
        AtomicBoolean pending = new AtomicBoolean(true);
        AtomicBoolean ours = new AtomicBoolean();
        try {
            AndroidUtilities.runOnUIThread(() -> {
                if (cancelled || !pending.get() || loader.isLoadingFile(key)) return;
                ours.set(true);
                if (doc != null) loader.loadFile(doc, m, FileLoader.PRIORITY_LOW, 0);
                else loader.loadFile(ImageLocation.getForPhoto(size, MessageObject.getMedia(m).photo),
                        m, "jpg", FileLoader.PRIORITY_LOW, 0);
            });
            for (int i = 0; i < 600; ++i) {
                Thread.sleep(500);
                check();
                File file = local(m, size);
                if (file != null) {
                    pending.set(false);
                    return file;
                }
                if (i > 3 && !loader.isLoadingFile(key)) return null;
            }
            return null;
        } finally {
            if (pending.getAndSet(false)) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (ours.get() && loader.isLoadingFile(key)) {
                        if (doc != null) loader.cancelLoadFile(doc);
                        else loader.cancelLoadFile(size);
                    }
                });
            }
        }
    }
}