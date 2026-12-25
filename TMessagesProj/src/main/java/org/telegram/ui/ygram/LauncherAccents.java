package org.telegram.ui.ygram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LauncherIconController;
import org.telegram.ui.LauncherIconController.Accent;

/** The default icon owns the color row. PackageManager remains the source of truth. */
public final class LauncherAccents extends LinearLayout {
    public LauncherAccents(Context context, Runnable refreshIcons) {
        super(context);
        setOrientation(HORIZONTAL);
        int padding = AndroidUtilities.dp(12);
        setPadding(padding, 0, padding, AndroidUtilities.dp(6));
        for (Accent accent : Accent.values()) {
            View choice = new View(context) {
                final Drawable fill = context.getDrawable(accent.background).mutate();
                final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas canvas) {
                    super.onDraw(canvas);
                    int x = getWidth() / 2, y = getHeight() / 2;
                    int radius = Math.min(AndroidUtilities.dp(12), x - AndroidUtilities.dp(5));
                    fill.setBounds(x - radius, y - radius, x + radius, y + radius);
                    fill.draw(canvas);
                    if (isSelected()) {
                        ring.setStyle(Paint.Style.STROKE);
                        ring.setStrokeWidth(AndroidUtilities.dp(2));
                        ring.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
                        canvas.drawCircle(x, y, radius + AndroidUtilities.dp(4), ring);
                    }
                }
            };
            choice.setTag(accent);
            choice.setContentDescription(context.getString(R.string.AppIconDefault) + ", " + context.getString(accent.title));
            choice.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 1));
            choice.setOnClickListener(v -> {
                if (LauncherIconController.currentAccent() == accent) return;
                LauncherIconController.setAccent(accent);
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                refresh();
                refreshIcons.run();
            });
            addView(choice, new LayoutParams(0, AndroidUtilities.dp(48), 1));
        }
    }

    public void refresh() {
        Accent current = LauncherIconController.currentAccent();
        setVisibility(current == null ? GONE : VISIBLE);
        for (int i = 0; i < getChildCount(); i++) {
            View choice = getChildAt(i);
            choice.setSelected(choice.getTag() == current);
            choice.invalidate();
        }
    }
}
