package org.telegram.messenger.ygram;

import org.junit.Test;
import static org.junit.Assert.*;

public class SafetyPolicyTest {
    @Test public void respectServerWaitAndStopOnAbuseSignals() {
        assertEquals(65, SafetyPolicy.waitSeconds("FLOOD_WAIT_65"));
        assertEquals(1800, SafetyPolicy.waitSeconds("FLOOD_PREMIUM_WAIT_1800"));
        assertEquals(17, SafetyPolicy.waitSeconds("SLOWMODE_WAIT_17"));
        assertEquals(-1, SafetyPolicy.waitSeconds("PEER_FLOOD"));
        assertEquals(-1, SafetyPolicy.waitSeconds("FLOOD_WAIT_unknown"));
        assertEquals(0, SafetyPolicy.waitSeconds("CHAT_ADMIN_REQUIRED"));
        assertEquals(0, SafetyPolicy.waitSeconds(null));
    }

    @Test public void waitCannotBeShortenedByOtherFailures() {
        assertEquals(25000, SafetyPolicy.until(10000, 25000, 5));
        assertEquals(30000, SafetyPolicy.until(10000, 25000, 20));
        assertEquals(Long.MAX_VALUE, SafetyPolicy.until(10000, Long.MAX_VALUE, 20));
    }

    @Test public void limitsAreExplicitAndFailClosed() {
        assertFalse(SafetyPolicy.acceptsBatch(0));
        assertTrue(SafetyPolicy.acceptsBatch(2));
        assertFalse(SafetyPolicy.acceptsBatch(10000));
        assertTrue(SafetyPolicy.canAddMedia(0, 1024));
        assertFalse(SafetyPolicy.canAddMedia(1, Long.MAX_VALUE));
        assertFalse(SafetyPolicy.canAddMedia(0, -1));
    }
}
