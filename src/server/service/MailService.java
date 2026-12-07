package server.service;

import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Properties;
import server.config.ServerConfig;

/**
 * Dịch vụ gửi email khôi phục mật khẩu qua Jakarta Mail SMTP.
 */
public final class MailService implements MailSender {
    private static final String PLACEHOLDER_EMAIL = "your_email@gmail.com";
    private static final String PLACEHOLDER_PASS = "your_email_app_password_here";

    private final ServerConfig.MailConfig config;

    public MailService(ServerConfig.MailConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String fullName, String newRawPassword) {
        if (config.senderEmail().isBlank() || PLACEHOLDER_EMAIL.equals(config.senderEmail())
                || (config.smtpAuth() && (config.senderPassword().isBlank()
                || PLACEHOLDER_PASS.equals(config.senderPassword())))) {
            throw new ServiceException("Máy chủ chưa cấu hình dịch vụ gửi email SMTP.");
        }

        Properties props = new Properties();
        props.put("mail.smtp.host", config.smtpHost());
        props.put("mail.smtp.port", String.valueOf(config.smtpPort()));
        props.put("mail.smtp.auth", String.valueOf(config.smtpAuth()));
        props.put("mail.smtp.starttls.enable", String.valueOf(config.starttlsEnable()));
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");

        Session session = config.smtpAuth()
                ? Session.getInstance(props, new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(config.senderEmail(), config.senderPassword());
                    }
                })
                : Session.getInstance(props);

        try {
            MimeMessage message = new MimeMessage(session);
            message.setFrom(new InternetAddress(config.senderEmail()));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail, false));
            message.setSubject("[Java Chat] Khôi phục mật khẩu tài khoản", StandardCharsets.UTF_8.name());
            String displayName = (fullName == null || fullName.isBlank()) ? "bạn" : fullName;
            String body = "Xin chào " + displayName + ",\n\n"
                    + "Mật khẩu mới của bạn là: " + newRawPassword + "\n"
                    + "Vui lòng đăng nhập và đổi lại mật khẩu ngay trong phần Cài đặt tài khoản.\n";
            message.setText(body, StandardCharsets.UTF_8.name());
            Transport.send(message);
        } catch (MessagingException ex) {
            throw new ServiceException("Không thể gửi email khôi phục mật khẩu. Vui lòng thử lại sau.", ex);
        }
    }
}
