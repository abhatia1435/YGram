package org.telegram.messenger.ygram;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class MenuOrderTest {
    @Test public void ignoresRemovedAndDuplicateIdsAndAppendsNewActions() {
        List<Integer> defaults = Arrays.asList(8, 3, 701, 705);
        assertEquals(Arrays.asList(701, 8, 3, 705), MenuOrder.read("701,broken,99,701,8", defaults));
        assertEquals(defaults, MenuOrder.read("", defaults));
    }

    @Test public void onlyMovesExistingRowsWithinTheirGroup() {
        List<Integer> ids = Arrays.asList(8, 701, 999, 8, 14, 13);
        List<CharSequence> labels = Arrays.asList("reply", "save", "fixed", "reply", "unpin", "pin");
        List<Integer> icons = Arrays.asList(10, 20, 30, 40, 50, 60);
        MenuOrder.apply(Arrays.asList(705, 13, 701, 8), Collections.singletonMap(14, 13), ids, labels, icons);
        assertEquals(Arrays.asList(701, 8, 999, 14, 13, 8), ids);
        assertEquals(Arrays.asList("save", "reply", "fixed", "unpin", "pin", "reply"), labels);
        assertEquals(Arrays.asList(20, 10, 30, 50, 60, 40), icons);
    }

    @Test public void leavesMismatchedColumnsUntouched() {
        List<Integer> ids = Arrays.asList(8, 701);
        MenuOrder.apply(Arrays.asList(701, 8), Collections.emptyMap(), ids,
                Arrays.asList("reply", "save"), Collections.singletonList(10));
        assertEquals(Arrays.asList(8, 701), ids);
    }
}
