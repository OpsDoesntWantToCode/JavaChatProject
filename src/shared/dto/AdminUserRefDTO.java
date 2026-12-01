package shared.dto;

/** Tham chiếu một user cho ADMIN_USER_LOGIN_HISTORY (có limit) và ADMIN_USER_FRIENDS (bỏ qua limit). */
public record AdminUserRefDTO(long userId, Integer limit) {
}
