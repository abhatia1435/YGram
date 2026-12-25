package org.telegram.messenger.ygram;

import org.junit.Test;
import static org.junit.Assert.*;

public class InterfaceStyleTest {
    @Test public void defaultsAreSafe() {
        assertSame(InterfaceStyle.TELEGRAM, InterfaceStyle.resolve(null));
        assertSame(InterfaceStyle.TELEGRAM, InterfaceStyle.resolve("future"));
        for (InterfaceStyle style : InterfaceStyle.values()) assertSame(style, InterfaceStyle.resolve(style.name()));
    }

    @Test public void stylesKeepSeparateEffects() {
        assertEquals(YGramOption.FLAT.key, InterfaceStyle.TELEGRAM.flatKey());
        assertTrue(InterfaceStyle.MATERIAL.flatDefault());
        assertEquals(2, InterfaceStyle.values().length);
        assertSame(InterfaceStyle.TELEGRAM, InterfaceStyle.resolve("GLASS"));
        assertNotEquals(InterfaceStyle.TELEGRAM.flatKey(), InterfaceStyle.MATERIAL.flatKey());
    }
}
