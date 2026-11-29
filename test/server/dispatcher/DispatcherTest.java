package server.dispatcher;

import com.google.gson.JsonNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.network.ClientSession;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử định tuyến Dispatcher: JSON lỗi, Auth Guard, phân quyền ADMIN_*, chặn PUSH_* và cô lập ngoại lệ.
 */
class DispatcherTest {

    private Dispatcher dispatcher;

    @BeforeEach
    void setUp() {
        dispatcher = new Dispatcher();
        dispatcher.register(SocketAction.AUTH_LOGIN, (req, session) -> {
            session.bindUser(1L, "minh", "USER", req.sessionId());
            return SocketResponse.success(SocketAction.AUTH_LOGIN, JsonNull.INSTANCE);
        });
        dispatcher.register(SocketAction.DM_SEND, (req, session) ->
                SocketResponse.success(SocketAction.DM_SEND, JsonNull.INSTANCE));
        dispatcher.register(SocketAction.ADMIN_USER_LIST, (req, session) ->
                SocketResponse.success(SocketAction.ADMIN_USER_LIST, JsonNull.INSTANCE));
        dispatcher.register(SocketAction.GROUP_LIST, (req, session) -> {
            throw new IllegalStateException("jdbc:postgresql://localhost/secret_leak");
        });
    }

    @Test
    void rejectsBlankAndMalformedJson() {
        ClientSession session = new ClientSession();

        SocketResponse blankResp = dispatcher.gson().fromJson(
                dispatcher.dispatchJson("   ", session), SocketResponse.class);
        assertFalse(blankResp.isSuccess());

        SocketResponse badJsonResp = dispatcher.gson().fromJson(
                dispatcher.dispatchJson("{not-json", session), SocketResponse.class);
        assertFalse(badJsonResp.isSuccess());
        assertNull(badJsonResp.action());
    }

    @Test
    void rejectsUnknownOrNullAction() {
        ClientSession session = new ClientSession();
        SocketResponse resp = dispatcher.gson().fromJson(
                dispatcher.dispatchJson("{\"action\":\"UNKNOWN_CMD\"}", session), SocketResponse.class);
        assertFalse(resp.isSuccess());
        assertNull(resp.action());
    }

    @Test
    void allowsPublicLoginAndRequiresAuthForProtectedActions() {
        ClientSession session = new ClientSession();

        SocketResponse unauthDm = dispatcher.dispatch(
                new SocketRequest(SocketAction.DM_SEND, "s1", JsonNull.INSTANCE), session);
        assertFalse(unauthDm.isSuccess());

        SocketResponse loginResp = dispatcher.dispatch(
                new SocketRequest(SocketAction.AUTH_LOGIN, "s1", JsonNull.INSTANCE), session);
        assertTrue(loginResp.isSuccess());
        assertTrue(session.isAuthenticated());

        SocketResponse authDm = dispatcher.dispatch(
                new SocketRequest(SocketAction.DM_SEND, "s1", JsonNull.INSTANCE), session);
        assertTrue(authDm.isSuccess());
    }

    @Test
    void enforcesAdminRoleOnAdminActions() {
        ClientSession userSession = new ClientSession();
        userSession.bindUser(2L, "user1", "USER", "s-user");

        SocketResponse denied = dispatcher.dispatch(
                new SocketRequest(SocketAction.ADMIN_USER_LIST, "s-user", JsonNull.INSTANCE), userSession);
        assertFalse(denied.isSuccess());

        ClientSession adminSession = new ClientSession();
        adminSession.bindUser(1L, "hai.admin", "ADMIN", "s-admin");

        SocketResponse allowed = dispatcher.dispatch(
                new SocketRequest(SocketAction.ADMIN_USER_LIST, "s-admin", JsonNull.INSTANCE), adminSession);
        assertTrue(allowed.isSuccess());
    }

    @Test
    void blocksPushActionsFromClientAndIsolatesHandlerExceptions() {
        ClientSession adminSession = new ClientSession();
        adminSession.bindUser(1L, "hai.admin", "ADMIN", "s-admin");

        SocketResponse pushAttempt = dispatcher.dispatch(
                new SocketRequest(SocketAction.PUSH_DM_NEW, "s-admin", JsonNull.INSTANCE), adminSession);
        assertFalse(pushAttempt.isSuccess());

        SocketResponse crashResp = dispatcher.dispatch(
                new SocketRequest(SocketAction.GROUP_LIST, "s-admin", JsonNull.INSTANCE), adminSession);
        assertFalse(crashResp.isSuccess());
        assertFalse(crashResp.error().contains("jdbc"));
        assertFalse(crashResp.error().contains("secret_leak"));
    }
}
