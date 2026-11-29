package shared.dto;

/**
 * Thông tin hồ sơ người dùng dùng chung cho User, Admin và Server.
 */
public record UserDTO(
        long id,
        String username,
        String fullName,
        String address,
        String dobIso,
        String gender,
        String email,
        String status,
        String role,
        boolean online,
        String lastSeenAtIso,
        String createdAtIso
) {
}
