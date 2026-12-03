package shared.dto;

/**
 * Payload tìm kiếm tin nhắn toàn cục xuyên suốt các hội thoại 1-1 và nhóm không mã hóa.
 */
public record GlobalSearchRequestDTO(
        String keyword,
        Integer limit
) {
}
