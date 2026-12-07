package server.admin.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.admin.AdminRequestHandler;
import server.dao.DbConnectionFactory;
import server.dispatcher.Dispatcher;
import server.network.ClientSession;
import server.network.SessionManager;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;

/** Kiểm thử handler qua Dispatcher; DB trỏ tới cổng không tồn tại nên không cần PostgreSQL. */
class AdminUserHandlersTest {
    private Dispatcher dispatcher;
    private ClientSession admin;

    @BeforeEach
    void setUp() {
        dispatcher = new Dispatcher();
        AdminRequestHandler.registerAll(dispatcher,
                new DbConnectionFactory("jdbc:postgresql://127.0.0.1:1/none", "u", "p"), new SessionManager());
        admin = new ClientSession();
        admin.bindUser(1L, "hai.admin", "ADMIN", "sid");
    }

    private SocketResponse call(SocketAction action, String payloadJson) {
        JsonElement payload = payloadJson == null ? null : JsonParser.parseString(payloadJson);
        return dispatcher.dispatch(new SocketRequest(action, "sid", payload), admin);
    }

    private static void assertSafeError(SocketResponse r, String expected) {
        assertFalse(r.isSuccess());
        assertEquals(expected, r.error());
        assertFalse(r.error().contains("Exception"));
        assertFalse(r.error().contains("SQL"));
        assertFalse(r.error().contains("org.postgresql"));
    }

    @Test
    void nullPayloadIsRejectedWhereRequired() {
        for (SocketAction a : new SocketAction[] {
                SocketAction.ADMIN_USER_CREATE, SocketAction.ADMIN_USER_UPDATE,
                SocketAction.ADMIN_USER_CHANGE_STATUS, SocketAction.ADMIN_USER_RESET_PASSWORD,
                SocketAction.ADMIN_USER_LOGIN_HISTORY, SocketAction.ADMIN_USER_FRIENDS}) {
            assertSafeError(call(a, null), "Dữ liệu yêu cầu không hợp lệ.");
        }
    }

    @Test
    void wrongTypeOrShapeIsRejected() {
        assertSafeError(call(SocketAction.ADMIN_USER_CHANGE_STATUS, "{\"userId\":\"abc\",\"status\":\"LOCKED\"}"),
                "Dữ liệu yêu cầu không hợp lệ.");
        assertSafeError(call(SocketAction.ADMIN_USER_LIST, "[1,2]"), "Dữ liệu yêu cầu không hợp lệ.");
    }

    @Test
    void invalidValuesAreRejectedBeforeTouchingDb() {
        assertSafeError(call(SocketAction.ADMIN_USER_CHANGE_STATUS, "{\"userId\":7,\"status\":\"BANNED\"}"),
                "Trạng thái không hợp lệ.");
        assertSafeError(call(SocketAction.ADMIN_USER_CHANGE_STATUS, "{\"userId\":1,\"status\":\"LOCKED\"}"),
                "Không thể tự khóa hoặc xóa tài khoản của chính mình.");
        assertSafeError(call(SocketAction.ADMIN_USER_RESET_PASSWORD, "{\"userId\":7,\"newPassword\":\"123\"}"),
                "Mật khẩu cần tối thiểu 6 ký tự và tối đa 72 byte.");
        assertSafeError(call(SocketAction.ADMIN_GLOBAL_LOGIN_HISTORY, "{\"fromDate\":\"2026-02-01\",\"toDate\":\"2026-01-01\"}"),
                "Ngày bắt đầu không được sau ngày kết thúc.");
    }

    @Test
    void databaseFailureYieldsGenericMessage() {
        assertSafeError(call(SocketAction.ADMIN_USER_LIST, "{}"), "Lỗi cơ sở dữ liệu, vui lòng thử lại sau.");
        assertSafeError(call(SocketAction.ADMIN_USER_LIST, null), "Lỗi cơ sở dữ liệu, vui lòng thử lại sau.");
    }

    @Test
    void nonAdminIsBlockedByDispatcher() {
        ClientSession user = new ClientSession();
        user.bindUser(2L, "u", "USER", "s");
        SocketResponse r = dispatcher.dispatch(new SocketRequest(SocketAction.ADMIN_USER_LIST, "s", null), user);
        assertFalse(r.isSuccess());
        assertNotNull(r.error());
        assertTrue(r.error().contains("quyền"));
    }
}
