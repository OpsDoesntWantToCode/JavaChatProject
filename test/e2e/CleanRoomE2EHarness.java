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
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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
final class CleanRoomE2EHarness implements AutoCloseable {
    static final String E2E_DB_NAME = "java_chat_e2e_test";
    private static final Pattern SECRET_JSON_FIELD = Pattern.compile(
            "\"(password|currentPassword|newPassword|apiKey|kek)\"\\s*:\\s*\"([^\"]*)\"");
    private static final AtomicBoolean FX_STARTED = new AtomicBoolean(false);

    private final Path cleanRoomDir;
    private final int serverPort;
    private final DbConnectionFactory db;
    private final ServerConfig.DbConfig baseDb;
    private final HttpServer mockLlmServer;
    private final Process serverProcess;
    private final Path serverStdoutFile;
    private final Path serverStderrFile;
    private final List<String> traceLines = new CopyOnWriteArrayList<>();
    private final List<String> networkLines = new CopyOnWriteArrayList<>();
    private volatile Scene activeSceneForDiagnostics;

    private CleanRoomE2EHarness(
            Path cleanRoomDir,
            int serverPort,
            DbConnectionFactory db,
            ServerConfig.DbConfig baseDb,
            HttpServer mockLlmServer,
            Process serverProcess,
            Path serverStdoutFile,
            Path serverStderrFile) {
        this.cleanRoomDir = cleanRoomDir;
        this.serverPort = serverPort;
        this.db = db;
        this.baseDb = baseDb;
        this.mockLlmServer = mockLlmServer;
        this.serverProcess = serverProcess;
        this.serverStdoutFile = serverStdoutFile;
        this.serverStderrFile = serverStderrFile;
    }

