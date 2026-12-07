package shared.dto;

/**
 * Payload cập nhật thông tin hồ sơ cá nhân của người dùng hiện tại.
 */
public record UpdateProfileRequestDTO(
        String fullName,
        String address,
        String dobIso,
        String gender
) {
}
