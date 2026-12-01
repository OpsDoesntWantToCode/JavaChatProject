package shared.dto;

/** Payload ADMIN_USER_UPDATE. */
public record AdminUserUpdateDTO(long userId, String username, String fullName, String address, String dobIso, String gender, String email) {
}
