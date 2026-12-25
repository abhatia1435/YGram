package org.telegram.ui.ygram;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.ygram.YGramOption;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.ThemeActivity;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.messenger.ygram.YGramOption.*;

public final class PhaseTools {
    private static final int READ = 5126, WRITE = 5127;
    private static final Map<YGramOption,Integer> PORTABLE = new LinkedHashMap<>();
    static {
        PORTABLE.put(EXTRA_HAPTICS, R.string.YGramHaptics);
        PORTABLE.put(OUTGOING_REPLY, R.string.YGramOutgoingReply);
        PORTABLE.put(WIFI_ORIGINAL, R.string.YGramWifiOriginal);
        PORTABLE.put(HIDE_CAMERA_TILE, R.string.YGramHideCamera);
        PORTABLE.put(RESUME_TOPIC, R.string.YGramResumeTopic);
        PORTABLE.put(SHOW_SECONDS, R.string.YGramShowSeconds);
        PORTABLE.put(HIDE_STORIES, R.string.YGramHideStories);
        PORTABLE.put(FADE_STICKER_TIME, R.string.YGramFadeStickerTime);
        PORTABLE.put(STOP_CHANNEL_JUMP, R.string.YGramStopChannelJump);
        PORTABLE.put(STOP_VOICE_AUTOPLAY, R.string.YGramStopVoiceAutoplay);
        PORTABLE.put(PAUSE_VOICE_BACKGROUND, R.string.YGramPauseVoice);
        PORTABLE.put(MENU_SAVE, R.string.YGramSaveMessage);
        PORTABLE.put(MENU_COPY_PHOTO, R.string.YGramCopyPhoto);
        PORTABLE.put(MENU_SELECT, R.string.YGramSelectText);
        PORTABLE.put(SAVED_SWIPE, R.string.YGramSavedSwipe);
        PORTABLE.put(QUICK_FORWARD, R.string.YGramQuickForward);
    }
    public static void transfer(ThemeActivity f) {
        f.showDialog(new AlertDialog.Builder(f.getParentActivity(), f.getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f)
            .setTitle(ApplicationLoader.applicationContext.getString(R.string.YGramTransferPrefs))
            .setItems(new CharSequence[]{ApplicationLoader.applicationContext.getString(R.string.YGramPrefsOut),ApplicationLoader.applicationContext.getString(R.string.YGramPrefsIn)}, (d,i) -> {
                Intent intent = new Intent(i==0 ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
                if (i==0) intent.putExtra(Intent.EXTRA_TITLE,"YGram-preferences.json");
                try { f.startActivityForResult(intent,i==0 ? WRITE : READ); }
                catch (android.content.ActivityNotFoundException ex) { notice(R.string.YGramPrefsError); }
            }).create());
    }
    private static void notice(int id) {
        AndroidUtilities.runOnUIThread(() -> Toast.makeText(ApplicationLoader.applicationContext, id, Toast.LENGTH_SHORT).show());
    }
    public static void result(ThemeActivity f, int request, Uri uri, Runnable refresh) {
        if (request!=READ && request!=WRITE || uri==null || !"content".equals(uri.getScheme())) return;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                android.content.ContentResolver resolver = ApplicationLoader.applicationContext.getContentResolver();
                if (request==WRITE) {
                    JSONObject data = new JSONObject().put("ygram",1);
                    for (YGramOption opt : PORTABLE.keySet()) data.put(opt.key,opt.enabled());
                    try (OutputStream stream = resolver.openOutputStream(uri,"wt")) {
                        stream.write(data.toString(2).getBytes("UTF-8"));
                    }
                    notice(R.string.YGramPrefsSuccess);
                    return;
                }
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (InputStream stream = resolver.openInputStream(uri)) {
                    byte[] buf = new byte[2048];
                    int count;
                    while ((count=stream.read(buf))>0) {
                        if (count+bytes.size()>16384) throw new java.io.IOException();
                        bytes.write(buf,0,count);
                    }
                }
                JSONObject data = new JSONObject(bytes.toString("UTF-8"));
                if (!Integer.valueOf(1).equals(data.opt("ygram"))) throw new IllegalArgumentException();
                // Ignore retired booleans in version 1 backups without accepting arbitrary keys.
                for (String key : new String[]{"ygram_calculator", "ygram_units", "ygram_time_zones"}) {
                    if (data.opt(key) instanceof Boolean) data.remove(key);
                }
                Map<YGramOption,Boolean> changes = new LinkedHashMap<>();
                for (YGramOption opt : PORTABLE.keySet()) {
                    if (!data.has(opt.key)) continue;
                    Object val = data.get(opt.key);
                    if (!(val instanceof Boolean)) throw new IllegalArgumentException();
                    changes.put(opt,(Boolean)val);
                }
                if (changes.isEmpty() || data.length()!=changes.size()+1) throw new IllegalArgumentException();
                AndroidUtilities.runOnUIThread(() -> {
                    if (f.isFinished || f.getParentActivity() == null || f.getParentLayout() == null
                            || f.getParentLayout().getLastFragment() != f) return;
                    StringBuilder preview = new StringBuilder(ApplicationLoader.applicationContext.getString(R.string.YGramPrefsSummary));
                    for (YGramOption opt : changes.keySet()) preview.append("\n").append(changes.get(opt)?"✓ ":"○ ").append(ApplicationLoader.applicationContext.getString(PORTABLE.get(opt)));
                    f.showDialog(new AlertDialog.Builder(f.getParentActivity(), f.getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f)
                            .setTitle(ApplicationLoader.applicationContext.getString(R.string.YGramPrefsIn)).setMessage(preview)
                            .setNegativeButton(getString(R.string.Cancel),null)
                            .setPositiveButton(getString(R.string.Apply),(d,i)->{
                                SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
                                for (YGramOption opt : changes.keySet()) {
                                    opt.set(changes.get(opt));
                                    editor.putBoolean(opt.key, opt.enabled());
                                }
                                editor.apply();
                                refresh.run();
                                notice(R.string.YGramPrefsSuccess);
                            }).create());
                });
            } catch (Exception e) { notice(R.string.YGramPrefsError); }
        });
    }
}
