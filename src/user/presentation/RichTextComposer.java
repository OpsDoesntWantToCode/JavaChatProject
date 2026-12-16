package user.presentation;

import java.util.ArrayList;
import java.util.List;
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
import javafx.scene.Node;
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
import user.presentation.RichComposerDocument.StyledRun;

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
    private final javafx.scene.layout.Pane codeBgLayer = new javafx.scene.layout.Pane();
    private final Path selectionPath = new Path();
    private final TextFlow textFlow = new TextFlow();
    private final Path caretPath = new Path();
    private final StackPane editorLayer = new StackPane() {
        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            double tx = textFlow.getLayoutX();
            double ty = textFlow.getLayoutY();
            codeBgLayer.setLayoutX(tx);
            codeBgLayer.setLayoutY(ty);
            selectionPath.setLayoutX(tx);
            selectionPath.setLayoutY(ty);
            caretPath.setLayoutX(tx);
            caretPath.setLayoutY(ty);
            updateCodeBackgrounds();
            updateCaretAndSelection();
        }
    };
    private final Label lblPrompt = new Label();
    private final Timeline caretBlink;

    private Runnable onSubmit;
    private BooleanSupplier onPasteInterceptor;
    private Runnable onStyleStateChanged;
    private boolean caretBlinkVisible = true;
    private boolean hasTrailingGhost = false;
    private String imeComposedText = "";
    private int[] docToFlowMap = new int[]{0};
    private int[] flowToDocMap = new int[]{0};

    public RichTextComposer() {
        setFocusTraversable(true);
        setPickOnBounds(true);
        setCursor(Cursor.TEXT);
        setAlignment(Pos.TOP_LEFT);
        setMinHeight(MIN_EDITOR_HEIGHT);
        setPrefHeight(MIN_EDITOR_HEIGHT);
        setMaxHeight(MAX_EDITOR_HEIGHT);

        lblPrompt.setTextOverrun(OverrunStyle.ELLIPSIS);
        lblPrompt.setMaxWidth(Double.MAX_VALUE);
        lblPrompt.setMouseTransparent(true);
        lblPrompt.setStyle("-fx-font-size: 13.5px; -fx-text-fill: -text-muted; -fx-padding: 0;");
        StackPane.setAlignment(lblPrompt, Pos.TOP_LEFT);

        codeBgLayer.setMouseTransparent(true);
        codeBgLayer.setManaged(false);

        selectionPath.setMouseTransparent(true);
        selectionPath.setManaged(false);
        selectionPath.setStroke(null);
        selectionPath.setFill(Color.web("#3653C4", 0.24));

        // Không đặt padding cho TextFlow: JavaFX 21 caretShape()/rangeShape() bỏ qua padding
        // nên con trỏ bị vẽ lệch trái/lên. Khoảng đệm được đặt ở editorLayer bên dưới.
        textFlow.setLineSpacing(3.0);
        textFlow.setMaxWidth(Double.MAX_VALUE);
        textFlow.setMouseTransparent(true);

        caretPath.setMouseTransparent(true);
        caretPath.setManaged(false);
        caretPath.setStrokeWidth(1.6);
        caretPath.setStroke(Color.web("#192230"));
        caretPath.setVisible(false);

        editorLayer.setPickOnBounds(true);
        editorLayer.setStyle("-fx-background-color: transparent;");
        editorLayer.setAlignment(Pos.TOP_LEFT);
        editorLayer.setPadding(new Insets(4, 4, 4, 4));
        editorLayer.getChildren().addAll(lblPrompt, codeBgLayer, selectionPath, textFlow, caretPath);
        StackPane.setAlignment(textFlow, Pos.TOP_LEFT);

        scrollPane.setContent(editorLayer);
        scrollPane.setFitToWidth(true);
        scrollPane.setFitToHeight(true);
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
        imeComposedText = "";
        doc.setFromMarkdown(markdown);
        renderDocument();
    }

    public void clear() {
        imeComposedText = "";
        doc.clear();
        renderDocument();
    }

    public void insertText(String text) {
        if (text == null || text.isEmpty()) return;
        imeComposedText = "";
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
        javafx.event.EventHandler<javafx.scene.input.MouseEvent> pressHandler = e -> {
            if (e.getTarget() instanceof javafx.scene.Node n && isInsideScrollBar(n)) {
                return;
            }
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
        };

        addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, pressHandler);
        editorLayer.setOnMousePressed(pressHandler);

        javafx.event.EventHandler<javafx.scene.input.MouseEvent> dragHandler = e -> {
            if (!e.isPrimaryButtonDown()) return;
            if (e.getTarget() instanceof javafx.scene.Node n && isInsideScrollBar(n)) {
                return;
            }
            Point2D p = textFlow.sceneToLocal(e.getSceneX(), e.getSceneY());
            int idx = clampIndexToText(textFlow.hitTest(p));
            doc.moveCaret(idx, true);
            updateCaretAndSelection();
            notifyStyleState();
            e.consume();
        };
        addEventHandler(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, dragHandler);
        editorLayer.setOnMouseDragged(dragHandler);
    }

    private boolean isInsideScrollBar(javafx.scene.Node node) {
        javafx.scene.Node cur = node;
        while (cur != null && cur != this) {
            if (cur instanceof javafx.scene.control.ScrollBar) {
                return true;
            }
            cur = cur.getParent();
        }
        return false;
    }

    private void setupKeyHandlers() {
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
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
                    doc.moveCaret(doc.prevBoundary(doc.getCaret()), e.isShiftDown());
                    resetBlinkAndRefresh();
                    e.consume();
                }
                case RIGHT -> {
                    doc.moveCaret(doc.nextBoundary(doc.getCaret()), e.isShiftDown());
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

        addEventHandler(KeyEvent.KEY_TYPED, e -> {
            if ((e.isControlDown() && !e.isAltDown()) || e.isMetaDown()) return;
            String ch = e.getCharacter();
            if (ch == null || ch.isEmpty()) return;
            char first = ch.charAt(0);
            if (first < 0x20 || first == 0x7F) return;
            imeComposedText = "";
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
                imeComposedText = "";
                doc.insertText(committed);
            }
            StringBuilder composed = new StringBuilder();
            if (e.getComposed() != null) {
                for (javafx.scene.input.InputMethodTextRun run : e.getComposed()) {
                    if (run.getText() != null) {
                        composed.append(run.getText());
                    }
                }
            }
            imeComposedText = composed.toString();
            renderDocument();
        });
    }

    private void renderDocument() {
        textFlow.getChildren().clear();
        double baseFs = JavaFXTheme.getCurrentFontSize() > 0 ? JavaFXTheme.getCurrentFontSize() : 14.0;
        boolean dark = JavaFXTheme.isDarkMode();
        Color normalFill = Color.web(dark ? "#ECEFF5" : "#192230");
        Color codeFill = Color.web(dark ? "#93C5FD" : "#3653C4");

        int docLen = doc.length();
        int[] d2f = new int[docLen + 1];
        List<Integer> f2d = new ArrayList<>(docLen + imeComposedText.length() + 1);
        d2f[0] = 0;
        f2d.add(0);
        int[] cursors = new int[]{0, 0}; // [0] = docCursor, [1] = flowCursor

        int caretPos = doc.getCaret();
        boolean imeInserted = imeComposedText.isEmpty();

        for (StyledRun run : doc.getRuns()) {
            String runText = run.text();
            int runStart = cursors[0];
            int runEnd = runStart + runText.length();
            if (!imeInserted && caretPos >= runStart && caretPos <= runEnd) {
                int split = caretPos - runStart;
                if (split > 0) {
                    appendRunSegment(runText.substring(0, split), run, baseFs, normalFill, codeFill, d2f, f2d, cursors);
                }
                appendImeSegment(imeComposedText, baseFs, normalFill, f2d, cursors);
                if (split < runText.length()) {
                    appendRunSegment(runText.substring(split), run, baseFs, normalFill, codeFill, d2f, f2d, cursors);
                }
                imeInserted = true;
            } else {
                appendRunSegment(runText, run, baseFs, normalFill, codeFill, d2f, f2d, cursors);
            }
        }
        if (!imeInserted) {
            appendImeSegment(imeComposedText, baseFs, normalFill, f2d, cursors);
        }

        docToFlowMap = d2f;
        flowToDocMap = new int[f2d.size()];
        for (int i = 0; i < f2d.size(); i++) {
            flowToDocMap[i] = f2d.get(i);
        }

        String plain = doc.getPlainText();
        // Ký tự ẩn ở cuối: giữ chiều cao dòng cho con trỏ khi ô trống (TextFlow rỗng
        // trả caretShape cao 2px) hoặc khi văn bản kết thúc bằng xuống dòng.
        hasTrailingGhost = plain.endsWith("\n") || (plain.isEmpty() && imeComposedText.isEmpty());
        if (hasTrailingGhost) {
            Text ghost = new Text(" ");
            ghost.setOpacity(0.0);
            ghost.setStyle("-fx-font-size: " + baseFs + "px;");
            textFlow.getChildren().add(ghost);
        }

        boolean emptyVisible = doc.isEmpty() && imeComposedText.isEmpty();
        lblPrompt.setVisible(emptyVisible);
        lblPrompt.setManaged(emptyVisible);
        markdownProperty.set(doc.toMarkdown());

        caretBlinkVisible = true;
        notifyStyleState();
        updateAutoHeight();
        Platform.runLater(() -> {
            editorLayer.applyCss();
            editorLayer.layout();
            updateAutoHeight();
            updateCodeBackgrounds();
            updateCaretAndSelection();
        });
    }

    private void appendRunSegment(
            String seg, StyledRun run, double baseFs, Color normalFill, Color codeFill,
            int[] d2f, List<Integer> f2d, int[] cursors) {
        if (seg.isEmpty()) return;
        if (run.isCode()) {
            textFlow.getChildren().add(createStyledRunText(seg, run, baseFs, normalFill, codeFill));
            for (int k = 0; k < seg.length(); k++) {
                cursors[0]++;
                cursors[1]++;
                d2f[cursors[0]] = cursors[1];
                f2d.add(cursors[0]);
            }
            return;
        }
        for (ColorEmojiFactory.Token tok : ColorEmojiFactory.tokenize(seg)) {
            if (tok.emoji()) {
                textFlow.getChildren().add(createEmojiNode(tok.text(), baseFs));
                int tokLen = tok.text().length();
                for (int k = 1; k < tokLen; k++) {
                    cursors[0]++;
                    d2f[cursors[0]] = cursors[1];
                }
                cursors[0]++;
                cursors[1]++;
                d2f[cursors[0]] = cursors[1];
                f2d.add(cursors[0]);
            } else {
                String txt = tok.text();
                textFlow.getChildren().add(createStyledRunText(txt, run, baseFs, normalFill, codeFill));
                for (int k = 0; k < txt.length(); k++) {
                    cursors[0]++;
                    cursors[1]++;
                    d2f[cursors[0]] = cursors[1];
                    f2d.add(cursors[0]);
                }
            }
        }
    }

    private void appendImeSegment(
            String ime, double baseFs, Color normalFill, List<Integer> f2d, int[] cursors) {
        if (ime == null || ime.isEmpty()) return;
        textFlow.getChildren().add(createImeComposedNode(ime, baseFs, normalFill));
        for (int k = 0; k < ime.length(); k++) {
            cursors[1]++;
            f2d.add(cursors[0]);
        }
    }

    private Node createEmojiNode(String emojiText, double baseFs) {
        double size = baseFs + 3.0;
        Node em = ColorEmojiFactory.create(emojiText, size);
        StackPane wrapper = new StackPane(em);
        wrapper.setPadding(new Insets(0, 1.5, 0, 1.5));
        wrapper.setTranslateY(2.0);
        wrapper.setMouseTransparent(true);
        return wrapper;
    }

    private int docToFlow(int docIdx) {
        if (docToFlowMap == null || docToFlowMap.length == 0) return 0;
        int clamped = Math.max(0, Math.min(docToFlowMap.length - 1, docIdx));
        return docToFlowMap[clamped];
    }

    private int flowToDoc(int flowIdx) {
        if (flowToDocMap == null || flowToDocMap.length == 0) return 0;
        int clamped = Math.max(0, Math.min(flowToDocMap.length - 1, flowIdx));
        return flowToDocMap[clamped];
    }

    private Text createStyledRunText(String text, StyledRun run, double baseFs, Color normalFill, Color codeFill) {
        Text t = new Text(text);
        if (run.isCode()) {
            t.setFill(codeFill);
            t.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: " + (baseFs - 1.0) + "px;");
        } else {
            t.setFill(normalFill);
            StringBuilder sb = new StringBuilder("-fx-font-size: ").append(baseFs).append("px;");
            if (run.isBold()) sb.append(" -fx-font-weight: bold;");
            if (run.isItalic()) sb.append(" -fx-font-style: italic;");
            t.setStyle(sb.toString());
        }
        return t;
    }

    private Text createImeComposedNode(String text, double baseFs, Color normalFill) {
        Text t = new Text(text);
        t.setFill(normalFill);
        t.setUnderline(true);
        t.setStyle("-fx-font-size: " + baseFs + "px;");
        return t;
    }

    private void updateCodeBackgrounds() {
        codeBgLayer.getChildren().clear();
        if (doc.isEmpty()) return;
        boolean dark = JavaFXTheme.isDarkMode();
        Color fill = dark ? Color.web("#6B84EC", 0.20) : Color.web("#DCE4FA");
        int offset = 0;
        for (StyledRun run : doc.getRuns()) {
            int len = run.text().length();
            if (run.isCode() && len > 0) {
                PathElement[] shape = textFlow.rangeShape(docToFlow(offset), docToFlow(offset + len));
                if (shape != null && shape.length > 0) {
                    Path tmp = new Path(shape);
                    Bounds b = tmp.getLayoutBounds();
                    if (b.getWidth() > 0 && b.getHeight() > 0) {
                        javafx.scene.shape.Rectangle pill = new javafx.scene.shape.Rectangle(
                                b.getMinX() - 2, b.getMinY() + 1, b.getWidth() + 4, Math.max(16, b.getHeight() - 1));
                        pill.setArcWidth(6);
                        pill.setArcHeight(6);
                        pill.setFill(fill);
                        codeBgLayer.getChildren().add(pill);
                    }
                }
            }
            offset += len;
        }
    }

    private void updateAutoHeight() {
        double contentH = Math.max(MIN_EDITOR_HEIGHT, textFlow.prefHeight(Math.max(120, getWidth() - 20)) + 10);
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
            PathElement[] selEls = textFlow.rangeShape(
                    docToFlow(doc.getSelectionStart()),
                    docToFlow(doc.getSelectionEnd()));
            selectionPath.getElements().addAll(selEls);
        }

        caretPath.getElements().clear();
        if (isFocused() && caretBlinkVisible) {
            int maxFlowIdx = Math.max(0, flowToDocMap.length - 1);
            int caretFlowIdx = Math.min(docToFlow(doc.getCaret()) + imeComposedText.length(), maxFlowIdx);
            PathElement[] caretEls = textFlow.caretShape(caretFlowIdx, true);
            if (caretEls.length == 0) {
                caretPath.getElements().add(new javafx.scene.shape.MoveTo(0, 0));
                caretPath.getElements().add(new javafx.scene.shape.LineTo(0, 18));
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
        int flowIdx = hit.getInsertionIndex();
        return Math.max(0, Math.min(doc.length(), flowToDoc(flowIdx)));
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
