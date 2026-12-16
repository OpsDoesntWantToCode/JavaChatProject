package server.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử băm và xác thực mật khẩu BCrypt theo {@link PasswordUtil}.
 */
class PasswordUtilTest {

    @Test
    void hashUsesRandomSaltAndVerifiesCorrectPassword() {
        String hash1 = PasswordUtil.hashPassword("Admin@2026");
        String hash2 = PasswordUtil.hashPassword("Admin@2026");

        assertNotEquals("Admin@2026", hash1);
        assertTrue(hash1.startsWith("$2a$10$"));
        assertNotEquals(hash1, hash2);

        assertTrue(PasswordUtil.verifyPassword("Admin@2026", hash1));
        assertTrue(PasswordUtil.verifyPassword("Admin@2026", hash2));
        assertFalse(PasswordUtil.verifyPassword("Wrong@2026", hash1));
    }

    @Test
    void supportsUtf8VietnamesePassword() {
        String hash = PasswordUtil.hashPassword("MậtKhẩu@2026!");

        assertTrue(PasswordUtil.verifyPassword("MậtKhẩu@2026!", hash));
        assertFalse(PasswordUtil.verifyPassword("matkhau@2026!", hash));
    }

    @Test
    void rejectsNullOrEmptyPasswordWhenHashing() {
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword(null));
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword(""));
    }

    @Test
    void returnsFalseSafelyForInvalidInputsAndMalformedHashes() {
        String validHash = PasswordUtil.hashPassword("User@2026");

        assertFalse(PasswordUtil.verifyPassword(null, validHash));
        assertFalse(PasswordUtil.verifyPassword("", validHash));
        assertFalse(PasswordUtil.verifyPassword("User@2026", null));
        assertFalse(PasswordUtil.verifyPassword("User@2026", "   "));
        assertFalse(PasswordUtil.verifyPassword("User@2026", "abc"));
        assertFalse(PasswordUtil.verifyPassword("User@2026", "$2a$1"));
        assertFalse(PasswordUtil.verifyPassword("User@2026", "test-only-not-for-login"));
    }

    @Test
    void generatesRandomPasswordWithRequestedLengthAndUnambiguousChars() {
        String a = PasswordUtil.generateRandomPassword(12);
        String b = PasswordUtil.generateRandomPassword(12);

        assertEquals(12, a.length());
        assertNotEquals(a, b);
        assertTrue(a.matches("[A-HJ-NP-Za-km-z2-9@#$%]{12}"), a);
        assertTrue(PasswordUtil.verifyPassword(a, PasswordUtil.hashPassword(a)));
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.generateRandomPassword(0));
    }
}
