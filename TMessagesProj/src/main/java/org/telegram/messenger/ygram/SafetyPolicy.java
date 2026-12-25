package org.telegram.messenger.ygram;

/** Local workload ceilings, never a prediction of server limits. */
public final class SafetyPolicy {
    private SafetyPolicy() {}
    public static final int MAX_TARGETS = 25;
    public static final int HISTORY_PAGES = 500;
    public static final long MEDIA_BYTES = 2L * 1024 * 1024 * 1024;

    public static int waitSeconds(String error) {
        if (error == null) return 0;
        if (error.equals("PEER_FLOOD") || error.equals("USER_RESTRICTED")) return -1;
        for (String prefix : new String[]{"FLOOD_WAIT_", "FLOOD_PREMIUM_WAIT_", "SLOWMODE_WAIT_", "FLOOD_TEST_PHONE_WAIT_"}) {
            if (!error.startsWith(prefix)) continue;
            try {
                return Math.max(1, Integer.parseInt(error.substring(prefix.length())));
            } catch (NumberFormatException invalid) { return -1; }
        }
        return error.contains("FLOOD") ? -1 : 0;
    }

    public static long until(long now, long current, int seconds) {
        return Math.max(current, now + 1000L * seconds);
    }

    public static boolean acceptsBatch(int size) { return size > 0 && size <= MAX_TARGETS; }
    public static boolean canAddMedia(long used, long size) {
        return used >= 0 && size >= 0 && size <= MEDIA_BYTES - used;
    }
}
