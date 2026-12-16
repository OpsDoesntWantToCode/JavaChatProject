package user.presentation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import user.presentation.RichTextFormatter.SpanType;
import user.presentation.RichTextFormatter.TextSpan;

/**
 * Mô hình dữ liệu văn bản định dạng WYSIWYG thuần Java (Bold, Italic, Code)
 * xuất/nhập tương thích 100% với cú pháp inline Markdown của {@link RichTextFormatter}.
 */
public final class RichComposerDocument {

    public static final byte STYLE_PLAIN = 0;
    public static final byte STYLE_BOLD = 1;
    public static final byte STYLE_ITALIC = 1 << 1;
    public static final byte STYLE_CODE = 1 << 2;

    public record StyledRun(byte styleMask, String text) {
        public boolean isBold() { return (styleMask & STYLE_BOLD) != 0; }
        public boolean isItalic() { return (styleMask & STYLE_ITALIC) != 0; }
        public boolean isCode() { return (styleMask & STYLE_CODE) != 0; }
    }

    private record Snapshot(String text, byte[] styles, int anchor, int caret, byte activeMask) {}

    private static final int MAX_UNDO = 64;

    private final StringBuilder chars = new StringBuilder();
    private final List<Byte> styles = new ArrayList<>();
    private final Deque<Snapshot> undoStack = new ArrayDeque<>();
    private final Deque<Snapshot> redoStack = new ArrayDeque<>();

    private int anchor = 0;
    private int caret = 0;
    private byte activeStyleMask = STYLE_PLAIN;

    public int length() {
        return chars.length();
    }

    public boolean isEmpty() {
        return chars.isEmpty();
    }

    public String getPlainText() {
        return chars.toString();
    }

    public int getAnchor() {
        return anchor;
    }

    public int getCaret() {
        return caret;
    }

    public int getSelectionStart() {
        return Math.min(anchor, caret);
    }

    public int getSelectionEnd() {
        return Math.max(anchor, caret);
    }

    public boolean hasSelection() {
        return anchor != caret;
    }

    public String getSelectedText() {
        if (!hasSelection()) return "";
        return chars.substring(getSelectionStart(), getSelectionEnd());
    }

    public byte getActiveStyleMask() {
        return activeStyleMask;
    }

    public void setSelection(int newAnchor, int newCaret) {
        int len = chars.length();
        this.anchor = Math.max(0, Math.min(len, newAnchor));
        this.caret = Math.max(0, Math.min(len, newCaret));
        syncActiveMaskFromCaret();
    }

    public void moveCaret(int pos, boolean extendSelection) {
        int clamped = Math.max(0, Math.min(chars.length(), pos));
        if (extendSelection) {
            this.caret = clamped;
        } else {
            this.anchor = clamped;
            this.caret = clamped;
        }
        syncActiveMaskFromCaret();
    }

    public boolean isStyleActive(byte styleFlag) {
        if (hasSelection()) {
            int s = getSelectionStart();
            int e = getSelectionEnd();
            if (s >= e) return false;
            for (int i = s; i < e; i++) {
                if ((styles.get(i) & styleFlag) == 0) {
                    return false;
                }
            }
            return true;
        }
        return (activeStyleMask & styleFlag) != 0;
    }

    public void toggleStyle(byte styleFlag) {
        if (styleFlag == STYLE_PLAIN) return;
        if (hasSelection()) {
            pushUndo();
            int s = getSelectionStart();
            int e = getSelectionEnd();
            boolean currentlyAll = isStyleActive(styleFlag);
            for (int i = s; i < e; i++) {
                byte m = styles.get(i);
                if (currentlyAll) {
                    m = (byte) (m & ~styleFlag);
                } else {
                    if (styleFlag == STYLE_CODE) {
                        m = STYLE_CODE;
                    } else {
                        m = (byte) ((m & ~STYLE_CODE) | styleFlag);
                    }
                }
                styles.set(i, m);
            }
            syncActiveMaskFromCaret();
            return;
        }

        boolean active = (activeStyleMask & styleFlag) != 0;
        if (active) {
            activeStyleMask = (byte) (activeStyleMask & ~styleFlag);
        } else if (styleFlag == STYLE_CODE) {
            activeStyleMask = STYLE_CODE;
        } else {
            activeStyleMask = (byte) ((activeStyleMask & ~STYLE_CODE) | styleFlag);
        }
    }

