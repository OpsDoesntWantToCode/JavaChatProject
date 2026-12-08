package admin.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import shared.ClientConfig;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.AccountLockedPushDTO;

class AdminSocketClientTest {
    private FakeAdminServer server;
    private AdminSocketClient client;

    private final AtomicInteger locked = new AtomicInteger();
    private final AtomicInteger lost = new AtomicInteger();
    private final AtomicReference<AccountLockedPushDTO> lockedDto = new AtomicReference<>();
    private final CountDownLatch lostLatch = new CountDownLatch(1);

    @AfterEach
    void tearDown() throws Exception {
        if (client != null) {
            client.close();
        }
        if (server != null) {
            server.close();
        }
    }

    private AdminSocketClient connect(int port, Duration timeout) {
        AdminSocketClient c = new AdminSocketClient(new ClientConfig("127.0.0.1", port, 1000), timeout);
        c.setListener(new AdminConnectionListener() {
            @Override
            public void onAccountLocked(AccountLockedPushDTO dto) {
                lockedDto.set(dto);
                locked.incrementAndGet();
            }

            @Override
            public void onConnectionLost(String message) {
                lost.incrementAndGet();
                lostLatch.countDown();
            }
        });
        client = c;
        return c;
    }

    private void start(java.util.function.Function<SocketRequest, List<String>> script, Duration timeout)
            throws Exception {
        server = new FakeAdminServer(script);
        connect(server.port(), timeout);
    }

    private static List<String> echo(SocketRequest req) {
        return List.of(FakeAdminServer.ok(req.action().name(), "{}"));
    }

    private static AdminClientException failure(CompletableFuture<?> f) throws InterruptedException {
        ExecutionException ex = assertThrows(ExecutionException.class, () -> f.get(5, TimeUnit.SECONDS));
        return (AdminClientException) ex.getCause();
    }

    @Test
    void sameSessionIdAndReconnectAfterDisconnect() throws Exception {
        start(AdminSocketClientTest::echo, Duration.ofSeconds(5));
        client.send(SocketAction.AUTH_LOGIN, null).get(5, TimeUnit.SECONDS);
        client.send(SocketAction.ADMIN_GROUP_LIST, null).get(5, TimeUnit.SECONDS);
        client.disconnect();
        assertFalse(client.isConnected());
        client.send(SocketAction.AUTH_LOGIN, null).get(5, TimeUnit.SECONDS);

        assertEquals(3, server.requests.size());
        for (SocketRequest r : server.requests) {
            assertEquals(client.sessionId(), r.sessionId());
        }
        UUID.fromString(client.sessionId());
        assertEquals(2, server.accepts.get());
    }

    @Test
    void pushDoesNotBreakFifo() throws Exception {
        start(req -> req.action() == SocketAction.ADMIN_GROUP_LIST
                ? List.of(FakeAdminServer.ok("PUSH_FRIEND_STATUS", "{}"), FakeAdminServer.ok("ADMIN_GROUP_LIST", "{}"))
                : echo(req), Duration.ofSeconds(5));
        client.send(SocketAction.AUTH_LOGIN, null).get(5, TimeUnit.SECONDS);
        CompletableFuture<SocketResponse> a = client.send(SocketAction.ADMIN_GROUP_LIST, null);
        CompletableFuture<SocketResponse> b = client.send(SocketAction.ADMIN_FRIEND_STATS, null);
        assertEquals(SocketAction.ADMIN_GROUP_LIST, a.get(5, TimeUnit.SECONDS).action());
        assertEquals(SocketAction.ADMIN_FRIEND_STATS, b.get(5, TimeUnit.SECONDS).action());
        assertEquals(0, locked.get());
        assertEquals(0, lost.get());
    }

    @Test
    void accountLockedPushThenCloseReportsOnlyLocked() throws Exception {
        start(req -> req.action() == SocketAction.ADMIN_GROUP_LIST
                ? List.of(FakeAdminServer.ok("PUSH_ACCOUNT_LOCKED",
                        "{\"status\":\"LOCKED\",\"message\":\"Bị khóa rồi.\"}"), FakeAdminServer.CLOSE)
                : echo(req), Duration.ofSeconds(5));
        client.send(SocketAction.AUTH_LOGIN, null).get(5, TimeUnit.SECONDS);
        AdminClientException ex = failure(client.send(SocketAction.ADMIN_GROUP_LIST, null));
        assertTrue(ex.networkError());
        assertEquals(1, locked.get());
        assertEquals("Bị khóa rồi.", lockedDto.get().message());
        assertEquals(0, lost.get());
    }

