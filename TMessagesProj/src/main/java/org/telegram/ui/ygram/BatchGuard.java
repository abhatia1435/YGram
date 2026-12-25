package org.telegram.ui.ygram;

import android.content.SharedPreferences;
import android.widget.Toast;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.ygram.SafetyPolicy;
import org.telegram.tgnet.TLRPC;

/** Keep added batch operations separate from ordinary Telegram actions. */
final class BatchGuard {
    private static final BatchGuard[] running = new BatchGuard[UserConfig.MAX_ACCOUNT_COUNT];
    private final int account;
    private final long owner;
    private final String key;

    BatchGuard(int account) {
        this.account = account;
        owner = UserConfig.getInstance(account).getClientUserId();
        key = "batch_wait_" + owner;
    }

    private boolean valid() {
        return owner != 0 && UserConfig.getInstance(account).getClientUserId() == owner;
    }

    boolean ready() {
        if (!valid() || account != UserConfig.selectedAccount) return false;
        SharedPreferences prefs = UserConfig.getInstance(account).getToolPreferences();
        long remaining = prefs.getLong(key, 0) - System.currentTimeMillis();
        if (remaining <= 0) return true;
        show(prefs.getBoolean(key + "_restricted", false) ? R.string.YGramRestricted : R.string.YGramWait,
                (remaining + 999) / 1000);
        return false;
    }

    boolean begin(int count) {
        if (!ready()) return false;
        if (!SafetyPolicy.acceptsBatch(count)) {
            show(R.string.YGramBatchLimit, SafetyPolicy.MAX_TARGETS);
            return false;
        }
        synchronized (running) {
            if (running[account] != null && running[account].owner == owner) {
                show(R.string.YGramBusy);
                return false;
            }
            running[account] = this;
        }
        return true;
    }

    void end() {
        synchronized (running) {
            if (running[account] == this) running[account] = null;
        }
    }

    boolean error(TLRPC.TL_error error) {
        if (error == null || !valid()) return false;
        int seconds = SafetyPolicy.waitSeconds(error.text);
        if (seconds == 0 && error.code != 420) return false;
        boolean restricted = seconds <= 0;
        synchronized (running) {
            SharedPreferences prefs = UserConfig.getInstance(account).getToolPreferences();
            long previous = prefs.getLong(key, 0);
            long until = SafetyPolicy.until(System.currentTimeMillis(), previous, restricted ? 86400 : seconds);
            if (until > previous) prefs.edit().putLong(key, until).putBoolean(key + "_restricted", restricted).apply();
        }
        ready();
        return true;
    }

    private void show(int id, Object... args) {
        AndroidUtilities.runOnUIThread(() -> {
            if (valid() && account == UserConfig.selectedAccount) {
                android.content.Context app = ApplicationLoader.applicationContext;
                Toast.makeText(app, app.getString(id, args), Toast.LENGTH_LONG).show();
            }
        });
    }
}