    public void insertText(String text) {
        if (text == null || text.isEmpty()) return;
        pushUndo();
        deleteSelectionInternal();
        byte insertMask = activeStyleMask;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r') continue;
            byte mask = (c == '\n') ? STYLE_PLAIN : insertMask;
            chars.insert(caret, c);
            styles.add(caret, mask);
            caret++;
        }
        anchor = caret;
    }

    public void backspace() {
        if (hasSelection()) {
            pushUndo();
            deleteSelectionInternal();
            syncActiveMaskFromCaret();
            return;
        }
        if (caret <= 0) return;
        pushUndo();
        int prev = prevBoundary(caret);
        chars.delete(prev, caret);
        for (int i = caret - 1; i >= prev; i--) {
            styles.remove(i);
        }
        caret = prev;
        anchor = caret;
        syncActiveMaskFromCaret();
    }

    public void deleteForward() {
        if (hasSelection()) {
            pushUndo();
            deleteSelectionInternal();
            syncActiveMaskFromCaret();
            return;
        }
        if (caret >= chars.length()) return;
        pushUndo();
        int next = nextBoundary(caret);
        chars.delete(caret, next);
        for (int i = next - 1; i >= caret; i--) {
            styles.remove(i);
        }
        anchor = caret;
        syncActiveMaskFromCaret();
    }

    public int prevBoundary(int pos) {
        int clamped = Math.max(0, Math.min(chars.length(), pos));
        if (clamped <= 0) return 0;
        int prev = clamped - 1;
        if (chars.charAt(prev) == '\uFE0F' && prev > 0) {
            prev--;
        }
        if (prev > 0 && Character.isLowSurrogate(chars.charAt(prev))
                && Character.isHighSurrogate(chars.charAt(prev - 1))) {
            return prev - 1;
        }
        return prev;
    }

    public int nextBoundary(int pos) {
        int clamped = Math.max(0, Math.min(chars.length(), pos));
        if (clamped >= chars.length()) return chars.length();
        int next = clamped + 1;
        if (next < chars.length() && Character.isHighSurrogate(chars.charAt(clamped))
                && Character.isLowSurrogate(chars.charAt(next))) {
            next++;
        }
        if (next < chars.length() && chars.charAt(next) == '\uFE0F') {
            next++;
        }
        return next;
    }

    public void clear() {
        if (chars.isEmpty() && activeStyleMask == STYLE_PLAIN) return;
        pushUndo();
        chars.setLength(0);
        styles.clear();
        anchor = 0;
        caret = 0;
        activeStyleMask = STYLE_PLAIN;
    }

    public void setFromMarkdown(String markdown) {
        pushUndo();
        chars.setLength(0);
        styles.clear();
        if (markdown != null && !markdown.isEmpty()) {
            for (TextSpan span : RichTextFormatter.parseInlineMarkdown(markdown)) {
                byte mask = switch (span.type()) {
                    case BOLD -> STYLE_BOLD;
                    case ITALIC -> STYLE_ITALIC;
                    case BOLD_ITALIC -> (byte) (STYLE_BOLD | STYLE_ITALIC);
                    case CODE -> STYLE_CODE;
                    case PLAIN -> STYLE_PLAIN;
                };
                String t = span.text();
                for (int i = 0; i < t.length(); i++) {
                    char c = t.charAt(i);
                    if (c == '\r') continue;
                    chars.append(c);
                    styles.add(c == '\n' ? STYLE_PLAIN : mask);
                }
            }
        }
        caret = chars.length();
        anchor = caret;
        activeStyleMask = STYLE_PLAIN;
    }

    public List<StyledRun> getRuns() {
        List<StyledRun> runs = new ArrayList<>();
        if (chars.isEmpty()) return runs;

        byte currMask = styles.get(0);
        StringBuilder buf = new StringBuilder();
        buf.append(chars.charAt(0));

        for (int i = 1; i < chars.length(); i++) {
            byte m = styles.get(i);
            if (m == currMask) {
                buf.append(chars.charAt(i));
            } else {
                runs.add(new StyledRun(currMask, buf.toString()));
                buf.setLength(0);
                currMask = m;
                buf.append(chars.charAt(i));
            }
        }
        runs.add(new StyledRun(currMask, buf.toString()));
        return runs;
    }

    public String toMarkdown() {
        if (chars.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (StyledRun run : getRuns()) {
            if (run.styleMask() == STYLE_PLAIN) {
                out.append(run.text());
                continue;
            }
            // Tách theo dòng để tránh marker Markdown mở/đóng vắt ngang nhiều dòng
            String[] lines = run.text().split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                if (i > 0) out.append('\n');
                String seg = lines[i];
                if (seg.isEmpty()) continue;
                if (run.isCode()) {
                    out.append('`').append(seg).append('`');
                } else if (run.isBold() && run.isItalic()) {
                    out.append("***").append(seg).append("***");
                } else if (run.isBold()) {
                    out.append("**").append(seg).append("**");
                } else if (run.isItalic()) {
                    out.append('*').append(seg).append('*');
                } else {
                    out.append(seg);
                }
            }
        }
        return out.toString();
    }

    public boolean undo() {
        if (undoStack.isEmpty()) return false;
        redoStack.push(capture());
        restore(undoStack.pop());
        return true;
    }

    public boolean redo() {
        if (redoStack.isEmpty()) return false;
        undoStack.push(capture());
        restore(redoStack.pop());
        return true;
    }

    private void deleteSelectionInternal() {
        if (!hasSelection()) return;
        int s = getSelectionStart();
        int e = getSelectionEnd();
        chars.delete(s, e);
        for (int i = e - 1; i >= s; i--) {
            styles.remove(i);
        }
        caret = s;
        anchor = s;
    }

    private void syncActiveMaskFromCaret() {
        if (hasSelection()) {
            int s = getSelectionStart();
            if (s < styles.size()) {
                activeStyleMask = styles.get(s);
            }
            return;
        }
        if (caret > 0 && caret - 1 < styles.size()) {
            char prev = chars.charAt(caret - 1);
            activeStyleMask = (prev == '\n') ? STYLE_PLAIN : styles.get(caret - 1);
        } else {
            activeStyleMask = STYLE_PLAIN;
        }
    }

    private Snapshot capture() {
        byte[] arr = new byte[styles.size()];
        for (int i = 0; i < styles.size(); i++) {
            arr[i] = styles.get(i);
        }
        return new Snapshot(chars.toString(), arr, anchor, caret, activeStyleMask);
    }

    private void restore(Snapshot s) {
        chars.setLength(0);
        chars.append(s.text());
        styles.clear();
        for (byte b : s.styles()) {
            styles.add(b);
        }
        this.anchor = s.anchor();
        this.caret = s.caret();
        this.activeStyleMask = s.activeMask();
    }

    private void pushUndo() {
        undoStack.push(capture());
        if (undoStack.size() > MAX_UNDO) {
            undoStack.removeLast();
        }
        redoStack.clear();
    }
}
