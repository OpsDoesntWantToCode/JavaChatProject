package shared.dto;

/**
 * Bản ghi lịch sử đăng nhập của người dùng phục vụ màn hình Admin.
 */
public record LoginHistoryDTO(
        long id,
        long userId,
        String username,
        String fullName,
        String loginTimeIso
) {
}
