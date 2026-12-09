package server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import server.dao.UserDAO;
import server.network.ClientSession;
import shared.dto.ChangePasswordRequestDTO;
import shared.dto.LoginRequestDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UpdateProfileRequestDTO;
import shared.dto.UserDTO;

/** Test tích hợp AuthService trên java_chat_test; tự bỏ qua nếu không có DB. */
class AuthServiceTest {
    private static DbConnectionFactory db;
    private final AtomicReference<String> lastSentPassword = new AtomicReference<>();
    private AuthService service;

    @BeforeAll
    static void connect() {
        try {
            ServerConfig.DbConfig c = ServerConfig.load().db();
            DbConnectionFactory f = new DbConnectionFactory(
                    new ServerConfig.DbConfig(c.host(), c.port(), "java_chat_test", c.username(), c.password()));
            f.verifyConnection();
            db = f;
        } catch (Exception ex) {
            db = null;
        }
        Assumptions.assumeTrue(db != null, "Không kết nối được java_chat_test, bỏ qua AuthServiceTest");
    }

    @BeforeEach
    void setUp() throws SQLException {
        cleanup();
        lastSentPassword.set(null);
        service = new AuthService(
                db,
                new UserDAO(),
                (to, name, pass) -> lastSentPassword.set(pass),
                id -> false,
                Clock.system(UserInputValidator.ZONE));
    }

    @AfterEach
    void cleanup() throws SQLException {
        if (db == null) {
            return;
        }
        try (Connection conn = db.getConnection()) {
            try (PreparedStatement ps1 = conn.prepareStatement(
                    "DELETE FROM activity_logs WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'm2t\\_%')");
                 PreparedStatement ps2 = conn.prepareStatement(
                    "DELETE FROM login_history WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'm2t\\_%')");
                 PreparedStatement ps3 = conn.prepareStatement(
                    "DELETE FROM users WHERE username LIKE 'm2t\\_%'")) {
                ps1.executeUpdate();
                ps2.executeUpdate();
                ps3.executeUpdate();
            }
        }
    }

