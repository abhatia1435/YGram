package org.telegram.messenger.ygram;

import org.junit.Test;
import static org.junit.Assert.*;

public class CategoryNavigationTest {
    @Test public void tagsNeverTrapDragsOnNonFirstCategories() {
        for (int id = 0; id < 4; id++) {
            for (boolean forward : new boolean[] {true, false}) {
                assertTrue(CategoryNavigation.allowParent(true, forward, id == 0, id == 3, false, false));
            }
        }
    }

    @Test public void regularPagesKeepDragsUntilTheCorrectBoundary() {
        for (int id = 0; id < 4; id++) {
            assertEquals(id == 3, CategoryNavigation.allowParent(false, true, id == 0, id == 3, false, false));
            assertEquals(id == 0, CategoryNavigation.allowParent(false, false, id == 0, id == 3, false, false));
        }
    }

    @Test public void aSingleTabPassesEitherDirection() {
        assertTrue(CategoryNavigation.allowParent(false, true, true, true, false, false));
        assertTrue(CategoryNavigation.allowParent(false, false, true, true, false, false));
    }

    @Test public void headerAndModalStateVetoNavigation() {
        for (boolean tags : new boolean[] {true, false}) {
            for (boolean forward : new boolean[] {true, false}) {
                assertFalse(CategoryNavigation.allowParent(tags, forward, true, true, true, false));
                assertFalse(CategoryNavigation.allowParent(tags, forward, true, true, false, true));
            }
        }
    }
}
