package shared.dto;

/**
 * Payload tham chiếu một nhóm chat (xem chi tiết, rời nhóm, tải lịch sử tin nhắn).
 */
public record GroupRefDTO(
        long groupId,
        Integer limit,
        Long beforeMessageId
) {
}
