package org.telegram.ui.ygram;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;
import static org.telegram.ui.ygram.AccountSwitch.*;

public class AccountSwitchTest {
    @Test public void stationaryAvatarBlendIsSymmetricMonotonicAndClamped() {
        float last = 0f;
        for (int i = 0; i <= 120; i++) {
            float travel = i / 100f;
            float value = AccountSwitch.blend(travel);
            assertEquals(value, AccountSwitch.blend(-travel), 0f);
            assertTrue(value >= last && value <= 1f);
            last = value;
        }
        assertEquals(0f, AccountSwitch.blend(0), 0f);
        assertEquals(1f, last, 0f);
    }

    @Test public void cyclesBothWaysThroughLoginOrderIncludingGaps() {
        List<Integer> slots = Arrays.asList(2, 0, 3);
        assertEquals(0, neighbor(slots, 2, -1));
        assertEquals(3, neighbor(slots, 2, 1));
        assertEquals(2, neighbor(slots, 3, -1));
        assertEquals(2, neighbor(slots, 0, 1));
        assertEquals(1, neighbor(Arrays.asList(1, 3), 3, 1));
        assertEquals(1, neighbor(Arrays.asList(1, 3), 3, -1));
    }

    @Test public void ignoresSingleAccountAndMissingSource() {
        assertEquals(-1, neighbor(Collections.singletonList(0), 0, -1));
        assertEquals(-1, neighbor(Arrays.asList(1, 2), 0, 1));
        assertEquals(-1, neighbor(Arrays.asList(1, 2), 1, 0));
    }

    @Test public void onlyClaimsClearVerticalDrags() {
        assertFalse(vertical(0, 8, 8));
        assertFalse(vertical(18, 16, 8));
        assertTrue(vertical(4, -12, 8));
        assertTrue(vertical(2, 12, 8));
    }

    @Test public void distanceOrFlingButNotJitterOrReversal() {
        assertTrue(commit(-16, 0));
        assertTrue(commit(20, 140));
        assertTrue(commit(7, 620));
        assertTrue(commit(-6, -900));
        assertFalse(commit(-14, -330));
        assertFalse(commit(2, 1000));
        assertFalse(commit(20, -610));
        assertFalse(commit(-19, 600));
    }

    @Test public void keepsSectionAcrossDifferentTabLayouts() {
        assertEquals(1, positionFor(sectionAt(1, false, false), false, true)); // Contacts
        assertEquals(1, positionFor(Section.CHATS, true, false));
        assertEquals(2, positionFor(Section.SETTINGS, true, false));
        assertEquals(2, positionFor(Section.CALLS, false, true));
        assertEquals(3, positionFor(Section.PROFILE, true, false));
        assertEquals(0, positionFor(Section.NEWS, true, false));
    }

    @Test public void missingSectionOpensChatsInsteadOfAnotherTab() {
        assertEquals(1, positionFor(Section.CONTACTS, true, false));
        assertEquals(0, positionFor(Section.SETTINGS, false, true));
        assertEquals(0, positionFor(Section.NEWS, false, true));
        assertEquals(1, positionFor(Section.CALLS, true, false));
    }
}
