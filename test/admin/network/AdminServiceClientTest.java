package admin.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import shared.ClientConfig;
import shared.SocketAction;
import shared.SocketRequest;
import shared.dto.AdminLoginHistoryFilterDTO;
import shared.dto.AdminUserCreateDTO;
import shared.dto.AdminUserFilterDTO;
import shared.dto.AdminUserUpdateDTO;

class AdminServiceClientTest {
    private static final String ADMIN = "{\"id\":1,\"username\":\"hai.admin\",\"fullName\":\"Hải\","
            + "\"status\":\"ACTIVE\",\"role\":\"ADMIN\",\"online\":true}";
    private static final String USER = "{\"id\":7,\"username\":\"ngoc.vo\",\"fullName\":\"Ngọc\","
            + "\"status\":\"LOCKED\",\"role\":\"USER\",\"online\":false}";
    private static final String HISTORY = "{\"history\":[{\"id\":1,\"userId\":7,\"username\":\"ngoc.vo\","
            + "\"fullName\":\"Ngọc\",\"loginTimeIso\":\"2026-12-01T10:00:00\"}]}";
    private static final String GROUP = "{\"id\":3,\"groupName\":\"Nhóm\",\"createdBy\":1,"
            + "\"creatorUsername\":\"hai.admin\",\"encrypted\":true,\"memberCount\":2,\"createdAtIso\":\"x\"}";
    private static final String MONTHS = "[{\"month\":1,\"count\":4},{\"month\":2,\"count\":5}]";

    private final Map<SocketAction, String> responses = new ConcurrentHashMap<>();
    private FakeAdminServer server;
    private AdminSocketClient socket;
    private AdminServiceClient service;

    @BeforeEach
    void setUp() throws Exception {
        responses.put(SocketAction.AUTH_LOGIN, "{\"user\":" + ADMIN + "}");
        server = new FakeAdminServer(req -> {
            String body = responses.getOrDefault(req.action(), "{}");
            if (body.startsWith("ERR:")) {
                return List.of(FakeAdminServer.response(req.action().name(), "ERROR",
                        body.length() > 4 ? body.substring(4) : null, null));
            }
            return List.of(FakeAdminServer.ok(req.action().name(), body));
        });
        socket = new AdminSocketClient(new ClientConfig("127.0.0.1", server.port(), 1000), Duration.ofSeconds(5));
        service = new AdminServiceClient(socket);
    }

    @AfterEach
    void tearDown() throws Exception {
        socket.close();
        server.close();
    }

    private static <T> T get(CompletableFuture<T> f) throws Exception {
        return f.get(5, TimeUnit.SECONDS);
    }

    private static AdminClientException failure(CompletableFuture<?> f) {
        ExecutionException ex = assertThrows(ExecutionException.class, () -> f.get(5, TimeUnit.SECONDS));
        return (AdminClientException) ex.getCause();
    }

    private void login() throws Exception {
        get(service.login("hai.admin", "Admin@123"));
    }

    private SocketRequest last() {
        return server.requests.get(server.requests.size() - 1);
    }

    private JsonObject lastPayload() {
        return last().payload().getAsJsonObject();
    }

    @Test
    void loginSendsAdminClientType() throws Exception {
        assertEquals("hai.admin", get(service.login("hai.admin", "Admin@123")).username());
        assertEquals(SocketAction.AUTH_LOGIN, last().action());
        assertEquals("ADMIN", lastPayload().get("clientType").getAsString());
        assertEquals("Admin@123", lastPayload().get("password").getAsString());
    }

    @Test
    void loginRejectsNonAdminAndLogsOut() throws Exception {
        responses.put(SocketAction.AUTH_LOGIN, "{\"user\":" + USER + "}");
        AdminClientException ex = failure(service.login("ngoc.vo", "x"));
        assertEquals("Tài khoản này không có quyền quản trị.", ex.getMessage());
        assertFalse(ex.networkError());
        assertEquals(SocketAction.AUTH_LOGOUT, last().action());
        assertFalse(socket.isConnected());
    }

    @Test
    void logoutCompletesEvenOnError() throws Exception {
        login();
        responses.put(SocketAction.AUTH_LOGOUT, "ERR:lỗi");
        get(service.logout());
        assertFalse(socket.isConnected());
        get(service.logout());
    }

