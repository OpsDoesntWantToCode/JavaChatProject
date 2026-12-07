package server.service;

/**
 * Hợp đồng gửi email khôi phục mật khẩu (tách để unit test AuthService không phụ thuộc SMTP thật).
 */
@FunctionalInterface
public interface MailSender {
    void sendPasswordResetEmail(String toEmail, String fullName, String newRawPassword);
}
