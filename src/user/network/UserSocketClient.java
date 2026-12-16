package user.network;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import shared.ClientConfig;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.AccountLockedPushDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendStatusPushDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.GroupUpdatedPushDTO;
import shared.dto.LoginRequestDTO;
import shared.dto.UserDTO;
import user.network.UserPushListener.ConnectionState;

/**
 * Tầng vận chuyển TCP NDJSON thuần Java cho User Client.
 * Quản lý kết nối dài hạn, tách gói PUSH_* khỏi hàng đợi RPC FIFO và tự động reconnect giữ nguyên session_id UUID.
 */
public final class UserSocketClient implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(UserSocketClient.class.getName());
    private static final long DEFAULT_TIMEOUT_MS = 15_000L;
    private static final long LONG_TIMEOUT_MS = 30_000L;
    private static final long[] RECONNECT_DELAYS_MS = {1000L, 2000L, 4000L, 8000L, 10_000L};
    private static final int MAX_RECONNECT_ATTEMPTS = 10;

    private final ClientConfig config;
    private final Gson gson = new Gson();
    private volatile String sessionId = UUID.randomUUID().toString();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "user-socket-timeout");
        t.setDaemon(true);
        return t;
    });

    private final Object socketLock = new Object();
    private final Object writeLock = new Object();
    private final ConcurrentLinkedQueue<PendingRequest> pendingQueue = new ConcurrentLinkedQueue<>();

    private volatile Socket socket;
    private volatile BufferedWriter writer;
    private volatile ConnectionState state = ConnectionState.DISCONNECTED;
    private volatile UserPushListener pushListener;
    private volatile boolean closed = false;
    private volatile boolean reconnectEnabled = false;
    private volatile boolean reauthInProgress = false;
    private final AtomicBoolean reconnecting = new AtomicBoolean(false);
    private final AtomicBoolean manualReconnectRequested = new AtomicBoolean(false);
    private volatile Thread reconnectThread;

    // Thông tin đăng nhập giữ trong RAM suốt phiên để tự AUTH_LOGIN lại khi rớt mạng
    private volatile String activeUsername;
    private volatile char[] activePasswordChars;

    private record PendingRequest(SocketAction action, CompletableFuture<SocketResponse> future) {
    }

    public UserSocketClient(ClientConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    public String sessionId() {
        return sessionId;
    }

    public ConnectionState connectionState() {
        return state;
    }

    public Gson gson() {
        return gson;
    }

    public void setPushListener(UserPushListener listener) {
        this.pushListener = listener;
    }

    public CompletableFuture<UserDTO> authenticate(String username, String password) {
        this.activeUsername = username;
        setActivePassword(password);
        this.reconnectEnabled = true;
        LoginRequestDTO dto = new LoginRequestDTO(username, password, "USER");
        return sendAsync(SocketAction.AUTH_LOGIN, dto).handle((resp, ex) -> {
            if (ex != null) {
                clearCredentials();
                this.reconnectEnabled = false;
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                if (cause instanceof UserSocketException use) {
                    throw use;
                }
                throw new UserSocketException(cause.getMessage(), true, cause);
            }
            if (!resp.isSuccess()) {
                clearCredentials();
                this.reconnectEnabled = false;
                throw new UserSocketException(
                        resp.error() != null ? resp.error() : "Đăng nhập thất bại.", false);
            }
            return extractObject(resp.payload(), "user", UserDTO.class);
        });
    }

    public void updateActivePassword(String newPassword) {
        if (this.activeUsername != null && newPassword != null && !newPassword.isEmpty()) {
            setActivePassword(newPassword);
        }
    }

    public CompletableFuture<Void> logout() {
        clearCredentials();
        this.reconnectEnabled = false;
        interruptReconnectThread();
        if (state != ConnectionState.CONNECTED) {
            closeTransport(this.socket, false);
            this.sessionId = UUID.randomUUID().toString();
            updateState(ConnectionState.DISCONNECTED, null);
            return CompletableFuture.completedFuture(null);
        }
        return sendAsync(SocketAction.AUTH_LOGOUT, null)
                .handle((resp, ex) -> {
                    closeTransport(this.socket, false);
                    this.sessionId = UUID.randomUUID().toString();
                    updateState(ConnectionState.DISCONNECTED, null);
                    return null;
                });
    }

    public CompletableFuture<SocketResponse> sendAsync(SocketAction action, Object payloadObj) {
        if (closed) {
            return CompletableFuture.failedFuture(
                    new UserSocketException("Kết nối ứng dụng đã đóng.", true));
        }
        return CompletableFuture.supplyAsync(() -> {
            ensureConnected(action);
            return sendAndAwait(action, payloadObj, false);
        }, executor);
    }

    public void triggerReconnectNow() {
        manualReconnectRequested.set(true);
        Thread t = this.reconnectThread;
        if (t != null) {
            t.interrupt();
        }
        if (reconnectEnabled && !closed && activeUsername != null) {
            startReconnectLoopIfNeeded();
        }
    }

    private SocketResponse sendAndAwait(SocketAction action, Object payloadObj, boolean allowDuringReauth) {
        JsonElement payloadTree = payloadObj == null ? null : gson.toJsonTree(payloadObj);
        String json = gson.toJson(new SocketRequest(action, sessionId, payloadTree));
        CompletableFuture<SocketResponse> future = new CompletableFuture<>();
        PendingRequest pending = new PendingRequest(action, future);

        long timeoutMs = (action == SocketAction.LLM_SUGGEST || action == SocketAction.AUTH_FORGOT_PASSWORD)
                ? LONG_TIMEOUT_MS
                : DEFAULT_TIMEOUT_MS;

        final Socket usedSocket;
        synchronized (writeLock) {
            BufferedWriter w = this.writer;
            usedSocket = this.socket;
            boolean allowedState = state == ConnectionState.CONNECTED || (allowDuringReauth && reauthInProgress);
            if (w == null || usedSocket == null || !allowedState) {
                throw new UserSocketException("Mất kết nối tới máy chủ.", true);
            }
            pendingQueue.add(pending);
            try {
                w.write(json);
                w.write('\n');
                w.flush();
            } catch (IOException ex) {
                pendingQueue.remove(pending);
                closeTransport(usedSocket, !allowDuringReauth);
                throw new UserSocketException("Không thể gửi yêu cầu tới máy chủ.", true, ex);
            }
        }

        scheduler.schedule(() -> {
            if (!future.isDone() && pendingQueue.remove(pending)) {
                future.completeExceptionally(
                        new UserSocketException("Hết thời gian chờ phản hồi từ máy chủ.", true));
                // Đóng socket để tránh lệch thứ tự FIFO nếu phản hồi đến muộn
                closeTransport(usedSocket, !allowDuringReauth);
            }
        }, timeoutMs, TimeUnit.MILLISECONDS);

        try {
            return future.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            pendingQueue.remove(pending);
            throw new UserSocketException("Yêu cầu bị gián đoạn.", true, ex);
        } catch (Exception ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            if (cause instanceof UserSocketException use) {
                throw use;
            }
            throw new UserSocketException("Lỗi giao tiếp máy chủ: " + cause.getMessage(), true, cause);
        }
    }

    private void ensureConnected(SocketAction action) {
        if (state == ConnectionState.CONNECTED && socket != null && !socket.isClosed()) {
            return;
        }
        if (reauthInProgress || reconnecting.get() || state == ConnectionState.RECONNECTING) {
            throw new UserSocketException("Đang kết nối lại máy chủ, vui lòng đợi giây lát.", true);
        }
        boolean publicAction = action == SocketAction.AUTH_LOGIN
                || action == SocketAction.AUTH_REGISTER
                || action == SocketAction.AUTH_FORGOT_PASSWORD;
        if (!publicAction && reconnectEnabled && activeUsername != null) {
            startReconnectLoopIfNeeded();
            throw new UserSocketException("Đang kết nối lại máy chủ, vui lòng thử lại sau giây lát.", true);
        }
        synchronized (socketLock) {
            if (state == ConnectionState.CONNECTED && socket != null && !socket.isClosed()) {
                return;
            }
            connectLocked(true);
        }
    }

    private void connectLocked(boolean markConnected) {
        closeQuietly(this.socket);
        synchronized (writeLock) {
            this.socket = null;
            this.writer = null;
        }
        if (markConnected) {
            updateState(ConnectionState.CONNECTING, "Đang kết nối máy chủ...");
        }
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(config.host(), config.port()), config.connectTimeoutMs());
            BufferedWriter w = new BufferedWriter(
                    new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            synchronized (writeLock) {
                this.socket = s;
                this.writer = w;
            }
            if (markConnected) {
                updateState(ConnectionState.CONNECTED, null);
            }
            executor.submit(() -> readLoop(s, r));
        } catch (IOException ex) {
            closeQuietly(s);
            if (markConnected) {
                updateState(ConnectionState.DISCONNECTED,
                        "Không thể kết nối tới " + config.host() + ":" + config.port());
            }
            throw new UserSocketException(
                    "Không thể kết nối tới máy chủ (" + config.host() + ":" + config.port() + ").", true, ex);
        }
    }

    private void readLoop(Socket mySocket, BufferedReader reader) {
        try {
            String line;
            while (!closed && this.socket == mySocket && (line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                SocketResponse resp;
                try {
                    resp = gson.fromJson(line, SocketResponse.class);
                } catch (JsonSyntaxException ex) {
                    LOGGER.log(Level.WARNING, "Nhận JSON không hợp lệ từ server", ex);
                    continue;
                }
                if (resp == null) {
                    continue;
                }
                if (resp.action() == null) {
                    PendingRequest head = pendingQueue.poll();
                    if (head != null) {
                        head.future().complete(resp);
                    }
                    continue;
                }
                if (isPushAction(resp.action())) {
                    try {
                        handlePush(resp);
                    } catch (RuntimeException ex) {
                        LOGGER.log(Level.WARNING, "Lỗi xử lý gói PUSH " + resp.action(), ex);
                    }
                } else {
                    completeMatchingPending(resp);
                }
            }
        } catch (IOException ex) {
            if (!closed && this.socket == mySocket) {
                LOGGER.log(Level.FINE, "Ngắt luồng đọc socket: {0}", ex.getMessage());
            }
        } finally {
            closeTransport(mySocket, true);
        }
    }

    private void completeMatchingPending(SocketResponse resp) {
        PendingRequest req;
        while ((req = pendingQueue.poll()) != null) {
            if (req.action() == resp.action()) {
                req.future().complete(resp);
                return;
            }
            req.future().completeExceptionally(
                    new UserSocketException("Phản hồi máy chủ không khớp thứ tự yêu cầu.", true));
        }
    }

    private void startReconnectLoopIfNeeded() {
        if (!closed && reconnectEnabled && activeUsername != null
                && reconnecting.compareAndSet(false, true)) {
            executor.submit(this::runReconnectLoop);
        }
    }

    private void runReconnectLoop() {
        reconnectThread = Thread.currentThread();
        try {
            for (int attempt = 1; attempt <= MAX_RECONNECT_ATTEMPTS && !closed && reconnectEnabled; attempt++) {
                long delay = RECONNECT_DELAYS_MS[Math.min(attempt - 1, RECONNECT_DELAYS_MS.length - 1)];
                updateState(ConnectionState.RECONNECTING,
                        "Mất kết nối. Đang thử lại lần " + attempt + "/" + MAX_RECONNECT_ATTEMPTS + "...");
                if (!manualReconnectRequested.getAndSet(false)) {
                    try {
                        Thread.sleep(delay);
                    } catch (InterruptedException ex) {
                        if (closed || !reconnectEnabled) {
                            return;
                        }
                        // Nếu được đánh thức bởi triggerReconnectNow(), thử kết nối lại ngay
                        if (!manualReconnectRequested.getAndSet(false)) {
                            Thread.currentThread().interrupt();
                            return;
                        }
                    }
                }
                if (closed || !reconnectEnabled || activeUsername == null) {
                    return;
                }
                try {
                    String password = readActivePassword();
                    if (password == null) {
                        return;
                    }
                    Socket loginSocket;
                    synchronized (socketLock) {
                        reauthInProgress = true;
                        connectLocked(false);
                        loginSocket = this.socket;
                    }
                    SocketResponse loginResp = sendAndAwait(
                            SocketAction.AUTH_LOGIN,
                            new LoginRequestDTO(activeUsername, password, "USER"),
                            true);
                    if (loginResp.isSuccess()) {
                        reauthInProgress = false;
                        if (this.socket == loginSocket) {
                            updateState(ConnectionState.CONNECTED, null);
                            UserDTO refreshed = extractObject(loginResp.payload(), "user", UserDTO.class);
                            UserPushListener listener = this.pushListener;
                            if (listener != null) {
                                listener.onReconnected(refreshed);
                            }
                        }
                        return;
                    } else {
                        reauthInProgress = false;
                        clearCredentials();
                        reconnectEnabled = false;
                        closeTransport(loginSocket, false);
                        updateState(ConnectionState.DISCONNECTED, loginResp.error());
                        UserPushListener listener = this.pushListener;
                        if (listener != null) {
                            listener.onSessionExpired(loginResp.error() != null
                                    ? loginResp.error() : "Phiên đăng nhập không còn hợp lệ.");
                        }
                        return;
                    }
                } catch (UserSocketException ex) {
                    reauthInProgress = false;
                    closeTransport(this.socket, false);
                    LOGGER.log(Level.FINE, "Reconnect lần {0} thất bại: {1}",
                            new Object[]{attempt, ex.getMessage()});
                }
            }
            if (!closed && reconnectEnabled) {
                updateState(ConnectionState.DISCONNECTED, "Không thể kết nối lại máy chủ.");
            }
        } finally {
            reauthInProgress = false;
            reconnectThread = null;
            reconnecting.set(false);
        }
    }

    private void handlePush(SocketResponse resp) {
        UserPushListener listener = this.pushListener;
        JsonElement payload = resp.payload();
        switch (resp.action()) {
            case PUSH_DM_NEW -> {
                DirectMessageDTO msg = extractObject(payload, "message", DirectMessageDTO.class);
                if (listener != null && msg != null) {
                    listener.onDmNew(msg);
                }
            }
            case PUSH_GROUP_MSG_NEW -> {
                GroupMessageDTO msg = extractObject(payload, "message", GroupMessageDTO.class);
                if (listener != null && msg != null) {
                    listener.onGroupMessageNew(msg);
                }
            }
            case PUSH_FRIEND_REQUEST -> {
                FriendRequestDTO req = extractObject(payload, "request", FriendRequestDTO.class);
                if (listener != null && req != null) {
                    listener.onFriendRequest(req);
                }
            }
            case PUSH_FRIEND_STATUS -> {
                FriendStatusPushDTO status = gson.fromJson(payload, FriendStatusPushDTO.class);
                if (listener != null && status != null) {
                    listener.onFriendStatus(status);
                }
            }
            case PUSH_GROUP_UPDATED -> {
                GroupUpdatedPushDTO updated = gson.fromJson(payload, GroupUpdatedPushDTO.class);
                if (listener != null && updated != null) {
                    listener.onGroupUpdated(updated);
                }
            }
            case PUSH_ACCOUNT_LOCKED -> {
                // Tắt reconnect TRƯỚC khi Server đóng socket
                this.reconnectEnabled = false;
                clearCredentials();
                AccountLockedPushDTO locked = gson.fromJson(payload, AccountLockedPushDTO.class);
                closeTransport(this.socket, false);
                updateState(ConnectionState.DISCONNECTED,
                        locked != null ? locked.message() : "Tài khoản đã bị khóa.");
                if (listener != null) {
                    listener.onAccountLocked(locked != null
                            ? locked : new AccountLockedPushDTO("LOCKED", "Tài khoản của bạn đã bị khóa."));
                }
            }
            default -> {
            }
        }
    }

    private <T> T extractObject(JsonElement payload, String key, Class<T> type) {
        if (payload == null || !payload.isJsonObject()) {
            return null;
        }
        JsonObject obj = payload.getAsJsonObject();
        JsonElement el = obj.get(key);
        return el == null || el.isJsonNull() ? null : gson.fromJson(el, type);
    }

    private static boolean isPushAction(SocketAction action) {
        return action == SocketAction.PUSH_DM_NEW
                || action == SocketAction.PUSH_GROUP_MSG_NEW
                || action == SocketAction.PUSH_FRIEND_REQUEST
                || action == SocketAction.PUSH_FRIEND_STATUS
                || action == SocketAction.PUSH_GROUP_UPDATED
                || action == SocketAction.PUSH_ACCOUNT_LOCKED;
    }

    private void updateState(ConnectionState newState, String detail) {
        this.state = newState;
        UserPushListener listener = this.pushListener;
        if (listener != null) {
            listener.onConnectionStateChanged(newState, detail);
        }
    }

    private void failAllPending(String message) {
        PendingRequest req;
        while ((req = pendingQueue.poll()) != null) {
            req.future().completeExceptionally(new UserSocketException(message, true));
        }
    }

    private synchronized void setActivePassword(String password) {
        if (activePasswordChars != null) {
            Arrays.fill(activePasswordChars, '\0');
        }
        activePasswordChars = password == null ? null : password.toCharArray();
    }

    private synchronized String readActivePassword() {
        return activePasswordChars == null ? null : new String(activePasswordChars);
    }

    private synchronized void clearCredentials() {
        this.activeUsername = null;
        if (activePasswordChars != null) {
            Arrays.fill(activePasswordChars, '\0');
            activePasswordChars = null;
        }
    }

    private void interruptReconnectThread() {
        Thread t = this.reconnectThread;
        if (t != null) {
            t.interrupt();
        }
    }

    private void closeTransport(Socket targetSocket, boolean triggerReconnectIfEnabled) {
        Socket toClose = null;
        synchronized (socketLock) {
            if (targetSocket != null && this.socket != targetSocket) {
                return;
            }
            toClose = this.socket;
            this.socket = null;
            synchronized (writeLock) {
                this.writer = null;
            }
        }
        closeQuietly(toClose);
        failAllPending("Mất kết nối tới máy chủ.");
        if (triggerReconnectIfEnabled && !closed && reconnectEnabled && activeUsername != null) {
            startReconnectLoopIfNeeded();
        } else if (!closed && !reconnecting.get() && state != ConnectionState.RECONNECTING) {
            updateState(ConnectionState.DISCONNECTED, null);
        }
    }

    private static void closeQuietly(Socket s) {
        if (s != null && !s.isClosed()) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    public void close() {
        closed = true;
        reconnectEnabled = false;
        clearCredentials();
        interruptReconnectThread();
        closeTransport(this.socket, false);
        failAllPending("Ứng dụng đang đóng.");
        scheduler.shutdownNow();
        executor.shutdownNow();
    }
}
