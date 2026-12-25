package org.telegram.ui.ygram;

import android.content.SharedPreferences;
import android.widget.Toast;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ChatActivity;
import java.util.*;

public final class PhotoTimer {
    private static final Map<String, Runnable> jobs = new HashMap<>();

    private static String key(MessageObject item) {
        return "photo:" + UserConfig.getInstance(item.currentAccount).getClientUserId() + ":" + item.getDialogId() + ":" + item.getId();
    }

    public static boolean pending(MessageObject item) {
        return UserConfig.getInstance(item.currentAccount).getToolPreferences().contains(key(item));
    }

    public static void choose(ChatActivity chat, MessageObject item) {
        String key = key(item);
        SharedPreferences prefs = chat.getUserConfig().getToolPreferences();
        if (pending(item)) {
            if (inFlight.contains(key)) {
                Toast.makeText(ApplicationLoader.applicationContext, R.string.YGramAlreadyDeleting, Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().remove(key).apply();
            Runnable old = jobs.remove(key);
            if (old != null) AndroidUtilities.cancelRunOnUIThread(old);
            return;
        }
        android.app.Activity a = chat.getParentActivity();
        int[] seconds = {10,30,60,300};
        CharSequence[] labels = new CharSequence[seconds.length];
        for (int i=0; i<labels.length; i++) labels[i] = LocaleController.formatTTLString(seconds[i]);
        chat.showDialog(new AlertDialog.Builder(a,chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f).setTitle(a.getString(R.string.YGramDeleteTimer))
                .setItems(labels, (d,i) -> chat.showDialog(new AlertDialog.Builder(a,chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                        .setTitle(a.getString(R.string.YGramDeleteTimer)).setMessage(a.getString(R.string.YGramTimerInfo,seconds[i]))
                        .setNegativeButton(LocaleController.getString(R.string.Cancel),null)
                        .setPositiveButton(a.getString(R.string.YGramTimerStart),(dialog,w) -> {
                            if (!key.equals(key(item)) || item.deleted || chat.isPaused()) return;
                            long time = System.currentTimeMillis() + seconds[i]*1000L;
                            prefs.edit().putLong(key,time).apply();
                            schedule(item.currentAccount,key,time);
                            Toast.makeText(a,R.string.YGramTimerStarted,Toast.LENGTH_SHORT).show();
                        }).create())).create());
    }

    public static void pick(ChatActivity chat, Utilities.Callback<Integer> picked) {
        android.app.Activity a = chat.getParentActivity();
        if (a == null || a.isFinishing()) return;
        int[] seconds = {0, 10, 30, 60, 300};
        CharSequence[] labels = new CharSequence[seconds.length];
        labels[0] = LocaleController.getString(R.string.TimerPeriodPhotoKeep);
        for (int i = 1; i < labels.length; i++) labels[i] = LocaleController.formatTTLString(seconds[i]);
        new AlertDialog.Builder(a, chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f).setTitle(a.getString(R.string.YGramDeleteTimer))
                .setItems(labels, (d, i) -> {
                    if (i == 0) {
                        picked.run(0);
                        return;
                    }
                    new AlertDialog.Builder(a, chat.getResourceProvider()).setBlurredBackground(false).setDimAlpha(0.18f)
                            .setTitle(a.getString(R.string.YGramDeleteTimer))
                            .setMessage(a.getString(R.string.YGramTimerBefore, seconds[i]))
                            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                            .setPositiveButton(LocaleController.getString(R.string.OK), (dialog, w) -> picked.run(seconds[i])).show();
                }).show();
    }

    // Only a server acknowledgement gives us an ID that can be revoked.
    public static void sent(int account, TLRPC.Message message) {
        if (message.params == null || message.id <= 0 || message.dialog_id >= 0 || !message.out) return;
        String value = message.params.remove("yg_delete_after");
        if (value == null || !value.matches("10|30|60|300")) return;
        UserConfig config = UserConfig.getInstance(account);
        String key = "photo:" + config.getClientUserId() + ":" + message.dialog_id + ":" + message.id;
        long time = System.currentTimeMillis() + Integer.parseInt(value) * 1000L;
        config.getToolPreferences().edit().putLong(key, time).apply();
        schedule(account, key, time);
    }

    public static void restore(int account) {
        UserConfig config = UserConfig.getInstance(account);
        String failure = "timed_failure_" + config.getClientUserId();
        if (UserConfig.selectedAccount == account && config.getToolPreferences().getBoolean(failure, false)) {
            config.getToolPreferences().edit().remove(failure).apply();
            AndroidUtilities.runOnUIThread(() -> Toast.makeText(ApplicationLoader.applicationContext,
                    R.string.YGramTimerFailed, Toast.LENGTH_LONG).show());
        }
        for (Map.Entry<String,?> entry : config.getToolPreferences().getAll().entrySet()) {
            if (entry.getKey().startsWith("photo:" + config.getClientUserId() + ":") && entry.getValue() instanceof Long)
                schedule(account,entry.getKey(),(long)entry.getValue());
        }
    }

    // Keep the foreground deadline precise. The system job is a best-effort backup
    // for process death. Never re-use a timer after logout or cancellation.
    public static final class Wake extends android.app.job.JobService {
        @Override public boolean onStartJob(android.app.job.JobParameters params) {
            ApplicationLoader.postInitApplication();
            android.os.PersistableBundle extras = params.getExtras();
            int slot = extras.getInt("slot", -1);
            String key = extras.getString("key");
            long time = extras.getLong("time");
            if (slot < 0 || slot >= UserConfig.MAX_ACCOUNT_COUNT || key == null) return false;
            UserConfig config = UserConfig.getInstance(slot);
            if (!config.isClientActivated() || !key.startsWith("photo:" + config.getClientUserId() + ":")
                    || config.getToolPreferences().getLong(key, 0) != time) return false;
            if (inFlight.contains(key)) return false;
            Runnable old = jobs.remove(key);
            if (old != null) AndroidUtilities.cancelRunOnUIThread(old);
            schedule(slot, key, time, false);
            // Allow the storage lookup and server acknowledgement to complete.
            AndroidUtilities.runOnUIThread(() -> jobFinished(params,
                    config.getToolPreferences().getLong(key, 0) == time), 10000);
            return true;
        }

        @Override public boolean onStopJob(android.app.job.JobParameters params) {
            return true;
        }
    }

    private static void schedule(int slot, String key, long time) {
        schedule(slot, key, time, true);
    }

    private static final java.util.HashSet<String> inFlight = new java.util.HashSet<>();

    private static void schedule(int slot, String key, long time, boolean backup) {
        if (jobs.containsKey(key) || inFlight.contains(key)) return;
        String[] parts = key.split(":");
        if (parts.length != 4) return;
        long user = Long.parseLong(parts[1]), dialog = Long.parseLong(parts[2]);
        int id = Integer.parseInt(parts[3]);
        Runnable job = () -> {
            MessagesStorage storage = MessagesStorage.getInstance(slot);
            storage.getStorageQueue().postRunnable(() -> {
                TLRPC.Chat cached = storage.getChat(-dialog);
                AndroidUtilities.runOnUIThread(() -> {
                    UserConfig config = UserConfig.getInstance(slot);
                    SharedPreferences prefs = config.getToolPreferences();
                    if (config.getClientUserId() != user || prefs.getLong(key,0) != time) {
                        if (!prefs.contains(key) && config.getClientUserId() == user) jobs.remove(key);
                        return;
                    }
                    jobs.remove(key);
                    if (!inFlight.add(key)) return;
                    MessagesController controller = MessagesController.getInstance(slot);
                    if (controller.getChat(-dialog) == null && cached != null) controller.putChat(cached,true);
                    controller.requestTimedPhotoDeletion(dialog, id, user, ok -> {
                        inFlight.remove(key);
                        if (config.getClientUserId() != user || prefs.getLong(key, 0) != time) return;
                        prefs.edit().remove(key).apply();
                        if (!ok) {
                            if (UserConfig.selectedAccount == slot && !ApplicationLoader.mainInterfacePaused) {
                                Toast.makeText(ApplicationLoader.applicationContext, R.string.YGramTimerFailed, Toast.LENGTH_LONG).show();
                            } else {
                                prefs.edit().putBoolean("timed_failure_" + user, true).apply();
                            }
                        }
                    });
                });
            });
        };
        if (backup && time > System.currentTimeMillis()) {
            try {
                android.content.Context context = ApplicationLoader.applicationContext;
                android.os.PersistableBundle extras = new android.os.PersistableBundle();
                extras.putInt("slot", slot);
                extras.putString("key", key);
                extras.putLong("time", time);
                long delay = Math.max(0L, time - System.currentTimeMillis());
                android.app.job.JobInfo wake = new android.app.job.JobInfo.Builder(
                        0x59000000 | (key.hashCode() & 0xffffff), new android.content.ComponentName(context, Wake.class))
                        .setMinimumLatency(delay).setOverrideDeadline(delay + 1000)
                        .setExtras(extras).build();
                context.getSystemService(android.app.job.JobScheduler.class).schedule(wake);
            } catch (RuntimeException ignored) {
                // The in-process timer and persisted restore path remain available.
            }
        }
        jobs.put(key,job);
        AndroidUtilities.runOnUIThread(job,Math.max(0,time-System.currentTimeMillis()));
    }
}
