package shared.dto;

/**
 * Thống kê số lượng bạn trực tiếp và bạn của bạn (FOF) theo từng người dùng.
 */
public record FriendStatsDTO(
        UserDTO user,
        int directFriendsCount,
        int friendsOfFriendsCount
) {
}
