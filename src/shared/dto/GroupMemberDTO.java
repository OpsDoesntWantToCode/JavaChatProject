package shared.dto;

/**
 * Thông tin thành viên trong một nhóm chat kèm vai trò Admin nhóm.
 */
public record GroupMemberDTO(
        long groupId,
        long userId,
        String username,
        String fullName,
        boolean admin,
        boolean online,
        String joinedAtIso
) {
}
