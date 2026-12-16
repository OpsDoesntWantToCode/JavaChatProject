package e2e;

import com.sun.net.httpserver.HttpServer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;
import server.config.ServerConfig;
import server.dao.DbConnectionFactory;
import shared.ClientConfig;

/**
 * Clean-room E2E harness: cô lập DB {@code java_chat_e2e_test}, nạp {@code database.sql} + {@code seed_demo.sql},
 * sao chép 3 Fat JAR ra thư mục tạm ngoài repo, khởi chạy tiến trình {@code Server.jar} thật và thu thập artifact khi lỗi.
 */
public final class CleanRoomE2EHarness implements AutoCloseable {
    public enum ProviderMode {
        LOOPBACK,
        REAL
    }

    @FunctionalInterface
    public interface FxThrowingRunnable {
        void run() throws Exception;
    }

    static final String E2E_DB_NAME = "java_chat_e2e_test";
    static final String DEFAULT_LLM_REPLY = "Mình đã nhận được thông tin, sẽ phản hồi bạn sớm nhé!";
    private static final String DEFAULT_LLM_JSON =
            "{\"choices\":[{\"message\":{\"content\":\"" + DEFAULT_LLM_REPLY + "\"}}]}";
    private static final Pattern SECRET_JSON_FIELD = Pattern.compile(
            "\"(password|currentPassword|newPassword|apiKey|kek|senderPassword)\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern BEARER_PATTERN = Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9._\\-+/=]+");
    private static final AtomicBoolean FX_STARTED = new AtomicBoolean(false);

    private final Path cleanRoomDir;
    private final Path clientConfigPath;
    private final String dbName;
    private final int serverPort;
    private final DbConnectionFactory db;
    private final ServerConfig baseConfig;
    private final HttpServer mockLlmServer;
    private final LocalSmtpLoopback smtpLoopback;
    private final AtomicInteger nextLlmStatus = new AtomicInteger(200);
    private final AtomicReference<String> nextLlmBody = new AtomicReference<>(DEFAULT_LLM_JSON);
    private final Process serverProcess;
    private final Path serverStdoutFile;
    private final Path serverStderrFile;
    private final List<String> traceLines = new CopyOnWriteArrayList<>();
    private final List<String> networkLines = new CopyOnWriteArrayList<>();
    private volatile Scene activeSceneForDiagnostics;

    private CleanRoomE2EHarness(
            Path cleanRoomDir,
            Path clientConfigPath,
            String dbName,
            int serverPort,
            DbConnectionFactory db,
            ServerConfig baseConfig,
            HttpServer mockLlmServer,
            LocalSmtpLoopback smtpLoopback,
            Process serverProcess,
            Path serverStdoutFile,
            Path serverStderrFile) {
        this.cleanRoomDir = cleanRoomDir;
        this.clientConfigPath = clientConfigPath;
        this.dbName = dbName;
        this.serverPort = serverPort;
        this.db = db;
        this.baseConfig = baseConfig;
        this.mockLlmServer = mockLlmServer;
        this.smtpLoopback = smtpLoopback;
        this.serverProcess = serverProcess;
        this.serverStdoutFile = serverStdoutFile;
        this.serverStderrFile = serverStderrFile;
    }

    public static CleanRoomE2EHarness start() throws Exception {
        return start(ProviderMode.LOOPBACK);
    }

