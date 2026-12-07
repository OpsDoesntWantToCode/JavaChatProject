package shared.dto;

/**
 * Payload gửi báo cáo spam/làm phiền đối với một người dùng đã nhắn tin cho mình.
 */
public record SpamReportRequestDTO(
        long reportedUserId,
        String reason
) {
}
