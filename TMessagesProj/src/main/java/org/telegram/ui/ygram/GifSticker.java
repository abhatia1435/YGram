package org.telegram.ui.ygram;

import android.app.Activity;
import android.widget.Toast;
import org.telegram.messenger.*;
import org.telegram.messenger.video.WebmEncoder;
import org.telegram.tgnet.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ChatActivity;
import java.io.File;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** One-shot conversion from the GIF keyboard. The chat composer owns sending. */
public final class GifSticker implements NotificationCenter.NotificationCenterDelegate {
    public interface Send { void send(TLRPC.Document doc); }
    private final ChatActivity chat;
    private final Activity a;
    private final int account;
    private final BatchGuard guard;
    private final long user;
    private final TLRPC.Document gif;
    private final long dialog;
    private final Send send;
    private Runnable batchFailure;
    private String downloadName;
    static Runnable convertForPack(ChatActivity chat, TLRPC.Document gif, Send onReady, Runnable failure) {
        GifSticker job = new GifSticker(chat, gif, onReady);
        job.batchFailure = failure;
        if (!job.valid()) { failure.run(); return null; }
        job.encode();
        return job.cancel;
    }
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private AlertDialog progress;
    private File out;
    private int request;
    private final Runnable timeout = () -> finish(true);
    private final Runnable cancel = () -> finish(false);

    private GifSticker(ChatActivity chat, TLRPC.Document gif, Send send) {
        this.chat = chat;
        this.gif = gif;
        dialog = chat.getDialogId();
        this.send = send;
        account = chat.getCurrentAccount();
        guard = new BatchGuard(account);
        user = chat.getUserConfig().getClientUserId();
        a = chat.getParentActivity();
    }

    public static void start(ChatActivity chat, TLRPC.Document gif, Send send) {
        GifSticker job = new GifSticker(chat,gif,send);
        if (!job.valid() || !job.guard.ready() || !chat.beginStickerOperation(job.cancel)) return;
        job.encode();
    }

    private boolean valid() {
        return !cancelled.get() && a != null && !a.isDestroyed() && chat.getParentActivity() == a && !chat.isPaused()
                && gif != null && dialog == chat.getDialogId() && UserConfig.selectedAccount == account
                && user == chat.getUserConfig().getClientUserId() && (chat.getCurrentChat() == null || ChatObject.canSendStickers(chat.getCurrentChat()));
    }

    private void encode() {
        if (!valid()) return;
        FileLoader loader = FileLoader.getInstance(account);
        if (batchFailure == null) {
            progress = new AlertDialog(a, AlertDialog.ALERT_TYPE_SPINNER, chat.getResourceProvider());
            progress.setOnCancelListener(d -> finish(false));
            progress.showDelayed(180);
        }
        AndroidUtilities.runOnUIThread(timeout, 120000);
        File source = loader.getPathToAttach(gif);
        if (!source.isFile()) source = loader.getPathToAttach(gif, true);
        if (source.isFile()) {
            convert(source);
            return;
        }
        NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.fileLoaded);
        NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.fileLoadFailed);
        downloadName = FileLoader.getAttachFileName(gif);
        loader.loadFile(gif, "gif", FileLoader.PRIORITY_NORMAL, 0);
    }

    private void stopWaiting() {
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.fileLoaded);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.fileLoadFailed);
    }

    private void convert(File source) {
        out = new File(a.getCacheDir(), UUID.randomUUID() + ".webm");
        new Thread(() -> {
            boolean ok = false;
            try {
                if (!cancelled.get()) ok = WebmEncoder.encodeGifSticker(source, out, account, cancelled);
            } catch (RuntimeException | OutOfMemoryError ignored) {}
            boolean encoded = ok;
            AndroidUtilities.runOnUIThread(() -> {
                if (!valid() || !encoded) { finish(true); out.delete(); return; }
                NotificationCenter.getInstance(account).addObserver(this,NotificationCenter.fileUploaded);
                NotificationCenter.getInstance(account).addObserver(this,NotificationCenter.fileUploadFailed);
                FileLoader.getInstance(account).uploadFile(out.getAbsolutePath(),false,true,ConnectionsManager.FileTypeFile);
            });
        },"YGram GIF conversion").start();
    }

    @Override public void didReceivedNotification(int id,int slot,Object... args) {
        if (account != slot || cancelled.get() || args.length == 0) return;
        if (id == NotificationCenter.fileLoaded || id == NotificationCenter.fileLoadFailed) {
            if (!args[0].equals(downloadName) || out != null) return;
            stopWaiting();
            if (id == NotificationCenter.fileLoaded && valid() && args.length > 1 && args[1] instanceof File)
                convert((File) args[1]);
            else finish(true);
            return;
        }
        if (out == null || !out.getAbsolutePath().equals(args[0])) return;
        if (id == NotificationCenter.fileUploadFailed || !valid()) { finish(true); return; }
        TLRPC.TL_messages_uploadMedia req = new TLRPC.TL_messages_uploadMedia();
        req.peer = new TLRPC.TL_inputPeerSelf();
        req.media = new TLRPC.TL_inputMediaUploadedDocument();
        req.media.file = (TLRPC.InputFile) args[1];
        req.media.mime_type = "video/webm";
        TLRPC.DocumentAttribute attr = new TLRPC.TL_documentAttributeSticker();
        attr.alt = batchFailure == null ? "" : "🎥";
        attr.stickerset = new TLRPC.TL_inputStickerSetEmpty();
        req.media.attributes.add(attr);
        request = chat.getConnectionsManager().sendRequest(req,(res,error) -> AndroidUtilities.runOnUIThread(() -> {
            guard.error(error);
            if (valid() && res instanceof TLRPC.TL_messageMediaDocument) deliver(((TLRPC.TL_messageMediaDocument)res).document);
            else finish(true);
        }));
    }

    private void deliver(TLRPC.Document sticker) {
        boolean ready = valid() && sticker != null;
        request = 0;
        finish(!ready);
        if (ready) send.send(sticker);
    }

    private void finish(boolean error) {
        if (cancelled.getAndSet(true)) return;
        chat.endStickerOperation(cancel);
        AndroidUtilities.cancelRunOnUIThread(timeout);
        stopWaiting();
        NotificationCenter.getInstance(account).removeObserver(this,NotificationCenter.fileUploaded);
        NotificationCenter.getInstance(account).removeObserver(this,NotificationCenter.fileUploadFailed);
        if (request != 0) chat.getConnectionsManager().cancelRequest(request,true);
        if (out != null) {
            FileLoader.getInstance(account).cancelFileUpload(out.getAbsolutePath(),false);
            out.delete();
        }
        if (progress != null) progress.dismiss();
        if (error && batchFailure != null) { batchFailure.run(); return; }
        if (error && !a.isDestroyed()) Toast.makeText(a,R.string.YGramGifError,Toast.LENGTH_LONG).show();
    }
}
