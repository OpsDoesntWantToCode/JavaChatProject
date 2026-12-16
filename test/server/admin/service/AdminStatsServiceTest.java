package server.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.admin.dao.AdminStatsDAO;
import server.admin.dao.AdminUserDAO;
import server.admin.service.AdminStatsService.ChartResult;
import server.admin.service.AdminStatsService.GroupDetail;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import server.util.PasswordUtil;
import shared.dto.ActiveUserStatsDTO;
import shared.dto.AdminDateRangeDTO;
import shared.dto.AdminGroupRefDTO;
import shared.dto.AdminSpamLockDTO;
import shared.dto.AdminUserRefDTO;
import shared.dto.AdminYearDTO;
import shared.dto.FriendStatsDTO;
import shared.dto.GroupDTO;
import shared.dto.MonthCountDTO;
import shared.dto.SpamReportDTO;
import shared.dto.UserDTO;

/** Test tích hợp H4 trên DB {@code java_chat_test}; tự bỏ qua nếu không kết nối được. Dữ liệu dùng năm 2001. */
class AdminStatsServiceTest {
    private static DbConnectionFactory db;
    private static final String LAST_ADMIN = "Không thể khóa/hạ quyền Admin hoạt động cuối cùng của hệ thống!";

    /** Nhật ký các Admin seed bị khóa tạm trong lần chạy này, dùng temp file riêng để tránh xung đột. */
    private static Path lockJournal;

    private static Path ensureLockJournal() throws IOException {
        if (lockJournal == null) {
            lockJournal = Files.createTempFile("h4-locked-admins-", ".txt");
            lockJournal.toFile().deleteOnExit();
        }
        return lockJournal;
    }

