package org.telegram.ui.ygram.wa;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.widget.LinearLayout;
import android.widget.Toast;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFileDrawable;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.RLottieNative;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.telegram.ui.ygram.wa.XgramWaStickerStore.*;

/** XGram's pack format, with Telegram Android's own cache and decoders. */
public final class PackExport {
    private static final AtomicBoolean busy = new AtomicBoolean();
    private final Activity activity;
    private final int account;
    private final long owner;
    private final TLRPC.TL_messages_stickerSet set;
    private String target;
    private final StickerParts sequence;
    private volatile boolean cancelled;
    private AlertDialog progress;

    private PackExport(Activity a, int slot, TLRPC.TL_messages_stickerSet set, String target) {
        activity = a;
        account = slot;
        owner = UserConfig.getInstance(slot).getClientUserId();
        this.set = set;
        sequence = new StickerParts(set.documents.size());
        this.target = target;
    }

    private static boolean shareable(int account, TLRPC.Document document) {
        return document != null && MessageObject.isStickerHasSet(document) && !MessageObject.isMaskDocument(document)
                && (!MessageObject.isPremiumSticker(document) || UserConfig.getInstance(account).isPremium())
                && ("image/webp".equals(document.mime_type) && MessageObject.isStickerDocument(document)
                    || MessageObject.isVideoStickerDocument(document)
                    || "application/x-tgsticker".equals(document.mime_type) && MessageObject.isAnimatedStickerDocument(document, true));
    }

    private static boolean eligible(int slot, TLRPC.TL_messages_stickerSet set) {
        if (slot != UserConfig.selectedAccount || set == null || set.set == null || set.set.emojis || set.set.masks) return false;
        for (TLRPC.Document doc : set.documents) {
            if (!shareable(slot, doc)) return false;
        }
        return true;
    }

    public static void choose(Activity a, int slot, TLRPC.TL_messages_stickerSet set) {
        if (a == null || a.isFinishing()) return;
        if (!eligible(slot, set)) {
            Toast.makeText(a, R.string.YGramUnavailablePack, Toast.LENGTH_LONG).show();
            return;
        }
        if (!StickerParts.supported(set.documents.size())) {
            Toast.makeText(a, R.string.YGramWALimit, Toast.LENGTH_LONG).show();
            return;
        }
        ArrayList<String> packages = new ArrayList<>(), names = new ArrayList<>();
        for (String pkg : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
            try {
                a.getPackageManager().getApplicationInfo(pkg, 0);
                packages.add(pkg);
                names.add(pkg.endsWith("w4b") ? "WhatsApp Business" : "WhatsApp");
            } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {}
        }
        if (packages.isEmpty()) {
            Toast.makeText(a, R.string.YGramWANone, Toast.LENGTH_LONG).show();
            return;
        }
        if (!(a instanceof org.telegram.ui.LaunchActivity) || a.isDestroyed()) return;
        new PackExport(a, slot, set, packages.get(0)).ask(packages, names);
    }

