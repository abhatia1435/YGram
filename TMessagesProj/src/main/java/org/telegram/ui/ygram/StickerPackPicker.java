package org.telegram.ui.ygram;

import android.app.Activity;
import android.view.ViewGroup;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.StickersAlert;
import org.telegram.ui.ContentPreviewViewer;
import java.util.ArrayList;
import java.util.HashSet;

/** An explicit, separate pack edit. Sending a converted GIF never creates or changes a set. */
public final class StickerPackPicker {
    private final ChatActivity chat;
    private final Activity activity;
    private final MessageObject message;
    private final int account;
    private final BatchGuard guard;
    private final long owner;
    private final ArrayList<TLRPC.StickerSetCovered> packs = new ArrayList<>();
    private final HashSet<Long> seen = new HashSet<>();
    private AlertDialog loading;
    private int request;
    private boolean cancelled, hasRegularPack;
    private GifPack batch;

    static void chooseForBatch(ChatActivity chat, GifPack batch) {
        StickerPackPicker picker = new StickerPackPicker(chat, null);
        picker.batch = batch;
        if (picker.valid() && picker.guard.ready() && chat.beginStickerOperation(picker.cancel)) picker.load(0);
    }
    private String newPackName;
    private final Runnable cancel = this::cancel;

    private void cancel() {
        if (cancelled) return;
        cancelled = true;
        chat.endStickerOperation(cancel);
        if (request != 0) chat.getConnectionsManager().cancelRequest(request, true);
        if (loading != null) loading.dismiss();
    }

    private void stopSpinner() {
        chat.endStickerOperation(cancel);
        loading.dismiss();
    }

    private StickerPackPicker(ChatActivity chat, MessageObject message) {
        this.chat = chat;
        this.message = message;
        activity = chat.getParentActivity();
        account = chat.getCurrentAccount();
        guard = new BatchGuard(account);
        owner = chat.getUserConfig().getClientUserId();
    }

    public static void open(ChatActivity chat, MessageObject message) {
        StickerPackPicker picker = new StickerPackPicker(chat, message);
        if (picker.valid() && picker.guard.ready() && chat.beginStickerOperation(picker.cancel)) picker.load(0);
    }

    private boolean valid() {
        return !cancelled && owner != 0 && UserConfig.selectedAccount == account
                && chat.getUserConfig().getClientUserId() == owner && !chat.isPaused()
                && activity != null && chat.getParentActivity() == activity && !activity.isDestroyed()
                && (batch != null ? batch.valid() : !message.deleted && chat.canAddSticker(message));
    }

    private void error(int label) {
        if (valid()) BulletinFactory.of(chat).createErrorBulletin(activity.getString(label)).show();
    }

