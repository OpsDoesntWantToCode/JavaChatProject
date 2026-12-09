package user.presentation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import user.presentation.RichTextFormatter.SpanType;
import user.presentation.RichTextFormatter.TextSpan;

class RichTextFormatterTest {

    @Test
    void parsesBoldItalicAndCode() {
        List<TextSpan> spans = RichTextFormatter.parseInlineMarkdown(
                "Chào **Minh**, xem `RichMessageCodec` *nhé*!");
        assertEquals(7, spans.size());
        assertEquals(new TextSpan(SpanType.PLAIN, "Chào "), spans.get(0));
        assertEquals(new TextSpan(SpanType.BOLD, "Minh"), spans.get(1));
        assertEquals(new TextSpan(SpanType.PLAIN, ", xem "), spans.get(2));
        assertEquals(new TextSpan(SpanType.CODE, "RichMessageCodec"), spans.get(3));
        assertEquals(new TextSpan(SpanType.PLAIN, " "), spans.get(4));
        assertEquals(new TextSpan(SpanType.ITALIC, "nhé"), spans.get(5));
        assertEquals(new TextSpan(SpanType.PLAIN, "!"), spans.get(6));
    }

    @Test
    void unmatchedMarkersStayPlainText() {
        List<TextSpan> spans = RichTextFormatter.parseInlineMarkdown("2 * 3 = 6 và `chưa đóng");
        assertEquals(1, spans.size());
        assertEquals(new TextSpan(SpanType.PLAIN, "2 * 3 = 6 và `chưa đóng"), spans.get(0));
    }

    @Test
    void detectsJumboEmojiProperly() {
        assertTrue(RichTextFormatter.isJumboEmoji("☕"));
        assertTrue(RichTextFormatter.isJumboEmoji("☕✨"));
        assertTrue(RichTextFormatter.isJumboEmoji("👍 ❤️ 🎉"));
        assertFalse(RichTextFormatter.isJumboEmoji("☕✨🎉🔥"));
        assertFalse(RichTextFormatter.isJumboEmoji("Chào ☕"));
        assertFalse(RichTextFormatter.isJumboEmoji("   "));
    }
}
