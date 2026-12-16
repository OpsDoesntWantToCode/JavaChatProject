package server.admin.service;

import com.google.gson.Gson;
import java.util.Objects;
import server.network.SessionManager;
import shared.SocketAction;
import shared.SocketResponse;
import shared.dto.AccountLockedPushDTO;

/** Cài đặt thật: gửi PUSH_ACCOUNT_LOCKED rồi đóng kết nối qua {@link SessionManager#forceDisconnect}. */
public final class SessionManagerRevoker implements AccountSessionRevoker {
    private final SessionManager sessions;
    private final Gson gson;

    public SessionManagerRevoker(SessionManager sessions, Gson gson) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    @Override
    public boolean revoke(long userId, String newStatus) {
        String message;
        if ("DELETED".equals(newStatus)) {
            message = "Tài khoản của bạn đã bị quản trị viên xóa.";
        } else if ("PASSWORD_RESET".equals(newStatus)) {
            message = "Mật khẩu tài khoản của bạn đã được đặt lại. Vui lòng đăng nhập lại.";
        } else {
            message = "Tài khoản của bạn đã bị quản trị viên khóa.";
        }
        SocketResponse push = SocketResponse.success(
                SocketAction.PUSH_ACCOUNT_LOCKED,
                gson.toJsonTree(new AccountLockedPushDTO(newStatus, message)));
        return sessions.forceDisconnect(userId, push);
    }
}
