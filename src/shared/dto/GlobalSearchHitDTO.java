package shared.dto;

/**
 * Một kết quả tìm kiếm tin nhắn toàn cục xuyên suốt các cuộc trò chuyện 1-1 và nhóm.
 */
public record GlobalSearchHitDTO(
        String chatType,
        long targetId,
        String targetTitle,
        long messageId,
        String senderName,
        String content,
        String createdAtIso
) {
}
