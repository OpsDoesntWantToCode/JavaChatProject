package shared.dto;

/**
 * Payload phản hồi lời mời kết bạn (đồng ý hoặc từ chối).
 */
public record FriendRespondRequestDTO(
        long requestId,
        boolean accept
) {
}
