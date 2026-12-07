package server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class UserInputValidatorTest {
    private final UserInputValidator validator =
            new UserInputValidator(Clock.fixed(Instant.parse("2026-12-03T09:00:00Z"), UserInputValidator.ZONE));

    @Test
    void normalizeUsernameAndEmail() {
        assertEquals("minh.dev", validator.normalizeUsername("  @Minh.Dev "));
        assertEquals("minh@example.com", validator.normalizeEmail("  MINH@Example.COM "));
        assertThrows(ServiceException.class, () -> validator.normalizeUsername("ab"));
        assertThrows(ServiceException.class, () -> validator.normalizeEmail("khong-hop-le"));
    }

    @Test
    void validateDobAndPassword() {
        assertEquals(LocalDate.of(2005, 8, 20), validator.parseDob("2005-08-20"));
        assertNull(validator.parseDob("   "));
        assertThrows(ServiceException.class, () -> validator.parseDob("2027-01-01"));
        assertThrows(ServiceException.class, () -> validator.validatePassword("12345"));
        assertThrows(ServiceException.class, () -> validator.validatePassword("a".repeat(73)));
        assertEquals("User@123", validator.validatePassword("User@123"));
    }

    @Test
    void validateMessageAndLikePattern() {
        assertEquals("%100\\%%", UserInputValidator.likePattern(" 100% "));
        assertThrows(ServiceException.class, () -> validator.validateMessageContent("   "));
        assertEquals(100, validator.validateLimit(null, 100, 500));
        assertThrows(ServiceException.class, () -> validator.validateLimit(501, 100, 500));
    }
}
