package shared;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử đọc cấu hình ClientConfig từ tệp client.properties và fallback mặc định.
 */
class ClientConfigTest {

    @Test
    void loadsCustomPropertiesFile(@TempDir Path tempDir) throws IOException {
        Path cfg = tempDir.resolve("client.properties");
        Files.writeString(cfg, """
                server.host=192.168.1.50
                server.port=9090
                connect.timeout.ms=2500
                """, StandardCharsets.UTF_8);

        ClientConfig loaded = ClientConfig.load(cfg);
        assertEquals("192.168.1.50", loaded.host());
        assertEquals(9090, loaded.port());
        assertEquals(2500, loaded.connectTimeoutMs());
    }

    @Test
    void rejectsOutOfRangePort(@TempDir Path tempDir) throws IOException {
        Path cfg = tempDir.resolve("bad.properties");
        Files.writeString(cfg, "server.port=70000\n", StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class, () -> ClientConfig.load(cfg));
    }

    @Test
    void rejectsMissingExplicitSystemPropertyPath(@TempDir Path tempDir) {
        String missing = tempDir.resolve("nonexistent.properties").toString();
        String previous = System.getProperty("client.config");
        System.setProperty("client.config", missing);
        try {
            assertThrows(IllegalArgumentException.class, ClientConfig::load);
        } finally {
            if (previous == null) {
                System.clearProperty("client.config");
            } else {
                System.setProperty("client.config", previous);
            }
        }
    }
}
