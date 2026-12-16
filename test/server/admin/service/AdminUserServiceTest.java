package server.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.admin.dao.AdminUserDAO;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import server.service.MailSender;
import server.service.ServiceException;
import server.util.PasswordUtil;
import shared.dto.AdminLoginHistoryFilterDTO;
import shared.dto.AdminPasswordResetDTO;
import shared.dto.AdminUserCreateDTO;
import shared.dto.AdminUserFilterDTO;
import shared.dto.AdminUserRefDTO;
import shared.dto.AdminUserStatusDTO;
import shared.dto.AdminUserUpdateDTO;
import shared.dto.LoginHistoryDTO;
import shared.dto.UserDTO;

/** Test tích hợp trên DB {@code java_chat_test}; tự bỏ qua nếu không kết nối được. */
class AdminUserServiceTest {
    private static DbConnectionFactory db;
    private static final String LAST_ADMIN = "Không thể khóa/hạ quyền Admin hoạt động cuối cùng của hệ thống!";

    private final List<String> revoked = new CopyOnWriteArrayList<>();
    private AdminUserService service;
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
            System.err.println("[AdminUserServiceTest] Không kết nối được DB: " + ex);
            db = null;
        }
        Assumptions.assumeTrue(db != null, "Không kết nối được java_chat_test, bỏ qua test tích hợp");
        Assumptions.assumeTrue(seedExists("hai.admin") && seedExists("dung.do"),
                "java_chat_test chưa có seed_demo.sql (thiếu hai.admin/dung.do), bỏ qua test tích hợp");
    }

    private static boolean seedExists(String username) {
        try {
            return scalar("SELECT 1 FROM users WHERE username = ?", username) != null;
        } catch (SQLException ex) {
            System.err.println("[AdminUserServiceTest] Không đọc được seed: " + ex);
            return false;
        }
    }

    /** Khóa mọi Admin ACTIVE khác {@code keepId} để test tự dựng trạng thái "Admin cuối cùng"; trả về id đã khóa. */
    private static List<Long> lockOtherAdmins(long keepId) throws SQLException {
        List<Long> locked = new ArrayList<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE' AND id <> ?")) {
            ps.setLong(1, keepId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    locked.add(rs.getLong(1));
                }
            }
        }
        for (long id : locked) {
            exec("UPDATE users SET status = 'LOCKED' WHERE id = ?", id);
        }
        return locked;
    }

    private static void restoreAdmins(List<Long> ids) throws SQLException {
        for (long id : ids) {
            exec("UPDATE users SET status = 'ACTIVE' WHERE id = ?", id);
        }
    }

    @BeforeEach
    void setUp() throws SQLException {
        service = new AdminUserService(db, new AdminUserDAO(), id -> false,
                (id, st) -> revoked.add(id + ":" + st), Clock.system(AdminUserValidator.ZONE));
        adminId = idOf("hai.admin");
        cleanup();
    }

    @AfterEach
    void cleanup() throws SQLException {
        if (db == null) {
            return;
        }
        try (Connection c = db.getConnection(); Statement st = c.createStatement()) {
            st.execute("DELETE FROM login_history WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'h3t\\_%')");
            st.execute("DELETE FROM friendships WHERE user_id_1 IN (SELECT id FROM users WHERE username LIKE 'h3t\\_%') "
                    + "OR user_id_2 IN (SELECT id FROM users WHERE username LIKE 'h3t\\_%')");
            st.execute("DELETE FROM users WHERE username LIKE 'h3t\\_%'");
            st.execute("UPDATE users SET status = 'ACTIVE' WHERE username = 'hai.admin'");
        }
    }

    // ---------- helpers ----------

    private static String uname() {
        return "h3t_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
    }

    private UserDTO create(String username, String fullName) {
        return service.createUser(new AdminUserCreateDTO(username, fullName, null, null, null,
                username + "@h3.test", "Secret1!"));
    }

    private UserDTO create() {
        String u = uname();
        return create(u, "Test " + u);
    }

    private static long idOf(String username) throws SQLException {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT id FROM users WHERE username = ?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "thiếu user seed " + username);
                return rs.getLong(1);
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

    private static long insertAdmin(String username) throws SQLException {
        String hash = PasswordUtil.hashPassword("Admin@123");
        return Long.parseLong(scalar("INSERT INTO users (username, password_hash, full_name, email, role) "
                + "VALUES (?, ?, 'Admin Test', ?, 'ADMIN') RETURNING id", username, hash, username + "@h3.test"));
    }

    private AdminUserFilterDTO filter(String name, String user, String status, String by, String dir) {
        return new AdminUserFilterDTO(name, user, status, by, dir);
    }

    private AdminServiceException fail(Runnable r) {
        return assertThrows(AdminServiceException.class, r::run);
    }

    private UserDTO status(long actor, long id, String st) {
        return service.changeStatus(actor, new AdminUserStatusDTO(id, st)).user();
    }

    // ---------- 1-2 list ----------

    @Test
    void listFiltersCombineAndTreatWildcardsAsLiterals() {
        // '%' không hợp lệ trong username nên kiểm tra escape '_' ở username, '%' ở họ tên
        UserDTO a = create("h3t_a_b1", "Alpha 50% Test");
        create("h3t_axb2", "Alpha 50x Test");

        List<UserDTO> r = service.listUsers(filter("50%", "H3T_A", "ACTIVE", null, null));
        assertEquals(List.of(a.id()), r.stream().map(UserDTO::id).toList());

        r = service.listUsers(filter(null, "h3t_a_b", null, null, null));
        assertEquals(List.of(a.id()), r.stream().map(UserDTO::id).toList(), "'_' phải là ký tự thường");

        r = service.listUsers(filter("alpha", "h3t_", "LOCKED", null, null));
        assertTrue(r.isEmpty());
    }

    @Test
    void listIncludesDeletedWhenNoStatusAndSortsStably() {
        UserDTO a = create("h3t_s1", "Bình");
        UserDTO b = create("h3t_s2", "An");
        UserDTO c = create("h3t_s3", "An");
        List<Long> byName = service.listUsers(filter(null, "h3t_s", null, "FULL_NAME", "ASC"))
                .stream().map(UserDTO::id).toList();
        assertEquals(List.of(b.id(), c.id(), a.id()), byName);
        List<Long> byCreated = service.listUsers(filter(null, "h3t_s", null, "CREATED_AT", "DESC"))
                .stream().map(UserDTO::id).toList();
        assertEquals(List.of(c.id(), b.id(), a.id()), byCreated);
        assertTrue(service.listUsers(filter(null, "dung.do", null, null, null)).stream()
                .anyMatch(u -> "DELETED".equals(u.status())));
    }

    // ---------- 3-5 create ----------

    @Test
    void createStoresActiveUserWithHashedPassword() throws SQLException {
        String u = uname();
        UserDTO dto = service.createUser(new AdminUserCreateDTO(u.toUpperCase(), " Họ Tên ", null,
                "2000-01-02", "MALE", " " + u.toUpperCase() + "@H3.TEST ", "Secret1!"));
        assertEquals(u, dto.username());
        assertEquals("ACTIVE", dto.status());
        assertEquals("USER", dto.role());
        assertEquals(u + "@h3.test", dto.email());
        assertEquals("2000-01-02", dto.dobIso());
        assertNotNull(dto.createdAtIso());
        assertTrue(dto.createdAtIso().endsWith("+07:00"));
        String hash = scalar("SELECT password_hash FROM users WHERE id = ?", dto.id());
        assertTrue(PasswordUtil.verifyPassword("Secret1!", hash));
    }

    @Test
    void createRejectsDuplicateUsernameEvenWhenDeleted() {
        AdminServiceException ex = fail(() -> service.createUser(new AdminUserCreateDTO(
                "dung.do", "X", null, null, null, "h3t_new@h3.test", "Secret1!")));
        assertEquals("Username đã được sử dụng, kể cả ở tài khoản đã xóa.", ex.getMessage());
    }

    @Test
    void createEmailUniquenessIgnoresDeletedAccounts() {
        UserDTO a = create();
        String u = uname();
        AdminServiceException ex = fail(() -> service.createUser(new AdminUserCreateDTO(
                u, "X", null, null, null, a.email(), "Secret1!")));
        assertEquals("Email đang được sử dụng bởi tài khoản hoạt động hoặc bị khóa.", ex.getMessage());

        UserDTO ok = service.createUser(new AdminUserCreateDTO(
                u, "X", null, null, null, "dung.do@example.test", "Secret1!"));
        assertEquals("dung.do@example.test", ok.email());
    }

    // ---------- 6 update ----------

    @Test
    void updateRejectsDeletedAndDuplicateEmailWithoutChangingData() throws SQLException {
        UserDTO a = create();
        UserDTO b = create();
        long deletedId = idOf("dung.do");

        AdminServiceException e1 = fail(() -> service.updateUser(new AdminUserUpdateDTO(
                deletedId, "dung.do", "Đã sửa", null, null, null, "dung.do@example.test")));
        assertEquals("Tài khoản đã xóa chỉ được xem, không thể sửa hoặc khôi phục.", e1.getMessage());

        AdminServiceException e2 = fail(() -> service.updateUser(new AdminUserUpdateDTO(
                b.id(), b.username(), "Tên mới", null, null, null, a.email())));
        assertEquals("Email đang được sử dụng bởi tài khoản hoạt động hoặc bị khóa.", e2.getMessage());
        assertEquals(b.fullName(), scalar("SELECT full_name FROM users WHERE id = ?", b.id()));

        UserDTO updated = service.updateUser(new AdminUserUpdateDTO(
                b.id(), b.username(), "Tên mới", "HCM", null, "FEMALE", b.email()));
        assertEquals("Tên mới", updated.fullName());
        assertEquals("ACTIVE", updated.status());
    }

    // ---------- 7-9 status ----------

    @Test
    void lockUnlockDeleteCallsRevokerOnlyForLockAndDelete() {
        UserDTO u = create();
        assertEquals("LOCKED", status(adminId, u.id(), "LOCKED").status());
        assertEquals("ACTIVE", status(adminId, u.id(), "ACTIVE").status());
        assertEquals("DELETED", status(adminId, u.id(), "DELETED").status());
        assertEquals(List.of(u.id() + ":LOCKED", u.id() + ":DELETED"), new ArrayList<>(revoked));
    }

    @Test
    void invalidTransitionsAreRejected() throws SQLException {
        UserDTO u = create();
        long deletedId = idOf("dung.do");
        fail(() -> status(adminId, deletedId, "ACTIVE"));
        fail(() -> status(adminId, deletedId, "LOCKED"));
        fail(() -> status(adminId, u.id(), "ACTIVE"));
        status(adminId, u.id(), "LOCKED");
        fail(() -> status(adminId, u.id(), "LOCKED"));
        assertEquals(1, revoked.size());
    }

    @Test
    void adminCannotLockOrDeleteSelf() {
        AdminServiceException ex = fail(() -> status(adminId, adminId, "LOCKED"));
        assertEquals("Không thể tự khóa hoặc xóa tài khoản của chính mình.", ex.getMessage());
    }

    // ---------- 10-11 last admin ----------

    @Test
    void lastActiveAdminCannotBeLocked() throws SQLException {
        List<Long> others = lockOtherAdmins(adminId);
        try {
            UserDTO actor = create();
            AdminServiceException ex = fail(() -> status(actor.id(), adminId, "LOCKED"));
            assertEquals(LAST_ADMIN, ex.getMessage());
            assertEquals("ACTIVE", scalar("SELECT status FROM users WHERE id = ?", adminId));
            assertTrue(revoked.isEmpty());
        } finally {
            restoreAdmins(others);
        }
    }

    @Test
    void concurrentLockOfTwoAdminsLeavesExactlyOneActive() throws Exception {
        List<Long> others = lockOtherAdmins(adminId);
        long t = insertAdmin(uname());
        UserDTO actor = create();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> futures = new ArrayList<>();
            for (long target : new long[] {adminId, t}) {
                Callable<String> job = () -> {
                    start.await();
                    try {
                        status(actor.id(), target, "LOCKED");
                        return "OK";
                    } catch (AdminServiceException ex) {
                        return ex.getMessage();
                    }
                };
                futures.add(pool.submit(job));
            }
            start.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> f : futures) {
                results.add(f.get());
            }
            assertEquals(1, results.stream().filter("OK"::equals).count(), results.toString());
            assertEquals(1, results.stream().filter(LAST_ADMIN::equals).count(), results.toString());
            assertEquals("1", scalar("SELECT COUNT(*) FROM users WHERE role='ADMIN' AND status='ACTIVE'"));
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);
            exec("DELETE FROM users WHERE id = ?", t);
            restoreAdmins(others);
        }
    }

    // ---------- 12 reset password ----------

    @Test
    void resetPasswordRules() throws SQLException {
        UserDTO u = create();
        service.resetPassword(new AdminPasswordResetDTO(u.id(), "NewPass#1"));
        assertTrue(PasswordUtil.verifyPassword("NewPass#1", scalar("SELECT password_hash FROM users WHERE id = ?", u.id())));

        status(adminId, u.id(), "LOCKED");
        service.resetPassword(new AdminPasswordResetDTO(u.id(), "Another#2"));

        long deletedId = idOf("dung.do");
        fail(() -> service.resetPassword(new AdminPasswordResetDTO(deletedId, "NewPass#1")));
        fail(() -> service.resetPassword(new AdminPasswordResetDTO(u.id(), "12345")));
    }

    // ---------- 12b khởi tạo lại mật khẩu ngẫu nhiên + email ----------

    private record SentMail(String to, String fullName, String password) {
    }

    private AdminUserService serviceWithMail(MailSender mailer) {
        return new AdminUserService(db, new AdminUserDAO(), id -> false,
                (id, st) -> revoked.add(id + ":" + st), Clock.system(AdminUserValidator.ZONE), mailer);
    }

    @Test
    void randomResetEmailsNewPasswordToUser() throws SQLException {
        UserDTO u = create();
        List<SentMail> sent = new CopyOnWriteArrayList<>();
        AdminUserService withMail = serviceWithMail((to, name, pwd) -> sent.add(new SentMail(to, name, pwd)));

        assertTrue(withMail.resetPassword(new AdminPasswordResetDTO(u.id(), null)));

        assertEquals(1, sent.size());
        SentMail mail = sent.get(0);
        assertEquals(u.email(), mail.to());
        assertEquals(u.fullName(), mail.fullName());
        assertEquals(AdminUserService.RANDOM_PASSWORD_LENGTH, mail.password().length());
        String hash = scalar("SELECT password_hash FROM users WHERE id = ?", u.id());
        assertTrue(PasswordUtil.verifyPassword(mail.password(), hash));
        assertFalse(PasswordUtil.verifyPassword("Secret1!", hash));
        assertTrue(revoked.contains(u.id() + ":PASSWORD_RESET"));

        // Admin tự nhập (1.4) không gửi email.
        assertFalse(withMail.resetPassword(new AdminPasswordResetDTO(u.id(), "Manual#1")));
        assertEquals(1, sent.size());
    }

    @Test
    void randomResetKeepsOldPasswordWhenMailFails() throws SQLException {
        UserDTO u = create();
        String before = scalar("SELECT password_hash FROM users WHERE id = ?", u.id());
        AdminUserService failing = serviceWithMail((to, name, pwd) -> {
            throw new ServiceException("Không thể gửi email khôi phục mật khẩu. Vui lòng thử lại sau.");
        });

        AdminServiceException ex = fail(() -> failing.resetPassword(new AdminPasswordResetDTO(u.id(), null)));

        assertEquals("Không thể gửi email khôi phục mật khẩu. Vui lòng thử lại sau.", ex.getMessage());
        assertEquals(before, scalar("SELECT password_hash FROM users WHERE id = ?", u.id()));
        assertFalse(revoked.contains(u.id() + ":PASSWORD_RESET"));
    }

    @Test
    void randomResetRejectsDeletedUserWithoutSendingMail() throws SQLException {
        List<SentMail> sent = new CopyOnWriteArrayList<>();
        AdminUserService withMail = serviceWithMail((to, name, pwd) -> sent.add(new SentMail(to, name, pwd)));
        long deletedId = idOf("dung.do");

        fail(() -> withMail.resetPassword(new AdminPasswordResetDTO(deletedId, null)));
        assertTrue(sent.isEmpty());
    }

    @Test
    void randomResetWithoutMailServiceReportsSmtpNotConfigured() throws SQLException {
        UserDTO u = create();
        String before = scalar("SELECT password_hash FROM users WHERE id = ?", u.id());

        AdminServiceException ex = fail(() -> service.resetPassword(new AdminPasswordResetDTO(u.id(), null)));

        assertEquals("Máy chủ chưa cấu hình dịch vụ gửi email SMTP.", ex.getMessage());
        assertEquals(before, scalar("SELECT password_hash FROM users WHERE id = ?", u.id()));
    }

    // ---------- 13-14 login history ----------

    @Test
    void userLoginHistoryHonoursLimitAndOrder() throws SQLException {
        UserDTO u = create();
        for (String ts : new String[] {"2026-11-01T10:00:00+07", "2026-11-02T10:00:00+07", "2026-11-03T10:00:00+07"}) {
            exec("INSERT INTO login_history (user_id, login_time) VALUES (?, CAST(? AS TIMESTAMPTZ))", u.id(), ts);
        }
        List<LoginHistoryDTO> h = service.userLoginHistory(new AdminUserRefDTO(u.id(), 2));
        assertEquals(2, h.size());
        assertEquals("2026-11-03T10:00:00+07:00", h.get(0).loginTimeIso());
        assertEquals("2026-11-02T10:00:00+07:00", h.get(1).loginTimeIso());
        fail(() -> service.userLoginHistory(new AdminUserRefDTO(u.id(), 1001)));
        fail(() -> service.userLoginHistory(new AdminUserRefDTO(987654321L, null)));
    }

    @Test
    void globalLoginHistoryIncludesBothBoundaryDays() throws SQLException {
        UserDTO u = create();
        exec("INSERT INTO login_history (user_id, login_time) VALUES (?, CAST(? AS TIMESTAMPTZ))", u.id(), "2026-10-10T00:00:00+07");
        exec("INSERT INTO login_history (user_id, login_time) VALUES (?, CAST(? AS TIMESTAMPTZ))", u.id(), "2026-10-12T23:59:00+07");
        exec("INSERT INTO login_history (user_id, login_time) VALUES (?, CAST(? AS TIMESTAMPTZ))", u.id(), "2026-10-09T23:59:00+07");
        exec("INSERT INTO login_history (user_id, login_time) VALUES (?, CAST(? AS TIMESTAMPTZ))", u.id(), "2026-10-13T00:00:00+07");

        List<LoginHistoryDTO> h = service.globalLoginHistory(
                new AdminLoginHistoryFilterDTO(u.username(), "2026-10-10", "2026-10-12", null));
        assertEquals(List.of("2026-10-12T23:59:00+07:00", "2026-10-10T00:00:00+07:00"),
                h.stream().map(LoginHistoryDTO::loginTimeIso).toList());
        fail(() -> service.globalLoginHistory(
                new AdminLoginHistoryFilterDTO(null, "2026-10-12", "2026-10-10", null)));
        fail(() -> service.globalLoginHistory(new AdminLoginHistoryFilterDTO(null, "12/10/2026", null, null)));
    }

    // ---------- 15 friends ----------

    @Test
    void friendsExcludeDeletedAndDeletedOwnerGetsEmptyList() throws SQLException {
        UserDTO owner = create();
        UserDTO active = create();
        UserDTO locked = create();
        UserDTO deleted = create();
        for (UserDTO f : new UserDTO[] {active, locked, deleted}) {
            exec("INSERT INTO friendships (user_id_1, user_id_2) VALUES (?, ?)",
                    Math.min(owner.id(), f.id()), Math.max(owner.id(), f.id()));
        }
        status(adminId, locked.id(), "LOCKED");
        status(adminId, deleted.id(), "DELETED");

        List<UserDTO> friends = service.friends(new AdminUserRefDTO(owner.id(), null));
        assertEquals(java.util.Set.of(active.id(), locked.id()),
                friends.stream().map(UserDTO::id).collect(java.util.stream.Collectors.toSet()));
        assertFalse(friends.stream().anyMatch(f -> "DELETED".equals(f.status())));

        status(adminId, owner.id(), "DELETED");
        assertTrue(service.friends(new AdminUserRefDTO(owner.id(), null)).isEmpty());
        fail(() -> service.friends(new AdminUserRefDTO(987654321L, null)));
    }
}
