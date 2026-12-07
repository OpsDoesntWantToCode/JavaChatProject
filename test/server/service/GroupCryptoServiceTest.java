package server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Base64;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import server.config.ServerConfig;
import server.service.GroupCryptoService.EncryptedPayload;

class GroupCryptoServiceTest {
    private static ServerConfig configWithKek(byte fillByte) {
        byte[] key = new byte[32];
        java.util.Arrays.fill(key, fillByte);
        String b64 = Base64.getEncoder().encodeToString(key);
        return new ServerConfig(
                8888,
                new ServerConfig.DbConfig("localhost", 5432, "java_chat_test", "postgres", ""),
                new ServerConfig.MailConfig("smtp.gmail.com", 587, true, true, "", ""),
                new ServerConfig.LlmConfig("https://api.example.com/v1/chat/completions", "", "default"),
                b64
        );
    }

    @Test
    void wrapUnwrapAndAesGcmRoundTrip() {
        GroupCryptoService crypto = new GroupCryptoService(configWithKek((byte) 0x2A));
        String wrapped = crypto.generateWrappedDek();
        SecretKey dek = crypto.unwrapDek(wrapped);

        String msg = "Xin chào nhóm Đồ Án Java 21 — Tiếng Việt có dấu!";
        EncryptedPayload p1 = crypto.encrypt(dek, 10L, msg);
        EncryptedPayload p2 = crypto.encrypt(dek, 10L, msg);

        assertEquals(16, p1.ivBase64().length());
        assertNotEquals(p1.ivBase64(), p2.ivBase64());
        assertNotEquals(msg, p1.ciphertextBase64());
        assertEquals(msg, crypto.decrypt(dek, 10L, p1.ciphertextBase64(), p1.ivBase64()));

        // Sai groupId AAD hoặc sai KEK đều giải mã thất bại
        assertThrows(ServiceException.class,
                () -> crypto.decrypt(dek, 99L, p1.ciphertextBase64(), p1.ivBase64()));
        GroupCryptoService wrongKek = new GroupCryptoService(configWithKek((byte) 0x55));
        assertThrows(ServiceException.class, () -> wrongKek.unwrapDek(wrapped));
    }
}
