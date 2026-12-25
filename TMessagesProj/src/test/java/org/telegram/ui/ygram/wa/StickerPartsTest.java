package org.telegram.ui.ygram.wa;

import org.junit.Test;
import static org.junit.Assert.*;

public class StickerPartsTest {
    @Test public void bounds() {
        assertFalse(StickerParts.supported(2));
        assertTrue(StickerParts.supported(3));
        assertTrue(StickerParts.supported(300));
        assertFalse(StickerParts.supported(301));
    }

    @Test public void allSupportedSetsHaveValidPartsAndFullCoverage() {
        for (int total = 3; total <= 300; total++) {
            StickerParts seq = new StickerParts(total);
            assertEquals(0, seq.start(0));
            for (int part = 0; part < seq.count; part++) {
                int size = seq.start(part + 1) - seq.start(part);
                assertTrue(size >= 3 && size <= 30);
            }
            assertEquals(total, seq.start(seq.count));
        }
    }

    @Test public void thirtyOneStickersDoNotLeaveOneOrphan() {
        StickerParts seq = new StickerParts(31);
        assertEquals(2, seq.count);
        assertEquals(15, seq.start(1));
    }

    @Test public void threeImportsOpenInOrderAndStop() {
        StickerParts seq = new StickerParts(61);
        assertEquals(0, seq.current());
        assertTrue(seq.advance(true));
        assertEquals(1, seq.current());
        assertTrue(seq.advance(true));
        assertEquals(2, seq.current());
        assertFalse(seq.advance(true));
        assertFalse(seq.advance(true));
    }

    @Test public void cancellationEndsTheQueue() {
        StickerParts seq = new StickerParts(90);
        assertTrue(seq.advance(true));
        assertFalse(seq.advance(false));
        assertFalse(seq.advance(true));
    }
}
