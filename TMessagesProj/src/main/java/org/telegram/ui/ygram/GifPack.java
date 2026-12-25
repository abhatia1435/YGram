package org.telegram.ui.ygram;

import android.app.Activity;
import android.view.Gravity;
import android.widget.*;
import java.util.*;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.DownloadController;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.ygram.BatchPolicy;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.*;

/** GIF keyboard only. The batch never calls the composer's send path. */
public final class GifPack {
    private final ChatActivity chat;
    private final Activity activity;
    private final int account;
    private final long owner;
    private final ArrayList<TLRPC.Document> items = new ArrayList<>();
    private final ArrayList<String> emoji = new ArrayList<>();
    private final Runnable cancel = () -> finish(false);
    private AlertDialog progress;
    private TLRPC.StickerSet pack;
    private int index, request;
    private boolean stopped;
    private Runnable stopEncoder;

    private GifPack(ChatActivity chat) {
        this.chat = chat;
        activity = chat.getParentActivity();
        account = chat.getCurrentAccount();
        guard = new BatchGuard(account);
        owner = chat.getUserConfig().getClientUserId();
    }

    boolean valid() {
        return BatchPolicy.canContinue(account, UserConfig.selectedAccount, owner,
                chat.getUserConfig().getClientUserId(), stopped) && !chat.isPaused()
                && activity != null && !activity.isDestroyed() && activity == chat.getParentActivity();
    }

    int size() { return items.size(); }

    public static void open(ChatActivity chat, List<TLRPC.Document> source) {
        GifPack batch = new GifPack(chat);
        if (batch.valid()) batch.select(source);
    }

    private BackupImageView newPreview() {
        BackupImageView image = new BackupImageView(activity);
        image.setRoundRadius(AndroidUtilities.dp(8));
        image.getImageReceiver().setCurrentAccount(account);
        return image;
    }

    private void bindPreview(BackupImageView image, TLRPC.Document gif) {
        bindPreview(image, gif, account);
    }

    static void bindPreview(BackupImageView image, TLRPC.Document gif, int account) {
        // Keep the keyboard's photo fallback even when a cached video fails first-frame decoding.
        TLRPC.VideoSize video = MessageObject.getDocumentVideoThumb(gif);
        TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(gif.thumbs, 320);
        TLRPC.PhotoSize stripped = FileLoader.getStrippedPhotoSize(gif.thumbs);
        if (thumb instanceof TLRPC.TL_photoStrippedSize || thumb instanceof TLRPC.TL_photoPathSize) thumb = null;
        ImageLocation frame = video == null ? null : ImageLocation.getForDocument(video, gif);
        long size = -1;
        int cacheType = 1;
        boolean animate = org.telegram.messenger.SharedConfig.isAutoplayGifs();
        if (frame == null && (animate || thumb == null) &&
                (DownloadController.getInstance(account).canDownloadMedia(DownloadController.AUTODOWNLOAD_TYPE_VIDEO, gif.size)
                || FileLoader.getInstance(account).getPathToAttach(gif).isFile()
                || FileLoader.getInstance(account).getPathToAttach(gif, true).isFile())) {
            frame = ImageLocation.getForDocument(gif);
            frame.imageType = FileLoader.IMAGE_TYPE_ANIMATION;
            size = gif.size;
            cacheType = 0;
        }
        image.getImageReceiver().setAllowStartAnimation(animate);
        image.getImageReceiver().setAllowDecodeSingleFrame(true);
        image.setImage(frame, animate ? "100_100" : "100_100_firstframe", ImageLocation.getForDocument(thumb, gif), "110_110",
                ImageLocation.getForDocument(stripped, gif), "110_110_b", null, size, cacheType, gif);
    }

    private final BatchGuard guard;

