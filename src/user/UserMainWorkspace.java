package user;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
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
import shared.dto.AccountLockedPushDTO;
import shared.dto.DirectConversationSummaryDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendStatusPushDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.GroupUpdatedPushDTO;
import shared.dto.UserDTO;
import user.UserPushListener.ConnectionState;
import user.UserUiModel.ConversationKey;
import user.UserUiModel.ConversationSummary;

/**
 * Khung Không gian Làm việc Chính của Phân hệ Người dùng (Task U3, M6, M7 — UserMainWorkspace)
 * Kết nối trực tiếp TCP Socket Server qua {@link UserSocketClient} và {@link UserServiceClient}.
 */
public class UserMainWorkspace extends BorderPane {

    private final Stage primaryStage;
    private UserDTO currentUser;
    private final UserSocketClient socketClient;
    private final UserServiceClient api;
    private final Runnable onLogout;

    // Banner trạng thái kết nối
    private final HBox connectionBanner = new HBox(10);
    private final Label lblConnectionStatus = new Label();
    private final Button btnReconnectNow = new Button("Thử lại ngay");

    // Cột 1: Navigation Rail
    private final VBox navRail = new VBox(16);
    private final StackPane navAvatarBox = new StackPane();
    private final Circle navAvatarCircle = new Circle(20, Color.web("#4E6BF2"));
    private final Label lblNavInitials = new Label();
    private final Button btnNavChat = new Button("💬");
    private final Button btnNavFriends = new Button("👥");
    private final Button btnNavSettings = new Button("⚙");
    private final Button btnNavLogout = new Button("🚪");
    private boolean isChatMode = true;

    // Cột 2: Sub-Sidebar
    private final VBox subSidebar = new VBox(12);
    private final Label lblSidebarTitle = new Label("Đoạn chat");
    private final TextField txtSearch = new TextField();
    private final Button btnClearSearch = new Button("✕");
    private final Button btnNewGroup = new Button("➕");
    private final VBox conversationListBox = new VBox(4);
    private final VBox friendsCategoryBox = new VBox(4);
    private final ScrollPane conversationScrollPane = new ScrollPane();
    private String currentFriendsCat = "online";
    private String currentChatFilter = "all";
    private final HBox pillFilterBar = new HBox(6);
    private final Button pillAll = new Button("Tất cả");
    private final Button pillUnread = new Button("Chưa đọc");
    private final Button pillGroups = new Button("Nhóm");

    // Cột 3: Main View
    private final BorderPane mainViewPane = new BorderPane();
    private ChatConversationView chatConversationView;
    private EmptyChatWelcomeView emptyWelcomeView;
    private boolean isSidebarOpen = true;

    // Cột 4: Right Drawer
    private final VBox rightDrawer = new VBox();
    private GroupManagementDrawer groupManagementDrawer;
    private UserDirectDrawer directUserDrawer;
    private boolean isDrawerOpen = true;

    // View Quản lý Bạn bè
    private FriendsManagementView friendsManagementView;

    // Dữ liệu live từ Server
    private final Map<Long, DirectConversationSummaryDTO> dmMap = new HashMap<>();
    private final Map<Long, GroupDTO> groupMap = new HashMap<>();
    private final Map<Long, String> groupLastSnippet = new HashMap<>();
    private final Map<Long, String> groupLastTime = new HashMap<>();
    private final Map<Long, Integer> groupUnread = new HashMap<>();
    private final List<UserDTO> cachedFriends = new ArrayList<>();
    private int cachedPendingCount = 0;

    private ConversationKey currentKey;
    private CustomTitleBar customTitleBar;

