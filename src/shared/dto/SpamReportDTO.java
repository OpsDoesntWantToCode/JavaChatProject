package shared.dto;

/**
 * Thông tin báo cáo spam gửi từ User và hiển thị cho Admin xử lý.
 */
public record SpamReportDTO(
        long id,
        long reporterId,
        String reporterUsername,
        long reportedId,
        String reportedUsername,
        String reportedStatus,
        String reason,
        String createdAtIso
) {
}
