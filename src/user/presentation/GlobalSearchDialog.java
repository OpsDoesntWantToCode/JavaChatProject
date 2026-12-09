package user.presentation;

import user.network.UserServiceClient;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiConsumer;
import shared.dto.GlobalSearchHitDTO;
import user.presentation.UserUiModel.ConversationKey;
import user.presentation.UserUiModel.ConversationSummary;

/**
 * Hộp thoại Tìm kiếm Lịch sử Chat Toàn cục (Mục 11.g — Global Search Dialog)
 * "Tìm kiếm chuỗi trong lịch sử chat với tất cả mọi người, có thể di chuyển đến đoạn chat đang tìm"
 *
 * Tính năng chính:
 * - Tìm kiếm thời gian thực (real-time) xuyên suốt toàn bộ các cuộc trò chuyện (1-1 và Nhóm)
 * - Bộ lọc nhanh: Tất cả / Tin nhắn / Hội thoại
 * - Trích xuất đoạn hội thoại khớp từ khóa kèm hiệu ứng bôi đậm hổ phách #F0B232
 * - Khi nhấp vào kết quả: Tự động đóng hộp thoại, chuyển đổi hội thoại và cuộn đến đúng tin nhắn (highlight 1500ms)
 * - Hỗ trợ phím tắt Esc để thoát, Enter để di chuyển nhanh
 */
public class GlobalSearchDialog {

    private final Stage ownerStage;
    private final Stage dialogStage;
    private final List<ConversationSummary> conversations;
    private final UserServiceClient api;
    private final BiConsumer<ConversationKey, Long> onNavigate;

    private final TextField txtSearchInput = new TextField();
    private final Button btnClear = new Button();
    private final VBox resultsContainer = new VBox(8);
    private final ScrollPane scrollPane = new ScrollPane(resultsContainer);
    private final Label lblResultSummary = new Label("Nhập từ khóa để bắt đầu tìm kiếm trên toàn hệ thống...");
    private final PauseTransition searchDebounce = new PauseTransition(Duration.millis(300));
    private final java.util.List<Node> navigableCards = new java.util.ArrayList<>();
    private final java.util.List<Runnable> navigableActions = new java.util.ArrayList<>();
    private int selectedNavIndex = -1;
    private VBox modalCardRoot;

    // Filter Chips
    private String currentFilter = "all"; // all, messages, chats
    private final Button chipAll = new Button("Tất cả");
    private final Button chipMessages = new Button("Tin nhắn");
    private final Button chipChats = new Button("Hội thoại");

    public GlobalSearchDialog(
            Stage ownerStage,
            String initialQuery,
            List<ConversationSummary> conversations,
            UserServiceClient api,
            BiConsumer<ConversationKey, Long> onNavigate) {
        this.ownerStage = ownerStage;
        this.conversations = conversations != null ? conversations : List.of();
        this.api = Objects.requireNonNull(api, "api");
        this.onNavigate = onNavigate;
        this.dialogStage = new Stage();
        if (ownerStage != null) {
            this.dialogStage.initOwner(ownerStage);
        }
        this.dialogStage.initModality(Modality.WINDOW_MODAL);
        this.dialogStage.initStyle(StageStyle.TRANSPARENT);
        this.dialogStage.setTitle("Tìm kiếm lịch sử chat");

        buildUI(initialQuery);
    }

    javafx.scene.Parent getPreviewRoot() {
        return dialogStage.getScene().getRoot();
    }

