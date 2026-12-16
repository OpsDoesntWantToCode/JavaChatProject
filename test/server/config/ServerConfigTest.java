package server.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử đọc, kiểm tra hợp lệ, che bí mật và giải mã KEK của {@link ServerConfig}.
 */
class ServerConfigTest {

    @Test
    void loadsAllSectionsFromPropertiesFile(@TempDir Path tempDir) throws IOException {
        byte[] rawKek = new byte[32];
        for (int i = 0; i < rawKek.length; i++) {
            rawKek[i] = (byte) (i + 1);
        }
        String kekBase64 = Base64.getEncoder().encodeToString(rawKek);

        Path cfg = tempDir.resolve("server.properties");
        Files.writeString(cfg, """
                server.port=9095
                db.host=127.0.0.1
                db.port=5433
                db.name=chat_prod
                db.username=chat_srv
                db.password=super_secret_db_pw
                mail.smtp.host=smtp.example.org
                mail.smtp.port=465
                mail.smtp.auth=false
                mail.smtp.starttls.enable=true
                mail.sender.email=noreply@example.org
                mail.sender.password=super_secret_mail_pw
                llm.api.url=https://llm.local/v1/chat/completions
                llm.api.key=sk-secret-llm-token
                llm.model=gpt-test
                security.kek.secret=%s
                """.formatted(kekBase64), StandardCharsets.UTF_8);

        ServerConfig loaded = ServerConfig.load(cfg);

        assertEquals(9095, loaded.serverPort());
        assertEquals("127.0.0.1", loaded.db().host());
        assertEquals(5433, loaded.db().port());
        assertEquals("chat_prod", loaded.db().name());
        assertEquals("chat_srv", loaded.db().username());
        assertEquals("super_secret_db_pw", loaded.db().password());
        assertEquals("jdbc:postgresql://127.0.0.1:5433/chat_prod", loaded.db().jdbcUrl());

        assertEquals("smtp.example.org", loaded.mail().smtpHost());
        assertEquals(465, loaded.mail().smtpPort());
        assertFalse(loaded.mail().smtpAuth());
        assertTrue(loaded.mail().starttlsEnable());
        assertEquals("noreply@example.org", loaded.mail().senderEmail());
        assertEquals("super_secret_mail_pw", loaded.mail().senderPassword());

        assertEquals("https://llm.local/v1/chat/completions", loaded.llm().apiUrl());
        assertEquals("sk-secret-llm-token", loaded.llm().apiKey());
        assertEquals("gpt-test", loaded.llm().model());

        assertArrayEquals(rawKek, loaded.decodeKekKeyBytes());

        String summary = loaded.toString();
        assertFalse(summary.contains("super_secret_db_pw"));
        assertFalse(summary.contains("super_secret_mail_pw"));
        assertFalse(summary.contains("sk-secret-llm-token"));
        assertFalse(summary.contains(kekBase64));
    }

    @Test
    void loadsViaExplicitSystemPropertyAndRejectsMissingFile(@TempDir Path tempDir) throws IOException {
        Path cfg = tempDir.resolve("custom-server.properties");
        Files.writeString(cfg, "server.port=7777\n", StandardCharsets.UTF_8);

        String previous = System.getProperty(ServerConfig.DEFAULT_CONFIG_PROPERTY);
        System.setProperty(ServerConfig.DEFAULT_CONFIG_PROPERTY, cfg.toString());
        try {
            assertEquals(7777, ServerConfig.load().serverPort());

            System.setProperty(ServerConfig.DEFAULT_CONFIG_PROPERTY, tempDir.resolve("missing.properties").toString());
            assertThrows(IllegalArgumentException.class, ServerConfig::load);
        } finally {
            if (previous == null) {
                System.clearProperty(ServerConfig.DEFAULT_CONFIG_PROPERTY);
            } else {
                System.setProperty(ServerConfig.DEFAULT_CONFIG_PROPERTY, previous);
            }
        }
    }

    @Test
    void rejectsInvalidPortsAndBlankDbFields(@TempDir Path tempDir) throws IOException {
        Path badServerPort = tempDir.resolve("bad-port.properties");
        Files.writeString(badServerPort, "server.port=70000\n", StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> ServerConfig.load(badServerPort));

        Path badDbPort = tempDir.resolve("bad-db-port.properties");
        Files.writeString(badDbPort, "db.port=0\n", StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> ServerConfig.load(badDbPort));

        Path blankDbName = tempDir.resolve("blank-db.properties");
        Files.writeString(blankDbName, "db.name=   \n", StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> ServerConfig.load(blankDbName));
    }

    @Test
    void validatesKekFormatAndLength(@TempDir Path tempDir) throws IOException {
        Path placeholderCfg = tempDir.resolve("placeholder-kek.properties");
        Files.writeString(placeholderCfg,
                "security.kek.secret=your_base64_encoded_256bit_kek_key_here\n",
                StandardCharsets.UTF_8);
        ServerConfig placeholder = ServerConfig.load(placeholderCfg);
        assertThrows(IllegalStateException.class, placeholder::decodeKekKeyBytes);

        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
        Path shortCfg = tempDir.resolve("short-kek.properties");
        Files.writeString(shortCfg, "security.kek.secret=" + shortKey + "\n", StandardCharsets.UTF_8);
        ServerConfig shortLoaded = ServerConfig.load(shortCfg);
        assertThrows(IllegalArgumentException.class, shortLoaded::decodeKekKeyBytes);

        Path invalidBase64 = tempDir.resolve("invalid-kek.properties");
        Files.writeString(invalidBase64, "security.kek.secret=not!valid!base64\n", StandardCharsets.UTF_8);
        ServerConfig badLoaded = ServerConfig.load(invalidBase64);
        assertThrows(IllegalArgumentException.class, badLoaded::decodeKekKeyBytes);
    }
}
