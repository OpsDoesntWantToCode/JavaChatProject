package server.util;

import java.security.SecureRandom;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Tiện ích băm và đối chiếu mật khẩu bằng thuật toán BCrypt (jBCrypt 0.4).
 * Không bao giờ lưu hoặc ghi log mật khẩu thô.
 */
public final class PasswordUtil {
    private static final int BCRYPT_COST = 10;
    /** Bỏ ký tự dễ nhầm (I, l, O, 0, 1) vì mật khẩu ngẫu nhiên được gửi qua email để người dùng gõ lại. */
    private static final String RANDOM_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789@#$%";
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordUtil() {
    }

    /** Sinh mật khẩu ngẫu nhiên bằng {@link SecureRandom} cho luồng khởi tạo lại mật khẩu qua email. */
    public static String generateRandomPassword(int length) {
        if (length <= 0) {
            throw new IllegalArgumentException("Độ dài mật khẩu phải lớn hơn 0");
        }
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(RANDOM_CHARS.charAt(RANDOM.nextInt(RANDOM_CHARS.length())));
        }
        return sb.toString();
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
