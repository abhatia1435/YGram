package org.telegram.ui.ygram;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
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
import org.telegram.messenger.ygram.ExportProgress;
import org.telegram.messenger.ygram.ProfileIds;
import org.telegram.messenger.ygram.YGramOption;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.messenger.ygram.ExportBatch;
import org.telegram.messenger.ygram.SafetyPolicy;
import java.util.ArrayList;
import java.util.List;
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
    private final WeakReference<BaseFragment> screen;
    private final int account;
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
    private final ExportProgress counts = new ExportProgress();
    private volatile int copyPercent = -1;
    private long nextUpdate;
    private int attachments, skipped, excluded, unsupported, tooLarge, unavailable;

    private String summary() {
        String text = app.getString(R.string.YGramProgress, counts.written(), attachments, skipped);
        text = app.getString(R.string.YGramProcessed, counts.processed()) + "\n" + text;
        if (skipped > 0) text += "\n" + app.getString(R.string.YGramSkipReasons, excluded, unsupported, tooLarge, unavailable);
        return text;
    }
    private volatile boolean cancelled, finished;
    private volatile Thread worker;
    private AlertDialog progress;
    private boolean choosing;
    private org.telegram.messenger.ygram.ExportFilter filter;

    private android.widget.EditText input(LinearLayout list, int hint) {
        android.widget.EditText field;
        if (hint == R.string.YGramExportSenders) {
            android.widget.MultiAutoCompleteTextView suggest = new android.widget.MultiAutoCompleteTextView(list.getContext()) {
                @Override protected CharSequence convertSelectionToString(Object selected) {
                    String label = selected.toString();
                    return label.substring(label.lastIndexOf(' ') + 1);
                }
            };
            ArrayList<String> peers = new ArrayList<>();
            for (TLRPC.Dialog d : controller.getAllDialogs()) {
                if (peers.size() >= 500) break;
                if (DialogObject.isEncryptedDialog(d.id)) continue;
                TLRPC.User user = d.id > 0 ? controller.getUser(d.id) : null;
                TLRPC.Chat chat = d.id < 0 ? controller.getChat(-d.id) : null;
                String name = user != null && !user.deleted ? UserObject.getUserName(user) : chat != null ? chat.title : null;
                if (TextUtils.isEmpty(name)) continue;
                String username = user != null ? user.username : chat.username;
                peers.add(name + (TextUtils.isEmpty(username) ? "" : " @" + username) + " " + d.id);
            }
            suggest.setAdapter(new android.widget.ArrayAdapter<>(list.getContext(), android.R.layout.simple_dropdown_item_1line, peers));
            suggest.setTokenizer(new android.widget.MultiAutoCompleteTextView.CommaTokenizer());
            suggest.setThreshold(1);
            field = suggest;
        } else field = new org.telegram.ui.Components.EditTextBoldCursor(list.getContext());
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

    private ExportBatch batch;
    private final BatchGuard guard;
    private long mediaBytes;
    private int historyPages;
    private boolean budgetExceeded;

    private ChatExport root() { return parent == null ? this : parent; }

    private void checkBudget(long bytes) throws IOException {
        if (root().historyPages > SafetyPolicy.HISTORY_PAGES || !SafetyPolicy.canAddMedia(root().mediaBytes, bytes)) {
            root().budgetExceeded = true;
            throw new IOException();
        }
    }
    private ChatExport parent;
    private final List<ChatExport> jobs = new ArrayList<>();
    private boolean separate;
    private int blocked;
    private static final ExportBatch[] incomplete = new ExportBatch[UserConfig.MAX_ACCOUNT_COUNT];

    boolean ownsSession() {
        return owner != 0 && account == UserConfig.selectedAccount
                && UserConfig.getInstance(account).getClientUserId() == owner;
    }

    private static boolean eligible(MessagesController controller, long id) {
        if (!YGramOption.available() || id == UserObject.VERIFY || id == 0
                || (!DialogObject.isUserDialog(id) && !DialogObject.isChatDialog(id))) return false;
        TLRPC.Chat group = id < 0 ? controller.getChat(-id) : null;
        if (id < 0 ? group == null || ChatObject.isNotInChat(group) : controller.getUser(id) == null) return false;
        return (YGramOption.PRIVATE_TOOLS.enabled() || group != null && ChatObject.isPublic(group))
                && !controller.isPeerNoForwards(id)
                && !(controller.getInputPeer(id) instanceof TLRPC.TL_inputPeerEmpty);
    }

    private boolean allowedHost(BaseFragment host) {
        if (!ownsSession() || host.getCurrentAccount() != account) return false;
        if (batch == null) return host instanceof ChatActivity && allowed((ChatActivity) host);
        for (ChatExport job : jobs) if (!eligible(controller, job.dialog)) return false;
        return true;
    }

    public static void showBatch(BaseFragment host, List<Long> ids) {
        if (android.os.Build.VERSION.SDK_INT < 29 || host.getParentActivity() == null) return;
        int account = host.getCurrentAccount();
        long owner = host.getUserConfig().getClientUserId();
        if (account != UserConfig.selectedAccount || owner == 0) return;
        ArrayList<Long> allowed = new ArrayList<>();
        for (long id : ids) if (eligible(host.getMessagesController(), id)) allowed.add(id);
        if (allowed.isEmpty()) {
            BulletinFactory.of(host).createErrorBulletin(host.getParentActivity().getString(R.string.YGramExportBlocked)).show();
            return;
        }
        if (!SafetyPolicy.acceptsBatch(allowed.size())) {
            BulletinFactory.of(host).createErrorBulletin(host.getParentActivity().getString(R.string.YGramBatchLimit, SafetyPolicy.MAX_TARGETS)).show();
            return;
        }
        ChatExport root = new ChatExport(host, allowed.get(0), 0);
        root.batch = new ExportBatch(account, owner, allowed);
        root.blocked = ids.size() - allowed.size();
        for (long id : root.batch.remaining(account, owner)) {
            ChatExport job = new ChatExport(host, id, 0);
            job.parent = root;
            root.jobs.add(job);
        }
        root.show(0);
    }

    static ExportBatch unfinished(int account) {
        return incomplete[account];
    }

    public ChatExport(ChatActivity chat, int topicId) {
        this(chat, chat.getDialogId(), topicId);
    }

    private ChatExport(BaseFragment chat, long dialogId, int topicId) {
        screen = new WeakReference<>(chat);
        account = chat.getCurrentAccount();
        guard = new BatchGuard(account);
        owner = chat.getUserConfig().getClientUserId();
        dialog = dialogId;
        controller = chat.getMessagesController();
        loader = FileLoader.getInstance(account);
        peer = controller.getInputPeer(dialog);
        topic = topicId;
        onlyTopic = topic > 0;
        long[] range = org.telegram.messenger.ygram.ExportDefaults.week(Calendar.getInstance());
        start = range[0];
        end = range[1];
        TLRPC.Chat group = dialog < 0 ? controller.getChat(-dialog) : null;
        boolean channel = ChatObject.isChannel(group);
        type = dialog == owner ? "saved_messages" : dialog > 0 ? "personal_chat" :
                channel && !group.megagroup ? "channel" : channel ? "supergroup" : "group";
        title = group != null ? group.title : controller.getUser(dialog) != null ? UserObject.getUserName(controller.getUser(dialog)) : "Chat";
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
        BaseFragment chat = screen.get();
        if (chat == null || !allowedHost(chat) || chat.getParentActivity() == null) return;
        ChatExport current = active.get();
        if (current != null) {
            if (current.ownsSession()) ExportService.showProgress(chat.getParentActivity());
            else BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.YGramUnavailable)).show();
            return;
        }
        Context context = chat.getParentActivity();
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        if (topic > 0) option(list, R.string.YGramTopicOnly, true, on -> onlyTopic = on);
        if (batch != null) {
            TextView info = new TextView(context);
            int inset = AndroidUtilities.dp(20);
            info.setPadding(inset, 0, inset, inset / 2);
            info.setTextColor(Theme.getColor(Theme.key_dialogTextGray, chat.getResourceProvider()));
            info.setText(app.getString(R.string.YGramBatchInfo, batch.size(), blocked));
            list.addView(info, LayoutHelper.createLinear(-1, -2));
        }
        LinearLayout common = new LinearLayout(context);
        common.setOrientation(LinearLayout.VERTICAL);
        date(common, true);
        date(common, false);
        if (batch != null && jobs.size() > 1) {
            LinearLayout ranges = new LinearLayout(context);
            ranges.setOrientation(LinearLayout.VERTICAL);
            option(list, R.string.YGramSeparateDates, false, on -> {
                separate = on;
                common.setVisibility(on ? View.GONE : View.VISIBLE);
                ranges.removeAllViews();
                if (!on) return;
                for (ChatExport job : jobs) {
                    job.start = start;
                    job.end = end;
                    TextSettingsCell label = new TextSettingsCell(context);
                    label.setText(job.title, false);
                    ranges.addView(label, LayoutHelper.createLinear(-1, -2));
                    job.date(ranges, true);
                    job.date(ranges, false);
                }
            });
            list.addView(ranges, LayoutHelper.createLinear(-1, -2));
        }
        list.addView(common, LayoutHelper.createLinear(-1, -2));
        option(list, R.string.YGramPhotos, photos, on -> photos = on);
        option(list, R.string.YGramVideos, videos, on -> videos = on);
        option(list, R.string.YGramAudio, audio, on -> audio = on);
        option(list, R.string.YGramFiles, files, on -> files = on);
        option(list, R.string.YGramFetch, fetch, on -> fetch = on);
        custom = android.os.Build.VERSION.SDK_INT < 29;
        if (!custom && batch == null) option(list, R.string.YGramCustomPath, false, on -> custom = on);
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
                .setTitle(app.getString(batch == null ? R.string.YGramExportChat : R.string.YGramExportChats)).setView(list)
                .setNegativeButton(app.getString(R.string.Cancel), null)
                .setPositiveButton(app.getString(R.string.Next), (d, which) -> {
                    try {
                        boolean useFilters = advanced.getVisibility() == View.VISIBLE;
                        filter = new org.telegram.messenger.ygram.ExportFilter(useFilters ? senders.getText().toString().trim().replaceFirst(",$", "") : "",
                                useFilters ? contains.getText().toString() : "");
                    } catch (IllegalArgumentException invalid) {
                        BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.YGramExportInvalid)).show();
                        return;
                    }
                    boolean valid = separate || ExportBatch.validPeriod(start, end);
                    for (ChatExport job : jobs) {
                        if (!separate) {
                            job.start = start;
                            job.end = end;
                        }
                        valid &= ExportBatch.validPeriod(job.start, job.end);
                        job.photos = photos;
                        job.videos = videos;
                        job.audio = audio;
                        job.files = files;
                        job.fetch = fetch;
                        job.limit = limit;
                        job.filter = filter;
                    }
                    if (!valid) {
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
        BaseFragment chat = screen.get();
        if (!choosing || chat == null) return;
        choosing = false;
        if (custom && (uri == null || !"content".equals(uri.getScheme())
                || (ApplicationLoader.getApplicationId() + ".provider").equals(uri.getAuthority()))) return;
        destination = uri;
        if (!allowedHost(chat) || cancelled || chat.getParentActivity() == null || !active.compareAndSet(null, this)) {
            org.telegram.messenger.Utilities.globalQueue.postRunnable(this::deletePartial);
            BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.YGramUnavailable)).show();
            return;
        }
        if (!guard.begin(batch == null ? 1 : batch.size())) {
            active.compareAndSet(this, null);
            org.telegram.messenger.Utilities.globalQueue.postRunnable(this::deletePartial);
            return;
        }
        status = app.getString(R.string.YGramPreparing);
        if (chat instanceof ExportActivity) ((ExportActivity) chat).started();
        Intent startService = new Intent(app, ExportService.class).putExtra("token", token);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) app.startForegroundService(startService);
            else app.startService(startService);
        } catch (RuntimeException denied) {
            failedStart();
            return;
        }
        progress = new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                .setTitle(app.getString(batch == null ? R.string.YGramExportChat : R.string.YGramExportChats)).setMessage(status)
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
        BaseFragment chat = screen.get();
        if (chat != null && !chat.isPaused()) BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.YGramFailed)).show();
    }

    void begin(ExportService owner) {
        if (worker != null || finished) return;
        service = owner;
        worker = new Thread(this::run, "YGramChatExport");
        worker.start();
    }

    String status() { return status; }
    int copyPercent() { return copyPercent; }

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
        if (cancelled || parent != null && parent.cancelled || Thread.currentThread().isInterrupted() || !ownsSession()
                || controller.isPeerNoForwards(dialog)) throw new InterruptedIOException();
    }

    private void update() {
        update(false);
    }

    private void update(boolean force) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (!force && now < nextUpdate) return;
        nextUpdate = now + 350;
        String stage = app.getString(R.string.YGramProcessed, counts.processed());
        if (copyPercent >= 0) stage = app.getString(R.string.YGramSavingZip, copyPercent);
        if (parent != null) {
            parent.copyPercent = copyPercent;
            stage = app.getString(R.string.YGramBatchStage, parent.batch.done() + 1, parent.batch.size()) + "\n" + stage;
        }
        (parent == null ? this : parent).publish(stage + "\n" + app.getString(R.string.YGramProgress, counts.written(), attachments, skipped));
    }

    private void publish(String text) {
        status = text;
        AndroidUtilities.runOnUIThread(() -> {
            if (finished) return;
            if (progress != null && progress.isShowing()) progress.setMessage(status);
            if (service != null) service.update(this);
        });
    }

    private void writeArchive() throws Exception {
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
                update(true);
                writer.finish();
            }
            check();
            long totalBytes = archive.length();
            long copied = 0;
            copyPercent = ExportProgress.copyPercent(0, totalBytes);
            update(true);
            if (!custom) destination = createDownload();
            try (InputStream input = new FileInputStream(archive);
                 OutputStream out = app.getContentResolver().openOutputStream(destination, "wt")) {
                if (out == null) throw new IOException();
                byte[] bytes = new byte[65536];
                int n;
                while ((n = input.read(bytes)) != -1) {
                    check();
                    out.write(bytes, 0, n);
                    copied += n;
                    int percent = ExportProgress.copyPercent(copied, totalBytes);
                    if (copyPercent != percent) {
                        copyPercent = percent;
                        update();
                    }
                }
            }
            check();
            if (!custom && android.os.Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues published = new android.content.ContentValues();
                published.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
                if (app.getContentResolver().update(destination, published, null, null) != 1) throw new IOException();
            }
            success = true;
        } finally {
            Thread.interrupted();
            archive.delete();
            new File(dir, "messages.html").delete();
            new File(dir, "result.json").delete();
            dir.delete();
            if (!success) deletePartial();
        }
    }

    private void run() {
        boolean success = false;
        try {
            if (batch == null) {
                writeArchive();
            } else {
                for (ChatExport job : jobs) {
                    if (cancelled || !ownsSession() || !eligible(controller, job.dialog)) throw new InterruptedIOException();
                    job.update(true);
                    job.writeArchive();
                    batch.commit(job.dialog);
                }
            }
            success = true;
        } catch (Exception ignored) {
            // Keep chat data, paths and URIs out of logs. Never replay a published ZIP.
        } finally {
            guard.end();
            status = batch == null ? summary() : app.getString(R.string.YGramBatchResult, batch.done(), batch.size());
            if (budgetExceeded) status += "\n" + app.getString(R.string.YGramBudget);
            finished = true;
            worker = null;
            boolean complete = success;
            AndroidUtilities.runOnUIThread(() -> {
                if (batch != null) incomplete[account] = complete ? null : batch;
                active.compareAndSet(this, null);
                if (service != null) service.complete(this, complete, cancelled);
                service = null;
                if (progress != null && progress.isShowing()) progress.dismiss();
                progress = null;
                BaseFragment chat = screen.get();
                if (chat == null || chat.isPaused() || chat.getParentActivity() == null || cancelled || !ownsSession()) return;
                chat.showDialog(new AlertDialog.Builder(chat.getParentActivity(), chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                        .setTitle(app.getString(complete ? R.string.YGramFinished : R.string.YGramFailed))
                        .setMessage(status)
                        .setPositiveButton(app.getString(R.string.Close), null).create());
            });
        }
    }

    private TLRPC.messages_Messages history(int offset) throws Exception {
        root().historyPages++;
        checkBudget(0);
        if (!root().guard.ready()) throw new InterruptedIOException();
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
            root().guard.error(error);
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
            for (TLRPC.Chat source : page.chats) {
                if (-source.id == dialog && source.noforwards) throw new InterruptedIOException();
            }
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
                    counts.processed(false);
                    continue;
                }
                long from = m.from_id == null ? (m.out ? owner : dialog) : DialogObject.getPeerDialogId(m.from_id);
                if (!filter.accepts(from, usernames.get(from), m.message)) {
                    counts.processed(false);
                    continue;
                }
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
                counts.processed(true);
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
                root().mediaBytes += file.length();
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
                if (cancelled || parent != null && parent.cancelled || !pending.get() || loader.isLoadingFile(key)) return;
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