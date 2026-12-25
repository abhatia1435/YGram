package org.telegram.messenger.ygram;

import org.junit.Test;
import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.*;

public class ExportDefaultsTest {
    private Calendar date(String zone, int month, int day) {
        Calendar now = Calendar.getInstance(TimeZone.getTimeZone(zone));
        now.clear();
        now.set(2026, month, day, 20, 45, 19);
        return now;
    }

    @Test public void includesTodayAcrossNewYear() {
        Calendar now = date("Asia/Kolkata", Calendar.JANUARY, 2);
        long[] week = ExportDefaults.week(now);
        assertEquals(20, now.get(Calendar.HOUR_OF_DAY));
        assertEquals(7 * 86400L, week[1] - week[0]);
        now.setTimeInMillis(week[0] * 1000);
        assertEquals(2025, now.get(Calendar.YEAR));
        assertEquals(Calendar.DECEMBER, now.get(Calendar.MONTH));
        assertEquals(27, now.get(Calendar.DAY_OF_MONTH));
        assertEquals(0, now.get(Calendar.HOUR_OF_DAY));
        now.setTimeInMillis(week[1] * 1000 - 1);
        assertEquals(2, now.get(Calendar.DAY_OF_MONTH));
        assertEquals(23, now.get(Calendar.HOUR_OF_DAY));
    }

    @Test public void localCalendarSurvivesDaylightSaving() {
        long[] week = ExportDefaults.week(date("America/New_York", Calendar.MARCH, 9));
        assertEquals(167 * 3600L, week[1] - week[0]);
    }

    @Test public void filenameUsesTheChatLocalDateAndSafeComponent() {
        Calendar now = date("America/Los_Angeles", Calendar.MARCH, 9);
        assertEquals("Family 2026-03-09 ChatExport-YGram.zip", ExportDefaults.name("Family", now));
        assertEquals("Chat 2026-03-09 ChatExport-YGram.zip", ExportDefaults.name("...", now));
        String name = ExportDefaults.name("../test\\folder:*?\n\u202efake", now);
        assertFalse(name.contains("/"));
        assertFalse(name.contains("\\"));
        assertFalse(name.contains("\u202e"));
        assertFalse(name.contains("\n"));
        assertTrue(ExportDefaults.name("📸".repeat(60), now).startsWith("📸".repeat(50) + " "));
    }
}
