package shared.dto;

/**
 * Thống kê mức độ hoạt động của người dùng (lượt mở app, số người chat, số nhóm chat).
 */
public record ActiveUserStatsDTO(
        UserDTO user,
        int openAppCount,
        int chatPartnersCount,
        int chatGroupsCount
) {
}
