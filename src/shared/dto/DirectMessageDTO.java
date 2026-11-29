package shared.dto;

/**
 * Thông tin tin nhắn chat 1-1 giữa hai người dùng.
 */
public record DirectMessageDTO(
        long id,
        long senderId,
        String senderUsername,
        String senderFullName,
        long receiverId,
        String content,
        boolean read,
        String createdAtIso
) {
}
