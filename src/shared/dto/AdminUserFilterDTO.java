package shared.dto;

/** Bộ lọc/sắp xếp cho ADMIN_USER_LIST. */
public record AdminUserFilterDTO(String fullName, String username, String status, String sortBy, String sortDir) {
}
