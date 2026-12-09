package admin.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.DateTimeException;
import org.junit.jupiter.api.Test;

class AdminDateRangeTest {
    @Test
    void emptyFieldsMeanUnbounded() {
        AdminDateRange range = AdminDateRange.parse("", "  ");
        assertNull(range.start());
        assertNull(range.end());
        assertNull(range.fromIso());
        assertNull(range.toIso());
    }

    @Test
    void parsesVietnameseDates() {
        AdminDateRange range = AdminDateRange.parse("01/11/2026", "30/11/2026");
        assertEquals("2026-11-01", range.fromIso());
        assertEquals("2026-11-30", range.toIso());
    }

    @Test
    void rejectsImpossibleDate() {
        assertThrows(DateTimeException.class, () -> AdminDateRange.parse("31/02/2026", ""));
    }

    @Test
    void rejectsWrongPattern() {
        assertThrows(DateTimeException.class, () -> AdminDateRange.parse("2026-11-01", ""));
    }

    @Test
    void rejectsReversedRange() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> AdminDateRange.parse("02/11/2026", "01/11/2026"));
        assertEquals("Từ ngày phải nhỏ hơn hoặc bằng Đến ngày.", ex.getMessage());
    }
}
