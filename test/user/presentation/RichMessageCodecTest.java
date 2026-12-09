package user.presentation;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import user.presentation.RichMessageCodec.ImagePayload;
import user.presentation.RichMessageCodec.ReplyRef;
import user.presentation.RichMessageCodec.RichMessage;

class RichMessageCodecTest {

    @Test
    void plainTextRoundTripDoesNotAddPrefix() {
        RichMessage msg = new RichMessage("Chào cậu nha ☕", null, null);
        String encoded = RichMessageCodec.encode(msg);
        assertEquals("Chào cậu nha ☕", encoded);
        assertFalse(encoded.startsWith(RichMessageCodec.PREFIX));

        RichMessage decoded = RichMessageCodec.decode(encoded);
        assertEquals("Chào cậu nha ☕", decoded.text());
        assertFalse(decoded.hasReply());
        assertFalse(decoded.hasImage());
    }

    @Test
    void replyAndImageRoundTrip() {
        ReplyRef reply = new ReplyRef("101", "Lưu Chí Hải", "Chiều nay 3h qua quán nhé");
        ImagePayload img = new ImagePayload("image/jpeg", 640, 360, 1234, "cafe.jpg", "AQIDBA==");
        RichMessage msg = new RichMessage("Ok luôn!", reply, img);

        String encoded = RichMessageCodec.encode(msg);
        assertTrue(encoded.startsWith(RichMessageCodec.PREFIX));
        assertFalse(encoded.contains("\n"));

        RichMessage decoded = RichMessageCodec.decode(encoded);
        assertEquals("Ok luôn!", decoded.text());
        assertTrue(decoded.hasReply());
        assertEquals("101", decoded.reply().messageId());
        assertEquals("Lưu Chí Hải", decoded.reply().senderName());
        assertTrue(decoded.hasImage());
        assertEquals("cafe.jpg", decoded.image().fileName());
        assertEquals("AQIDBA==", decoded.image().base64());
    }

    @Test
    void malformedEnvelopeFallsBackToPlainText() {
        String broken = RichMessageCodec.PREFIX + "{not-valid-json";
        RichMessage decoded = RichMessageCodec.decode(broken);
        assertEquals(broken, decoded.text());
        assertFalse(decoded.hasReply());
        assertFalse(decoded.hasImage());
    }

    @Test
    void previewAndSearchableTextExcludeBase64() {
        ImagePayload img = new ImagePayload("image/jpeg", 320, 240, 500, "erd_diagram.jpg", "SECRETBASE64DATA");
        RichMessage msg = new RichMessage("Xem sơ đồ nhé", null, img);
        String encoded = RichMessageCodec.encode(msg);

        assertEquals("📷 Xem sơ đồ nhé", RichMessageCodec.toPreviewText(encoded));
        String searchable = RichMessageCodec.toSearchableText(encoded);
        assertTrue(searchable.contains("Xem sơ đồ nhé"));
        assertTrue(searchable.contains("erd_diagram.jpg"));
        assertFalse(searchable.contains("SECRETBASE64DATA"));
    }

    @Test
    void rejectsOversizedPayload() {
        String huge = "a".repeat(RichMessageCodec.MAX_ENCODED_UTF8_BYTES + 10);
        assertThrows(IllegalArgumentException.class,
                () -> RichMessageCodec.encode(new RichMessage(huge, null, null)));
        assertTrue("ok".getBytes(StandardCharsets.UTF_8).length < RichMessageCodec.MAX_ENCODED_UTF8_BYTES);
    }
}
