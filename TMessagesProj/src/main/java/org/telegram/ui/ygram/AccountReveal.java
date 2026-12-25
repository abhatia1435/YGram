package org.telegram.ui.ygram;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import org.telegram.messenger.SharedConfig;
import org.telegram.ui.Components.Easings;
import org.telegram.ui.Components.ThemeRevealView;

/** A short-lived decor overlay, independent of the account fragments being replaced. */
public final class AccountReveal extends ThemeRevealView {
    private final ViewGroup decor;
    private final ObjectAnimator animator;

    private AccountReveal(ViewGroup decor, Bitmap frame, float x, float y) {
        super(decor.getContext());
        this.decor = decor;
        setScaleType(ScaleType.FIT_XY);
        setImageBitmap(frame);
        setMask(x, y, true);
        int width = decor.getWidth(), height = decor.getHeight();
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        layout(0, 0, width, height);
        animator = ObjectAnimator.ofFloat(this, RADIUS, 0f, coverRadius(x, y, width, height));
        animator.setDuration(420);
        animator.setInterpolator(Easings.easeInOutQuad);
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                setImageDrawable(null);
                decor.getOverlay().remove(AccountReveal.this);
            }
        });
    }

    public static void run(Activity activity, View profile, boolean soften, Runnable switchAccount) {
        View root = activity.getWindow().getDecorView();
        AccountReveal overlay = null;
        if (root instanceof ViewGroup && root.hasWindowFocus() && root.isLaidOut() && profile.isShown()
                && !SharedConfig.appLocked && SharedConfig.passcodeHash.isEmpty()
                && (activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) == 0
                && SharedConfig.animationsEnabled() && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())) {
            try {
                int w = root.getWidth(), h = root.getHeight();
                // Bound the transient image to 4 MiB even on high-density tablets.
                float scale = Math.min(1f, (float) Math.sqrt(1048576d / ((double) w * h)));
                Bitmap frame = Bitmap.createBitmap((int) (w * scale), (int) (h * scale), Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(frame);
                canvas.scale((float) frame.getWidth() / w, (float) frame.getHeight() / h);
                root.draw(canvas);
                int[] xy = new int[2];
                profile.getLocationInWindow(xy);
                overlay = new AccountReveal((ViewGroup) root, frame,
                        xy[0] + profile.getWidth() / 2f, xy[1] + profile.getHeight() / 2f);
            } catch (RuntimeException | OutOfMemoryError ignored) {
                // Hardware-only content cannot always be drawn into a software canvas.
            }
        }
        switchAccount.run();
        if (overlay != null && root.isAttachedToWindow() && root.hasWindowFocus()) {
            overlay.decor.getOverlay().add(overlay);
            if (soften) {
                AccountReveal layer = overlay;
                overlay.animator.addUpdateListener(animation -> {
                    float t = animation.getAnimatedFraction();
                    // Give identical Settings rows a soft contrast edge as the mask passes.
                    float veil = (float) Math.sin(Math.PI * t);
                    layer.setImageAlpha(Math.round(255 * (1f - 0.24f * t)));
                    layer.setColorFilter(android.graphics.Color.argb(Math.round(24 * veil), 0, 0, 0),
                            android.graphics.PorterDuff.Mode.SRC_ATOP);
                });
            }
            overlay.animator.start();
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) animator.cancel();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        setImageDrawable(null);
        animator.removeAllListeners();
        animator.cancel();
    }
}
