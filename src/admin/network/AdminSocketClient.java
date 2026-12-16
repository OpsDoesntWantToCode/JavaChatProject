package admin.network;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import shared.ClientConfig;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.AccountLockedPushDTO;

/**
 * Vận chuyển NDJSON cho Admin Client: một socket dài hạn, hàng đợi phản hồi FIFO, timeout,
 * tách {@code PUSH_*}. Không tự kết nối lại, không lưu mật khẩu, không dùng JavaFX.
 */
public final class AdminSocketClient implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(AdminSocketClient.class.getName());
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);
    static final String MSG_LOST = "Mất kết nối tới máy chủ.";
    static final String MSG_LOST_NOTICE =
            "Mất kết nối tới máy chủ. Máy chủ có thể đã tắt hoặc tài khoản vừa đăng nhập ở nơi khác.";
    static final String MSG_TIMEOUT = "Hết thời gian chờ phản hồi từ máy chủ.";
    public static final String MSG_INVALID = "Phản hồi từ máy chủ không hợp lệ.";

    private record Pending(SocketAction action, CompletableFuture<SocketResponse> future, long connectionId) { }

    private final ClientConfig config;
    private final Duration requestTimeout;
    private final String sessionId = UUID.randomUUID().toString();
    private final Gson gson = new Gson();
    private final Object lock = new Object();
    private final Object connectLock = new Object();
    private final List<Pending> queue = new ArrayList<>();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "admin-socket-timeout");
        t.setDaemon(true);
        return t;
    });

    private volatile AdminConnectionListener listener;
    private Socket socket;
    private BufferedWriter writer;
    private long connectionId;
    private long authenticatedConnectionId = -1;
    private long lockedConnectionId = -1;
    private boolean closed;

    public AdminSocketClient(ClientConfig config) {
        this(config, DEFAULT_TIMEOUT);
    }

    AdminSocketClient(ClientConfig config, Duration requestTimeout) {
        this.config = Objects.requireNonNull(config, "config");
        this.requestTimeout = Objects.requireNonNull(requestTimeout, "requestTimeout");
    }

    public String sessionId() {
        return sessionId;
    }

    public boolean isConnected() {
        synchronized (lock) {
            return socket != null && !closed;
        }
    }

    public void setListener(AdminConnectionListener listener) {
        this.listener = listener;
    }

    public CompletableFuture<SocketResponse> send(SocketAction action, Object payload) {
        Objects.requireNonNull(action, "action");
        CompletableFuture<SocketResponse> future = new CompletableFuture<>();
        try {
            executor.execute(() -> doSend(action, payload, future));
        } catch (RuntimeException ex) {
            future.completeExceptionally(new AdminClientException(MSG_LOST, true));
        }
        return future;
    }

    private void doSend(SocketAction action, Object payload, CompletableFuture<SocketResponse> future) {
        Pending pending;
        long id;
        synchronized (connectLock) {
            boolean needConnect;
            synchronized (lock) {
                if (closed) {
                    future.completeExceptionally(new AdminClientException(MSG_LOST, true));
                    return;
                }
                needConnect = socket == null;
            }
            if (needConnect) {
                if (action != SocketAction.AUTH_LOGIN) {
                    future.completeExceptionally(new AdminClientException(MSG_LOST, true));
                    return;
                }
                if (!connect(future)) {
                    return;
                }
            }
            boolean writeFailed = false;
            synchronized (lock) {
                if (closed || socket == null || writer == null) {
                    future.completeExceptionally(new AdminClientException(MSG_LOST, true));
                    return;
                }
                id = connectionId;
                pending = new Pending(action, future, id);
                queue.add(pending);
                try {
                    JsonElement tree = payload == null ? null : gson.toJsonTree(payload);
                    writer.write(gson.toJson(new SocketRequest(action, sessionId, tree)));
                    writer.write('\n');
                    writer.flush();
                } catch (IOException | RuntimeException ex) {
                    LOGGER.log(Level.WARNING, "Gửi {0} thất bại: {1}",
                            new Object[] {action, ex.getClass().getSimpleName()});
                    queue.remove(pending);
                    future.completeExceptionally(new AdminClientException(MSG_LOST, true));
                    writeFailed = true;
                }
            }
            if (writeFailed) {
                closeConnection(id, true);
                return;
            }
        }
        timer.schedule(() -> onTimeout(pending), requestTimeout.toMillis(), TimeUnit.MILLISECONDS);
    }

    /** Thực hiện TCP connect ngoài {@code lock} để không làm treo UI khi đang đóng ứng dụng. */
    private boolean connect(CompletableFuture<SocketResponse> future) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(config.host(), config.port()), config.connectTimeoutMs());
            s.setTcpNoDelay(true);
            BufferedReader reader = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter newWriter = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            long id;
            synchronized (lock) {
                if (closed) {
                    closeQuietly(s);
                    future.completeExceptionally(new AdminClientException(MSG_LOST, true));
                    return false;
                }
                closeQuietly(socket);
                writer = newWriter;
                socket = s;
                id = ++connectionId;
                authenticatedConnectionId = -1;
            }
            executor.execute(() -> readLoop(id, reader));
            return true;
        } catch (IOException | RuntimeException ex) {
            closeQuietly(s);
            future.completeExceptionally(new AdminClientException(
                    "Không thể kết nối tới máy chủ (" + config.host() + ":" + config.port() + ").", true));
            return false;
        }
    }

    private void readLoop(long id, BufferedReader reader) {
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                if (!handleLine(id, line)) {
                    return;
                }
            }
        } catch (IOException ex) {
            LOGGER.log(Level.FINE, "Luồng đọc kết thúc: {0}", ex.getClass().getSimpleName());
        }
        closeConnection(id, true);
    }

    /** Trả {@code false} nếu giao thức hỏng và kết nối đã được đóng. */
    private boolean handleLine(long id, String line) {
        SocketResponse resp;
        try {
            JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
            JsonElement actionEl = obj.get("action");
            if (actionEl != null && !actionEl.isJsonNull()) {
                SocketAction.valueOf(actionEl.getAsString());
            }
            resp = gson.fromJson(obj, SocketResponse.class);
        } catch (RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Dòng phản hồi không hợp lệ ({0})", ex.getClass().getSimpleName());
            closeConnection(id, true);
            return false;
        }
        if (resp == null) {
            closeConnection(id, true);
            return false;
        }
        if (resp.action() != null && resp.action().name().startsWith("PUSH_")) {
            handlePush(id, resp);
            return true;
        }
        Pending pending;
        synchronized (lock) {
            if (id != connectionId || socket == null) {
                return false;
            }
            pending = queue.isEmpty() ? null : queue.remove(0);
        }
        if (pending == null) {
            LOGGER.warning("Nhận phản hồi khi không có yêu cầu nào đang chờ, bỏ qua.");
            return true;
        }
        if (resp.action() != null && resp.action() != pending.action()) {
            LOGGER.log(Level.WARNING, "Lệch phản hồi: chờ {0}, nhận {1}",
                    new Object[] {pending.action(), resp.action()});
            pending.future().completeExceptionally(new AdminClientException(MSG_INVALID, true));
            closeConnection(id, true);
            return false;
        }
        if (pending.action() == SocketAction.AUTH_LOGIN) {
            if (resp.isSuccess()) {
                synchronized (lock) {
                    if (id == connectionId) {
                        authenticatedConnectionId = id;
                    }
                }
            } else {
                pending.future().complete(resp);
                closeConnection(id, false);
                return false;
            }
        }
        pending.future().complete(resp);
        return true;
    }

    private void handlePush(long id, SocketResponse resp) {
        if (resp.action() != SocketAction.PUSH_ACCOUNT_LOCKED) {
            LOGGER.log(Level.FINE, "Bỏ qua push {0}", resp.action());
            return;
        }
        AccountLockedPushDTO dto = null;
        try {
            if (resp.payload() != null && resp.payload().isJsonObject()) {
                dto = gson.fromJson(resp.payload(), AccountLockedPushDTO.class);
            }
        } catch (RuntimeException ignored) {
            // dùng giá trị mặc định
        }
        if (dto == null) {
            dto = new AccountLockedPushDTO("LOCKED", "Tài khoản của bạn đã bị khóa.");
        }
        synchronized (lock) {
            if (id != connectionId || socket == null || lockedConnectionId == id) {
                return;
            }
            lockedConnectionId = id;
        }
        AdminConnectionListener l = listener;
        if (l != null) {
            try {
                l.onAccountLocked(dto);
            } catch (RuntimeException ex) {
                LOGGER.log(Level.WARNING, "Listener onAccountLocked lỗi", ex);
            }
        }
    }

    private void onTimeout(Pending pending) {
        if (!pending.future().completeExceptionally(new AdminClientException(MSG_TIMEOUT, true))) {
            return;
        }
        closeConnection(pending.connectionId(), true);
    }

    /**
     * Đóng kết nối {@code id} nếu còn hiệu lực; mọi request đang chờ thất bại. {@code notify = true}
     * gọi {@code onConnectionLost} một lần nếu phiên đã đăng nhập (trừ khi đã báo khóa).
     */
    private void closeConnection(long id, boolean notify) {
        List<Pending> failed;
        boolean shouldNotify;
        synchronized (lock) {
            if (id != connectionId || socket == null) {
                return;
            }
            closeQuietly(socket);
            socket = null;
            writer = null;
            failed = new ArrayList<>(queue);
            queue.clear();
            shouldNotify = notify && lockedConnectionId != id && authenticatedConnectionId == id;
        }
        for (Pending p : failed) {
            p.future().completeExceptionally(new AdminClientException(MSG_LOST, true));
        }
        AdminConnectionListener l = listener;
        if (shouldNotify && l != null) {
            try {
                l.onConnectionLost(MSG_LOST_NOTICE);
            } catch (RuntimeException ex) {
                LOGGER.log(Level.WARNING, "Listener onConnectionLost lỗi", ex);
            }
        }
    }

    /** Đóng chủ động; không gọi listener. */
    public void disconnect() {
        long id;
        synchronized (lock) {
            id = connectionId;
        }
        closeConnection(id, false);
    }

    @Override
    public void close() {
        synchronized (lock) {
            closed = true;
        }
        disconnect();
        timer.shutdownNow();
        executor.shutdownNow();
    }

    private static void closeQuietly(Socket s) {
        if (s == null) {
            return;
        }
        try {
            s.close();
        } catch (IOException ignored) {
            // bỏ qua
        }
    }
}
