package shared.dto;

/**
 * Payload tham chiếu một người dùng đích (kết bạn, hủy bạn, chặn, đánh dấu đã đọc, xóa lịch sử DM).
 */
public record UserTargetDTO(
        long targetUserId
) {
}
