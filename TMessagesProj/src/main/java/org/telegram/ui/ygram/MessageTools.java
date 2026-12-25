package org.telegram.ui.ygram;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;

import java.io.File;

public final class MessageTools {
    private MessageTools() {}

    public static boolean canKeep(TLRPC.Message m) {
        if (m == null || m.id <= 0 || m.noforwards || m.ttl_period > 0 || m instanceof TLRPC.TL_message_secret
                || m instanceof TLRPC.TL_messageEmpty || MessageObject.isEphemeral(m) || MessageObject.isSecretMedia(m)) return false;
        if (m.media != null && !m.media.extended_media.isEmpty()) return false;
        TLRPC.MessageMedia media = MessageObject.getMedia(m);
        return media == null || media.ttl_seconds == 0 && !(media instanceof TLRPC.TL_messageMediaPaidMedia);
    }

    public static void select(ChatActivity chat, String text) {
        if (TextUtils.isEmpty(text) || chat.getContext() == null) return;
        Context context = chat.getContext();
        ScrollView scroll = new ScrollView(context);
        TextView body = new TextView(context);
        int pad = AndroidUtilities.dp(22);
        body.setPadding(pad, 0, pad, pad);
        body.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, chat.getResourceProvider()));
        body.setTextSize(17);
        body.setTextIsSelectable(true);
        body.setText(text);
        scroll.addView(body);
        chat.showDialog(new AlertDialog.Builder(context, chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                .setTitle(context.getString(R.string.YGramSelectText)).setView(scroll)
                .setPositiveButton(context.getString(R.string.Close), null).create());
    }

    public static boolean localTools(ChatActivity chat) {
        return org.telegram.messenger.ygram.YGramOption.PRIVATE_TOOLS.enabled()
                || chat.getCurrentChat() != null && org.telegram.messenger.ChatObject.isPublic(chat.getCurrentChat());
    }

    public static boolean photoCopyAllowed(MessageObject item) {
        return org.telegram.messenger.ygram.YGramOption.MENU_COPY_PHOTO.enabled() && photoExportAllowed(item);
    }

    public static boolean photoExportAllowed(MessageObject item) {
        if (item == null || item.currentAccount != UserConfig.selectedAccount) return false;
        long dialog = item.getDialogId();
        if (dialog == 0 || dialog == org.telegram.messenger.UserObject.VERIFY
                || org.telegram.messenger.DialogObject.isEncryptedDialog(dialog)) return false;
        org.telegram.messenger.MessagesController controller = org.telegram.messenger.MessagesController.getInstance(item.currentAccount);
        if (controller.isPeerNoForwards(dialog)) return false;
        if (org.telegram.messenger.ygram.YGramOption.PRIVATE_TOOLS.enabled()) return true;
        TLRPC.Chat chat = dialog < 0 ? controller.getChat(-dialog) : null;
        return chat != null && org.telegram.messenger.ChatObject.isPublic(chat);
    }

    public static boolean staticPhoto(MessageObject item) {
        if (item == null || item.messageOwner == null || item.isVideo() || item.isGif() || item.isLivePhoto()
                || item.isHiddenSensitive() || item.hasMediaSpoilers() || item.isPaidSuggestedPostProtected()
                || item.isSponsored() || item.needDrawBluredPreview() || !canKeep(item.messageOwner)) return false;
        return item.type == MessageObject.TYPE_PHOTO || item.type == MessageObject.TYPE_TEXT && isWebPhoto(item);
    }

    public static boolean isWebPhoto(MessageObject item) {
        TLRPC.MessageMedia media = item.messageOwner.media;
        return media instanceof TLRPC.TL_messageMediaWebPage && media.webpage != null
                && media.webpage.photo != null && media.webpage.document == null;
    }

    public static boolean isPhotoPreview(MessageObject item) {
        return item.isWebpage() || item.isRepostPreview || item.type == MessageObject.TYPE_PHOTO && item.messageOwner.post;
    }

    public static TLRPC.PhotoSize fullPhotoSize(MessageObject item) {
        return FileLoader.getClosestPhotoSizeWithSize(item.photoThumbs, AndroidUtilities.getPhotoSize(true), false, null, true);
    }

    // Resolve on a worker. Web previews use the viewer's full size in cache,
    // while getPathToMessage can select a smaller web image in the media directory.
    public static File fullPhotoFile(MessageObject item) {
        FileLoader loader = FileLoader.getInstance(item.currentAccount);
        TLRPC.PhotoSize size = fullPhotoSize(item);
        if (size == null || size.location == null) {
            return item.isWebpage() ? new File("") : loader.getPathToMessage(item.messageOwner);
        }
        boolean cache = item.isWebpage() || size.size == 0;
        File file = cache ? loader.getPathToAttach(size, true) : loader.getPathToMessage(item.messageOwner);
        if (file.isFile() && file.length() > 0) return file;
        // A previous load may have used the opposite cache type. Keep the exact size.
        return loader.getPathToAttach(size, !cache);
    }

    public static void copyPhoto(org.telegram.ui.ActionBar.BaseFragment chat, MessageObject item) {
        if (chat == null || !photoCopyAllowed(item) || !staticPhoto(item)
                || chat.getCurrentAccount() != item.currentAccount) return;
        int account = item.currentAccount;
        long owner = UserConfig.getInstance(account).getClientUserId();
        Context app = ApplicationLoader.applicationContext;
        Utilities.globalQueue.postRunnable(() -> {
            Uri uri = null;
            try {
                File photo = fullPhotoFile(item);
                if (photo.isFile() && photo.length() > 0) {
                    uri = FileProvider.getUriForFile(app, ApplicationLoader.getApplicationId() + ".provider", photo);
                }
            } catch (RuntimeException unavailable) {
                // Only expose a provider-backed image. Never log a local path or fall back to file://.
            }
            Uri result = uri;
            AndroidUtilities.runOnUIThread(() -> {
                if (chat.getParentActivity() == null || chat.isPaused()
                        || chat.getMessagesController().isPeerNoForwards(item.getDialogId())
                        || chat instanceof ChatActivity && ((ChatActivity) chat).isPeerNoForwards()
                        || UserConfig.selectedAccount != account || UserConfig.getInstance(account).getClientUserId() != owner
                        || chat instanceof ChatActivity && ((ChatActivity) chat).getDialogId() != item.getDialogId()
                        || !photoCopyAllowed(item) || !staticPhoto(item)) return;
                if (result != null) {
                    try {
                        ClipboardManager clipboard = (ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE);
                        clipboard.setPrimaryClip(ClipData.newUri(app.getContentResolver(), "Photo", result));
                        BulletinFactory.of(chat).createCopyBulletin(app.getString(R.string.YGramCopyReady)).show();
                        return;
                    } catch (RuntimeException error) {
                        BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.ErrorOccurred)).show();
                        return;
                    }
                }
                BulletinFactory.of(chat).createErrorBulletin(app.getString(R.string.YGramCopyFailed)).show();
            });
        });
    }
}
