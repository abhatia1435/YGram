package org.telegram.messenger.ygram;

import org.junit.Test;
import static org.junit.Assert.*;

public class SavedTabCountsTest {
    @Test public void firstFrameUsesAvailableTabsWithoutOverwritingLiveCountsOrGroups() {
        int[] cached = {7, 2, 0, 4, 0, 1, 50, 20, 3};
        SavedTabCounts snapshot = new SavedTabCounts(23, cached);
        cached[0] = 0;
        int[] media = {-1, -1, -1, 0, -1, -1, 0, -1, -1};
        assertTrue(snapshot.seed(23, media));
        assertArrayEquals(new int[]{7, 2, 0, 0, 0, 1, 0, -1, 3}, media);
    }

    @Test public void anotherAccountNeverInheritsSavedTabs() {
        int[] media = {-1, -1, -1, -1, -1, -1, 0, -1, -1};
        int[] initial = media.clone();
        assertFalse(new SavedTabCounts(23, new int[]{5, 3, 2}).seed(24, media));
        assertFalse(new SavedTabCounts(0, new int[]{2}).seed(0, media));
        assertArrayEquals(initial, media);
    }

    @Test public void noCachedMediaDoesNotPretendTheCategoryListIsReady() {
        int[] media = {-1, -1, -1, -1, -1, -1, 0, -1, -1};
        assertFalse(new SavedTabCounts(23, new int[]{0, -1, 0, 0, -1, 0, 2, 2, 0}).seed(23, media));
    }
}