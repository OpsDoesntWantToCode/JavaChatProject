package user;

import java.util.function.BooleanSupplier;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.InputMethodRequests;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Path;
import javafx.scene.shape.PathElement;
import javafx.scene.text.HitInfo;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;
import user.RichComposerDocument.StyledRun;

/**
 * Trình soạn thảo WYSIWYG thuần JavaFX 21 (Bold / Italic / Monospace Code)
 * hỗ trợ chọn văn bản bằng chuột & bàn phím, con trỏ nhấp nháy, Ctrl+B/I/E,
 * bộ gõ tiếng Việt (Unikey/IME) và xuất Markdown tương thích 100% {@link RichMessageCodec}.
 */
public final class RichTextComposer extends StackPane {

    private static final double MIN_EDITOR_HEIGHT = 32.0;
    private static final double MAX_EDITOR_HEIGHT = 112.0;

    private final RichComposerDocument doc = new RichComposerDocument();
    private final ReadOnlyStringWrapper markdownProperty = new ReadOnlyStringWrapper(this, "text", "");

    private final ScrollPane scrollPane = new ScrollPane();
    private final StackPane editorLayer = new StackPane();
    private final Label lblPrompt = new Label();
    private final Path selectionPath = new Path();
    private final TextFlow textFlow = new TextFlow();
    private final Path caretPath = new Path();
    private final Timeline caretBlink;

    private Runnable onSubmit;
    private BooleanSupplier onPasteInterceptor;
    private Runnable onStyleStateChanged;
    private boolean caretBlinkVisible = true;
    private boolean hasTrailingGhost = false;

    public RichTextComposer() {
        setFocusTraversable(true);
        setCursor(Cursor.TEXT);
        setAlignment(Pos.TOP_LEFT);
        setMinHeight(MIN_EDITOR_HEIGHT);
        setPrefHeight(MIN_EDITOR_HEIGHT);
        setMaxHeight(MAX_EDITOR_HEIGHT);

        lblPrompt.setTextOverrun(OverrunStyle.ELLIPSIS);
        lblPrompt.setMaxWidth(Double.MAX_VALUE);
        lblPrompt.setMouseTransparent(true);
        lblPrompt.setStyle("-fx-font-size: 13.5px; -fx-text-fill: -text-muted; -fx-padding: 2px 4px;");
        StackPane.setAlignment(lblPrompt, Pos.TOP_LEFT);

        selectionPath.setMouseTransparent(true);
        selectionPath.setStroke(null);
        selectionPath.setFill(Color.web("#3653C4", 0.24));

        textFlow.setPadding(new Insets(2, 4, 2, 4));
        textFlow.setLineSpacing(3.0);
        textFlow.setMouseTransparent(true);

        caretPath.setMouseTransparent(true);
        caretPath.setStrokeWidth(1.6);
        caretPath.setStroke(Color.web("#192230"));
        caretPath.setVisible(false);

        editorLayer.setAlignment(Pos.TOP_LEFT);
        editorLayer.setPadding(new Insets(2, 0, 2, 0));
        editorLayer.getChildren().addAll(lblPrompt, selectionPath, textFlow, caretPath);
        StackPane.setAlignment(selectionPath, Pos.TOP_LEFT);
        StackPane.setAlignment(textFlow, Pos.TOP_LEFT);
        StackPane.setAlignment(caretPath, Pos.TOP_LEFT);

        scrollPane.setContent(editorLayer);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.getStyleClass().addAll("transparent-scroll", "wysiwyg-composer-scroll");
        scrollPane.setFocusTraversable(false);
        getChildren().add(scrollPane);

        caretBlink = new Timeline(new KeyFrame(Duration.millis(530), e -> {
            caretBlinkVisible = !caretBlinkVisible;
            updateCaretAndSelection();
        }));
        caretBlink.setCycleCount(Timeline.INDEFINITE);

        focusedProperty().addListener((obs, ov, focused) -> {
            if (focused) {
                caretBlinkVisible = true;
                caretBlink.playFromStart();
            } else {
                caretBlink.stop();
            }
            updateCaretAndSelection();
        });

        setupMouseHandlers();
        setupKeyHandlers();
        setupImeSupport();
        renderDocument();
    }

    public ReadOnlyStringProperty textProperty() {
        return markdownProperty.getReadOnlyProperty();
    }

    public String getText() {
        return markdownProperty.get();
    }

