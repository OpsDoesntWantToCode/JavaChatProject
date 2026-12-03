package shared.dto;

/**
 * Payload gửi tin nhắn 1-1 tới người nhận.
 */
public record SendDirectMessageRequestDTO(
        long receiverId,
        String content
) {
}
