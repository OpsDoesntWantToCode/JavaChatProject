package shared.dto;

/**
 * Payload yêu cầu đăng nhập cho cả User Client và Admin Client.
 */
public record LoginRequestDTO(
        String username,
        String password,
        String clientType
) {
}
