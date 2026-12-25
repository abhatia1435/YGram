package org.telegram.messenger.ygram;

public final class BatchPolicy {
    private BatchPolicy() {}

    /** Modern participants carry a peer. Old layer objects can still expose a bare user ID. */
    public static boolean matches(long bot, long peer, long legacy) {
        return bot > 0 && (peer == 0 ? legacy : peer) == bot;
    }

    public static boolean remove(boolean member, boolean admin, boolean editable, boolean includeAdmins) {
        return member && (!admin || (editable && includeAdmins));
    }

    public static boolean fits(int selected, int existing, int maximum) {
        return selected > 0 && existing >= 0 && selected <= maximum - existing;
    }

    public static boolean canContinue(int account, int selected, long owner, long current, boolean stopping) {
        return !stopping && account == selected && owner != 0 && owner == current;
    }
}
