package server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import server.config.ServerConfig;

/**
 * Kiểm thử kiểm tra cấu hình SMTP và ánh xạ lỗi {@link MailService}.
 */
class MailServiceTest {
    @Test
    void rejectsBlankOrPlaceholderSenderCredentials() {
        MailService blankSender = new MailService(
                new ServerConfig.MailConfig("smtp.example.org", 587, true, true, "   ", "app-pw"));
        ServiceException ex1 = assertThrows(ServiceException.class,
                () -> blankSender.sendPasswordResetEmail("u@example.test", "User", "Secret#1"));
        assertEquals("Máy chủ chưa cấu hình dịch vụ gửi email SMTP.", ex1.getMessage());

        MailService placeholderSender = new MailService(
                new ServerConfig.MailConfig("smtp.example.org", 587, true, true, "your_email@gmail.com", "app-pw"));
        assertThrows(ServiceException.class,
                () -> placeholderSender.sendPasswordResetEmail("u@example.test", "User", "Secret#1"));

        MailService placeholderPass = new MailService(
                new ServerConfig.MailConfig("smtp.example.org", 587, true, true, "real@example.test",
                        "your_email_app_password_here"));
        assertThrows(ServiceException.class,
                () -> placeholderPass.sendPasswordResetEmail("u@example.test", "User", "Secret#1"));
    }

    @Test
    void invalidRecipientOrUnreachableSmtpWrapsIntoFriendlyServiceException() {
        // smtpAuth=false bỏ qua kiểm tra mật khẩu người gửi nhưng vẫn bọc MessagingException
        MailService noAuth = new MailService(
                new ServerConfig.MailConfig("127.0.0.1", 1, false, false, "noreply@example.test", ""));
        ServiceException ex = assertThrows(ServiceException.class,
                () -> noAuth.sendPasswordResetEmail("bad@@address", "", "Secret#1"));
        assertEquals("Không thể gửi email khôi phục mật khẩu. Vui lòng thử lại sau.", ex.getMessage());
    }
}