    public String getPlainText() {
        return doc.getPlainText();
    }

    public void setText(String markdown) {
        doc.setFromMarkdown(markdown);
        renderDocument();
    }

    public void clear() {
        doc.clear();
        renderDocument();
    }

    public void insertText(String text) {
        if (text == null || text.isEmpty()) return;
        doc.insertText(text);
        renderDocument();
    }

    public void setPromptText(String prompt) {
        lblPrompt.setText(prompt != null ? prompt : "");
    }

    public void setOnSubmit(Runnable onSubmit) {
        this.onSubmit = onSubmit;
    }

    public void setOnPasteInterceptor(BooleanSupplier onPasteInterceptor) {
        this.onPasteInterceptor = onPasteInterceptor;
    }

    public void setOnStyleStateChanged(Runnable onStyleStateChanged) {
        this.onStyleStateChanged = onStyleStateChanged;
    }

    public void toggleBold() {
        doc.toggleStyle(RichComposerDocument.STYLE_BOLD);
        renderDocument();
        requestFocus();
    }

    public void toggleItalic() {
        doc.toggleStyle(RichComposerDocument.STYLE_ITALIC);
        renderDocument();
        requestFocus();
    }

    public void toggleCode() {
        doc.toggleStyle(RichComposerDocument.STYLE_CODE);
        renderDocument();
        requestFocus();
    }

    public boolean isBoldActive() {
        return doc.isStyleActive(RichComposerDocument.STYLE_BOLD);
    }

    public boolean isItalicActive() {
        return doc.isStyleActive(RichComposerDocument.STYLE_ITALIC);
    }

    public boolean isCodeActive() {
        return doc.isStyleActive(RichComposerDocument.STYLE_CODE);
    }

    public void refreshTheme() {
        renderDocument();
    }

    private void setupMouseHandlers() {
        editorLayer.setOnMousePressed(e -> {
            requestFocus();
            if (e.getButton() != MouseButton.PRIMARY) return;
            Point2D p = textFlow.sceneToLocal(e.getSceneX(), e.getSceneY());
            int idx = clampIndexToText(textFlow.hitTest(p));
            if (e.getClickCount() == 2) {
                selectWordAt(idx);
            } else {
                doc.moveCaret(idx, e.isShiftDown());
            }
            caretBlinkVisible = true;
            updateCaretAndSelection();
            notifyStyleState();
            e.consume();
        });

        editorLayer.setOnMouseDragged(e -> {
            if (!e.isPrimaryButtonDown()) return;
            Point2D p = textFlow.sceneToLocal(e.getSceneX(), e.getSceneY());
            int idx = clampIndexToText(textFlow.hitTest(p));
            doc.moveCaret(idx, true);
            updateCaretAndSelection();
            notifyStyleState();
            e.consume();
        });
    }

