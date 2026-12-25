package org.telegram.messenger.ygram;

/** Uptime deadline for a visible sticker. Rebinding the same message is not a user action. */
public final class StickerTimer {
    private int account, id;
    private long dialog, until;

    public long bind(int account, long dialog, int id, long now, boolean interacted) {
        if (until == 0 || interacted || this.account != account || this.dialog != dialog || this.id != id) {
            this.account = account;
            this.dialog = dialog;
            this.id = id;
            until = now + 5000;
        }
        return Math.max(0, until - now);
    }

    public boolean visible(long now) {
        return now < until;
    }
}