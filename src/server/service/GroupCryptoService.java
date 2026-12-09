package server.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import server.config.ServerConfig;

/**
 * Dịch vụ mã hóa nhóm phía Server bằng AES-256-GCM (DEK riêng từng nhóm bọc bởi KEK qua AESWrap).
 * Mỗi tin nhắn sinh IV 12-byte ngẫu nhiên (Base64 đúng 16 ký tự khớp {@code chk_group_message_iv}).
 */
public final class GroupCryptoService {
    private static final String AES = "AES";
    private static final String AES_GCM = "AES/GCM/NoPadding";
    private static final String AES_WRAP = "AESWrap";
    private static final int DEK_BITS = 256;
    private static final int IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final ServerConfig config;
    private final SecureRandom random = new SecureRandom();

    public GroupCryptoService(ServerConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    public record EncryptedPayload(String ciphertextBase64, String ivBase64) {
    }

    public String generateWrappedDek() {
        try {
            KeyGenerator kg = KeyGenerator.getInstance(AES);
            kg.init(DEK_BITS, random);
            SecretKey dek = kg.generateKey();
            Cipher wrapper = Cipher.getInstance(AES_WRAP);
            wrapper.init(Cipher.WRAP_MODE, loadKek());
            byte[] wrapped = wrapper.wrap(dek);
            return Base64.getEncoder().encodeToString(wrapped);
        } catch (GeneralSecurityException ex) {
            throw new ServiceException("Không thể khởi tạo khóa mã hóa nhóm.", ex);
        } catch (RuntimeException ex) {
            throw new ServiceException("Máy chủ chưa cấu hình khóa mã hóa KEK hợp lệ.", ex);
        }
    }

    public SecretKey unwrapDek(String wrappedDekBase64) {
        if (wrappedDekBase64 == null || wrappedDekBase64.isBlank()) {
            throw new ServiceException("Thiếu khóa mã hóa của nhóm.");
        }
        try {
            byte[] wrapped = Base64.getDecoder().decode(wrappedDekBase64);
            Cipher unwrapper = Cipher.getInstance(AES_WRAP);
            unwrapper.init(Cipher.UNWRAP_MODE, loadKek());
            return (SecretKey) unwrapper.unwrap(wrapped, AES, Cipher.SECRET_KEY);
        } catch (IllegalStateException ex) {
            throw new ServiceException("Máy chủ chưa cấu hình khóa mã hóa KEK hợp lệ.", ex);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new ServiceException("Không thể giải mã khóa nhóm.", ex);
        }
    }

    public EncryptedPayload encrypt(SecretKey dek, long groupId, String plaintext) {
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.ENCRYPT_MODE, dek, new GCMParameterSpec(GCM_TAG_BITS, iv));
            cipher.updateAAD(groupAad(groupId));
            byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return new EncryptedPayload(
                    Base64.getEncoder().encodeToString(ct),
                    Base64.getEncoder().encodeToString(iv)
            );
        } catch (GeneralSecurityException ex) {
            throw new ServiceException("Không thể mã hóa tin nhắn nhóm.", ex);
        }
    }

    public String decrypt(SecretKey dek, long groupId, String ciphertextBase64, String ivBase64) {
        try {
            byte[] ct = Base64.getDecoder().decode(ciphertextBase64);
            byte[] iv = Base64.getDecoder().decode(ivBase64);
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.DECRYPT_MODE, dek, new GCMParameterSpec(GCM_TAG_BITS, iv));
            cipher.updateAAD(groupAad(groupId));
            byte[] pt = cipher.doFinal(ct);
            return new String(pt, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new ServiceException("Không thể giải mã tin nhắn nhóm.", ex);
        }
    }

    private SecretKey loadKek() {
        return new SecretKeySpec(config.decodeKekKeyBytes(), AES);
    }

    private static byte[] groupAad(long groupId) {
        return ByteBuffer.allocate(Long.BYTES).putLong(groupId).array();
    }
}
