package org.telegram.ui.ygram;

import android.graphics.Canvas;
import android.graphics.Paint;
import androidx.core.graphics.ColorUtils;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Solid chip under the text. The gaps between chips keep the native header. */
public final class TagStyle {
    private TagStyle() {}

    public static void draw(Canvas canvas, Paint paint, float start, float end, float center,
                            int idle, int active, float progress, Theme.ResourcesProvider provider) {
        if (end - start <= dp(4)) return;
        int base = Theme.getColor(Theme.key_windowBackgroundWhite, provider) | 0xff000000;
        float t = Math.max(0f, Math.min(1f, progress));
        int accent = active | 0xff000000;
        int neutral = idle | 0xff000000;
        int normal = ColorUtils.blendARGB(base, neutral, .12f);
        int selected = ColorUtils.blendARGB(base, accent, .23f);
        if (org.telegram.messenger.ygram.InterfaceStyle.material()) {
            normal = base;
            selected = accent;
        }
        float halfHeight = dp(15);
        float left = start + dp(3), right = end - dp(3), radius = dp(org.telegram.messenger.ygram.InterfaceStyle.material() ? 9 : 15);
        if (left >= right) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ColorUtils.blendARGB(normal, selected, t));
        canvas.drawRoundRect(left, center - halfHeight, right, center + halfHeight, radius, radius, paint);
        paint.setStrokeWidth(org.telegram.messenger.AndroidUtilities.dpf2(.9f));
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(ColorUtils.blendARGB(ColorUtils.blendARGB(base, neutral, .38f),
                ColorUtils.blendARGB(base, accent, .74f), t));
        canvas.drawRoundRect(left, center - halfHeight, right, center + halfHeight, radius, radius, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
