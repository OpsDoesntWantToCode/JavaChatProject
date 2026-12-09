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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import shared.ClientConfig;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.AccountLockedPushDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendStatusPushDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.GroupUpdatedPushDTO;
import shared.dto.LoginRequestDTO;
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
        List<String> seenSessionIds = new CopyOnWriteArrayList<>();
        CountDownLatch reconnectedLatch = new CountDownLatch(1);
        CountDownLatch releaseSecondConn = new CountDownLatch(1);
        AtomicReference<Throwable> serverError = new AtomicReference<>();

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
                        releaseSecondConn.await(5, TimeUnit.SECONDS);
                    }
                } catch (Throwable ex) {
                    serverError.compareAndSet(null, ex);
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
            } finally {
                releaseSecondConn.countDown();
            }
            serverThread.join(2000);
            if (serverError.get() != null) {
                throw new AssertionError("Server thread gặp lỗi", serverError.get());
            }
        }
    }

    @Test
    void accountLockedPushDisablesReconnect() throws Exception {
        CountDownLatch lockedLatch = new CountDownLatch(1);
        CountDownLatch disconnectedLatch = new CountDownLatch(1);
        AtomicInteger acceptCount = new AtomicInteger();
        AtomicReference<Throwable> serverError = new AtomicReference<>();
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread serverThread = Thread.ofVirtual().start(() -> {
                try (Socket s = server.accept();
                     BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                     BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
                    acceptCount.incrementAndGet();
                    in.readLine();
                    UserDTO user = new UserDTO(1L, "minh.dev", "Minh", null, null, "MALE", "m@test.vn", "ACTIVE", "USER", true, null, null);
                    out.write(GSON.toJson(SocketResponse.success(SocketAction.AUTH_LOGIN, GSON.toJsonTree(Map.of("user", user)))) + "\n");
                    out.write(GSON.toJson(SocketResponse.success(SocketAction.PUSH_ACCOUNT_LOCKED,
                            GSON.toJsonTree(new AccountLockedPushDTO("LOCKED", "Tài khoản đã bị khóa.")))) + "\n");
                    out.flush();
                } catch (Throwable ex) {
                    serverError.compareAndSet(null, ex);
                }
            });

            try (UserSocketClient client = new UserSocketClient(new ClientConfig("127.0.0.1", port, 3000))) {
                client.setPushListener(new UserPushListener() {
                    @Override
                    public void onAccountLocked(AccountLockedPushDTO locked) {
                        lockedLatch.countDown();
                    }

                    @Override
                    public void onConnectionStateChanged(ConnectionState state, String reason) {
                        if (state == ConnectionState.DISCONNECTED) {
                            disconnectedLatch.countDown();
                        }
                    }
                });
                client.authenticate("minh.dev", "User@123").get(5, TimeUnit.SECONDS);
                assertTrue(lockedLatch.await(3, TimeUnit.SECONDS));
                assertTrue(disconnectedLatch.await(3, TimeUnit.SECONDS));
                assertEquals(UserPushListener.ConnectionState.DISCONNECTED, client.connectionState());
                assertEquals(1, acceptCount.get());
            }
            serverThread.join(2000);
            if (serverError.get() != null) {
                throw new AssertionError("Server thread gặp lỗi", serverError.get());
            }
        }
    }

    @Test
    void handlesAllPushEventsMalformedFramesAndPasswordLogoutSessionRotation() throws Exception {
        List<String> passwordsSeen = new CopyOnWriteArrayList<>();
        List<String> sessionIdsSeen = new CopyOnWriteArrayList<>();
        CountDownLatch pushesLatch = new CountDownLatch(4);
        CountDownLatch reconnectedLatch = new CountDownLatch(1);
        CountDownLatch holdSecond = new CountDownLatch(1);
        AtomicReference<Throwable> serverError = new AtomicReference<>();

        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread serverThread = Thread.ofVirtual().start(() -> {
                try {
                    UserDTO user = new UserDTO(1L, "minh.dev", "Minh", null, null, "MALE", "m@test.vn", "ACTIVE", "USER", true, null, null);
                    // Kết nối 1: login -> nhận malformed JSON + action:null + 4 PUSH_* -> RPC trả OK -> ngắt đột ngột
                    try (Socket s1 = server.accept();
                         BufferedReader in1 = new BufferedReader(new InputStreamReader(s1.getInputStream(), StandardCharsets.UTF_8));
                         BufferedWriter out1 = new BufferedWriter(new OutputStreamWriter(s1.getOutputStream(), StandardCharsets.UTF_8))) {
                        SocketRequest r1 = GSON.fromJson(in1.readLine(), SocketRequest.class);
                        LoginRequestDTO lr1 = GSON.fromJson(r1.payload(), LoginRequestDTO.class);
                        passwordsSeen.add(lr1.password());
                        sessionIdsSeen.add(r1.sessionId());
                        out1.write(GSON.toJson(SocketResponse.success(SocketAction.AUTH_LOGIN, GSON.toJsonTree(Map.of("user", user)))) + "\n");
                        out1.write("{malformed-json\n");
                        out1.flush();

                        // Chờ RPC request -> bơm {malformed-json + 4 PUSH_* rồi mới trả RPC
                        SocketRequest rpcReq = GSON.fromJson(in1.readLine(), SocketRequest.class);
                        out1.write("{malformed-json-mid-rpc\n");
                        out1.write(GSON.toJson(SocketResponse.success(SocketAction.PUSH_GROUP_MSG_NEW,
                                GSON.toJsonTree(Map.of("message", new GroupMessageDTO(11L, 7L, 2L, "lan", "Lan", "Hi group", false, "2026-12-03T10:00:00+07:00"))))) + "\n");
                        out1.write(GSON.toJson(SocketResponse.success(SocketAction.PUSH_FRIEND_REQUEST,
                                GSON.toJsonTree(Map.of("request", new FriendRequestDTO(5L, 2L, "lan", "Lan", "PENDING", "2026-12-03T10:00:00+07:00"))))) + "\n");
                        out1.write(GSON.toJson(SocketResponse.success(SocketAction.PUSH_FRIEND_STATUS,
                                GSON.toJsonTree(new FriendStatusPushDTO(2L, "lan", true, null)))) + "\n");
                        out1.write(GSON.toJson(SocketResponse.success(SocketAction.PUSH_GROUP_UPDATED,
                                GSON.toJsonTree(new GroupUpdatedPushDTO("RENAMED", new GroupDTO(7L, "Team", 1L, "minh.dev", false, 2, "2026-12-03T10:00:00+07:00"), null, "Đổi tên")))) + "\n");
                        out1.write(GSON.toJson(SocketResponse.success(rpcReq.action(), GSON.toJsonTree(Map.of("user", user)))) + "\n");
                        out1.flush();

                        // Kiểm tra gói action=null từ server khớp FIFO với RPC tiếp theo trước khi đóng s1
                        in1.readLine();
                        out1.write("{\"action\":null,\"status\":\"ERROR\",\"error\":\"Định dạng JSON không hợp lệ.\",\"payload\":null}\n");
                        out1.flush();
                    }
                    // Kết nối 2: reconnect tự động phải dùng mật khẩu mới ("NewPass#9") và giữ nguyên sessionId
                    try (Socket s2 = server.accept();
                         BufferedReader in2 = new BufferedReader(new InputStreamReader(s2.getInputStream(), StandardCharsets.UTF_8));
                         BufferedWriter out2 = new BufferedWriter(new OutputStreamWriter(s2.getOutputStream(), StandardCharsets.UTF_8))) {
                        SocketRequest r2 = GSON.fromJson(in2.readLine(), SocketRequest.class);
                        LoginRequestDTO lr2 = GSON.fromJson(r2.payload(), LoginRequestDTO.class);
                        passwordsSeen.add(lr2.password());
                        sessionIdsSeen.add(r2.sessionId());
                        out2.write(GSON.toJson(SocketResponse.success(SocketAction.AUTH_LOGIN, GSON.toJsonTree(Map.of("user", user)))) + "\n");
                        out2.flush();
                        SocketRequest logoutReq = GSON.fromJson(in2.readLine(), SocketRequest.class);
                        assertEquals(SocketAction.AUTH_LOGOUT, logoutReq.action());
                        out2.write(GSON.toJson(SocketResponse.success(SocketAction.AUTH_LOGOUT, null)) + "\n");
                        out2.flush();
                        holdSecond.await(5, TimeUnit.SECONDS);
                    }
                    // Kết nối 3: đăng nhập sau logout phải tạo sessionId mới
                    try (Socket s3 = server.accept();
                         BufferedReader in3 = new BufferedReader(new InputStreamReader(s3.getInputStream(), StandardCharsets.UTF_8));
                         BufferedWriter out3 = new BufferedWriter(new OutputStreamWriter(s3.getOutputStream(), StandardCharsets.UTF_8))) {
                        SocketRequest r3 = GSON.fromJson(in3.readLine(), SocketRequest.class);
                        sessionIdsSeen.add(r3.sessionId());
                        out3.write(GSON.toJson(SocketResponse.success(SocketAction.AUTH_LOGIN, GSON.toJsonTree(Map.of("user", user)))) + "\n");
                        out3.flush();
                    }
                } catch (Throwable ex) {
                    serverError.compareAndSet(null, ex);
                }
            });

            try (UserSocketClient client = new UserSocketClient(new ClientConfig("127.0.0.1", port, 3000))) {
                client.setPushListener(new UserPushListener() {
                    @Override public void onGroupMessageNew(GroupMessageDTO msg) { pushesLatch.countDown(); }
                    @Override public void onFriendRequest(FriendRequestDTO req) { pushesLatch.countDown(); }
                    @Override public void onFriendStatus(FriendStatusPushDTO st) { pushesLatch.countDown(); }
                    @Override public void onGroupUpdated(GroupUpdatedPushDTO up) { pushesLatch.countDown(); }
                    @Override public void onReconnected(UserDTO u) { reconnectedLatch.countDown(); }
                });
                client.authenticate("minh.dev", "OldPass#1").get(5, TimeUnit.SECONDS);
                client.updateActivePassword("NewPass#9");
                assertTrue(client.sendAsync(SocketAction.USER_GET_PROFILE, null).get(5, TimeUnit.SECONDS).isSuccess());
                assertTrue(pushesLatch.await(3, TimeUnit.SECONDS));
                SocketResponse nullActionResp = client.sendAsync(SocketAction.USER_GET_PROFILE, null).get(5, TimeUnit.SECONDS);
                assertFalse(nullActionResp.isSuccess());
                assertEquals("Định dạng JSON không hợp lệ.", nullActionResp.error());
                assertTrue(reconnectedLatch.await(6, TimeUnit.SECONDS));

                client.logout().get(5, TimeUnit.SECONDS);
                holdSecond.countDown();
                client.authenticate("minh.dev", "NewPass#9").get(5, TimeUnit.SECONDS);
                assertEquals(List.of("OldPass#1", "NewPass#9"), passwordsSeen);
                assertEquals(sessionIdsSeen.get(0), sessionIdsSeen.get(1));
                assertFalse(sessionIdsSeen.get(1).equals(sessionIdsSeen.get(2)), "logout phải xoay sessionId mới");
            } finally {
                holdSecond.countDown();
            }
            serverThread.join(2000);
            if (serverError.get() != null) {
                throw new AssertionError("Server thread gặp lỗi", serverError.get());
            }
        }
    }
}
