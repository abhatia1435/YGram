package org.telegram.messenger.ygram;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Device-local ordering of actions that the host menu already permits. */
public final class MenuOrder {
    private MenuOrder() {}

    public static List<Integer> read(String saved, List<Integer> defaults) {
        ArrayList<Integer> result = new ArrayList<>();
        for (String token : saved.split(",")) {
            try {
                int id = Integer.parseInt(token);
                if (defaults.contains(id) && !result.contains(id)) result.add(id);
            } catch (NumberFormatException ignored) {
                // Ignore stale preference entries independently.
            }
        }
        for (int id : defaults) if (!result.contains(id)) result.add(id);
        return result;
    }

    /** Stable insertion sort within each supported run. Unknown actions form boundaries. */
    public static void apply(List<Integer> order, Map<Integer, Integer> variants,
                             List<Integer> ids, List<CharSequence> labels, List<Integer> icons) {
        if (ids.size() != labels.size() || ids.size() != icons.size()) return;
        int[] ranks = new int[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            Integer group = variants.get(ids.get(i));
            int rank = order.indexOf(group == null ? ids.get(i) : group);
            int j = i;
            while (rank >= 0 && j > 0 && ranks[j - 1] > rank) {
                Collections.swap(ids, j, j - 1);
                Collections.swap(labels, j, j - 1);
                Collections.swap(icons, j, j - 1);
                ranks[j] = ranks[j - 1];
                j--;
            }
            ranks[j] = rank;
        }
    }
}