    private void buildUI(String initialQuery) {
        VBox root = new VBox(14);
        this.modalCardRoot = root;
        root.setPadding(new Insets(20, 24, 20, 24));
        root.getStyleClass().add("lightbox-card");
        root.setPrefWidth(680);
        root.setPrefHeight(520);

        // 1. Header Box
        HBox headerBox = new HBox(12);
        headerBox.setAlignment(Pos.CENTER_LEFT);

        Label lblTitle = new Label("Tìm kiếm tin nhắn toàn cục");
        lblTitle.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SEARCH, 18, JavaFXTheme.IconTone.ACCENT));
        lblTitle.setGraphicTextGap(8);
        lblTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Region spacerH = new Region();
        HBox.setHgrow(spacerH, Priority.ALWAYS);

        Button btnClose = new Button();
        btnClose.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 14, JavaFXTheme.IconTone.MUTED));
        btnClose.getStyleClass().add("dialog-close-btn");
        btnClose.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(dialogStage, root));
        JavaFXTheme.applyCloseButton(btnClose);

        headerBox.getChildren().addAll(lblTitle, spacerH, btnClose);

        // Kéo thả di chuyển hộp thoại trên màn hình
        final double[] dragDelta = new double[2];
        headerBox.setOnMousePressed(e -> {
            dragDelta[0] = dialogStage.getX() - e.getScreenX();
            dragDelta[1] = dialogStage.getY() - e.getScreenY();
        });
        headerBox.setOnMouseDragged(e -> {
            dialogStage.setX(e.getScreenX() + dragDelta[0]);
            dialogStage.setY(e.getScreenY() + dragDelta[1]);
        });

        // 2. Search Input Row (khung đơn liền mạch chuẩn modal_search Figma — không viền đôi)
        HBox inputRow = new HBox(10);
        inputRow.setAlignment(Pos.CENTER_LEFT);
        inputRow.setPrefHeight(42);
        inputRow.setMinHeight(42);
        inputRow.setPadding(new Insets(0, 10, 0, 14));
        inputRow.getStyleClass().add("search-bar-container");

        StackPane lblSearchIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SEARCH, 16, JavaFXTheme.IconTone.ACCENT);

        txtSearchInput.setPromptText("Nhập từ khóa tìm kiếm (ví dụ: database, báo cáo, họp nhóm)...");
        txtSearchInput.getStyleClass().add("search-inner-input");
        txtSearchInput.setStyle("-fx-font-size: 14px;");
        HBox.setHgrow(txtSearchInput, Priority.ALWAYS);

        txtSearchInput.focusedProperty().addListener((obs, ov, focused) -> {
            inputRow.getStyleClass().remove("search-bar-container-focused");
            if (focused) {
                inputRow.getStyleClass().add("search-bar-container-focused");
            }
        });

        btnClear.setText("");
        btnClear.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 11, JavaFXTheme.IconTone.DEFAULT));
        btnClear.getStyleClass().add("dialog-close-btn");
        btnClear.setStyle("-fx-background-radius: 999px; -fx-pref-width: 24px; -fx-pref-height: 24px; -fx-min-width: 24px; -fx-min-height: 24px;");
        JavaFXTheme.applyCloseButton(btnClear);
        btnClear.setVisible(false);
        btnClear.setOnAction(e -> {
            txtSearchInput.clear();
            txtSearchInput.requestFocus();
        });

        searchDebounce.setOnFinished(e -> executeSearch(txtSearchInput.getText()));
        txtSearchInput.textProperty().addListener((obs, oldV, newV) -> {
            boolean hasText = newV != null && !newV.trim().isEmpty();
            btnClear.setVisible(hasText);
            searchDebounce.playFromStart();
        });

        inputRow.getChildren().addAll(lblSearchIcon, txtSearchInput, btnClear);

        // 3. Filter Chips Row + Result Summary
        HBox filterRow = new HBox(8);
        filterRow.setAlignment(Pos.CENTER_LEFT);

        setupFilterChip(chipAll, "all");
        setupFilterChip(chipMessages, "messages");
        setupFilterChip(chipChats, "chats");
        updateFilterStyles();

        lblResultSummary.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted; -fx-padding: 0 2;");
        lblResultSummary.setWrapText(false);
        lblResultSummary.setMaxWidth(Double.MAX_VALUE);

        filterRow.getChildren().addAll(chipAll, chipMessages, chipChats);
        VBox filterSection = new VBox(6, filterRow, lblResultSummary);

        // 4. Results Scroll Pane
        resultsContainer.setPadding(new Insets(4, 0, 4, 0));
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("transparent-scroll");
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background-insets: 0;");
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        // 5. Footer Shortcut Hints
        HBox footerBox = new HBox(16);
        footerBox.setAlignment(Pos.CENTER_RIGHT);
        footerBox.setPadding(new Insets(8, 0, 0, 0));
        footerBox.setStyle("-fx-border-color: -border-subtle transparent transparent transparent; -fx-border-width: 1 0 0 0;");

        Label lblHint = new Label("↑/↓ chọn · Enter di chuyển đến đoạn chat · Esc đóng");
        lblHint.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        footerBox.getChildren().add(lblHint);

        root.getChildren().addAll(headerBox, inputRow, filterSection, scrollPane, footerBox);

        StackPane modalWrap = JavaFXTheme.wrapModalCard(root);
        Scene scene = new Scene(modalWrap);
        scene.setFill(Color.TRANSPARENT);
        java.net.URL cssUrl = getClass().getResource("/user/theme.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }
        JavaFXTheme.applySavedTheme(scene);
        scene.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                JavaFXTheme.closeModalWithAnimation(dialogStage, root);
                e.consume();
            } else if (e.getCode() == KeyCode.DOWN && !navigableCards.isEmpty()) {
                selectNavResult((selectedNavIndex + 1) % navigableCards.size());
                e.consume();
            } else if (e.getCode() == KeyCode.UP && !navigableCards.isEmpty()) {
                selectNavResult(selectedNavIndex <= 0 ? navigableCards.size() - 1 : selectedNavIndex - 1);
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER && !navigableActions.isEmpty()) {
                int target = selectedNavIndex >= 0 && selectedNavIndex < navigableActions.size() ? selectedNavIndex : 0;
                navigableActions.get(target).run();
                e.consume();
            }
        });

        dialogStage.setScene(scene);

        if (initialQuery != null && !initialQuery.trim().isEmpty()) {
            String q = initialQuery.trim();
            txtSearchInput.setText(q);
            searchDebounce.stop();
            btnClear.setVisible(true);
            executeSearch(q);
            Platform.runLater(() -> txtSearchInput.positionCaret(q.length()));
        } else {
            // Hiển thị gợi ý ban đầu
            showDefaultSuggestions();
        }
    }

    private void selectNavResult(int idx) {
        String cardBase = "-fx-background-color: -bg-elevated; -fx-border-color: -border-subtle; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-cursor: hand;";
        String cardActive = "-fx-background-color: -bg-card; -fx-border-color: -accent-primary; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-cursor: hand;";
        if (selectedNavIndex >= 0 && selectedNavIndex < navigableCards.size()) {
            navigableCards.get(selectedNavIndex).setStyle(cardBase);
        }
        selectedNavIndex = idx;
        if (selectedNavIndex >= 0 && selectedNavIndex < navigableCards.size()) {
            navigableCards.get(selectedNavIndex).setStyle(cardActive);
        }
    }

    private void setupFilterChip(Button chip, String filterKey) {
        chip.getStyleClass().add("filter-chip");
        chip.setMinWidth(Region.USE_PREF_SIZE);
        chip.setOnAction(e -> {
            this.currentFilter = filterKey;
            updateFilterStyles();
            executeSearch(txtSearchInput.getText());
        });
        JavaFXTheme.applyTactileButton(chip);
    }

    private void updateFilterStyles() {
        applyChipActive(chipAll, "all".equals(currentFilter));
        applyChipActive(chipMessages, "messages".equals(currentFilter));
        applyChipActive(chipChats, "chats".equals(currentFilter));
    }

    private void applyChipActive(Button chip, boolean active) {
        chip.getStyleClass().remove("filter-chip-active");
        if (active) {
            chip.getStyleClass().add("filter-chip-active");
        }
    }

    private void showDefaultSuggestions() {
        resultsContainer.getChildren().clear();
        chipAll.setText("Tất cả");
        chipMessages.setText("Tin nhắn");
        chipChats.setText("Hội thoại");
        lblResultSummary.setText("Gợi ý từ khóa phổ biến trong dự án");

        VBox suggestBox = new VBox(10);
        suggestBox.setPadding(new Insets(16));
        suggestBox.setAlignment(Pos.CENTER);
        suggestBox.getStyleClass().add("drawer-section-box");

        Label lblEmptyTitle = new Label("Tìm kiếm nội dung tin nhắn xuyên suốt tất cả cuộc trò chuyện");
        lblEmptyTitle.setStyle("-fx-font-size: 13.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Label lblEmptyDesc = new Label("Bạn có thể thử bấm vào các từ khóa mẫu bên dưới để xem kết quả tức thì:");
        lblEmptyDesc.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted;");

        HBox sampleChips = new HBox(8);
        sampleChips.setAlignment(Pos.CENTER);
        String[] samples = {"báo cáo", "database", "icon", "họp nhóm", "AES-GCM", "đá bóng"};
        for (String sample : samples) {
            Button btnSample = new Button(sample);
            btnSample.getStyleClass().add("smart-reply-chip");
            btnSample.setOnAction(e -> txtSearchInput.setText(sample));
            JavaFXTheme.applyTactileButton(btnSample);
            sampleChips.getChildren().add(btnSample);
        }

        suggestBox.getChildren().addAll(lblEmptyTitle, lblEmptyDesc, sampleChips);
        resultsContainer.getChildren().add(suggestBox);
    }

    private void executeSearch(String keyword) {
        resultsContainer.getChildren().clear();

        if (keyword == null || keyword.trim().isEmpty()) {
            showDefaultSuggestions();
            return;
        }

        String query = keyword.trim();
        String lowerQuery = query.toLowerCase(Locale.ROOT);
        List<ConversationSummary> chatMatches = conversations.stream()
                .filter(c -> c.title().toLowerCase(Locale.ROOT).contains(lowerQuery)
                        || c.snippet().toLowerCase(Locale.ROOT).contains(lowerQuery))
                .toList();

        if ("chats".equals(currentFilter)) {
            renderSearchResults(query, chatMatches, List.of());
            return;
        }

        lblResultSummary.setText("Đang tìm kiếm \"" + query + "\"...");
        api.searchGlobal(query, 50).whenComplete((hits, ex) -> Platform.runLater(() -> {
            if (!query.equals(txtSearchInput.getText().trim())) {
                return;
            }
            if (ex != null) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                renderSearchResults(query, chatMatches, List.of());
                lblResultSummary.setText("Không thể tìm tin nhắn trên máy chủ: " + cause.getMessage());
                return;
            }
            renderSearchResults(query, chatMatches, hits);
        }));
    }

    void renderPreviewResults(String query, List<ConversationSummary> chatMatches, List<GlobalSearchHitDTO> messageMatches) {
        txtSearchInput.setText(query);
        btnClear.setVisible(query != null && !query.isBlank());
        renderSearchResults(query, chatMatches, messageMatches);
    }

    private void renderSearchResults(
            String query,
            List<ConversationSummary> chatMatches,
            List<GlobalSearchHitDTO> messageMatches) {
        resultsContainer.getChildren().clear();
        navigableCards.clear();
        navigableActions.clear();
        selectedNavIndex = -1;

        int allCount = chatMatches.size() + messageMatches.size();
        chipAll.setText("Tất cả (" + allCount + ")");
        chipMessages.setText("Tin nhắn (" + messageMatches.size() + ")");
        chipChats.setText("Hội thoại (" + chatMatches.size() + ")");

        int totalFound = 0;
        if (!"messages".equals(currentFilter)) {
            totalFound += chatMatches.size();
        }
        if (!"chats".equals(currentFilter)) {
            totalFound += messageMatches.size();
        }

        lblResultSummary.setText("Tìm thấy " + totalFound + " kết quả cho \"" + query + "\" (nhóm mã hóa AES-GCM không thuộc phạm vi tìm kiếm văn bản)");

        if (totalFound == 0) {
            VBox emptyBox = new VBox(8);
            emptyBox.setAlignment(Pos.CENTER);
            emptyBox.setPadding(new Insets(32));

            Label lblNo = new Label("Không tìm thấy kết quả nào");
            lblNo.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

            Label lblDesc = new Label("Không có cuộc trò chuyện hoặc tin nhắn nào chứa từ khóa \"" + query + "\".");
            lblDesc.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted;");

            emptyBox.getChildren().addAll(lblNo, lblDesc);
            resultsContainer.getChildren().add(emptyBox);
            return;
        }

        // 1. Hiển thị Cuộc trò chuyện (nếu bộ lọc cho phép)
        if (!"messages".equals(currentFilter) && !chatMatches.isEmpty()) {
            Label lblSectionChats = new Label("CUỘC TRÒ CHUYỆN (" + chatMatches.size() + ")");
            lblSectionChats.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-muted; -fx-padding: 6 4 2 4;");
            resultsContainer.getChildren().add(lblSectionChats);

            for (ConversationSummary conv : chatMatches) {
                resultsContainer.getChildren().add(createConversationResultCard(conv));
            }
        }

        // 2. Hiển thị Tin nhắn Toàn cục
        if (!"chats".equals(currentFilter) && !messageMatches.isEmpty()) {
            Label lblSectionMsgs = new Label("TIN NHẮN TOÀN CỤC (" + messageMatches.size() + ")");
            lblSectionMsgs.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -status-warning; -fx-padding: 10 4 2 4;");
            resultsContainer.getChildren().add(lblSectionMsgs);

            for (GlobalSearchHitDTO match : messageMatches) {
                resultsContainer.getChildren().add(createMessageResultCard(match, query));
            }
        }
    }

    private Node createConversationResultCard(ConversationSummary conv) {
        HBox card = new HBox(12);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(10, 14, 10, 14));
        String cardBase = "-fx-background-color: -bg-elevated; -fx-border-color: -border-subtle; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-cursor: hand;";
        String cardHover = "-fx-background-color: -bg-card; -fx-border-color: -accent-primary; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-cursor: hand;";
        card.setStyle(cardBase);

        UserUiModel.AvatarTone tone = JavaFXTheme.avatarTone(conv.title());
        Circle avt = new Circle(16, Color.web(tone.bgHex()));
        Label lblI = new Label(conv.initials());
        lblI.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        StackPane avtBox = new StackPane(avt, lblI);

        VBox info = new VBox(2);
        Label lblName = new Label(conv.title());
        if (conv.encrypted()) {
            lblName.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_LOCK, 13, JavaFXTheme.IconTone.ACCENT));
            lblName.setGraphicTextGap(5);
        }
        lblName.setStyle("-fx-font-size: 13.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Label lblSub = new Label(conv.snippet());
        lblSub.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted;");
        info.getChildren().addAll(lblName, lblSub);
        HBox.setHgrow(info, Priority.ALWAYS);

        Label lblBadge = new Label(conv.key().group() ? "Nhóm chat" : "Trò chuyện 1-1");
        lblBadge.setStyle("-fx-font-size: 10.5px; -fx-text-fill: -text-secondary; -fx-background-color: -bg-subtle; -fx-padding: 3 9; -fx-background-radius: 6px;");

        card.getChildren().addAll(avtBox, info, lblBadge);

        Runnable navAction = () -> {
            dialogStage.close();
            if (onNavigate != null) {
                onNavigate.accept(conv.key(), null);
            }
        };
        int navIdx = navigableCards.size();
        navigableCards.add(card);
        navigableActions.add(navAction);

        card.setOnMouseEntered(e -> selectNavResult(navIdx));
        card.setOnMouseExited(e -> {
            if (selectedNavIndex != navIdx) {
                card.setStyle(cardBase);
            }
        });
        card.setOnMouseClicked(e -> navAction.run());

        return card;
    }

    private Node createMessageResultCard(GlobalSearchHitDTO match, String query) {
        VBox card = new VBox(6);
        card.setPadding(new Insets(10, 14, 10, 14));
        String cardBase = "-fx-background-color: -bg-elevated; -fx-border-color: -border-subtle; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-cursor: hand;";
        card.setStyle(cardBase);

        HBox topRow = new HBox(6);
        topRow.setAlignment(Pos.CENTER_LEFT);

        String title = match.targetTitle() != null ? match.targetTitle() : "Hội thoại";
        Circle dot = new Circle(4);
        dot.setStyle("-fx-fill: -accent-primary;");
        Label lblChatName = new Label(title);
        lblChatName.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: -accent-primary;");

        String timeStr = UserUiModel.formatTimeShort(match.createdAtIso());
        Label lblTime = new Label(timeStr.isEmpty() ? "" : "· " + timeStr);
        lblTime.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Label lblJumpHint = new Label("Di chuyển đến đoạn chat →");
        lblJumpHint.setStyle("-fx-font-size: 11px; -fx-text-fill: -accent-primary; -fx-font-weight: bold;");

        topRow.getChildren().addAll(dot, lblChatName, lblTime, sp, lblJumpHint);

        HBox contentRow = new HBox(6);
        contentRow.setAlignment(Pos.CENTER_LEFT);

        Label lblSender = new Label((match.senderName() != null ? match.senderName() : "") + ": ");
        lblSender.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        TextFlow flow = createHighlightedTextFlow(RichMessageCodec.toPreviewText(match.content()), query);
        HBox.setHgrow(flow, Priority.ALWAYS);

        contentRow.getChildren().addAll(lblSender, flow);

        card.getChildren().addAll(topRow, contentRow);

        Runnable navAction = () -> {
            dialogStage.close();
            if (onNavigate != null) {
                boolean isGroup = "GROUP".equalsIgnoreCase(match.chatType());
                onNavigate.accept(new ConversationKey(isGroup, match.targetId()), match.messageId());
            }
        };
        int navIdx = navigableCards.size();
        navigableCards.add(card);
        navigableActions.add(navAction);

        card.setOnMouseEntered(e -> selectNavResult(navIdx));
        card.setOnMouseExited(e -> {
            if (selectedNavIndex != navIdx) {
                card.setStyle(cardBase);
            }
        });
        card.setOnMouseClicked(e -> navAction.run());

        return card;
    }

    private TextFlow createHighlightedTextFlow(String fullText, String keyword) {
        TextFlow flow = new TextFlow();
        String textFill = JavaFXTheme.isDarkMode() ? "#ECEFF5" : "#18202C";
        if (fullText == null || keyword == null || keyword.isEmpty()) {
            Text t = new Text(fullText != null ? fullText : "");
            t.setStyle("-fx-fill: " + textFill + "; -fx-font-size: 13px;");
            flow.getChildren().add(t);
            return flow;
        }

        String lowerFull = fullText.toLowerCase();
        String lowerKey = keyword.toLowerCase();

        int start = 0;
        int idx = lowerFull.indexOf(lowerKey, start);

        while (idx != -1) {
            if (idx > start) {
                Text normal = new Text(fullText.substring(start, idx));
                normal.setStyle("-fx-fill: " + textFill + "; -fx-font-size: 13px;");
                flow.getChildren().add(normal);
            }

            Label badge = new Label(fullText.substring(idx, idx + keyword.length()));
            badge.setStyle("-fx-background-color: #FEF3C7; -fx-text-fill: #92400E; -fx-font-weight: bold; -fx-padding: 0 4; -fx-background-radius: 4px; -fx-font-size: 12.5px;");
            flow.getChildren().add(badge);

            start = idx + keyword.length();
            idx = lowerFull.indexOf(lowerKey, start);
        }

        if (start < fullText.length()) {
            Text tail = new Text(fullText.substring(start));
            tail.setStyle("-fx-fill: " + textFill + "; -fx-font-size: 13px;");
            flow.getChildren().add(tail);
        }

        return flow;
    }

    public void show() {
        dialogStage.setOnShown(e -> {
            JavaFXTheme.centerStageOnOwner(dialogStage, ownerStage);
            JavaFXTheme.applyModalEntrance(modalCardRoot != null ? modalCardRoot : dialogStage.getScene().getRoot());
            txtSearchInput.requestFocus();
        });
        dialogStage.show();
    }

    public void showAndWait() {
        dialogStage.setOnShown(e -> {
            JavaFXTheme.centerStageOnOwner(dialogStage, ownerStage);
            JavaFXTheme.applyModalEntrance(modalCardRoot != null ? modalCardRoot : dialogStage.getScene().getRoot());
            txtSearchInput.requestFocus();
        });
        dialogStage.showAndWait();
    }
}
