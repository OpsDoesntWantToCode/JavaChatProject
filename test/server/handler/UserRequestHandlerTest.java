package server.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import server.dispatcher.Dispatcher;
import server.network.ClientSession;
import server.network.SessionManager;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;

class UserRequestHandlerTest {
    @Test
    void all35UserAuthActionsRegisteredAndGuarded() {
        Dispatcher dispatcher = new Dispatcher();
        ServerConfig config = ServerConfig.defaults();
        UserRequestHandler.registerAll(dispatcher, config, new DbConnectionFactory(config), new SessionManager());

        List<SocketAction> userAuthActions = List.of(
                SocketAction.AUTH_REGISTER,
                SocketAction.AUTH_LOGIN,
                SocketAction.AUTH_LOGOUT,
                SocketAction.AUTH_FORGOT_PASSWORD,
                SocketAction.AUTH_CHANGE_PASSWORD,
                SocketAction.USER_GET_PROFILE,
                SocketAction.USER_UPDATE_PROFILE,
                SocketAction.FRIEND_LIST,
                SocketAction.FRIEND_ONLINE_LIST,
                SocketAction.FRIEND_REQUEST_LIST,
                SocketAction.FRIEND_SEARCH_USERS,
                SocketAction.FRIEND_SEND_REQUEST,
                SocketAction.FRIEND_RESPOND_REQUEST,
                SocketAction.FRIEND_UNFRIEND,
                SocketAction.FRIEND_BLOCK,
                SocketAction.DM_CONVERSATION_LIST,
                SocketAction.DM_SEND,
                SocketAction.DM_HISTORY,
                SocketAction.DM_MARK_READ,
                SocketAction.DM_CLEAR_ALL,
                SocketAction.DM_HIDE_MESSAGES,
                SocketAction.DM_SEARCH_LOCAL,
                SocketAction.SEARCH_GLOBAL,
                SocketAction.SPAM_REPORT_SUBMIT,
                SocketAction.LLM_SUGGEST,
                SocketAction.GROUP_LIST,
                SocketAction.GROUP_CREATE,
                SocketAction.GROUP_RENAME,
                SocketAction.GROUP_DETAIL,
                SocketAction.GROUP_ADD_MEMBER,
                SocketAction.GROUP_ASSIGN_ADMIN,
                SocketAction.GROUP_REMOVE_MEMBER,
                SocketAction.GROUP_LEAVE,
                SocketAction.GROUP_SEND_MESSAGE,
                SocketAction.GROUP_HISTORY
        );

        ClientSession unauth = new ClientSession();
        for (SocketAction action : userAuthActions) {
            SocketResponse res = dispatcher.dispatch(new SocketRequest(action, "s1", null), unauth);
            assertNotEquals("Chức năng chưa được hỗ trợ trên máy chủ.", res.error(),
                    "Action chưa được đăng ký: " + action);
        }

        // Action cần đăng nhập phải bị chặn khi chưa auth
        SocketResponse blocked = dispatcher.dispatch(
                new SocketRequest(SocketAction.DM_CONVERSATION_LIST, "s1", null), unauth);
        assertFalse(blocked.isSuccess());
        assertEquals("Phiên làm việc chưa đăng nhập hoặc đã hết hạn.", blocked.error());
    }

    @Test
    void noJavaFxImportsInServerOrShared() throws IOException {
        for (String dir : List.of("src/server", "src/shared")) {
            try (Stream<Path> walk = Files.walk(Path.of(dir))) {
                List<Path> files = walk.filter(p -> p.toString().endsWith(".java")).toList();
                for (Path file : files) {
                    String content = Files.readString(file);
                    assertFalse(content.contains("import javafx."), "Phát hiện import javafx trong " + file);
                }
            }
        }
    }
}
