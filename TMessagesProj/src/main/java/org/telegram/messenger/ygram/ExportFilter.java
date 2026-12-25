package org.telegram.messenger.ygram;

import java.util.HashSet;
import java.util.Locale;

/** Literal substring search with optional glob operators. Never run user-supplied regular expressions. */
public final class ExportFilter {
    private final HashSet<Long> ids = new HashSet<>();
    private final HashSet<String> usernames = new HashSet<>();
    private final String pattern;

    public ExportFilter(String senders, String query) {
        if (!senders.trim().isEmpty()) {
            for (String raw : senders.split(",", -1)) {
                String value = raw.trim().toLowerCase(Locale.ROOT);
                if (value.matches("-?[1-9][0-9]*")) ids.add(Long.parseLong(value));
                else if (value.matches("@?[a-z][a-z0-9_]{0,31}")) usernames.add(value.replace("@", ""));
                else throw new IllegalArgumentException();
            }
        }
        pattern = query.isEmpty() ? "" : "*" + query.toLowerCase(Locale.ROOT) + "*";
    }

    public boolean accepts(long sender, String username, String text) {
        if ((!ids.isEmpty() || !usernames.isEmpty()) && !ids.contains(sender)
                && (username == null || !usernames.contains(username.toLowerCase(Locale.ROOT)))) return false;
        if (pattern.isEmpty()) return true;
        String s = text == null ? "" : text.toLowerCase(Locale.ROOT);
        int i = 0, j = 0, star = -1, retry = 0;
        while (i < s.length()) {
            if (j < pattern.length() && pattern.charAt(j) == '*') {
                star = j++;
                retry = i;
            } else if (j < pattern.length() && (pattern.charAt(j) == '?' || pattern.charAt(j) == s.charAt(i))) {
                i++;
                j++;
            } else if (star >= 0) {
                i = ++retry;
                j = star + 1;
            } else return false;
        }
        while (j < pattern.length() && pattern.charAt(j) == '*') j++;
        return j == pattern.length();
    }
}
