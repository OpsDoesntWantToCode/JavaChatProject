package shared.dto;

/**
 * Payload gửi tin nhắn vào nhóm chat.
 */
public record GroupSendMessageRequestDTO(
        long groupId,
        String content
) {
}
