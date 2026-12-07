package server.admin;

import java.time.Clock;
import server.admin.dao.AdminUserDAO;
import server.admin.handler.AdminUserHandlers;
import server.admin.service.AdminUserService;
import server.admin.service.AdminUserValidator;
import server.admin.service.SessionManagerRevoker;
import server.dao.DbConnectionFactory;
import server.dispatcher.Dispatcher;
import server.network.SessionManager;
import shared.SocketAction;

/** Điểm nối duy nhất của phân hệ Admin vào {@link Dispatcher}; H4 bổ sung handler của mình vào đây. */
public final class AdminHandlers {
    private AdminHandlers() {
    }

    public static void registerAll(Dispatcher dispatcher, DbConnectionFactory db, SessionManager sessions) {
        SessionManagerRevoker revoker = new SessionManagerRevoker(sessions, dispatcher.gson());
        AdminUserService userService = new AdminUserService(
                db, new AdminUserDAO(), sessions::isOnline, revoker, Clock.system(AdminUserValidator.ZONE));
        AdminUserHandlers users = new AdminUserHandlers(userService, dispatcher.gson());

        dispatcher.register(SocketAction.ADMIN_USER_LIST, users::handleList);
        dispatcher.register(SocketAction.ADMIN_USER_CREATE, users::handleCreate);
        dispatcher.register(SocketAction.ADMIN_USER_UPDATE, users::handleUpdate);
        dispatcher.register(SocketAction.ADMIN_USER_CHANGE_STATUS, users::handleChangeStatus);
        dispatcher.register(SocketAction.ADMIN_USER_RESET_PASSWORD, users::handleResetPassword);
        dispatcher.register(SocketAction.ADMIN_USER_LOGIN_HISTORY, users::handleLoginHistory);
        dispatcher.register(SocketAction.ADMIN_USER_FRIENDS, users::handleFriends);
        dispatcher.register(SocketAction.ADMIN_GLOBAL_LOGIN_HISTORY, users::handleGlobalLoginHistory);
    }
}
