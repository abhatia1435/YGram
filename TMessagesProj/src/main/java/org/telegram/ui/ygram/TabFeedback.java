package org.telegram.ui.ygram;

import android.view.HapticFeedbackConstants;
import android.view.View;
import org.telegram.messenger.ygram.YGramOption;

public final class TabFeedback {
    private TabFeedback() {}

    private static long lastTick = -100L;

    public static void toggle(View source, boolean checked) {
        if (!YGramOption.EXTRA_HAPTICS.enabled() || source == null) return;
        if (android.os.Build.VERSION.SDK_INT < 34) {
            tick(source, false);
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastTick < 90 || !source.isHapticFeedbackEnabled()) return;
        lastTick = now;
        source.performHapticFeedback(checked ? HapticFeedbackConstants.TOGGLE_ON : HapticFeedbackConstants.TOGGLE_OFF);
    }

    public static void tick(View source, boolean swipe) {
        if (source == null || !source.isShown() || !YGramOption.EXTRA_HAPTICS.enabled()) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastTick < 90 || !source.isHapticFeedbackEnabled()) return;
        lastTick = now;
        source.performHapticFeedback((swipe || org.telegram.messenger.ygram.InterfaceStyle.material()) && android.os.Build.VERSION.SDK_INT >= 34
                ? HapticFeedbackConstants.SEGMENT_TICK : HapticFeedbackConstants.CLOCK_TICK);
    }
}
