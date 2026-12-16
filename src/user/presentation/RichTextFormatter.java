package user.presentation;

import java.util.ArrayList;
import java.util.List;

/**
 * Bộ phân tích định dạng chữ nhẹ (**đậm**, *nghiêng*, `code`) và nhận diện Jumbo Emoji (1-3 emoji).
 * Thuần Java để có thể kiểm thử đơn vị độc lập với JavaFX.
 */
public final class RichTextFormatter {

    public enum SpanType {
        PLAIN, BOLD, ITALIC, BOLD_ITALIC, CODE
    }

    public record TextSpan(SpanType type, String text) {}

    private RichTextFormatter() {}

    public static List<TextSpan> parseInlineMarkdown(String text) {
        List<TextSpan> spans = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return spans;
        }

        StringBuilder plainBuf = new StringBuilder();
        int i = 0;
        int len = text.length();

        while (i < len) {
            char c = text.charAt(i);

            if (c == '`') {
                int end = text.indexOf('`', i + 1);
                if (end > i + 1) {
                    flushPlain(spans, plainBuf);
                    spans.add(new TextSpan(SpanType.CODE, text.substring(i + 1, end)));
                    i = end + 1;
                    continue;
                }
            } else if (c == '*' && i + 2 < len && text.charAt(i + 1) == '*' && text.charAt(i + 2) == '*') {
                int end = text.indexOf("***", i + 3);
                if (end > i + 3) {
                    flushPlain(spans, plainBuf);
                    spans.add(new TextSpan(SpanType.BOLD_ITALIC, text.substring(i + 3, end)));
                    i = end + 3;
                    continue;
                }
            } else if (c == '*' && i + 1 < len && text.charAt(i + 1) == '*') {
                int end = text.indexOf("**", i + 2);
                if (end > i + 2) {
                    flushPlain(spans, plainBuf);
                    spans.add(new TextSpan(SpanType.BOLD, text.substring(i + 2, end)));
                    i = end + 2;
                    continue;
                }
            } else if (c == '*') {
                int end = text.indexOf('*', i + 1);
                if (end > i + 1) {
                    flushPlain(spans, plainBuf);
                    spans.add(new TextSpan(SpanType.ITALIC, text.substring(i + 1, end)));
                    i = end + 1;
                    continue;
                }
            }

            plainBuf.append(c);
            i++;
        }

        flushPlain(spans, plainBuf);
        return spans;
    }

    public static boolean isJumboEmoji(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        int emojiCount = 0;
        int i = 0;
        int len = text.length();
        boolean prevWasEmoji = false;

        while (i < len) {
            int cp = text.codePointAt(i);
            int charCount = Character.charCount(cp);

            if (Character.isWhitespace(cp)) {
                prevWasEmoji = false;
                i += charCount;
                continue;
            }
            if (cp == 0xFE0F || cp == 0xFE0E || cp == 0x200D || (cp >= 0x1F3FB && cp <= 0x1F3FF)) {
                if (cp == 0x200D) {
                    prevWasEmoji = false; // ZWJ nối 2 codepoint thành 1 emoji hiển thị
                }
                i += charCount;
                continue;
            }
            if (isPictographicCodePoint(cp)) {
                if (!prevWasEmoji) {
                    emojiCount++;
                    prevWasEmoji = true;
                } else {
                    // Hai emoji đứng liền nhau không có ZWJ vẫn tính thêm 1
                    emojiCount++;
                }
                if (emojiCount > 3) {
                    return false;
                }
                i += charCount;
                continue;
            }
            return false;
        }

        return emojiCount >= 1 && emojiCount <= 3;
    }

    private static boolean isPictographicCodePoint(int cp) {
        return (cp >= 0x1F300 && cp <= 0x1FAFF)
                || (cp >= 0x2600 && cp <= 0x27BF)
                || (cp >= 0x2300 && cp <= 0x23FF);
    }

    private static void flushPlain(List<TextSpan> spans, StringBuilder buf) {
        if (!buf.isEmpty()) {
            spans.add(new TextSpan(SpanType.PLAIN, buf.toString()));
            buf.setLength(0);
        }
    }
}
