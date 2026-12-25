package org.telegram.messenger.ygram;

import org.telegram.messenger.UserConfig;
import java.util.LinkedHashSet;

/** Separate, opt-in lists. In-app forwarding never opts a peer into OS suggestions. */
public final class ShareTargets {
    private ShareTargets() {}

    private static String key(int account, boolean system) {
        return (system ? "os_targets_" : "forward_pins_") + UserConfig.getInstance(account).getClientUserId();
    }

    public static LinkedHashSet<Long> read(int account, boolean system) {
        LinkedHashSet<Long> result = new LinkedHashSet<>();
        String data = UserConfig.getInstance(account).getToolPreferences().getString(key(account, system), "");
        if (!data.isEmpty()) for (String token : data.split(",")) {
            try { result.add(Long.parseLong(token)); } catch (NumberFormatException ignored) {}
        }
        return result;
    }

    public static void toggle(int account, boolean system, long id) {
        LinkedHashSet<Long> result = read(account, system);
        if (!result.remove(id)) result.add(id);
        UserConfig.getInstance(account).getToolPreferences().edit().putString(key(account, system),
                android.text.TextUtils.join(",", result)).apply();
    }
}
