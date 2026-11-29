package shared.dto;

/**
 * Thông tin tin nhắn trong nhóm chat (plaintext ở tầng DTO; mã hóa/giải mã AES-GCM thực hiện tại Server).
 */
public record GroupMessageDTO(
        long id,
        long groupId,
        long senderId,
        String senderUsername,
        String senderFullName,
        String content,
        boolean encrypted,
        String createdAtIso
) {
}
