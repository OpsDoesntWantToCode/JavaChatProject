package shared.dto;

/**
 * Thông tin lời mời kết bạn đang chờ hoặc đã xử lý.
 */
public record FriendRequestDTO(
        long requestId,
        long senderId,
        String senderUsername,
        String senderFullName,
        String status,
        String createdAtIso
) {
}
