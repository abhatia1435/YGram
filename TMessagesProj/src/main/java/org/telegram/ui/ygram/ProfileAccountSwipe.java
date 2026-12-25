package org.telegram.ui.ygram;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.core.view.ViewCompat;

import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.CubicBezierInterpolator;

import java.util.ArrayList;
import java.util.Collections;

/** Swipe behavior inspired by Fahad Ali Javed's XGram. The tab retains its own click and long press. */
public final class ProfileAccountSwipe extends BackupImageView {
    public interface Host {
        boolean canSwitch();
        void switchAccount(int account);
    }

    public static ArrayList<Integer> orderedAccounts() {
        ArrayList<Integer> accounts = new ArrayList<>();
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            if (UserConfig.isValidAccount(i)) accounts.add(i);
        }
        Collections.sort(accounts, (a, b) -> Integer.compare(
                UserConfig.getInstance(a).loginTime, UserConfig.getInstance(b).loginTime));
        return accounts;
    }

    private final int source;
    private final Host host;
    private final int slop;
    private final float density;
    private final Path window = new Path();
    private final ImageReceiver preview = new ImageReceiver(this);
    private ArrayList<Integer> accounts;
    private VelocityTracker velocity;
    private ValueAnimator settle;
    private boolean claimed;
    private float downX, downY, offset;
    private int target = -1;
    private long targetUserId;

    public ProfileAccountSwipe(Context context, int account, Host host) {
        super(context);
        this.source = account;
        this.host = host;
        density = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        getImageReceiver().setCurrentAccount(account);
    }

    public void configureProfile(View tab) {
        if (!org.telegram.messenger.ygram.YGramOption.available()) return;
        getImageReceiver().setCrossfadeAlpha((byte) 0);
        ViewCompat.addAccessibilityAction(tab, getContext().getString(R.string.YGramNextAccount),
                (view, args) -> switchFromAccessibility(-1));
        ViewCompat.addAccessibilityAction(tab, getContext().getString(R.string.YGramPreviousAccount),
                (view, args) -> switchFromAccessibility(1));
    }

    private boolean switchFromAccessibility(int direction) {
        if (settle != null || velocity != null || !host.canSwitch()) return false;
        int account = AccountSwitch.neighbor(orderedAccounts(), source, direction);
        if (account < 0) return false;
        host.switchAccount(account);
        return true;
    }

    /** Called by the Profile tab itself, independent of the account menu's temporary listener. */
    public boolean onProfileTouch(View tab, MotionEvent e) {
        int action = e.getActionMasked();
        if (settle != null) return true;
        if (action == MotionEvent.ACTION_DOWN) {
            reset();
            if (!org.telegram.messenger.ygram.YGramOption.available()
                    || !host.canSwitch() || e.getPointerCount() != 1) return false;
            accounts = orderedAccounts();
            if (accounts.size() < 2 || !accounts.contains(source)) return false;
            downX = e.getRawX();
            downY = e.getRawY();
            velocity = VelocityTracker.obtain();
            velocity.addMovement(e);
            return false;
        }
        if (velocity == null) return claimed;
        if (action == MotionEvent.ACTION_CANCEL || e.getPointerCount() != 1) {
            boolean consumed = claimed;
            reset();
            return consumed;
        }
        velocity.addMovement(e);
        float dx = e.getRawX() - downX;
        float dy = e.getRawY() - downY;
        if (!claimed && action == MotionEvent.ACTION_MOVE) {
            if (e.getEventTime() - e.getDownTime() >= ViewConfiguration.getLongPressTimeout()) {
                reset();
                return false;
            }
            if (!AccountSwitch.vertical(dx, dy, slop)) {
                if (Math.abs(dx) > slop) reset();
                return false;
            }
            // Revoke the tab's pending tap and long press only after winning the gesture.
            claimed = true;
            MotionEvent cancel = MotionEvent.obtain(e);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            tab.onTouchEvent(cancel);
            cancel.recycle();
            tab.getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (!claimed) {
            if (action == MotionEvent.ACTION_UP) reset();
            return false;
        }

        float travel = Math.copySign(Math.max(0, Math.abs(dy) - slop), dy) / density;
        if (action == MotionEvent.ACTION_MOVE && travel != 0) {
            int neighbor = AccountSwitch.neighbor(accounts, source, travel);
            if (neighbor < 0) {
                reset();
                return true;
            }
            if (neighbor != target) bindTarget(neighbor);
        }
        if (action == MotionEvent.ACTION_UP) {
            velocity.computeCurrentVelocity(1000);
            float speed = velocity.getYVelocity() / density;
            finish(AccountSwitch.commit(travel, speed)
                    && target == AccountSwitch.neighbor(accounts, source, travel)
                    && Math.signum(offset) == Math.signum(travel) && isTargetValid());
        } else {
            offset = Math.max(-0.94f, Math.min(0.94f, travel / 26f));
            invalidate();
        }
        return true;
    }

    private void bindTarget(int account) {
        target = account;
        TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        targetUserId = user == null ? 0 : user.id;
        preview.clearImage();
        if (user == null) return;
        preview.setCurrentAccount(account);
        preview.setCrossfadeAlpha((byte) 0);
        AvatarDrawable initials = new AvatarDrawable();
        initials.setInfo(account, user);
        preview.setForUserOrChat(user, initials);
    }

    private boolean isTargetValid() {
        return targetUserId != 0 && UserConfig.isValidAccount(target)
                && UserConfig.getInstance(target).getClientUserId() == targetUserId
                && host.canSwitch();
    }

    private void finish(boolean commit) {
        velocity.recycle();
        velocity = null;
        float end = commit ? Math.signum(offset) : 0f;
        settle = ValueAnimator.ofFloat(offset, end);
        settle.setDuration(commit ? 115 : 165);
        settle.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        settle.addUpdateListener(animation -> {
            offset = (float) animation.getAnimatedValue();
            invalidate();
        });
        settle.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animation != settle) return;
                settle = null;
                if (commit && isTargetValid()) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    host.switchAccount(target);
                }
                reset();
            }
        });
        settle.start();
    }

    public void reset() {
        if (settle != null) {
            ValueAnimator running = settle;
            settle = null;
            running.cancel();
        }
        if (velocity != null) velocity.recycle();
        velocity = null;
        accounts = null;
        if (claimed) {
            offset = 0;
            target = -1;
            targetUserId = 0;
            preview.clearImage();
            claimed = false;
            invalidate();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        preview.onAttachedToWindow();
    }

    @Override
    protected void onDetachedFromWindow() {
        reset();
        preview.onDetachedFromWindow();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        window.rewind();
        window.addCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, Path.Direction.CW);
        preview.setImageCoords(0, 0, w, h);
        preview.setRoundRadius(h / 2);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (offset == 0 || targetUserId == 0) {
            super.onDraw(canvas);
            return;
        }
        int save = canvas.save();
        canvas.clipPath(window);
        // Both receivers fill the same fixed aperture. Never move a second circular mask through it.
        super.onDraw(canvas);
        int overlay = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(),
                Math.round(255f * AccountSwitch.blend(offset)));
        preview.draw(canvas);
        canvas.restoreToCount(overlay);
        canvas.restoreToCount(save);
    }
}
