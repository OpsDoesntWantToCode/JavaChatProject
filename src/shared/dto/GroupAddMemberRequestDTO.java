package shared.dto;

/**
 * Payload thêm thành viên mới vào nhóm chat theo username.
 */
public record GroupAddMemberRequestDTO(
        long groupId,
        String username
) {
}
