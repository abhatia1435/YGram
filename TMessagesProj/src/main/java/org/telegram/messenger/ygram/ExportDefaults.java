package org.telegram.messenger.ygram;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public final class ExportDefaults {
    private ExportDefaults() {}

    /** Seven local calendar dates ending today, represented by an exclusive upper bound. */
    public static long[] week(Calendar now) {
        Calendar day = (Calendar) now.clone();
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        day.add(Calendar.DATE, 1);
        long end = day.getTimeInMillis() / 1000;
        day.add(Calendar.DATE, -7);
        return new long[]{day.getTimeInMillis() / 1000, end};
    }

    public static String name(String title, Calendar now) {
        String safe = title == null ? "" : title.replaceAll("[\\\\/:*?\"<>|\\p{Cc}\\p{Cf}]", "_")
                .trim().replaceFirst("^\\.+", "").trim();
        if (safe.isEmpty()) safe = "Chat";
        if (safe.codePointCount(0, safe.length()) > 50) safe = safe.substring(0, safe.offsetByCodePoints(0, 50));
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(now.getTimeZone());
        return safe + " " + format.format(now.getTime()) + " ChatExport-YGram.zip";
    }
}
