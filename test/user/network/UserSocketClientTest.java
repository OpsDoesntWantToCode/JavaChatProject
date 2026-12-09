package user.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import shared.ClientConfig;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.AccountLockedPushDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.UserDTO;

class UserSocketClientTest {
    private static final Gson GSON = new Gson();

    @Test
    void interleavesPushWithoutBreakingFifoRpc() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread serverThread = Thread.ofVirtual().start(() -> {
                try (Socket s = server.accept();
                     BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                     BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
                    String line = in.readLine();
                    SocketRequest req = GSON.fromJson(line, SocketRequest.class);
                    assertEquals(SocketAction.USER_GET_PROFILE, req.action());

                    DirectMessageDTO dm = new DirectMessageDTO(1L, 2L, "lan", "Lan", 1L, "Xin chào", false, "2026-12-03T10:00:00+07:00");
                    SocketResponse push = SocketResponse.success(SocketAction.PUSH_DM_NEW, GSON.toJsonTree(Map.of("message", dm)));
                    out.write(GSON.toJson(push) + "\n");

                    UserDTO user = new UserDTO(1L, "minh.dev", "Minh", null, null, "MALE", "m@test.vn", "ACTIVE", "USER", true, null, null);
                    SocketResponse rpc = SocketResponse.success(SocketAction.USER_GET_PROFILE, GSON.toJsonTree(Map.of("user", user)));
                    out.write(GSON.toJson(rpc) + "\n");
                    out.flush();
                } catch (Exception ignored) {
                }
            });

            CountDownLatch pushLatch = new CountDownLatch(1);
            AtomicReference<DirectMessageDTO> receivedDm = new AtomicReference<>();
            try (UserSocketClient client = new UserSocketClient(new ClientConfig("127.0.0.1", port, 3000))) {
                client.setPushListener(new UserPushListener() {
                    @Override
                    public void onDmNew(DirectMessageDTO message) {
                        receivedDm.set(message);
                        pushLatch.countDown();
                    }
                });
                SocketResponse resp = client.sendAsync(SocketAction.USER_GET_PROFILE, null).get(5, TimeUnit.SECONDS);
                assertTrue(resp.isSuccess());
                assertTrue(pushLatch.await(3, TimeUnit.SECONDS));
                assertNotNull(receivedDm.get());
                assertEquals("Xin chào", receivedDm.get().content());
            }
            serverThread.join(2000);
        }
    }

    @Test
    void reconnectKeepsSameSessionIdAndReAuthenticates() throws Exception {
        List<String> seenSessionIds = new ArrayList<>();
        CountDownLatch reconnectedLatch = new CountDownLatch(1);

        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread serverThread = Thread.ofVirtual().start(() -> {
                try {
                    // Kết nối 1: Login rồi ngắt socket đột ngột
                    try (Socket s1 = server.accept();
                         BufferedReader in1 = new BufferedReader(new InputStreamReader(s1.getInputStream(), StandardCharsets.UTF_8));
                         BufferedWriter out1 = new BufferedWriter(new OutputStreamWriter(s1.getOutputStream(), StandardCharsets.UTF_8))) {
                        SocketRequest r1 = GSON.fromJson(in1.readLine(), SocketRequest.class);
                        seenSessionIds.add(r1.sessionId());
                        UserDTO user = new UserDTO(1L, "minh.dev", "Minh", null, null, "MALE", "m@test.vn", "ACTIVE", "USER", true, null, null);
                        out1.write(GSON.toJson(SocketResponse.success(SocketAction.AUTH_LOGIN, GSON.toJsonTree(Map.of("user", user)))) + "\n");
                        out1.flush();
                    }
                    // Kết nối 2: Nhận lại AUTH_LOGIN với cùng sessionId
                    try (Socket s2 = server.accept();
                         BufferedReader in2 = new BufferedReader(new InputStreamReader(s2.getInputStream(), StandardCharsets.UTF_8));
                         BufferedWriter out2 = new BufferedWriter(new OutputStreamWriter(s2.getOutputStream(), StandardCharsets.UTF_8))) {
                        SocketRequest r2 = GSON.fromJson(in2.readLine(), SocketRequest.class);
                        seenSessionIds.add(r2.sessionId());
                        UserDTO user = new UserDTO(1L, "minh.dev", "Minh", null, null, "MALE", "m@test.vn", "ACTIVE", "USER", true, null, null);
                        out2.write(GSON.toJson(SocketResponse.success(SocketAction.AUTH_LOGIN, GSON.toJsonTree(Map.of("user", user)))) + "\n");
                        out2.flush();
                        Thread.sleep(300);
                    }
                } catch (Exception ignored) {
                }
            });

            try (UserSocketClient client = new UserSocketClient(new ClientConfig("127.0.0.1", port, 3000))) {
                client.setPushListener(new UserPushListener() {
                    @Override
                    public void onReconnected(UserDTO refreshedUser) {
                        reconnectedLatch.countDown();
                    }
                });
                UserDTO u = client.authenticate("minh.dev", "User@123").get(5, TimeUnit.SECONDS);
                assertEquals("minh.dev", u.username());
                assertTrue(reconnectedLatch.await(6, TimeUnit.SECONDS));
                assertEquals(2, seenSessionIds.size());
                assertEquals(seenSessionIds.get(0), seenSessionIds.get(1));
            }
            serverThread.join(2000);
        }
    }

    @Test
    void accountLockedPushDisablesReconnect() throws Exception {
        CountDownLatch lockedLatch = new CountDownLatch(1);
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread serverThread = Thread.ofVirtual().start(() -> {
                try (Socket s = server.accept();
                     BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                     BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
                    in.readLine();
                    UserDTO user = new UserDTO(1L, "minh.dev", "Minh", null, null, "MALE", "m@test.vn", "ACTIVE", "USER", true, null, null);
                    out.write(GSON.toJson(SocketResponse.success(SocketAction.AUTH_LOGIN, GSON.toJsonTree(Map.of("user", user)))) + "\n");
                    out.write(GSON.toJson(SocketResponse.success(SocketAction.PUSH_ACCOUNT_LOCKED,
                            GSON.toJsonTree(new AccountLockedPushDTO("LOCKED", "Tài khoản đã bị khóa.")))) + "\n");
                    out.flush();
                } catch (Exception ignored) {
                }
            });

            try (UserSocketClient client = new UserSocketClient(new ClientConfig("127.0.0.1", port, 3000))) {
                client.setPushListener(new UserPushListener() {
                    @Override
                    public void onAccountLocked(AccountLockedPushDTO locked) {
                        lockedLatch.countDown();
                    }
                });
                client.authenticate("minh.dev", "User@123").get(5, TimeUnit.SECONDS);
                assertTrue(lockedLatch.await(3, TimeUnit.SECONDS));
                Thread.sleep(200);
                assertFalse(client.connectionState() == UserPushListener.ConnectionState.RECONNECTING);
            }
            serverThread.join(2000);
        }
    }
}
