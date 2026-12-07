package shared.dto;

/** Khoảng ngày lọc (yyyy-MM-dd, cả hai đầu tùy chọn) cho ADMIN_SPAM_LIST, ADMIN_NEW_USERS_STATS, ADMIN_ACTIVE_USERS_STATS. */
public record AdminDateRangeDTO(String fromDate, String toDate) {
}