    private void setupKeyHandlers() {
        setOnKeyPressed(e -> {
            boolean shortcut = e.isShortcutDown();
            KeyCode code = e.getCode();

            if (shortcut) {
                if (code == KeyCode.B) {
                    toggleBold();
                    e.consume();
                    return;
                }
                if (code == KeyCode.I) {
                    toggleItalic();
                    e.consume();
                    return;
                }
                if (code == KeyCode.E) {
                    toggleCode();
                    e.consume();
                    return;
                }
                if (code == KeyCode.A) {
                    doc.setSelection(0, doc.length());
                    updateCaretAndSelection();
                    notifyStyleState();
                    e.consume();
                    return;
                }
                if (code == KeyCode.C) {
                    copySelectionToClipboard();
                    e.consume();
                    return;
                }
                if (code == KeyCode.X) {
                    copySelectionToClipboard();
                    if (doc.hasSelection()) {
                        doc.backspace();
                        renderDocument();
                    }
                    e.consume();
                    return;
                }
                if (code == KeyCode.V) {
                    if (onPasteInterceptor != null && onPasteInterceptor.getAsBoolean()) {
                        e.consume();
                        return;
                    }
                    String clip = Clipboard.getSystemClipboard().getString();
                    if (clip != null && !clip.isEmpty()) {
                        doc.insertText(clip);
                        renderDocument();
                    }
                    e.consume();
                    return;
                }
                if (code == KeyCode.Z) {
                    if (e.isShiftDown() ? doc.redo() : doc.undo()) {
                        renderDocument();
                    }
                    e.consume();
                    return;
                }
                if (code == KeyCode.Y) {
                    if (doc.redo()) {
                        renderDocument();
                    }
                    e.consume();
                    return;
                }
            }

            switch (code) {
                case ENTER -> {
                    if (e.isShiftDown()) {
                        doc.insertText("\n");
                        renderDocument();
                    } else if (onSubmit != null) {
                        onSubmit.run();
                    }
                    e.consume();
                }
                case BACK_SPACE -> {
                    doc.backspace();
                    renderDocument();
                    e.consume();
                }
                case DELETE -> {
                    doc.deleteForward();
                    renderDocument();
                    e.consume();
                }
                case LEFT -> {
                    doc.moveCaret(doc.getCaret() - 1, e.isShiftDown());
                    resetBlinkAndRefresh();
                    e.consume();
                }
                case RIGHT -> {
                    doc.moveCaret(doc.getCaret() + 1, e.isShiftDown());
                    resetBlinkAndRefresh();
                    e.consume();
                }
                case HOME -> {
                    int lineStart = findLineStart(doc.getCaret());
                    doc.moveCaret(shortcut ? 0 : lineStart, e.isShiftDown());
                    resetBlinkAndRefresh();
                    e.consume();
                }
                case END -> {
                    int lineEnd = findLineEnd(doc.getCaret());
                    doc.moveCaret(shortcut ? doc.length() : lineEnd, e.isShiftDown());
                    resetBlinkAndRefresh();
                    e.consume();
                }
                case UP -> {
                    moveCaretVertically(-1, e.isShiftDown());
                    resetBlinkAndRefresh();
                    e.consume();
                }
                case DOWN -> {
                    moveCaretVertically(1, e.isShiftDown());
                    resetBlinkAndRefresh();
                    e.consume();
                }
                default -> {
                    // Các phím ký tự thông thường xử lý ở KEY_TYPED
                }
            }
        });

        setOnKeyTyped(e -> {
            if (e.isControlDown() || e.isMetaDown()) return;
            String ch = e.getCharacter();
            if (ch == null || ch.isEmpty()) return;
            char first = ch.charAt(0);
            if (first < 0x20 || first == 0x7F) return;
            doc.insertText(ch);
            renderDocument();
            e.consume();
        });
    }

    private void setupImeSupport() {
        setInputMethodRequests(new InputMethodRequests() {
            @Override
            public Point2D getTextLocation(int offset) {
                Bounds b = caretPath.localToScreen(caretPath.getBoundsInLocal());
                if (b != null && b.getWidth() >= 0) {
                    return new Point2D(b.getMinX(), b.getMaxY() + 4);
                }
                Bounds self = localToScreen(getBoundsInLocal());
                return self != null ? new Point2D(self.getMinX() + 12, self.getMaxY()) : new Point2D(0, 0);
            }

            @Override
            public int getLocationOffset(int x, int y) {
                return doc.getCaret();
            }

            @Override
            public void cancelLatestCommittedText() {
            }

            @Override
            public String getSelectedText() {
                return doc.getSelectedText();
            }
        });

        setOnInputMethodTextChanged(e -> {
            String committed = e.getCommitted();
            if (committed != null && !committed.isEmpty()) {
                doc.insertText(committed);
                renderDocument();
            }
        });
    }

    private void renderDocument() {
        textFlow.getChildren().clear();
        double baseFs = JavaFXTheme.getCurrentFontSize() > 0 ? JavaFXTheme.getCurrentFontSize() : 14.0;

        for (StyledRun run : doc.getRuns()) {
            Text t = new Text(run.text());
            if (run.isCode()) {
                t.setStyle("-fx-fill: -accent-primary; -fx-font-family: 'Consolas', monospace; -fx-font-size: " + (baseFs - 1.0) + "px;");
            } else {
                StringBuilder sb = new StringBuilder("-fx-fill: -text-normal")
                        .append("; -fx-font-size: ").append(baseFs).append("px;");
                if (run.isBold()) sb.append(" -fx-font-weight: bold;");
                if (run.isItalic()) sb.append(" -fx-font-style: italic;");
                t.setStyle(sb.toString());
            }
            textFlow.getChildren().add(t);
        }

        String plain = doc.getPlainText();
        hasTrailingGhost = plain.endsWith("\n");
        if (hasTrailingGhost) {
            Text ghost = new Text(" ");
            ghost.setOpacity(0.0);
            ghost.setStyle("-fx-font-size: " + baseFs + "px;");
            textFlow.getChildren().add(ghost);
        }

        lblPrompt.setVisible(doc.isEmpty());
        lblPrompt.setManaged(doc.isEmpty());
        markdownProperty.set(doc.toMarkdown());

        caretBlinkVisible = true;
        notifyStyleState();
        Platform.runLater(() -> {
            editorLayer.applyCss();
            editorLayer.layout();
            updateAutoHeight();
            updateCaretAndSelection();
        });
    }

