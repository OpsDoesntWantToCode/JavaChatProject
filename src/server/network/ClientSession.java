package server.network;

/**
 * Trạng thái phiên làm việc gắn với một kết nối TCP Client -> Server.
 * Độc lập với java.net.Socket để Dispatcher và các Service có thể kiểm thử đơn vị thuần túy.
 */
public final class ClientSession {
    private static final String ROLE_ADMIN = "ADMIN";

    private volatile Long userId;
    private volatile String username;
    private volatile String role;
    private volatile String sessionId;

    public boolean isAuthenticated() {
        return userId != null;
    }

    public boolean isAdmin() {
        return userId != null && ROLE_ADMIN.equalsIgnoreCase(role);
    }

    public Long userId() {
        return userId;
    }

    public String username() {
        return username;
    }

    public String role() {
        return role;
    }

    public String sessionId() {
        return sessionId;
    }

    public synchronized void bindUser(long userId, String username, String role, String sessionId) {
        this.userId = userId;
        this.username = username;
        this.role = role;
        this.sessionId = sessionId;
    }

    public synchronized void clear() {
        this.userId = null;
        this.username = null;
        this.role = null;
        this.sessionId = null;
    }
}
