package shared.dto;

/**
 * Thông tin tóm tắt một nhóm chat.
 */
public record GroupDTO(
        long id,
        String groupName,
        long createdBy,
        String creatorUsername,
        boolean encrypted,
        int memberCount,
        String createdAtIso
) {
}
