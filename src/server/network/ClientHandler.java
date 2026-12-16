package server.network;

import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import server.dispatcher.Dispatcher;
import shared.SocketAction;
import shared.SocketResponse;

/**
 * Xử lý vòng đời một kết nối TCP Client trên Virtual Thread riêng biệt.
 * Dùng UTF-8 NDJSON giới hạn kích thước gói tin, timeout khi chưa đăng nhập và đồng bộ writeLock.
 */
public final class ClientHandler implements Runnable, AutoCloseable {
    public static final int MAX_LINE_BYTES = 256 * 1024;
    static final int UNAUTH_READ_TIMEOUT_MS = 60_000;
    private static final Logger LOGGER = Logger.getLogger(ClientHandler.class.getName());

    private final Socket socket;
    private final SessionManager sessionManager;
    private final Dispatcher dispatcher;
    private final Runnable onClose;
    private final ClientSession session = new ClientSession();
    private final Object writeLock = new Object();

    private volatile boolean running = true;
    private BufferedWriter out;

    public ClientHandler(Socket socket, SessionManager sessionManager, Dispatcher dispatcher) {
        this(socket, sessionManager, dispatcher, null);
    }

    public ClientHandler(
            Socket socket,
            SessionManager sessionManager,
            Dispatcher dispatcher,
            Runnable onClose
    ) {
        this.socket = Objects.requireNonNull(socket, "socket");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
        this.onClose = onClose;
    }

    @Override
    public void run() {
        try (InputStream in = new BufferedInputStream(socket.getInputStream());
             BufferedWriter writer = new BufferedWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            synchronized (writeLock) {
                this.out = writer;
            }
            applyIdleTimeout(false);

            String line;
            while (running && (line = readBoundedLine(in)) != null) {
                Long prevUserId = session.userId();
                boolean prevAdmin = session.isAdmin();
                String responseJson = dispatcher.dispatchJson(line, session);
                Long newUserId = session.userId();
                boolean newAdmin = session.isAdmin();

                boolean notifyOnline = false;
                if (!Objects.equals(prevUserId, newUserId) || (newUserId != null && prevAdmin != newAdmin)) {
                    if (prevUserId != null) {
                        sessionManager.unregister(prevUserId, prevAdmin, this);
                    }
                    if (newUserId != null) {
                        notifyOnline = sessionManager.registerWithoutNotify(newUserId, newAdmin, this);
                        String inactiveReason = dispatcher.validateSessionActive(newUserId);
                        if (inactiveReason != null) {
                            session.clear();
                            sessionManager.unregisterSilent(newUserId, newAdmin, this);
                            newUserId = null;
                            notifyOnline = false;
                            responseJson = dispatcher.gson().toJson(
                                    SocketResponse.error(SocketAction.AUTH_LOGIN, inactiveReason));
                        }
                    }
                    applyIdleTimeout(newUserId != null);
                }

                if (!sendRawJson(responseJson)) {
                    break;
                }
                if (notifyOnline && newUserId != null && !newAdmin) {
                    sessionManager.notifyOnlineIfCurrent(newUserId, this);
                }
            }
        } catch (FrameTooLargeException ex) {
            LOGGER.log(Level.WARNING, "Ngắt kết nối client do gói tin vượt quá " + MAX_LINE_BYTES + " bytes");
            sendResponse(SocketResponse.error(null, "Gói tin vượt quá kích thước cho phép."));
        } catch (SocketTimeoutException ex) {
            LOGGER.log(Level.FINE, "Đóng kết nối chưa đăng nhập do quá thời gian chờ");
        } catch (SocketException ex) {
            LOGGER.log(Level.FINE, "Client đóng kết nối TCP: {0}", ex.getMessage());
        } catch (IOException ex) {
            LOGGER.log(Level.WARNING, "Lỗi I/O trên kết nối client", ex);
        } finally {
            close();
            Long activeUserId = session.userId();
            boolean activeAdmin = session.isAdmin();
            session.clear();
            if (activeUserId != null) {
                sessionManager.unregister(activeUserId, activeAdmin, this);
            }
            if (onClose != null) {
                try {
                    onClose.run();
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    private void applyIdleTimeout(boolean authenticated) throws SocketException {
        if (!socket.isClosed()) {
            socket.setSoTimeout(authenticated ? 0 : UNAUTH_READ_TIMEOUT_MS);
        }
    }

    private static String readBoundedLine(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(256);
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') {
                byte[] bytes = buffer.toByteArray();
                int len = bytes.length;
                if (len > 0 && bytes[len - 1] == '\r') {
                    len--;
                }
                return new String(bytes, 0, len, StandardCharsets.UTF_8);
            }
            if (buffer.size() >= MAX_LINE_BYTES) {
                throw new FrameTooLargeException();
            }
            buffer.write(b);
        }
        if (buffer.size() == 0) {
            return null;
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private static final class FrameTooLargeException extends IOException {
    }

    public boolean sendResponse(SocketResponse response) {
        if (response == null) {
            return false;
        }
        return sendRawJson(dispatcher.gson().toJson(response));
    }

    private boolean sendRawJson(String json) {
        synchronized (writeLock) {
            if (!running || out == null || socket.isClosed()) {
                return false;
            }
            try {
                out.write(json);
                out.write('\n');
                out.flush();
                return true;
            } catch (IOException ex) {
                LOGGER.log(Level.FINE, "Không thể gửi gói tin tới client: {0}", ex.getMessage());
                running = false;
                return false;
            }
        }
    }

    @Override
    public void close() {
        running = false;
        synchronized (writeLock) {
            out = null;
        }
        try {
            if (!socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ex) {
            LOGGER.log(Level.FINE, "Lỗi khi đóng socket client: {0}", ex.getMessage());
        }
    }
}
