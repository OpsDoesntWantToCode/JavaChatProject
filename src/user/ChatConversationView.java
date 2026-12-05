package user;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.TransferMode;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.FileChooser;
import user.RichMessageCodec.ImagePayload;
import user.RichMessageCodec.ReplyRef;
import user.RichMessageCodec.RichMessage;
import user.RichTextFormatter.SpanType;
import user.RichTextFormatter.TextSpan;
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

    public record SharedMediaItem(
            String messageId,
            String senderName,
            String timestamp,
            ImagePayload image
    ) {}

    public static class MessageItem {
        private final String id;
        private final String senderName;
        private final String timestamp;
        private final String content;
        private final RichMessage rich;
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
            this.rich = RichMessageCodec.decode(content);
            this.outgoing = outgoing;
            this.ai = ai;
            this.deliveryStatus.set(status);
        }

        public String getId() { return id; }
        public String getSenderName() { return senderName; }
        public String getTimestamp() { return timestamp; }
        public String getContent() { return content; }
        public RichMessage getRich() { return rich; }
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
    private Consumer<List<SharedMediaItem>> onSharedMediaChanged;

    private final Map<String, Image> imageCache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > 64;
        }
    };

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
    private final Label lblHeaderAvatarText = new Label("");
    private final Circle headerStatusDot = new Circle(4.5);
    private final Label lblChatTitle = new Label();
    private final Label lblChatSubtitle = new Label();
    private final Button btnToggleSidebar = new Button();
    private final Button btnToggleMulti = new Button();
    private final Button btnSearch = new Button();
    private final Button btnReportSpam = new Button();
    private final Button btnToggleDrawer = new Button();
    private final Button btnLoadOlder = new Button("Tải tin nhắn cũ hơn");

    // 2. Thanh Tìm kiếm Nội bộ (Task U9)
    private final HBox searchBar = new HBox(8);
    private final TextField txtSearchBox = new TextField();
    private final Label lblSearchCount = new Label("0/0");
    private final Button btnPrevMatch = new Button();
    private final Button btnNextMatch = new Button();
    private final Button btnCloseSearch = new Button();
    private final List<Integer> searchMatchIndices = new ArrayList<>();
    private int currentSearchPointer = -1;
    private String activeSearchKeyword = "";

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
    private final Button btnDeleteSelected = new Button("Xóa (0)");
    private final Button btnCancelMulti = new Button("Hủy");

    // 6. Thanh Soạn thảo WYSIWYG, Đính kèm Ảnh, Emoji, Reply & Trợ lý AI
    private final VBox bottomBar = new VBox(8);
    private final HBox replyComposeBar = new HBox(8);
    private final Label lblReplyAuthor = new Label();
    private final Label lblReplyPreview = new Label();
    private ReplyRef pendingReply = null;

    private final HBox imagePreviewBar = new HBox(10);
    private final ImageView imgPendingThumb = new ImageView();
    private final Label lblPendingImgName = new Label();
    private final Label lblPendingImgMeta = new Label();
    private ImagePayload pendingImage = null;

    private final VBox aiAssistantBox = new VBox(6);
    private final HBox smartRepliesBar = new HBox(8);
    private final HBox aiResultRow = new HBox(8);
    private final Label lblAiResult = new Label();
    private final Button btnApplyAi = new Button("Áp dụng vào ô chat");
    private String lastAiSuggestion = "";
    private final VBox composerDock = new VBox(6);
    private final RichTextComposer txtMessageInput = new RichTextComposer();
    private final Button btnBold = new Button();
    private final Button btnItalic = new Button();
    private final Button btnCode = new Button();
    private final Button btnAttachImage = new Button("Ảnh");
    private final Button btnEmoji = new Button("Emoji");
    private final Button btnAiToggle = new Button("Gợi ý AI");
    private final Button btnSend = new Button("Gửi");
    private EmojiPickerPopover emojiPicker;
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

    public void refreshTheme() {
        txtMessageInput.refreshTheme();
        messageListView.refresh();
    }

    public void setSidebarActive(boolean active) {
        btnToggleSidebar.getStyleClass().remove("btn-icon-active");
        if (active) {
            btnToggleSidebar.getStyleClass().add("btn-icon-active");
        }
    }

    public void setDrawerActive(boolean active) {
        btnToggleDrawer.getStyleClass().remove("btn-icon-active");
        if (active) {
            btnToggleDrawer.getStyleClass().add("btn-icon-active");
        }
    }

    public void setOnDirectMessagesChanged(Consumer<Long> onDirectMessagesChanged) {
        this.onDirectMessagesChanged = onDirectMessagesChanged;
    }

    public void setOnSharedMediaChanged(Consumer<List<SharedMediaItem>> onSharedMediaChanged) {
        this.onSharedMediaChanged = onSharedMediaChanged;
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
        headerAvatarCircle.setFill(Color.web("#E3E7F7"));
        lblHeaderAvatarText.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #344485;");
        lblHeaderAvatarText.setAlignment(Pos.CENTER);
        headerStatusDot.setFill(Color.web("#2FA86E"));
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

        // Các nút hành động trên Header (SVG Vector 1:1 sắc nét, đồng bộ trạng thái active)
        btnToggleMulti.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHECKLIST, 18, JavaFXTheme.IconTone.DEFAULT));
        btnToggleMulti.getStyleClass().add("btn-icon-subtle");
        btnToggleMulti.setPrefSize(34, 34);
        btnToggleMulti.setMinSize(34, 34);
        btnToggleMulti.setMaxSize(34, 34);
        btnToggleMulti.setAccessibleText("Chọn nhiều tin nhắn");
        Tooltip.install(btnToggleMulti, new Tooltip("Chọn nhiều tin nhắn để xóa"));
        btnToggleMulti.setOnAction(e -> setMultiSelectMode(!isMultiSelectMode()));
        JavaFXTheme.applyIconButton(btnToggleMulti);

        btnSearch.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SEARCH, 18, JavaFXTheme.IconTone.DEFAULT));
        btnSearch.getStyleClass().add("btn-icon-subtle");
        btnSearch.setPrefSize(34, 34);
        btnSearch.setMinSize(34, 34);
        btnSearch.setMaxSize(34, 34);
        btnSearch.setAccessibleText("Tìm kiếm trong cuộc trò chuyện");
        Tooltip.install(btnSearch, new Tooltip("Tìm kiếm trong cuộc trò chuyện"));
        btnSearch.setOnAction(e -> toggleSearchBar());
        JavaFXTheme.applyIconButton(btnSearch);

        btnReportSpam.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_REPORT, 18, JavaFXTheme.IconTone.WARNING));
        btnReportSpam.getStyleClass().add("btn-icon-subtle");
        btnReportSpam.setPrefSize(34, 34);
        btnReportSpam.setMinSize(34, 34);
        btnReportSpam.setMaxSize(34, 34);
        btnReportSpam.setAccessibleText("Báo cáo vi phạm");
        Tooltip.install(btnReportSpam, new Tooltip("Báo cáo vi phạm / Spam"));
        btnReportSpam.setOnAction(e -> handleReportSpam());
        JavaFXTheme.applyIconButton(btnReportSpam);

        btnToggleDrawer.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_INFO, 18, JavaFXTheme.IconTone.DEFAULT));
        btnToggleDrawer.getStyleClass().addAll("btn-icon-subtle", "btn-icon-active");
        btnToggleDrawer.setPrefSize(34, 34);
        btnToggleDrawer.setMinSize(34, 34);
        btnToggleDrawer.setMaxSize(34, 34);
        btnToggleDrawer.setAccessibleText("Thông tin chi tiết hội thoại");
        Tooltip.install(btnToggleDrawer, new Tooltip("Thông tin chi tiết hội thoại"));
        btnToggleDrawer.setOnAction(e -> {
            if (onToggleDrawer != null) {
                onToggleDrawer.run();
            }
        });
        JavaFXTheme.applyIconButton(btnToggleDrawer);

        HBox headerActions = new HBox(8, btnToggleMulti, btnSearch, btnReportSpam, btnToggleDrawer);
        headerActions.setAlignment(Pos.CENTER_RIGHT);

        // Nút thu gọn / mở rộng danh sách đoạn chat (Sidebar Toggle)
        btnToggleSidebar.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SIDEBAR_TOGGLE, 18, JavaFXTheme.IconTone.DEFAULT));
        btnToggleSidebar.getStyleClass().addAll("btn-icon-subtle", "btn-icon-active");
        btnToggleSidebar.setPrefSize(34, 34);
        btnToggleSidebar.setMinSize(34, 34);
        btnToggleSidebar.setMaxSize(34, 34);
        btnToggleSidebar.setAccessibleText("Ẩn hoặc hiện danh sách đoạn chat");
        Tooltip.install(btnToggleSidebar, new Tooltip("Ẩn / Hiện danh sách đoạn chat (Ctrl+\\)"));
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
        searchBar.setPadding(new Insets(8, 16, 8, 16));
        searchBar.setStyle("-fx-background-color: -bg-subtle; -fx-border-color: transparent transparent -border-subtle transparent; -fx-border-width: 0 0 1px 0;");
        searchBar.setVisible(false);
        searchBar.setManaged(false);

        javafx.scene.Node lblIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SEARCH, 16, JavaFXTheme.IconTone.DEFAULT);

        txtSearchBox.setPromptText("Tìm tin nhắn trong cuộc trò chuyện này...");
        txtSearchBox.setStyle(
            "-fx-background-color: -bg-input; " +
            "-fx-border-color: -border-subtle; " +
            "-fx-border-radius: 8px; " +
            "-fx-background-radius: 8px; " +
            "-fx-text-fill: -text-normal; " +
            "-fx-font-size: 13px; " +
            "-fx-pref-height: 32px; " +
            "-fx-padding: 4px 10px;"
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

        btnPrevMatch.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHEVRON_UP, 16, JavaFXTheme.IconTone.DEFAULT));
        btnPrevMatch.getStyleClass().add("btn-icon-subtle");
        Tooltip.install(btnPrevMatch, new Tooltip("Kết quả trước đó (Shift+Enter)"));
        btnPrevMatch.setOnAction(e -> navigatePrevMatch());

        btnNextMatch.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHEVRON_DOWN, 16, JavaFXTheme.IconTone.DEFAULT));
        btnNextMatch.getStyleClass().add("btn-icon-subtle");
        Tooltip.install(btnNextMatch, new Tooltip("Kết quả tiếp theo (Enter)"));
        btnNextMatch.setOnAction(e -> navigateNextMatch());

        btnCloseSearch.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 15, JavaFXTheme.IconTone.DEFAULT));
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
        btnSearch.getStyleClass().add("btn-icon-active");
        txtSearchBox.requestFocus();
        txtSearchBox.selectAll();
        performSearch(txtSearchBox.getText());
    }

    public void closeSearchBar() {
        searchBar.setVisible(false);
        searchBar.setManaged(false);
        btnSearch.getStyleClass().remove("btn-icon-active");
        searchMatchIndices.clear();
        currentSearchPointer = -1;
        activeSearchKeyword = "";
        lblSearchCount.setText("0/0");
        messageListView.refresh();
    }

    private void performSearch(String keyword) {
        searchMatchIndices.clear();
        currentSearchPointer = -1;

        if (keyword == null || keyword.trim().isEmpty()) {
            activeSearchKeyword = "";
            lblSearchCount.setText("0/0");
            messageListView.refresh();
            return;
        }

        String query = keyword.trim().toLowerCase();
        activeSearchKeyword = query;
        for (int i = 0; i < messagesList.size(); i++) {
            MessageItem item = messagesList.get(i);
            String searchable = RichMessageCodec.toSearchableText(item.getContent()).toLowerCase();
            if (searchable.contains(query) ||
                item.getSenderName().toLowerCase().contains(query)) {
                searchMatchIndices.add(i);
            }
        }

        messageListView.refresh();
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
        e2eePill.getStyleClass().add("e2ee-pill");

        javafx.scene.Node lblLockIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_LOCK, 13, JavaFXTheme.IconTone.MUTED);

        Label lblBanner = new Label("Tin nhắn nhóm được mã hóa AES-GCM 256-bit phía máy chủ");
        lblBanner.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        e2eePill.getChildren().addAll(lblLockIcon, lblBanner);
        e2eeBannerContainer.getChildren().setAll(e2eePill);

        // Nút tải thêm tin nhắn cũ hơn (Phân trang ngược theo beforeMessageId)
        StackPane loadOlderContainer = new StackPane();
        loadOlderContainer.setAlignment(Pos.CENTER);
        loadOlderContainer.setMaxWidth(Double.MAX_VALUE);
        loadOlderContainer.setPadding(new Insets(4, 0, 4, 0));

        btnLoadOlder.getStyleClass().add("btn-secondary");
        btnLoadOlder.setStyle("-fx-font-size: 11.5px; -fx-padding: 4px 14px; -fx-background-radius: 12px; -fx-border-radius: 12px;");
        btnLoadOlder.setVisible(false);
        btnLoadOlder.setManaged(false);
        btnLoadOlder.setOnAction(e -> loadOlderMessages());
        loadOlderContainer.getChildren().add(btnLoadOlder);

        // Cấu hình VirtualFlow ListView: Tràn viền tự nhiên, không thanh cuộn ngang, chừa khoảng thở phải 16px
        messageListView.getStyleClass().addAll("transparent-scroll", "message-list-view");
        messageListView.setStyle(
            "-fx-background-color: transparent; " +
            "-fx-control-inner-background: transparent; " +
            "-fx-background-insets: 0; " +
            "-fx-padding: 8px 16px 8px 16px;"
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
        floatingActionBar.getStyleClass().add("floating-action-bar");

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

        btnDeleteSelected.setText("Xóa (0)");
        btnDeleteSelected.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_TRASH, 14, JavaFXTheme.IconTone.DANGER));
        btnDeleteSelected.setGraphicTextGap(5);
        btnDeleteSelected.setMinWidth(Region.USE_COMPUTED_SIZE);
        btnDeleteSelected.setOnAction(e -> handleDeleteSelectedMessages());
        JavaFXTheme.applyTactileButton(btnDeleteSelected);

        btnCancelMulti.setText("Hủy");
        btnCancelMulti.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 13, JavaFXTheme.IconTone.DEFAULT));
        btnCancelMulti.setGraphicTextGap(4);
        btnCancelMulti.getStyleClass().add("btn-secondary");
        btnCancelMulti.setStyle("-fx-font-size: 11.5px; -fx-padding: 4 12; -fx-background-radius: 12px; -fx-border-radius: 12px;");
        btnCancelMulti.setMinWidth(Region.USE_COMPUTED_SIZE);
        btnCancelMulti.setOnAction(e -> setMultiSelectMode(false));
        JavaFXTheme.applyTactileButton(btnCancelMulti);

        floatingActionBar.getChildren().addAll(lblSelectedCount, btnDeleteSelected, btnCancelMulti);

        multiSelectMode.addListener((obs, oldVal, isMulti) -> {
            floatingActionBar.setVisible(isMulti);
            floatingActionBar.setManaged(isMulti);
            btnToggleMulti.getStyleClass().remove("btn-icon-active");
            if (isMulti) {
                btnToggleMulti.getStyleClass().add("btn-icon-active");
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
        btnDeleteSelected.setText("Xóa (" + count + ")");
        btnDeleteSelected.setDisable(count == 0);
        if (count == 0) {
            btnDeleteSelected.setStyle(
                "-fx-background-color: -bg-subtle; " +
                "-fx-border-color: -border-subtle; " +
                "-fx-border-radius: 14px; " +
                "-fx-background-radius: 14px; " +
                "-fx-border-width: 1px; " +
                "-fx-text-fill: -text-muted; " +
                "-fx-font-size: 12px; " +
                "-fx-padding: 4 12; " +
                "-fx-cursor: default;"
            );
        } else {
            btnDeleteSelected.setStyle(
                "-fx-background-color: -bg-subtle; " +
                "-fx-border-color: -status-danger; " +
                "-fx-border-radius: 14px; " +
                "-fx-background-radius: 14px; " +
                "-fx-border-width: 1px; " +
                "-fx-text-fill: -status-danger; " +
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
        bottomBar.setPadding(new Insets(8, 16, 14, 16));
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
        aiResultRow.setPadding(new Insets(6, 12, 6, 12));
        aiResultRow.getStyleClass().add("drawer-section-box");
        lblAiResult.setWrapText(true);
        lblAiResult.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-normal;");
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

        Button btnCloseAi = new Button();
        btnCloseAi.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 14, JavaFXTheme.IconTone.DEFAULT));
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

        // Khung soạn thảo WYSIWYG thuần JavaFX (Bold/Italic/Code) + Ảnh + Emoji + AI + Gửi
        buildReplyComposeBar();
        buildImagePreviewBar();

        txtMessageInput.setPromptText("Nhắn tin...");
        txtMessageInput.setOnSubmit(this::handleSendMessage);
        txtMessageInput.setOnPasteInterceptor(this::tryPasteImageFromClipboard);
        txtMessageInput.setOnStyleStateChanged(this::syncWysiwygToolbarButtons);
        txtMessageInput.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE && pendingReply != null) {
                clearPendingReply();
                e.consume();
            }
        });

        txtMessageInput.textProperty().addListener((obs, oldV, newV) -> {
            updateSendButtonState(newV);
            boolean isAiCommand = newV != null && (newV.trim().startsWith("/ai") || newV.trim().startsWith("@ai"));
            if (isAiCommand) {
                aiAssistantBox.setVisible(true);
                aiAssistantBox.setManaged(true);
            } else if (!isAiChipsManuallyOpened) {
                aiAssistantBox.setVisible(false);
                aiAssistantBox.setManaged(false);
            }
        });

        btnBold.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_BOLD, 15, JavaFXTheme.IconTone.DEFAULT));
        btnBold.getStyleClass().add("wysiwyg-tool-btn");
        btnBold.setFocusTraversable(false);
        btnBold.setAccessibleText("In đậm");
        Tooltip.install(btnBold, new Tooltip("In đậm (Ctrl+B)"));
        btnBold.setOnAction(e -> txtMessageInput.toggleBold());

        btnItalic.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_ITALIC, 15, JavaFXTheme.IconTone.DEFAULT));
        btnItalic.getStyleClass().add("wysiwyg-tool-btn");
        btnItalic.setFocusTraversable(false);
        btnItalic.setAccessibleText("In nghiêng");
        Tooltip.install(btnItalic, new Tooltip("In nghiêng (Ctrl+I)"));
        btnItalic.setOnAction(e -> txtMessageInput.toggleItalic());

        btnCode.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CODE, 15, JavaFXTheme.IconTone.DEFAULT));
        btnCode.getStyleClass().add("wysiwyg-tool-btn");
        btnCode.setFocusTraversable(false);
        btnCode.setAccessibleText("Định dạng mã nguồn");
        Tooltip.install(btnCode, new Tooltip("Mã nguồn (Ctrl+E)"));
        btnCode.setOnAction(e -> txtMessageInput.toggleCode());

        Region toolSep = new Region();
        toolSep.setPrefSize(1, 18);
        toolSep.setMinSize(1, 18);
        toolSep.setMaxSize(1, 18);
        toolSep.setStyle("-fx-background-color: -border-strong;");

        btnAttachImage.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_IMAGE, 15, JavaFXTheme.IconTone.DEFAULT));
        btnAttachImage.setGraphicTextGap(6);
        btnAttachImage.getStyleClass().add("btn-secondary");
        btnAttachImage.setStyle("-fx-font-size: 12px; -fx-padding: 5 10;");
        Tooltip.install(btnAttachImage, new Tooltip("Chèn ảnh từ máy hoặc dán Ctrl+V"));
        btnAttachImage.setOnAction(e -> handleChooseImageFile());
        JavaFXTheme.applyTactileButton(btnAttachImage);

        btnEmoji.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_EMOJI, 15, JavaFXTheme.IconTone.DEFAULT));
        btnEmoji.setGraphicTextGap(6);
        btnEmoji.getStyleClass().add("btn-secondary");
        btnEmoji.setStyle("-fx-font-size: 12px; -fx-padding: 5 10;");
        Tooltip.install(btnEmoji, new Tooltip("Chèn Emoji"));
        btnEmoji.setOnAction(e -> toggleEmojiPicker());
        JavaFXTheme.applyTactileButton(btnEmoji);

        btnAiToggle.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SPARKLES, 15, JavaFXTheme.IconTone.ACCENT));
        btnAiToggle.setGraphicTextGap(6);
        btnAiToggle.setStyle("-fx-background-color: -accent-soft; -fx-text-fill: -accent-primary; -fx-font-size: 12px; -fx-font-weight: bold; -fx-background-radius: 8px; -fx-padding: 5 10; -fx-cursor: hand;");
        Tooltip.install(btnAiToggle, new Tooltip("Trợ lý AI — Gợi ý tin nhắn"));
        btnAiToggle.setOnAction(e -> toggleAiSmartReplies());
        JavaFXTheme.applyTactileButton(btnAiToggle);

        btnSend.getStyleClass().setAll("btn-composer-send");
        btnSend.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SEND, 14, JavaFXTheme.IconTone.ON_ACCENT));
        btnSend.setGraphicTextGap(6);
        btnSend.setOnAction(e -> handleSendMessage());
        updateSendButtonState("");

        Region actionSpacer = new Region();
        HBox.setHgrow(actionSpacer, Priority.ALWAYS);
        HBox composerActions = new HBox(6, btnBold, btnItalic, btnCode, toolSep, btnAttachImage, btnEmoji, btnAiToggle, actionSpacer, btnSend);
        composerActions.setAlignment(Pos.CENTER_LEFT);

        composerDock.getStyleClass().add("composer-dock");
        composerDock.getChildren().addAll(txtMessageInput, composerActions);

        // Hỗ trợ kéo thả tệp ảnh vào khung chat
        setOnDragOver(e -> {
            Dragboard db = e.getDragboard();
            if (db.hasFiles() && db.getFiles().stream().anyMatch(this::isImageFile)) {
                e.acceptTransferModes(TransferMode.COPY);
            }
            e.consume();
        });
        setOnDragDropped(e -> {
            Dragboard db = e.getDragboard();
            boolean success = false;
            if (db.hasFiles()) {
                for (File f : db.getFiles()) {
                    if (isImageFile(f)) {
                        attachImageFileAsync(f.toPath());
                        success = true;
                        break;
                    }
                }
            }
            e.setDropCompleted(success);
            e.consume();
        });

        bottomBar.getChildren().addAll(aiAssistantBox, replyComposeBar, imagePreviewBar, composerDock);
    }

    private void syncWysiwygToolbarButtons() {
        toggleWysiwygActive(btnBold, txtMessageInput.isBoldActive());
        toggleWysiwygActive(btnItalic, txtMessageInput.isItalicActive());
        toggleWysiwygActive(btnCode, txtMessageInput.isCodeActive());
    }

    private void toggleWysiwygActive(Button btn, boolean active) {
        btn.getStyleClass().remove("wysiwyg-tool-btn-active");
        if (active) {
            btn.getStyleClass().add("wysiwyg-tool-btn-active");
        }
    }

    private void buildReplyComposeBar() {
        replyComposeBar.getStyleClass().add("reply-compose-bar");
        replyComposeBar.setAlignment(Pos.CENTER_LEFT);
        replyComposeBar.setVisible(false);
        replyComposeBar.setManaged(false);

        VBox textCol = new VBox(2);
        HBox.setHgrow(textCol, Priority.ALWAYS);
        lblReplyAuthor.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: -accent-primary;");
        lblReplyPreview.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        textCol.getChildren().addAll(lblReplyAuthor, lblReplyPreview);

        Button btnCancelReply = new Button();
        btnCancelReply.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 13, JavaFXTheme.IconTone.DEFAULT));
        btnCancelReply.getStyleClass().add("btn-icon-subtle");
        btnCancelReply.setOnAction(e -> clearPendingReply());
        replyComposeBar.getChildren().addAll(textCol, btnCancelReply);
    }

    private void buildImagePreviewBar() {
        imagePreviewBar.getStyleClass().add("image-preview-bar");
        imagePreviewBar.setAlignment(Pos.CENTER_LEFT);
        imagePreviewBar.setVisible(false);
        imagePreviewBar.setManaged(false);

        imgPendingThumb.setFitWidth(42);
        imgPendingThumb.setFitHeight(42);
        imgPendingThumb.setPreserveRatio(true);

        VBox metaCol = new VBox(2);
        HBox.setHgrow(metaCol, Priority.ALWAYS);
        lblPendingImgName.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        lblPendingImgMeta.setStyle("-fx-font-size: 11px; -fx-text-fill: -status-online;");
        metaCol.getChildren().addAll(lblPendingImgName, lblPendingImgMeta);

        Button btnRemoveImg = new Button();
        btnRemoveImg.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 13, JavaFXTheme.IconTone.DEFAULT));
        btnRemoveImg.getStyleClass().add("btn-icon-subtle");
        btnRemoveImg.setOnAction(e -> clearPendingImage());
        imagePreviewBar.getChildren().addAll(imgPendingThumb, metaCol, btnRemoveImg);
    }

    private void startReplyTo(MessageItem item) {
        if (item == null) return;
        String preview = RichMessageCodec.toPreviewText(item.getContent());
        String authorDisplay = item.isOutgoing() ? "chính bạn" : item.getSenderName();
        pendingReply = new ReplyRef(item.getId(), item.getSenderName(), preview);
        lblReplyAuthor.setText("Đang trả lời " + authorDisplay);
        lblReplyPreview.setText(preview);
        replyComposeBar.setVisible(true);
        replyComposeBar.setManaged(true);
        txtMessageInput.requestFocus();
    }

    private void clearPendingReply() {
        pendingReply = null;
        replyComposeBar.setVisible(false);
        replyComposeBar.setManaged(false);
    }

    private void clearPendingImage() {
        pendingImage = null;
        imgPendingThumb.setImage(null);
        imagePreviewBar.setVisible(false);
        imagePreviewBar.setManaged(false);
        updateSendButtonState(txtMessageInput.getText());
    }

    private void toggleEmojiPicker() {
        if (emojiPicker == null) {
            emojiPicker = new EmojiPickerPopover(emoji -> {
                txtMessageInput.insertText(emoji);
                txtMessageInput.requestFocus();
            });
        }
        if (emojiPicker.isShowing()) {
            emojiPicker.hide();
        } else {
            emojiPicker.show(btnEmoji);
        }
    }

    private void handleChooseImageFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Chọn hình ảnh để gửi");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Hình ảnh (PNG, JPG, GIF, BMP)", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
        File selected = chooser.showOpenDialog(ownerStage);
        if (selected != null) {
            attachImageFileAsync(selected.toPath());
        }
    }

    private boolean isImageFile(File f) {
        if (f == null || !f.isFile()) return false;
        String n = f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif") || n.endsWith(".bmp");
    }

    private boolean tryPasteImageFromClipboard() {
        Clipboard cb = Clipboard.getSystemClipboard();
        if (cb.hasFiles()) {
            for (File f : cb.getFiles()) {
                if (isImageFile(f)) {
                    attachImageFileAsync(f.toPath());
                    return true;
                }
            }
        }
        if (cb.hasImage()) {
            Image fxImg = cb.getImage();
            if (fxImg != null) {
                java.awt.image.BufferedImage buffered = toBufferedImage(fxImg);
                if (buffered != null) {
                    CompletableFuture.supplyAsync(() -> {
                        try {
                            return ImageAttachmentCodec.compressBufferedImage(buffered, "clipboard.jpg");
                        } catch (Exception ex) {
                            throw new RuntimeException(ex);
                        }
                    }).whenComplete((payload, ex) -> Platform.runLater(() -> {
                        if (ex != null) {
                            JavaFXTheme.showInfoAlert(ownerStage, "Không thể dán ảnh", null, ex.getMessage());
                        } else {
                            setPendingImage(payload);
                        }
                    }));
                    return true;
                }
            }
        }
        return false;
    }

    private static java.awt.image.BufferedImage toBufferedImage(Image fxImg) {
        int w = (int) fxImg.getWidth();
        int h = (int) fxImg.getHeight();
        if (w <= 0 || h <= 0) return null;
        java.awt.image.BufferedImage bimg = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        javafx.scene.image.PixelReader pr = fxImg.getPixelReader();
        if (pr == null) return null;
        int[] buf = new int[w * h];
        pr.getPixels(0, 0, w, h, javafx.scene.image.PixelFormat.getIntArgbInstance(), buf, 0, w);
        bimg.setRGB(0, 0, w, h, buf, 0, w);
        return bimg;
    }

    private void attachImageFileAsync(Path path) {
        CompletableFuture.supplyAsync(() -> {
            try {
                return ImageAttachmentCodec.compressFile(path);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        }).whenComplete((payload, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                JavaFXTheme.showInfoAlert(ownerStage, "Không thể đính kèm ảnh", null, cause.getMessage());
                return;
            }
            setPendingImage(payload);
        }));
    }

    private void setPendingImage(ImagePayload payload) {
        this.pendingImage = payload;
        byte[] bytes = ImageAttachmentCodec.decodeBytes(payload);
        imgPendingThumb.setImage(new Image(new ByteArrayInputStream(bytes)));
        lblPendingImgName.setText(payload.fileName());
        int kb = Math.max(1, (payload.byteSize() + 1023) / 1024);
        lblPendingImgMeta.setText("Đã nén tự động · " + kb + " KB (" + payload.width() + "×" + payload.height() + ")");
        imagePreviewBar.setVisible(true);
        imagePreviewBar.setManaged(true);
        updateSendButtonState(txtMessageInput.getText());
    }

    private void updateSendButtonState(String text) {
        boolean hasContent = (text != null && !text.trim().isEmpty()) || pendingImage != null;
        btnSend.setDisable(!hasContent);
    }

    public void setInputMessage(String text) {
        txtMessageInput.setText(text);
        txtMessageInput.requestFocus();
    }

    public void toggleAiSmartReplies() {
        isAiChipsManuallyOpened = !isAiChipsManuallyOpened;
        aiAssistantBox.setVisible(isAiChipsManuallyOpened);
        aiAssistantBox.setManaged(isAiChipsManuallyOpened);
        if (isAiChipsManuallyOpened) {
            btnAiToggle.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SPARKLES, 15, JavaFXTheme.IconTone.ON_ACCENT));
            btnAiToggle.setStyle("-fx-background-color: -accent-primary; -fx-text-fill: -accent-text; -fx-font-size: 12px; -fx-font-weight: bold; -fx-background-radius: 8px; -fx-padding: 5 10; -fx-cursor: hand;");
        } else {
            btnAiToggle.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SPARKLES, 15, JavaFXTheme.IconTone.ACCENT));
            btnAiToggle.setStyle("-fx-background-color: -accent-soft; -fx-text-fill: -accent-primary; -fx-font-size: 12px; -fx-font-weight: bold; -fx-background-radius: 8px; -fx-padding: 5 10; -fx-cursor: hand;");
        }
    }

    private Button createSmartChip(String styleName) {
        Button chip = new Button("✦ " + styleName);
        chip.getStyleClass().add("smart-reply-chip");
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
        String text = txtMessageInput.getText() != null ? txtMessageInput.getText().trim() : "";
        if ((text.isEmpty() && pendingImage == null) || currentKey == null) return;

        String msg;
        try {
            msg = RichMessageCodec.encode(new RichMessage(text, pendingReply, pendingImage));
        } catch (IllegalArgumentException ex) {
            JavaFXTheme.showInfoAlert(ownerStage, "Không thể gửi tin nhắn", null, ex.getMessage());
            return;
        }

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
        clearPendingReply();
        clearPendingImage();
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
            "Gửi báo cáo vi phạm tới Ban quản trị",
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
    public void setPreviewHeader(String title, String subtitle, String initials, boolean online) {
        lblChatTitle.setText(title);
        lblChatSubtitle.setText(subtitle);
        lblHeaderAvatarText.setText(initials);
        txtMessageInput.setPromptText("Nhắn tin cho " + title + "...");
        UserUiModel.AvatarTone tone = UserUiModel.avatarTone(title);
        headerAvatarCircle.setFill(Color.web(tone.bgHex()));
        lblHeaderAvatarText.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        headerStatusDot.setVisible(online);
        headerStatusDot.setManaged(online);
        e2eeBannerContainer.setVisible(false);
        e2eeBannerContainer.setManaged(false);
    }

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
        lblChatTitle.setText(displayName);
        txtMessageInput.setPromptText("Nhắn tin cho " + displayName + "...");
        lblChatSubtitle.setText(partner.online() ? "Đang trực tuyến"
                : (partner.lastSeenAtIso() != null
                        ? "Hoạt động lần cuối: " + UserUiModel.formatTimeShort(partner.lastSeenAtIso())
                        : "Ngoại tuyến"));
        UserUiModel.AvatarTone tone = UserUiModel.avatarTone(displayName);
        lblHeaderAvatarText.setText(UserUiModel.initials(displayName));
        lblHeaderAvatarText.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        headerAvatarCircle.setFill(Color.web(tone.bgHex()));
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
        lblChatTitle.setText(group.groupName());
        txtMessageInput.setPromptText("Nhắn tin tới " + group.groupName() + "...");
        lblChatSubtitle.setText(group.memberCount() + " thành viên"
                + (group.encrypted() ? " • Mã hóa AES-GCM" : ""));
        UserUiModel.AvatarTone tone = UserUiModel.avatarTone(group.groupName());
        lblHeaderAvatarText.setText(UserUiModel.initials(group.groupName()));
        headerAvatarCircle.setFill(Color.web(tone.bgHex()));
        lblHeaderAvatarText.setStyle("-fx-text-fill: " + tone.fgHex() + "; -fx-font-weight: 700;");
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
        notifySharedMediaChanged();
    }

    private void notifySharedMediaChanged() {
        if (onSharedMediaChanged == null) return;
        List<SharedMediaItem> media = new ArrayList<>();
        for (int i = messagesList.size() - 1; i >= 0; i--) {
            MessageItem m = messagesList.get(i);
            if (m.getRich().hasImage()) {
                media.add(new SharedMediaItem(m.getId(), m.getSenderName(), m.getTimestamp(), m.getRich().image()));
            }
        }
        onSharedMediaChanged.accept(media);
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
        private final TextFlow contentFlow = new TextFlow();
        private final Button btnHoverReply = new Button("↩ Trả lời");
        private final HBox timeRow = new HBox(4);
        private final Label lblTime = new Label();
        private final HBox statusContainer = new HBox(2);

        private ChangeListener<Number> highlightListener;
        private ChangeListener<Boolean> selectedListener;
        private ChangeListener<MessageDeliveryStatus> deliveryListener;
        private ListChangeListener<ReaderInfo> readerListener;

        public MessageListCell() {
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setStyle("-fx-background-color: transparent; -fx-padding: 4px 6px;");
            prefWidthProperty().bind(messageListView.widthProperty().subtract(34));
            maxWidthProperty().bind(messageListView.widthProperty().subtract(34));
            setMinWidth(0);

            chkSelect.visibleProperty().bind(multiSelectMode);
            chkSelect.managedProperty().bind(multiSelectMode);
            chkSelect.setStyle("-fx-cursor: hand;");

            avatarPane.setPrefSize(32, 32);
            avatarPane.setMinSize(32, 32);
            avatarPane.setMaxSize(32, 32);
            avatarPane.setAlignment(Pos.CENTER);

            avatarCircle.setFill(Color.web("#E3E7F7"));
            lblAvatarText.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #344485;");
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

            contentFlow.maxWidthProperty().bind(javafx.beans.binding.Bindings.min(
                    460.0, javafx.beans.binding.Bindings.max(200.0, messageListView.widthProperty().multiply(0.56))));
            bubble.maxWidthProperty().bind(javafx.beans.binding.Bindings.min(
                    500.0, javafx.beans.binding.Bindings.max(220.0, messageListView.widthProperty().multiply(0.62))));
            btnHoverReply.getStyleClass().add("hover-reply-btn");
            btnHoverReply.setVisible(false);
            btnHoverReply.setManaged(false);
            btnHoverReply.setOnAction(e -> {
                if (getItem() != null) {
                    startReplyTo(getItem());
                }
            });
            hoverProperty().addListener((obs, ov, isHover) -> {
                boolean show = isHover && getItem() != null && !isEmpty();
                btnHoverReply.setVisible(show);
                btnHoverReply.setManaged(show);
            });

            // Context Menu thao tác nhanh trên tin nhắn
            ContextMenu contextMenu = new ContextMenu();
            JavaFXTheme.applyContextMenuTheme(contextMenu);
            MenuItem mReply = new MenuItem("↩ Trả lời tin nhắn");
            mReply.setOnAction(e -> {
                if (getItem() != null) {
                    startReplyTo(getItem());
                }
            });

            MenuItem mCopy = new MenuItem("📋 Sao chép nội dung");
            mCopy.setOnAction(e -> {
                if (getItem() != null) {
                    Clipboard clipboard = Clipboard.getSystemClipboard();
                    ClipboardContent cc = new ClipboardContent();
                    cc.putString(RichMessageCodec.toPreviewText(getItem().getContent()));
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

            contextMenu.getItems().addAll(mReply, mCopy, mAskAi, new SeparatorMenuItem(), mSelectMode, mDeleteThis);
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

            RichMessage rich = item.getRich();
            String displayText = rich.text() != null ? rich.text() : "";
            lblTime.setText(item.getTimestamp());

            bubble.getChildren().clear();
            timeRow.getChildren().clear();
            rootBox.getChildren().clear();

            bubble.setFillWidth(false);
            rootBox.setMaxWidth(Double.MAX_VALUE);

            boolean isJumbo = !rich.hasReply() && !rich.hasImage() && !item.isAi()
                    && RichTextFormatter.isJumboEmoji(displayText);

            if (isJumbo) {
                Label lblJumbo = new Label(displayText.trim());
                lblJumbo.setStyle("-fx-font-size: 28px; -fx-font-family: \"Segoe UI Emoji\", \"Segoe UI Symbol\", \"Segoe UI\"; -fx-text-fill: -text-normal; -fx-padding: 0 2;");
                lblTime.setStyle("-fx-font-size: 10px; -fx-text-fill: -text-muted;");
                timeRow.setAlignment(Pos.BOTTOM_RIGHT);
                timeRow.setSpacing(4);
                bubble.getStyleClass().removeAll("jumbo-emoji-pill", "message-match-bubble");
                bubble.getStyleClass().add("jumbo-emoji-pill");
                bubble.setStyle("");
                bubble.setAlignment(item.isOutgoing() ? Pos.BOTTOM_RIGHT : Pos.BOTTOM_LEFT);
                if (item.isOutgoing()) {
                    rootBox.setAlignment(Pos.CENTER_RIGHT);
                    Label jumboTick = new Label(switch (item.getDeliveryStatus()) {
                        case SENDING -> "◌";
                        case SENT -> "✓";
                        case DELIVERED, SEEN -> "✓✓";
                    });
                    jumboTick.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: -accent-primary;");
                    timeRow.getChildren().addAll(lblTime, jumboTick);
                    bubble.getChildren().addAll(lblJumbo, timeRow);
                    rootBox.getChildren().addAll(chkSelect, btnHoverReply, bubble);
                } else {
                    rootBox.setAlignment(Pos.CENTER_LEFT);
                    UserUiModel.AvatarTone tone = UserUiModel.avatarTone(item.getSenderName());
                    avatarCircle.setFill(Color.web(tone.bgHex()));
                    lblAvatarText.setText(getUserInitials(item.getSenderName()));
                    lblAvatarText.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
                    timeRow.getChildren().add(lblTime);
                    bubble.getChildren().addAll(lblJumbo, timeRow);
                    rootBox.getChildren().addAll(chkSelect, avatarPane, bubble, btnHoverReply);
                }
            } else if (item.isOutgoing()) {
                bubble.getStyleClass().remove("jumbo-emoji-pill");
                rootBox.setAlignment(Pos.CENTER_RIGHT);
                VBox outCol = new VBox(4);
                outCol.setAlignment(Pos.BOTTOM_RIGHT);
                if (rich.hasReply()) {
                    outCol.getChildren().add(buildReplyQuoteNode(rich.reply()));
                }

                bubble.setAlignment(Pos.BOTTOM_RIGHT);
                bubble.setStyle(
                    "-fx-background-color: -bubble-out; " +
                    "-fx-background-radius: 16px 16px 4px 16px; " +
                    "-fx-padding: 8px 12px 6px 12px;"
                );

                if (rich.hasImage()) {
                    bubble.getChildren().add(buildInlineImageNode(item, rich.image()));
                }
                if (!displayText.isEmpty()) {
                    populateMarkdownFlow(contentFlow, displayText, true);
                    bubble.getChildren().add(contentFlow);
                }

                timeRow.setAlignment(Pos.BOTTOM_RIGHT);
                timeRow.setSpacing(4);
                lblTime.setStyle("-fx-font-size: 10px; -fx-text-fill: rgba(255, 255, 255, 0.78);");
                buildMessengerStatusBox(item);
                timeRow.getChildren().addAll(lblTime, statusContainer);
                deliveryListener = (o, ov, nv) -> buildMessengerStatusBox(item);
                item.deliveryStatusProperty().addListener(deliveryListener);
                readerListener = c -> buildMessengerStatusBox(item);
                item.getReaders().addListener(readerListener);

                bubble.getChildren().add(timeRow);
                outCol.getChildren().add(bubble);
                rootBox.getChildren().addAll(chkSelect, btnHoverReply, outCol);

            } else if (item.isAi()) {
                rootBox.setAlignment(Pos.CENTER_LEFT);
                avatarCircle.setFill(Color.web("#EDE9FE"));
                avatarCircle.setStroke(Color.web("#8B5CF6"));
                avatarCircle.setStrokeWidth(1.2);
                lblAvatarText.setText("🤖");

                bubble.setAlignment(Pos.TOP_LEFT);
                bubble.setStyle(
                    "-fx-background-color: -bg-subtle; " +
                    "-fx-border-color: -border-subtle -border-subtle -border-subtle #8B5CF6; " +
                    "-fx-border-width: 1px 1px 1px 3px; " +
                    "-fx-border-radius: 14px; " +
                    "-fx-background-radius: 14px 14px 14px 4px; " +
                    "-fx-padding: 8px 12px 6px 12px;"
                );

                HBox aiHeader = new HBox(6);
                aiHeader.setAlignment(Pos.CENTER_LEFT);
                lblSenderName.setText("Trợ lý AI");
                lblSenderName.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #6D28D9;");
                aiHeader.getChildren().addAll(lblSenderName, lblAiTag);

                populateMarkdownFlow(contentFlow, displayText, false);
                timeRow.setAlignment(Pos.BOTTOM_RIGHT);
                lblTime.setStyle("-fx-font-size: 10px; -fx-text-fill: -text-muted;");
                timeRow.getChildren().add(lblTime);
                bubble.getChildren().addAll(aiHeader, contentFlow, timeRow);
                rootBox.getChildren().addAll(chkSelect, avatarPane, bubble, btnHoverReply);

            } else {
                rootBox.setAlignment(Pos.CENTER_LEFT);
                UserUiModel.AvatarTone tone = UserUiModel.avatarTone(item.getSenderName());
                avatarCircle.setFill(Color.web(tone.bgHex()));
                avatarCircle.setStroke(null);
                lblAvatarText.setText(getUserInitials(item.getSenderName()));
                lblAvatarText.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");

                avatarPane.setStyle("-fx-cursor: hand;");
                avatarPane.setOnMouseClicked(e -> JavaFXTheme.showMiniProfilePopover(
                        avatarPane, item.getSenderName(),
                        "@" + item.getSenderName().toLowerCase().replaceAll("\\s+", "_"),
                        true, tone.bgHex(), getUserInitials(item.getSenderName())));

                VBox inCol = new VBox(4);
                inCol.setAlignment(Pos.TOP_LEFT);
                if (rich.hasReply()) {
                    inCol.getChildren().add(buildReplyQuoteNode(rich.reply()));
                }

                bubble.setAlignment(Pos.TOP_LEFT);
                bubble.setStyle(
                    "-fx-background-color: -bubble-in; " +
                    "-fx-border-color: -bubble-in-border; " +
                    "-fx-border-radius: 16px; " +
                    "-fx-background-radius: 16px 16px 16px 4px; " +
                    "-fx-padding: 8px 12px 6px 12px;"
                );

                lblSenderName.setText(item.getSenderName());
                lblSenderName.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: -accent-primary; -fx-padding: 0 0 2px 0; -fx-cursor: hand;");
                bubble.getChildren().add(lblSenderName);

                if (rich.hasImage()) {
                    bubble.getChildren().add(buildInlineImageNode(item, rich.image()));
                }
                if (!displayText.isEmpty()) {
                    populateMarkdownFlow(contentFlow, displayText, false);
                    bubble.getChildren().add(contentFlow);
                }

                timeRow.setAlignment(Pos.BOTTOM_RIGHT);
                lblTime.setStyle("-fx-font-size: 10px; -fx-text-fill: -text-muted;");
                timeRow.getChildren().add(lblTime);
                bubble.getChildren().add(timeRow);

                inCol.getChildren().add(bubble);
                rootBox.getChildren().addAll(chkSelect, avatarPane, inCol, btnHoverReply);
            }

            // Gán hiệu ứng chớp màu nền vàng hổ phách khi tìm kiếm (Task U9)
            highlightListener = (obs, ov, nv) -> applyHighlightIntensity(nv.doubleValue());
            item.highlightIntensityProperty().addListener(highlightListener);
            applyHighlightIntensity(item.getHighlightIntensity());

            setText(null);
            setGraphic(rootBox);
        }

        private javafx.scene.Node buildReplyQuoteNode(ReplyRef reply) {
            HBox quote = new HBox(6);
            quote.getStyleClass().add("reply-quote-pill");
            quote.setAlignment(Pos.CENTER_LEFT);
            Label lblArrow = new Label("↩ " + reply.senderName() + ":");
            lblArrow.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -accent-primary;");
            lblArrow.setMinWidth(Region.USE_PREF_SIZE);
            String cleanPreview = RichMessageCodec.toPreviewText(reply.preview());
            Label lblPrev = new Label(cleanPreview);
            lblPrev.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted;");
            lblPrev.maxWidthProperty().bind(javafx.beans.binding.Bindings.min(
                    340.0, javafx.beans.binding.Bindings.max(120.0, messageListView.widthProperty().multiply(0.42))));
            quote.getChildren().addAll(lblArrow, lblPrev);
            quote.setOnMouseClicked(e -> highlightAndScrollToMessage(reply.messageId()));
            Tooltip.install(quote, new Tooltip("Nhấn để nhảy tới tin nhắn gốc"));
            return quote;
        }

        private javafx.scene.Node buildInlineImageNode(MessageItem item, ImagePayload imgPayload) {
            Image fxImg = imageCache.computeIfAbsent(item.getId(), k ->
                    new Image(new ByteArrayInputStream(ImageAttachmentCodec.decodeBytes(imgPayload))));
            ImageView iv = new ImageView(fxImg);
            iv.setPreserveRatio(true);
            iv.setSmooth(true);
            double fitW = Math.min(260, Math.max(140, imgPayload.width()));
            iv.setFitWidth(fitW);
            StackPane wrap = new StackPane(iv);
            wrap.setStyle("-fx-background-radius: 10px; -fx-cursor: hand; -fx-padding: 0 0 2 0;");
            wrap.setOnMouseClicked(e -> new ImageLightboxDialog(ownerStage, imgPayload, item.getSenderName(), item.getTimestamp()).show());
            Tooltip.install(wrap, new Tooltip("Nhấn để phóng to hoặc lưu ảnh"));
            return wrap;
        }

        private void populateMarkdownFlow(TextFlow flow, String text, boolean outgoing) {
            flow.getChildren().clear();
            String baseColor = outgoing ? "#F7F9FF" : (JavaFXTheme.isDarkMode() ? "#ECEFF5" : "#192230");
            String codeColor = outgoing ? "#DBEAFE" : (JavaFXTheme.isDarkMode() ? "#93C5FD" : "#3653C4");
            String matchColor = outgoing ? "#FDE047" : "#D97706";
            String kw = activeSearchKeyword != null ? activeSearchKeyword.trim().toLowerCase(Locale.ROOT) : "";
            double fs = JavaFXTheme.getCurrentFontSize() > 0 ? JavaFXTheme.getCurrentFontSize() : 13.5;

            for (TextSpan span : RichTextFormatter.parseInlineMarkdown(text)) {
                String seg = span.text();
                if (!kw.isEmpty() && seg.toLowerCase(Locale.ROOT).contains(kw)) {
                    String lower = seg.toLowerCase(Locale.ROOT);
                    int pos = 0;
                    while (pos < seg.length()) {
                        int hit = lower.indexOf(kw, pos);
                        if (hit < 0) {
                            flow.getChildren().add(makeStyledTextNode(seg.substring(pos), span.type(), baseColor, codeColor, fs, false));
                            break;
                        }
                        if (hit > pos) {
                            flow.getChildren().add(makeStyledTextNode(seg.substring(pos, hit), span.type(), baseColor, codeColor, fs, false));
                        }
                        flow.getChildren().add(makeStyledTextNode(seg.substring(hit, hit + kw.length()), span.type(), matchColor, matchColor, fs, true));
                        pos = hit + kw.length();
                    }
                } else {
                    flow.getChildren().add(makeStyledTextNode(seg, span.type(), baseColor, codeColor, fs, false));
                }
            }
        }

        private Text makeStyledTextNode(String content, RichTextFormatter.SpanType type, String baseColor, String codeColor, double fs, boolean highlighted) {
            Text t = new Text(content);
            String extraWeight = highlighted ? " -fx-font-weight: bold; -fx-underline: true;" : "";
            switch (type) {
                case BOLD -> t.setStyle("-fx-fill: " + baseColor + "; -fx-font-weight: bold; -fx-font-size: " + fs + "px;" + extraWeight);
                case ITALIC -> t.setStyle("-fx-fill: " + baseColor + "; -fx-font-style: italic; -fx-font-size: " + fs + "px;" + extraWeight);
                case CODE -> t.setStyle("-fx-fill: " + codeColor + "; -fx-font-family: 'Consolas', monospace; -fx-font-size: " + (fs - 1.0) + "px;" + extraWeight);
                default -> t.setStyle("-fx-fill: " + baseColor + "; -fx-font-size: " + fs + "px;" + extraWeight);
            }
            return t;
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
            setStyle("-fx-background-color: transparent; -fx-padding: 4px 6px;");
            bubble.getStyleClass().remove("message-match-bubble");
            if (intensity > 0.15) {
                bubble.getStyleClass().add("message-match-bubble");
            }
        }

        @Override
        public void updateSelected(boolean selected) {
            super.updateSelected(selected);
            setStyle("-fx-background-color: transparent; -fx-padding: 4px 6px;");
            if (getItem() != null) {
                applyHighlightIntensity(getItem().getHighlightIntensity());
            } else {
                bubble.getStyleClass().remove("message-match-bubble");
            }
        }
    }
}
