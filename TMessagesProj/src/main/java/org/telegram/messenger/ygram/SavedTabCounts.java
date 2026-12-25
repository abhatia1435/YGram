package org.telegram.messenger.ygram;

/** Account-bound, memory-only hint for the first frame of the Saved tab. */
public final class SavedTabCounts {
    private final long owner;
    private final int[] counts;

    public SavedTabCounts(long owner, int[] counts) {
        this.owner = owner;
        this.counts = counts.clone();
    }

    public boolean seed(long dialog, int[] media) {
        if (owner == 0 || dialog != owner) return false;
        boolean any = false;
        for (int type = 0; type < Math.min(media.length, counts.length); type++) {
            // SharedMediaLayout uses slot 6 for common groups. Only the six
            // standard categories and polls (8) correspond to Saved tabs.
            if (type > 5 && type != 8) continue;
            if (media[type] < 0 && counts[type] >= 0) media[type] = counts[type];
            any |= media[type] > 0;
        }
        return any;
    }
}