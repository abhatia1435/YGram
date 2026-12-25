package org.telegram.messenger.ygram;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/** One worker advances only after publication. Retry retains IDs, never chat objects or files. */
public final class ExportBatch {
    private final int account;
    private final long owner;
    private final List<Long> dialogs;
    private volatile int done;

    public ExportBatch(int account, long owner, List<Long> ids) {
        this.account = account;
        this.owner = owner;
        dialogs = new ArrayList<>(new LinkedHashSet<>(ids));
        if (owner == 0 || dialogs.isEmpty() || dialogs.contains(0L) || dialogs.contains(null)) {
            throw new IllegalArgumentException();
        }
    }

    public int size() { return dialogs.size(); }
    public int done() { return done; }

    public void commit(long id) {
        if (done == size() || dialogs.get(done) != id) throw new IllegalStateException();
        done++;
    }

    public List<Long> remaining(int account, long owner) {
        if (this.account != account || this.owner != owner) return Collections.emptyList();
        return new ArrayList<>(dialogs.subList(done, size()));
    }

    public static boolean validPeriod(long start, long end) {
        return start < end;
    }
}
