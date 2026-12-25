package org.telegram.messenger.ygram;

import org.junit.Test;
import static org.junit.Assert.*;

public class BatchPolicyTest {
    @Test public void channelParticipantUsesPeerIdentity() {
        assertTrue(BatchPolicy.matches(42, 42, 0));
        assertFalse(BatchPolicy.matches(42, 41, 42));
        assertTrue(BatchPolicy.matches(42, 0, 42));
        assertFalse(BatchPolicy.matches(42, -42, 42));
        assertFalse(BatchPolicy.matches(0, 0, 0));
    }
    @Test public void noImplicitDemotion() {
        assertFalse(BatchPolicy.remove(true, true, false, true));
        assertFalse(BatchPolicy.remove(true, true, true, false));
        assertTrue(BatchPolicy.remove(true, true, true, true));
        assertTrue(BatchPolicy.remove(true, false, false, false));
        assertFalse(BatchPolicy.remove(false, false, true, true));
    }

    @Test public void skipDuplicatesAndRespectFreeSlots() {
        assertFalse(BatchPolicy.fits(0, 0, 120));
        assertTrue(BatchPolicy.fits(2, 118, 120));
        assertFalse(BatchPolicy.fits(3, 118, 120));
        assertFalse(BatchPolicy.fits(1, 120, 120));
    }

    @Test public void onlySameAccountCanAdvance() {
        assertTrue(BatchPolicy.canContinue(1, 1, 42L, 42L, false));
        assertFalse(BatchPolicy.canContinue(1, 1, 42L, 42L, true));
        assertFalse(BatchPolicy.canContinue(1, 0, 42L, 42L, false));
        assertFalse(BatchPolicy.canContinue(1, 1, 42L, 12L, false));
        assertFalse(BatchPolicy.canContinue(1, 1, 0L, 0L, false));
    }
}
