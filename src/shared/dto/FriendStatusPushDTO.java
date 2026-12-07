package shared.dto;

/**
 * Payload đẩy realtime khi bạn bè chuyển trạng thái Online/Offline.
 */
public record FriendStatusPushDTO(
        long userId,
        String username,
        boolean online,
        String lastSeenAtIso
) {
}
