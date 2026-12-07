package shared.dto;

/**
 * Payload yêu cầu khởi tạo lại mật khẩu qua Email hoặc Username.
 */
public record ForgotPasswordRequestDTO(
        String identity
) {
}
