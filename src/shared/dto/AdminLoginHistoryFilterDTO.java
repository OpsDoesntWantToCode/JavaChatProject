package shared.dto;

/** Bộ lọc cho ADMIN_GLOBAL_LOGIN_HISTORY. */
public record AdminLoginHistoryFilterDTO(String username, String fromDate, String toDate, Integer limit) {
}
