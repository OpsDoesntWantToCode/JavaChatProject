package shared.dto;

/**
 * Payload yêu cầu đăng ký tài khoản mới (role mặc định USER).
 */
public record RegisterRequestDTO(
        String username,
        String fullName,
        String address,
        String dobIso,
        String gender,
        String email,
        String password
) {
}
