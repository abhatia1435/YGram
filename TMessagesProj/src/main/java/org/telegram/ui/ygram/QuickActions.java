package org.telegram.ui.ygram;

import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.ui.Components.ItemOptions;

import java.util.ArrayList;

public final class QuickActions {
    private QuickActions() {}

    public static void track(View anchor, ItemOptions menu, ArrayList<View> cells) {
        // Keep the original gesture on its button. An ordinary hold leaves the popup open.
        final Rect bounds = new Rect();
        anchor.setOnTouchListener(new View.OnTouchListener() {
            private final int[] xy = new int[2];
            private View hover;
            @Override public boolean onTouch(View v, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) return false;
                View hit = null;
                if (action != MotionEvent.ACTION_CANCEL && event.getPointerCount() == 1) {
                    for (View cell : cells) {
                        if (cell != null && cell.isShown() && cell.getGlobalVisibleRect(bounds)) {
                            cell.getLocationOnScreen(xy);
                            bounds.set(xy[0], xy[1], xy[0] + cell.getWidth(), xy[1] + cell.getHeight());
                            if (bounds.contains((int) event.getRawX(), (int) event.getRawY())) { hit = cell; break; }
                        }
                    }
                }
                if (hover != hit) {
                    if (hover != null) {
                        hover.setPressed(false);
                        hover.animate().scaleX(1).scaleY(1).setDuration(100).start();
                    }
                    hover = hit;
                    if (hover != null) {
                        hover.setPressed(true);
                        hover.animate().scaleX(1.08f).scaleY(1.08f).setDuration(100).start();
                        TabFeedback.tick(v, true);
                    }
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    v.setOnTouchListener(null);
                    if (action == MotionEvent.ACTION_UP && hit != null) {
                        hit.setPressed(false);
                        hit.performClick();
                    } else if (action == MotionEvent.ACTION_CANCEL || event.getX() < 0 || event.getY() < 0 || event.getX() > v.getWidth() || event.getY() > v.getHeight()) {
                        menu.dismiss();
                    }
                }
                return false;
            }
        });
        menu.setOnDismiss(() -> anchor.setOnTouchListener(null));
        menu.show();
    }
}