    public static CleanRoomE2EHarness start(ProviderMode mode) throws Exception {
        Path serverJar = Path.of("target", "Server.jar");
        Path adminJar = Path.of("target", "Admin.jar");
        Path userJar = Path.of("target", "User.jar");
        if (!Files.isRegularFile(serverJar) || !Files.isRegularFile(adminJar) || !Files.isRegularFile(userJar)) {
            throw new IllegalStateException(
                    "Thiếu Fat JAR trong target/ (Server.jar, Admin.jar, User.jar). Hãy chạy mvn package -DskipTests trước khi chạy E2E.");
        }

        ServerConfig baseConfig = ServerConfig.load();
        ServerConfig.DbConfig rawDb = baseConfig.db();
        // Pin "localhost" -> "127.0.0.1" so psql and pgJDBC always hit the same IPv4 PostgreSQL instance
        // when multiple PostgreSQL services (e.g. 14 & 18) listen on IPv4 vs IPv6 on the same port.
        String pinnedHost = pinHost(rawDb.host());
        ServerConfig.DbConfig configured = new ServerConfig.DbConfig(
                pinnedHost, rawDb.port(), rawDb.name(), rawDb.username(), rawDb.password());
        String dbName = E2E_DB_NAME + "_" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        ServerConfig.DbConfig e2eDbCfg = new ServerConfig.DbConfig(
                configured.host(), configured.port(), dbName, configured.username(), configured.password());

        resetDatabaseSchemaAndSeed(configured, dbName);

        Path cleanRoomDir = Files.createTempDirectory("java-chat-e2e-cleanroom-");
        Files.copy(serverJar, cleanRoomDir.resolve("Server.jar"));
        Files.copy(adminJar, cleanRoomDir.resolve("Admin.jar"));
        Files.copy(userJar, cleanRoomDir.resolve("User.jar"));

        HttpServer llmServer = null;
        LocalSmtpLoopback smtp = null;
        AtomicInteger llmStatusRef = new AtomicInteger(200);
        AtomicReference<String> llmBodyRef = new AtomicReference<>(DEFAULT_LLM_JSON);

        String mailHost;
        int mailPort;
        boolean mailAuth;
        boolean mailTls;
        String mailEmail;
        String mailPass;
        String llmUrl;
        String llmKey;
        String llmModel;

        if (mode == ProviderMode.REAL) {
            mailHost = baseConfig.mail().smtpHost();
            mailPort = baseConfig.mail().smtpPort();
            mailAuth = baseConfig.mail().smtpAuth();
            mailTls = baseConfig.mail().starttlsEnable();
            mailEmail = baseConfig.mail().senderEmail();
            mailPass = baseConfig.mail().senderPassword();
            llmUrl = baseConfig.llm().apiUrl();
            llmKey = baseConfig.llm().apiKey();
            llmModel = baseConfig.llm().model();
        } else {
            smtp = new LocalSmtpLoopback();
            llmServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            llmServer.createContext("/v1/chat/completions", exchange -> {
                int code = llmStatusRef.get();
                byte[] body = llmBodyRef.get().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
                exchange.sendResponseHeaders(code, body.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(body);
                }
            });
            llmServer.start();
            mailHost = "127.0.0.1";
            mailPort = smtp.port();
            mailAuth = false;
            mailTls = false;
            mailEmail = "e2e-noreply@example.test";
            mailPass = "";
            llmUrl = "http://127.0.0.1:" + llmServer.getAddress().getPort() + "/v1/chat/completions";
            llmKey = "e2e-sandbox-key";
            llmModel = "e2e-sandbox-model";
        }

        int port;
        try (ServerSocket ss = new ServerSocket(0)) {
            port = ss.getLocalPort();
        }

        byte[] rawKek = new byte[32];
        new SecureRandom().nextBytes(rawKek);
        String kekB64 = Base64.getEncoder().encodeToString(rawKek);

        String serverProps = """
                server.port=%d
                db.host=%s
                db.port=%d
                db.name=%s
                db.username=%s
                db.password=%s
                mail.smtp.host=%s
                mail.smtp.port=%d
                mail.smtp.auth=%s
                mail.smtp.starttls.enable=%s
                mail.sender.email=%s
                mail.sender.password=%s
                llm.api.url=%s
                llm.api.key=%s
                llm.model=%s
                security.kek.secret=%s
                """.formatted(
                port,
                configured.host(),
                configured.port(),
                dbName,
                configured.username(),
                configured.password(),
                mailHost,
                mailPort,
                mailAuth,
                mailTls,
                mailEmail,
                mailPass,
                llmUrl,
                llmKey,
                llmModel,
                kekB64);
        Files.writeString(cleanRoomDir.resolve("server.properties"), serverProps, StandardCharsets.UTF_8);

        Path clientConfigPath = cleanRoomDir.resolve("client.properties");
        String clientProps = """
                server.host=127.0.0.1
                server.port=%d
                connect.timeout.ms=5000
                """.formatted(port);
        Files.writeString(clientConfigPath, clientProps, StandardCharsets.UTF_8);

        Path stdoutFile = cleanRoomDir.resolve("server-stdout.log");
        Path stderrFile = cleanRoomDir.resolve("server-stderr.log");
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();

        ProcessBuilder pb = new ProcessBuilder(javaBin, "-Dfile.encoding=UTF-8", "-jar", "Server.jar");
        pb.directory(cleanRoomDir.toFile());
        pb.redirectOutput(stdoutFile.toFile());
        pb.redirectError(stderrFile.toFile());
        Process proc = pb.start();

        CleanRoomE2EHarness harness = new CleanRoomE2EHarness(
                cleanRoomDir, clientConfigPath, dbName, port, new DbConnectionFactory(e2eDbCfg),
                baseConfig, llmServer, smtp, proc, stdoutFile, stderrFile);
        // Share atomic references so setLlmNextResponse mutates the running HttpServer handler
        harness.nextLlmStatusHolder = llmStatusRef;
        harness.nextLlmBodyHolder = llmBodyRef;
        try {
            awaitUntil(() -> {
                if (!proc.isAlive()) {
                    throw new IllegalStateException("Tiến trình Server.jar đã thoát sớm với exitCode=" + proc.exitValue());
                }
                try (Socket probe = new Socket()) {
                    probe.connect(new InetSocketAddress("127.0.0.1", port), 250);
                    return true;
                } catch (IOException ex) {
                    return false;
                }
            }, Duration.ofSeconds(15), "Server.jar sẵn sàng lắng nghe cổng " + port);
            harness.trace("Server.jar clean-room started on 127.0.0.1:" + port + " (mode=" + mode + ")");
            return harness;
        } catch (Throwable ex) {
            harness.dumpFailureArtifacts("harness-startup", ex);
            harness.close();
            throw ex;
        }
    }

