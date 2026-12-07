package server.admin.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.admin.AdminRequestHandler;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import server.dispatcher.Dispatcher;
import server.network.ClientSession;
import server.network.SessionManager;
import server.util.PasswordUtil;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;

/**
 * Kiểm thử hình dạng payload SUCCESS của 9 action H4 qua Dispatcher trên {@code java_chat_test};
 * tự bỏ qua nếu không kết nối được. Dữ liệu dùng năm 2002 và tiền tố username {@code h4h_}.
 */
class AdminStatsHandlersDbTest {
    private static DbConnectionFactory db;

    private Dispatcher dispatcher;
    private ClientSession admin;
    private long adminId;

    @BeforeAll
    static void connect() {
        try {
            ServerConfig.DbConfig c = ServerConfig.load().db();
            DbConnectionFactory f = new DbConnectionFactory(
                    new ServerConfig.DbConfig(c.host(), c.port(), "java_chat_test", c.username(), c.password()));
            f.verifyConnection();
            db = f;
        } catch (Exception ex) {
            System.err.println("[AdminStatsHandlersDbTest] Không kết nối được DB: " + ex);
            db = null;
        }
        Assumptions.assumeTrue(db != null, "Không kết nối được java_chat_test, bỏ qua test tích hợp");
        Assumptions.assumeTrue(scalarQuiet("SELECT 1 FROM users WHERE username = 'hai.admin'") != null,
                "java_chat_test chưa có seed_demo.sql, bỏ qua test tích hợp");
    }

    @BeforeEach
    void setUp() throws SQLException {
        cleanup();
        dispatcher = new Dispatcher();
        AdminRequestHandler.registerAll(dispatcher, db, new SessionManager());
        adminId = Long.parseLong(scalar("SELECT id FROM users WHERE username = 'hai.admin'"));
        admin = new ClientSession();
        admin.bindUser(adminId, "hai.admin", "ADMIN", "sid");
    }

    @AfterEach
    void cleanup() throws SQLException {
        if (db == null) {
            return;
        }
        String ids = "(SELECT id FROM users WHERE username LIKE 'h4h\\_%')";
        try (Connection c = db.getConnection(); Statement st = c.createStatement()) {
            st.execute("DELETE FROM group_messages WHERE sender_id IN " + ids
                    + " OR group_id IN (SELECT id FROM chat_groups WHERE created_by IN " + ids + ")");
            st.execute("DELETE FROM group_members WHERE user_id IN " + ids
                    + " OR group_id IN (SELECT id FROM chat_groups WHERE created_by IN " + ids + ")");
            st.execute("DELETE FROM chat_groups WHERE created_by IN " + ids);
            st.execute("DELETE FROM spam_reports WHERE reporter_id IN " + ids + " OR reported_id IN " + ids);
            st.execute("DELETE FROM activity_logs WHERE user_id IN " + ids);
            st.execute("DELETE FROM friendships WHERE user_id_1 IN " + ids + " OR user_id_2 IN " + ids);
            st.execute("DELETE FROM login_history WHERE user_id IN " + ids);
            st.execute("DELETE FROM users WHERE username LIKE 'h4h\\_%'");
        }
    }

    // ---------- helpers ----------

    private static String scalarQuiet(String sql) {
        try {
            return scalar(sql);
        } catch (SQLException ex) {
            return null;
        }
    }

    private static String scalar(String sql, Object... args) throws SQLException {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private static void exec(String sql, Object... args) throws SQLException {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            ps.execute();
        }
    }

    private static long newUser() throws SQLException {
        String u = "h4h_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        String sql = "INSERT INTO users (username, password_hash, full_name, email, status, role, created_at) "
                + "VALUES (?, ?, ?, ?, 'ACTIVE', 'USER', CAST('2002-03-10 10:00+07' AS TIMESTAMPTZ)) RETURNING id";
        return Long.parseLong(scalar(sql, u, PasswordUtil.hashPassword("Secret1!"), "H4 " + u, u + "@h4.test"));
    }

    private JsonObject ok(SocketAction action, String payloadJson) {
        JsonElement payload = payloadJson == null ? null : JsonParser.parseString(payloadJson);
        SocketResponse r = dispatcher.dispatch(new SocketRequest(action, "sid", payload), admin);
        assertTrue(r.isSuccess(), action + " lỗi: " + r.error());
        return r.payload().getAsJsonObject();
    }

    private static JsonObject find(JsonArray array, String key, long value) {
        for (JsonElement e : array) {
            if (e.getAsJsonObject().get(key).getAsLong() == value) {
                return e.getAsJsonObject();
            }
        }
        throw new AssertionError("Không thấy phần tử " + key + "=" + value);
    }

    // ---------- test ----------

