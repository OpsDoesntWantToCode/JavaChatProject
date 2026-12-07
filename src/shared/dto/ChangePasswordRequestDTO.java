package shared.dto;

/**
 * Payload yêu cầu đổi mật khẩu cho tài khoản đang đăng nhập.
 */
public record ChangePasswordRequestDTO(
        String currentPassword,
        String newPassword
) {
}