    private AtomicInteger nextLlmStatusHolder = nextLlmStatus;
    private AtomicReference<String> nextLlmBodyHolder = nextLlmBody;

    public void setLlmNextResponse(int statusCode, String rawJsonBody) {
        nextLlmStatusHolder.set(statusCode);
        nextLlmBodyHolder.set(rawJsonBody == null ? "" : rawJsonBody);
    }

    public void resetLlmDefaultResponse() {
        nextLlmStatusHolder.set(200);
        nextLlmBodyHolder.set(DEFAULT_LLM_JSON);
    }

    private static void resetDatabaseSchemaAndSeed(ServerConfig.DbConfig baseDb, String dbName) throws Exception {
        String psql = findPsqlExecutable();
        DbConnectionFactory postgresAdmin = new DbConnectionFactory(
                new ServerConfig.DbConfig(baseDb.host(), baseDb.port(), "postgres", baseDb.username(), baseDb.password()));
        try (Connection c = postgresAdmin.getConnection();
             var st = c.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + dbName + " WITH (FORCE)");
            st.execute("CREATE DATABASE " + dbName);
        }

        runPsqlFile(psql, baseDb, dbName, Path.of("script", "database.sql"));
        runPsqlFile(psql, baseDb, dbName, Path.of("script", "seed_demo.sql"));
    }

    private static String findPsqlExecutable() {
        ProcessBuilder check = new ProcessBuilder("where.exe", "psql");
        try {
            Process p = check.start();
            try (InputStream in = p.getInputStream()) {
                String out = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
                if (p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0 && !out.isBlank()) {
                    return out.split("\\R")[0].trim();
                }
            }
        } catch (Exception ignored) {
        }
        Path pgRoot = Path.of("C:\\Program Files\\PostgreSQL");
        if (Files.isDirectory(pgRoot)) {
            try (var dirs = Files.list(pgRoot)) {
                for (Path verDir : dirs.toList()) {
                    Path candidate = verDir.resolve("bin").resolve("psql.exe");
                    if (Files.isRegularFile(candidate)) {
                        return candidate.toString();
                    }
                }
            } catch (IOException ignored) {
            }
        }
        throw new IllegalStateException("Không tìm thấy psql.exe để khởi tạo DB E2E");
    }

    private static void runPsqlFile(String psql, ServerConfig.DbConfig dbCfg, String dbName, Path sqlFile) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(
                psql, "-X", "-w", "-v", "ON_ERROR_STOP=1",
                "-h", dbCfg.host(),
                "-p", String.valueOf(dbCfg.port()),
                "-U", dbCfg.username(),
                "-d", dbName,
                "-f", sqlFile.toAbsolutePath().toString());
        pb.environment().put("PGPASSWORD", dbCfg.password());
        pb.redirectErrorStream(true);
        Process proc = pb.start();
        String output;
        try (InputStream in = proc.getInputStream()) {
            output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        if (!proc.waitFor(30, TimeUnit.SECONDS) || proc.exitValue() != 0) {
            throw new IllegalStateException("Lỗi chạy " + sqlFile + ": " + output);
        }
    }

    public static void awaitUntil(BooleanSupplier condition, Duration timeout, String description) throws InterruptedException {
        long deadlineNanos = System.nanoTime() + timeout.toNanos();
        Throwable lastError = null;
        while (System.nanoTime() < deadlineNanos) {
            try {
                if (condition.getAsBoolean()) {
                    return;
                }
            } catch (RuntimeException ex) {
                if (ex instanceof IllegalStateException ise && ise.getMessage() != null
                        && ise.getMessage().contains("thoát sớm")) {
                    throw ise;
                }
                lastError = ex;
            }
            Thread.onSpinWait();
            TimeUnit.MILLISECONDS.sleep(30);
        }
        String suffix = lastError == null ? "" : " (lastError=" + lastError.getMessage() + ")";
        throw new AssertionError("Timeout (" + timeout.toMillis() + "ms) chờ: " + description + suffix);
    }

    public static void ensureFxStarted() throws InterruptedException {
        if (FX_STARTED.compareAndSet(false, true)) {
            CountDownLatch latch = new CountDownLatch(1);
            try {
                Platform.setImplicitExit(false);
                Platform.startup(latch::countDown);
                if (!latch.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("JavaFX Platform.startup timeout");
                }
            } catch (IllegalStateException alreadyRunning) {
                // Toolkit đã chạy sẵn trong JVM
            }
        }
    }

    public static void runOnFxThreadAndWait(FxThrowingRunnable action) throws Exception {
        ensureFxStarted();
        if (Platform.isFxApplicationThread()) {
            try {
                action.run();
            } catch (Exception ex) {
                throw ex;
            } catch (Throwable t) {
                throw new RuntimeException(t);
            }
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> err = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                err.set(t);
            } finally {
                latch.countDown();
            }
        });
        if (!latch.await(15, TimeUnit.SECONDS)) {
            throw new AssertionError("Timeout chạy tác vụ trên JavaFX Application Thread");
        }
        if (err.get() != null) {
            if (err.get() instanceof Exception ex) {
                throw ex;
            }
            if (err.get() instanceof Error e) {
                throw e;
            }
            throw new RuntimeException(err.get());
        }
    }

    public ClientConfig clientConfig() {
        return new ClientConfig("127.0.0.1", serverPort, 5000);
    }

    public Path clientConfigPath() {
        return clientConfigPath;
    }

    public int serverPort() {
        return serverPort;
    }

    public Path cleanRoomDir() {
        return cleanRoomDir;
    }

    public DbConnectionFactory db() {
        return db;
    }

    public LocalSmtpLoopback smtpLoopback() {
        return smtpLoopback;
    }

    public ServerConfig baseServerConfig() {
        return baseConfig;
    }

    public String queryScalar(String sql, Object... args) throws SQLException {
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    public void execSql(String sql, Object... args) throws SQLException {
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            ps.executeUpdate();
        }
    }

    public void clearLogsForNewScenario(String scenarioName) {
        traceLines.clear();
        networkLines.clear();
        activeSceneForDiagnostics = null;
        trace("START scenario=" + scenarioName);
    }

    public void setActiveSceneForDiagnostics(Scene scene) {
        this.activeSceneForDiagnostics = scene;
    }

    public void trace(String step) {
        traceLines.add(Instant.now() + " | " + redactSecrets(step));
    }

    public void recordNetwork(String direction, String rawLine) {
        networkLines.add(Instant.now() + " | " + direction + " | " + redactSecrets(rawLine));
    }

    public String redactSecrets(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        String out = SECRET_JSON_FIELD.matcher(input).replaceAll("\"$1\":\"***\"");
        out = BEARER_PATTERN.matcher(out).replaceAll("Bearer ***");
        out = replaceLiteralSecret(out, baseConfig.db().password());
        out = replaceLiteralSecret(out, baseConfig.mail().senderPassword());
        out = replaceLiteralSecret(out, baseConfig.llm().apiKey());
        out = replaceLiteralSecret(out, baseConfig.securityKekSecret());
        return out;
    }

    private static String replaceLiteralSecret(String text, String secret) {
        if (secret == null || secret.isBlank()) {
            return text;
        }
        return text.replace(secret, "***");
    }

    public Path dumpFailureArtifacts(String scenarioName, Throwable failure) {
        String safeName = scenarioName.replaceAll("[^A-Za-z0-9._-]", "_");
        Path outDir = Path.of("target", "e2e-artifacts", safeName);
        try {
            Files.createDirectories(outDir);
            StringBuilder md = new StringBuilder("# E2E Failure Trace: ").append(safeName).append("\n\n");
            md.append("- Failure: `").append(failure == null ? "none" : redactSecrets(failure.toString())).append("`\n");
            md.append("- Server port: ").append(serverPort).append("\n\n## Timeline\n");
            for (String line : traceLines) {
                md.append("- ").append(line).append('\n');
            }
            Files.writeString(outDir.resolve("trace.md"), md.toString(), StandardCharsets.UTF_8);
            Files.writeString(outDir.resolve("network-transcript.ndjson"),
                    String.join("\n", networkLines) + "\n", StandardCharsets.UTF_8);
            if (Files.isRegularFile(serverStdoutFile)) {
                String stdout = new String(Files.readAllBytes(serverStdoutFile), StandardCharsets.UTF_8);
                Files.writeString(outDir.resolve("server-stdout.log"), redactSecrets(stdout), StandardCharsets.UTF_8);
            }
            if (Files.isRegularFile(serverStderrFile)) {
                String stderr = new String(Files.readAllBytes(serverStderrFile), StandardCharsets.UTF_8);
                Files.writeString(outDir.resolve("server-stderr.log"), redactSecrets(stderr), StandardCharsets.UTF_8);
            }
            Scene scene = activeSceneForDiagnostics;
            if (scene != null) {
                captureSceneSnapshot(scene, outDir.resolve("ui-failure.png"), outDir.resolve("ui-node-tree.txt"));
            }
        } catch (Exception ignored) {
        }
        return outDir;
    }

    public void captureSceneEvidence(Scene scene, String fileName) {
        Path outDir = Path.of("target", "e2e-artifacts", "ui-smoke");
        try {
            Files.createDirectories(outDir);
            captureSceneSnapshot(scene, outDir.resolve(fileName), outDir.resolve(fileName + ".nodes.txt"));
        } catch (Exception ignored) {
        }
    }

    public void captureSceneEvidence(Scene scene, Path pngOut, Path treeOut) throws Exception {
        if (pngOut.getParent() != null) {
            Files.createDirectories(pngOut.getParent());
        }
        if (treeOut != null && treeOut.getParent() != null) {
            Files.createDirectories(treeOut.getParent());
        }
        captureSceneSnapshot(scene, pngOut, treeOut);
    }

    private static void captureSceneSnapshot(Scene scene, Path pngOut, Path treeOut) throws Exception {
        runOnFxThreadAndWait(() -> {
            Parent root = scene.getRoot();
            if (root != null) {
                root.applyCss();
                root.layout();
            }
            WritableImage fxImg = scene.snapshot(null);
            int w = Math.max(1, (int) fxImg.getWidth());
            int h = Math.max(1, (int) fxImg.getHeight());
            BufferedImage bImg = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            PixelReader pr = fxImg.getPixelReader();
            int[] buf = new int[w * h];
            pr.getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), buf, 0, w);
            bImg.setRGB(0, 0, w, h, buf, 0, w);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(bImg, "png", baos);
            Files.write(pngOut, baos.toByteArray());

            if (treeOut != null) {
                StringBuilder tree = new StringBuilder();
                if (root != null) {
                    dumpNodeTree(root, 0, tree);
                }
                Files.writeString(treeOut, tree.toString(), StandardCharsets.UTF_8);
            }
        });
    }

    private static void dumpNodeTree(Node node, int depth, StringBuilder sb) {
        sb.append("  ".repeat(depth))
                .append(node.getClass().getSimpleName())
                .append(node.getId() != null ? "#" + node.getId() : "")
                .append(node.getStyleClass().isEmpty() ? "" : "." + String.join(".", node.getStyleClass()))
                .append('\n');
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                dumpNodeTree(child, depth + 1, sb);
            }
        }
    }

    @Override
    public void close() {
        try {
            if (serverProcess != null && serverProcess.isAlive()) {
                serverProcess.destroy();
                if (!serverProcess.waitFor(5, TimeUnit.SECONDS)) {
                    serverProcess.destroyForcibly();
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            if (serverProcess != null) {
                serverProcess.destroyForcibly();
            }
        }
        if (mockLlmServer != null) {
            mockLlmServer.stop(0);
        }
        if (smtpLoopback != null) {
            smtpLoopback.close();
        }
        try (var walk = Files.walk(cleanRoomDir)) {
            List<Path> paths = walk.sorted((a, b) -> b.getNameCount() - a.getNameCount()).toList();
            for (Path p : paths) {
                Files.deleteIfExists(p);
            }
        } catch (IOException ignored) {
        }
        try {
            String pinnedHost = pinHost(baseConfig.db().host());
            DbConnectionFactory postgresAdmin = new DbConnectionFactory(
                    new ServerConfig.DbConfig(pinnedHost, baseConfig.db().port(), "postgres",
                            baseConfig.db().username(), baseConfig.db().password()));
            try (Connection c = postgresAdmin.getConnection(); var st = c.createStatement()) {
                st.execute("DROP DATABASE IF EXISTS " + E2E_DB_NAME + " WITH (FORCE)");
            }
        } catch (Exception ignored) {
        }
    }

    private static String pinHost(String host) {
        return "localhost".equalsIgnoreCase(host) ? "127.0.0.1" : host;
    }
}
