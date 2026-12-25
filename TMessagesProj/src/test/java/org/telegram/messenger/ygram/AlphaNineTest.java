package org.telegram.messenger.ygram;

import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class AlphaNineTest {
    @Test public void rebindingDoesNotPostponeFade() {
        StickerTimer timer = new StickerTimer();
        assertEquals(5000, timer.bind(0, -7, 1, 100, false));
        for (long t = 101; t < 5100; ++t) {
            assertEquals(5100 - t, timer.bind(0, -7, 1, t, false));
            assertTrue(timer.visible(t));
        }
        assertFalse(timer.visible(5100));
        assertEquals(0, timer.bind(0, -7, 1, 6000, false));
    }

    @Test public void interactionStartsFreshFiveSeconds() {
        StickerTimer timer = new StickerTimer();
        timer.bind(0, -7, 1, 100, false);
        assertEquals(5000, timer.bind(0, -7, 1, 5000, true));
        assertTrue(timer.visible(9999));
        assertFalse(timer.visible(10000));
        assertEquals(5000, timer.bind(0, -7, 1, 13000, true));
    }

    @Test public void recycledStickerGetsIndependentClock() {
        StickerTimer timer = new StickerTimer();
        timer.bind(0, -7, 1, 100, false);
        assertEquals(5000, timer.bind(0, -7, 2, 200, false));
        assertEquals(5000, timer.bind(0, -8, 2, 300, false));
        assertEquals(5000, timer.bind(1, -8, 2, 400, false));
    }

    @Test public void previewSurvivesMetadataRefreshButNeverCrossesDialogs() {
        StarRef before = new StarRef(-8, 7, 101, "");
        Map<StarRef, String> page = new HashMap<>();
        page.put(before, "test");
        assertEquals("test", page.get(new StarRef(-8, 7, 101, "new", 1)));
        assertNull(page.get(new StarRef(-9, 7, 101, "")));
        assertNull(page.get(new StarRef(-8, 8, 101, "")));
        assertNull(page.get(new StarRef(8, 7, 101, "")));
    }

    @Test public void pinsSortBeforeNewerStarsAndStayLocal() {
        StarRef pinned = new StarRef(9, 2, 10, "old", 1);
        StarRef newer = new StarRef(9, 3, 20, "new");
        assertTrue(StarRef.compare(pinned, newer) < 0);
        assertTrue(StarRef.compare(newer, pinned) > 0);
        assertEquals(5, StarRef.MAX_PINS);
        assertNotEquals(StarRef.pinsKey(6), StarRef.pinsKey(66));
        assertEquals("10:old", pinned.value());
        assertNull(StarRef.parse(9, StarRef.pinsKey(9), "10:old"));
    }
}