    public UserMainWorkspace(
            Stage primaryStage,
            UserDTO currentUser,
            UserSocketClient socketClient,
            UserServiceClient api,
            Runnable onLogout) {
        this.primaryStage = primaryStage;
        this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
        this.socketClient = Objects.requireNonNull(socketClient, "socketClient");
        this.api = Objects.requireNonNull(api, "api");
        this.onLogout = onLogout;

        getStyleClass().add("ambient-canvas");

        customTitleBar = new CustomTitleBar(
                primaryStage,
                "Java Chat System — Không gian làm việc (@" + currentUser.username() + ")",
                onLogout);
        buildConnectionBanner();
        VBox topBox = new VBox(customTitleBar, connectionBanner);
        setTop(topBox);

        buildNavigationRail();
        buildSubSidebar();
        buildMainView();
        buildRightDrawer();

        setLeft(new HBox(navRail, subSidebar));
        setCenter(mainViewPane);
        setRight(rightDrawer);

        showEmptyWelcome();
        registerPushListener();
        loadInitialData();

        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.setOnKeyPressed(e -> {
                    if (e.isControlDown() && e.isShiftDown() && e.getCode() == KeyCode.F) {
                        openGlobalSearchDialog(txtSearch.getText());
                    } else if (e.isControlDown() && e.getCode() == KeyCode.K) {
                        openGlobalSearchDialog(txtSearch.getText());
                    } else if (e.isControlDown() && e.getCode() == KeyCode.B) {
                        toggleSidebar();
                    } else if (e.isControlDown() && e.getCode() == KeyCode.F) {
                        txtSearch.requestFocus();
                        txtSearch.selectAll();
                    }
                });
            }
        });
    }

    private void buildConnectionBanner() {
        connectionBanner.setAlignment(Pos.CENTER);
        connectionBanner.setPadding(new Insets(4, 12, 4, 12));
        connectionBanner.setStyle("-fx-background-color: #3A2A14; -fx-border-color: #F0B232; -fx-border-width: 0 0 1 0;");
        lblConnectionStatus.setStyle("-fx-text-fill: #FDE68A; -fx-font-size: 12px; -fx-font-weight: bold;");
        btnReconnectNow.getStyleClass().add("btn-secondary");
        btnReconnectNow.setStyle("-fx-font-size: 11px; -fx-padding: 2 10;");
        btnReconnectNow.setOnAction(e -> socketClient.triggerReconnectNow());
        connectionBanner.getChildren().addAll(lblConnectionStatus, btnReconnectNow);
        connectionBanner.setVisible(false);
        connectionBanner.setManaged(false);
    }

    private void registerPushListener() {
        socketClient.setPushListener(new UserPushListener() {
            @Override
            public void onDmNew(DirectMessageDTO message) {
                Platform.runLater(() -> handleIncomingDm(message));
            }

            @Override
            public void onGroupMessageNew(GroupMessageDTO message) {
                Platform.runLater(() -> handleIncomingGroupMessage(message));
            }

            @Override
            public void onFriendRequest(FriendRequestDTO request) {
                Platform.runLater(() -> {
                    cachedPendingCount++;
                    if (friendsManagementView != null) {
                        friendsManagementView.onIncomingFriendRequest(request);
                        cachedPendingCount = friendsManagementView.getPendingRequestsCount();
                    }
                    if (!isChatMode) {
                        buildFriendsSidebarList();
                    }
                });
            }

            @Override
            public void onFriendStatus(FriendStatusPushDTO status) {
                Platform.runLater(() -> handleFriendStatusPush(status));
            }

            @Override
            public void onGroupUpdated(GroupUpdatedPushDTO update) {
                Platform.runLater(() -> handleGroupUpdatedPush(update));
            }

            @Override
            public void onAccountLocked(AccountLockedPushDTO locked) {
                Platform.runLater(() -> {
                    socketClient.setPushListener(null);
                    JavaFXTheme.showInfoAlert(
                            primaryStage,
                            "Phiên làm việc bị ngắt",
                            "Tài khoản đã bị khóa hoặc xóa",
                            locked.message());
                    if (onLogout != null) {
                        onLogout.run();
                    }
                });
            }

            @Override
            public void onConnectionStateChanged(ConnectionState state, String detail) {
                Platform.runLater(() -> {
                    boolean show = state == ConnectionState.RECONNECTING || state == ConnectionState.DISCONNECTED;
                    connectionBanner.setVisible(show);
                    connectionBanner.setManaged(show);
                    if (show) {
                        lblConnectionStatus.setText(detail != null && !detail.isBlank()
                                ? detail : "Mất kết nối tới máy chủ.");
                    }
                });
            }

            @Override
            public void onReconnected(UserDTO refreshedUser) {
                Platform.runLater(() -> {
                    if (refreshedUser != null) {
                        applyCurrentUser(refreshedUser);
                    }
                    loadInitialData();
                    if (currentKey != null) {
                        reloadActiveConversation();
                    }
                });
            }

            @Override
            public void onSessionExpired(String reason) {
                Platform.runLater(() -> {
                    socketClient.setPushListener(null);
                    JavaFXTheme.showInfoAlert(primaryStage, "Phiên hết hạn", null, reason);
                    if (onLogout != null) {
                        onLogout.run();
                    }
                });
            }
        });
    }

    private void loadInitialData() {
        api.listDmConversations().thenAccept(list -> Platform.runLater(() -> {
            dmMap.clear();
            for (DirectConversationSummaryDTO s : list) {
                dmMap.put(s.partner().id(), s);
            }
            if (isChatMode) {
                buildConversationList();
            }
        }));

        api.listGroups().thenAccept(groups -> Platform.runLater(() -> {
            groupMap.clear();
            for (GroupDTO g : groups) {
                groupMap.put(g.id(), g);
            }
            if (isChatMode) {
                buildConversationList();
            }
        }));

        api.listFriends(null).thenAccept(friends -> Platform.runLater(() -> {
            cachedFriends.clear();
            cachedFriends.addAll(friends);
            if (!isChatMode) {
                buildFriendsSidebarList();
            }
        }));

        api.listFriendRequests(null).thenAccept(reqs -> Platform.runLater(() -> {
            cachedPendingCount = reqs.size();
            if (!isChatMode) {
                buildFriendsSidebarList();
            }
        }));
    }

    private void applyCurrentUser(UserDTO user) {
        this.currentUser = user;
        String displayName = user.fullName() != null && !user.fullName().isBlank()
                ? user.fullName() : "@" + user.username();
        navAvatarCircle.setFill(Color.web(UserUiModel.avatarColor(displayName)));
        lblNavInitials.setText(UserUiModel.initials(displayName));
        Tooltip.install(navAvatarBox, new Tooltip("Hồ sơ & Cài đặt (@" + user.username() + ")"));
        primaryStage.setTitle("Java Chat System — Không gian làm việc (@" + user.username() + ")");
        if (chatConversationView != null) {
            chatConversationView.setCurrentUser(user);
        }
    }

    /* ==========================================================================
       CỘT 1: NAVIGATION RAIL (60px)
       ========================================================================== */
    private void buildNavigationRail() {
        navRail.setPrefWidth(60);
        navRail.setMinWidth(60);
        navRail.setMaxWidth(60);
        navRail.setAlignment(Pos.TOP_CENTER);
        navRail.setPadding(new Insets(16, 0, 16, 0));
        navRail.getStyleClass().add("nav-rail");

        navAvatarBox.setPrefSize(42, 42);
        navAvatarBox.getStyleClass().add("nav-avatar-btn");
        lblNavInitials.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #FFFFFF;");

        Circle onlineDot = new Circle(4.5, Color.web("#23A55A"));
        onlineDot.setStroke(Color.web("#0F1013"));
        onlineDot.setStrokeWidth(2);
        StackPane.setAlignment(onlineDot, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(onlineDot, new Insets(0, 2, 2, 0));

        navAvatarBox.getChildren().addAll(navAvatarCircle, lblNavInitials, onlineDot);
        navAvatarBox.setOnMouseClicked(e -> openSettingsDialog());
        applyCurrentUser(currentUser);

        btnNavChat.getStyleClass().addAll("nav-item-btn", "nav-item-btn-active");
        btnNavFriends.getStyleClass().add("nav-item-btn");
        btnNavSettings.getStyleClass().add("nav-item-btn");
        btnNavLogout.getStyleClass().add("nav-item-btn");

        JavaFXTheme.applyIconButton(btnNavChat);
        JavaFXTheme.applyIconButton(btnNavFriends);
        JavaFXTheme.applyIconButton(btnNavSettings);
        JavaFXTheme.applyIconButton(btnNavLogout);

        Tooltip.install(btnNavChat, new Tooltip("Đoạn chat & Nhóm"));
        Tooltip.install(btnNavFriends, new Tooltip("Danh bạ & Bạn bè"));
        Tooltip.install(btnNavSettings, new Tooltip("Cài đặt hệ thống"));
        Tooltip.install(btnNavLogout, new Tooltip("Đăng xuất tài khoản"));

        btnNavChat.setOnAction(e -> switchMode(true));
        btnNavFriends.setOnAction(e -> switchMode(false));
        btnNavSettings.setOnAction(e -> openSettingsDialog());
        btnNavLogout.setOnAction(e -> {
            if (onLogout != null) {
                onLogout.run();
            }
        });

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        navRail.getChildren().addAll(
                navAvatarBox,
                new Separator(),
                btnNavChat,
                btnNavFriends,
                spacer,
                btnNavSettings,
                btnNavLogout
        );
    }

    private void switchMode(boolean chatMode) {
        this.isChatMode = chatMode;
        txtSearch.clear();

        if (chatMode) {
            if (!btnNavChat.getStyleClass().contains("nav-item-btn-active")) {
                btnNavChat.getStyleClass().add("nav-item-btn-active");
            }
            btnNavFriends.getStyleClass().remove("nav-item-btn-active");

            lblSidebarTitle.setText("Đoạn chat");
            btnNewGroup.setVisible(true);
            btnNewGroup.setManaged(true);
            pillFilterBar.setVisible(true);
            pillFilterBar.setManaged(true);
            txtSearch.setPromptText("Tìm kiếm cuộc trò chuyện hoặc tin nhắn...");

            buildConversationList();
            conversationScrollPane.setContent(conversationListBox);

            if (currentKey != null) {
                mainViewPane.setCenter(chatConversationView);
                rightDrawer.setVisible(isDrawerOpen);
                rightDrawer.setManaged(isDrawerOpen);
            } else {
                showEmptyWelcome();
            }
            JavaFXTheme.applyTabContentTransition(mainViewPane.getCenter(), false);
        } else {
            if (!btnNavFriends.getStyleClass().contains("nav-item-btn-active")) {
                btnNavFriends.getStyleClass().add("nav-item-btn-active");
            }
            btnNavChat.getStyleClass().remove("nav-item-btn-active");

            lblSidebarTitle.setText("Danh bạ");
            btnNewGroup.setVisible(false);
            btnNewGroup.setManaged(false);
            pillFilterBar.setVisible(false);
            pillFilterBar.setManaged(false);
            txtSearch.setPromptText("Tìm bạn bè theo tên...");

            if (friendsManagementView == null) {
                friendsManagementView = new FriendsManagementView(
                        primaryStage,
                        api,
                        partner -> {
                            switchMode(true);
                            openDirectConversation(partner, null);
                        },
                        user -> openCreateGroupDialog(user),
                        this::syncFriendCountsFromView
                );
            } else {
                friendsManagementView.refreshAll();
            }
            buildFriendsSidebarList();
            conversationScrollPane.setContent(friendsCategoryBox);

            mainViewPane.setCenter(friendsManagementView);
            mainViewPane.setBottom(null);
            rightDrawer.setVisible(false);
            rightDrawer.setManaged(false);
            JavaFXTheme.applyTabContentTransition(friendsManagementView, true);
        }
    }

    private void syncFriendCountsFromView() {
        if (friendsManagementView != null) {
            cachedPendingCount = friendsManagementView.getPendingRequestsCount();
        }
        api.listFriends(null).thenAccept(friends -> Platform.runLater(() -> {
            cachedFriends.clear();
            cachedFriends.addAll(friends);
            if (!isChatMode) {
                buildFriendsSidebarList();
            }
        }));
    }

    private void openSettingsDialog() {
        UserSettingsDialog dialog = new UserSettingsDialog(primaryStage, api, currentUser, this::applyCurrentUser);
        dialog.showAndWait();
    }

    private void openCreateGroupDialog(UserDTO preselectedUser) {
        new GroupCreateDialog(primaryStage, cachedFriends, preselectedUser, api, detail -> {
            GroupDTO g = detail.group();
            groupMap.put(g.id(), g);
            switchMode(true);
            openGroupConversation(g, null);
            buildConversationList();
        }).show();
    }

    /* ==========================================================================
       CỘT 2: SUB-SIDEBAR (300px)
       ========================================================================== */
    private void buildSubSidebar() {
        subSidebar.setPrefWidth(300);
        subSidebar.setMinWidth(300);
        subSidebar.setMaxWidth(300);
        subSidebar.setPadding(new Insets(16, 12, 16, 12));
        subSidebar.getStyleClass().add("sub-sidebar");

        HBox topBox = new HBox(8);
        topBox.setAlignment(Pos.CENTER_LEFT);
        lblSidebarTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        btnNewGroup.getStyleClass().add("btn-icon-subtle");
        Tooltip.install(btnNewGroup, new Tooltip("Tạo nhóm trò chuyện mới"));
        JavaFXTheme.applyIconButton(btnNewGroup);
        btnNewGroup.setOnAction(e -> openCreateGroupDialog(null));

        Button btnCollapseSidebar = new Button();
        btnCollapseSidebar.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_CHEVRON_LEFT, 0.75));
        btnCollapseSidebar.getStyleClass().add("btn-icon-subtle");
        btnCollapseSidebar.setPrefSize(28, 28);
        btnCollapseSidebar.setMinSize(28, 28);
        btnCollapseSidebar.setMaxSize(28, 28);
        Tooltip.install(btnCollapseSidebar, new Tooltip("Thu gọn danh sách đoạn chat (Ctrl+B)"));
        JavaFXTheme.applyIconButton(btnCollapseSidebar);
        btnCollapseSidebar.setOnAction(e -> toggleSidebar());

        topBox.getChildren().addAll(lblSidebarTitle, sp, btnNewGroup, btnCollapseSidebar);

        HBox searchContainer = new HBox(6);
        searchContainer.setAlignment(Pos.CENTER_LEFT);
        searchContainer.setMinHeight(28);
        searchContainer.setPrefHeight(28);
        searchContainer.setMaxHeight(28);
        searchContainer.setStyle("-fx-background-color: -bg-input; -fx-border-color: -border-subtle; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-padding: 2px 8px;");

        Label lblSearchIcon = new Label("🔍");
        lblSearchIcon.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted;");

        txtSearch.setPromptText("Tìm kiếm cuộc trò chuyện...");
        txtSearch.setStyle(
                "-fx-background-color: transparent; " +
                "-fx-background-insets: 0; " +
                "-fx-border-color: transparent; " +
                "-fx-border-width: 0; " +
                "-fx-focus-color: transparent; " +
                "-fx-faint-focus-color: transparent; " +
                "-fx-text-fill: -text-normal; " +
                "-fx-font-size: 11.5px; " +
                "-fx-padding: 0;"
        );
        HBox.setHgrow(txtSearch, Priority.ALWAYS);

        txtSearch.focusedProperty().addListener((obs, ov, focused) -> {
            if (focused) {
                searchContainer.setStyle("-fx-background-color: -bg-input; -fx-border-color: -accent-primary; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-padding: 2px 8px;");
            } else {
                searchContainer.setStyle("-fx-background-color: -bg-input; -fx-border-color: -border-subtle; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-padding: 2px 8px;");
            }
        });

        btnClearSearch.getStyleClass().add("btn-icon-subtle");
        btnClearSearch.setStyle("-fx-font-size: 11px; -fx-padding: 2 4;");
        btnClearSearch.setVisible(false);
        btnClearSearch.setOnAction(e -> {
            txtSearch.clear();
            txtSearch.requestFocus();
        });

        searchContainer.getChildren().addAll(lblSearchIcon, txtSearch, btnClearSearch);

        txtSearch.textProperty().addListener((obs, oldV, newV) -> {
            boolean hasText = newV != null && !newV.trim().isEmpty();
            btnClearSearch.setVisible(hasText);
            if (isChatMode) {
                if (hasText) {
                    renderSidebarSearchResults(newV.trim());
                } else {
                    buildConversationList();
                }
            } else if (friendsManagementView != null) {
                friendsManagementView.setExternalFilterText(newV != null ? newV.trim() : "");
            }
        });

        setupChatPills();

        conversationScrollPane.setFitToWidth(true);
        conversationScrollPane.getStyleClass().add("transparent-scroll");
        VBox.setVgrow(conversationScrollPane, Priority.ALWAYS);

        buildConversationList();
        conversationScrollPane.setContent(conversationListBox);

        subSidebar.getChildren().addAll(topBox, searchContainer, pillFilterBar, conversationScrollPane);
    }

    private void setupChatPills() {
        pillFilterBar.setAlignment(Pos.CENTER_LEFT);
        pillFilterBar.setPadding(new Insets(2, 0, 4, 0));

        configurePill(pillAll, "all");
        configurePill(pillUnread, "unread");
        configurePill(pillGroups, "groups");

        updateChatPillStyles();
        pillFilterBar.getChildren().addAll(pillAll, pillUnread, pillGroups);
    }

    private void configurePill(Button pill, String filterType) {
        pill.setOnAction(e -> {
            this.currentChatFilter = filterType;
            updateChatPillStyles();
            buildConversationList();
        });
        JavaFXTheme.applyTactileButton(pill);
    }

    private void updateChatPillStyles() {
        String activeStyle = "-fx-background-color: #2D313D; -fx-text-fill: #FFFFFF; -fx-font-weight: bold; -fx-font-size: 11.5px; -fx-background-radius: 12px; -fx-padding: 3 10; -fx-cursor: hand;";
        String inactiveStyle = "-fx-background-color: transparent; -fx-text-fill: -text-muted; -fx-font-size: 11.5px; -fx-background-radius: 12px; -fx-padding: 3 10; -fx-cursor: hand;";

        pillAll.setStyle("all".equals(currentChatFilter) ? activeStyle : inactiveStyle);
        pillUnread.setStyle("unread".equals(currentChatFilter) ? activeStyle : inactiveStyle);
        pillGroups.setStyle("groups".equals(currentChatFilter) ? activeStyle : inactiveStyle);
    }

    private List<ConversationSummary> buildMergedConversations() {
        List<ConversationSummary> all = new ArrayList<>();
        for (DirectConversationSummaryDTO dm : dmMap.values()) {
            all.add(ConversationSummary.fromDirect(dm));
        }
        for (GroupDTO g : groupMap.values()) {
            all.add(ConversationSummary.fromGroup(
                    g,
                    groupLastSnippet.get(g.id()),
                    groupLastTime.getOrDefault(g.id(), g.createdAtIso()),
                    groupUnread.getOrDefault(g.id(), 0)));
        }
        all.sort(Comparator.comparing((ConversationSummary c) -> UserUiModel.parseInstantOrEpoch(c.lastTimeIso()))
                .reversed());
        return all;
    }

    private void buildConversationList() {
        conversationListBox.getChildren().clear();

        int displayedCount = 0;
        for (ConversationSummary conv : buildMergedConversations()) {
            if ("unread".equals(currentChatFilter) && conv.unreadCount() <= 0) {
                continue;
            }
            if ("groups".equals(currentChatFilter) && !conv.key().group()) {
                continue;
            }
            displayedCount++;
            conversationListBox.getChildren().add(createConversationItem(conv));
        }

        if (displayedCount == 0) {
            VBox emptyBox = new VBox(6);
            emptyBox.setAlignment(Pos.CENTER);
            emptyBox.setPadding(new Insets(24, 8, 24, 8));
            Label lblEmpty = new Label("Không có cuộc trò chuyện nào");
            lblEmpty.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted;");
            emptyBox.getChildren().add(lblEmpty);
            conversationListBox.getChildren().add(emptyBox);
        }
    }

    private void renderSidebarSearchResults(String query) {
        conversationListBox.getChildren().clear();
        String lower = query.toLowerCase(Locale.ROOT);
        List<ConversationSummary> matches = buildMergedConversations().stream()
                .filter(c -> c.title().toLowerCase(Locale.ROOT).contains(lower)
                        || c.snippet().toLowerCase(Locale.ROOT).contains(lower))
                .toList();

        if (!matches.isEmpty()) {
            Label lblSection = new Label("CUỘC TRÒ CHUYỆN (" + matches.size() + ")");
            lblSection.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted; -fx-padding: 4 6 2 6;");
            conversationListBox.getChildren().add(lblSection);

            for (ConversationSummary conv : matches) {
                conversationListBox.getChildren().add(createConversationItem(conv));
            }
        } else {
            VBox emptyBox = new VBox(6);
            emptyBox.setAlignment(Pos.CENTER);
            emptyBox.setPadding(new Insets(20, 10, 12, 10));
            Label lblNone = new Label("Không tìm thấy cuộc trò chuyện phù hợp");
            lblNone.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted;");
            emptyBox.getChildren().add(lblNone);
            conversationListBox.getChildren().add(emptyBox);
        }

        Button btnSearchGlobal = new Button("🌐 Tìm tin nhắn chứa \"" + (query.length() > 18 ? query.substring(0, 15) + "..." : query) + "\"...");
        btnSearchGlobal.setStyle(
                "-fx-background-color: rgba(78, 107, 242, 0.12); " +
                "-fx-border-color: rgba(78, 107, 242, 0.35); " +
                "-fx-border-radius: 8px; " +
                "-fx-background-radius: 8px; " +
                "-fx-text-fill: -text-link; " +
                "-fx-font-size: 12px; " +
                "-fx-padding: 8px 12px; " +
                "-fx-cursor: hand; " +
                "-fx-max-width: infinity;"
        );
        btnSearchGlobal.setOnAction(e -> openGlobalSearchDialog(query));
        JavaFXTheme.applyTactileButton(btnSearchGlobal);
        conversationListBox.getChildren().add(btnSearchGlobal);
    }

    public void openGlobalSearchDialog(String initialQuery) {
        GlobalSearchDialog dialog = new GlobalSearchDialog(
                primaryStage,
                initialQuery,
                buildMergedConversations(),
                api,
                (key, messageId) -> {
                    switchMode(true);
                    navigateToConversationKey(key, messageId);
                });
        dialog.showAndWait();
    }

    private HBox createConversationItem(ConversationSummary conv) {
        HBox item = new HBox(10);
        item.setAlignment(Pos.CENTER_LEFT);
        item.getStyleClass().add("conversation-item");
        if (conv.key().equals(currentKey)) {
            item.getStyleClass().add("conversation-item-selected");
        }

        StackPane avtBox = new StackPane();
        avtBox.setPrefSize(42, 42);
        avtBox.setMinSize(42, 42);
        avtBox.setMaxSize(42, 42);
        avtBox.setAlignment(Pos.CENTER);
        Circle c = new Circle(21, Color.web(conv.avatarColor()));
        Label lblI = new Label(conv.initials());
        lblI.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #FFFFFF;");
        lblI.setAlignment(Pos.CENTER);
        StackPane.setAlignment(c, Pos.CENTER);
        StackPane.setAlignment(lblI, Pos.CENTER);
        avtBox.getChildren().addAll(c, lblI);

        if (!conv.key().group() && conv.online()) {
            Circle dot = new Circle(4.5, Color.web("#23A55A"));
            dot.setStroke(Color.web("#1B1D22"));
            dot.setStrokeWidth(2);
            StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
            avtBox.getChildren().add(dot);
        }

        VBox meta = new VBox(2);
        HBox titleRow = new HBox(6);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Label lblT = new Label(conv.title());
        lblT.getStyleClass().add("conversation-item-title");

        if (conv.encrypted()) {
            Label lblLock = new Label("🔒");
            lblLock.setStyle("-fx-font-size: 11px;");
            titleRow.getChildren().addAll(lblT, lblLock);
        } else {
            titleRow.getChildren().add(lblT);
        }

        Label lblS = new Label(conv.snippet());
        lblS.getStyleClass().add("conversation-item-snippet");

        meta.getChildren().addAll(titleRow, lblS);
        HBox.setHgrow(meta, Priority.ALWAYS);

        VBox rightBox = new VBox(4);
        rightBox.setAlignment(Pos.CENTER_RIGHT);

        Label lblTime = new Label(UserUiModel.formatTimeShort(conv.lastTimeIso()));
        lblTime.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted;");
        rightBox.getChildren().add(lblTime);

        if (conv.unreadCount() > 0) {
            Label lblBadge = new Label(String.valueOf(conv.unreadCount()));
            lblBadge.getStyleClass().add("unread-badge");
            rightBox.getChildren().add(lblBadge);
        }

        item.getChildren().addAll(avtBox, meta, rightBox);

        item.setOnMouseClicked(e -> {
            if (conv.key().group() && conv.group() != null) {
                openGroupConversation(conv.group(), null);
            } else if (conv.partner() != null) {
                openDirectConversation(conv.partner(), null);
            }
        });

        return item;
    }

    private void buildFriendsSidebarList() {
        friendsCategoryBox.getChildren().clear();
        int allCount = cachedFriends.size();
        int onlineCount = (int) cachedFriends.stream().filter(UserDTO::online).count();

        friendsCategoryBox.getChildren().addAll(
                createFriendsCategoryItem("all", "👥 Tất cả bạn bè", allCount),
                createFriendsCategoryItem("online", "🟢 Đang trực tuyến", onlineCount),
                createFriendsCategoryItem("pending", "📩 Lời mời kết bạn", cachedPendingCount),
                createFriendsCategoryItem("add", "➕ Thêm bạn / Tìm kiếm", 0)
        );
    }

    private HBox createFriendsCategoryItem(String catId, String title, int count) {
        HBox item = new HBox(10);
        item.setAlignment(Pos.CENTER_LEFT);
        item.getStyleClass().add("conversation-item");
        if (catId.equals(currentFriendsCat)) {
            item.getStyleClass().add("conversation-item-selected");
        }

        Label lbl = new Label(title);
        lbl.getStyleClass().add("conversation-item-title");
        HBox.setHgrow(lbl, Priority.ALWAYS);
        item.getChildren().add(lbl);

        if (count > 0) {
            Label cnt = new Label(String.valueOf(count));
            cnt.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted; -fx-background-color: #262932; -fx-padding: 2 6; -fx-background-radius: 10px;");
            item.getChildren().add(cnt);
        }

        item.setOnMouseClicked(e -> {
            this.currentFriendsCat = catId;
            buildFriendsSidebarList();
            if (friendsManagementView != null) {
                friendsManagementView.switchTab(catId);
            }
        });
        return item;
    }

    /* ==========================================================================
       CỘT 3: MAIN VIEW (Flexible)
       ========================================================================== */
    private void buildMainView() {
        emptyWelcomeView = new EmptyChatWelcomeView(() -> switchMode(false));
        chatConversationView = new ChatConversationView(
                primaryStage, api, currentUser,
                this::handleReportSpam,
                this::toggleRightDrawer,
                this::toggleSidebar);
        chatConversationView.setOnTriggerGlobalSearch(this::openGlobalSearchDialog);
        chatConversationView.setOnDirectMessagesChanged(partnerId -> refreshDmSummaryList());
        mainViewPane.setCenter(emptyWelcomeView);
    }

    private void showEmptyWelcome() {
        this.currentKey = null;
        mainViewPane.setCenter(emptyWelcomeView);
        rightDrawer.setVisible(false);
        rightDrawer.setManaged(false);
    }

    private void handleReportSpam() {
        if (currentKey == null || currentKey.group()) {
            return;
        }
        DirectConversationSummaryDTO summary = dmMap.get(currentKey.id());
        UserDTO partner = summary != null ? summary.partner() : null;
        if (partner == null) {
            return;
        }
        String displayName = partner.fullName() != null && !partner.fullName().isBlank()
                ? partner.fullName() : "@" + partner.username();
        new SpamReportDialog(
                primaryStage,
                partner.id(),
                displayName,
                "@" + partner.username(),
                api,
                report -> {
                }).show();
    }

    private void openDirectConversation(UserDTO partner, Long jumpToMsgId) {
        if (partner == null) return;
        this.currentKey = ConversationKey.direct(partner.id());
        DirectConversationSummaryDTO existing = dmMap.get(partner.id());
        if (existing != null && existing.unreadCount() > 0) {
            dmMap.put(partner.id(), new DirectConversationSummaryDTO(
                    existing.partner(), existing.lastMessage(), 0));
        } else if (existing == null) {
            dmMap.put(partner.id(), new DirectConversationSummaryDTO(partner, null, 0));
        }

        if (mainViewPane.getCenter() != chatConversationView) {
            mainViewPane.setCenter(chatConversationView);
        }
        chatConversationView.loadDirectConversation(partner, jumpToMsgId);
        rightDrawer.setVisible(isDrawerOpen);
        rightDrawer.setManaged(isDrawerOpen);
        directUserDrawer.setUser(partner);
        rightDrawer.getChildren().setAll(directUserDrawer);
        buildConversationList();
    }

    private void openGroupConversation(GroupDTO group, Long jumpToMsgId) {
        if (group == null) return;
        this.currentKey = ConversationKey.group(group.id());
        groupUnread.put(group.id(), 0);

        if (mainViewPane.getCenter() != chatConversationView) {
            mainViewPane.setCenter(chatConversationView);
        }
        chatConversationView.loadGroupConversation(group, jumpToMsgId);
        rightDrawer.setVisible(isDrawerOpen);
        rightDrawer.setManaged(isDrawerOpen);
        rightDrawer.getChildren().setAll(groupManagementDrawer);
        loadGroupDetailIntoDrawer(group.id());
        buildConversationList();
    }

    private void navigateToConversationKey(ConversationKey key, Long jumpToMsgId) {
        if (key == null) return;
        if (key.group()) {
            GroupDTO g = groupMap.get(key.id());
            if (g != null) {
                openGroupConversation(g, jumpToMsgId);
            } else {
                api.getGroupDetail(key.id()).thenAccept(detail -> Platform.runLater(() -> {
                    groupMap.put(detail.group().id(), detail.group());
                    openGroupConversation(detail.group(), jumpToMsgId);
                }));
            }
        } else {
            DirectConversationSummaryDTO dm = dmMap.get(key.id());
            UserDTO partner = dm != null ? dm.partner() : cachedFriends.stream()
                    .filter(f -> f.id() == key.id()).findFirst().orElse(null);
            if (partner != null) {
                openDirectConversation(partner, jumpToMsgId);
            }
        }
    }

    private void reloadActiveConversation() {
        navigateToConversationKey(currentKey, null);
    }

    private void loadGroupDetailIntoDrawer(long groupId) {
        api.getGroupDetail(groupId).thenAccept(detail -> Platform.runLater(() -> {
            groupMap.put(detail.group().id(), detail.group());
            if (currentKey != null && currentKey.group() && currentKey.id() == groupId) {
                groupManagementDrawer.setGroupDetail(detail.group(), detail.members(), currentUser.id());
                chatConversationView.updateGroupHeader(detail.group());
            }
        }));
    }

    /* ==========================================================================
       CỘT 4: RIGHT DRAWER (280px)
       ========================================================================== */
    private void buildRightDrawer() {
        rightDrawer.setPrefWidth(280);
        rightDrawer.setMinWidth(280);
        rightDrawer.setMaxWidth(280);
        rightDrawer.getStyleClass().add("right-drawer");

        groupManagementDrawer = new GroupManagementDrawer(
                primaryStage,
                this::toggleRightDrawer,
                newName -> {
                    if (currentKey == null || !currentKey.group()) return;
                    long gid = currentKey.id();
                    api.renameGroup(gid, newName).whenComplete((updated, ex) -> Platform.runLater(() -> {
                        if (ex != null) {
                            showErrorAlert(ex);
                            return;
                        }
                        groupMap.put(gid, updated);
                        chatConversationView.updateGroupHeader(updated);
                        buildConversationList();
                    }));
                },
                () -> {
                    if (currentKey == null || !currentKey.group()) return;
                    long gid = currentKey.id();
                    MemberAddDialog.show(primaryStage, gid, api, added -> loadGroupDetailIntoDrawer(gid));
                },
                targetUserId -> {
                    if (currentKey == null || !currentKey.group()) return;
                    long gid = currentKey.id();
                    api.assignGroupAdmin(gid, targetUserId).whenComplete((member, ex) -> Platform.runLater(() -> {
                        if (ex != null) {
                            showErrorAlert(ex);
                            return;
                        }
                        loadGroupDetailIntoDrawer(gid);
                    }));
                },
                targetUserId -> {
                    if (currentKey == null || !currentKey.group()) return;
                    long gid = currentKey.id();
                    api.removeGroupMember(gid, targetUserId).whenComplete((v, ex) -> Platform.runLater(() -> {
                        if (ex != null) {
                            showErrorAlert(ex);
                            return;
                        }
                        loadGroupDetailIntoDrawer(gid);
                    }));
                },
                () -> {
                    if (currentKey == null || !currentKey.group()) return;
                    long gid = currentKey.id();
                    api.leaveGroup(gid).whenComplete((res, ex) -> Platform.runLater(() -> {
                        if (ex != null) {
                            showErrorAlert(ex);
                            return;
                        }
                        groupMap.remove(gid);
                        showEmptyWelcome();
                        buildConversationList();
                    }));
                }
        );

        directUserDrawer = new UserDirectDrawer(
                primaryStage,
                this::toggleRightDrawer,
                this::handleReportSpam,
                () -> {
                    if (currentKey == null || currentKey.group()) return;
                    long partnerId = currentKey.id();
                    api.clearDmHistory(partnerId).whenComplete((cutoff, ex) -> Platform.runLater(() -> {
                        if (ex != null) {
                            showErrorAlert(ex);
                            return;
                        }
                        chatConversationView.clearHistory();
                        refreshDmSummaryList();
                    }));
                },
                () -> {
                    if (currentKey == null || currentKey.group()) return;
                    long partnerId = currentKey.id();
                    api.blockUser(partnerId).whenComplete((blockedId, ex) -> Platform.runLater(() -> {
                        if (ex != null) {
                            showErrorAlert(ex);
                            return;
                        }
                        dmMap.remove(partnerId);
                        cachedFriends.removeIf(f -> f.id() == partnerId);
                        showEmptyWelcome();
                        buildConversationList();
                    }));
                }
        );
    }

    /* ==========================================================================
       XỬ LÝ PUSH REALTIME
       ========================================================================== */
    private void handleIncomingDm(DirectMessageDTO msg) {
        if (msg == null) return;
        long partnerId = msg.senderId() == currentUser.id() ? msg.receiverId() : msg.senderId();
        boolean isActive = isChatMode && currentKey != null && !currentKey.group() && currentKey.id() == partnerId;
        if (isActive) {
            chatConversationView.appendIncomingDm(msg);
        }
        refreshDmSummaryList();
    }

    private void refreshDmSummaryList() {
        api.listDmConversations().thenAccept(list -> Platform.runLater(() -> {
            dmMap.clear();
            for (DirectConversationSummaryDTO s : list) {
                if (isChatMode && currentKey != null && !currentKey.group()
                        && currentKey.id() == s.partner().id()) {
                    dmMap.put(s.partner().id(), new DirectConversationSummaryDTO(
                            s.partner(), s.lastMessage(), 0));
                } else {
                    dmMap.put(s.partner().id(), s);
                }
            }
            if (isChatMode && txtSearch.getText().trim().isEmpty()) {
                buildConversationList();
            }
        }));
    }

    private void handleIncomingGroupMessage(GroupMessageDTO msg) {
        if (msg == null) return;
        long gid = msg.groupId();
        String sender = msg.senderFullName() != null && !msg.senderFullName().isBlank()
                ? msg.senderFullName() : "@" + msg.senderUsername();
        groupLastSnippet.put(gid, sender + ": " + msg.content());
        groupLastTime.put(gid, msg.createdAtIso());

        boolean isActive = isChatMode && currentKey != null && currentKey.group() && currentKey.id() == gid;
        if (isActive) {
            chatConversationView.appendIncomingGroupMessage(msg);
            groupUnread.put(gid, 0);
        } else if (msg.senderId() != currentUser.id()) {
            groupUnread.merge(gid, 1, Integer::sum);
        }
        if (isChatMode && txtSearch.getText().trim().isEmpty()) {
            buildConversationList();
        }
    }

    private void handleFriendStatusPush(FriendStatusPushDTO status) {
        if (status == null) return;
        DirectConversationSummaryDTO dm = dmMap.get(status.userId());
        if (dm != null) {
            UserDTO p = dm.partner();
            UserDTO updatedPartner = new UserDTO(
                    p.id(), p.username(), p.fullName(), p.address(), p.dobIso(),
                    p.gender(), p.email(), p.status(), p.role(),
                    status.online(),
                    status.lastSeenAtIso() != null ? status.lastSeenAtIso() : p.lastSeenAtIso(),
                    p.createdAtIso());
            dmMap.put(status.userId(), new DirectConversationSummaryDTO(
                    updatedPartner, dm.lastMessage(), dm.unreadCount()));
            if (currentKey != null && !currentKey.group() && currentKey.id() == status.userId()) {
                chatConversationView.updatePartnerStatus(status);
                directUserDrawer.setUser(updatedPartner);
            }
        }
        if (friendsManagementView != null) {
            friendsManagementView.applyFriendStatus(status);
        }
        if (isChatMode && txtSearch.getText().trim().isEmpty()) {
            buildConversationList();
        }
    }

    private void handleGroupUpdatedPush(GroupUpdatedPushDTO update) {
        if (update == null || update.group() == null) return;
        long gid = update.group().id();
        if ("MEMBER_REMOVED".equals(update.eventType())
                && update.affectedUserId() != null
                && update.affectedUserId() == currentUser.id()) {
            groupMap.remove(gid);
            if (currentKey != null && currentKey.group() && currentKey.id() == gid) {
                showEmptyWelcome();
                JavaFXTheme.showInfoAlert(primaryStage, "Thông báo nhóm", null,
                        "Bạn đã bị xóa khỏi nhóm \"" + update.group().groupName() + "\".");
            }
            if (isChatMode) {
                buildConversationList();
            }
            return;
        }

        groupMap.put(gid, update.group());
        if (currentKey != null && currentKey.group() && currentKey.id() == gid) {
            loadGroupDetailIntoDrawer(gid);
        }
        if (isChatMode && txtSearch.getText().trim().isEmpty()) {
            buildConversationList();
        }
    }

    private void showErrorAlert(Throwable ex) {
        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
        JavaFXTheme.showInfoAlert(primaryStage, "Thông báo", null, cause.getMessage());
    }

    public void toggleSidebar() {
        isSidebarOpen = !isSidebarOpen;
        if (isSidebarOpen) {
            JavaFXTheme.animateLeftDrawerOpen(subSidebar, 300);
        } else {
            JavaFXTheme.animateLeftDrawerClose(subSidebar, 300, () -> {
                subSidebar.setVisible(false);
                subSidebar.setManaged(false);
            });
        }
    }

    private void toggleRightDrawer() {
        isDrawerOpen = !isDrawerOpen;
        if (isDrawerOpen) {
            JavaFXTheme.animateDrawerOpen(rightDrawer, 280);
        } else {
            JavaFXTheme.animateDrawerClose(rightDrawer, 280, null);
        }
    }
}
