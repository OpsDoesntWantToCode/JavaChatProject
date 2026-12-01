package shared.dto;

/** Payload ADMIN_USER_RESET_PASSWORD. */
public record AdminPasswordResetDTO(long userId, String newPassword) {
}
