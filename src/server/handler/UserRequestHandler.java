package server.handler;

import com.google.gson.Gson;
import java.time.Clock;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import server.dao.DirectChatDAO;
import server.dao.FriendDAO;
import server.dao.GroupDAO;
import server.dao.SpamReportDAO;
import server.dao.UserDAO;
import server.dispatcher.Dispatcher;
import server.network.SessionManager;
import server.service.AuthService;
import server.service.DirectChatService;
import server.service.FriendService;
import server.service.GroupCryptoService;
import server.service.GroupService;
import server.service.LlmService;
import server.service.MailService;
import server.service.UserInputValidator;
import shared.SocketAction;
import shared.SocketResponse;
import shared.dto.AccountLockedPushDTO;

/**
 * Điểm nối duy nhất của phân hệ User/Auth vào {@link Dispatcher} (35 action) và {@link SessionManager}.
 */
public final class UserRequestHandler {
    private UserRequestHandler() {
    }

    public static void registerAll(
            Dispatcher dispatcher,
            ServerConfig config,
            DbConnectionFactory db,
            SessionManager sessions
    ) {
        Gson gson = dispatcher.gson();
        Clock clock = Clock.system(UserInputValidator.ZONE);

        UserDAO userDao = new UserDAO();
        FriendDAO friendDao = new FriendDAO();
        DirectChatDAO dmDao = new DirectChatDAO();
        SpamReportDAO spamDao = new SpamReportDAO();
        GroupDAO groupDao = new GroupDAO();

        AuthService authService = new AuthService(
                db, userDao, new MailService(config.mail()), sessions::isOnline,
                userId -> sessions.forceDisconnect(userId, SocketResponse.success(
                        SocketAction.PUSH_ACCOUNT_LOCKED,
                        gson.toJsonTree(new AccountLockedPushDTO(
                                "PASSWORD_RESET",
                                "Mật khẩu tài khoản của bạn đã được đặt lại. Vui lòng đăng nhập lại.")))),
                clock);
        dispatcher.setSessionActiveValidator(authService::checkUserActive);
        FriendService friendService = new FriendService(
                db, friendDao, userDao, sessions, gson, clock);
        DirectChatService dmService = new DirectChatService(
                db, dmDao, friendDao, userDao, spamDao, sessions, gson, clock);
        LlmService llmService = new LlmService(config.llm(), gson);
        GroupService groupService = new GroupService(
                db, groupDao, userDao, friendDao, new GroupCryptoService(config), sessions, gson, clock);

        sessions.setOnUserOnline(userId -> friendService.broadcastPresence(userId, true));
        sessions.setOnUserOffline(userId -> friendService.broadcastPresence(userId, false));

        AuthHandlers auth = new AuthHandlers(authService, gson);
        dispatcher.register(SocketAction.AUTH_REGISTER, auth::handleRegister);
        dispatcher.register(SocketAction.AUTH_LOGIN, auth::handleLogin);
        dispatcher.register(SocketAction.AUTH_LOGOUT, auth::handleLogout);
        dispatcher.register(SocketAction.AUTH_FORGOT_PASSWORD, auth::handleForgotPassword);
        dispatcher.register(SocketAction.AUTH_CHANGE_PASSWORD, auth::handleChangePassword);
        dispatcher.register(SocketAction.USER_GET_PROFILE, auth::handleGetProfile);
        dispatcher.register(SocketAction.USER_UPDATE_PROFILE, auth::handleUpdateProfile);

        FriendHandlers friends = new FriendHandlers(friendService, gson);
        dispatcher.register(SocketAction.FRIEND_LIST, friends::handleList);
        dispatcher.register(SocketAction.FRIEND_ONLINE_LIST, friends::handleOnlineList);
        dispatcher.register(SocketAction.FRIEND_REQUEST_LIST, friends::handleRequestList);
        dispatcher.register(SocketAction.FRIEND_SEARCH_USERS, friends::handleSearchUsers);
        dispatcher.register(SocketAction.FRIEND_SEND_REQUEST, friends::handleSendRequest);
        dispatcher.register(SocketAction.FRIEND_RESPOND_REQUEST, friends::handleRespondRequest);
        dispatcher.register(SocketAction.FRIEND_UNFRIEND, friends::handleUnfriend);
        dispatcher.register(SocketAction.FRIEND_BLOCK, friends::handleBlock);

        DirectChatHandlers dm = new DirectChatHandlers(dmService, llmService, gson);
        dispatcher.register(SocketAction.DM_CONVERSATION_LIST, dm::handleConversationList);
        dispatcher.register(SocketAction.DM_SEND, dm::handleSend);
        dispatcher.register(SocketAction.DM_HISTORY, dm::handleHistory);
        dispatcher.register(SocketAction.DM_MARK_READ, dm::handleMarkRead);
        dispatcher.register(SocketAction.DM_CLEAR_ALL, dm::handleClearAll);
        dispatcher.register(SocketAction.DM_HIDE_MESSAGES, dm::handleHideMessages);
        dispatcher.register(SocketAction.DM_SEARCH_LOCAL, dm::handleSearchLocal);
        dispatcher.register(SocketAction.SEARCH_GLOBAL, dm::handleSearchGlobal);
        dispatcher.register(SocketAction.SPAM_REPORT_SUBMIT, dm::handleSpamReport);
        dispatcher.register(SocketAction.LLM_SUGGEST, dm::handleLlmSuggest);

        GroupHandlers groups = new GroupHandlers(groupService, gson);
        dispatcher.register(SocketAction.GROUP_LIST, groups::handleList);
        dispatcher.register(SocketAction.GROUP_CREATE, groups::handleCreate);
        dispatcher.register(SocketAction.GROUP_RENAME, groups::handleRename);
        dispatcher.register(SocketAction.GROUP_DETAIL, groups::handleDetail);
        dispatcher.register(SocketAction.GROUP_ADD_MEMBER, groups::handleAddMember);
        dispatcher.register(SocketAction.GROUP_ASSIGN_ADMIN, groups::handleAssignAdmin);
        dispatcher.register(SocketAction.GROUP_REMOVE_MEMBER, groups::handleRemoveMember);
        dispatcher.register(SocketAction.GROUP_LEAVE, groups::handleLeave);
        dispatcher.register(SocketAction.GROUP_SEND_MESSAGE, groups::handleSendMessage);
        dispatcher.register(SocketAction.GROUP_HISTORY, groups::handleHistory);
    }
}
