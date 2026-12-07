package shared.dto;

/**
 * Payload tải lịch sử tin nhắn 1-1 với phân trang theo {@code beforeMessageId}.
 */
public record DmHistoryRequestDTO(
        long partnerId,
        Integer limit,
        Long beforeMessageId
) {
}
