package shared.dto;

/** Payload ADMIN_USER_CREATE. */
public record AdminUserCreateDTO(String username, String fullName, String address, String dobIso, String gender, String email, String password) {
}