    private EditTextBoldCursor field(LinearLayout box, int hint, String text) {
        android.widget.TextView label = new android.widget.TextView(activity);
        label.setText(activity.getString(hint));
        label.setTextSize(14);
        label.setTextColor(Theme.getColor(Theme.key_dialogTextGray));
        label.setPadding(0, AndroidUtilities.dp(8), 0, 0);
        box.addView(label, -1, -2);
        EditTextBoldCursor input = new EditTextBoldCursor(activity);
        input.setId(android.view.View.generateViewId());
        label.setLabelFor(input.getId());
        input.setSingleLine(true);
        input.setTextSize(17);
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(110)});
        input.setText(text);
        box.addView(input, -1, AndroidUtilities.dp(50));
        return input;
    }

    private void ask(List<String> packages, List<String> names) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(24);
        box.setPadding(pad,0,pad,0);
        ArrayList<org.telegram.ui.Cells.RadioCell> radios = new ArrayList<>();
        for (int i = 0; i < packages.size(); i++) {
            org.telegram.ui.Cells.RadioCell row = new org.telegram.ui.Cells.RadioCell(activity, true, 0);
            int index = i;
            row.setText(names.get(i), target.equals(packages.get(i)), false);
            row.setOnClickListener(v -> {
                target = packages.get(index);
                for (org.telegram.ui.Cells.RadioCell cell : radios) cell.setChecked(cell == v, true);
            });
            box.addView(row, -1, -2);
            radios.add(row);
        }
        EditTextBoldCursor name = field(box, R.string.YGramWAPack, set.set.title);
        EditTextBoldCursor publisher = field(box, R.string.YGramWAPublisher, "YGram");
        AlertDialog form = new AlertDialog.Builder(activity).setBlurredBackground(false).setDimAlpha(0.18f).setTitle(activity.getString(R.string.YGramWA)).setView(box)
                .setNegativeButton(LocaleController.getString(R.string.Cancel), (dialog, which) -> dialog.dismiss())
                .setPositiveButton(LocaleController.getString(R.string.Next), (prompt, which) -> {
                    if (!active()) { prompt.dismiss(); return; }
                    String n = name.getText().toString().trim(), p = publisher.getText().toString().trim();
                    if (n.isEmpty() || p.isEmpty()) { (n.isEmpty() ? name : publisher).requestFocus(); return; }
                    prompt.dismiss();
                    if (!busy.compareAndSet(false, true)) {
                        Toast.makeText(activity, R.string.YGramWABusy, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    progress = new AlertDialog.Builder(activity).setBlurredBackground(false).setDimAlpha(0.18f).setTitle(activity.getString(R.string.YGramWA))
                            .setMessage(LocaleController.getString(R.string.Loading))
                            .setNegativeButton(LocaleController.getString(R.string.Cancel), (dialog,i) -> cancelled = true).create();
                    progress.setOnCancelListener(dialog -> cancelled = true);
                    progress.show();
                    new Thread(() -> run(n, p), "YGram sticker export").start();
                }).create();
        form.setDismissDialogByButtons(false);
        form.show();
    }

    private boolean active() {
        return !cancelled && !activity.isDestroyed() && !activity.isFinishing() && UserConfig.selectedAccount == account
                && owner != 0 && UserConfig.getInstance(account).getClientUserId() == owner;
    }

    private void check() throws InterruptedException {
        if (!active() || !eligible(account, set)) throw new InterruptedException();
    }

    private File obtain(TLRPC.Document doc) throws Exception {
        FileLoader loader = FileLoader.getInstance(account);
        File file = loader.getPathToAttach(doc);
        if (!file.isFile()) {
            AndroidUtilities.runOnUIThread(() -> { if (active()) loader.loadFile(doc, set, FileLoader.PRIORITY_LOW, 0); });
            for (int i = 0; i < 240 && !file.isFile(); i++) {
                check();
                Thread.sleep(250);
            }
        }
        if (!file.isFile() || file.length() > 8 * 1024 * 1024) throw new IOException();
        return file;
    }

    // Reuse only committed, complete packs from this account and this exact document order.
    private String signature(int start, int end, long version) {
        StringBuilder value = new StringBuilder().append(owner).append(':').append(version).append(':').append(set.set.hash);
        for (int i = start; i < end; i++) value.append(':').append(set.documents.get(i).id);
        return value.toString();
    }

    private List<Pack> cachedPacks(long id, String name, String publisher) {
        ArrayList<Pack> result = new ArrayList<>();
        android.content.SharedPreferences prefs = UserConfig.getInstance(account).getToolPreferences();
        for (int i = 0; i < sequence.count; i++) {
            int start = sequence.start(i), end = sequence.start(i + 1);
            boolean animated = false;
            for (int j = start; j < end; j++) animated |= animated(set.documents.get(j));
            String key = animated ? animatedIdentifier(id, i) : identifier(id, i);
            Pack pack = find(activity, key);
            String title = sequence.count == 1 ? name : name + " " + (i+1) + "/" + sequence.count;
            if (pack == null || !title.equals(pack.name) || !publisher.equals(pack.publisher)
                    || pack.stickers.length != end - start || pack.parts != sequence.count
                    || !signature(start, end, pack.version).equals(prefs.getString("wa:" + key, null))) return null;
            File dir = packDir(activity, key);
            if (new File(dir, TRAY_FILE).length() == 0) return null;
            for (Sticker sticker : pack.stickers) if (new File(dir, sticker.file).length() == 0) return null;
            result.add(pack);
        }
        return result;
    }

    private void run(String name, String publisher) {
        File staging = null;
        List<Pack> result = null;
        try {
            long id = set.set.id;
            check();
            result = cachedPacks(id, name, publisher);
            if (result != null) return;
            staging = newStagingDir(activity, id);
            ArrayList<Pack> packs = new ArrayList<>();
            ArrayList<File> dirs = new ArrayList<>();
            int total = set.documents.size(), parts = sequence.count;
            for (int i = 0; i < parts; i++) {
                int from = sequence.start(i), to = sequence.start(i + 1);
                boolean animated = false;
                for (int j = from; j < to; j++) animated |= animated(set.documents.get(j));
                String key = animated ? animatedIdentifier(id, i) : identifier(id, i);
                File dir = new File(staging, key);
                if (!dir.mkdir()) throw new IOException();
                dirs.add(dir);
                Sticker[] stickers = new Sticker[to-from];
                for (int j = from; j < to; j++) {
                    check();
                    String status = (j + 1) + " / " + total;
                    AndroidUtilities.runOnUIThread(() -> { if (active()) progress.setMessage(status); });
                    TLRPC.Document doc = set.documents.get(j);
                    File source = obtain(doc);
                    String filename = "s" + j + ".webp";
                    byte[] bytes;
                    File tray = j == from ? new File(dir, TRAY_FILE) : null;
                    if (animated(doc)) bytes = encode(source, doc, tray);
                    else {
                        byte[] raw = readFully(source);
                        if (tray != null) writeFully(tray, XgramWaStickerImages.toTray(raw));
                        bytes = XgramWaStickerImages.toSticker(raw);
                        if (animated) bytes = XgramWaAnimatedWebp.stillToAnimated(bytes, 512, 500);
                    }
                    writeFully(new File(dir, filename), bytes);
                    String emoji = null;
                    for (TLRPC.DocumentAttribute attr : doc.attributes) {
                        if (attr instanceof TLRPC.TL_documentAttributeSticker) emoji = attr.alt;
                    }
                    stickers[j-from] = new Sticker(filename, new String[]{android.text.TextUtils.isEmpty(emoji) ? "🙂" : emoji});
                }
                packs.add(new Pack(key, id, i, parts, parts == 1 ? name : name + " " + (i+1) + "/" + parts,
                        publisher, TRAY_FILE, 0, 0, stickers, animated));
            }
            check();
            result = commit(activity, id, packs, dirs);
            android.content.SharedPreferences.Editor cache = UserConfig.getInstance(account).getToolPreferences().edit();
            for (int i = 0; i < result.size(); i++) {
                Pack pack = result.get(i);
                cache.putString("wa:" + pack.identifier, signature(sequence.start(i), sequence.start(i + 1), pack.version));
            }
            cache.apply();
        } catch (Exception | OutOfMemoryError ignored) {
            // Never publish partially converted packs.
        } finally {
            if (staging != null) deleteRecursively(staging);
            busy.set(false);
            List<Pack> ready = result;
            AndroidUtilities.runOnUIThread(() -> finish(ready));
        }
    }

    private static boolean animated(TLRPC.Document doc) {
        return MessageObject.isAnimatedStickerDocument(doc, true) || MessageObject.isVideoStickerDocument(doc);
    }

    private byte[] encode(File file, TLRPC.Document doc, File tray) throws Exception {
        RLottieNative lottie = null;
        AnimatedFileDrawable video = null;
        Bitmap image = Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
        try {
            if (MessageObject.isVideoStickerDocument(doc)) video = new AnimatedFileDrawable(file,true,0,0,null,null,null,0,account,true,null);
            else lottie = RLottieNative.createFromFile(file.getAbsolutePath());
            int duration = Math.min(9900, video != null ? video.getDurationMs() : lottie.getFrameCount()*1000/Math.max(1,lottie.getFps()));
            if (duration < 16) throw new IOException();
            Canvas canvas = new Canvas(image);
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            for (int rate : new int[]{15, 10, 6, 3}) {
                ArrayList<XgramWaAnimatedWebp.Frame> frames = new ArrayList<>();
                int count = Math.max(2, rate * duration / 1000);
                for (int i = 0; i < count; i++) {
                    check();
                    if (video != null) {
                        Bitmap b = video.getFrameAtTime((long)i * duration / count, true);
                        if (b == null) throw new IOException();
                        image.eraseColor(0);
                        float s = 512f / Math.max(b.getWidth(), b.getHeight());
                        float x = b.getWidth()*s/2, y = b.getHeight()*s/2;
                        canvas.drawBitmap(b, null, new RectF(256-x,256-y,256+x,256+y), paint);
                        b.recycle();
                    } else if (lottie.getFrame(i*lottie.getFrameCount()/count, image, true) < 0) throw new IOException();
                    if (i == 0 && tray != null) writeFully(tray, XgramWaStickerImages.toTray(image));
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    image.compress(Bitmap.CompressFormat.WEBP, 30 + 3*rate, out);
                    byte[] chunks = XgramWaAnimatedWebp.readStill(out.toByteArray(), out.size()).data;
                    frames.add(new XgramWaAnimatedWebp.Frame(chunks,0,0,512,512,Math.max(16,duration/count),true,false));
                    if (XgramWaAnimatedWebp.fileBytes(frames) >= 500*1024) break;
                    if (i == count-1) return XgramWaAnimatedWebp.build(frames,512,512);
                }
            }
            throw new IOException();
        } finally {
            image.recycle();
            if (video != null) video.recycle();
            if (lottie != null) lottie.recycle();
        }
    }

    private void finish(List<Pack> packs) {
        if (!activity.isDestroyed()) progress.dismiss();
        if (!active()) return;
        if (packs == null || packs.size() != sequence.count) Toast.makeText(activity,R.string.YGramWAError,Toast.LENGTH_LONG).show();
        else {
            pending = packs;
            open(packs.get(0));
        }
    }

    private List<Pack> pending;
    public static final int REQUEST = 18731;

    public void returned(int result) {
        if (!active() || pending == null || sequence.current() >= pending.size()) return;
        if (result == Activity.RESULT_OK) {
            next(true);
            return;
        }
        // Some clients return CANCELLED for a pack that was previously installed.
        Pack pack = pending.get(sequence.current());
        new Thread(() -> {
            android.net.Uri uri = new android.net.Uri.Builder().scheme("content")
                    .authority(target + ".provider.sticker_whitelist_check").appendPath("is_whitelisted")
                    .appendQueryParameter("authority", authority(activity))
                    .appendQueryParameter("identifier", pack.identifier).build();
            try (android.database.Cursor cursor = activity.getContentResolver().query(uri,null,null,null,null)) {
                boolean installed = cursor != null && cursor.moveToFirst() && cursor.getInt(cursor.getColumnIndexOrThrow("result")) == 1;
                AndroidUtilities.runOnUIThread(() -> next(installed));
            } catch (RuntimeException ignored) {
                AndroidUtilities.runOnUIThread(() -> next(false));
            }
        }, "YGram sticker status").start();
    }

    private void next(boolean accepted) {
        if (!active() || !sequence.advance(accepted)) return;
        int position = sequence.current();
        AndroidUtilities.runOnUIThread(() -> open(pending.get(position)),350);
    }

    private void open(Pack pack) {
        if (!active() || !eligible(account, set)) {
            Toast.makeText(activity, R.string.YGramUnavailablePack, Toast.LENGTH_LONG).show();
            return;
        }
        if (!active()) return;
        try {
            org.telegram.ui.LaunchActivity host = (org.telegram.ui.LaunchActivity) activity;
            host.pendingStickerTransfer = this;
            host.startActivityForResult(new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").setPackage(target)
                    .putExtra("sticker_pack_authority", authority(activity)).putExtra("sticker_pack_id", pack.identifier)
                    .putExtra("sticker_pack_name", pack.name), REQUEST);
        } catch (RuntimeException e) {
            ((org.telegram.ui.LaunchActivity)activity).pendingStickerTransfer = null;
            Toast.makeText(activity, R.string.YGramWANone, Toast.LENGTH_LONG).show();
        }
    }
}
