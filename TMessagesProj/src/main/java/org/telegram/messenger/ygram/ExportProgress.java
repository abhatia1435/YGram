package org.telegram.messenger.ygram;

/** Counts completed decisions, including excluded messages but never media twice. */
public final class ExportProgress {
    private int processed;
    private int written;

    public void processed(boolean exported) {
        processed++;
        if (exported) written++;
    }

    public int processed() { return processed; }
    public int written() { return written; }

    // A history page's count is not the filtered date range. Only ZIP copy
    // has a known denominator. Publication can still fail after the last byte.
    public static int copyPercent(long copied, long total) {
        if (total <= 0) return -1;
        return Math.min(99, (int) (100.0 * Math.max(0L, copied) / total));
    }
}
