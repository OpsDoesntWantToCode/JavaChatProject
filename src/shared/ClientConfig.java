package shared;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * Cấu hình kết nối TCP Socket cho Admin Client và User Client.
 * Chỉ chứa thông số nối Server (host, port, timeout), tuyệt đối không chứa bí mật CSDL/SMTP/LLM.
 */
public record ClientConfig(
        String host,
        int port,
        int connectTimeoutMs
) {
    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 8888;
    public static final int DEFAULT_CONNECT_TIMEOUT_MS = 5000;

    private static final String DEFAULT_FILE = "client.properties";
    private static final Logger LOGGER = Logger.getLogger(ClientConfig.class.getName());

    public static ClientConfig load() {
        String customPath = System.getProperty("client.config");
        if (customPath != null && !customPath.isBlank()) {
            Path path = Path.of(customPath.trim());
            if (!Files.isRegularFile(path)) {
                throw new IllegalArgumentException("Không tìm thấy tệp cấu hình client: " + path);
            }
            return load(path);
        }

        Path defaultPath = Path.of(DEFAULT_FILE);
        if (Files.isRegularFile(defaultPath)) {
            return load(defaultPath);
        }

        LOGGER.warning("Không tìm thấy client.properties, sử dụng cấu hình mặc định "
                + DEFAULT_HOST + ":" + DEFAULT_PORT);
        return new ClientConfig(DEFAULT_HOST, DEFAULT_PORT, DEFAULT_CONNECT_TIMEOUT_MS);
    }

    public static ClientConfig load(Path path) {
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Không thể đọc tệp cấu hình client: " + path, e);
        }

        String host = props.getProperty("server.host", DEFAULT_HOST).trim();
        if (host.isEmpty()) {
            host = DEFAULT_HOST;
        }

        int port = parsePositiveInt(
                props.getProperty("server.port", String.valueOf(DEFAULT_PORT)),
                "server.port",
                1,
                65535
        );
        int timeoutMs = parsePositiveInt(
                props.getProperty("connect.timeout.ms", String.valueOf(DEFAULT_CONNECT_TIMEOUT_MS)),
                "connect.timeout.ms",
                1,
                Integer.MAX_VALUE
        );
        return new ClientConfig(host, port, timeoutMs);
    }

    private static int parsePositiveInt(String raw, String key, int min, int max) {
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < min || value > max) {
                throw new IllegalArgumentException(key + " nằm ngoài khoảng [" + min + ".." + max + "]: " + value);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " không phải số nguyên hợp lệ: " + raw, e);
        }
    }
}
