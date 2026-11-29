package server;

import java.io.IOException;
import java.io.Reader;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import server.dispatcher.Dispatcher;
import server.network.ClientHandler;
import server.network.SessionManager;

/**
 * Máy chủ TCP Socket chính của Java Chat System, dùng Java 21 Virtual Threads cho mỗi Client.
 */
public final class ServerApplication {
    public static final int DEFAULT_PORT = 8888;
    private static final Logger LOGGER = Logger.getLogger(ServerApplication.class.getName());

    private final int configuredPort;
    private final SessionManager sessionManager;
    private final Dispatcher dispatcher;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    private volatile boolean running;
    private volatile ServerSocket serverSocket;
    private volatile int boundPort = -1;

    public ServerApplication(int port, SessionManager sessionManager, Dispatcher dispatcher) {
        this.configuredPort = port;
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    }

    public static void main(String[] args) {
        int port = resolvePort();
        SessionManager sessionManager = new SessionManager();
        Dispatcher dispatcher = new Dispatcher();
        ServerApplication app = new ServerApplication(port, sessionManager, dispatcher);

        Runtime.getRuntime().addShutdownHook(new Thread(app::stop, "server-shutdown"));
        try {
            app.start();
        } catch (IOException ex) {
            LOGGER.log(Level.SEVERE, "Không thể khởi chạy TCP Server trên cổng " + port, ex);
            System.exit(1);
        }
    }

    public synchronized int bind() throws IOException {
        if (serverSocket != null && !serverSocket.isClosed()) {
            return boundPort;
        }
        ServerSocket socket = new ServerSocket(configuredPort);
        this.serverSocket = socket;
        this.boundPort = socket.getLocalPort();
        this.running = true;
        LOGGER.info("Java Chat TCP Server đang lắng nghe trên cổng " + boundPort);
        return boundPort;
    }

    public void acceptLoop() {
        ServerSocket socket = this.serverSocket;
        if (socket == null) {
            throw new IllegalStateException("Phải gọi bind() trước khi chạy acceptLoop().");
        }
        while (running && !socket.isClosed()) {
            try {
                Socket clientSocket = socket.accept();
                executor.submit(new ClientHandler(clientSocket, sessionManager, dispatcher));
            } catch (SocketException ex) {
                if (running) {
                    LOGGER.log(Level.WARNING, "ServerSocket gặp lỗi kết nối", ex);
                }
            } catch (IOException ex) {
                if (running) {
                    LOGGER.log(Level.WARNING, "Lỗi khi chấp nhận kết nối client mới", ex);
                }
            }
        }
    }

    public void start() throws IOException {
        bind();
        acceptLoop();
    }

    public int getBoundPort() {
        return boundPort;
    }

    public void stop() {
        running = false;
        ServerSocket socket = this.serverSocket;
        if (socket != null && !socket.isClosed()) {
            try {
                socket.close();
            } catch (IOException ex) {
                LOGGER.log(Level.FINE, "Lỗi khi đóng ServerSocket", ex);
            }
        }
        sessionManager.closeAll();
        executor.shutdownNow();
        LOGGER.info("Java Chat TCP Server đã dừng an toàn.");
    }

    private static int resolvePort() {
        // shortcut: temporarily reads server.port directly before Task H1 ServerConfig lands ceiling: single startup config key upgrade: delegate to ServerConfig once H1 is merged
        String customPath = System.getProperty("server.config");
        Path configPath = (customPath != null && !customPath.isBlank())
                ? Path.of(customPath.trim())
                : Path.of("server.properties");
        if (!Files.isRegularFile(configPath)) {
            return DEFAULT_PORT;
        }
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
            props.load(reader);
            return Integer.parseInt(props.getProperty("server.port", String.valueOf(DEFAULT_PORT)).trim());
        } catch (IOException | NumberFormatException ex) {
            LOGGER.log(Level.WARNING, "Không đọc được server.port từ " + configPath + ", dùng cổng mặc định " + DEFAULT_PORT, ex);
            return DEFAULT_PORT;
        }
    }
}
