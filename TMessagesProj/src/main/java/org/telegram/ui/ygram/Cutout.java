package org.telegram.ui.ygram;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.net.Uri;
import android.provider.MediaStore;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions;
import org.telegram.messenger.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import java.io.*;
import java.util.concurrent.atomic.AtomicInteger;

/** On-device subject mask. Keep edits independent of Telegram's source file and media cache. */
public final class Cutout {
    public interface Allowed { boolean check(); }

    public static void show(Activity a, MessageObject photo, Allowed allowed) {
        show(a, () -> FileLoader.getInstance(photo.currentAccount).getPathToMessage(photo.messageOwner), allowed);
    }

    public interface Source { File file(); }

    public static void show(Activity a, Source input, Allowed allowed) {
        AlertDialog loading = new AlertDialog.Builder(a).setBlurredBackground(false).setDimAlpha(0.18f).setTitle(a.getString(R.string.YGramCut))
                .setMessage(LocaleController.getString(R.string.Loading))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null).show();
        Utilities.globalQueue.postRunnable(() -> {
            File file = input.file();
            Bitmap src = ImageLoader.loadBitmap(file.getAbsolutePath(), null, 1600,1600,true);
            AndroidUtilities.runOnUIThread(() -> {
                if (!loading.isShowing() || !allowed.check()) { loading.dismiss(); return; }
                try {
                    if (src == null) throw new IllegalStateException();
                    SubjectSegmenter client = SubjectSegmentation.getClient(new SubjectSegmenterOptions.Builder()
                            .enableForegroundConfidenceMask().build());
                    client.process(InputImage.fromBitmap(src,0)).addOnCompleteListener(task -> {
                        client.close();
                        if (!loading.isShowing()) return;
                        loading.dismiss();
                        if (!allowed.check()) return;
                        if (!task.isSuccessful() || task.getResult().getForegroundConfidenceMask() == null) {
                            Toast.makeText(a,R.string.YGramCutError,Toast.LENGTH_LONG).show();
                            return;
                        }
                        float[] mask = new float[src.getWidth()*src.getHeight()];
                        java.nio.FloatBuffer confidence = task.getResult().getForegroundConfidenceMask();
                        confidence.rewind();
                        if (confidence.remaining() < mask.length) {
                            Toast.makeText(a,R.string.YGramCutError,Toast.LENGTH_LONG).show();
                            return;
                        }
                        confidence.get(mask);
                        preview(a,src,mask,allowed);
                    });
                } catch (RuntimeException e) {
                    loading.dismiss();
                    Toast.makeText(a,R.string.YGramCutError,Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private static void preview(Activity a, Bitmap src, float[] mask, Allowed allowed) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int padding = AndroidUtilities.dp(20);
        box.setPadding(padding,0,padding,0);
        ImageView image = new ImageView(a);
        image.setBackgroundColor(0xff858585);
        box.addView(image,-1,Math.min(AndroidUtilities.dp(300),AndroidUtilities.displaySize.y/2));
        TextView title = new TextView(a);
        title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        box.addView(title);
        SeekBar slider = new SeekBar(a);
        slider.setContentDescription(a.getString(R.string.YGramCutInfo));
        box.addView(slider,-1,AndroidUtilities.dp(44));
        AtomicInteger version = new AtomicInteger();
        Bitmap[] result = new Bitmap[1];
        AlertDialog dialog = new AlertDialog.Builder(a).setBlurredBackground(false).setDimAlpha(0.18f).setTitle(a.getString(R.string.YGramCut)).setView(box)
                .setNegativeButton(LocaleController.getString(R.string.Cancel),null)
                .setPositiveButton(a.getString(R.string.YGramCutSave),(d,w) -> {
                    Bitmap out = result[0];
                    if (out != null && allowed.check()) Utilities.globalQueue.postRunnable(() -> save(a,out));
                }).show();
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar,int p,boolean touch) {
                title.setText(a.getString(R.string.YGramCutInfo) + "  " + p + "%");
                int v = version.incrementAndGet();
                dialog.getButton(-1).setEnabled(false);
                Utilities.globalQueue.postRunnable(() -> {
                    if (v != version.get()) return;
                    int w = src.getWidth(), h = src.getHeight();
                    int[] pixels = new int[w*h];
                    src.getPixels(pixels,0,w,0,0,w,h);
                    boolean visible = false;
                    for (int i=0; i<pixels.length; i++) {
                        float alpha = Math.max(0f,Math.min(1f, (mask[i] - p*.009f)*10f));
                        visible |= alpha > .5f;
                        pixels[i] = (pixels[i] & 0xffffff) | ((int)((pixels[i] >>> 24)*alpha) << 24);
                    }
                    Bitmap out = visible ? Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888) : null;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (v != version.get() || !dialog.isShowing()) return;
                        result[0] = out;
                        image.setImageBitmap(out);
                        dialog.getButton(-1).setEnabled(out != null);
                        if (out == null) title.setText(R.string.YGramCutError);
                    });
                }, 90);
            }
        });
        slider.setProgress(50);
    }

    private static void save(Activity a, Bitmap out) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME,"YGram-"+System.currentTimeMillis()+".png");
        values.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/YGram");
            values.put(MediaStore.Images.Media.IS_PENDING,1);
        }
        Uri uri = null;
        try {
            uri = a.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            if (uri == null) throw new IOException();
            try (OutputStream stream = a.getContentResolver().openOutputStream(uri)) {
                if (stream == null || !out.compress(Bitmap.CompressFormat.PNG,100,stream)) throw new IOException();
            }
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                values.clear();
                values.put(MediaStore.Images.Media.IS_PENDING,0);
                a.getContentResolver().update(uri,values,null,null);
            }
            AndroidUtilities.runOnUIThread(() -> Toast.makeText(a,R.string.YGramCutDone,Toast.LENGTH_SHORT).show());
        } catch (Exception e) {
            if (uri != null) try { a.getContentResolver().delete(uri,null,null); } catch (RuntimeException ignored) {}
            AndroidUtilities.runOnUIThread(() -> Toast.makeText(a,R.string.ErrorOccurred,Toast.LENGTH_LONG).show());
        }
    }
}