    private void updateAutoHeight() {
        double contentH = Math.max(MIN_EDITOR_HEIGHT, textFlow.prefHeight(Math.max(120, getWidth() - 12)) + 6);
        double target = Math.min(MAX_EDITOR_HEIGHT, contentH);
        setMinHeight(target);
        setPrefHeight(target);
        if (contentH > MAX_EDITOR_HEIGHT) {
            scrollPane.setVvalue(1.0);
        }
    }

    private void updateCaretAndSelection() {
        boolean dark = JavaFXTheme.isDarkMode();
        caretPath.setStroke(Color.web(dark ? "#ECEFF5" : "#192230"));
        selectionPath.setFill(Color.web(dark ? "#6B84EC" : "#3653C4", 0.25));

        selectionPath.getElements().clear();
        if (doc.hasSelection() && !doc.isEmpty()) {
            PathElement[] selEls = textFlow.rangeShape(doc.getSelectionStart(), doc.getSelectionEnd());
            selectionPath.getElements().addAll(selEls);
        }

        caretPath.getElements().clear();
        if (isFocused() && caretBlinkVisible) {
            int caretIdx = Math.min(doc.getCaret(), doc.length());
            PathElement[] caretEls = textFlow.caretShape(caretIdx, true);
            if (caretEls.length == 0 && doc.isEmpty()) {
                caretPath.getElements().add(new javafx.scene.shape.MoveTo(6, 4));
                caretPath.getElements().add(new javafx.scene.shape.LineTo(6, 22));
            } else {
                caretPath.getElements().addAll(caretEls);
            }
            caretPath.setVisible(true);
        } else {
            caretPath.setVisible(false);
        }
    }

    private void resetBlinkAndRefresh() {
        caretBlinkVisible = true;
        updateCaretAndSelection();
        notifyStyleState();
    }

    private void notifyStyleState() {
        if (onStyleStateChanged != null) {
            onStyleStateChanged.run();
        }
    }

    private int clampIndexToText(HitInfo hit) {
        if (hit == null) return doc.length();
        int idx = hit.getInsertionIndex();
        return Math.max(0, Math.min(doc.length(), idx));
    }

    private void selectWordAt(int pos) {
        String s = doc.getPlainText();
        if (s.isEmpty()) return;
        int p = Math.max(0, Math.min(s.length() - 1, pos));
        int start = p;
        int end = p;
        while (start > 0 && !Character.isWhitespace(s.charAt(start - 1))) start--;
        while (end < s.length() && !Character.isWhitespace(s.charAt(end))) end++;
        doc.setSelection(start, end);
    }

    private void copySelectionToClipboard() {
        if (!doc.hasSelection()) return;
        ClipboardContent cc = new ClipboardContent();
        cc.putString(doc.getSelectedText());
        Clipboard.getSystemClipboard().setContent(cc);
    }

    private int findLineStart(int pos) {
        String s = doc.getPlainText();
        int p = Math.min(pos, s.length());
        int nl = s.lastIndexOf('\n', Math.max(0, p - 1));
        return nl < 0 ? 0 : nl + 1;
    }

    private int findLineEnd(int pos) {
        String s = doc.getPlainText();
        int nl = s.indexOf('\n', Math.min(pos, s.length()));
        return nl < 0 ? s.length() : nl;
    }

    private void moveCaretVertically(int deltaLines, boolean extendSelection) {
        Bounds b = caretPath.getBoundsInLocal();
        double x = b.getWidth() >= 0 ? b.getMinX() : 6;
        double y = (b.getHeight() > 0 ? (b.getMinY() + b.getMaxY()) / 2.0 : 12.0) + deltaLines * 19.0;
        if (y < 2) {
            doc.moveCaret(0, extendSelection);
            return;
        }
        int target = clampIndexToText(textFlow.hitTest(new Point2D(x, y)));
        doc.moveCaret(target, extendSelection);
    }
}
