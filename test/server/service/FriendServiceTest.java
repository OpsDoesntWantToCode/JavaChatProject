package server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import server.dao.FriendDAO;
import server.dao.UserDAO;
import server.network.SessionManager;
import shared.dto.FriendRequestDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UserDTO;

/** Test tích hợp FriendService trên java_chat_test; tự bỏ qua nếu không có DB. */
class FriendServiceTest {
    private static DbConnectionFactory db;
    private AuthService authService;
    private FriendService friendService;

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
        Assumptions.assumeTrue(db != null, "Không kết nối được java_chat_test, bỏ qua FriendServiceTest");
    }

    @BeforeEach
    void setUp() throws SQLException {
        cleanup();
        Clock clock = Clock.system(UserInputValidator.ZONE);
        UserDAO userDao = new UserDAO();
        authService = new AuthService(db, userDao, (to, n, p) -> {}, id -> false, clock);
        friendService = new FriendService(db, new FriendDAO(), userDao, new SessionManager(), new Gson(), clock);
    }

    @AfterEach
    void cleanup() throws SQLException {
        if (db == null) {
            return;
        }
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE username LIKE 'm3t\\_%'")) {
            ps.executeUpdate();
        }
    }

    @Test
    void friendLifecycleAndBlockRules() {
        UserDTO alice = authService.register(new RegisterRequestDTO(
                "m3t_alice", "Alice", null, null, null, "m3t_alice@example.test", "User@123"));
        UserDTO bob = authService.register(new RegisterRequestDTO(
                "m3t_bob", "Bob", null, null, null, "m3t_bob@example.test", "User@123"));

        FriendRequestDTO req = friendService.sendRequest(alice.id(), bob.id());
        assertEquals("PENDING", req.status());
        assertThrows(ServiceException.class, () -> friendService.sendRequest(bob.id(), alice.id()));

        List<FriendRequestDTO> inbox = friendService.listPendingRequests(bob.id(), null);
        assertEquals(1, inbox.size());

        FriendService.RespondResult res = friendService.respondRequest(bob.id(), req.requestId(), true);
        assertTrue(res.friendshipCreated());
        assertEquals(1, friendService.listFriends(alice.id(), "Bob").size());

        // Block: xóa bạn, ẩn khỏi tìm kiếm của người bị block, cấm gửi lời mời lại
        friendService.blockUser(alice.id(), bob.id());
        assertTrue(friendService.listFriends(alice.id(), null).isEmpty());
        assertTrue(friendService.searchUsers(bob.id(), "m3t_alice").isEmpty());
        assertThrows(ServiceException.class, () -> friendService.sendRequest(bob.id(), alice.id()));
        assertFalse(friendService.unfriend(alice.id(), bob.id()));
    }

    @Test
    void rejectsIdorRespondAndLockedSenderAcceptance() throws SQLException {
        UserDTO alice = authService.register(new RegisterRequestDTO(
                "m3t_a2", "Alice 2", null, null, null, "m3t_a2@example.test", "User@123"));
        UserDTO bob = authService.register(new RegisterRequestDTO(
                "m3t_b2", "Bob 2", null, null, null, "m3t_b2@example.test", "User@123"));
        UserDTO charlie = authService.register(new RegisterRequestDTO(
                "m3t_c2", "Charlie 2", null, null, null, "m3t_c2@example.test", "User@123"));

        FriendRequestDTO req = friendService.sendRequest(alice.id(), bob.id());
        // IDOR: Charlie không được phép chấp nhận hay từ chối lời mời gửi cho Bob
        assertThrows(ServiceException.class, () -> friendService.respondRequest(charlie.id(), req.requestId(), true));

        // Người gửi bị LOCKED -> Bob chấp nhận phải bị từ chối
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE users SET status = 'LOCKED' WHERE id = ?")) {
            ps.setLong(1, alice.id());
            ps.executeUpdate();
        }
        assertThrows(ServiceException.class, () -> friendService.respondRequest(bob.id(), req.requestId(), true));
        assertTrue(friendService.listFriends(bob.id(), null).isEmpty());
    }
}
