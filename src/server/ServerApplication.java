package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import server.admin.AdminRequestHandler;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import server.dispatcher.Dispatcher;
import server.handler.UserRequestHandler;
import server.network.ClientHandler;
import server.network.SessionManager;
import server.service.MailService;

/**
 * Máy chủ TCP Socket chính của Java Chat System, dùng Java 21 Virtual Threads cho mỗi Client.
 */
public final class ServerApplication {
    public static final int DEFAULT_PORT = ServerConfig.DEFAULT_PORT;
    public static final int MAX_CONNECTIONS = 1024;
    private static final Logger LOGGER = Logger.getLogger(ServerApplication.class.getName());

    private final int configuredPort;
    private final SessionManager sessionManager;
    private final Dispatcher dispatcher;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<ClientHandler> activeHandlers = ConcurrentHashMap.newKeySet();

    private volatile boolean running;
    private volatile ServerSocket serverSocket;
    private volatile int boundPort = -1;

    public ServerApplication(ServerConfig config, SessionManager sessionManager, Dispatcher dispatcher) {
        this(Objects.requireNonNull(config, "config").serverPort(), sessionManager, dispatcher);
    }

    public ServerApplication(int port, SessionManager sessionManager, Dispatcher dispatcher) {
        this.configuredPort = port;
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    }

    public static void main(String[] args) {
        ServerConfig config = ServerConfig.load();
        DbConnectionFactory db = new DbConnectionFactory(config);
        try {
            db.verifyConnection();
        } catch (SQLException ex) {
            LOGGER.log(Level.SEVERE,
                    "Không thể kết nối CSDL PostgreSQL tại " + config.db().jdbcUrl()
                            + ". Hãy kiểm tra PostgreSQL và server.properties.", ex);
            System.exit(1);
            return;
        }
        SessionManager sessionManager = new SessionManager();
        Dispatcher dispatcher = new Dispatcher();
        // H3 + H4: đăng ký 17 action ADMIN_* vào route table (MailService cho khởi tạo lại mật khẩu ngẫu nhiên)
        AdminRequestHandler.registerAll(dispatcher, db, sessionManager, new MailService(config.mail()));
        // M2-M5: đăng ký 35 action User/Auth và presence listener
        UserRequestHandler.registerAll(dispatcher, config, db, sessionManager);
        ServerApplication app = new ServerApplication(config, sessionManager, dispatcher);

        Runtime.getRuntime().addShutdownHook(new Thread(app::stop, "server-shutdown"));
        try {
            app.start();
        } catch (IOException ex) {
            LOGGER.log(Level.SEVERE, "Không thể khởi chạy TCP Server trên cổng " + config.serverPort(), ex);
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
                if (activeHandlers.size() >= MAX_CONNECTIONS) {
                    LOGGER.warning("Đạt giới hạn " + MAX_CONNECTIONS + " kết nối đồng thời, từ chối kết nối mới.");
                    try {
                        clientSocket.close();
                    } catch (IOException ignored) {
                    }
                    continue;
                }
                final ClientHandler[] holder = new ClientHandler[1];
                ClientHandler handler = new ClientHandler(
                        clientSocket, sessionManager, dispatcher, () -> activeHandlers.remove(holder[0]));
                holder[0] = handler;
                activeHandlers.add(handler);
                executor.submit(handler);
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
        for (ClientHandler handler : activeHandlers) {
            handler.close();
        }
        activeHandlers.clear();
        executor.shutdownNow();
        LOGGER.info("Java Chat TCP Server đã dừng an toàn.");
    }
}
