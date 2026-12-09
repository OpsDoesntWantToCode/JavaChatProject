package server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import server.dao.DirectChatDAO;
import server.dao.FriendDAO;
import server.dao.SpamReportDAO;
import server.dao.UserDAO;
import server.network.SessionManager;
import shared.dto.DirectMessageDTO;
import shared.dto.DmHistoryRequestDTO;
import shared.dto.DmSearchLocalRequestDTO;
import shared.dto.GlobalSearchRequestDTO;
import shared.dto.HideMessagesRequestDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.SendDirectMessageRequestDTO;
import shared.dto.SpamReportRequestDTO;
import shared.dto.UserDTO;

/** Test tích hợp DirectChatService trên java_chat_test; tự bỏ qua nếu không có DB. */
class DirectChatServiceTest {
    private static DbConnectionFactory db;
    private AuthService authService;
    private DirectChatService dmService;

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
        Assumptions.assumeTrue(db != null, "Không kết nối được java_chat_test, bỏ qua DirectChatServiceTest");
    }

    @BeforeEach
    void setUp() throws SQLException {
        cleanup();
        Clock clock = Clock.system(UserInputValidator.ZONE);
        UserDAO userDao = new UserDAO();
        FriendDAO friendDao = new FriendDAO();
        SessionManager sessions = new SessionManager();
        Gson gson = new Gson();
        authService = new AuthService(db, userDao, (to, n, p) -> {}, id -> false, clock);
        dmService = new DirectChatService(
                db, new DirectChatDAO(), friendDao, userDao, new SpamReportDAO(), sessions, gson, clock);
    }

    @AfterEach
    void cleanup() throws SQLException {
        if (db == null) {
            return;
        }
        try (Connection conn = db.getConnection()) {
            try (PreparedStatement ps1 = conn.prepareStatement(
                    "DELETE FROM spam_reports WHERE reporter_id IN (SELECT id FROM users WHERE username LIKE 'm4t\\_%') "
                            + "OR reported_id IN (SELECT id FROM users WHERE username LIKE 'm4t\\_%')");
                 PreparedStatement ps2 = conn.prepareStatement(
                    "DELETE FROM direct_messages WHERE sender_id IN (SELECT id FROM users WHERE username LIKE 'm4t\\_%') "
                            + "OR receiver_id IN (SELECT id FROM users WHERE username LIKE 'm4t\\_%')");
                 PreparedStatement ps3 = conn.prepareStatement(
                    "DELETE FROM users WHERE username LIKE 'm4t\\_%'")) {
                ps1.executeUpdate();
                ps2.executeUpdate();
                ps3.executeUpdate();
            }
        }
    }

    @Test
    void watermarkHideSearchAndSpamReport() {
        UserDTO alice = authService.register(new RegisterRequestDTO(
                "m4t_alice", "Alice", null, null, null, "m4t_alice@example.test", "User@123"));
        UserDTO bob = authService.register(new RegisterRequestDTO(
                "m4t_bob", "Bob", null, null, null, "m4t_bob@example.test", "User@123"));

        // Chưa có tin đến -> không được báo cáo spam
        assertThrows(ServiceException.class,
                () -> dmService.submitSpamReport(alice.id(), new SpamReportRequestDTO(bob.id(), "Spam")));

        DirectMessageDTO m1 = dmService.sendMessage(alice.id(), new SendDirectMessageRequestDTO(bob.id(), "Xin chào 1"));
        DirectMessageDTO m2 = dmService.sendMessage(bob.id(), new SendDirectMessageRequestDTO(alice.id(), "Chào lại 2"));

        // Bob đã nhắn cho Alice -> Alice báo cáo spam được, nhưng báo trùng bị chặn
        dmService.submitSpamReport(alice.id(), new SpamReportRequestDTO(bob.id(), "Quảng cáo rác"));
        assertThrows(ServiceException.class,
                () -> dmService.submitSpamReport(alice.id(), new SpamReportRequestDTO(bob.id(), "Lần 2")));

        // Ẩn lẻ m1 phía Alice; Bob vẫn thấy đủ 2 tin
        assertEquals(1, dmService.hideMessages(alice.id(), new HideMessagesRequestDTO(bob.id(), List.of(m1.id()))));
        assertEquals(1, dmService.getHistory(alice.id(), new DmHistoryRequestDTO(bob.id(), 50, null)).size());
        assertEquals(2, dmService.getHistory(bob.id(), new DmHistoryRequestDTO(alice.id(), 50, null)).size());

        // Xóa toàn bộ phía Alice (watermark); Bob vẫn thấy đủ 2 tin
        dmService.clearAll(alice.id(), bob.id());
        assertTrue(dmService.getHistory(alice.id(), new DmHistoryRequestDTO(bob.id(), 50, null)).isEmpty());
        assertEquals(2, dmService.getHistory(bob.id(), new DmHistoryRequestDTO(alice.id(), 50, null)).size());

        // Tin mới sau watermark hiển thị bình thường cho cả hai
        dmService.sendMessage(bob.id(), new SendDirectMessageRequestDTO(alice.id(), "Tin mới 3"));
        assertEquals(1, dmService.searchLocal(alice.id(), new DmSearchLocalRequestDTO(bob.id(), "mới", 20)).size());
        assertEquals(1, dmService.searchGlobal(alice.id(), new GlobalSearchRequestDTO("mới", 20)).size());
        assertEquals(1, dmService.listConversations(alice.id()).get(0).unreadCount());
        assertEquals(1, dmService.markRead(alice.id(), bob.id()));
        assertEquals(0, dmService.listConversations(alice.id()).get(0).unreadCount());
        assertEquals(m2.id() > 0, true);
    }

    @Test
    void enforcesIdorHideBlockedDmAndConcurrentSendClearWatermark() throws Exception {
        UserDTO alice = authService.register(new RegisterRequestDTO(
                "m4t_a2", "Alice 2", null, null, null, "m4t_a2@example.test", "User@123"));
        UserDTO bob = authService.register(new RegisterRequestDTO(
                "m4t_b2", "Bob 2", null, null, null, "m4t_b2@example.test", "User@123"));
        UserDTO charlie = authService.register(new RegisterRequestDTO(
                "m4t_c2", "Charlie 2", null, null, null, "m4t_c2@example.test", "User@123"));

        DirectMessageDTO ab = dmService.sendMessage(alice.id(), new SendDirectMessageRequestDTO(bob.id(), "Riêng tư"));
        // IDOR: Charlie không thể ẩn tin nhắn của cặp Alice-Bob
        assertThrows(ServiceException.class,
                () -> dmService.hideMessages(charlie.id(), new HideMessagesRequestDTO(bob.id(), List.of(ab.id()))));
        assertEquals(1, dmService.getHistory(alice.id(), new DmHistoryRequestDTO(bob.id(), 50, null)).size());

        // Chặn người dùng -> gửi DM bị từ chối
        FriendService friendService = new FriendService(
                db, new FriendDAO(), new UserDAO(), new SessionManager(), new Gson(), Clock.system(UserInputValidator.ZONE));
        friendService.blockUser(alice.id(), bob.id());
        assertThrows(ServiceException.class,
                () -> dmService.sendMessage(bob.id(), new SendDirectMessageRequestDTO(alice.id(), "Thử gửi")));

        // Cạnh tranh đồng thời DM_SEND và DM_CLEAR_ALL trên cặp Alice-Charlie dưới advisory lock
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var fSend = pool.submit(() -> {
                start.await();
                return dmService.sendMessage(charlie.id(), new SendDirectMessageRequestDTO(alice.id(), "Concurrent msg"));
            });
            var fClear = pool.submit(() -> {
                start.await();
                return dmService.clearAll(alice.id(), charlie.id());
            });
            start.countDown();
            DirectMessageDTO sent = fSend.get();
            long clearWatermark = fClear.get();
            List<DirectMessageDTO> aliceHist = dmService.getHistory(alice.id(), new DmHistoryRequestDTO(charlie.id(), 50, null));
            boolean visibleAfterWatermark = sent.id() > clearWatermark;
            assertEquals(visibleAfterWatermark, aliceHist.stream().anyMatch(m -> m.id() == sent.id()));
            assertEquals(1, dmService.getHistory(charlie.id(), new DmHistoryRequestDTO(alice.id(), 50, null)).size());
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);
        }
    }
}