    @Test
    void registerLoginIdempotentOpenAppAndProfile() throws SQLException {
        UserDTO reg = service.register(new RegisterRequestDTO(
                "m2t_alice", "Alice Test", "HCM", "2005-01-10", "FEMALE", "m2t_alice@example.test", "User@123"));
        assertEquals("m2t_alice", reg.username());
        assertEquals("USER", reg.role());

        assertThrows(ServiceException.class, () -> service.register(new RegisterRequestDTO(
                "m2t_alice2", "Alice 2", null, null, null, "M2T_ALICE@example.test", "User@123")));

        String sessionUuid = UUID.randomUUID().toString();
        ClientSession cs1 = new ClientSession();
        UserDTO logged = service.login(new LoginRequestDTO("m2t_alice", "User@123", "USER"), sessionUuid, cs1);
        assertEquals(reg.id(), logged.id());
        assertTrue(cs1.isAuthenticated());
        assertFalse(cs1.isAdmin());

        // Reconnect dùng lại cùng session_id không tạo thêm dòng activity_logs
        ClientSession cs2 = new ClientSession();
        service.login(new LoginRequestDTO("m2t_alice", "User@123", "USER"), sessionUuid, cs2);
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM activity_logs WHERE session_id = ?")) {
            ps.setObject(1, UUID.fromString(sessionUuid));
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                assertEquals(1, rs.getInt(1));
            }
        }

        // Cập nhật hồ sơ & đổi mật khẩu
        UserDTO updated = service.updateProfile(reg.id(), new UpdateProfileRequestDTO(
                "Alice Updated", "Hà Nội", "2005-02-20", "OTHER"));
        assertEquals("Alice Updated", updated.fullName());

        assertThrows(ServiceException.class,
                () -> service.changePassword(reg.id(), new ChangePasswordRequestDTO("Wrong@123", "NewPass@123")));
        service.changePassword(reg.id(), new ChangePasswordRequestDTO("User@123", "NewPass@123"));
        service.login(new LoginRequestDTO("m2t_alice", "NewPass@123", "USER"), UUID.randomUUID().toString(), new ClientSession());
    }

    @Test
    void forgotPasswordCommitsOnMailSuccessAndRollsBackOnMailFailure() {
        UserDTO reg = service.register(new RegisterRequestDTO(
                "m2t_bob", "Bob Test", null, null, null, "m2t_bob@example.test", "User@123"));

        // Mail thất bại -> rollback, mật khẩu cũ vẫn đăng nhập được
        AuthService failingMailService = new AuthService(
                db, new UserDAO(), (to, n, p) -> { throw new ServiceException("SMTP fail"); },
                id -> false, Clock.system(UserInputValidator.ZONE));
        assertThrows(ServiceException.class, () -> failingMailService.forgotPassword("m2t_bob@example.test"));
        service.login(new LoginRequestDTO("m2t_bob", "User@123", "USER"), UUID.randomUUID().toString(), new ClientSession());

        // Mail thành công -> đổi sang mật khẩu ngẫu nhiên mới
        service.forgotPassword("m2t_bob");
        String newPass = lastSentPassword.get();
        assertTrue(newPass != null && newPass.length() == 12);
        service.login(new LoginRequestDTO("m2t_bob", newPass, "USER"), UUID.randomUUID().toString(), new ClientSession());
        assertEquals(reg.id(), service.getProfile(reg.id()).id());
    }

    @Test
    void adminLoginRecordsHistoryButNotOpenApp() throws SQLException {
        UserDTO reg = service.register(new RegisterRequestDTO(
                "m2t_root", "Root Test", null, null, null, "m2t_root@example.test", "User@123"));
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE users SET role = 'ADMIN' WHERE id = ?")) {
            ps.setLong(1, reg.id());
            ps.executeUpdate();
        }
        String adminSession = UUID.randomUUID().toString();
        service.login(new LoginRequestDTO("m2t_root", "User@123", "ADMIN"), adminSession, new ClientSession());
        assertEquals(1, countRows("SELECT COUNT(*) FROM login_history WHERE user_id = ?", reg.id(), null));
        assertEquals(0, countRows("SELECT COUNT(*) FROM activity_logs WHERE session_id = ?", 0, adminSession));

        String userSession = UUID.randomUUID().toString();
        ClientSession downgradedSession = new ClientSession();
        UserDTO asUser = service.login(new LoginRequestDTO("m2t_root", "User@123", "USER"), userSession, downgradedSession);
        assertFalse(downgradedSession.isAdmin(), "Đăng nhập từ User.jar phải hạ quyền phiên xuống USER");
        assertTrue(asUser.online());
        assertEquals(1, countRows("SELECT COUNT(*) FROM activity_logs WHERE session_id = ?", 0, userSession));

        // Logout phải giải phóng phiên
        service.logout(downgradedSession);
        assertFalse(downgradedSession.isAuthenticated());
    }

    @Test
    void rejectsLockedDeletedNonAdminAndMapsDuplicateUsernameContainingEmail() throws SQLException {
        // Username chứa chữ "email" nhưng trùng username phải báo trùng username, không nhầm sang email
        service.register(new RegisterRequestDTO(
                "m2t_emailbox", "Box 1", null, null, null, "m2t_box1@example.test", "User@123"));
        ServiceException dupUser = assertThrows(ServiceException.class, () -> service.register(new RegisterRequestDTO(
                "m2t_emailbox", "Box 2", null, null, null, "m2t_box2@example.test", "User@123")));
        assertTrue(dupUser.getMessage().contains("Tên đăng nhập"), dupUser.getMessage());

        // Tài khoản USER thường bị chặn nếu đăng nhập clientType = ADMIN
        assertThrows(ServiceException.class, () -> service.login(
                new LoginRequestDTO("m2t_emailbox", "User@123", "ADMIN"), UUID.randomUUID().toString(), new ClientSession()));

        // Tài khoản LOCKED và DELETED đều bị từ chối đăng nhập
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE users SET status = ? WHERE username = ?")) {
            ps.setString(1, "LOCKED");
            ps.setString(2, "m2t_emailbox");
            ps.executeUpdate();
            assertThrows(ServiceException.class, () -> service.login(
                    new LoginRequestDTO("m2t_emailbox", "User@123", "USER"), UUID.randomUUID().toString(), new ClientSession()));

            ps.setString(1, "DELETED");
            ps.setString(2, "m2t_emailbox");
            ps.executeUpdate();
            assertThrows(ServiceException.class, () -> service.login(
                    new LoginRequestDTO("m2t_emailbox", "User@123", "USER"), UUID.randomUUID().toString(), new ClientSession()));
        }
    }

    private static int countRows(String sql, long userId, String sessionUuid) throws SQLException {
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (sessionUuid != null) {
                ps.setObject(1, UUID.fromString(sessionUuid));
            } else {
                ps.setLong(1, userId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }
}
