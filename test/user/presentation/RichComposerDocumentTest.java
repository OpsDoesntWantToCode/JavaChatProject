package user.presentation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import user.presentation.RichComposerDocument.StyledRun;
import user.presentation.RichTextFormatter.SpanType;
import user.presentation.RichTextFormatter.TextSpan;

class RichComposerDocumentTest {

    @Test
    void insertsStyledTextAtCaretAndExportsCleanMarkdown() {
        RichComposerDocument doc = new RichComposerDocument();
        doc.insertText("Chào ");
        doc.toggleStyle(RichComposerDocument.STYLE_BOLD);
        assertTrue(doc.isStyleActive(RichComposerDocument.STYLE_BOLD));
        doc.insertText("Minh");
        doc.toggleStyle(RichComposerDocument.STYLE_BOLD);
        doc.insertText(", xem ");
        doc.toggleStyle(RichComposerDocument.STYLE_CODE);
        doc.insertText("RichTextComposer");
        doc.toggleStyle(RichComposerDocument.STYLE_CODE);
        doc.insertText(" ");
        doc.toggleStyle(RichComposerDocument.STYLE_ITALIC);
        doc.insertText("nhé");
        doc.toggleStyle(RichComposerDocument.STYLE_ITALIC);
        doc.insertText("!");

        String md = doc.toMarkdown();
        assertEquals("Chào **Minh**, xem `RichTextComposer` *nhé*!", md);

        List<TextSpan> parsed = RichTextFormatter.parseInlineMarkdown(md);
        assertEquals(7, parsed.size());
        assertEquals(new TextSpan(SpanType.BOLD, "Minh"), parsed.get(1));
        assertEquals(new TextSpan(SpanType.CODE, "RichTextComposer"), parsed.get(3));
        assertEquals(new TextSpan(SpanType.ITALIC, "nhé"), parsed.get(5));
    }

    @Test
    void togglesStyleOnSelectedRangeAndSupportsUndoRedo() {
        RichComposerDocument doc = new RichComposerDocument();
        doc.insertText("Họp nhóm 20:00");
        doc.setSelection(9, 14);
        assertEquals("20:00", doc.getSelectedText());

        doc.toggleStyle(RichComposerDocument.STYLE_BOLD);
        assertTrue(doc.isStyleActive(RichComposerDocument.STYLE_BOLD));
        assertEquals("Họp nhóm **20:00**", doc.toMarkdown());

        // Toggle lần 2 bỏ Bold
        doc.toggleStyle(RichComposerDocument.STYLE_BOLD);
        assertFalse(doc.isStyleActive(RichComposerDocument.STYLE_BOLD));
        assertEquals("Họp nhóm 20:00", doc.toMarkdown());

        assertTrue(doc.undo());
        assertEquals("Họp nhóm **20:00**", doc.toMarkdown());
        assertTrue(doc.redo());
        assertEquals("Họp nhóm 20:00", doc.toMarkdown());
    }

    @Test
    void roundTripsMarkdownAndHandlesBackspaceAndMultiline() {
        RichComposerDocument doc = new RichComposerDocument();
        doc.setFromMarkdown("Dòng **một**\nDòng *hai*");
        assertEquals("Dòng một\nDòng hai", doc.getPlainText());
        assertEquals("Dòng **một**\nDòng *hai*", doc.toMarkdown());

        doc.setSelection(4, 8);
        doc.backspace();
        assertEquals("Dòng\nDòng hai", doc.getPlainText());

        // Đánh code trên chuỗi có xuống dòng không làm vỡ marker qua 2 dòng
        doc.clear();
        doc.toggleStyle(RichComposerDocument.STYLE_CODE);
        doc.insertText("a\nb");
        assertEquals("`a`\n`b`", doc.toMarkdown());
        List<StyledRun> runs = doc.getRuns();
        assertEquals(3, runs.size());
        assertEquals(RichComposerDocument.STYLE_PLAIN, runs.get(1).styleMask());
    }

    @Test
    void movesAndDeletesAcrossEmojiSurrogatesAndVariationSelector() {
        RichComposerDocument doc = new RichComposerDocument();
        doc.insertText("A❤️😂B");
        // 'A'(0), '❤'(1), '\uFE0F'(2), '\uD83D'(3), '\uDE02'(4), 'B'(5) -> length 6
        assertEquals(6, doc.length());
        assertEquals(5, doc.prevBoundary(6)); // before 'B'
        assertEquals(3, doc.prevBoundary(5)); // before '😂'
        assertEquals(1, doc.prevBoundary(3)); // before '❤️'
        assertEquals(0, doc.prevBoundary(1)); // before 'A'

        assertEquals(1, doc.nextBoundary(0)); // after 'A'
        assertEquals(3, doc.nextBoundary(1)); // after '❤️'
        assertEquals(5, doc.nextBoundary(3)); // after '😂'
        assertEquals(6, doc.nextBoundary(5)); // after 'B'

        doc.moveCaret(5, false);
        doc.backspace(); // xóa trọn 😂
        assertEquals("A❤️B", doc.getPlainText());
        doc.backspace(); // xóa trọn ❤️
        assertEquals("AB", doc.getPlainText());
    }
}