    static CleanRoomE2EHarness start() throws Exception {
        Path serverJar = Path.of("target", "Server.jar");
        Path adminJar = Path.of("target", "Admin.jar");
        Path userJar = Path.of("target", "User.jar");
        if (!Files.isRegularFile(serverJar) || !Files.isRegularFile(adminJar) || !Files.isRegularFile(userJar)) {
            throw new IllegalStateException(
                    "Thiếu Fat JAR trong target/ (Server.jar, Admin.jar, User.jar). Hãy chạy mvn package -DskipTests trước khi chạy E2E.");
        }

        ServerConfig.DbConfig configured = ServerConfig.load().db();
        ServerConfig.DbConfig e2eDbCfg = new ServerConfig.DbConfig(
                configured.host(), configured.port(), E2E_DB_NAME, configured.username(), configured.password());

        resetDatabaseSchemaAndSeed(configured);

        Path cleanRoomDir = Files.createTempDirectory("java-chat-e2e-cleanroom-");
        Files.copy(serverJar, cleanRoomDir.resolve("Server.jar"));
        Files.copy(adminJar, cleanRoomDir.resolve("Admin.jar"));
        Files.copy(userJar, cleanRoomDir.resolve("User.jar"));

        HttpServer llmServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        llmServer.createContext("/v1/chat/completions", exchange -> {
            byte[] body = "{\"choices\":[{\"message\":{\"content\":\"Mình đã nhận được thông tin, sẽ phản hồi bạn sớm nhé!\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        llmServer.start();
        int llmPort = llmServer.getAddress().getPort();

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
                mail.smtp.host=127.0.0.1
                mail.smtp.port=587
                mail.smtp.auth=false
                mail.smtp.starttls.enable=false
                mail.sender.email=e2e-noreply@example.test
                mail.sender.password=
                llm.api.url=http://127.0.0.1:%d/v1/chat/completions
                llm.api.key=e2e-sandbox-key
                llm.model=e2e-sandbox-model
                security.kek.secret=%s
                """.formatted(
                port,
                configured.host(),
                configured.port(),
                E2E_DB_NAME,
                configured.username(),
                configured.password(),
                llmPort,
                kekB64);
        Files.writeString(cleanRoomDir.resolve("server.properties"), serverProps, StandardCharsets.UTF_8);

        String clientProps = """
                server.host=127.0.0.1
                server.port=%d
                connect.timeout.ms=4000
                """.formatted(port);
        Files.writeString(cleanRoomDir.resolve("client.properties"), clientProps, StandardCharsets.UTF_8);

        Path stdoutFile = cleanRoomDir.resolve("server-stdout.log");
        Path stderrFile = cleanRoomDir.resolve("server-stderr.log");
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();

        ProcessBuilder pb = new ProcessBuilder(javaBin, "-Dfile.encoding=UTF-8", "-jar", "Server.jar");
        pb.directory(cleanRoomDir.toFile());
        pb.redirectOutput(stdoutFile.toFile());
        pb.redirectError(stderrFile.toFile());
        Process proc = pb.start();

        CleanRoomE2EHarness harness = new CleanRoomE2EHarness(
                cleanRoomDir, port, new DbConnectionFactory(e2eDbCfg), configured, llmServer, proc, stdoutFile, stderrFile);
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
            harness.trace("Server.jar clean-room started on 127.0.0.1:" + port + " (dir=" + cleanRoomDir + ")");
            return harness;
        } catch (Throwable ex) {
            harness.dumpFailureArtifacts("harness-startup", ex);
            harness.close();
            throw ex;
        }
    }

    private static void resetDatabaseSchemaAndSeed(ServerConfig.DbConfig baseDb) throws Exception {
        String psql = findPsqlExecutable();
        DbConnectionFactory postgresAdmin = new DbConnectionFactory(
                new ServerConfig.DbConfig(baseDb.host(), baseDb.port(), "postgres", baseDb.username(), baseDb.password()));
        try (Connection c = postgresAdmin.getConnection();
             var st = c.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + E2E_DB_NAME + " WITH (FORCE)");
            st.execute("CREATE DATABASE " + E2E_DB_NAME);
        }

        runPsqlFile(psql, baseDb, E2E_DB_NAME, Path.of("script", "database.sql"));
        runPsqlFile(psql, baseDb, E2E_DB_NAME, Path.of("script", "seed_demo.sql"));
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

    static void awaitUntil(BooleanSupplier condition, Duration timeout, String description) throws InterruptedException {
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
            try {
                TimeUnit.MILLISECONDS.sleep(30);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw ex;
            }
        }
        String suffix = lastError == null ? "" : " (lastError=" + lastError.getMessage() + ")";
        throw new AssertionError("Timeout (" + timeout.toMillis() + "ms) chờ: " + description + suffix);
    }

    static void ensureFxStarted() throws InterruptedException {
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

    static void runOnFxThreadAndWait(FxThrowingRunnable action) throws Exception {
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

    ClientConfig clientConfig() {
        return new ClientConfig("127.0.0.1", serverPort, 4000);
    }

    int serverPort() {
        return serverPort;
    }

    Path cleanRoomDir() {
        return cleanRoomDir;
    }

    DbConnectionFactory db() {
        return db;
    }

    String queryScalar(String sql, Object... args) throws SQLException {
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    void execSql(String sql, Object... args) throws SQLException {
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            ps.executeUpdate();
        }
    }

    void clearLogsForNewScenario(String scenarioName) {
        traceLines.clear();
        networkLines.clear();
        activeSceneForDiagnostics = null;
        trace("START scenario=" + scenarioName);
    }

    void setActiveSceneForDiagnostics(Scene scene) {
        this.activeSceneForDiagnostics = scene;
    }

    void trace(String step) {
        traceLines.add(Instant.now() + " | " + step);
    }

    void recordNetwork(String direction, String rawLine) {
        String masked = rawLine == null ? "" : SECRET_JSON_FIELD.matcher(rawLine).replaceAll("\"$1\":\"***\"");
        networkLines.add(Instant.now() + " | " + direction + " | " + masked);
    }

    Path dumpFailureArtifacts(String scenarioName, Throwable failure) {
        String safeName = scenarioName.replaceAll("[^A-Za-z0-9._-]", "_");
        Path outDir = Path.of("target", "e2e-artifacts", safeName);
        try {
            Files.createDirectories(outDir);
            StringBuilder md = new StringBuilder("# E2E Failure Trace: ").append(safeName).append("\n\n");
            md.append("- Failure: `").append(failure == null ? "none" : failure.toString()).append("`\n");
            md.append("- Server port: ").append(serverPort).append("\n\n## Timeline\n");
            for (String line : traceLines) {
                md.append("- ").append(line).append('\n');
            }
            Files.writeString(outDir.resolve("trace.md"), md.toString(), StandardCharsets.UTF_8);
            Files.writeString(outDir.resolve("network-transcript.ndjson"),
                    String.join("\n", networkLines) + "\n", StandardCharsets.UTF_8);
            if (Files.isRegularFile(serverStdoutFile)) {
                Files.copy(serverStdoutFile, outDir.resolve("server-stdout.log"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            if (Files.isRegularFile(serverStderrFile)) {
                Files.copy(serverStderrFile, outDir.resolve("server-stderr.log"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            Scene scene = activeSceneForDiagnostics;
            if (scene != null) {
                captureSceneSnapshot(scene, outDir.resolve("ui-failure.png"), outDir.resolve("ui-node-tree.txt"));
            }
        } catch (Exception ignored) {
        }
        return outDir;
    }

    void captureSceneEvidence(Scene scene, String fileName) {
        Path outDir = Path.of("target", "e2e-artifacts", "ui-smoke");
        try {
            Files.createDirectories(outDir);
            captureSceneSnapshot(scene, outDir.resolve(fileName), outDir.resolve(fileName + ".nodes.txt"));
        } catch (Exception ignored) {
        }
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

            StringBuilder tree = new StringBuilder();
            if (root != null) {
                dumpNodeTree(root, 0, tree);
            }
            Files.writeString(treeOut, tree.toString(), StandardCharsets.UTF_8);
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
        try (var walk = Files.walk(cleanRoomDir)) {
            List<Path> paths = walk.sorted((a, b) -> b.getNameCount() - a.getNameCount()).toList();
            for (Path p : paths) {
                Files.deleteIfExists(p);
            }
        } catch (IOException ignored) {
        }
        try {
            DbConnectionFactory postgresAdmin = new DbConnectionFactory(
                    new ServerConfig.DbConfig(baseDb.host(), baseDb.port(), "postgres", baseDb.username(), baseDb.password()));
            try (Connection c = postgresAdmin.getConnection(); var st = c.createStatement()) {
                st.execute("DROP DATABASE IF EXISTS " + E2E_DB_NAME + " WITH (FORCE)");
            }
        } catch (Exception ignored) {
        }
    }

    @FunctionalInterface
    interface FxThrowingRunnable {
        void run() throws Exception;
    }
}
