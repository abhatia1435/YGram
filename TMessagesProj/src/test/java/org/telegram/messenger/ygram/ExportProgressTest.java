package org.telegram.messenger.ygram;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ExportProgressTest {
    @Test public void countsFilteredAndExcludedMessagesOnce() {
        ExportProgress p = new ExportProgress();
        assertEquals(0, p.processed());
        p.processed(false);
        p.processed(false);
        p.processed(true);
        assertEquals(3, p.processed());
        assertEquals(1, p.written());
        assertEquals(0, new ExportProgress().written());
    }

    @Test public void unknownSizeDoesNotInventAPercentage() {
        assertEquals(-1, ExportProgress.copyPercent(0, 0));
        assertEquals(-1, ExportProgress.copyPercent(1, -1));
    }

    @Test public void largeCopiesStayBelowCompletionUntilPublished() {
        assertEquals(0, ExportProgress.copyPercent(0, 4));
        assertEquals(25, ExportProgress.copyPercent(1L << 33, 1L << 35));
        assertEquals(99, ExportProgress.copyPercent(Long.MAX_VALUE, Long.MAX_VALUE));
    }
}
