package org.telegram.messenger.ygram;

/** A drag has one owner. A tag row scrolls its own labels, never the pages below. */
public final class CategoryNavigation {
    private CategoryNavigation() {}

    public static boolean allowParent(boolean tags, boolean forward, boolean first, boolean last,
                                      boolean overHeader, boolean blocked) {
        if (blocked || overHeader) return false;
        if (tags) return true;
        return forward ? last : first;
    }
}
