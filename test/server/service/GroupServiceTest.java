package server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import server.dao.FriendDAO;
import server.dao.GroupDAO;
import server.dao.UserDAO;
import server.network.SessionManager;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.GroupRefDTO;
import shared.dto.GroupSendMessageRequestDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UserDTO;

/** Test tích hợp GroupService trên java_chat_test; tự bỏ qua nếu không có DB. */
class GroupServiceTest {
    private static DbConnectionFactory db;
    private AuthService authService;
    private GroupService groupService;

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
        Assumptions.assumeTrue(db != null, "Không kết nối được java_chat_test, bỏ qua GroupServiceTest");
    }

    @BeforeEach
    void setUp() throws SQLException {
        cleanup();
        byte[] key = new byte[32];
        java.util.Arrays.fill(key, (byte) 0x11);
        ServerConfig cfg = new ServerConfig(
                8888,
                new ServerConfig.DbConfig("localhost", 5432, "java_chat_test", "postgres", ""),
                new ServerConfig.MailConfig("smtp.gmail.com", 587, true, true, "", ""),
                new ServerConfig.LlmConfig("https://api.example.com/v1/chat/completions", "", "default"),
                Base64.getEncoder().encodeToString(key));
        Clock clock = Clock.system(UserInputValidator.ZONE);
        UserDAO userDao = new UserDAO();
        authService = new AuthService(db, userDao, (to, n, p) -> {}, id -> false, clock);
        groupService = new GroupService(
                db, new GroupDAO(), userDao, new FriendDAO(),
                new GroupCryptoService(cfg), new SessionManager(), new Gson(), clock);
    }

    @AfterEach
    void cleanup() throws SQLException {
        if (db == null) {
            return;
        }
        try (Connection conn = db.getConnection()) {
            try (PreparedStatement ps1 = conn.prepareStatement(
                    "DELETE FROM chat_groups WHERE created_by IN (SELECT id FROM users WHERE username LIKE 'm5t\\_%')");
                 PreparedStatement ps2 = conn.prepareStatement(
                    "DELETE FROM users WHERE username LIKE 'm5t\\_%'")) {
                ps1.executeUpdate();
                ps2.executeUpdate();
            }
        }
    }

    @Test
    void encryptedGroupAdminRulesAndLeaveSuccession() throws SQLException {
        UserDTO alice = authService.register(new RegisterRequestDTO(
                "m5t_alice", "Alice", null, null, null, "m5t_alice@example.test", "User@123"));
        UserDTO bob = authService.register(new RegisterRequestDTO(
                "m5t_bob", "Bob", null, null, null, "m5t_bob@example.test", "User@123"));
        UserDTO charlie = authService.register(new RegisterRequestDTO(
                "m5t_charlie", "Charlie", null, null, null, "m5t_charlie@example.test", "User@123"));

        GroupService.GroupDetailResult created = groupService.createGroup(
                alice.id(), new GroupCreateRequestDTO("Nhóm Mật", true, List.of("m5t_bob")));
        long groupId = created.group().id();
        assertTrue(created.group().encrypted());

        // Gửi tin nhắn mã hóa: DB lưu ciphertext + iv 16 ký tự, đọc lịch sử giải mã ra plaintext
        String plain = "Bí mật nhóm 123!";
        GroupMessageDTO sent = groupService.sendMessage(
                alice.id(), new GroupSendMessageRequestDTO(groupId, plain));
        assertEquals(plain, sent.content());

        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT content, iv FROM group_messages WHERE id = ?")) {
            ps.setLong(1, sent.id());
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertNotEquals(plain, rs.getString("content"));
                assertEquals(16, rs.getString("iv").length());
            }
        }
        assertEquals(plain, groupService.getHistory(bob.id(), new GroupRefDTO(groupId, 50, null)).get(0).content());

        // Thành viên thường được đổi tên & thêm thành viên, nhưng KHÔNG được gán Admin hay xóa người khác
        groupService.renameGroup(bob.id(), groupId, "Nhóm Mới");
        groupService.addMember(bob.id(), groupId, "m5t_charlie");
        assertThrows(ServiceException.class, () -> groupService.assignAdmin(bob.id(), groupId, charlie.id()));
        assertThrows(ServiceException.class, () -> groupService.removeMember(bob.id(), groupId, charlie.id()));

        // Alice (Admin cuối) rời nhóm -> Bob tự động được kế nhiệm Admin
        GroupService.LeaveResult leave = groupService.leaveGroup(alice.id(), groupId);
        assertEquals(bob.id(), leave.promotedAdminUserId());

        // Bob lúc này là Admin nên có quyền xóa Charlie; tin nhắn cũ vẫn giữ nguyên
        groupService.removeMember(bob.id(), groupId, charlie.id());
        assertEquals(1, groupService.getHistory(bob.id(), new GroupRefDTO(groupId, 50, null)).size());

        // Người ngoài nhóm (Charlie sau khi bị xóa) bị từ chối mọi thao tác nhóm
        assertThrows(ServiceException.class,
                () -> groupService.sendMessage(charlie.id(), new GroupSendMessageRequestDTO(groupId, "Hack")));
        assertThrows(ServiceException.class,
                () -> groupService.getHistory(charlie.id(), new GroupRefDTO(groupId, 50, null)));
        assertThrows(ServiceException.class,
                () -> groupService.renameGroup(charlie.id(), groupId, "Hack Name"));
        assertThrows(ServiceException.class,
                () -> groupService.addMember(charlie.id(), groupId, "m5t_alice"));
        assertThrows(ServiceException.class,
                () -> groupService.leaveGroup(charlie.id(), groupId));
    }

    @Test
    void rejectsNonActiveAssignAdminAndSkipsDeletedOnSuccession() throws SQLException {
        UserDTO alice = authService.register(new RegisterRequestDTO(
                "m5t_a2", "Alice 2", null, null, null, "m5t_a2@example.test", "User@123"));
        UserDTO bob = authService.register(new RegisterRequestDTO(
                "m5t_b2", "Bob 2", null, null, null, "m5t_b2@example.test", "User@123"));
        UserDTO charlie = authService.register(new RegisterRequestDTO(
                "m5t_c2", "Charlie 2", null, null, null, "m5t_c2@example.test", "User@123"));

        GroupService.GroupDetailResult created = groupService.createGroup(
                alice.id(), new GroupCreateRequestDTO("Nhóm Kế Nhiệm", false, List.of("m5t_b2", "m5t_c2")));
        long groupId = created.group().id();

        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE users SET status = 'DELETED' WHERE id = ?")) {
            ps.setLong(1, bob.id());
            ps.executeUpdate();
        }

        // Không thể gán Admin cho tài khoản đã bị xóa/khóa
        assertThrows(ServiceException.class, () -> groupService.assignAdmin(alice.id(), groupId, bob.id()));

        // Alice (Admin cuối) rời nhóm -> phải bỏ qua Bob (DELETED) và chọn Charlie (ACTIVE)
        GroupService.LeaveResult leave = groupService.leaveGroup(alice.id(), groupId);
        assertEquals(charlie.id(), leave.promotedAdminUserId());
    }
}