    @Test
    void groupActionsReturnDocumentedShape() throws SQLException {
        long creator = newUser();
        long member = newUser();
        long g = Long.parseLong(scalar(
                "INSERT INTO chat_groups (group_name, created_by) VALUES ('h4h group', ?) RETURNING id", creator));
        exec("INSERT INTO group_members (group_id, user_id, is_admin) VALUES (?, ?, TRUE)", g, creator);
        exec("INSERT INTO group_members (group_id, user_id, is_admin) VALUES (?, ?, FALSE)", g, member);

        JsonObject list = ok(SocketAction.ADMIN_GROUP_LIST, null);
        assertEquals(2, find(list.getAsJsonArray("groups"), "id", g).get("memberCount").getAsInt());

        JsonObject detail = ok(SocketAction.ADMIN_GROUP_DETAIL, "{\"groupId\":" + g + "}");
        assertEquals(g, detail.getAsJsonObject("group").get("id").getAsLong());
        assertEquals(2, detail.getAsJsonObject("group").get("memberCount").getAsInt());
        JsonArray members = detail.getAsJsonArray("members");
        assertEquals(2, members.size());
        assertEquals(creator, members.get(0).getAsJsonObject().get("userId").getAsLong());
        assertTrue(members.get(0).getAsJsonObject().get("admin").getAsBoolean());
    }

    @Test
    void spamActionsReturnDocumentedShape() throws SQLException {
        long reporter = newUser();
        long reported = newUser();
        long report = Long.parseLong(scalar("INSERT INTO spam_reports (reporter_id, reported_id, reason, created_at) "
                + "VALUES (?, ?, 'spam', CAST('2002-03-05 10:00+07' AS TIMESTAMPTZ)) RETURNING id", reporter, reported));

        JsonObject list = ok(SocketAction.ADMIN_SPAM_LIST, "{\"fromDate\":\"2002-03-01\",\"toDate\":\"2002-03-31\"}");
        JsonObject row = find(list.getAsJsonArray("reports"), "id", report);
        assertEquals(reported, row.get("reportedId").getAsLong());

        JsonObject lock = ok(SocketAction.ADMIN_SPAM_LOCK_USER, "{\"reportId\":" + report + "}");
        assertEquals(report, lock.get("reportId").getAsLong());
        assertEquals(reported, lock.getAsJsonObject("user").get("id").getAsLong());
        assertEquals("LOCKED", lock.getAsJsonObject("user").get("status").getAsString());
        assertTrue(lock.has("sessionRevoked"));
        assertEquals("LOCKED", scalar("SELECT status FROM users WHERE id = ?", reported));
    }

    @Test
    void statsActionsReturnDocumentedShape() throws SQLException {
        long a = newUser();
        long b = newUser();
        exec("INSERT INTO friendships (user_id_1, user_id_2) VALUES (?, ?)", Math.min(a, b), Math.max(a, b));
        exec("INSERT INTO activity_logs (user_id, session_id, created_at) "
                + "VALUES (?, ?, CAST('2002-03-10 10:00+07' AS TIMESTAMPTZ))", a, UUID.randomUUID());

        JsonObject range = JsonParser.parseString("{\"fromDate\":\"2002-03-01\",\"toDate\":\"2002-03-31\"}")
                .getAsJsonObject();
        JsonObject newUsers = ok(SocketAction.ADMIN_NEW_USERS_STATS, range.toString());
        assertEquals(a, find(newUsers.getAsJsonArray("users"), "id", a).get("id").getAsLong());

        JsonObject friends = ok(SocketAction.ADMIN_FRIEND_STATS, null);
        JsonObject fs = findNested(friends.getAsJsonArray("stats"), a);
        assertEquals(1, fs.get("directFriendsCount").getAsInt());
        assertTrue(fs.has("friendsOfFriendsCount"));

        JsonObject active = ok(SocketAction.ADMIN_ACTIVE_USERS_STATS, range.toString());
        JsonObject as = findNested(active.getAsJsonArray("stats"), a);
        assertEquals(1, as.get("openAppCount").getAsInt());
        assertTrue(as.has("chatPartnersCount") && as.has("chatGroupsCount"));
    }

    @Test
    void chartActionsReturnTwelveMonthsAndYears() throws SQLException {
        long a = newUser();
        exec("INSERT INTO activity_logs (user_id, session_id, created_at) "
                + "VALUES (?, ?, CAST('2002-03-10 10:00+07' AS TIMESTAMPTZ))", a, UUID.randomUUID());

        for (SocketAction action : new SocketAction[] {
                SocketAction.ADMIN_CHART_REGISTRATIONS, SocketAction.ADMIN_CHART_ACTIVITY}) {
            JsonObject chart = ok(action, "{\"year\":2002}");
            assertEquals(2002, chart.get("year").getAsInt());
            JsonArray months = chart.getAsJsonArray("months");
            assertEquals(12, months.size());
            for (int m = 1; m <= 12; m++) {
                assertEquals(m, months.get(m - 1).getAsJsonObject().get("month").getAsInt());
            }
            assertEquals(1, months.get(2).getAsJsonObject().get("count").getAsInt());
            assertTrue(chart.getAsJsonArray("years").size() >= 1);
        }
    }

    private static JsonObject findNested(JsonArray stats, long userId) {
        for (JsonElement e : stats) {
            JsonObject o = e.getAsJsonObject();
            if (o.getAsJsonObject("user").get("id").getAsLong() == userId) {
                return o;
            }
        }
        throw new AssertionError("Không thấy user " + userId);
    }
}
