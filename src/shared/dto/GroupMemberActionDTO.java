package shared.dto;

/**
 * Payload thao tác quyền hoặc xóa thành viên trong nhóm chat (chỉ Admin nhóm).
 */
public record GroupMemberActionDTO(
        long groupId,
        long targetUserId
) {
}
