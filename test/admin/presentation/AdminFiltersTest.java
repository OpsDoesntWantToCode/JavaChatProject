package admin.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AdminFiltersTest {
    @Test
    void containsIgnoresCase() {
        assertTrue(AdminFilters.contains("Nguyễn Thị Lan", "thị"));
        assertTrue(AdminFilters.contains("abc", ""));
        assertTrue(AdminFilters.contains(null, ""));
        assertFalse(AdminFilters.contains(null, "a"));
    }

    @Test
    void blankToNull() {
        assertNull(AdminFilters.blankToNull("  "));
        assertNull(AdminFilters.blankToNull(null));
        assertEquals("x", AdminFilters.blankToNull(" x "));
    }

    @Test
    void thresholdParsing() {
        assertNull(AdminFilters.threshold("", "bad"));
        assertEquals(12L, AdminFilters.threshold(" 12 ", "bad"));
        assertEquals("bad", assertThrows(IllegalArgumentException.class,
                () -> AdminFilters.threshold("-1", "bad")).getMessage());
        assertEquals("bad", assertThrows(IllegalArgumentException.class,
                () -> AdminFilters.threshold("1,5", "bad")).getMessage());
        assertEquals("Số lượng quá lớn. Hãy nhập số nguyên không âm nhỏ hơn.",
                assertThrows(IllegalArgumentException.class,
                        () -> AdminFilters.threshold("99999999999999999999", "bad")).getMessage());
    }

    @Test
    void compareOperators() {
        assertTrue(AdminFilters.compare(5, "=", 5L));
        assertFalse(AdminFilters.compare(5, "<", 5L));
        assertFalse(AdminFilters.compare(5, ">", 5L));
        assertTrue(AdminFilters.compare(4, "<", 5L));
        assertTrue(AdminFilters.compare(6, ">", 5L));
        assertTrue(AdminFilters.compare(1, "=", null));
        assertThrows(IllegalArgumentException.class, () -> AdminFilters.compare(1, "!=", 1L));
    }
}
