package org.telegram.ui.ygram;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;
import android.os.SystemClock;

import androidx.core.app.NotificationCompat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;

/** A user-initiated export has one foreground owner. Avoid chat names and paths on the lock screen. */
public final class ExportService extends Service {
    private static final int ID = 816421;
    private ChatExport job;
    private long lastUpdate;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        ChatExport current = ChatExport.active.get();
        if (current == null || intent == null || !current.token.equals(intent.getStringExtra("token"))) {
            if (job == null) stopSelf(startId);
            return START_NOT_STICKY;
        }
        if ("cancel".equals(intent.getAction())) {
            current.cancel();
            return START_NOT_STICKY;
        }
        try {
            NotificationsController.checkOtherNotificationsChannel();
            startForeground(ID, notification(current));
            job = current;
            current.begin(this);
        } catch (RuntimeException failure) {
            job = null;
            current.failedStart();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    static void showProgress(Activity activity) {
        activity.startActivity(new Intent(activity, Progress.class));
    }

    private Notification notification(ChatExport current) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open = PendingIntent.getActivity(this, ID,
                new Intent(this, Progress.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags);
        PendingIntent cancel = PendingIntent.getService(this, current.token.hashCode(),
                new Intent(this, ExportService.class).setAction("cancel").putExtra("token", current.token), flags);
        int percent = current.copyPercent();
        return new NotificationCompat.Builder(this, NotificationsController.OTHER_NOTIFICATIONS_CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(getString(R.string.YGramExportChat)).setContentText(current.status())
                .setStyle(new NotificationCompat.BigTextStyle().bigText(current.status()))
                .setProgress(100, Math.max(0, percent), percent < 0).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.Cancel), cancel)
                .build();
    }

    void update(ChatExport current) {
        long now = SystemClock.elapsedRealtime();
        if (job != current || now - lastUpdate < 1000) return;
        lastUpdate = now;
        try {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID, notification(current));
        } catch (RuntimeException ignored) {}
    }

    void complete(ChatExport current, boolean success, boolean cancelled) {
        if (current != job) return;
        job = null;
        stopForeground(true);
        if (!cancelled) {
            try {
                Notification done = new NotificationCompat.Builder(this, NotificationsController.OTHER_NOTIFICATIONS_CHANNEL)
                        .setSmallIcon(android.R.drawable.stat_sys_download_done).setAutoCancel(true)
                        .setContentTitle(getString(success ? R.string.YGramFinished : R.string.YGramFailed))
                        .setContentText(current.status())
                        .setStyle(new NotificationCompat.BigTextStyle().bigText(current.status())).build();
                ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID + 1, done);
            } catch (RuntimeException ignored) {}
        }
        stopSelf();
    }

    @Override public void onTimeout(int startId, int fgsType) {
        if (job != null) job.cancel();
        stopSelf();
    }

    @Override public void onDestroy() {
        if (job != null) job.cancel();
        job = null;
        super.onDestroy();
    }

    public static final class Progress extends Activity {
        private ChatExport current;
        private AlertDialog dialog;
        private final Runnable tick = new Runnable() {
            @Override public void run() {
                if (current != ChatExport.active.get() || !current.ownsSession() || isFinishing()) {
                    finish();
                    return;
                }
                dialog.setMessage(current.status());
                AndroidUtilities.runOnUIThread(this, 800);
            }
        };

        @Override protected void onCreate(Bundle saved) {
            super.onCreate(saved);
            current = ChatExport.active.get();
            if (current == null || !current.ownsSession()) {
                finish();
                return;
            }
            dialog = new AlertDialog.Builder(this).setBlurredBackground(false).setDimAlpha(0.18f).setTitle(getString(R.string.YGramExportChat))
                    .setMessage(current.status()).setPositiveButton(getString(R.string.Hide), null)
                    .setNegativeButton(getString(R.string.Cancel), (d, i) -> current.cancel()).create();
            dialog.setOnDismissListener(d -> finish());
            dialog.show();
            tick.run();
        }

        @Override protected void onDestroy() {
            AndroidUtilities.cancelRunOnUIThread(tick);
            if (dialog != null) dialog.dismiss();
            super.onDestroy();
        }
    }
}
