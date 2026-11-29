package server.util;

import org.mindrot.jbcrypt.BCrypt;

/**
 * Tiện ích băm và đối chiếu mật khẩu bằng thuật toán BCrypt (jBCrypt 0.4).
 * Không bao giờ lưu hoặc ghi log mật khẩu thô.
 */
public final class PasswordUtil {
    private static final int BCRYPT_COST = 10;

    private PasswordUtil() {
    }

    /** Băm mật khẩu thô bằng BCrypt với salt ngẫu nhiên. */
    public static String hashPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw new IllegalArgumentException("Mật khẩu không được rỗng");
        }
        return BCrypt.hashpw(rawPassword, BCrypt.gensalt(BCRYPT_COST));
    }

    /** Đối chiếu mật khẩu thô với chuỗi BCrypt đã lưu; trả {@code false} an toàn nếu chuỗi hash lỗi. */
    public static boolean verifyPassword(String rawPassword, String storedHash) {
        if (rawPassword == null || rawPassword.isEmpty()
                || storedHash == null || storedHash.isBlank()) {
            return false;
        }
        try {
            return BCrypt.checkpw(rawPassword, storedHash);
        } catch (IllegalArgumentException | IndexOutOfBoundsException ex) {
            return false;
        }
    }
}
