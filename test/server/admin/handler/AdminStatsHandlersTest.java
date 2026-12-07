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

/** Kiểm thử handler H4 qua Dispatcher; DB trỏ tới cổng không tồn tại nên không cần PostgreSQL. */
class AdminStatsHandlersTest {
    private static final String BAD = "Dữ liệu yêu cầu không hợp lệ.";
    private static final String DB = "Lỗi cơ sở dữ liệu, vui lòng thử lại sau.";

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
    void missingOrMalformedPayloadIsRejected() {
        for (SocketAction a : new SocketAction[] {SocketAction.ADMIN_GROUP_DETAIL, SocketAction.ADMIN_SPAM_LOCK_USER}) {
            assertSafeError(call(a, null), BAD);
            assertSafeError(call(a, "[1,2]"), BAD);
        }
        assertSafeError(call(SocketAction.ADMIN_GROUP_DETAIL, "{\"groupId\":\"abc\"}"), BAD);
        assertSafeError(call(SocketAction.ADMIN_SPAM_LOCK_USER, "{\"reportId\":\"abc\"}"), BAD);
        assertSafeError(call(SocketAction.ADMIN_SPAM_LIST, "[1,2]"), BAD);
        assertSafeError(call(SocketAction.ADMIN_CHART_ACTIVITY, "{\"year\":\"x\"}"), BAD);
    }

    @Test
    void invalidValuesAreRejectedBeforeTouchingDb() {
        assertSafeError(call(SocketAction.ADMIN_GROUP_DETAIL, "{\"groupId\":0}"), "Không tìm thấy nhóm đã chọn.");
        assertSafeError(call(SocketAction.ADMIN_SPAM_LOCK_USER, "{\"reportId\":0}"),
                "Không tìm thấy báo cáo đã chọn.");
        String yearMsg = "Năm không hợp lệ, cần từ 1900 đến 2100.";
        assertSafeError(call(SocketAction.ADMIN_CHART_REGISTRATIONS, "{\"year\":3000}"), yearMsg);
        assertSafeError(call(SocketAction.ADMIN_CHART_ACTIVITY, "{\"year\":1899}"), yearMsg);
        String dateMsg = "Ngày không hợp lệ, cần định dạng yyyy-MM-dd.";
        assertSafeError(call(SocketAction.ADMIN_SPAM_LIST, "{\"fromDate\":\"2026-13-01\"}"), dateMsg);
        assertSafeError(call(SocketAction.ADMIN_NEW_USERS_STATS, "{\"toDate\":\"abc\"}"), dateMsg);
        assertSafeError(call(SocketAction.ADMIN_ACTIVE_USERS_STATS,
                "{\"fromDate\":\"2026-02-01\",\"toDate\":\"2026-01-01\"}"),
                "Ngày bắt đầu không được sau ngày kết thúc.");
    }

    @Test
    void databaseFailureYieldsGenericMessage() {
        assertSafeError(call(SocketAction.ADMIN_GROUP_LIST, null), DB);
        assertSafeError(call(SocketAction.ADMIN_FRIEND_STATS, null), DB);
        assertSafeError(call(SocketAction.ADMIN_SPAM_LIST, "{}"), DB);
        assertSafeError(call(SocketAction.ADMIN_CHART_ACTIVITY, null), DB);
        assertSafeError(call(SocketAction.ADMIN_GROUP_DETAIL, "{\"groupId\":5}"), DB);
    }

    @Test
    void nonAdminIsBlockedByDispatcher() {
        ClientSession user = new ClientSession();
        user.bindUser(2L, "u", "USER", "s");
        SocketResponse r = dispatcher.dispatch(new SocketRequest(SocketAction.ADMIN_FRIEND_STATS, "s", null), user);
        assertFalse(r.isSuccess());
        assertNotNull(r.error());
        assertTrue(r.error().contains("quyền"));
    }
}
