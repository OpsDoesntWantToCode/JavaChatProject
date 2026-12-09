package server.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import server.admin.service.SessionManagerRevoker;
import server.dispatcher.Dispatcher;
import shared.SocketAction;
import shared.SocketResponse;
import shared.dto.AccountLockedPushDTO;

/**
 * Kiểm thử tách slot User/Admin, thay thế phiên trùng, ngắt kết nối cưỡng bức và thứ tự sự kiện online/offline.
 */
class SessionManagerTest {
    private static final Gson GSON = new Gson();

    @Test
    void separatesAdminAndUserSlotsAndRevokesBothOnForceDisconnect() throws Exception {
        SessionManager sessions = new SessionManager();
        Dispatcher dispatcher = new Dispatcher(GSON);
        List<String> events = new CopyOnWriteArrayList<>();
        CountDownLatch offlineLatch = new CountDownLatch(1);
        sessions.setOnUserOnline(id -> events.add("online:" + id));
        sessions.setOnUserOffline(id -> {
            events.add("offline:" + id);
            offlineLatch.countDown();
        });

        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            try (Socket userClient = new Socket("127.0.0.1", port);
                 Socket userServerSock = server.accept();
                 Socket adminClient = new Socket("127.0.0.1", port);
                 Socket adminServerSock = server.accept()) {
                userClient.setSoTimeout(3000);
                adminClient.setSoTimeout(3000);
                BufferedReader userIn = new BufferedReader(new InputStreamReader(userClient.getInputStream(), StandardCharsets.UTF_8));
                BufferedReader adminIn = new BufferedReader(new InputStreamReader(adminClient.getInputStream(), StandardCharsets.UTF_8));

                ClientHandler userH = new ClientHandler(userServerSock, sessions, dispatcher);
                ClientHandler adminH = new ClientHandler(adminServerSock, sessions, dispatcher);
                Thread t1 = Thread.ofVirtual().start(userH);
                Thread t2 = Thread.ofVirtual().start(adminH);
                try {
                    // Admin login trước -> không tính online chat & không kích hoạt onUserOnline
                    sessions.register(10L, true, adminH);
                    assertFalse(sessions.isOnline(10L));
                    assertEquals(0, sessions.onlineCount());
                    assertTrue(events.isEmpty());

                    // User login cùng userId -> vẫn giữ Admin slot, bật online chat
                    sessions.register(10L, false, userH);
                    assertTrue(sessions.isOnline(10L));
                    assertEquals(1, sessions.onlineCount());
                    assertEquals(List.of("online:10"), events);

                    // sendToUser chỉ gửi tới userH
                    assertTrue(sessions.sendToUser(10L, SocketResponse.success(SocketAction.PUSH_DM_NEW, null)));
                    SocketResponse dmPush = GSON.fromJson(userIn.readLine(), SocketResponse.class);
                    assertEquals(SocketAction.PUSH_DM_NEW, dmPush.action());

                    // SessionManagerRevoker gửi PUSH_ACCOUNT_LOCKED & đóng cả User lẫn Admin slot
                    SessionManagerRevoker revoker = new SessionManagerRevoker(sessions, GSON);
                    assertTrue(revoker.revoke(10L, "PASSWORD_RESET"));
                    assertFalse(sessions.isOnline(10L));
                    assertTrue(offlineLatch.await(2, TimeUnit.SECONDS));

                    SocketResponse userLocked = GSON.fromJson(userIn.readLine(), SocketResponse.class);
                    SocketResponse adminLocked = GSON.fromJson(adminIn.readLine(), SocketResponse.class);
                    assertEquals(SocketAction.PUSH_ACCOUNT_LOCKED, userLocked.action());
                    assertEquals(SocketAction.PUSH_ACCOUNT_LOCKED, adminLocked.action());
                    AccountLockedPushDTO dto = GSON.fromJson(userLocked.payload(), AccountLockedPushDTO.class);
                    assertEquals("PASSWORD_RESET", dto.status());
                    assertNotNull(dto.message());
                } finally {
                    userH.close();
                    adminH.close();
                    t1.join(1000);
                    t2.join(1000);
                }
            }
        }
    }

    @Test
    void duplicateLoginClosesOldHandlerAndLogoutTriggersOfflineOnce() throws Exception {
        SessionManager sessions = new SessionManager();
        Dispatcher dispatcher = new Dispatcher(GSON);
        List<String> events = new CopyOnWriteArrayList<>();
        sessions.setOnUserOnline(id -> events.add("online:" + id));
        sessions.setOnUserOffline(id -> events.add("offline:" + id));

        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            try (Socket c1 = new Socket("127.0.0.1", port);
                 Socket s1 = server.accept();
                 Socket c2 = new Socket("127.0.0.1", port);
                 Socket s2 = server.accept()) {
                ClientHandler h1 = new ClientHandler(s1, sessions, dispatcher);
                ClientHandler h2 = new ClientHandler(s2, sessions, dispatcher);

                sessions.register(20L, false, h1);
                sessions.register(20L, false, h2);
                assertTrue(s1.isClosed(), "Kết nối cũ phải bị đóng khi đăng nhập trùng");
                assertTrue(sessions.isOnline(20L));

                // h1 thoát sau khi đã bị h2 thay thế -> KHÔNG được phát offline hay gỡ h2
                sessions.unregister(20L, false, h1);
                assertTrue(sessions.isOnline(20L));
                assertEquals(List.of("online:20"), events);

                // h2 logout -> phát offline đúng 1 lần
                sessions.unregister(20L, false, h2);
                assertFalse(sessions.isOnline(20L));
                assertEquals(List.of("online:20", "offline:20"), events);
            }
        }
    }
}
