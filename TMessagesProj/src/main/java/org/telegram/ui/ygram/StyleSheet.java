package org.telegram.ui.ygram;

import android.app.Activity;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.ygram.InterfaceStyle;
import org.telegram.messenger.ygram.YGramOption;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

public final class StyleSheet {
    private StyleSheet() {}

    public static int label(InterfaceStyle style) {
        switch (style) {
            case MATERIAL: return R.string.YGramStyleMaterial;
            default: return R.string.YGramStyleTelegram;
        }
    }

    public static void show(BaseFragment host) {
        Activity activity = host.getParentActivity();
        if (activity == null || host.isPaused()) return;
        InterfaceStyle[] styles = InterfaceStyle.values();
        CharSequence[] labels = new CharSequence[styles.length];
        for (int i = 0; i < styles.length; i++) labels[i] = activity.getString(label(styles[i]));
        int[] pending = {-1};
        AlertDialog picker = new AlertDialog.Builder(activity, host.getResourceProvider()).setBlurredBackground(false).setDimAlpha(.18f)
                .setTitle(activity.getString(R.string.YGramInterfaceStyle))
                .setItems(labels, (dialog, index) -> pending[0] = index).create();
        host.showDialog(picker, ignored -> {
            if (pending[0] < 0 || host.isPaused() || host.getParentActivity() != activity) return;
            InterfaceStyle choice = styles[pending[0]];
            if (choice == InterfaceStyle.current()) return;
            RestartPrompt.show(host, R.string.YGramInterfaceStyle, R.string.YGramStyleRestartInfo, () -> {
                android.content.SharedPreferences prefs = MessagesController.getGlobalMainSettings();
                prefs.edit().putString(InterfaceStyle.KEY, choice.name()).apply();
                InterfaceStyle.load(choice.name());
                YGramOption.FLAT.set(prefs.getBoolean(choice.flatKey(), choice.flatDefault()));
                org.telegram.utils.glass.GlassEngine.getCurrentGlassSettings();
            });
        });
    }
}
