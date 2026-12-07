package shared.dto;

/**
 * Payload đẩy realtime khi thông tin hoặc thành viên nhóm chat thay đổi.
 */
public record GroupUpdatedPushDTO(
        String eventType,
        GroupDTO group,
        Long affectedUserId,
        String message
) {
}