    private final List<String> revoked = new CopyOnWriteArrayList<>();
    private AdminUserService userService;
    private AdminStatsService service;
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
            System.err.println("[AdminStatsServiceTest] Không kết nối được DB: " + ex);
            db = null;
        }
        Assumptions.assumeTrue(db != null, "Không kết nối được java_chat_test, bỏ qua test tích hợp");
        Assumptions.assumeTrue(scalarQuiet("SELECT 1 FROM users WHERE username = 'hai.admin'") != null,
                "java_chat_test chưa có seed_demo.sql, bỏ qua test tích hợp");
    }

    private static String scalarQuiet(String sql) {
        try {
            return scalar(sql);
        } catch (SQLException ex) {
            return null;
        }
    }

    @BeforeEach
    void setUp() throws SQLException {
        Clock clock = Clock.system(AdminUserValidator.ZONE);
        userService = new AdminUserService(db, new AdminUserDAO(), id -> false,
                (id, st) -> revoked.add(id + ":" + st), clock);
        service = new AdminStatsService(db, new AdminStatsDAO(), id -> false, userService, clock);
        adminId = Long.parseLong(scalar("SELECT id FROM users WHERE username = 'hai.admin'"));
        cleanup();
    }

    @AfterEach
    void cleanup() throws SQLException {
        if (db == null) {
            return;
        }
        String ids = "(SELECT id FROM users WHERE username LIKE 'h4t\\_%')";
        try (Connection c = db.getConnection(); Statement st = c.createStatement()) {
            st.execute("DELETE FROM group_messages WHERE sender_id IN " + ids
                    + " OR group_id IN (SELECT id FROM chat_groups WHERE created_by IN " + ids + ")");
            st.execute("DELETE FROM group_members WHERE user_id IN " + ids
                    + " OR group_id IN (SELECT id FROM chat_groups WHERE created_by IN " + ids + ")");
            st.execute("DELETE FROM chat_groups WHERE created_by IN " + ids);
            st.execute("DELETE FROM direct_messages WHERE sender_id IN " + ids + " OR receiver_id IN " + ids);
            st.execute("DELETE FROM spam_reports WHERE reporter_id IN " + ids + " OR reported_id IN " + ids);
            st.execute("DELETE FROM activity_logs WHERE user_id IN " + ids);
            st.execute("DELETE FROM login_history WHERE user_id IN " + ids);
            st.execute("DELETE FROM friendships WHERE user_id_1 IN " + ids + " OR user_id_2 IN " + ids);
            st.execute("DELETE FROM users WHERE username LIKE 'h4t\\_%'");
            st.execute("UPDATE users SET status = 'ACTIVE' WHERE username = 'hai.admin'");
        }
        restoreJournaledAdmins();
    }

    private static void restoreJournaledAdmins() throws SQLException {
        try {
            if (lockJournal == null || !Files.exists(lockJournal)) {
                return;
            }
            for (String line : Files.readAllLines(lockJournal)) {
                if (!line.isBlank()) {
                    exec("UPDATE users SET status = 'ACTIVE' WHERE id = ?", Long.parseLong(line.trim()));
                }
            }
            Files.deleteIfExists(lockJournal);
        } catch (IOException ex) {
            throw new SQLException("Không khôi phục được nhật ký Admin bị khóa tạm", ex);
        }
    }

    // ---------- helpers ----------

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

    private static long id(String sql, Object... args) throws SQLException {
        return Long.parseLong(scalar(sql, args));
    }

    private static String uname() {
        return "h4t_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
    }

    private static long newUser(String status, String role, String createdAt) throws SQLException {
        String u = uname();
        return id("INSERT INTO users (username, password_hash, full_name, email, status, role, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, CAST(? AS TIMESTAMPTZ)) RETURNING id",
                u, PasswordUtil.hashPassword("Secret1!"), "H4 " + u, u + "@h4.test", status, role, createdAt);
    }

    private static long newUser() throws SQLException {
        return newUser("ACTIVE", "USER", "2001-01-15 10:00+07");
    }

    private static void befriend(long a, long b) throws SQLException {
        exec("INSERT INTO friendships (user_id_1, user_id_2) VALUES (?, ?)", Math.min(a, b), Math.max(a, b));
    }

    private static long newGroup(long creator) throws SQLException {
        return id("INSERT INTO chat_groups (group_name, created_by) VALUES ('h4t group', ?) RETURNING id", creator);
    }

    private static void addMember(long group, long user, boolean admin) throws SQLException {
        exec("INSERT INTO group_members (group_id, user_id, is_admin) VALUES (?, ?, ?)", group, user, admin);
    }

    private static long newReport(long reporter, long reported, String at) throws SQLException {
        return id("INSERT INTO spam_reports (reporter_id, reported_id, reason, created_at) "
                + "VALUES (?, ?, 'spam', CAST(? AS TIMESTAMPTZ)) RETURNING id", reporter, reported, at);
    }

    private static void openApp(long user, String at) throws SQLException {
        exec("INSERT INTO activity_logs (user_id, session_id, created_at) VALUES (?, ?, CAST(? AS TIMESTAMPTZ))",
                user, UUID.randomUUID(), at);
    }

    private static void dm(long from, long to, String at) throws SQLException {
        exec("INSERT INTO direct_messages (sender_id, receiver_id, content, created_at) "
                + "VALUES (?, ?, 'x', CAST(? AS TIMESTAMPTZ))", from, to, at);
    }

    private static void groupMsg(long group, long from, String at) throws SQLException {
        exec("INSERT INTO group_messages (group_id, sender_id, content, created_at) "
                + "VALUES (?, ?, 'x', CAST(? AS TIMESTAMPTZ))", group, from, at);
    }

    private static boolean mine(UserDTO u) {
        return u.username().startsWith("h4t_");
    }

    private static String message(Runnable r) {
        return assertThrows(AdminServiceException.class, r::run).getMessage();
    }

    private static final AdminDateRangeDTO MARCH = new AdminDateRangeDTO("2001-03-01", "2001-03-31");
    private static final AdminDateRangeDTO YEAR_2001 = new AdminDateRangeDTO("2001-01-01", "2001-12-31");

    // ---------- 1-2 nhóm ----------

    @Test
    void groupExcludesDeletedMembersAndOrdersAdminFirst() throws SQLException {
        long admin = newUser();
        long locked = newUser("LOCKED", "USER", "2001-01-15 10:00+07");
        long deleted = newUser("DELETED", "USER", "2001-01-15 10:00+07");
        long g = newGroup(admin);
        addMember(g, locked, false);
        addMember(g, deleted, false);
        addMember(g, admin, true);

        GroupDTO dto = service.listGroups().stream().filter(x -> x.id() == g).findFirst().orElseThrow();
        assertEquals(2, dto.memberCount());
        assertFalse(dto.encrypted());

        GroupDetail d = service.groupDetail(new AdminGroupRefDTO(g));
        assertEquals(2, d.group().memberCount());
        assertEquals(List.of(admin, locked), d.members().stream().map(m -> m.userId()).toList());
        assertTrue(d.members().get(0).admin());
        assertFalse(d.members().get(1).admin());
    }

    @Test
    void groupDetailNotFound() {
        assertEquals("Không tìm thấy nhóm đã chọn.", message(() -> service.groupDetail(new AdminGroupRefDTO(0))));
        assertEquals("Không tìm thấy nhóm đã chọn.",
                message(() -> service.groupDetail(new AdminGroupRefDTO(Long.MAX_VALUE))));
    }

    // ---------- 3 spam ----------

    @Test
    void spamRangeIsInclusiveInVietnamTime() throws SQLException {
        long a = newUser();
        long b = newUser();
        long c = newUser();
        long r1 = newReport(a, b, "2001-03-01 00:00+07");
        long r2 = newReport(a, c, "2001-03-31 23:59+07");
        long r3 = newReport(b, c, "2001-04-01 00:00+07");

        List<Long> ids = service.listSpam(MARCH).stream().map(SpamReportDTO::id).toList();
        assertTrue(ids.contains(r1) && ids.contains(r2));
        assertFalse(ids.contains(r3));
        assertEquals("Ngày bắt đầu không được sau ngày kết thúc.",
                message(() -> service.listSpam(new AdminDateRangeDTO("2001-03-31", "2001-03-01"))));
    }

    @Test
    void spamListCarriesReportedEmailForAdminFilter() throws SQLException {
        long a = newUser();
        long b = newUser();
        long report = newReport(a, b, "2001-03-10 09:00+07");

        SpamReportDTO dto = service.listSpam(MARCH).stream().filter(r -> r.id() == report).findFirst().orElseThrow();
        assertEquals(dto.reportedUsername() + "@h4.test", dto.reportedEmail());
    }

    // ---------- 4-6 khóa từ báo cáo ----------

    @Test
    void lockFromReportLocksReportedUserOnly() throws SQLException {
        long a = newUser();
        long b = newUser();
        long report = newReport(a, b, "2001-03-05 10:00+07");

        AdminUserService.StatusChangeResult r = service.lockReportedUser(adminId, new AdminSpamLockDTO(report));
        assertEquals("LOCKED", r.user().status());
        assertEquals(b, r.user().id());
        assertEquals("ACTIVE", scalar("SELECT status FROM users WHERE id = ?", a));
        assertEquals("LOCKED", scalar("SELECT status FROM users WHERE id = ?", b));
        assertEquals(List.of(b + ":LOCKED"), revoked);
        assertEquals("1", scalar("SELECT COUNT(*) FROM spam_reports WHERE id = ?", report));
    }

    @Test
    void lockFromReportRejectsRepeatAndUnknown() throws SQLException {
        long a = newUser();
        long b = newUser();
        long report = newReport(a, b, "2001-03-05 10:00+07");
        service.lockReportedUser(adminId, new AdminSpamLockDTO(report));

        assertEquals("Tài khoản đã ở trạng thái này.",
                message(() -> service.lockReportedUser(adminId, new AdminSpamLockDTO(report))));
        assertEquals("Không tìm thấy báo cáo đã chọn.",
                message(() -> service.lockReportedUser(adminId, new AdminSpamLockDTO(Long.MAX_VALUE))));
        assertEquals("Không tìm thấy báo cáo đã chọn.",
                message(() -> service.lockReportedUser(adminId, new AdminSpamLockDTO(0))));
    }

    @Test
    void lockFromReportKeepsLastActiveAdmin() throws SQLException {
        long reporter = newUser();
        long other = newUser("ACTIVE", "ADMIN", "2001-01-15 10:00+07");
        long report = newReport(reporter, other, "2001-03-05 10:00+07");
        List<Long> lockedAdmins = new ArrayList<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE' AND id NOT IN (?, ?)")) {
            ps.setLong(1, adminId);
            ps.setLong(2, other);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lockedAdmins.add(rs.getLong(1));
                }
            }
        }
        try {
            List<Long> allToJournal = new ArrayList<>(lockedAdmins);
            allToJournal.add(adminId);
            Files.write(ensureLockJournal(), allToJournal.stream().map(String::valueOf).toList());
            for (long x : lockedAdmins) {
                exec("UPDATE users SET status = 'LOCKED' WHERE id = ?", x);
            }
            // actor là người thao tác nhưng không tính vào Admin ACTIVE còn lại: khóa hai Admin còn lại.
            exec("UPDATE users SET status = 'LOCKED' WHERE id = ?", adminId);
            assertEquals(LAST_ADMIN,
                    message(() -> service.lockReportedUser(adminId, new AdminSpamLockDTO(report))));
            assertEquals("ACTIVE", scalar("SELECT status FROM users WHERE id = ?", other));
        } catch (IOException ex) {
            throw new SQLException(ex);
        } finally {
            restoreJournaledAdmins();
        }
    }

    // ---------- 7 đăng ký mới ----------

    @Test
    void newUsersCountsAllStatusesInRange() throws SQLException {
        long u1 = newUser("ACTIVE", "USER", "2001-05-10 09:00+07");
        long u2 = newUser("LOCKED", "USER", "2001-05-11 09:00+07");
        long u3 = newUser("DELETED", "USER", "2001-05-12 09:00+07");
        long late = newUser("ACTIVE", "USER", "2001-06-01 00:00+07");

        List<Long> ids = service.newUsers(new AdminDateRangeDTO("2001-05-01", "2001-05-31")).stream()
                .filter(AdminStatsServiceTest::mine).map(UserDTO::id).toList();
        assertEquals(List.of(u3, u2, u1), ids);
        assertFalse(ids.contains(late));
    }

    // ---------- 8-9 FOF ----------

    @Test
    void friendsOfFriendsExcludesSelfDirectAndDeleted() throws SQLException {
        long a = newUser();
        long b = newUser();
        long c = newUser("LOCKED", "USER", "2001-01-15 10:00+07");
        long d = newUser();
        long e = newUser("DELETED", "USER", "2001-01-15 10:00+07");
        long f = newUser();
        befriend(a, b);
        befriend(b, c);
        befriend(a, c);
        befriend(c, d);
        befriend(b, d);
        befriend(d, e);

        List<FriendStatsDTO> stats = service.friendStats().stream().filter(s -> mine(s.user())).toList();
        assertEquals(5, stats.size());
        FriendStatsDTO sa = statOf(stats, a);
        FriendStatsDTO sd = statOf(stats, d);
        FriendStatsDTO sf = statOf(stats, f);
        assertEquals(2, sa.directFriendsCount());
        assertEquals(1, sa.friendsOfFriendsCount());
        assertEquals(2, sd.directFriendsCount());
        assertEquals(1, sd.friendsOfFriendsCount());
        assertEquals(0, sf.directFriendsCount());
        assertEquals(0, sf.friendsOfFriendsCount());
        assertTrue(stats.stream().noneMatch(s -> s.user().id() == e));
        assertEquals(3, statOf(stats, c).directFriendsCount()); // C (LOCKED) vẫn được tính: B, A, D

        assertEquals(sa.directFriendsCount(), userService.friends(new AdminUserRefDTO(a, null)).size());
        assertEquals(sd.directFriendsCount(), userService.friends(new AdminUserRefDTO(d, null)).size());
    }

    private static FriendStatsDTO statOf(List<FriendStatsDTO> stats, long userId) {
        return stats.stream().filter(s -> s.user().id() == userId).findFirst().orElseThrow();
    }

    // ---------- 10-11 hoạt động ----------

    @Test
    void activeUsersCountsDistinctPartnersAndGroups() throws SQLException {
        long a = newUser();
        long b = newUser();
        long c = newUser();
        long g = newGroup(a);
        addMember(g, a, true);
        for (int i = 0; i < 3; i++) {
            openApp(a, "2001-03-0" + (i + 1) + " 10:00+07");
        }
        for (int i = 0; i < 5; i++) {
            dm(a, b, "2001-03-10 1" + i + ":00+07");
        }
        dm(a, c, "2001-03-11 10:00+07");
        dm(a, c, "2001-03-12 10:00+07");
        for (int i = 0; i < 4; i++) {
            groupMsg(g, a, "2001-03-15 1" + i + ":00+07");
        }

        List<ActiveUserStatsDTO> stats = service.activeUsers(YEAR_2001).stream()
                .filter(s -> mine(s.user())).toList();
        assertEquals(1, stats.size());
        ActiveUserStatsDTO sa = stats.get(0);
        assertEquals(a, sa.user().id());
        assertEquals(3, sa.openAppCount());
        assertEquals(2, sa.chatPartnersCount());
        assertEquals(1, sa.chatGroupsCount());

        ActiveUserStatsDTO narrow = service.activeUsers(new AdminDateRangeDTO("2001-03-01", "2001-03-01")).stream()
                .filter(s -> mine(s.user())).findFirst().orElseThrow();
        assertEquals(1, narrow.openAppCount());
        assertEquals(0, narrow.chatPartnersCount());
        assertEquals(0, narrow.chatGroupsCount());
    }

    @Test
    void openAppIsIdempotentPerSessionId() throws SQLException {
        long a = newUser();
        UUID session = UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            exec("INSERT INTO activity_logs (user_id, session_id, created_at) "
                    + "VALUES (?, ?, CAST('2001-03-01 10:00+07' AS TIMESTAMPTZ)) ON CONFLICT (session_id) DO NOTHING",
                    a, session);
        }
        ActiveUserStatsDTO s = service.activeUsers(YEAR_2001).stream()
                .filter(x -> x.user().id() == a).findFirst().orElseThrow();
        assertEquals(1, s.openAppCount());
    }

    // ---------- 12-14 biểu đồ ----------

    @Test
    void registrationChartUsesVietnamMonthBoundaries() throws SQLException {
        newUser("ACTIVE", "USER", "2000-12-31 17:30Z");
        newUser("ACTIVE", "USER", "2001-12-31 23:30+07");
        newUser("ACTIVE", "USER", "2001-12-31 17:30Z");

        ChartResult r = service.chartRegistrations(new AdminYearDTO(2001));
        assertEquals(2001, r.year());
        assertEquals(12, r.months().size());
        assertEquals(1, count(r, 1));
        assertEquals(1, count(r, 12));
        for (int m = 2; m <= 11; m++) {
            assertEquals(0, count(r, m), "tháng " + m);
        }
        for (int m = 1; m <= 12; m++) {
            assertEquals(m, r.months().get(m - 1).month());
        }
    }

    @Test
    void activityChartCountsDistinctUsersPerMonth() throws SQLException {
        long a = newUser();
        for (int i = 1; i <= 3; i++) {
            openApp(a, "2001-02-0" + i + " 10:00+07");
        }
        openApp(a, "2001-03-05 10:00+07");

        ChartResult r = service.chartActivity(new AdminYearDTO(2001));
        assertEquals(1, count(r, 2));
        assertEquals(1, count(r, 3));
        assertEquals(0, count(r, 1));
        assertEquals(0, count(r, 4));
    }

    @Test
    void chartDefaultsToCurrentYearAndValidatesRange() throws SQLException {
        newUser();
        Clock fixed = Clock.fixed(Instant.parse("2026-06-15T05:00:00Z"), AdminUserValidator.ZONE);
        AdminStatsService s = new AdminStatsService(db, new AdminStatsDAO(), id -> false, userService, fixed);

        ChartResult r = s.chartRegistrations(null);
        assertEquals(2026, r.year());
        assertTrue(r.years().contains(2026) && r.years().contains(2001));
        assertTrue(r.years().indexOf(2026) < r.years().indexOf(2001), "giảm dần");
        assertEquals(2026, s.chartActivity(new AdminYearDTO(null)).year());
        assertEquals("Năm không hợp lệ, cần từ 1900 đến 2100.",
                message(() -> s.chartRegistrations(new AdminYearDTO(1899))));
    }

    private static int count(ChartResult r, int month) {
        MonthCountDTO m = r.months().get(month - 1);
        return m.count();
    }
}