    @Test
    void serverCloseWithPendingRequest() throws Exception {
        start(req -> req.action() == SocketAction.ADMIN_GROUP_LIST ? List.of(FakeAdminServer.CLOSE) : echo(req),
                Duration.ofSeconds(5));
        client.send(SocketAction.AUTH_LOGIN, null).get(5, TimeUnit.SECONDS);
        AdminClientException ex = failure(client.send(SocketAction.ADMIN_GROUP_LIST, null));
        assertEquals("Mất kết nối tới máy chủ.", ex.getMessage());
        assertTrue(lostLatch.await(5, TimeUnit.SECONDS));
        assertEquals(1, lost.get());
    }

    @Test
    void timeoutClosesSocket() throws Exception {
        start(req -> req.action() == SocketAction.ADMIN_GROUP_LIST ? List.of() : echo(req), Duration.ofMillis(300));
        client.send(SocketAction.AUTH_LOGIN, null).get(5, TimeUnit.SECONDS);
        AdminClientException ex = failure(client.send(SocketAction.ADMIN_GROUP_LIST, null));
        assertEquals("Hết thời gian chờ phản hồi từ máy chủ.", ex.getMessage());
        assertTrue(lostLatch.await(5, TimeUnit.SECONDS));
        assertEquals(1, lost.get());
        assertFalse(client.isConnected());
    }

    @Test
    void connectFailure() throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0)) {
            port = s.getLocalPort();
        }
        connect(port, Duration.ofSeconds(5));
        AdminClientException ex = failure(client.send(SocketAction.AUTH_LOGIN, null));
        assertEquals("Không thể kết nối tới máy chủ (127.0.0.1:" + port + ").", ex.getMessage());
        assertTrue(ex.networkError());
        assertEquals(0, lost.get());
        assertEquals(0, locked.get());
    }

    @Test
    void nonLoginActionWhenDisconnectedDoesNotConnect() throws Exception {
        start(AdminSocketClientTest::echo, Duration.ofSeconds(5));
        AdminClientException ex = failure(client.send(SocketAction.ADMIN_USER_LIST, null));
        assertEquals("Mất kết nối tới máy chủ.", ex.getMessage());
        assertEquals(0, server.accepts.get());
    }

    @Test
    void disconnectFailsPendingWithoutListener() throws Exception {
        start(req -> req.action() == SocketAction.ADMIN_GROUP_LIST ? List.of() : echo(req), Duration.ofSeconds(5));
        client.send(SocketAction.AUTH_LOGIN, null).get(5, TimeUnit.SECONDS);
        CompletableFuture<SocketResponse> pending = client.send(SocketAction.ADMIN_GROUP_LIST, null);
        assertTrue(server.awaitRequests(2));
        client.disconnect();
        client.disconnect();
        assertNotNull(failure(pending));
        assertFalse(lostLatch.await(300, TimeUnit.MILLISECONDS));
        assertEquals(0, lost.get());
    }

    @Test
    void invalidJsonLine() throws Exception {
        start(req -> req.action() == SocketAction.ADMIN_GROUP_LIST ? List.of("không phải json") : echo(req),
                Duration.ofSeconds(5));
        client.send(SocketAction.AUTH_LOGIN, null).get(5, TimeUnit.SECONDS);
        assertTrue(failure(client.send(SocketAction.ADMIN_GROUP_LIST, null)).networkError());
        assertTrue(lostLatch.await(5, TimeUnit.SECONDS));
        assertEquals(1, lost.get());
    }

    @Test
    void mismatchedActionIsProtocolError() throws Exception {
        start(req -> req.action() == SocketAction.ADMIN_GROUP_LIST
                ? List.of(FakeAdminServer.ok("ADMIN_FRIEND_STATS", "{}")) : echo(req), Duration.ofSeconds(5));
        client.send(SocketAction.AUTH_LOGIN, null).get(5, TimeUnit.SECONDS);
        AdminClientException ex = failure(client.send(SocketAction.ADMIN_GROUP_LIST, null));
        assertEquals("Phản hồi từ máy chủ không hợp lệ.", ex.getMessage());
        assertTrue(lostLatch.await(5, TimeUnit.SECONDS));
        assertFalse(client.isConnected());
    }

    @Test
    void sendAfterCloseFailsWithoutConnecting() throws Exception {
        start(AdminSocketClientTest::echo, Duration.ofSeconds(5));
        client.close();
        assertTrue(failure(client.send(SocketAction.AUTH_LOGIN, null)).networkError());
        assertEquals(0, server.accepts.get());
    }
}
