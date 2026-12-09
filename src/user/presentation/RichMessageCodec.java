package user.presentation;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Bộ mã hóa/giải mã tin nhắn giàu nội dung (Reply + Ảnh nén + Chữ)
 * tương thích ngược 100% với cột content 64 KB hiện có của DB và nhóm mã hóa AES-GCM.
 */
public final class RichMessageCodec {
    public static final String PREFIX = "::JC1::";
    public static final int MAX_ENCODED_UTF8_BYTES = 44_000;
    public static final int MAX_IMAGE_BASE64_BYTES = 38_000;

    private static final int MAX_SENDER_LEN = 60;
    private static final int MAX_PREVIEW_LEN = 120;
    private static final int MAX_FILENAME_LEN = 64;
    private static final int MAX_IMAGE_DIM = 4096;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private RichMessageCodec() {}

    public record ReplyRef(
            String messageId,
            String senderName,
            String preview
    ) {}

    public record ImagePayload(
            String mime,
            int width,
            int height,
            int byteSize,
            String fileName,
            String base64
    ) {}

    public record RichMessage(
            String text,
            ReplyRef reply,
            ImagePayload image
    ) {
        public boolean hasReply() {
            return reply != null && reply.messageId() != null && !reply.messageId().isBlank();
        }

        public boolean hasImage() {
            return image != null && image.base64() != null && !image.base64().isBlank();
        }
    }

    private static final class WireEnvelope {
        int v = 1;
        String t;
        WireReply r;
        WireImage i;
    }

    private static final class WireReply {
        String id;
        String a;
        String p;
    }

    private static final class WireImage {
        String m;
        int w;
        int h;
        int s;
        String n;
        String d;
    }

    public static String encode(RichMessage msg) {
        if (msg == null) {
            throw new IllegalArgumentException("Tin nhắn không hợp lệ.");
        }
        String text = msg.text() != null ? msg.text() : "";
        boolean hasReply = msg.hasReply();
        boolean hasImage = msg.hasImage();

        if (!hasReply && !hasImage) {
            if (text.getBytes(StandardCharsets.UTF_8).length > MAX_ENCODED_UTF8_BYTES) {
                throw new IllegalArgumentException("Nội dung tin nhắn vượt quá giới hạn an toàn.");
            }
            return text;
        }

        WireEnvelope env = new WireEnvelope();
        env.v = 1;
        env.t = text.isEmpty() ? null : text;

        if (hasReply) {
            ReplyRef ref = msg.reply();
            WireReply wr = new WireReply();
            wr.id = ref.messageId().trim();
            wr.a = truncate(ref.senderName(), MAX_SENDER_LEN);
            wr.p = truncate(ref.preview(), MAX_PREVIEW_LEN);
            env.r = wr;
        }

        if (hasImage) {
            ImagePayload img = msg.image();
            if (img.base64().length() > MAX_IMAGE_BASE64_BYTES) {
                throw new IllegalArgumentException("Ảnh sau nén vượt quá giới hạn cho phép.");
            }
            WireImage wi = new WireImage();
            wi.m = (img.mime() == null || img.mime().isBlank()) ? "image/jpeg" : img.mime();
            wi.w = Math.max(1, img.width());
            wi.h = Math.max(1, img.height());
            wi.s = Math.max(0, img.byteSize());
            wi.n = truncate(img.fileName(), MAX_FILENAME_LEN);
            wi.d = img.base64();
            env.i = wi;
        }

        String encoded = PREFIX + GSON.toJson(env);
        if (encoded.getBytes(StandardCharsets.UTF_8).length > MAX_ENCODED_UTF8_BYTES) {
            throw new IllegalArgumentException("Tin nhắn kèm tệp vượt quá giới hạn 44 KB.");
        }
        return encoded;
    }

    public static RichMessage decode(String rawContent) {
        if (rawContent == null) {
            return new RichMessage("", null, null);
        }
        if (!rawContent.startsWith(PREFIX)) {
            return new RichMessage(rawContent, null, null);
        }
        String json = rawContent.substring(PREFIX.length());
        try {
            WireEnvelope env = GSON.fromJson(json, WireEnvelope.class);
            if (env == null) {
                return new RichMessage(rawContent, null, null);
            }
            String text = env.t != null ? env.t : "";
            ReplyRef reply = null;
            if (env.r != null && env.r.id != null && !env.r.id.isBlank()) {
                reply = new ReplyRef(
                        env.r.id,
                        env.r.a != null ? env.r.a : "Người dùng",
                        env.r.p != null ? env.r.p : ""
                );
            }
            ImagePayload image = null;
            if (env.i != null && env.i.d != null && !env.i.d.isBlank()
                    && env.i.d.length() <= MAX_IMAGE_BASE64_BYTES && isValidBase64(env.i.d)) {
                int safeW = (env.i.w > 0 && env.i.w <= MAX_IMAGE_DIM) ? env.i.w : 0;
                int safeH = (env.i.h > 0 && env.i.h <= MAX_IMAGE_DIM) ? env.i.h : 0;
                int safeSize = Math.max(0, Math.min(env.i.s, MAX_IMAGE_BASE64_BYTES));
                image = new ImagePayload(
                        env.i.m != null ? env.i.m : "image/jpeg",
                        safeW,
                        safeH,
                        safeSize,
                        ImageAttachmentCodec.sanitizeFileName(env.i.n),
                        env.i.d
                );
            }
            return new RichMessage(text, reply, image);
        } catch (JsonSyntaxException ex) {
            return new RichMessage(rawContent, null, null);
        }
    }

    private static boolean isValidBase64(String raw) {
        try {
            byte[] decoded = Base64.getDecoder().decode(raw);
            return decoded.length > 0;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public static String toPreviewText(String rawContent) {
        RichMessage msg = decode(rawContent);
        String cleanText = stripInlineMarkdown(msg.text()).replaceAll("\\s+", " ").trim();
        if (msg.hasImage() && !cleanText.isEmpty()) {
            return "📷 " + cleanText;
        }
        if (msg.hasImage()) {
            return "📷 Hình ảnh";
        }
        if (msg.hasReply() && cleanText.isEmpty()) {
            return "↩ Đã trả lời tin nhắn";
        }
        return cleanText;
    }

    private static String stripInlineMarkdown(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return text
                .replaceAll("\\*\\*(.+?)\\*\\*", "$1")
                .replaceAll("`([^`]+?)`", "$1")
                .replaceAll("(?<!\\*)\\*(?!\\*)([^*]+?)(?<!\\*)\\*(?!\\*)", "$1");
    }

    public static String toSearchableText(String rawContent) {
        RichMessage msg = decode(rawContent);
        StringBuilder sb = new StringBuilder();
        if (msg.text() != null && !msg.text().isBlank()) {
            sb.append(msg.text());
        }
        if (msg.hasImage() && msg.image().fileName() != null && !msg.image().fileName().isBlank()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(msg.image().fileName());
        }
        if (msg.hasReply() && msg.reply().preview() != null && !msg.reply().preview().isBlank()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(msg.reply().preview());
        }
        return sb.toString();
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return "";
        String cleaned = s.replaceAll("\\s+", " ").trim();
        if (cleaned.length() <= maxLen) return cleaned;
        return cleaned.substring(0, Math.max(0, maxLen - 1)) + "…";
    }
}
