package org.telegram.messenger.ygram;

/** Telegram Bot API dialog IDs. Keep supergroups distinct from legacy groups. */
public final class ProfileIds {
    private ProfileIds() {}

    public static long number(long userId, long chatId, boolean channel) {
        if (userId != 0) return userId;
        return channel ? -1_000_000_000_000L - chatId : -chatId;
    }
}
