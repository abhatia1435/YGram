package org.telegram.messenger.ygram;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class ExportBatchTest {
    @Test public void retryExcludesCommittedArchivesAndDuplicates() {
        ExportBatch batch = new ExportBatch(1, 42, Arrays.asList(9L, -8L, 9L, 4L));
        assertEquals(3, batch.size());
        assertThrows(IllegalStateException.class, () -> batch.commit(-8));
        batch.commit(9);
        assertEquals(Arrays.asList(-8L, 4L), batch.remaining(1, 42));
        batch.commit(-8);
        batch.commit(4);
        assertEquals(3, batch.done());
        assertTrue(batch.remaining(1, 42).isEmpty());
    }

    @Test public void mutationsOutsideQueueCannotChangeOrder() {
        java.util.List<Long> selected = new java.util.ArrayList<>(Arrays.asList(1L, 2L));
        ExportBatch batch = new ExportBatch(0, 42, selected);
        selected.clear();
        batch.remaining(0, 42).clear();
        assertEquals(Arrays.asList(1L, 2L), batch.remaining(0, 42));
        batch.commit(1);
        assertThrows(IllegalStateException.class, () -> batch.commit(1));
        batch.commit(2);
        assertThrows(IllegalStateException.class, () -> batch.commit(2));
        assertEquals(2, batch.done());
    }

    @Test public void cannotResumeAcrossAccountChangesOrReusedSlots() {
        ExportBatch batch = new ExportBatch(0, 123, Collections.singletonList(7L));
        assertTrue(batch.remaining(1, 123).isEmpty());
        assertTrue(batch.remaining(0, 0).isEmpty());
        assertTrue(batch.remaining(0, 124).isEmpty());
        assertEquals(Collections.singletonList(7L), batch.remaining(0, 123));
    }

    @Test public void rejectInvalidSelectionAndEmptyDateIntervals() {
        assertThrows(IllegalArgumentException.class, () -> new ExportBatch(0, 1, Collections.emptyList()));
        assertThrows(IllegalArgumentException.class, () -> new ExportBatch(0, 1, Arrays.asList(4L, 0L)));
        assertFalse(ExportBatch.validPeriod(300, 300));
        assertFalse(ExportBatch.validPeriod(600, 300));
        assertTrue(ExportBatch.validPeriod(300, 600));
    }
}
