package server.admin;

import java.time.Clock;
import server.admin.dao.AdminStatsDAO;
import server.admin.dao.AdminUserDAO;
import server.admin.handler.AdminStatsHandlers;
import server.admin.handler.AdminUserHandlers;
import server.admin.service.AdminStatsService;
import server.admin.service.AdminUserService;
import server.admin.service.AdminUserValidator;
import server.admin.service.SessionManagerRevoker;
import server.dao.DbConnectionFactory;
import server.dispatcher.Dispatcher;
import server.network.SessionManager;
import server.service.MailSender;
import shared.SocketAction;

/** Cổng vào duy nhất của phân hệ Admin: đăng ký mọi action {@code ADMIN_*} vào {@link Dispatcher}. */
public final class AdminRequestHandler {
    private AdminRequestHandler() {
    }

    /** Bản không có dịch vụ mail: khởi tạo lại mật khẩu ngẫu nhiên (1.5) sẽ báo "chưa cấu hình SMTP". */
    public static void registerAll(Dispatcher dispatcher, DbConnectionFactory db, SessionManager sessions) {
        registerAll(dispatcher, db, sessions, null);
    }

    public static void registerAll(Dispatcher dispatcher, DbConnectionFactory db, SessionManager sessions,
                                   MailSender mailSender) {
        Clock clock = Clock.system(AdminUserValidator.ZONE);
        SessionManagerRevoker revoker = new SessionManagerRevoker(sessions, dispatcher.gson());
        AdminUserService userService = mailSender == null
                ? new AdminUserService(db, new AdminUserDAO(), sessions::isOnline, revoker, clock)
                : new AdminUserService(db, new AdminUserDAO(), sessions::isOnline, revoker, clock, mailSender);
        AdminUserHandlers users = new AdminUserHandlers(userService, dispatcher.gson());

        dispatcher.register(SocketAction.ADMIN_USER_LIST, users::handleList);
        dispatcher.register(SocketAction.ADMIN_USER_CREATE, users::handleCreate);
        dispatcher.register(SocketAction.ADMIN_USER_UPDATE, users::handleUpdate);
        dispatcher.register(SocketAction.ADMIN_USER_CHANGE_STATUS, users::handleChangeStatus);
        dispatcher.register(SocketAction.ADMIN_USER_RESET_PASSWORD, users::handleResetPassword);
        dispatcher.register(SocketAction.ADMIN_USER_LOGIN_HISTORY, users::handleLoginHistory);
        dispatcher.register(SocketAction.ADMIN_USER_FRIENDS, users::handleFriends);
        dispatcher.register(SocketAction.ADMIN_GLOBAL_LOGIN_HISTORY, users::handleGlobalLoginHistory);

        AdminStatsService statsService = new AdminStatsService(
                db, new AdminStatsDAO(), sessions::isOnline, userService, clock);
        AdminStatsHandlers stats = new AdminStatsHandlers(statsService, dispatcher.gson());

        dispatcher.register(SocketAction.ADMIN_GROUP_LIST, stats::handleGroupList);
        dispatcher.register(SocketAction.ADMIN_GROUP_DETAIL, stats::handleGroupDetail);
        dispatcher.register(SocketAction.ADMIN_SPAM_LIST, stats::handleSpamList);
        dispatcher.register(SocketAction.ADMIN_SPAM_LOCK_USER, stats::handleSpamLockUser);
        dispatcher.register(SocketAction.ADMIN_NEW_USERS_STATS, stats::handleNewUsers);
        dispatcher.register(SocketAction.ADMIN_FRIEND_STATS, stats::handleFriendStats);
        dispatcher.register(SocketAction.ADMIN_ACTIVE_USERS_STATS, stats::handleActiveUsers);
        dispatcher.register(SocketAction.ADMIN_CHART_REGISTRATIONS, stats::handleChartRegistrations);
        dispatcher.register(SocketAction.ADMIN_CHART_ACTIVITY, stats::handleChartActivity);
    }
}