    private void select(List<TLRPC.Document> source) {
        ArrayList<TLRPC.Document> choices = new ArrayList<>();
        HashSet<Long> seen = new HashSet<>();
        for (TLRPC.Document gif : source) {
            if (gif != null && gif.id != 0 && MessageObject.isGifDocument(gif) && seen.add(gif.id)) choices.add(gif);
        }
        if (choices.isEmpty()) return;
        items.add(choices.get(0));
        GridView grid = new GridView(activity);
        grid.setNumColumns(3);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        int gap = AndroidUtilities.dp(4);
        grid.setPadding(gap * 3, 0, gap * 3, 0);
        grid.setVerticalSpacing(gap);
        grid.setHorizontalSpacing(gap);
        grid.setOnTouchListener((v, event) -> {
            v.getParent().requestDisallowInterceptTouchEvent(true);
            return false;
        });
        AlertDialog dialog = new AlertDialog.Builder(activity, chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f)
                .setTitle(activity.getString(R.string.YGramSelectGifs))
                .setView(grid, Math.min(360, (int) (AndroidUtilities.displaySize.y / AndroidUtilities.density / 2)))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), (d, w) -> d.dismiss())
                .setPositiveButton(LocaleController.getString(R.string.AddToStickerPack), (d, w) -> {
                    if (items.isEmpty() || !valid() || !guard.ready()) return;
                    d.dismiss();
                    StickerPackPicker.chooseForBatch(chat, this);
                }).create();
        dialog.setDismissDialogByButtons(false);
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return choices.size(); }
            public TLRPC.Document getItem(int i) { return choices.get(i); }
            public long getItemId(int i) { return getItem(i).id; }
            public android.view.View getView(int i, android.view.View recycled, android.view.ViewGroup parent) {
                TLRPC.Document gif = getItem(i);
                FrameLayout tile = recycled == null ? new FrameLayout(activity) : (FrameLayout) recycled;
                if (recycled == null) {
                    tile.setLayoutParams(new AbsListView.LayoutParams(-1, AndroidUtilities.dp(92)));
                    tile.addView(newPreview(), LayoutHelper.createFrame(-1, -1));
                    CheckBox2 check = new CheckBox2(activity, 21, chat.getResourceProvider());
                    check.setDrawUnchecked(true);
                    tile.addView(check, LayoutHelper.createFrame(24, 24, Gravity.TOP | Gravity.END, 4, 4, 4, 4));
                }
                bindPreview((BackupImageView) tile.getChildAt(0), gif);
                tile.setActivated(items.contains(gif));
                ((CheckBox2) tile.getChildAt(1)).setChecked(tile.isActivated(), false);
                return tile;
            }
        });
        grid.setOnItemClickListener((parent, tile, position, id) -> {
            TLRPC.Document gif = choices.get(position);
            if (!items.remove(gif)) {
                if (items.size() >= org.telegram.messenger.ygram.SafetyPolicy.MAX_TARGETS) {
                    Toast.makeText(activity, activity.getString(R.string.YGramBatchLimit,
                            org.telegram.messenger.ygram.SafetyPolicy.MAX_TARGETS), Toast.LENGTH_SHORT).show();
                    return;
                }
                items.add(gif);
            }
            tile.setActivated(items.contains(gif));
            ((CheckBox2) ((FrameLayout) tile).getChildAt(1)).setChecked(tile.isActivated(), true);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!items.isEmpty());
        });
        chat.showDialog(dialog);
    }

    void review(TLRPC.StickerSet target) {
        if (!valid() || size() == 0 || target != null && target.emojis) return;
        pack = target;
        ArrayList<EditTextBoldCursor> fields = new ArrayList<>();
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < size(); i++) {
            TLRPC.Document gif = items.get(i);
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            BackupImageView image = newPreview();
            bindPreview(image, gif);
            row.addView(image, LayoutHelper.createLinear(58, 58));
            EditTextBoldCursor field = new EditTextBoldCursor(activity);
            field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, chat.getResourceProvider()));
            field.setTextSize(22);
            field.setSingleLine(true);
            field.setText("🎥");
            field.setSelectAllOnFocus(true);
            row.addView(field, LayoutHelper.createLinear(0, -2, 1f, 14, 0, 0, 0));
            fields.add(field);
            form.addView(row, LayoutHelper.createLinear(-1, 66, 22, 0, 22, 0));
        }
        String title = pack == null ? activity.getString(R.string.YGramPackTitle) : pack.title;
        AlertDialog dialog = new AlertDialog.Builder(activity, chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f)
                .setTitle(LocaleController.getString(R.string.AddToStickerPack))
                .setMessage(activity.getString(R.string.YGramGifPackReview, size(), title))
                .setView(form).setNegativeButton(LocaleController.getString(R.string.Cancel), (d,w) -> d.dismiss())
                .setPositiveButton(LocaleController.getString(target == null ? R.string.Create : R.string.Add), (d,w) -> {
                    if (!valid()) return;
                    emoji.clear();
                    for (EditTextBoldCursor field : fields) {
                        String value = field.getText().toString().trim().replace(" ", "");
                        int[] count = new int[1];
                        Emoji.parseEmojis(value, count);
                        if (count[0] < 1 || count[0] > 5) {
                            field.requestFocus();
                            field.setError(activity.getString(R.string.YGramPackIconsInvalid));
                            return;
                        }
                        emoji.add(value);
                    }
                    if (!guard.begin(size())) return;
                    if (!chat.beginStickerOperation(cancel)) { guard.end(); return; }
                    d.dismiss();
                    progress = new AlertDialog.Builder(activity, chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f)
                            .setTitle(title).setMessage(activity.getString(R.string.YGramGifPackProgress, 1, size()))
                            .setNegativeButton(LocaleController.getString(R.string.Cancel), (p, i) -> finish(false)).create();
                    progress.setOnCancelListener(p -> finish(false));
                    if (chat.showDialog(progress) == null) { finish(false); return; }
                    next();
                }).create();
        dialog.setDismissDialogByButtons(false);
        chat.showDialog(dialog);
    }

    private void next() {
        if (!valid() || !guard.ready() || index >= size() || (pack != null &&
                !BatchPolicy.fits(size() - index, pack.count, StickersAlert.STICKERS_MAX_COUNT))) {
            finish(index == size());
            return;
        }
        progress.setMessage(activity.getString(R.string.YGramGifPackProgress, index + 1, size()));
        stopEncoder = GifSticker.convertForPack(chat, items.get(index), this::add, cancel);
    }

    private void add(TLRPC.Document sticker) {
        stopEncoder = null;
        if (!valid()) { finish(false); return; }
        TLObject rpc;
        if (pack == null) {
            TLRPC.TL_stickers_createStickerSet create = new TLRPC.TL_stickers_createStickerSet();
            create.user_id = new TLRPC.TL_inputUserSelf();
            create.title = activity.getString(R.string.YGramPackTitle);
            create.short_name = ("MyStickers_YGram_") + System.currentTimeMillis();
            create.stickers.add(MediaDataController.getInputStickerSetItem(sticker, emoji.get(index)));
            rpc = create;
        } else {
            TLRPC.TL_stickers_addStickerToSet append = new TLRPC.TL_stickers_addStickerToSet();
            append.stickerset = MediaDataController.getInputStickerSet(pack);
            append.sticker = MediaDataController.getInputStickerSetItem(sticker, emoji.get(index));
            rpc = append;
        }
        request = chat.getConnectionsManager().sendRequest(rpc, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            guard.error(error);
            request = 0;
            if (!valid() || error != null || !(response instanceof TLRPC.TL_messages_stickerSet)) {
                finish(false);
                return;
            }
            TLRPC.TL_messages_stickerSet result = (TLRPC.TL_messages_stickerSet) response;
            if (result.set == null || result.set.emojis || (pack != null && pack.id != result.set.id)) { finish(false); return; }
            pack = result.set;
            MediaDataController.getInstance(account).putStickerSet(result);
            index++;
            if (index == size()) finish(true);
            else AndroidUtilities.runOnUIThread(this::next, 500);
        }));
    }

    private void finish(boolean success) {
        if (stopped) return;
        boolean show = valid();
        stopped = true;
        guard.end();
        chat.endStickerOperation(cancel);
        if (stopEncoder != null) stopEncoder.run();
        if (request != 0) chat.getConnectionsManager().cancelRequest(request, true);
        if (progress != null) progress.dismiss();
        if (show) Toast.makeText(activity, activity.getString(success ? R.string.YGramGifPackResult :
                R.string.YGramGifPackStopped, index, size()), Toast.LENGTH_LONG).show();
    }
}
