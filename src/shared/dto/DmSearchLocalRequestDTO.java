package shared.dto;

/**
 * Payload tìm kiếm tin nhắn trong một cuộc trò chuyện 1-1 cụ thể.
 */
public record DmSearchLocalRequestDTO(
        long partnerId,
        String keyword,
        Integer limit
) {
}
