package org.telegram.ui.ygram;

import java.util.List;

/** Account order and tab semantics shared by the profile menu and the swipe. */
public final class AccountSwitch {
    private AccountSwitch() {}

    public enum Section { CHATS, NEWS, CONTACTS, SETTINGS, CALLS, PROFILE }

    public static Section sectionAt(int position, boolean news, boolean calls) {
        switch (position) {
            case 0: return news ? Section.NEWS : Section.CHATS;
            case 1: return news ? Section.CHATS : Section.CONTACTS;
            case 2: return calls ? Section.CALLS : Section.SETTINGS;
            case 3: return Section.PROFILE;
            default: return Section.CHATS;
        }
    }

    public static int positionFor(Section section, boolean news, boolean calls) {
        for (int i = 0; i < 4; i++) {
            if (sectionAt(i, news, calls) == section) return i;
        }
        return news ? 1 : 0;
    }

    // The caller supplies activated slots in the same order as the account menu.
    static int neighbor(List<Integer> accounts, int current, float dy) {
        int index = accounts.indexOf(current);
        if (index < 0 || accounts.size() < 2 || dy == 0) return -1;
        int step = dy < 0 ? 1 : -1;
        return accounts.get((index + step + accounts.size()) % accounts.size());
    }

    static float blend(float travel) {
        float t = Math.min(1f, Math.abs(travel));
        return t * t * (3f - 2f * t);
    }

    static boolean vertical(float dx, float dy, float slop) {
        return Math.abs(dy) > slop && Math.abs(dy) > 1.5f * Math.abs(dx);
    }

    // Distances and velocity in dp, after removing Android's touch slop.
    static boolean commit(float travel, float velocity) {
        if (Math.abs(velocity) >= 500) {
            return Math.abs(travel) >= 4 && Math.signum(velocity) == Math.signum(travel);
        }
        return Math.abs(travel) >= 16;
    }
}