    private void spin() {
        loading = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER, chat.getResourceProvider());
        loading.setOnCancelListener(d -> cancel());
        loading.showDelayed(200);
    }

    private void load(long offset) {
        if (offset == 0) spin();
        TLRPC.TL_messages_getMyStickers req = new TLRPC.TL_messages_getMyStickers();
        req.limit = 100;
        req.offset_id = offset;
        request = chat.getConnectionsManager().sendRequest(req, (response, failure) -> AndroidUtilities.runOnUIThread(() -> {
            guard.error(failure);
            request = 0;
            if (valid() && response instanceof TLRPC.TL_messages_myStickers) {
                ArrayList<TLRPC.StickerSetCovered> page = ((TLRPC.TL_messages_myStickers) response).sets;
                int previous = seen.size();
                for (TLRPC.StickerSetCovered item : page) {
                    TLRPC.StickerSet set = item.set;
                    if (set != null && !set.emojis && !set.masks) hasRegularPack = true;
                    if (set != null && seen.add(set.id) && !set.emojis && !set.masks
                            && org.telegram.messenger.ygram.BatchPolicy.fits(batch == null ? 1 : batch.size(), set.count, StickersAlert.STICKERS_MAX_COUNT)) packs.add(item);
                }
                if (page.size() == req.limit && seen.size() > previous && page.get(page.size() - 1).set != null) {
                    load(page.get(page.size() - 1).set.id);
                    return;
                }
                stopSpinner();
                if (batch != null) showPacks();
                else if (!hasRegularPack) chooseEmoji(null);
                else if (packs.isEmpty()) error(R.string.YGramPackEmpty);
                else showPacks();
            } else {
                stopSpinner();
                error(R.string.YGramPackFailure);
            }
        }));
    }

    private void showPacks() {
        RecyclerListView list = new RecyclerListView(activity);
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setAdapter(new RecyclerListView.SelectionAdapter() {
            @Override public int getItemCount() { return packs.size(); }
            @Override public boolean isEnabled(RecyclerView.ViewHolder holder) { return true; }
            @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
                ContentPreviewViewer.StickerPackNameView row =
                        new ContentPreviewViewer.StickerPackNameView(activity, chat.getResourceProvider());
                row.setTitleColor(Theme.getColor(Theme.key_dialogTextBlack, chat.getResourceProvider()));
                row.setLayoutParams(new RecyclerView.LayoutParams(-1, AndroidUtilities.dp(50)));
                return new RecyclerListView.Holder(row);
            }
            @Override public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                ((ContentPreviewViewer.StickerPackNameView) holder.itemView).bind(packs.get(position));
            }
        });
        android.widget.FrameLayout box = new android.widget.FrameLayout(activity);
        if (!packs.isEmpty()) box.addView(list, LayoutHelper.createFrame(-1, Math.min(6, packs.size()) * 50,
                android.view.Gravity.TOP, 0, batch == null ? 0 : 52, 0, 0));
        BottomSheet sheet = new BottomSheet.Builder(activity, false, chat.getResourceProvider())
                .setTitle(LocaleController.getString(R.string.AddToStickerPack)).setCustomView(box).create();
        if (batch != null) {
            org.telegram.ui.ActionBar.ActionBarMenuSubItem create =
                    new org.telegram.ui.ActionBar.ActionBarMenuSubItem(activity, 2, false, false, chat.getResourceProvider());
            create.setTextAndIcon(activity.getString(R.string.YGramNewPack), R.drawable.msg_sticker);
            create.setOnClickListener(v -> {
                if (!valid()) return;
                sheet.dismiss();
                batch.review(null);
            });
            box.addView(create, LayoutHelper.createFrame(-1, 52));
        }
        list.setOnItemClickListener((v, i) -> {
            if (!valid() || i < 0 || i >= packs.size()) return;
            sheet.dismiss();
            TLRPC.StickerSet set = packs.get(i).set;
            if (batch != null) { batch.review(set); return; }
            TLRPC.TL_messages_stickerSet cached = MediaDataController.getInstance(account).getStickerSet(set, true);
            if (cached != null) {
                for (TLRPC.Document doc : cached.documents) {
                    if (doc.id == message.getDocument().id) { error(R.string.YGramPackDuplicate); return; }
                }
            }
            chooseEmoji(set);
        });
        chat.showDialog(sheet);
    }

    private void chooseEmoji(TLRPC.StickerSet set) {
        EditTextBoldCursor field = new EditTextBoldCursor(activity);
        field.setTextSize(23);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, chat.getResourceProvider()));
        field.setGravity(android.view.Gravity.CENTER);
        field.setSingleLine(true);
        String alt = message.getStickerEmoji();
        field.setText(alt == null ? "🎥" : alt);
        field.selectAll();
        AlertDialog dialog = new AlertDialog.Builder(activity, chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                .setTitle(set == null ? activity.getString(R.string.YGramPackTitle) : set.title)
                .setMessage(activity.getString(set == null ? R.string.YGramPackCreate : R.string.YGramPackIcons)).setView(field, 54)
                .setNegativeButton(LocaleController.getString(R.string.Cancel), (d, w) -> d.dismiss())
                .setPositiveButton(LocaleController.getString(set == null ? R.string.Create : R.string.Add), (d, w) -> {
                    String value = field.getText().toString().trim().replace(" ", "");
                    int[] count = new int[1];
                    Emoji.parseEmojis(value, count);
                    if (count[0] < 1 || count[0] > 5) {
                        field.setError(activity.getString(R.string.YGramPackIconsInvalid));
                        return;
                    }
                    if (!valid()) { d.dismiss(); return; }
                    AndroidUtilities.hideKeyboard(field);
                    d.dismiss();
                    add(set, value);
                }).create();
        dialog.setDismissDialogByButtons(false);
        if (chat.showDialog(dialog) != null) {
            field.requestFocus();
            AndroidUtilities.showKeyboard(field);
        }
    }

    private void add(TLRPC.StickerSet set, String emoji) {
        if (!guard.ready() || !chat.beginStickerOperation(cancel)) return;
        spin();
        TLRPC.Document doc = message.getDocument();
        if (doc.access_hash == 0 || doc.file_reference == null || doc.file_reference.length == 0) {
            refresh(set, emoji);
        } else {
            submit(set, emoji, doc, false);
        }
    }

    // A just-sent WebM can still have the local upload's incomplete document reference.
    private void refresh(TLRPC.StickerSet set, String emoji) {
        long did = message.getDialogId();
        org.telegram.tgnet.TLObject query;
        if (did < 0 && org.telegram.messenger.ChatObject.isChannel(chat.getMessagesController().getChat(-did))) {
            TLRPC.TL_channels_getMessages q = new TLRPC.TL_channels_getMessages();
            q.channel = chat.getMessagesController().getInputChannel(-did);
            q.id.add(message.getId());
            query = q;
        } else {
            TLRPC.TL_messages_getMessages q = new TLRPC.TL_messages_getMessages();
            q.id.add(message.getId());
            query = q;
        }
        request = chat.getConnectionsManager().sendRequest(query, (response, failure) -> AndroidUtilities.runOnUIThread(() -> {
            guard.error(failure);
            request = 0;
            if (valid() && response instanceof TLRPC.messages_Messages) {
                for (TLRPC.Message fresh : ((TLRPC.messages_Messages) response).messages) {
                    if (fresh.id != message.getId() || MessageObject.getDialogId(fresh) != did || !MessageTools.canKeep(fresh)) continue;
                    MessageObject original = new MessageObject(account, fresh, false, false);
                    if (chat.canAddSticker(original) && original.getDocument().id == message.getDocument().id) {
                        submit(set, emoji, original.getDocument(), true);
                        return;
                    }
                }
            }
            stopSpinner();
            error(R.string.YGramPackRefresh);
        }));
    }

    private void submit(TLRPC.StickerSet set, String emoji, TLRPC.Document doc, boolean refreshed) {
        if (!valid()) { stopSpinner(); return; }
        org.telegram.tgnet.TLObject req;
        if (set == null) {
            TLRPC.TL_stickers_createStickerSet create = new TLRPC.TL_stickers_createStickerSet();
            create.user_id = new TLRPC.TL_inputUserSelf();
            create.title = activity.getString(R.string.YGramPackTitle);
            if (newPackName == null) newPackName = "MyStickers_YGram_" +
                    new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS", java.util.Locale.US).format(new java.util.Date());
            create.short_name = newPackName;
            create.stickers.add(MediaDataController.getInputStickerSetItem(doc, emoji));
            req = create;
        } else {
            TLRPC.TL_stickers_addStickerToSet add = new TLRPC.TL_stickers_addStickerToSet();
            add.stickerset = MediaDataController.getInputStickerSet(set);
            add.sticker = MediaDataController.getInputStickerSetItem(doc, emoji);
            req = add;
        }
        request = chat.getConnectionsManager().sendRequest(req, (response, failure) -> AndroidUtilities.runOnUIThread(() -> {
            guard.error(failure);
            request = 0;
            String code = failure != null && failure.text != null ? failure.text : "";
            if (!refreshed && valid() && (code.startsWith("FILE_REFERENCE_") || code.equals("DOCUMENT_INVALID")
                    || code.equals("STICKER_INVALID") || code.equals("STICKER_FILE_INVALID"))) {
                refresh(set, emoji);
                return;
            }
            stopSpinner();
            if (owner != chat.getUserConfig().getClientUserId()) return;
            if (response instanceof TLRPC.TL_messages_stickerSet) {
                MediaDataController.getInstance(account).putStickerSet((TLRPC.TL_messages_stickerSet) response);
                if (valid()) BulletinFactory.of(chat).createSimpleBulletin(R.raw.contact_check,
                        activity.getString(R.string.YGramPackAdded, ((TLRPC.TL_messages_stickerSet) response).set.title)).show();
            } else {
                error(code.startsWith("FLOOD") ? R.string.YGramPackLimit :
                        code.contains("INVALID") ? R.string.YGramPackInvalid : R.string.YGramPackFailure);
            }
        }));
    }
}
