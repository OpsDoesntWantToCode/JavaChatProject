package server.network;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import server.dispatcher.Dispatcher;
import shared.SocketResponse;

/**
 * Xử lý vòng đời một kết nối TCP Client trên Virtual Thread riêng biệt.
 * Dùng UTF-8 NDJSON và đồng bộ writeLock khi gửi phản hồi/push; luôn giải phóng phiên khi ngắt kết nối.
 */
public final class ClientHandler implements Runnable, AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(ClientHandler.class.getName());

    private final Socket socket;
    private final SessionManager sessionManager;
    private final Dispatcher dispatcher;
    private final ClientSession session = new ClientSession();
    private final Object writeLock = new Object();

    private volatile boolean running = true;
    private BufferedWriter out;

    public ClientHandler(Socket socket, SessionManager sessionManager, Dispatcher dispatcher) {
        this.socket = Objects.requireNonNull(socket, "socket");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    }

    @Override
    public void run() {
        try (BufferedReader in = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter writer = new BufferedWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            synchronized (writeLock) {
                this.out = writer;
            }

            String line;
            while (running && (line = in.readLine()) != null) {
                Long prevUserId = session.userId();
                String responseJson = dispatcher.dispatchJson(line, session);
                Long newUserId = session.userId();

                if (!Objects.equals(prevUserId, newUserId)) {
                    if (prevUserId != null) {
                        sessionManager.unregister(prevUserId, this);
                    }
                    if (newUserId != null) {
                        sessionManager.register(newUserId, this);
                    }
                }

                if (!sendRawJson(responseJson)) {
                    break;
                }
            }
        } catch (SocketException ex) {
            LOGGER.log(Level.FINE, "Client đóng kết nối TCP: {0}", ex.getMessage());
        } catch (IOException ex) {
            LOGGER.log(Level.WARNING, "Lỗi I/O trên kết nối client", ex);
        } finally {
            close();
            Long activeUserId = session.userId();
            session.clear();
            if (activeUserId != null) {
                sessionManager.unregister(activeUserId, this);
            }
        }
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
