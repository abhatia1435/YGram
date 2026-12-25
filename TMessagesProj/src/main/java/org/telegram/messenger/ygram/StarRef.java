package org.telegram.messenger.ygram;

/** A reference only. Never serialize message bodies, sender names or attachment paths. */
public final class StarRef {
    public final long dialog, added;
    public final int message;
    public final String category;
    public static final int MAX_PINS = 5;
    public final long pinned;

    /** Input is pinned-first, newest-first. Apply categories before choosing a chat representative. */
    public static java.util.ArrayList<StarRef> filter(Iterable<StarRef> refs, String category, boolean byChat) {
        java.util.ArrayList<StarRef> result = new java.util.ArrayList<>();
        java.util.HashSet<Long> seen = new java.util.HashSet<>();
        for (StarRef ref : refs) {
            if (category != null && !category.equalsIgnoreCase(ref.category)) continue;
            if (!byChat || seen.add(ref.dialog)) result.add(ref);
        }
        return result;
    }

    public static String pinsKey(long owner) {
        return "ygram_pins:" + owner;
    }

    public static int compare(StarRef a, StarRef b) {
        int byPin = Long.compare(b.pinned, a.pinned);
        return byPin != 0 ? byPin : Long.compare(b.added, a.added);
    }

    // Cached previews are scoped to one account and one screen. Category and order can change.
    @Override public boolean equals(Object other) {
        return other instanceof StarRef && dialog == ((StarRef) other).dialog && message == ((StarRef) other).message;
    }

    @Override public int hashCode() {
        return 31 * Long.hashCode(dialog) + message;
    }
    private static final String PREFIX = "ygram_star:";

    public StarRef(long dialog, int message, long added, String category) {
        this(dialog, message, added, category, 0);
    }

    public StarRef(long dialog, int message, long added, String category, long pinned) {
        this.pinned = pinned;
        this.dialog = dialog;
        this.message = message;
        this.added = added;
        this.category = category;
    }

    public static String key(long owner, long dialog, int message) {
        return PREFIX + owner + ":" + dialog + ":" + message;
    }

    public String value() {
        return added + ":" + category;
    }

    public static StarRef parse(long owner, String key, Object value) {
        if (owner <= 0 || !(value instanceof String) || !key.startsWith(PREFIX + owner + ":")) return null;
        String[] ids = key.split(":");
        String[] fields = ((String) value).split(":", 2);
        if (ids.length != 4 || fields.length != 2) return null;
        try {
            StarRef ref = new StarRef(Long.parseLong(ids[2]), Integer.parseInt(ids[3]),
                    Long.parseLong(fields[0]), fields[1]);
            return ref.dialog == 0 || ref.message <= 0 || ref.added <= 0 ? null : ref;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }
}
