package org.telegram.messenger.ygram;

import org.junit.Test;

import static org.junit.Assert.*;

public class StarRefTest {
    @Test public void isolatesAccountsAndPeersWithSameMessageId() {
        String key = StarRef.key(51, -99, 1);
        assertNotEquals(key, StarRef.key(51, 99, 1));
        assertNotEquals(key, StarRef.key(51, -98, 1));
        assertNull(StarRef.parse(5, key, "42:Test"));
        assertNull(StarRef.parse(0, key, "42:Test"));
        assertNotNull(StarRef.parse(51, key, "42:Test"));
    }

    @Test public void categoryChangesPreserveIdentityAndSortTime() {
        for (String name : new String[]{"", "Read later", "📘 : notes", "旅行"}) {
            StarRef original = new StarRef(-12345678901L, 85, 1760000000000L, name);
            StarRef parsed = StarRef.parse(42, StarRef.key(42, original.dialog, original.message), original.value());
            assertNotNull(parsed);
            assertEquals(original.message, parsed.message);
            assertEquals(original.dialog, parsed.dialog);
            assertEquals(original.added, parsed.added);
            assertEquals(name, parsed.category);
        }
    }

    @Test public void groupingDoesNotHideStarsInOtherCategories() {
        StarRef pinned = new StarRef(-42, 9, 3, "Travel");
        StarRef other = new StarRef(-42, 8, 2, "Work");
        StarRef older = new StarRef(-42, 7, 1, "work");
        StarRef unnamed = new StarRef(42, 1, 1, "");
        java.util.List<StarRef> refs = java.util.Arrays.asList(pinned, other, older, unnamed);
        assertEquals(java.util.Arrays.asList(pinned, unnamed), StarRef.filter(refs, null, true));
        assertEquals(java.util.Collections.singletonList(other), StarRef.filter(refs, "WORK", true));
        assertEquals(java.util.Arrays.asList(other, older), StarRef.filter(refs, "Work", false));
        assertEquals(java.util.Collections.singletonList(unnamed), StarRef.filter(refs, "", true));
        assertEquals(refs, StarRef.filter(refs, null, false));
        assertTrue(StarRef.filter(refs, "missing", true).isEmpty());
    }

    @Test public void ignoresDamagedReferencesAndOtherPreferences() {
        String key = StarRef.key(1, 2, 3);
        assertNull(StarRef.parse(1, key, 17));
        assertNull(StarRef.parse(1, key, "bad:notes"));
        assertNull(StarRef.parse(1, key, "42"));
        assertNull(StarRef.parse(1, key + ":id", "42:"));
        assertNull(StarRef.parse(1, StarRef.key(1, 0, 3), "42:"));
        assertNull(StarRef.parse(1, StarRef.key(1, 2, -1), "42:"));
        assertNull(StarRef.parse(1, "user", "42:"));
    }
}
