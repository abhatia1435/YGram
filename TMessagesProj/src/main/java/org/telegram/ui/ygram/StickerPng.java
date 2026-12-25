package org.telegram.ui.ygram;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.ygram.YGramOption;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;

/** Save a full static image or preserve the original animation without transcoding. */
public final class StickerPng implements NotificationCenter.NotificationCenterDelegate {
    private final int account;
    private final long owner;
    private final String fileName;
    private final TLRPC.Document sticker;
    private final boolean animated, video;
    private final Runnable timeout = () -> loaded(null);
    private boolean waiting;

    private StickerPng(int account, TLRPC.Document document) {
        this.account = account;
        sticker = document;
        video = MessageObject.isVideoStickerDocument(document);
        animated = video || MessageObject.isAnimatedStickerDocument(document, true);
        owner = UserConfig.getInstance(account).getClientUserId();
        fileName = FileLoader.getAttachFileName(document);
    }

    public static boolean allowed(int account, TLRPC.Document document) {
        return Build.VERSION.SDK_INT >= 29 && YGramOption.available() && account == UserConfig.selectedAccount
                && eligible(account, document);
    }

    public static boolean eligible(int account, TLRPC.Document document) {
        return document != null && MessageObject.isStickerHasSet(document) && !MessageObject.isMaskDocument(document)
                && (!MessageObject.isPremiumSticker(document) || UserConfig.getInstance(account).isPremium())
                && ("image/webp".equals(document.mime_type) && MessageObject.isStickerDocument(document)
                    || MessageObject.isVideoStickerDocument(document)
                    || "application/x-tgsticker".equals(document.mime_type) && MessageObject.isAnimatedStickerDocument(document, true));
    }

    public static int label(TLRPC.Document document) {
        if (MessageObject.isVideoStickerDocument(document)) return R.string.YGramSaveWebm;
        return MessageObject.isAnimatedStickerDocument(document, true) ? R.string.YGramSaveTgs : R.string.YGramSaveStickerPng;
    }

    public static void save(int account, TLRPC.TL_messages_stickerSet set, TLRPC.Document document) {
        if (!allowed(account, document) || set == null || set.set == null || set.set.emojis
                || set.set.masks || !set.documents.contains(document)) return;
        StickerPng task = new StickerPng(account, document);
        if (!task.active()) return;
        FileLoader loader = FileLoader.getInstance(account);
        File file = loader.getPathToAttach(document);
        if (file.isFile() && file.length() > 0) {
            task.convert(file);
            return;
        }
        NotificationCenter center = NotificationCenter.getInstance(account);
        task.waiting = true;
        center.addObserver(task, NotificationCenter.fileLoaded);
        center.addObserver(task, NotificationCenter.fileLoadFailed);
        AndroidUtilities.runOnUIThread(task.timeout, 30000);
        loader.loadFile(document, set, FileLoader.PRIORITY_NORMAL, 0);
    }

    private boolean active() {
        return account == UserConfig.selectedAccount && owner != 0 && eligible(account, sticker)
                && owner == UserConfig.getInstance(account).getClientUserId();
    }

    @Override public void didReceivedNotification(int id, int slot, Object... args) {
        if (slot != account || args.length == 0 || !fileName.equals(args[0])) return;
        loaded(id == NotificationCenter.fileLoaded && args.length > 1 && args[1] instanceof File
                ? (File) args[1] : null);
    }

    private void loaded(File file) {
        if (!waiting) return;
        waiting = false;
        AndroidUtilities.cancelRunOnUIThread(timeout);
        NotificationCenter center = NotificationCenter.getInstance(account);
        center.removeObserver(this, NotificationCenter.fileLoaded);
        center.removeObserver(this, NotificationCenter.fileLoadFailed);
        if (file == null) report(false);
        else convert(file);
    }

    private void convert(File file) {
        Utilities.globalQueue.postRunnable(() -> {
            if (!active()) return;
            boolean saved = write(file);
            AndroidUtilities.runOnUIThread(() -> report(saved));
        });
    }

    @android.annotation.TargetApi(29)
    private boolean write(File file) {
        ContentResolver resolver = ApplicationLoader.applicationContext.getContentResolver();
        Bitmap bitmap = null;
        Uri pending = null;
        try {
            if (!file.isFile() || file.length() > 8 * 1024 * 1024) return false;
            if (file.length() == 0 || sticker.size > 0 && file.length() != sticker.size) return false;
            if (!animated) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(file.getPath(), options);
                if (options.outWidth <= 0 || options.outHeight <= 0 || options.outWidth > 512
                        || options.outHeight > 512 || !"image/webp".equals(options.outMimeType)) return false;
                options.inJustDecodeBounds = false;
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                bitmap = BitmapFactory.decodeFile(file.getPath(), options);
                if (bitmap == null) return false;
            }
            if (!active()) return false;
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.MIME_TYPE, animated ? sticker.mime_type : "image/png");
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, "Sticker-" + System.currentTimeMillis() + (video ? ".webm" : animated ? ".tgs" : ".png"));
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, (animated ? Environment.DIRECTORY_DOWNLOADS : Environment.DIRECTORY_PICTURES) + "/YGram Stickers");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            pending = resolver.insert(animated ? MediaStore.Downloads.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (pending == null) return false;
            try (OutputStream output = resolver.openOutputStream(pending, "w")) {
                if (output == null) return false;
                if (animated) {
                    try (java.io.FileInputStream input = new java.io.FileInputStream(file)) {
                        byte[] buffer = new byte[32768];
                        int n;
                        while ((n = input.read(buffer)) != -1) output.write(buffer, 0, n);
                    }
                } else if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) return false;
            }
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (!active() || resolver.update(pending, values, null, null) != 1) return false;
            pending = null;
            return true;
        } catch (IOException | RuntimeException ignored) {
            return false;
        } finally {
            if (bitmap != null) bitmap.recycle();
            if (pending != null) {
                try { resolver.delete(pending, null, null); } catch (RuntimeException ignored) {}
            }
        }
    }

    private void report(boolean success) {
        if (active()) Toast.makeText(ApplicationLoader.applicationContext,
                success ? (animated ? R.string.YGramAnimationSaved : R.string.YGramStickerSaved) : R.string.YGramStickerSaveFailed, Toast.LENGTH_SHORT).show();
    }
}
