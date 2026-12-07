package shared.dto;

/**
 * Payload đổi tên nhóm chat.
 */
public record GroupRenameRequestDTO(
        long groupId,
        String newName
) {
}
