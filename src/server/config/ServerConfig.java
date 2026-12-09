package server.config;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Objects;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * Cấu hình phía Server đọc từ tệp {@code server.properties} (hoặc {@code -Dserver.config}).
 * Tập trung toàn bộ thông số mạng, PostgreSQL, SMTP, LLM API và KEK AES-GCM;
 * che toàn bộ bí mật trong {@code toString()}.
 */
public record ServerConfig(
        int serverPort,
        DbConfig db,
        MailConfig mail,
        LlmConfig llm,
        String securityKekSecret
) {
    public static final int DEFAULT_PORT = 8888;
    public static final String DEFAULT_CONFIG_PROPERTY = "server.config";
    private static final String DEFAULT_FILE = "server.properties";
    private static final String PLACEHOLDER_KEK = "your_base64_encoded_256bit_kek_key_here";
    private static final Logger LOGGER = Logger.getLogger(ServerConfig.class.getName());

    public ServerConfig {
        validatePort(serverPort, "server.port");
        Objects.requireNonNull(db, "db");
        Objects.requireNonNull(mail, "mail");
        Objects.requireNonNull(llm, "llm");
        securityKekSecret = securityKekSecret == null ? "" : securityKekSecret.trim();
    }

    /** Cấu hình kết nối PostgreSQL qua pgJDBC. */
    public record DbConfig(String host, int port, String name, String username, String password) {
        public static final String DEFAULT_HOST = "localhost";
        public static final int DEFAULT_PORT = 5432;
        public static final String DEFAULT_NAME = "java_chat_db";
        public static final String DEFAULT_USERNAME = "postgres";

        public DbConfig {
            host = requireNonBlank(host, "db.host");
            validatePort(port, "db.port");
            name = requireNonBlank(name, "db.name");
            username = requireNonBlank(username, "db.username");
            password = password == null ? "" : password;
        }

        public String jdbcUrl() {
            return "jdbc:postgresql://" + host + ":" + port + "/" + name;
        }

        @Override
        public String toString() {
            return "DbConfig[host=" + host + ", port=" + port + ", name=" + name
                    + ", username=" + username + ", password=" + maskSecret(password) + "]";
        }
    }

    /** Cấu hình gửi email SMTP (Jakarta Mail). */
    public record MailConfig(
            String smtpHost,
            int smtpPort,
            boolean smtpAuth,
            boolean starttlsEnable,
            String senderEmail,
            String senderPassword
    ) {
        public static final String DEFAULT_SMTP_HOST = "smtp.gmail.com";
        public static final int DEFAULT_SMTP_PORT = 587;

        public MailConfig {
            smtpHost = requireNonBlank(smtpHost, "mail.smtp.host");
            validatePort(smtpPort, "mail.smtp.port");
            senderEmail = senderEmail == null ? "" : senderEmail.trim();
            senderPassword = senderPassword == null ? "" : senderPassword;
        }

        @Override
        public String toString() {
            return "MailConfig[smtpHost=" + smtpHost + ", smtpPort=" + smtpPort
                    + ", smtpAuth=" + smtpAuth + ", starttlsEnable=" + starttlsEnable
                    + ", senderEmail=" + senderEmail + ", senderPassword=" + maskSecret(senderPassword) + "]";
        }
    }

    /** Cấu hình API LLM qua HttpClient (OpenAI Chat Completions format). */
    public record LlmConfig(String apiUrl, String apiKey, String model) {
        public static final String DEFAULT_API_URL = "https://api.example.com/v1/chat/completions";
        public static final String DEFAULT_MODEL = "default-model";

        public LlmConfig {
            apiUrl = validateHttpUrl(apiUrl, "llm.api.url");
            apiKey = apiKey == null ? "" : apiKey.trim();
            model = (model == null || model.isBlank()) ? DEFAULT_MODEL : model.trim();
        }

        @Override
        public String toString() {
            return "LlmConfig[apiUrl=" + apiUrl + ", apiKey=" + maskSecret(apiKey) + ", model=" + model + "]";
        }
    }

    /**
     * Nạp cấu hình theo thứ tự: {@code -Dserver.config=<path>} -> {@code ./server.properties}
     * -> mặc định khi tệp chưa được tạo.
     */
    public static ServerConfig load() {
        String customPath = System.getProperty(DEFAULT_CONFIG_PROPERTY);
        if (customPath != null && !customPath.isBlank()) {
            Path path = Path.of(customPath.trim());
            if (!Files.isRegularFile(path)) {
                throw new IllegalArgumentException("Không tìm thấy tệp cấu hình server: " + path);
            }
            return load(path);
        }

        Path defaultPath = Path.of(DEFAULT_FILE);
        if (Files.isRegularFile(defaultPath)) {
            return load(defaultPath);
        }

        Path jarSibling = resolveJarSibling(DEFAULT_FILE);
        if (jarSibling != null && Files.isRegularFile(jarSibling)) {
            return load(jarSibling);
        }

        LOGGER.warning("Không tìm thấy server.properties, sử dụng cấu hình mặc định (cổng " + DEFAULT_PORT + ")");
        return defaults();
    }

    private static Path resolveJarSibling(String fileName) {
        try {
            var codeSource = ServerConfig.class.getProtectionDomain().getCodeSource();
            if (codeSource == null || codeSource.getLocation() == null) {
                return null;
            }
            Path location = Path.of(codeSource.getLocation().toURI());
            if (Files.isRegularFile(location)) {
                Path parent = location.getParent();
                return parent == null ? null : parent.resolve(fileName);
            }
        } catch (URISyntaxException | SecurityException | IllegalArgumentException ignored) {
        }
        return null;
    }

    private static String validateHttpUrl(String raw, String key) {
        String value = requireNonBlank(raw, key);
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            if ((!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || uri.getHost() == null || uri.getHost().isBlank()) {
                throw new IllegalArgumentException(key + " phải là URL http/https hợp lệ: " + value);
            }
            return value;
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(key + " không phải URL hợp lệ: " + value, ex);
        }
    }

    /** Đọc và kiểm tra cấu hình từ đường dẫn {@code .properties} mã hóa UTF-8. */
    public static ServerConfig load(Path path) {
        Objects.requireNonNull(path, "path");
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (IOException ex) {
            throw new UncheckedIOException("Không thể đọc tệp cấu hình server: " + path, ex);
        }

        int serverPort = parsePort(props.getProperty("server.port", String.valueOf(DEFAULT_PORT)), "server.port");

        DbConfig db = new DbConfig(
                propOrDefault(props, "db.host", DbConfig.DEFAULT_HOST),
                parsePort(props.getProperty("db.port", String.valueOf(DbConfig.DEFAULT_PORT)), "db.port"),
                propOrDefault(props, "db.name", DbConfig.DEFAULT_NAME),
                propOrDefault(props, "db.username", DbConfig.DEFAULT_USERNAME),
                props.getProperty("db.password", "")
        );

        MailConfig mail = new MailConfig(
                propOrDefault(props, "mail.smtp.host", MailConfig.DEFAULT_SMTP_HOST),
                parsePort(props.getProperty("mail.smtp.port", String.valueOf(MailConfig.DEFAULT_SMTP_PORT)), "mail.smtp.port"),
                parseStrictBoolean(props.getProperty("mail.smtp.auth", "true"), "mail.smtp.auth"),
                parseStrictBoolean(props.getProperty("mail.smtp.starttls.enable", "true"), "mail.smtp.starttls.enable"),
                props.getProperty("mail.sender.email", ""),
                props.getProperty("mail.sender.password", "")
        );

        LlmConfig llm = new LlmConfig(
                propOrDefault(props, "llm.api.url", LlmConfig.DEFAULT_API_URL),
                props.getProperty("llm.api.key", ""),
                propOrDefault(props, "llm.model", LlmConfig.DEFAULT_MODEL)
        );

        String kek = props.getProperty("security.kek.secret", "");
        return new ServerConfig(serverPort, db, mail, llm, kek);
    }

    /** Trả về cấu hình mặc định phục vụ khởi chạy tối thiểu hoặc unit test. */
    public static ServerConfig defaults() {
        return new ServerConfig(
                DEFAULT_PORT,
                new DbConfig(DbConfig.DEFAULT_HOST, DbConfig.DEFAULT_PORT, DbConfig.DEFAULT_NAME, DbConfig.DEFAULT_USERNAME, ""),
                new MailConfig(MailConfig.DEFAULT_SMTP_HOST, MailConfig.DEFAULT_SMTP_PORT, true, true, "", ""),
                new LlmConfig(LlmConfig.DEFAULT_API_URL, "", LlmConfig.DEFAULT_MODEL),
                ""
        );
    }

    /**
     * Giải mã KEK 256-bit (32 byte) từ Base64 để dùng cho AES-GCM / AESWrap.
     * Chỉ kiểm tra khi phân hệ mã hóa cần đến khóa thay vì chặn lúc khởi động server.
     */
    public byte[] decodeKekKeyBytes() {
        if (securityKekSecret.isBlank() || PLACEHOLDER_KEK.equals(securityKekSecret)) {
            throw new IllegalStateException("Chưa cấu hình khóa security.kek.secret (256-bit Base64) hợp lệ trong server.properties");
        }
        final byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(securityKekSecret);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("security.kek.secret không đúng định dạng Base64", ex);
        }
        if (decoded.length != 32) {
            throw new IllegalArgumentException(
                    "security.kek.secret phải đúng 256-bit (32 byte), nhận được " + decoded.length + " byte");
        }
        return decoded;
    }

    @Override
    public String toString() {
        return "ServerConfig[serverPort=" + serverPort + ", db=" + db + ", mail=" + mail
                + ", llm=" + llm + ", securityKekSecret=" + maskSecret(securityKekSecret) + "]";
    }

    private static String propOrDefault(Properties props, String key, String defaultValue) {
        String value = props.getProperty(key);
        if (value == null) {
            return defaultValue;
        }
        return value.trim();
    }

    private static String requireNonBlank(String value, String key) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(key + " không được để trống");
        }
        return value.trim();
    }

    private static int parsePort(String raw, String key) {
        try {
            int port = Integer.parseInt(raw.trim());
            validatePort(port, key);
            return port;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(key + " không phải số nguyên hợp lệ: " + raw, ex);
        }
    }

    private static void validatePort(int port, String key) {
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException(key + " phải nằm trong khoảng [1..65535]: " + port);
        }
    }

    private static boolean parseStrictBoolean(String raw, String key) {
        String normalized = raw == null ? "" : raw.trim().toLowerCase();
        if ("true".equals(normalized)) {
            return true;
        }
        if ("false".equals(normalized)) {
            return false;
        }
        throw new IllegalArgumentException(key + " phải là true hoặc false: " + raw);
    }

    private static String maskSecret(String secret) {
        return (secret == null || secret.isEmpty()) ? "<unset>" : "***";
    }
}
