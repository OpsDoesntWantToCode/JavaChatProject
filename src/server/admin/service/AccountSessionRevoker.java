package server.admin.service;

/** Ngắt phiên của tài khoản vừa bị khóa/xóa; dùng chung cho H3 và H4 (ADMIN_SPAM_LOCK_USER). */
@FunctionalInterface
public interface AccountSessionRevoker {
    /**
     * @param userId    tài khoản bị ảnh hưởng
     * @param newStatus {@code LOCKED} hoặc {@code DELETED}
     * @return {@code true} nếu user đang online và đã bị ngắt phiên
     */
    boolean revoke(long userId, String newStatus);
}