    @Test
    void userFunctions() throws Exception {
        login();
        responses.put(SocketAction.ADMIN_USER_LIST, "{\"users\":[" + USER + "]}");
        List<shared.dto.UserDTO> users = get(service.listUsers(
                new AdminUserFilterDTO("Ng", null, "LOCKED", "name", "asc")));
        assertEquals(1, users.size());
        assertEquals("ngoc.vo", users.get(0).username());
        assertEquals("LOCKED", lastPayload().get("status").getAsString());
        get(service.listUsers(null));
        assertEquals(SocketAction.ADMIN_USER_LIST, last().action());
        assertNull(last().payload());

        responses.put(SocketAction.ADMIN_USER_CREATE, "{\"user\":" + USER + "}");
        get(service.createUser(new AdminUserCreateDTO("u", "U", null, null, null, "u@x.vn", "pw1234")));
        assertEquals("pw1234", lastPayload().get("password").getAsString());

        responses.put(SocketAction.ADMIN_USER_UPDATE, "{\"user\":" + USER + "}");
        get(service.updateUser(new AdminUserUpdateDTO(7, "u", "U", null, null, null, "u@x.vn")));
        assertEquals(7, lastPayload().get("userId").getAsLong());

        responses.put(SocketAction.ADMIN_USER_CHANGE_STATUS, "{\"user\":" + USER + ",\"sessionRevoked\":true}");
        AdminResults.StatusChangeResult sc = get(service.changeUserStatus(7, "LOCKED"));
        assertTrue(sc.sessionRevoked());
        assertEquals("LOCKED", lastPayload().get("status").getAsString());

        responses.put(SocketAction.ADMIN_USER_RESET_PASSWORD, "{\"userId\":7}");
        assertNull(get(service.resetPassword(7, "New@123")));
        assertEquals("New@123", lastPayload().get("newPassword").getAsString());

        // 1.5: không gửi newPassword → Server sinh mật khẩu ngẫu nhiên và gửi email.
        responses.put(SocketAction.ADMIN_USER_RESET_PASSWORD, "{\"userId\":7,\"emailed\":true}");
        assertNull(get(service.resetPasswordByEmail(7)));
        assertEquals(7, lastPayload().get("userId").getAsLong());
        assertTrue(!lastPayload().has("newPassword") || lastPayload().get("newPassword").isJsonNull());

        responses.put(SocketAction.ADMIN_USER_LOGIN_HISTORY, HISTORY);
        assertEquals(1, get(service.userLoginHistory(7, 50)).size());
        assertEquals(50, lastPayload().get("limit").getAsInt());

        responses.put(SocketAction.ADMIN_USER_FRIENDS, "{\"friends\":[" + USER + "]}");
        assertEquals(1, get(service.userFriends(7)).size());
        assertFalse(lastPayload().has("limit"));

        responses.put(SocketAction.ADMIN_GLOBAL_LOGIN_HISTORY, HISTORY);
        assertEquals("ngoc.vo", get(service.globalLoginHistory(
                new AdminLoginHistoryFilterDTO("ngoc", "2026-12-01", null, 100))).get(0).username());
        assertEquals("2026-12-01", lastPayload().get("fromDate").getAsString());
        get(service.globalLoginHistory(null));
        assertNull(last().payload());
    }

