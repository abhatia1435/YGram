package org.telegram.messenger.ygram;

import org.junit.Test;
import static org.junit.Assert.*;

public class ExportFilterTest {
    @Test public void noCriteriaPreservesAllMessages() {
        assertTrue(new ExportFilter("", "").accepts(-12,null,null));
    }
    @Test public void multiplePeopleAndBotsUseExactIdentity() {
        ExportFilter f = new ExportFilter(" @Example_bot, 123, -456 ", "");
        assertTrue(f.accepts(999,"example_BOT",null));
        assertTrue(f.accepts(123,null,""));
        assertTrue(f.accepts(-456,null,""));
        assertFalse(f.accepts(999,"another_example_bot","example_bot"));
        assertFalse(f.accepts(456,null,""));
    }
    @Test public void keywordIsLiteralCaseInsensitiveSubstring() {
        ExportFilter f = new ExportFilter("", "a.b[1]");
        assertTrue(f.accepts(1,null,"prefix A.b[1] suffix"));
        assertFalse(f.accepts(1,null,"aXb1"));
        assertFalse(f.accepts(1,null,null));
    }
    @Test public void globAndSenderAreCombined() {
        ExportFilter f = new ExportFilter("45", "A**z?!");
        assertTrue(f.accepts(45,null,"abc\nz3!"));
        assertTrue(f.accepts(45,null,"azZ!"));
        assertFalse(f.accepts(45,null,"az!"));
        assertFalse(f.accepts(3,null,"azZ!"));
    }
    @Test public void matchesUnicode() {
        assertTrue(new ExportFilter("", "☀️*好").accepts(1,null,"☀️你好"));
    }
    @Test(expected=IllegalArgumentException.class) public void emptyIdentityCannotBroadenSelection() {
        new ExportFilter("alice, , bob","");
    }
    @Test(expected=IllegalArgumentException.class) public void invalidIdFailsClosed() {
        new ExportFilter("9223372036854775808","");
    }
}
