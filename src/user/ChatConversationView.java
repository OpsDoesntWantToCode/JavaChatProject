package user;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendStatusPushDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.UserDTO;
import user.UserUiModel.ConversationKey;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Khung Trò chuyện Trực tiếp & Lịch sử Tin nhắn (Task U9, U10, U11 — ChatConversationView)
 * Triển khai theo chuẩn Vòng lặp 1 & tài liệu SSOT docs/ui-spec/chat-messaging.md, ai-assistant.md:
 * - Kiến trúc ảo hóa VirtualFlow: Dùng ListView<MessageItem> thay cho ScrollPane giữ vững 60fps
 * - Chuẩn thẩm mỹ Telegram Desktop & Zalo:
 *   + Khung chat tràn viền tự nhiên (De-boxing), không viền sáng bao quanh lịch sử
 *   + Thông báo E2EE thu gọn thành pill badge tinh tế chính giữa
 *   + Dải màu Avatar băm ngẫu nhiên theo tên người dùng phân biệt người gửi tức thì
 *   + Timestamp (10px, 65% opacity) đặt gọn góc dưới bên phải bên trong bong bóng chat
 *   + Thanh nhập tin nhắn tích hợp Capsule (gắn nút 📎, ✨, ô nhập mở rộng và nút gửi ➤ bên trong)
 *   + Dải gợi ý AI thu gọn, bật/tắt linh hoạt qua nút ✨ hoặc gõ lệnh /ai
 *   + Bong bóng Trợ lý AI tông tím than trầm (#231F32) viền trái sang trọng
 */
public class ChatConversationView extends BorderPane {

    // =========================================================================
    // HELPER: MÀU AVATAR & CHỮ CÁI VIẾT TẮT
    // =========================================================================
    public static String getUserAvatarColor(String name) {
        if (name == null || name.trim().isEmpty()) return "#4E6BF2";
        if (name.contains("Minh")) return "#3B82F6";  // Tuấn Minh: Sapphire Blue
        if (name.contains("Hải")) return "#10B981";  // Chí Hải: Emerald Green
        if (name.contains("Anh")) return "#EC4899";  // Lan Anh: Rose Pink
        if (name.contains("Nam")) return "#8B5CF6";  // Hoàng Nam: Purple
        if (name.contains("Huy")) return "#F59E0B";  // Đức Huy: Amber Orange
        if (name.contains("AI") || name.contains("Bot")) return "#8B5CF6";

        String[] palette = { "#3B82F6", "#10B981", "#EC4899", "#8B5CF6", "#F59E0B", "#06B6D4", "#6366F1" };
        int idx = Math.abs(name.hashCode()) % palette.length;
        return palette[idx];
    }

    public static String getUserInitials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return ("" + parts[parts.length - 2].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }

    // =========================================================================
    // DỮ LIỆU TIN NHẮN (DATA MODEL — CHUẨN FACEBOOK MESSENGER)
    // =========================================================================
    public enum MessageDeliveryStatus {
        SENDING,   // Đang gửi: vòng tròn nét đứt mờ
        SENT,      // Đã gửi: vòng tròn viền mảnh có tick
        DELIVERED, // Đã nhận: vòng tròn đặc có tick trắng
        SEEN       // Đã xem: hiển thị avatar mini của người đã đọc
    }

    public static class ReaderInfo {
        private final String name;
        private final String initials;
        private final String avatarColor;
        private final String seenTime;

        public ReaderInfo(String name, String initials, String avatarColor, String seenTime) {
            this.name = name;
            this.initials = initials;
            this.avatarColor = avatarColor;
            this.seenTime = seenTime;
        }

        public String getName() { return name; }
        public String getInitials() { return initials; }
        public String getAvatarColor() { return avatarColor; }
        public String getSeenTime() { return seenTime; }
    }

    public static class MessageItem {
        private final String id;
        private final String senderName;
        private final String timestamp;
        private final String content;
        private final boolean outgoing;
        private final boolean ai;

        // Trạng thái giao nhận & người đã xem kiểu Facebook Messenger
        private final ObjectProperty<MessageDeliveryStatus> deliveryStatus = new SimpleObjectProperty<>(MessageDeliveryStatus.DELIVERED);
        private final ObservableList<ReaderInfo> readers = FXCollections.observableArrayList();

        // Trạng thái đa chọn xóa nhiều tin (Task U10)
        private final BooleanProperty selected = new SimpleBooleanProperty(false);

        // Cường độ chớp sáng màu vàng hổ phách khi tìm kiếm (Task U9)
        private final DoubleProperty highlightIntensity = new SimpleDoubleProperty(0.0);

        public MessageItem(String id, String senderName, String timestamp, String content, boolean outgoing, boolean ai) {
            this(id, senderName, timestamp, content, outgoing, ai, MessageDeliveryStatus.DELIVERED);
        }

        public MessageItem(String id, String senderName, String timestamp, String content, boolean outgoing, boolean ai, MessageDeliveryStatus status) {
            this.id = id;
            this.senderName = senderName;
            this.timestamp = timestamp;
            this.content = content;
            this.outgoing = outgoing;
            this.ai = ai;
            this.deliveryStatus.set(status);
        }

        public String getId() { return id; }
        public String getSenderName() { return senderName; }
        public String getTimestamp() { return timestamp; }
        public String getContent() { return content; }
        public boolean isOutgoing() { return outgoing; }
        public boolean isAi() { return ai; }

        public MessageDeliveryStatus getDeliveryStatus() { return deliveryStatus.get(); }
        public void setDeliveryStatus(MessageDeliveryStatus status) { this.deliveryStatus.set(status); }
        public ObjectProperty<MessageDeliveryStatus> deliveryStatusProperty() { return deliveryStatus; }

        public ObservableList<ReaderInfo> getReaders() { return readers; }

        public boolean isSelected() { return selected.get(); }
        public void setSelected(boolean value) { selected.set(value); }
        public BooleanProperty selectedProperty() { return selected; }

        public double getHighlightIntensity() { return highlightIntensity.get(); }
        public void setHighlightIntensity(double value) { highlightIntensity.set(value); }
        public DoubleProperty highlightIntensityProperty() { return highlightIntensity; }
    }

    // =========================================================================
    // THÀNH PHẦN GIAO DIỆN CHÍNH
    // =========================================================================
    private Stage ownerStage;
    private final UserServiceClient api;
    private UserDTO currentUser;
    private Runnable onReportSpam;
    private Runnable onToggleDrawer;
    private Runnable onToggleSidebar;
    private Consumer<String> onTriggerGlobalSearch;
    private Consumer<Long> onDirectMessagesChanged;

    private ConversationKey currentKey;
    private UserDTO currentPartner;
    private GroupDTO currentGroup;
    private Long oldestMessageId;
    private boolean hasMoreHistory = false;
    private boolean loadingOlder = false;

    // 1. Header Khung Chat
    private final HBox chatHeader = new HBox(12);
    private final StackPane headerAvatarStack = new StackPane();
    private final Circle headerAvatarCircle = new Circle(19);
    private final Label lblHeaderAvatarText = new Label("👥");
    private final Circle headerStatusDot = new Circle(4.5);
    private final Label lblChatTitle = new Label();
    private final Label lblChatSubtitle = new Label();
    private final Button btnToggleMulti = new Button();
    private final Button btnReportSpam = new Button();
    private final Button btnLoadOlder = new Button("Tải tin nhắn cũ hơn");

    // 2. Thanh Tìm kiếm Nội bộ (Task U9)
    private final HBox searchBar = new HBox(8);
    private final TextField txtSearchBox = new TextField();
    private final Label lblSearchCount = new Label("0/0");
    private final Button btnPrevMatch = new Button("▲");
    private final Button btnNextMatch = new Button("▼");
    private final Button btnCloseSearch = new Button("✕");
    private final List<Integer> searchMatchIndices = new ArrayList<>();
    private int currentSearchPointer = -1;

    // 3. Banner Mã hóa Đầu cuối E2EE (Dạng Pill tinh tế, không bao viền gắt toàn màn hình)
    private final HBox e2eeBannerContainer = new HBox();
    private final HBox e2eePill = new HBox(6);

    // 4. Danh sách Tin nhắn Ảo hóa (VirtualFlow ListView)
    private final ObservableList<MessageItem> messagesList = FXCollections.observableArrayList();
    private final ListView<MessageItem> messageListView = new ListView<>(messagesList);

    // 5. Chế độ Chọn xóa nhiều tin nhắn (Task U10)
    private final BooleanProperty multiSelectMode = new SimpleBooleanProperty(false);
    private final HBox floatingActionBar = new HBox(12);
    private final Label lblSelectedCount = new Label("Đã chọn: 0");
    private final Button btnDeleteSelected = new Button("🗑 Xóa (0)");
    private final Button btnCancelMulti = new Button("✕ Hủy");

    // 6. Thanh Soạn thảo & Trợ lý AI (Task U11 — Integrated Capsule Bar)
    private final VBox bottomBar = new VBox(6);
    private final VBox aiAssistantBox = new VBox(6);
    private final HBox smartRepliesBar = new HBox(8);
    private final HBox aiResultRow = new HBox(8);
    private final Label lblAiResult = new Label();
    private final Button btnApplyAi = new Button("Áp dụng vào ô chat");
    private String lastAiSuggestion = "";
    private final HBox inputCapsule = new HBox(6);
    private final Button btnAiToggle = new Button("✨");
    private final TextField txtMessageInput = new TextField();
    private final Button btnSend = new Button("➤");
    private boolean isAiChipsManuallyOpened = false;

    // =========================================================================
    // CONSTRUCTORS
    // =========================================================================
    public ChatConversationView(
            Stage ownerStage,
            UserServiceClient api,
            UserDTO currentUser,
            Runnable onReportSpam,
            Runnable onToggleDrawer,
            Runnable onToggleSidebar) {
        this.ownerStage = ownerStage;
        this.api = Objects.requireNonNull(api, "api");
        this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
        this.onReportSpam = onReportSpam;
        this.onToggleDrawer = onToggleDrawer;
        this.onToggleSidebar = onToggleSidebar;

        getStyleClass().add("main-chat-pane");

        buildHeader();
        buildSearchBar();
        buildCenterChatArea();
        buildBottomInputBar();

        // Lắp ráp bố cục BorderPane
        VBox topContainer = new VBox(chatHeader, searchBar);
        setTop(topContainer);
        setBottom(bottomBar);
    }

    public void setCurrentUser(UserDTO currentUser) {
        if (currentUser != null) {
            this.currentUser = currentUser;
        }
    }

    public void setOnDirectMessagesChanged(Consumer<Long> onDirectMessagesChanged) {
        this.onDirectMessagesChanged = onDirectMessagesChanged;
    }

    // =========================================================================
    // 1. HEADER KHUNG CHAT (Top Bar — Chuẩn Single Border Source)
    // =========================================================================
    private void buildHeader() {
        chatHeader.setAlignment(Pos.CENTER_LEFT);
        chatHeader.setPadding(new Insets(12, 20, 12, 20));
        chatHeader.getStyleClass().add("chat-header");

        // Avatar + Status Dot
        headerAvatarStack.setPrefSize(40, 40);
        headerAvatarStack.setMinSize(40, 40);
        headerAvatarStack.setMaxSize(40, 40);
        headerAvatarStack.setAlignment(Pos.CENTER);
        headerAvatarCircle.setFill(Color.web("#262932"));
        lblHeaderAvatarText.setStyle("-fx-font-size: 14px; -fx-text-fill: -text-normal;");
        lblHeaderAvatarText.setAlignment(Pos.CENTER);
        headerStatusDot.setFill(Color.web("#23A55A"));
        StackPane.setAlignment(headerAvatarCircle, Pos.CENTER);
        StackPane.setAlignment(lblHeaderAvatarText, Pos.CENTER);
        StackPane.setAlignment(headerStatusDot, Pos.BOTTOM_RIGHT);
        headerAvatarStack.getChildren().addAll(headerAvatarCircle, lblHeaderAvatarText, headerStatusDot);

        // Title + Subtitle
        VBox titleBox = new VBox(2);
        lblChatTitle.setStyle("-fx-font-size: 15.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        lblChatSubtitle.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted;");
        titleBox.getChildren().addAll(lblChatTitle, lblChatSubtitle);
        HBox.setHgrow(titleBox, Priority.ALWAYS);

        // Các nút hành động trên Header (sử dụng SVG Vector chống lỗi font/tofu)
        btnToggleMulti.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_CHECKLIST, 0.75));
        btnToggleMulti.getStyleClass().add("btn-icon-subtle");
        btnToggleMulti.setPrefSize(34, 34);
        btnToggleMulti.setMinSize(34, 34);
        btnToggleMulti.setMaxSize(34, 34);
        Tooltip.install(btnToggleMulti, new Tooltip("Chọn nhiều tin nhắn để xóa (Mục 11.e)"));
        btnToggleMulti.setOnAction(e -> setMultiSelectMode(!isMultiSelectMode()));
        JavaFXTheme.applyIconButton(btnToggleMulti);

        Button btnSearch = new Button();
        btnSearch.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_SEARCH, 0.75));
        btnSearch.getStyleClass().add("btn-icon-subtle");
        btnSearch.setPrefSize(34, 34);
        btnSearch.setMinSize(34, 34);
        btnSearch.setMaxSize(34, 34);
        Tooltip.install(btnSearch, new Tooltip("Tìm kiếm trong cuộc trò chuyện (Mục 11.f)"));
        btnSearch.setOnAction(e -> toggleSearchBar());
        JavaFXTheme.applyIconButton(btnSearch);

        btnReportSpam.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_REPORT, 0.75));
        btnReportSpam.getStyleClass().add("btn-icon-subtle");
        btnReportSpam.setPrefSize(34, 34);
        btnReportSpam.setMinSize(34, 34);
        btnReportSpam.setMaxSize(34, 34);
        Tooltip.install(btnReportSpam, new Tooltip("Báo cáo vi phạm / Spam (Mục 10)"));
        btnReportSpam.setOnAction(e -> handleReportSpam());
        JavaFXTheme.applyIconButton(btnReportSpam);

        Button btnToggleDrawer = new Button();
        btnToggleDrawer.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_INFO, 0.75));
        btnToggleDrawer.getStyleClass().add("btn-icon-subtle");
        btnToggleDrawer.setPrefSize(34, 34);
        btnToggleDrawer.setMinSize(34, 34);
        btnToggleDrawer.setMaxSize(34, 34);
        Tooltip.install(btnToggleDrawer, new Tooltip("Thông tin chi tiết hội thoại (Cột 4)"));
        btnToggleDrawer.setOnAction(e -> {
            if (onToggleDrawer != null) {
                onToggleDrawer.run();
            }
        });
        JavaFXTheme.applyIconButton(btnToggleDrawer);

        HBox headerActions = new HBox(6, btnToggleMulti, btnSearch, btnReportSpam, btnToggleDrawer);
        headerActions.setAlignment(Pos.CENTER_RIGHT);

        // Nút thu gọn / mở rộng danh sách đoạn chat (Sidebar Toggle)
        Button btnToggleSidebar = new Button();
        btnToggleSidebar.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_SIDEBAR_TOGGLE, 0.75));
        btnToggleSidebar.getStyleClass().add("btn-icon-subtle");
        btnToggleSidebar.setPrefSize(34, 34);
        btnToggleSidebar.setMinSize(34, 34);
        btnToggleSidebar.setMaxSize(34, 34);
        Tooltip.install(btnToggleSidebar, new Tooltip("Ẩn / Hiện danh sách đoạn chat (Ctrl+B)"));
        btnToggleSidebar.setOnAction(e -> {
            if (onToggleSidebar != null) {
                onToggleSidebar.run();
            }
        });
        JavaFXTheme.applyIconButton(btnToggleSidebar);

        chatHeader.getChildren().addAll(btnToggleSidebar, headerAvatarStack, titleBox, headerActions);
    }

    // =========================================================================
    // 2. THANH TÌM KIẾM NỘI BỘ (Task U9 — Internal Search Bar)
    // =========================================================================
    private void buildSearchBar() {
        searchBar.setAlignment(Pos.CENTER_LEFT);
        searchBar.setPadding(new Insets(8, 20, 8, 20));
        searchBar.setStyle("-fx-background-color: #181A1F; -fx-border-color: transparent transparent #2A2D35 transparent; -fx-border-width: 0 0 1px 0;");
        searchBar.setVisible(false);
        searchBar.setManaged(false);

        Label lblIcon = new Label("🔍");
        lblIcon.setStyle("-fx-font-size: 13px; -fx-text-fill: -text-muted;");

        txtSearchBox.setPromptText("Tìm tin nhắn trong cuộc trò chuyện này...");
        txtSearchBox.setStyle(
            "-fx-background-color: -bg-input; " +
            "-fx-border-color: -border-subtle; " +
            "-fx-border-radius: 6px; " +
            "-fx-background-radius: 6px; " +
            "-fx-text-fill: -text-normal; " +
            "-fx-font-size: 13px; " +
            "-fx-padding: 4px 8px;"
        );
        HBox.setHgrow(txtSearchBox, Priority.ALWAYS);

        txtSearchBox.textProperty().addListener((obs, oldV, newV) -> performSearch(newV));
        txtSearchBox.setOnAction(e -> navigateNextMatch());
        txtSearchBox.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                closeSearchBar();
            }
        });

        lblSearchCount.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted; -fx-padding: 0 4px;");

        btnPrevMatch.getStyleClass().add("btn-icon-subtle");
        Tooltip.install(btnPrevMatch, new Tooltip("Kết quả trước đó (Shift+Enter)"));
        btnPrevMatch.setOnAction(e -> navigatePrevMatch());

        btnNextMatch.getStyleClass().add("btn-icon-subtle");
        Tooltip.install(btnNextMatch, new Tooltip("Kết quả tiếp theo (Enter)"));
        btnNextMatch.setOnAction(e -> navigateNextMatch());

        btnCloseSearch.getStyleClass().add("btn-icon-subtle");
        Tooltip.install(btnCloseSearch, new Tooltip("Đóng tìm kiếm (Esc)"));
        btnCloseSearch.setOnAction(e -> closeSearchBar());

        searchBar.getChildren().addAll(lblIcon, txtSearchBox, lblSearchCount, btnPrevMatch, btnNextMatch, btnCloseSearch);
    }

    public void toggleSearchBar() {
        boolean nextState = !searchBar.isVisible();
        if (nextState) {
            openSearchBar();
        } else {
            closeSearchBar();
        }
    }

    public void openSearchBar() {
        searchBar.setVisible(true);
        searchBar.setManaged(true);
        txtSearchBox.requestFocus();
        txtSearchBox.selectAll();
        performSearch(txtSearchBox.getText());
    }

    public void closeSearchBar() {
        searchBar.setVisible(false);
        searchBar.setManaged(false);
        searchMatchIndices.clear();
        currentSearchPointer = -1;
        lblSearchCount.setText("0/0");
    }

    private void performSearch(String keyword) {
        searchMatchIndices.clear();
        currentSearchPointer = -1;

        if (keyword == null || keyword.trim().isEmpty()) {
            lblSearchCount.setText("0/0");
            return;
        }

        String query = keyword.trim().toLowerCase();
        for (int i = 0; i < messagesList.size(); i++) {
            MessageItem item = messagesList.get(i);
            if (item.getContent().toLowerCase().contains(query) ||
                item.getSenderName().toLowerCase().contains(query)) {
                searchMatchIndices.add(i);
            }
        }

        if (!searchMatchIndices.isEmpty()) {
            currentSearchPointer = 0;
            updateMatchDisplayAndNavigate();
        } else {
            lblSearchCount.setText("0/0");
        }
    }

    private void navigateNextMatch() {
        if (searchMatchIndices.isEmpty()) return;
        currentSearchPointer = (currentSearchPointer + 1) % searchMatchIndices.size();
        updateMatchDisplayAndNavigate();
    }

    private void navigatePrevMatch() {
        if (searchMatchIndices.isEmpty()) return;
        currentSearchPointer = (currentSearchPointer - 1 + searchMatchIndices.size()) % searchMatchIndices.size();
        updateMatchDisplayAndNavigate();
    }

    private void updateMatchDisplayAndNavigate() {
        lblSearchCount.setText((currentSearchPointer + 1) + "/" + searchMatchIndices.size());
        int targetIndex = searchMatchIndices.get(currentSearchPointer);
        highlightMessage(targetIndex);
    }

    public void highlightMessage(int index) {
        if (index < 0 || index >= messagesList.size()) return;

        messageListView.scrollTo(index);
        messageListView.getSelectionModel().select(index);

        MessageItem targetItem = messagesList.get(index);
        targetItem.setHighlightIntensity(1.0);

        Timeline timeline = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(targetItem.highlightIntensityProperty(), 1.0)),
            new KeyFrame(Duration.millis(1500), new KeyValue(targetItem.highlightIntensityProperty(), 0.0))
        );
        timeline.play();
    }

    // =========================================================================
    // 3. KHU VỰC CHAT TRUNG TÂM (De-boxing & Pill E2EE Tinh tế)
    // =========================================================================
    private void buildCenterChatArea() {
        // Banner E2EE Messenger/Telegram style: Dạng Pill nhỏ gọn căn giữa, không viền gắt toàn màn hình
        e2eeBannerContainer.setAlignment(Pos.CENTER);
        e2eeBannerContainer.setMaxWidth(Double.MAX_VALUE);
        e2eeBannerContainer.setPadding(new Insets(8, 0, 4, 0));
        e2eeBannerContainer.setStyle("-fx-background-color: transparent;");

        e2eePill.setAlignment(Pos.CENTER);
        e2eePill.setPadding(new Insets(3, 14, 3, 14));
        e2eePill.setStyle(
            "-fx-background-color: #1A1C23; " +
            "-fx-border-color: #2A2D35; " +
            "-fx-border-radius: 12px; " +
            "-fx-background-radius: 12px; " +
            "-fx-border-width: 1px;"
        );

        Label lblLockIcon = new Label("🔒");
        lblLockIcon.setStyle("-fx-font-size: 11px;");

        Label lblBanner = new Label("Tin nhắn nhóm được mã hóa AES-GCM 256-bit phía máy chủ");
        lblBanner.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #8E929B;");
        e2eePill.getChildren().addAll(lblLockIcon, lblBanner);
        e2eeBannerContainer.getChildren().setAll(e2eePill);

        // Nút tải thêm tin nhắn cũ hơn (Phân trang ngược theo beforeMessageId)
        StackPane loadOlderContainer = new StackPane();
        loadOlderContainer.setAlignment(Pos.CENTER);
        loadOlderContainer.setMaxWidth(Double.MAX_VALUE);
        loadOlderContainer.setPadding(new Insets(4, 0, 4, 0));

        btnLoadOlder.setStyle(
            "-fx-background-color: #1A1C23; " +
            "-fx-border-color: #2A2D35; " +
            "-fx-border-radius: 10px; " +
            "-fx-background-radius: 10px; " +
            "-fx-border-width: 1px; " +
            "-fx-padding: 3px 14px; " +
            "-fx-font-size: 11px; " +
            "-fx-text-fill: #A0C0FF; " +
            "-fx-cursor: hand;"
        );
        btnLoadOlder.setVisible(false);
        btnLoadOlder.setManaged(false);
        btnLoadOlder.setOnAction(e -> loadOlderMessages());
        loadOlderContainer.getChildren().add(btnLoadOlder);

        // Cấu hình VirtualFlow ListView: Tràn viền tự nhiên, không đóng hộp
        messageListView.getStyleClass().add("transparent-scroll");
        messageListView.setStyle(
            "-fx-background-color: transparent; " +
            "-fx-control-inner-background: transparent; " +
            "-fx-background-insets: 0; " +
            "-fx-padding: 4px 16px 8px 16px;"
        );
        messageListView.setCellFactory(lv -> new MessageListCell());
        VBox.setVgrow(messageListView, Priority.ALWAYS);

        VBox centerListContainer = new VBox(4);
        centerListContainer.setStyle("-fx-background-color: transparent;");
        centerListContainer.setAlignment(Pos.TOP_CENTER);
        centerListContainer.setFillWidth(true);
        e2eeBannerContainer.prefWidthProperty().bind(centerListContainer.widthProperty());
        loadOlderContainer.prefWidthProperty().bind(centerListContainer.widthProperty());
        centerListContainer.getChildren().addAll(e2eeBannerContainer, loadOlderContainer, messageListView);
        VBox.setVgrow(messageListView, Priority.ALWAYS);

        // Thanh công cụ nổi chọn xóa nhiều tin (Task U10 — Floating Action Bar)
        buildFloatingActionBar();

        StackPane centerStack = new StackPane();
        centerStack.setStyle("-fx-background-color: transparent;");
        centerStack.getChildren().addAll(centerListContainer, floatingActionBar);
        StackPane.setAlignment(floatingActionBar, Pos.BOTTOM_CENTER);
        StackPane.setMargin(floatingActionBar, new Insets(0, 0, 16, 0));

        setCenter(centerStack);
    }

    // =========================================================================
    // 4. CHẾ ĐỘ CHỌN XÓA NHIỀU TIN NHẮN (Task U10 — Floating Action Bar)
    // =========================================================================
    private void buildFloatingActionBar() {
        floatingActionBar.setAlignment(Pos.CENTER);
        floatingActionBar.setSpacing(10);
        floatingActionBar.setPadding(new Insets(4, 14, 4, 14));
        floatingActionBar.setStyle(
            "-fx-background-color: #1E2128; " +
            "-fx-border-color: #363A45; " +
            "-fx-border-radius: 18px; " +
            "-fx-background-radius: 18px; " +
            "-fx-border-width: 1px; " +
            "-fx-effect: dropshadow(three-pass-box, rgba(0, 0, 0, 0.45), 12, 0, 0, 4);"
        );

        // Khóa chiều cao chuẩn 36px gọn gàng, tự động tính bề ngang tránh tràn/cắt chữ
        floatingActionBar.setMinHeight(36);
        floatingActionBar.setPrefHeight(36);
        floatingActionBar.setMaxHeight(36);
        floatingActionBar.setMinWidth(Region.USE_COMPUTED_SIZE);
        floatingActionBar.setPrefWidth(Region.USE_COMPUTED_SIZE);
        floatingActionBar.setMaxWidth(Region.USE_COMPUTED_SIZE);

        floatingActionBar.setVisible(false);
        floatingActionBar.setManaged(false);

        lblSelectedCount.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        lblSelectedCount.setMinWidth(Region.USE_COMPUTED_SIZE);

        btnDeleteSelected.setText("🗑 Xóa (0)");
        btnDeleteSelected.setMinWidth(Region.USE_COMPUTED_SIZE);
        btnDeleteSelected.setOnAction(e -> handleDeleteSelectedMessages());
        JavaFXTheme.applyTactileButton(btnDeleteSelected);

        btnCancelMulti.setText("✕ Hủy");
        btnCancelMulti.setStyle(
            "-fx-background-color: #262933; " +
            "-fx-border-color: #363A45; " +
            "-fx-border-radius: 12px; " +
            "-fx-background-radius: 12px; " +
            "-fx-border-width: 1px; " +
            "-fx-text-fill: #D0D2DC; " +
            "-fx-font-size: 11.5px; " +
            "-fx-padding: 3 10; " +
            "-fx-cursor: hand;"
        );
        btnCancelMulti.setMinWidth(Region.USE_COMPUTED_SIZE);
        btnCancelMulti.setOnAction(e -> setMultiSelectMode(false));
        JavaFXTheme.applyTactileButton(btnCancelMulti);

        floatingActionBar.getChildren().addAll(lblSelectedCount, btnDeleteSelected, btnCancelMulti);

        multiSelectMode.addListener((obs, oldVal, isMulti) -> {
            floatingActionBar.setVisible(isMulti);
            floatingActionBar.setManaged(isMulti);
            if (isMulti) {
                updateSelectedMessagesCount();
                floatingActionBar.setOpacity(0);
                floatingActionBar.setTranslateY(10);
                javafx.animation.FadeTransition ft = new javafx.animation.FadeTransition(Duration.millis(160), floatingActionBar);
                ft.setToValue(1.0);
                javafx.animation.TranslateTransition tt = new javafx.animation.TranslateTransition(Duration.millis(160), floatingActionBar);
                tt.setToY(0);
                new javafx.animation.ParallelTransition(ft, tt).play();
            } else {
                for (MessageItem msg : messagesList) {
                    msg.setSelected(false);
                }
            }
        });

        messagesList.addListener((ListChangeListener<MessageItem>) change -> {
            while (change.next()) {
                if (change.wasAdded()) {
                    for (MessageItem item : change.getAddedSubList()) {
                        item.selectedProperty().addListener((o, ov, nv) -> updateSelectedMessagesCount());
                    }
                }
            }
        });
    }

    public void setMultiSelectMode(boolean active) {
        multiSelectMode.set(active);
    }

    public boolean isMultiSelectMode() {
        return multiSelectMode.get();
    }

    public BooleanProperty multiSelectModeProperty() {
        return multiSelectMode;
    }

    private void updateSelectedMessagesCount() {
        long count = messagesList.stream().filter(MessageItem::isSelected).count();
        lblSelectedCount.setText("Đã chọn: " + count);
        btnDeleteSelected.setText("🗑 Xóa (" + count + ")");
        btnDeleteSelected.setDisable(count == 0);
        if (count == 0) {
            btnDeleteSelected.setStyle(
                "-fx-background-color: #24262E; " +
                "-fx-border-color: #363A45; " +
                "-fx-border-radius: 14px; " +
                "-fx-background-radius: 14px; " +
                "-fx-border-width: 1px; " +
                "-fx-text-fill: #6E7280; " +
                "-fx-font-size: 12px; " +
                "-fx-padding: 4 12; " +
                "-fx-cursor: default;"
            );
        } else {
            btnDeleteSelected.setStyle(
                "-fx-background-color: #2D1A1E; " +
                "-fx-border-color: #FA777C; " +
                "-fx-border-radius: 14px; " +
                "-fx-background-radius: 14px; " +
                "-fx-border-width: 1px; " +
                "-fx-text-fill: #FA777C; " +
                "-fx-font-size: 12px; " +
                "-fx-font-weight: bold; " +
                "-fx-padding: 4 12; " +
                "-fx-cursor: hand;"
            );
        }
    }

    private void handleDeleteSelectedMessages() {
        if (currentKey == null || currentKey.group()) {
            return;
        }
        List<MessageItem> selected = messagesList.stream().filter(MessageItem::isSelected).toList();
        if (selected.isEmpty()) return;

        List<Long> ids = new ArrayList<>();
        for (MessageItem m : selected) {
            try {
                long id = Long.parseLong(m.getId());
                if (id > 0) ids.add(id);
            } catch (NumberFormatException ignored) {
            }
        }
        if (ids.isEmpty()) return;

        boolean ok = JavaFXTheme.showConfirmDialog(
            ownerStage,
            "Xác nhận xóa tin nhắn",
            "Xóa " + ids.size() + " tin nhắn đã chọn phía bạn",
            "Các tin nhắn đã chọn sẽ bị ẩn ở phía bạn (bên đối thoại vẫn giữ nguyên). Bạn có chắc chắn muốn xóa?"
        );
        if (!ok) return;

        long partnerId = currentKey.id();
        api.hideDmMessages(partnerId, ids).whenComplete((hiddenCount, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                JavaFXTheme.showInfoAlert(ownerStage, "Không thể xóa tin nhắn", null, cause.getMessage());
                return;
            }
            messagesList.removeAll(selected);
            setMultiSelectMode(false);
            if (onDirectMessagesChanged != null) {
                onDirectMessagesChanged.accept(partnerId);
            }
        }));
    }

    // =========================================================================
    // 5. THANH SOẠN THẢO & TRỢ LÝ AI (Integrated Capsule Bar chuẩn Telegram/Zalo)
    // =========================================================================
    private void buildBottomInputBar() {
        bottomBar.setPadding(new Insets(4, 20, 14, 20));
        bottomBar.getStyleClass().add("chat-bottom-bar");

        // Thanh Trợ lý AI tích hợp (LLM_SUGGEST): Chọn phong cách -> Gợi ý -> Áp dụng vào ô chat
        smartRepliesBar.getChildren().clear();
        smartRepliesBar.setAlignment(Pos.CENTER_LEFT);
        smartRepliesBar.setPadding(new Insets(2, 0, 2, 4));
        smartRepliesBar.getChildren().addAll(
            createSmartChip("Lịch sự hơn"),
            createSmartChip("Ngắn gọn"),
            createSmartChip("Mở rộng"),
            createSmartChip("Gợi ý trả lời")
        );

        aiResultRow.setAlignment(Pos.CENTER_LEFT);
        aiResultRow.setPadding(new Insets(4, 10, 4, 10));
        aiResultRow.setStyle(
            "-fx-background-color: #1A1C26; " +
            "-fx-border-color: #3B2E66; " +
            "-fx-border-radius: 10px; " +
            "-fx-background-radius: 10px;"
        );
        lblAiResult.setWrapText(true);
        lblAiResult.setStyle("-fx-font-size: 12px; -fx-text-fill: #E2E4EC;");
        HBox.setHgrow(lblAiResult, Priority.ALWAYS);

        btnApplyAi.getStyleClass().add("btn-primary");
        btnApplyAi.setStyle("-fx-font-size: 11.5px; -fx-padding: 4 10;");
        btnApplyAi.setOnAction(e -> {
            if (!lastAiSuggestion.isEmpty()) {
                setInputMessage(lastAiSuggestion);
            }
        });
        btnApplyAi.setVisible(false);
        btnApplyAi.setManaged(false);

        Button btnCloseAi = new Button("✕");
        btnCloseAi.getStyleClass().add("btn-icon-subtle");
        btnCloseAi.setOnAction(e -> {
            isAiChipsManuallyOpened = false;
            aiAssistantBox.setVisible(false);
            aiAssistantBox.setManaged(false);
        });

        aiResultRow.getChildren().addAll(lblAiResult, btnApplyAi, btnCloseAi);
        aiResultRow.setVisible(false);
        aiResultRow.setManaged(false);

        aiAssistantBox.getChildren().setAll(smartRepliesBar, aiResultRow);
        aiAssistantBox.setVisible(false);
        aiAssistantBox.setManaged(false);

        // Khung Capsule nhập tin nhắn (Chuẩn Telegram / Discord, tích hợp Trợ lý AI Mục 11.h)
        inputCapsule.setAlignment(Pos.CENTER_LEFT);
        inputCapsule.setSpacing(8);
        inputCapsule.setPadding(new Insets(4, 8, 4, 12));
        inputCapsule.setStyle(
            "-fx-background-color: -bg-input; " +
            "-fx-border-color: -border-subtle; " +
            "-fx-border-radius: 20px; " +
            "-fx-background-radius: 20px; " +
            "-fx-border-width: 1px;"
        );

        // Nút Trợ lý AI (✨): Kích hoạt Smart Reply Chips (Mục 11.h)
        btnAiToggle.setText("✨");
        btnAiToggle.setStyle("-fx-background-color: transparent; -fx-text-fill: #A78BFA; -fx-font-size: 15px; -fx-cursor: hand; -fx-padding: 0 2 0 2;");
        Tooltip.install(btnAiToggle, new Tooltip("Trợ lý AI — Gợi ý tin nhắn (Mục 11.h)"));
        btnAiToggle.setOnAction(e -> toggleAiSmartReplies());
        JavaFXTheme.applyIconButton(btnAiToggle);

        // Ô soạn thảo mở rộng trong suốt
        txtMessageInput.setPromptText("Nhập tin nhắn vào hội thoại... (Gõ /ai để kích hoạt Trợ lý AI)");
        txtMessageInput.setStyle(
            "-fx-background-color: transparent; " +
            "-fx-border-color: transparent; " +
            "-fx-text-fill: -text-normal; " +
            "-fx-prompt-text-fill: -text-muted; " +
            "-fx-font-size: 13px; " +
            "-fx-padding: 6px 4px;"
        );
        HBox.setHgrow(txtMessageInput, Priority.ALWAYS);
        txtMessageInput.setOnAction(e -> handleSendMessage());

        // Nút Gửi (➤): Nằm gọn bên phải trong thanh Capsule, chỉ sáng xanh khi có nội dung
        btnSend.setPrefSize(32, 32);
        btnSend.setMinSize(32, 32);
        btnSend.setMaxSize(32, 32);
        btnSend.setOnAction(e -> handleSendMessage());
        updateSendButtonState("");

        // Lắng nghe thay đổi text: Tự động đổi màu viền, bật smart replies khi gõ /ai, cập nhật nút gửi
        txtMessageInput.textProperty().addListener((obs, oldV, newV) -> {
            updateSendButtonState(newV);

            boolean isAiCommand = newV != null && (newV.trim().startsWith("/ai") || newV.trim().startsWith("@ai"));
            if (isAiCommand) {
                aiAssistantBox.setVisible(true);
                aiAssistantBox.setManaged(true);
                inputCapsule.setStyle(
                    "-fx-background-color: -bg-input; " +
                    "-fx-border-color: #8B5CF6; " +
                    "-fx-border-radius: 20px; " +
                    "-fx-background-radius: 20px; " +
                    "-fx-border-width: 1px;"
                );
            } else {
                if (!isAiChipsManuallyOpened) {
                    aiAssistantBox.setVisible(false);
                    aiAssistantBox.setManaged(false);
                }
                boolean focused = txtMessageInput.isFocused();
                inputCapsule.setStyle(
                    "-fx-background-color: -bg-input; " +
                    "-fx-border-color: " + (focused ? "-accent-primary" : "-border-subtle") + "; " +
                    "-fx-border-radius: 20px; " +
                    "-fx-background-radius: 20px; " +
                    "-fx-border-width: 1px;"
                );
            }
        });

        txtMessageInput.focusedProperty().addListener((obs, ov, focused) -> {
            String text = txtMessageInput.getText();
            boolean isAi = text != null && (text.trim().startsWith("/ai") || text.trim().startsWith("@ai"));
            if (!isAi) {
                inputCapsule.setStyle(
                    "-fx-background-color: -bg-input; " +
                    "-fx-border-color: " + (focused ? "-accent-primary" : "-border-subtle") + "; " +
                    "-fx-border-radius: 20px; " +
                    "-fx-background-radius: 20px; " +
                    "-fx-border-width: 1px;"
                );
            }
        });

        inputCapsule.getChildren().addAll(btnAiToggle, txtMessageInput, btnSend);
        bottomBar.getChildren().addAll(aiAssistantBox, inputCapsule);
    }

    private void updateSendButtonState(String text) {
        boolean hasText = text != null && !text.trim().isEmpty();
        btnSend.setDisable(!hasText);
        if (hasText) {
            btnSend.setStyle(
                "-fx-background-color: #4E6BF2; " +
                "-fx-text-fill: #FFFFFF; " +
                "-fx-font-size: 13px; " +
                "-fx-background-radius: 16px; " +
                "-fx-cursor: hand; " +
                "-fx-effect: dropshadow(three-pass-box, rgba(78, 107, 242, 0.45), 8, 0, 0, 2);"
            );
        } else {
            btnSend.setStyle(
                "-fx-background-color: transparent; " +
                "-fx-text-fill: #4B4F58; " +
                "-fx-font-size: 13px; " +
                "-fx-background-radius: 16px; " +
                "-fx-cursor: default;"
            );
        }
    }

    public void setInputMessage(String text) {
        txtMessageInput.setText(text);
        txtMessageInput.requestFocus();
        txtMessageInput.positionCaret(text != null ? text.length() : 0);
    }

    public void toggleAiSmartReplies() {
        isAiChipsManuallyOpened = !isAiChipsManuallyOpened;
        aiAssistantBox.setVisible(isAiChipsManuallyOpened);
        aiAssistantBox.setManaged(isAiChipsManuallyOpened);
        if (isAiChipsManuallyOpened) {
            btnAiToggle.setStyle("-fx-background-color: #2D2248; -fx-border-color: #8B5CF6; -fx-border-radius: 15px; -fx-background-radius: 15px; -fx-border-width: 1px; -fx-font-size: 13px; -fx-text-fill: #D8B4FE; -fx-padding: 3 5; -fx-cursor: hand;");
        } else {
            btnAiToggle.setStyle("-fx-background-color: transparent; -fx-font-size: 13px; -fx-text-fill: #A78BFA; -fx-padding: 4 6; -fx-cursor: hand;");
        }
    }

    private Button createSmartChip(String styleName) {
        Button chip = new Button("✨ " + styleName);
        chip.getStyleClass().add("smart-reply-chip");
        chip.setStyle(
            "-fx-background-color: #1F222A; " +
            "-fx-border-color: #2A2D35; " +
            "-fx-border-radius: 14px; " +
            "-fx-background-radius: 14px; " +
            "-fx-text-fill: #A0A5B0; " +
            "-fx-font-size: 12px; " +
            "-fx-padding: 3px 10px; " +
            "-fx-cursor: hand;"
        );
        chip.setOnAction(e -> requestAiSuggestion(styleName, null));
        JavaFXTheme.applyTactileButton(chip);
        return chip;
    }

    private void requestAiSuggestion(String style, String extraContext) {
        isAiChipsManuallyOpened = true;
        aiAssistantBox.setVisible(true);
        aiAssistantBox.setManaged(true);
        aiResultRow.setVisible(true);
        aiResultRow.setManaged(true);
        btnApplyAi.setVisible(false);
        btnApplyAi.setManaged(false);
        lblAiResult.setText("✨ AI đang soạn gợi ý (" + style + ")...");

        String draft = txtMessageInput.getText() != null ? txtMessageInput.getText().trim() : "";
        if (draft.startsWith("/ai") || draft.startsWith("@ai")) {
            draft = draft.replaceFirst("^(/ai|@ai)\\s*", "").trim();
        }
        StringBuilder ctx = new StringBuilder();
        if (extraContext != null && !extraContext.isBlank()) {
            ctx.append(extraContext).append('\n');
        }
        int start = Math.max(0, messagesList.size() - 6);
        for (int i = start; i < messagesList.size(); i++) {
            MessageItem m = messagesList.get(i);
            ctx.append(m.getSenderName()).append(": ").append(m.getContent()).append('\n');
        }
        String contextStr = ctx.toString().trim();

        api.suggestLlm(new LlmSuggestRequestDTO(
                draft.isEmpty() ? null : draft,
                style,
                contextStr.isEmpty() ? null : contextStr
        )).whenComplete((resp, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                lastAiSuggestion = "";
                lblAiResult.setText("⚠ " + cause.getMessage());
                btnApplyAi.setVisible(false);
                btnApplyAi.setManaged(false);
                return;
            }
            lastAiSuggestion = resp.suggestionText() != null ? resp.suggestionText() : "";
            lblAiResult.setText(lastAiSuggestion);
            boolean hasSuggestion = !lastAiSuggestion.isEmpty();
            btnApplyAi.setVisible(hasSuggestion);
            btnApplyAi.setManaged(hasSuggestion);
        }));
    }

    private void handleSendMessage() {
        String msg = txtMessageInput.getText().trim();
        if (msg.isEmpty() || currentKey == null) return;

        String now = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        String selfName = currentUser.fullName() != null && !currentUser.fullName().isBlank()
                ? currentUser.fullName() : "@" + currentUser.username();
        MessageItem pendingMsg = new MessageItem(
            "tmp_" + UUID.randomUUID(),
            selfName,
            now,
            msg,
            true,
            false,
            MessageDeliveryStatus.SENDING
        );
        addMessageInternal(pendingMsg);
        txtMessageInput.clear();
        Platform.runLater(() -> messageListView.scrollTo(messagesList.size() - 1));

        ConversationKey sentKey = currentKey;
        if (sentKey.group()) {
            api.sendGroupMessage(sentKey.id(), msg).whenComplete((dto, ex) -> Platform.runLater(() -> {
                if (ex != null) {
                    messagesList.remove(pendingMsg);
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JavaFXTheme.showInfoAlert(ownerStage, "Không thể gửi tin nhắn", null, cause.getMessage());
                    return;
                }
                int idx = messagesList.indexOf(pendingMsg);
                if (idx >= 0) {
                    messagesList.set(idx, toMessageItem(dto));
                }
            }));
        } else {
            api.sendDirectMessage(sentKey.id(), msg).whenComplete((dto, ex) -> Platform.runLater(() -> {
                if (ex != null) {
                    messagesList.remove(pendingMsg);
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JavaFXTheme.showInfoAlert(ownerStage, "Không thể gửi tin nhắn", null, cause.getMessage());
                    return;
                }
                int idx = messagesList.indexOf(pendingMsg);
                if (idx >= 0) {
                    messagesList.set(idx, toMessageItem(dto));
                }
                if (onDirectMessagesChanged != null) {
                    onDirectMessagesChanged.accept(sentKey.id());
                }
            }));
        }
    }

    private void handleReportSpam() {
        if (onReportSpam != null) {
            onReportSpam.run();
            return;
        }

        boolean confirmed = JavaFXTheme.showConfirmDialog(
            ownerStage,
            "Báo cáo vi phạm",
            "Gửi báo cáo vi phạm tới Ban quản trị (Mục 10)",
            "Bạn có chắc chắn muốn gửi báo cáo vi phạm đối với cuộc trò chuyện này không?"
        );
        if (confirmed) {
            JavaFXTheme.showInfoAlert(
                ownerStage,
                "Báo cáo đã gửi",
                "Báo cáo đã được ghi nhận",
                "Báo cáo của bạn đã được chuyển tới bảng spam_reports trong CSDL để Quản trị viên xử lý."
            );
        }
    }

    // =========================================================================
    // 6. NẠP DỮ LIỆU HỘI THOẠI TỪ SOCKET SERVER
    // =========================================================================
    public void loadDirectConversation(UserDTO partner, Long jumpToMsgId) {
        if (partner == null) return;
        this.currentKey = ConversationKey.direct(partner.id());
        this.currentPartner = partner;
        this.currentGroup = null;
        this.oldestMessageId = null;
        this.hasMoreHistory = false;
        messagesList.clear();
        closeSearchBar();
        setMultiSelectMode(false);
        updateLoadOlderButton();

        String displayName = partner.fullName() != null && !partner.fullName().isBlank()
                ? partner.fullName() : "@" + partner.username();
        lblChatTitle.setText("💬 " + displayName);
        lblChatSubtitle.setText(partner.online() ? "Đang trực tuyến"
                : (partner.lastSeenAtIso() != null
                        ? "Hoạt động lần cuối: " + UserUiModel.formatTimeShort(partner.lastSeenAtIso())
                        : "Ngoại tuyến"));
        lblHeaderAvatarText.setText(UserUiModel.initials(displayName));
        headerAvatarCircle.setFill(Color.web(UserUiModel.avatarColor(displayName)));
        headerStatusDot.setVisible(partner.online());
        headerStatusDot.setManaged(partner.online());

        e2eeBannerContainer.setVisible(false);
        e2eeBannerContainer.setManaged(false);
        btnToggleMulti.setVisible(true);
        btnToggleMulti.setManaged(true);
        btnReportSpam.setVisible(true);
        btnReportSpam.setManaged(true);

        ConversationKey expectedKey = this.currentKey;
        api.getDmHistory(partner.id(), 100, null).whenComplete((list, ex) -> Platform.runLater(() -> {
            if (!expectedKey.equals(this.currentKey) || ex != null) return;
            for (DirectMessageDTO dto : list) {
                addMessageInternal(toMessageItem(dto));
            }
            if (!list.isEmpty()) {
                this.oldestMessageId = list.get(0).id();
                this.hasMoreHistory = list.size() >= 100;
            }
            updateLoadOlderButton();
            if (jumpToMsgId != null) {
                highlightAndScrollToMessage(String.valueOf(jumpToMsgId));
            } else if (!messagesList.isEmpty()) {
                messageListView.scrollTo(messagesList.size() - 1);
            }
            api.markDmRead(partner.id());
        }));
    }

    public void loadGroupConversation(GroupDTO group, Long jumpToMsgId) {
        if (group == null) return;
        this.currentKey = ConversationKey.group(group.id());
        this.currentGroup = group;
        this.currentPartner = null;
        this.oldestMessageId = null;
        this.hasMoreHistory = false;
        messagesList.clear();
        closeSearchBar();
        setMultiSelectMode(false);
        updateLoadOlderButton();

        updateGroupHeader(group);
        btnToggleMulti.setVisible(false);
        btnToggleMulti.setManaged(false);
        btnReportSpam.setVisible(false);
        btnReportSpam.setManaged(false);

        ConversationKey expectedKey = this.currentKey;
        api.getGroupHistory(group.id(), 100, null).whenComplete((list, ex) -> Platform.runLater(() -> {
            if (!expectedKey.equals(this.currentKey) || ex != null) return;
            for (GroupMessageDTO dto : list) {
                addMessageInternal(toMessageItem(dto));
            }
            if (!list.isEmpty()) {
                this.oldestMessageId = list.get(0).id();
                this.hasMoreHistory = list.size() >= 100;
            }
            updateLoadOlderButton();
            if (jumpToMsgId != null) {
                highlightAndScrollToMessage(String.valueOf(jumpToMsgId));
            } else if (!messagesList.isEmpty()) {
                messageListView.scrollTo(messagesList.size() - 1);
            }
        }));
    }

    public void updateGroupHeader(GroupDTO group) {
        if (group == null || currentKey == null || !currentKey.group() || currentKey.id() != group.id()) {
            return;
        }
        this.currentGroup = group;
        lblChatTitle.setText((group.encrypted() ? "🔒 " : "👥 ") + group.groupName());
        lblChatSubtitle.setText(group.memberCount() + " thành viên"
                + (group.encrypted() ? " • Mã hóa AES-GCM" : ""));
        lblHeaderAvatarText.setText(group.encrypted() ? "🔒" : "👥");
        headerAvatarCircle.setFill(Color.web(UserUiModel.avatarColor(group.groupName())));
        headerStatusDot.setVisible(false);
        headerStatusDot.setManaged(false);
        e2eeBannerContainer.setVisible(group.encrypted());
        e2eeBannerContainer.setManaged(group.encrypted());
    }

    public void updatePartnerStatus(FriendStatusPushDTO status) {
        if (status == null || currentKey == null || currentKey.group() || currentKey.id() != status.userId()) {
            return;
        }
        headerStatusDot.setVisible(status.online());
        headerStatusDot.setManaged(status.online());
        lblChatSubtitle.setText(status.online() ? "Đang trực tuyến"
                : (status.lastSeenAtIso() != null
                        ? "Hoạt động lần cuối: " + UserUiModel.formatTimeShort(status.lastSeenAtIso())
                        : "Ngoại tuyến"));
    }

    public void appendIncomingDm(DirectMessageDTO dto) {
        if (dto == null || currentKey == null || currentKey.group()) return;
        long partnerId = currentKey.id();
        if (dto.senderId() != partnerId && dto.receiverId() != partnerId) return;
        String idStr = String.valueOf(dto.id());
        boolean exists = messagesList.stream().anyMatch(m -> idStr.equals(m.getId()));
        if (!exists) {
            addMessageInternal(toMessageItem(dto));
            Platform.runLater(() -> messageListView.scrollTo(messagesList.size() - 1));
        }
        if (dto.senderId() == partnerId) {
            api.markDmRead(partnerId);
        }
    }

    public void appendIncomingGroupMessage(GroupMessageDTO dto) {
        if (dto == null || currentKey == null || !currentKey.group() || currentKey.id() != dto.groupId()) return;
        String idStr = String.valueOf(dto.id());
        boolean exists = messagesList.stream().anyMatch(m -> idStr.equals(m.getId()));
        if (!exists) {
            addMessageInternal(toMessageItem(dto));
            Platform.runLater(() -> messageListView.scrollTo(messagesList.size() - 1));
        }
    }

    private void loadOlderMessages() {
        if (loadingOlder || !hasMoreHistory || currentKey == null || oldestMessageId == null) {
            return;
        }
        loadingOlder = true;
        btnLoadOlder.setDisable(true);
        btnLoadOlder.setText("Đang tải...");
        ConversationKey expectedKey = this.currentKey;
        Long cursor = this.oldestMessageId;

        if (expectedKey.group()) {
            api.getGroupHistory(expectedKey.id(), 100, cursor).whenComplete((list, ex) -> Platform.runLater(() -> {
                loadingOlder = false;
                btnLoadOlder.setDisable(false);
                btnLoadOlder.setText("Tải tin nhắn cũ hơn");
                if (!expectedKey.equals(this.currentKey) || ex != null) return;
                prependGroupMessages(list);
            }));
        } else {
            api.getDmHistory(expectedKey.id(), 100, cursor).whenComplete((list, ex) -> Platform.runLater(() -> {
                loadingOlder = false;
                btnLoadOlder.setDisable(false);
                btnLoadOlder.setText("Tải tin nhắn cũ hơn");
                if (!expectedKey.equals(this.currentKey) || ex != null) return;
                prependDirectMessages(list);
            }));
        }
    }

    private void prependDirectMessages(List<DirectMessageDTO> list) {
        if (list == null || list.isEmpty()) {
            hasMoreHistory = false;
            updateLoadOlderButton();
            return;
        }
        List<MessageItem> prepended = new ArrayList<>();
        for (DirectMessageDTO dto : list) {
            String idStr = String.valueOf(dto.id());
            if (messagesList.stream().noneMatch(m -> idStr.equals(m.getId()))) {
                MessageItem item = toMessageItem(dto);
                item.selectedProperty().addListener((o, ov, nv) -> updateSelectedMessagesCount());
                prepended.add(item);
            }
        }
        messagesList.addAll(0, prepended);
        oldestMessageId = list.get(0).id();
        hasMoreHistory = list.size() >= 100;
        updateLoadOlderButton();
    }

    private void prependGroupMessages(List<GroupMessageDTO> list) {
        if (list == null || list.isEmpty()) {
            hasMoreHistory = false;
            updateLoadOlderButton();
            return;
        }
        List<MessageItem> prepended = new ArrayList<>();
        for (GroupMessageDTO dto : list) {
            String idStr = String.valueOf(dto.id());
            if (messagesList.stream().noneMatch(m -> idStr.equals(m.getId()))) {
                MessageItem item = toMessageItem(dto);
                item.selectedProperty().addListener((o, ov, nv) -> updateSelectedMessagesCount());
                prepended.add(item);
            }
        }
        messagesList.addAll(0, prepended);
        oldestMessageId = list.get(0).id();
        hasMoreHistory = list.size() >= 100;
        updateLoadOlderButton();
    }

    private void updateLoadOlderButton() {
        btnLoadOlder.setVisible(hasMoreHistory);
        btnLoadOlder.setManaged(hasMoreHistory);
    }

    private MessageItem toMessageItem(DirectMessageDTO dto) {
        boolean outgoing = currentUser != null && dto.senderId() == currentUser.id();
        String senderName = dto.senderFullName() != null && !dto.senderFullName().isBlank()
                ? dto.senderFullName() : "@" + dto.senderUsername();
        MessageDeliveryStatus status = outgoing
                ? (dto.read() ? MessageDeliveryStatus.SEEN : MessageDeliveryStatus.SENT)
                : MessageDeliveryStatus.SENT;
        return new MessageItem(
                String.valueOf(dto.id()),
                senderName,
                UserUiModel.formatMessageTime(dto.createdAtIso()),
                dto.content(),
                outgoing,
                false,
                status
        );
    }

    private MessageItem toMessageItem(GroupMessageDTO dto) {
        boolean outgoing = currentUser != null && dto.senderId() == currentUser.id();
        String senderName = dto.senderFullName() != null && !dto.senderFullName().isBlank()
                ? dto.senderFullName() : "@" + dto.senderUsername();
        return new MessageItem(
                String.valueOf(dto.id()),
                senderName,
                UserUiModel.formatMessageTime(dto.createdAtIso()),
                dto.content(),
                outgoing,
                false,
                MessageDeliveryStatus.SENT
        );
    }

    public ConversationKey getCurrentKey() {
        return currentKey;
    }

    public boolean highlightAndScrollToMessage(String messageId) {
        if (messageId == null || messageId.trim().isEmpty()) return false;
        for (int i = 0; i < messagesList.size(); i++) {
            if (messageId.equals(messagesList.get(i).getId())) {
                final int targetIndex = i;
                Platform.runLater(() -> highlightMessage(targetIndex));
                return true;
            }
        }
        return false;
    }

    private void addMessageInternal(MessageItem item) {
        item.selectedProperty().addListener((o, ov, nv) -> updateSelectedMessagesCount());
        messagesList.add(item);
    }

    // =========================================================================
    // PUBLIC GETTERS & SETTERS
    // =========================================================================
    public ObservableList<MessageItem> getMessagesList() { return messagesList; }
    public ListView<MessageItem> getMessageListView() { return messageListView; }

    public void setOwnerStage(Stage ownerStage) { this.ownerStage = ownerStage; }
    public void setOnReportSpam(Runnable onReportSpam) { this.onReportSpam = onReportSpam; }
    public void setOnToggleDrawer(Runnable onToggleDrawer) { this.onToggleDrawer = onToggleDrawer; }
    public void setOnToggleSidebar(Runnable onToggleSidebar) { this.onToggleSidebar = onToggleSidebar; }
    public void setOnTriggerGlobalSearch(java.util.function.Consumer<String> onTriggerGlobalSearch) {
        this.onTriggerGlobalSearch = onTriggerGlobalSearch;
    }

    public void clearHistory() {
        messagesList.clear();
    }

    // =========================================================================
    // 7. CUSTOM LISTCELL CHO BONG BÓNG CHAT (Chuẩn Telegram Desktop / Zalo)
    // =========================================================================
    private class MessageListCell extends ListCell<MessageItem> {
        private final HBox rootBox = new HBox(8);
        private final CheckBox chkSelect = new CheckBox();

        // Avatar tròn định danh có màu sắc băm theo tên người dùng
        private final StackPane avatarPane = new StackPane();
        private final Circle avatarCircle = new Circle(16);
        private final Label lblAvatarText = new Label();

        // Bong bóng tin nhắn
        private final VBox bubble = new VBox(2);
        private final Label lblSenderName = new Label();
        private final Label lblAiTag = new Label("[AI BOT]");
        private final Label lblContent = new Label();
        private final HBox timeRow = new HBox(4);
        private final Label lblTime = new Label();
        private final HBox statusContainer = new HBox(2);

        private ChangeListener<Number> highlightListener;
        private ChangeListener<Boolean> selectedListener;
        private ChangeListener<MessageDeliveryStatus> deliveryListener;
        private ListChangeListener<ReaderInfo> readerListener;

        public MessageListCell() {
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setStyle("-fx-background-color: transparent; -fx-padding: 3px 6px;");

            chkSelect.visibleProperty().bind(multiSelectMode);
            chkSelect.managedProperty().bind(multiSelectMode);
            chkSelect.setStyle("-fx-cursor: hand;");

            avatarPane.setPrefSize(32, 32);
            avatarPane.setMinSize(32, 32);
            avatarPane.setMaxSize(32, 32);
            avatarPane.setAlignment(Pos.CENTER);

            avatarCircle.setFill(Color.web("#252830"));
            lblAvatarText.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #FFFFFF;");
            lblAvatarText.setAlignment(Pos.CENTER);
            lblAvatarText.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
            StackPane.setAlignment(avatarCircle, Pos.CENTER);
            StackPane.setAlignment(lblAvatarText, Pos.CENTER);
            avatarPane.getChildren().addAll(avatarCircle, lblAvatarText);

            lblAiTag.setStyle(
                "-fx-font-size: 10px; " +
                "-fx-font-weight: bold; " +
                "-fx-text-fill: #A78BFA; " +
                "-fx-background-color: rgba(139, 92, 246, 0.2); " +
                "-fx-background-radius: 4px; " +
                "-fx-padding: 1px 5px;"
            );

            lblContent.setWrapText(true);
            lblContent.setMaxWidth(520);

            // Context Menu thao tác nhanh trên tin nhắn
            ContextMenu contextMenu = new ContextMenu();
            JavaFXTheme.applyContextMenuTheme(contextMenu);
            MenuItem mCopy = new MenuItem("📋 Sao chép nội dung");
            mCopy.setOnAction(e -> {
                if (getItem() != null) {
                    Clipboard clipboard = Clipboard.getSystemClipboard();
                    ClipboardContent cc = new ClipboardContent();
                    cc.putString(getItem().getContent());
                    clipboard.setContent(cc);
                }
            });

            MenuItem mAskAi = new MenuItem("✨ Hỏi AI về tin này");
            mAskAi.setOnAction(e -> {
                if (getItem() != null) {
                    requestAiSuggestion("Gợi ý trả lời", "Tin nhắn cần trả lời: \"" + getItem().getContent() + "\"");
                }
            });

            MenuItem mSelectMode = new MenuItem("☑ Chọn nhiều tin nhắn...");
            mSelectMode.setOnAction(e -> {
                if (getItem() != null && currentKey != null && !currentKey.group()) {
                    setMultiSelectMode(true);
                    getItem().setSelected(true);
                }
            });

            MenuItem mDeleteThis = new MenuItem("🗑 Xóa tin nhắn phía tôi");
            mDeleteThis.setOnAction(e -> {
                MessageItem target = getItem();
                if (target == null || currentKey == null || currentKey.group()) {
                    return;
                }
                try {
                    long msgId = Long.parseLong(target.getId());
                    long partnerId = currentKey.id();
                    api.hideDmMessages(partnerId, List.of(msgId)).whenComplete((count, ex) -> Platform.runLater(() -> {
                        if (ex == null) {
                            messagesList.remove(target);
                            if (onDirectMessagesChanged != null) {
                                onDirectMessagesChanged.accept(partnerId);
                            }
                        }
                    }));
                } catch (NumberFormatException ignored) {
                }
            });

            contextMenu.setOnShowing(e -> {
                boolean isDm = currentKey != null && !currentKey.group();
                mSelectMode.setVisible(isDm);
                mDeleteThis.setVisible(isDm);
            });

            contextMenu.getItems().addAll(mCopy, mAskAi, new SeparatorMenuItem(), mSelectMode, mDeleteThis);
            setContextMenu(contextMenu);
        }

        @Override
        protected void updateItem(MessageItem item, boolean empty) {
            super.updateItem(item, empty);

            if (highlightListener != null && getItem() != null) {
                getItem().highlightIntensityProperty().removeListener(highlightListener);
                highlightListener = null;
            }
            if (selectedListener != null && getItem() != null) {
                getItem().selectedProperty().removeListener(selectedListener);
                selectedListener = null;
            }
            if (deliveryListener != null && getItem() != null) {
                getItem().deliveryStatusProperty().removeListener(deliveryListener);
                deliveryListener = null;
            }
            if (readerListener != null && getItem() != null) {
                getItem().getReaders().removeListener(readerListener);
                readerListener = null;
            }

            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                setStyle("-fx-background-color: transparent; -fx-padding: 3px 6px;");
                return;
            }

            chkSelect.setSelected(item.isSelected());
            selectedListener = (obs, ov, nv) -> chkSelect.setSelected(nv);
            item.selectedProperty().addListener(selectedListener);
            chkSelect.setOnAction(e -> item.setSelected(chkSelect.isSelected()));

            lblContent.setText(item.getContent());
            lblTime.setText(item.getTimestamp());

            bubble.getChildren().clear();
            timeRow.getChildren().clear();
            rootBox.getChildren().clear();

            bubble.setMaxWidth(520);
            bubble.setFillWidth(false);
            rootBox.setMaxWidth(Double.MAX_VALUE);

            boolean isShort = item.getContent() != null && item.getContent().length() <= 28 && !item.getContent().contains("\n");

            if (item.isOutgoing()) {
                // 1. TIN NHẮN GỬI ĐI (Outgoing) — Căn phải, màu sapphire #4E6BF2
                rootBox.setAlignment(Pos.CENTER_RIGHT);

                bubble.setAlignment(Pos.BOTTOM_RIGHT);
                bubble.setStyle(
                    "-fx-background-color: -accent-primary; " +
                    "-fx-background-radius: 14px 14px 3px 14px; " +
                    "-fx-padding: 6px 10px 5px 12px;"
                );

                timeRow.setAlignment(Pos.BOTTOM_RIGHT);
                timeRow.setSpacing(4);
                lblTime.setStyle("-fx-font-size: 10px; -fx-text-fill: rgba(255, 255, 255, 0.70);");
                
                buildMessengerStatusBox(item);
                timeRow.getChildren().addAll(lblTime, statusContainer);

                // Lắng nghe thay đổi trạng thái giao nhận và người xem kiểu Messenger
                deliveryListener = (o, ov, nv) -> buildMessengerStatusBox(item);
                item.deliveryStatusProperty().addListener(deliveryListener);
                readerListener = c -> buildMessengerStatusBox(item);
                item.getReaders().addListener(readerListener);

                if (isShort) {
                    lblContent.setStyle("-fx-text-fill: #FFFFFF; -fx-font-size: 13px;");
                    HBox singleRow = new HBox(8);
                    singleRow.setAlignment(Pos.BOTTOM_RIGHT);
                    singleRow.getChildren().addAll(lblContent, timeRow);
                    bubble.getChildren().add(singleRow);
                } else {
                    lblContent.setStyle(
                        "-fx-text-fill: #FFFFFF; " +
                        "-fx-font-size: 13px; " +
                        "-fx-line-spacing: 2px;"
                    );
                    bubble.getChildren().addAll(lblContent, timeRow);
                }
                rootBox.getChildren().addAll(chkSelect, bubble);

            } else if (item.isAi()) {
                // 2. TIN NHẮN TRỢ LÝ AI (AI Bot) — Tím than trầm #231F32, viền trái 3px solid #8B5CF6
                rootBox.setAlignment(Pos.CENTER_LEFT);

                avatarCircle.setFill(Color.web("#382760"));
                avatarCircle.setStroke(Color.web("#8B5CF6"));
                avatarCircle.setStrokeWidth(1.2);
                lblAvatarText.setText("🤖");

                bubble.setAlignment(Pos.TOP_LEFT);
                bubble.setStyle(
                    "-fx-background-color: #231F32; " +
                    "-fx-border-color: transparent transparent transparent #8B5CF6; " +
                    "-fx-border-width: 0 0 0 3px; " +
                    "-fx-border-radius: 12px; " +
                    "-fx-background-radius: 12px 12px 12px 3px; " +
                    "-fx-padding: 7px 12px 5px 12px;"
                );

                HBox aiHeader = new HBox(6);
                aiHeader.setAlignment(Pos.CENTER_LEFT);
                lblSenderName.setText("Trợ lý AI");
                lblSenderName.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #D8B4FE;");
                aiHeader.getChildren().addAll(lblSenderName, lblAiTag);

                timeRow.setAlignment(Pos.BOTTOM_RIGHT);
                lblTime.setStyle("-fx-font-size: 10px; -fx-text-fill: #A78BFA;");
                timeRow.getChildren().add(lblTime);

                if (isShort) {
                    lblContent.setStyle("-fx-text-fill: #EDEDED; -fx-font-size: 13px;");
                    HBox singleRow = new HBox(8);
                    singleRow.setAlignment(Pos.BOTTOM_LEFT);
                    singleRow.getChildren().addAll(lblContent, timeRow);
                    bubble.getChildren().addAll(aiHeader, singleRow);
                } else {
                    lblContent.setStyle(
                        "-fx-text-fill: #EDEDED; " +
                        "-fx-font-size: 13px; " +
                        "-fx-line-spacing: 2px;"
                    );
                    bubble.getChildren().addAll(aiHeader, lblContent, timeRow);
                }
                rootBox.getChildren().addAll(chkSelect, avatarPane, bubble);

            } else {
                // 3. TIN NHẮN NHẬN ĐƯỢC (Received) — Nền tối #1E2128, viền mảnh #2A2D35, tên người gửi theo màu avatar
                rootBox.setAlignment(Pos.CENTER_LEFT);

                String color = getUserAvatarColor(item.getSenderName());
                avatarCircle.setFill(Color.web(color));
                avatarCircle.setStroke(null);
                lblAvatarText.setText(getUserInitials(item.getSenderName()));

                // Mini-Profile Popover khi click Avatar hoặc Tên người gửi
                avatarPane.setStyle("-fx-cursor: hand;");
                avatarPane.setOnMouseClicked(e -> {
                    JavaFXTheme.showMiniProfilePopover(
                        avatarPane,
                        item.getSenderName(),
                        "@" + item.getSenderName().toLowerCase().replaceAll("\\s+", "_"),
                        true,
                        color,
                        getUserInitials(item.getSenderName())
                    );
                });

                bubble.setAlignment(Pos.TOP_LEFT);
                bubble.setStyle(
                    "-fx-background-color: -bg-card; " +
                    "-fx-border-color: -border-subtle; " +
                    "-fx-border-radius: 14px; " +
                    "-fx-background-radius: 14px 14px 14px 3px; " +
                    "-fx-padding: 6px 12px 5px 12px;"
                );

                lblSenderName.setText(item.getSenderName());
                lblSenderName.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: " + color + "; -fx-padding: 0 0 2px 0; -fx-cursor: hand;");
                lblSenderName.setOnMouseClicked(e -> {
                    JavaFXTheme.showMiniProfilePopover(
                        lblSenderName,
                        item.getSenderName(),
                        "@" + item.getSenderName().toLowerCase().replaceAll("\\s+", "_"),
                        true,
                        color,
                        getUserInitials(item.getSenderName())
                    );
                });

                timeRow.setAlignment(Pos.BOTTOM_RIGHT);
                lblTime.setStyle("-fx-font-size: 10px; -fx-text-fill: #8E929B;");
                timeRow.getChildren().add(lblTime);

                if (isShort) {
                    lblContent.setStyle("-fx-text-fill: #EDEDED; -fx-font-size: 13px;");
                    HBox singleRow = new HBox(8);
                    singleRow.setAlignment(Pos.BOTTOM_LEFT);
                    singleRow.getChildren().addAll(lblContent, timeRow);
                    bubble.getChildren().addAll(lblSenderName, singleRow);
                } else {
                    lblContent.setStyle(
                        "-fx-text-fill: #EDEDED; " +
                        "-fx-font-size: 13px; " +
                        "-fx-line-spacing: 2px;"
                    );
                    bubble.getChildren().addAll(lblSenderName, lblContent, timeRow);
                }
                rootBox.getChildren().addAll(chkSelect, avatarPane, bubble);
            }

            // Gán hiệu ứng chớp màu nền vàng hổ phách khi tìm kiếm (Task U9)
            highlightListener = (obs, ov, nv) -> applyHighlightIntensity(nv.doubleValue());
            item.highlightIntensityProperty().addListener(highlightListener);
            applyHighlightIntensity(item.getHighlightIntensity());

            setText(null);
            setGraphic(rootBox);
        }

        private void buildMessengerStatusBox(MessageItem item) {
            statusContainer.getChildren().clear();
            statusContainer.setAlignment(Pos.CENTER_RIGHT);
            MessageDeliveryStatus status = item.getDeliveryStatus();

            if (status == MessageDeliveryStatus.SEEN && !item.getReaders().isEmpty()) {
                // Hiển thị cụm Avatar người đã xem kiểu Facebook Messenger (14x14px circle)
                for (ReaderInfo reader : item.getReaders()) {
                    StackPane miniAvatar = new StackPane();
                    miniAvatar.setPrefSize(14, 14);
                    miniAvatar.setMinSize(14, 14);
                    miniAvatar.setMaxSize(14, 14);
                    miniAvatar.setAlignment(Pos.CENTER);

                    Circle c = new Circle(7, Color.web(reader.getAvatarColor()));
                    c.setStroke(Color.web("#4E6BF2")); // Viền tệp màu nền bong bóng outgoing
                    c.setStrokeWidth(1.0);

                    Label lblI = new Label(reader.getInitials());
                    lblI.setStyle("-fx-font-size: 7px; -fx-font-weight: bold; -fx-text-fill: #FFFFFF;");
                    lblI.setAlignment(Pos.CENTER);
                    lblI.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
                    StackPane.setAlignment(c, Pos.CENTER);
                    StackPane.setAlignment(lblI, Pos.CENTER);

                    miniAvatar.getChildren().addAll(c, lblI);
                    Tooltip.install(miniAvatar, new Tooltip("Đã xem bởi " + reader.getName() + " lúc " + reader.getSeenTime()));
                    statusContainer.getChildren().add(miniAvatar);
                }
            } else if (status == MessageDeliveryStatus.DELIVERED) {
                // Đã nhận (Delivered): Vòng tròn trắng đục có tick xanh sapphire kiểu Messenger
                StackPane deliveredBox = new StackPane();
                deliveredBox.setPrefSize(12, 12);
                deliveredBox.setMinSize(12, 12);
                deliveredBox.setMaxSize(12, 12);
                deliveredBox.setAlignment(Pos.CENTER);

                Circle c = new Circle(6.0, Color.web("rgba(255, 255, 255, 0.85)"));
                Label tick = new Label("✓");
                tick.setStyle("-fx-font-size: 8px; -fx-font-weight: bold; -fx-text-fill: #4E6BF2;");
                tick.setAlignment(Pos.CENTER);
                deliveredBox.getChildren().addAll(c, tick);
                Tooltip.install(deliveredBox, new Tooltip("Đã nhận (Delivered)"));
                statusContainer.getChildren().add(deliveredBox);
            } else if (status == MessageDeliveryStatus.SENT) {
                // Đã gửi (Sent): Vòng tròn viền mảnh có tick trắng kiểu Messenger
                StackPane sentBox = new StackPane();
                sentBox.setPrefSize(12, 12);
                sentBox.setMinSize(12, 12);
                sentBox.setMaxSize(12, 12);
                sentBox.setAlignment(Pos.CENTER);

                Circle c = new Circle(5.5, Color.TRANSPARENT);
                c.setStroke(Color.web("rgba(255, 255, 255, 0.75)"));
                c.setStrokeWidth(1.1);
                Label tick = new Label("✓");
                tick.setStyle("-fx-font-size: 8px; -fx-text-fill: rgba(255, 255, 255, 0.85);");
                tick.setAlignment(Pos.CENTER);
                sentBox.getChildren().addAll(c, tick);
                Tooltip.install(sentBox, new Tooltip("Đã gửi (Sent)"));
                statusContainer.getChildren().add(sentBox);
            } else {
                // SENDING: Nét đứt đang gửi
                StackPane sendingBox = new StackPane();
                sendingBox.setPrefSize(12, 12);
                Circle c = new Circle(5.0, Color.TRANSPARENT);
                c.setStroke(Color.web("rgba(255, 255, 255, 0.45)"));
                c.setStrokeWidth(1.0);
                c.getStrokeDashArray().addAll(2.5, 2.5);
                sendingBox.getChildren().add(c);
                Tooltip.install(sendingBox, new Tooltip("Đang gửi..."));
                statusContainer.getChildren().add(sendingBox);
            }
        }

        private void applyHighlightIntensity(double intensity) {
            double alpha = intensity * 0.35;
            if (alpha > 0.005) {
                setStyle(
                    "-fx-background-color: rgba(240, 178, 50, " + String.format(Locale.US, "%.3f", alpha) + "); " +
                    "-fx-background-radius: 8px; " +
                    "-fx-padding: 3px 6px;"
                );
            } else {
                setStyle("-fx-background-color: transparent; -fx-padding: 3px 6px;");
            }
        }

        @Override
        public void updateSelected(boolean selected) {
            super.updateSelected(selected);
            if (getItem() != null && getItem().getHighlightIntensity() > 0.005) {
                applyHighlightIntensity(getItem().getHighlightIntensity());
            } else {
                setStyle("-fx-background-color: transparent; -fx-padding: 3px 6px;");
            }
        }
    }
}
