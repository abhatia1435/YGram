package org.telegram.messenger.ygram;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.HashSet;

import static org.junit.Assert.*;

public class YGramOptionTest {
    @Test public void publicDefaultsKeepExperimentalToolsOff() {
        assertFalse(YGramOption.ACTIVITY.defaultValue);
        assertFalse(YGramOption.STARRED.defaultValue);
        assertFalse(YGramOption.TIMED_PHOTOS.defaultValue);
    }

    @Test public void baselineIgnoresPrototypePreferencesAndKeepsGlassIndependent() {
        for (YGramOption option : YGramOption.values()) {
            assertNotEquals("ygram_material_expressive", option.key);
            assertNotEquals("ygram_control_haptics", option.key);
        }
        assertEquals(0xf, YGramOption.visualFlags(0xf, 0x3));
        YGramOption.FLAT.set(true);
        assertEquals(0xc, YGramOption.visualFlags(0xf, 0x3));
    }

    @Test public void forwardingDefaultsCanBeOverriddenSeparately() {
        assertTrue(YGramOption.QUICK_FORWARD.enabled());
        assertTrue(YGramOption.HIDE_FORWARD_NAME.enabled());
        YGramOption.QUICK_FORWARD.set(false);
        assertFalse(YGramOption.QUICK_FORWARD.enabled());
        assertTrue(YGramOption.HIDE_FORWARD_NAME.enabled());
        YGramOption.HIDE_FORWARD_NAME.set(false);
        YGramOption.QUICK_FORWARD.set(true);
        assertTrue(YGramOption.QUICK_FORWARD.enabled());
        assertFalse(YGramOption.HIDE_FORWARD_NAME.enabled());
    }

    @Test public void profileNumbersKeepDialogTypesDistinct() {
        assertEquals(9200000000L, ProfileIds.number(9200000000L, 0, false));
        assertEquals(-42L, ProfileIds.number(0, 42, false));
        assertEquals(-1000000000042L, ProfileIds.number(0, 42, true));
    }

    @Test public void onlyInitializeActiveSlotsAndSelectedLoginAtStartup() {
        assertTrue(YGramOption.warmAccount(0, 0, false));
        assertTrue(YGramOption.warmAccount(3, 1, true));
        assertFalse(YGramOption.warmAccount(2, 1, false));
        YGramOption.setAvailable(false);
        assertTrue(YGramOption.warmAccount(2, 1, false));
    }

    @Test public void flatModeOnlyMasksVisualEffects() {
        assertEquals(7, YGramOption.visualFlags(7, 3));
        YGramOption.FLAT.set(true);
        assertEquals(4, YGramOption.visualFlags(7, 3));
        assertEquals(0, YGramOption.visualFlags(2, 3));
        YGramOption.setAvailable(false);
        assertEquals(7, YGramOption.visualFlags(7, 3));
    }

    @Test public void displayRangesAndDefaults() {
        assertEquals(60, YGramOption.stickerPercent(-1));
        assertEquals(100, YGramOption.stickerPercent(4));
        assertEquals(110, YGramOption.stickerPercent(500));
        assertEquals(0, YGramOption.downloadPercent(-1, 50));
        assertEquals(0, YGramOption.downloadPercent(5, 0));
        assertEquals(33, YGramOption.downloadPercent(1, 3));
        assertEquals(50, YGramOption.downloadPercent(1L << 60, 1L << 61));
        assertEquals(100, YGramOption.downloadPercent(55, 50));
        assertTrue(YGramOption.CONFIRM_VOICE.enabled());
        assertFalse(YGramOption.HIDE_STORIES.enabled());
    }

    @Before
    public void loadDefaults() {
        for (YGramOption option : YGramOption.values()) option.set(option.defaultValue);
        YGramOption.setAvailable(true);
    }

    @After
    public void reset() {
        YGramOption.setAvailable(false);
        for (YGramOption option : YGramOption.values()) option.set(false);
    }

    @Test
    public void disabledOverlayPreservesStockBehaviorEvenWithStoredOptions() {
        YGramOption.setAvailable(false);
        for (YGramOption option : YGramOption.values()) {
            option.set(true);
            assertFalse(option.enabled());
        }
        assertTrue(YGramOption.allowChannelPull(false));
        assertTrue(YGramOption.allowNextVoice(true, true));
    }

    @Test
    public void defaultsProtectAgainstAccidentalCallsAndGreetingSends() {
        assertTrue(YGramOption.MASK_PHONE.enabled());
        assertTrue(YGramOption.CONFIRM_CALL.enabled());
        assertTrue(YGramOption.DISABLE_GREETING_TAP.enabled());
        assertFalse(YGramOption.SHOW_SECONDS.enabled());
        assertTrue(YGramOption.allowChannelPull(false));
        assertTrue(YGramOption.allowNextVoice(true, true));
    }

    @Test
    public void extraFeedbackCanBeDisabledIndependently() {
        assertFalse(YGramOption.ACTIVITY.enabled());
        assertTrue(YGramOption.EXTRA_HAPTICS.enabled());
        assertTrue(YGramOption.PREVIEW_HOLD.enabled());
        YGramOption.EXTRA_HAPTICS.set(false);
        assertFalse(YGramOption.EXTRA_HAPTICS.enabled());
        assertFalse(YGramOption.ACTIVITY.enabled());
        assertTrue(YGramOption.QUICK_FORWARD.enabled());
        YGramOption.EXTRA_HAPTICS.set(true);
    }

    @Test
    public void eachSettingUsesAnIndependentKey() {
        HashSet<String> keys = new HashSet<>();
        for (YGramOption option : YGramOption.values()) {
            assertTrue(option.key.startsWith("ygram_"));
            assertTrue(keys.add(option.key));
            option.set(!option.defaultValue);
            for (YGramOption other : YGramOption.values()) {
                assertEquals(other == option ? !other.defaultValue : other.defaultValue, other.enabled());
            }
            option.set(option.defaultValue);
        }
    }

    @Test
    public void disablingChannelJumpPreservesForumNavigation() {
        YGramOption.STOP_CHANNEL_JUMP.set(true);
        assertFalse(YGramOption.allowChannelPull(false));
        assertTrue(YGramOption.allowChannelPull(true));
        YGramOption.STOP_CHANNEL_JUMP.set(false);
        assertTrue(YGramOption.allowChannelPull(false));
    }

    @Test
    public void stopVoiceAutoplayLeavesRoundVideoOnlyQueueAlone() {
        YGramOption.STOP_VOICE_AUTOPLAY.set(true);
        assertFalse(YGramOption.allowNextVoice(true, true));
        assertFalse(YGramOption.allowNextVoice(true, false));
        assertFalse(YGramOption.allowNextVoice(false, true));
        assertTrue(YGramOption.allowNextVoice(false, false));
        YGramOption.STOP_VOICE_AUTOPLAY.set(false);
        assertTrue(YGramOption.allowNextVoice(false, true));
    }
}
