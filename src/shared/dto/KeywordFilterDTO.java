package shared.dto;

/**
 * Payload lọc hoặc tìm kiếm theo từ khóa cho các action danh bạ và tìm người dùng.
 */
public record KeywordFilterDTO(
        String keyword
) {
}