    @Test
    void groupSpamAndStatsFunctions() throws Exception {
        login();
        responses.put(SocketAction.ADMIN_GROUP_LIST, "{\"groups\":[" + GROUP + "]}");
        assertEquals(3, get(service.listGroups()).get(0).id());
        assertNull(last().payload());

        responses.put(SocketAction.ADMIN_GROUP_DETAIL, "{\"group\":" + GROUP + ",\"members\":[{\"groupId\":3,"
                + "\"userId\":1,\"username\":\"hai.admin\",\"fullName\":\"Hải\",\"admin\":true,\"online\":true}]}");
        AdminResults.GroupDetailResult gd = get(service.groupDetail(3));
        assertEquals(1, gd.members().size());
        assertEquals(3, lastPayload().get("groupId").getAsLong());

        responses.put(SocketAction.ADMIN_SPAM_LIST, "{\"reports\":[{\"id\":9,\"reporterId\":1,\"reporterUsername\":\"a\","
                + "\"reportedId\":7,\"reportedUsername\":\"b\",\"reportedStatus\":\"ACTIVE\",\"reason\":\"r\","
                + "\"createdAtIso\":\"x\"}]}");
        assertEquals(9, get(service.listSpamReports(null, LocalDate.of(2026, 12, 31))).get(0).id());
        assertEquals("2026-12-31", lastPayload().get("toDate").getAsString());
        assertTrue(!lastPayload().has("fromDate") || lastPayload().get("fromDate").isJsonNull());

        responses.put(SocketAction.ADMIN_SPAM_LOCK_USER,
                "{\"reportId\":9,\"user\":" + USER + ",\"sessionRevoked\":false}");
        AdminResults.SpamLockResult sl = get(service.lockReportedUser(9));
        assertEquals(9, sl.reportId());
        assertFalse(sl.sessionRevoked());
        assertEquals(9, lastPayload().get("reportId").getAsLong());

        responses.put(SocketAction.ADMIN_NEW_USERS_STATS, "{\"users\":[" + USER + "]}");
        assertEquals(1, get(service.newUsers(LocalDate.of(2026, 1, 1), null)).size());
        assertEquals("2026-01-01", lastPayload().get("fromDate").getAsString());

        responses.put(SocketAction.ADMIN_FRIEND_STATS,
                "{\"stats\":[{\"user\":" + USER + ",\"directFriendsCount\":2,\"friendsOfFriendsCount\":5}]}");
        assertEquals(5, get(service.friendStats()).get(0).friendsOfFriendsCount());
        assertNull(last().payload());

        responses.put(SocketAction.ADMIN_ACTIVE_USERS_STATS, "{\"stats\":[{\"user\":" + USER
                + ",\"openAppCount\":3,\"chatPartnersCount\":2,\"chatGroupsCount\":1}]}");
        assertEquals(3, get(service.activeUsers(null, null)).get(0).openAppCount());

        String chart = "{\"year\":2026,\"months\":" + MONTHS + ",\"years\":[2026,2025]}";
        responses.put(SocketAction.ADMIN_CHART_REGISTRATIONS, chart);
        responses.put(SocketAction.ADMIN_CHART_ACTIVITY, chart);
        AdminResults.ChartResult c = get(service.registrationChart(null));
        assertEquals(2026, c.year());
        assertEquals(List.of(2026, 2025), c.years());
        assertEquals(5, c.months().get(1).count());
        assertEquals(2025, get(service.activityChart(2025)).years().get(1));
        assertEquals(2025, lastPayload().get("year").getAsInt());
    }

    @Test
    void errorMapping() throws Exception {
        login();
        responses.put(SocketAction.ADMIN_USER_CHANGE_STATUS, "ERR:Tài khoản đã ở trạng thái này.");
        AdminClientException ex = failure(service.changeUserStatus(7, "LOCKED"));
        assertEquals("Tài khoản đã ở trạng thái này.", ex.getMessage());
        assertFalse(ex.networkError());
        responses.put(SocketAction.ADMIN_USER_CHANGE_STATUS, "ERR:");
        assertEquals("Thao tác thất bại.", failure(service.changeUserStatus(7, "LOCKED")).getMessage());
    }

    @Test
    void missingKeysAreInvalid() throws Exception {
        login();
        AdminClientException ex = failure(service.listUsers(null));
        assertEquals("Phản hồi từ máy chủ không hợp lệ.", ex.getMessage());
        assertFalse(ex.networkError());
        responses.put(SocketAction.ADMIN_CHART_REGISTRATIONS, "{\"year\":2026,\"months\":" + MONTHS + "}");
        assertEquals("Phản hồi từ máy chủ không hợp lệ.", failure(service.registrationChart(null)).getMessage());
    }

    @Test
    void returnedListsAreImmutable() throws Exception {
        login();
        responses.put(SocketAction.ADMIN_USER_LIST, "{\"users\":[" + USER + "]}");
        List<shared.dto.UserDTO> users = get(service.listUsers(null));
        assertThrows(UnsupportedOperationException.class, () -> users.add(users.get(0)));
    }
}
