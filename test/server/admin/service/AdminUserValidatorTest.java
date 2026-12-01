package server.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import server.admin.service.AdminUserValidator.Profile;

class AdminUserValidatorTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T05:00:00Z"), AdminUserValidator.ZONE);
    private final AdminUserValidator v = new AdminUserValidator(clock);

    private Profile profile(String username, String email, String dob) {
        return v.validateProfile(username, "Nguyễn Văn A", "  ", dob, null, email);
    }

    private void assertInvalid(Runnable r) {
        assertThrows(AdminServiceException.class, r::run);
    }

    @Test
    void usernameBoundariesAndNormalisation() {
        assertEquals("abc", profile("abc", "a@b.co", null).username());
        assertEquals("a".repeat(50), profile("a".repeat(50), "a@b.co", null).username());
        assertEquals("hai.admin", profile("  Hai.Admin ", "a@b.co", null).username());
        assertInvalid(() -> profile("ab", "a@b.co", null));
        assertInvalid(() -> profile("a".repeat(51), "a@b.co", null));
        assertInvalid(() -> profile("ab cd", "a@b.co", null));
        assertInvalid(() -> profile("ab@cd", "a@b.co", null));
        assertInvalid(() -> profile(null, "a@b.co", null));
    }

    @Test
    void emailRules() {
        assertEquals("x@y.com", profile("abc", "  X@Y.Com ", null).email());
        assertInvalid(() -> profile("abc", "xy.com", null));
        assertInvalid(() -> profile("abc", "x@y", null));
        assertInvalid(() -> profile("abc", "xé@y.com", null));
        assertInvalid(() -> profile("abc", "a".repeat(96) + "@b.co", null));
        assertInvalid(() -> profile("abc", null, null));
    }

    @Test
    void blankAddressBecomesNull() {
        assertNull(profile("abc", "a@b.co", null).address());
    }

    @Test
    void dobMustNotBeInTheFuture() {
        assertEquals(LocalDate.of(2026, 11, 30), profile("abc", "a@b.co", "2026-11-30").dob());
        assertInvalid(() -> profile("abc", "a@b.co", "2026-12-01"));
        assertInvalid(() -> profile("abc", "a@b.co", "30/11/2000"));
        assertNull(profile("abc", "a@b.co", " ").dob());
    }

    @Test
    void extremeYearsAreRejectedWithFriendlyError() {
        assertEquals(LocalDate.of(2026, 1, 1), v.parseFilterDate("2026-01-01"));
        assertInvalid(() -> v.parseFilterDate("+999999999-12-31"));
        assertInvalid(() -> v.parseFilterDate("-999999999-01-01"));
        assertInvalid(() -> v.parseFilterDate("2101-01-01"));
        assertInvalid(() -> v.parseFilterDate("1899-12-31"));
        assertInvalid(() -> profile("abc", "a@b.co", "-999999999-01-01"));
        assertInvalid(() -> profile("abc", "a@b.co", "1899-12-31"));
        assertEquals(LocalDate.of(1900, 1, 1), profile("abc", "a@b.co", "1900-01-01").dob());
    }

    @Test
    void lowerCasingIgnoresDefaultLocale() {
        java.util.Locale old = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"));
            Profile p = profile("Ismail", "ISMAIL@B.CO", null);
            assertEquals("ismail", p.username());
            assertEquals("ismail@b.co", p.email());
        } finally {
            java.util.Locale.setDefault(old);
        }
    }

    @Test
    void genderAndFullName() {
        assertEquals("FEMALE", v.validateProfile("abc", "A", null, null, "FEMALE", "a@b.co").gender());
        assertInvalid(() -> v.validateProfile("abc", "A", null, null, "male", "a@b.co"));
        assertInvalid(() -> v.validateProfile("abc", "  ", null, null, null, "a@b.co"));
        assertInvalid(() -> v.validateProfile("abc", "a".repeat(101), null, null, null, "a@b.co"));
    }

    @Test
    void passwordRules() {
        assertInvalid(() -> v.validatePassword("12345"));
        assertEquals("123456", v.validatePassword("123456"));
        assertEquals(" 12345 ", v.validatePassword(" 12345 "), "mật khẩu không bị strip");
        assertEquals("ệ".repeat(24), v.validatePassword("ệ".repeat(24)));
        assertInvalid(() -> v.validatePassword("ệ".repeat(25)));
        assertInvalid(() -> v.validatePassword("        "));
        assertInvalid(() -> v.validatePassword(null));
    }

    @Test
    void statusIdAndLimit() {
        assertEquals("LOCKED", v.validateStatus("LOCKED"));
        assertInvalid(() -> v.validateStatus("locked"));
        assertInvalid(() -> v.validateUserId(0));
        assertEquals(200, v.validateLimit(null));
        assertEquals(1000, v.validateLimit(1000));
        assertInvalid(() -> v.validateLimit(1001));
        assertInvalid(() -> v.validateLimit(0));
        assertInvalid(() -> v.parseFilterDate("2026/01/01"));
    }

    @Test
    void escapesLikeWildcards() {
        assertEquals("a\\%b\\_c\\\\d", AdminUserValidator.escapeLike("a%b_c\\d"));
        assertEquals("%a\\%%", AdminUserValidator.likePattern(" a% "));
        assertNull(AdminUserValidator.likePattern("  "));
    }
}

