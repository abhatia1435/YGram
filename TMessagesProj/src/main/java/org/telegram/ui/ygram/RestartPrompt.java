package org.telegram.ui.ygram;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.LaunchActivity;

/** Commit a layout change only after confirmation, then rebuild the activity task. */
public final class RestartPrompt {
    private RestartPrompt() {}

    public static void show(BaseFragment host, int title, int message, Runnable apply) {
        show(host, title, message, apply, null);
    }

    public static void show(BaseFragment host, int title, int message, Runnable apply, Runnable dismissed) {
        Activity activity = host.getParentActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (host.getFragmentView() != null) host.getFragmentView().performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
        AlertDialog prompt = new AlertDialog.Builder(activity, host.getResourceProvider())
                .setBlurredBackground(false)
                .setDimAlpha(0.18f)
                .setTitle(activity.getString(title))
                .setMessage(activity.getString(message))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(activity.getString(R.string.YGramRestart), (dialog, which) -> {
                    if (host.getParentActivity() != activity || activity.isFinishing() || activity.isDestroyed()) return;
                    if (apply != null) apply.run();
                    activity.startActivity(Intent.makeRestartActivityTask(new ComponentName(activity, LaunchActivity.class)));
                }).create();
        if (dismissed == null) host.showDialog(prompt);
        else if (host.showDialog(prompt, d -> dismissed.run()) == null) dismissed.run();
    }
}
