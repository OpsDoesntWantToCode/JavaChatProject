package shared.dto;

/**
 * Thông tin báo cáo spam gửi từ User và hiển thị cho Admin xử lý.
 * {@code reportedEmail} chỉ có trong phản hồi Admin ({@code ADMIN_SPAM_LIST}) để lọc theo email;
 * phản hồi cho người báo cáo luôn để {@code null} để không lộ email người khác.
 */
public record SpamReportDTO(
        long id,
        long reporterId,
        String reporterUsername,
        long reportedId,
        String reportedUsername,
        String reportedStatus,
        String reason,
        String createdAtIso,
        String reportedEmail
) {
}
