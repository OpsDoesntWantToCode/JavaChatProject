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
    private final Button btnNavChat = new Button();
    private final Button btnNavFriends = new Button();
    private final Button btnNavSettings = new Button();
    private final Button btnNavTheme = new Button();
    private final Button btnNavLogout = new Button();
    private boolean isChatMode = true;

    // Cột 2: Sub-Sidebar + Khay bạn đang Online (hỗ trợ kéo chỉnh độ rộng 220..420px)
    private static final double DEFAULT_SIDEBAR_WIDTH = 288.0;
    private static final double MIN_SIDEBAR_WIDTH = 220.0;
    private static final double MAX_SIDEBAR_WIDTH = 420.0;
    private static final double DEFAULT_DRAWER_WIDTH = 280.0;
    private static final double MIN_DRAWER_WIDTH = 240.0;
    private static final double MAX_DRAWER_WIDTH = 400.0;
    private static final double MIN_MAIN_WIDTH = 380.0;
    private static final java.util.prefs.Preferences LAYOUT_PREFS =
            java.util.prefs.Preferences.userRoot().node("com.chatapp.user.ui");

    private final HBox workspaceRow = new HBox(0);
    private javafx.scene.layout.StackPane leftResizeHandle;
    private javafx.scene.layout.StackPane rightResizeHandle;

    private final VBox subSidebar = new VBox(10);
    private final Label lblSidebarTitle = new Label("Đoạn chat");
    private final TextField txtSearch = new TextField();
    private final Button btnClearSearch = new Button();
    private final Button btnNewGroup = new Button();
    private final VBox onlineTraySection = new VBox(6);
    private final HBox onlineTrayBox = new HBox(10);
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

        getStyleClass().add("island-shell");
        setPadding(new Insets(0));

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

        Region navGap = new Region();
        navGap.setPrefWidth(8);
        navGap.setMinWidth(8);
        navGap.setMaxWidth(8);

        leftResizeHandle = createColumnResizeHandle(true);
        rightResizeHandle = createColumnResizeHandle(false);
        leftResizeHandle.visibleProperty().bind(subSidebar.visibleProperty());
        leftResizeHandle.managedProperty().bind(subSidebar.managedProperty());
        rightResizeHandle.visibleProperty().bind(rightDrawer.visibleProperty());
        rightResizeHandle.managedProperty().bind(rightDrawer.managedProperty());

        HBox.setHgrow(mainViewPane, Priority.ALWAYS);
        mainViewPane.setMinWidth(MIN_MAIN_WIDTH);

        workspaceRow.setPadding(new Insets(8));
        workspaceRow.getChildren().addAll(
                navRail, navGap, subSidebar, leftResizeHandle, mainViewPane, rightResizeHandle, rightDrawer);
        setCenter(workspaceRow);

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
                    } else if (e.isControlDown() && e.getCode() == KeyCode.BACK_SLASH) {
                        toggleSidebar();
                    } else if (e.isControlDown() && e.getCode() == KeyCode.F) {
                        txtSearch.requestFocus();
                        txtSearch.selectAll();
                    }
                });
            }
        });
    }

    private javafx.scene.layout.StackPane createColumnResizeHandle(boolean leftColumn) {
        javafx.scene.layout.StackPane handle = new javafx.scene.layout.StackPane();
        handle.setPrefWidth(8);
        handle.setMinWidth(8);
        handle.setMaxWidth(8);
        handle.getStyleClass().add("column-resize-handle");
        javafx.scene.shape.Rectangle pill = new javafx.scene.shape.Rectangle(3, 36);
        pill.setArcWidth(3);
        pill.setArcHeight(3);
        pill.getStyleClass().add("column-resize-pill");
        handle.getChildren().add(pill);
        Tooltip.install(handle, new Tooltip("Kéo để chỉnh độ rộng cột • Nhấp đúp để đặt lại mặc định"));

        final double[] dragStart = new double[2];
        Region target = leftColumn ? subSidebar : rightDrawer;

        handle.setOnMousePressed(e -> {
            dragStart[0] = e.getScreenX();
            dragStart[1] = target.getWidth() > 0 ? target.getWidth() : target.getPrefWidth();
            e.consume();
        });
        handle.setOnMouseDragged(e -> {
            double delta = e.getScreenX() - dragStart[0];
            double raw = leftColumn ? (dragStart[1] + delta) : (dragStart[1] - delta);
            double otherWidth = leftColumn
                    ? (rightDrawer.isVisible() ? rightDrawer.getWidth() : 0)
                    : (subSidebar.isVisible() ? subSidebar.getWidth() : 0);
            double availMax = workspaceRow.getWidth() - navRail.getWidth() - 24 - otherWidth - MIN_MAIN_WIDTH;
            double minW = leftColumn ? MIN_SIDEBAR_WIDTH : MIN_DRAWER_WIDTH;
            double maxW = Math.max(minW, Math.min(leftColumn ? MAX_SIDEBAR_WIDTH : MAX_DRAWER_WIDTH, availMax));
            double clamped = Math.max(minW, Math.min(maxW, raw));
            target.setPrefWidth(clamped);
            target.setMinWidth(clamped);
            target.setMaxWidth(clamped);
            e.consume();
        });
        handle.setOnMouseReleased(e -> {
            LAYOUT_PREFS.putDouble(leftColumn ? "layout.sidebarWidth" : "layout.drawerWidth", target.getPrefWidth());
            e.consume();
        });
        handle.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                double def = leftColumn ? DEFAULT_SIDEBAR_WIDTH : DEFAULT_DRAWER_WIDTH;
                target.setPrefWidth(def);
                target.setMinWidth(def);
                target.setMaxWidth(def);
                LAYOUT_PREFS.putDouble(leftColumn ? "layout.sidebarWidth" : "layout.drawerWidth", def);
            }
        });
        return handle;
    }

    private void buildConnectionBanner() {
        connectionBanner.setAlignment(Pos.CENTER);
        connectionBanner.setPadding(new Insets(4, 12, 4, 12));
        connectionBanner.setStyle("-fx-background-color: -accent-soft; -fx-border-color: -status-warning; -fx-border-width: 0 0 1px 0;");
        lblConnectionStatus.setStyle("-fx-text-fill: -text-normal; -fx-font-size: 12px; -fx-font-weight: bold;");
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
            rebuildOnlineTray();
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
        UserUiModel.AvatarTone tone = UserUiModel.avatarTone(displayName);
        navAvatarCircle.setFill(Color.web(tone.bgHex()));
        lblNavInitials.setText(UserUiModel.initials(displayName));
        lblNavInitials.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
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
        navRail.setPrefWidth(58);
        navRail.setMinWidth(58);
        navRail.setMaxWidth(58);
        navRail.setAlignment(Pos.TOP_CENTER);
        navRail.setPadding(new Insets(14, 0, 14, 0));
        navRail.getStyleClass().addAll("nav-rail", "island-panel");

        navAvatarBox.setPrefSize(42, 42);
        navAvatarBox.getStyleClass().add("nav-avatar-btn");
        lblNavInitials.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #FFFFFF;");

        Circle onlineDot = new Circle(4.5, Color.web("#2FA86E"));
        onlineDot.setStyle("-fx-stroke: -bg-card; -fx-stroke-width: 2;");
        StackPane.setAlignment(onlineDot, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(onlineDot, new Insets(0, 2, 2, 0));

        navAvatarBox.getChildren().addAll(navAvatarCircle, lblNavInitials, onlineDot);
        navAvatarBox.setOnMouseClicked(e -> openSettingsDialog());
        applyCurrentUser(currentUser);

        btnNavChat.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 20, JavaFXTheme.IconTone.ACCENT));
        btnNavChat.getStyleClass().addAll("nav-item-btn", "nav-item-btn-active");
        btnNavFriends.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USERS, 20, JavaFXTheme.IconTone.DEFAULT));
        btnNavFriends.getStyleClass().add("nav-item-btn");
        btnNavTheme.getStyleClass().add("nav-item-btn");
        btnNavSettings.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SETTINGS, 20, JavaFXTheme.IconTone.DEFAULT));
        btnNavSettings.getStyleClass().add("nav-item-btn");
        btnNavLogout.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_LOGOUT, 20, JavaFXTheme.IconTone.DANGER));
        btnNavLogout.getStyleClass().addAll("nav-item-btn", "nav-item-btn-danger");

        JavaFXTheme.applyIconButton(btnNavChat);
        JavaFXTheme.applyIconButton(btnNavFriends);
        JavaFXTheme.applyIconButton(btnNavTheme);
        JavaFXTheme.applyIconButton(btnNavSettings);
        JavaFXTheme.applyIconButton(btnNavLogout);

        updateThemeButtonIcon();
        Tooltip.install(btnNavChat, new Tooltip("Đoạn chat & Nhóm"));
        Tooltip.install(btnNavFriends, new Tooltip("Danh bạ & Bạn bè"));
        Tooltip.install(btnNavTheme, new Tooltip("Chuyển chế độ Sáng / Tối"));
        Tooltip.install(btnNavSettings, new Tooltip("Cài đặt hệ thống"));
        Tooltip.install(btnNavLogout, new Tooltip("Đăng xuất tài khoản"));

        btnNavChat.setOnAction(e -> switchMode(true));
        btnNavFriends.setOnAction(e -> switchMode(false));
        btnNavTheme.setOnAction(e -> {
            if (getScene() != null) {
                JavaFXTheme.toggleDarkMode(getScene());
                updateThemeButtonIcon();
                if (chatConversationView != null) {
                    chatConversationView.refreshTheme();
                }
            }
        });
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
                btnNavTheme,
                btnNavSettings,
                btnNavLogout
        );
    }

    private void updateThemeButtonIcon() {
        boolean dark = JavaFXTheme.isDarkMode();
        btnNavTheme.setText("");
        btnNavTheme.setGraphic(JavaFXTheme.createVectorIcon(
                dark ? JavaFXTheme.SVG_SUN : JavaFXTheme.SVG_MOON,
                20,
                dark ? JavaFXTheme.IconTone.WARNING : JavaFXTheme.IconTone.ACCENT));
    }

    private void switchMode(boolean chatMode) {
        this.isChatMode = chatMode;
        txtSearch.clear();

        if (chatMode) {
            if (!btnNavChat.getStyleClass().contains("nav-item-btn-active")) {
                btnNavChat.getStyleClass().add("nav-item-btn-active");
            }
            btnNavFriends.getStyleClass().remove("nav-item-btn-active");
            btnNavChat.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 20, JavaFXTheme.IconTone.ACCENT));
            btnNavFriends.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USERS, 20, JavaFXTheme.IconTone.DEFAULT));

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
            btnNavChat.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 20, JavaFXTheme.IconTone.DEFAULT));
            btnNavFriends.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USERS, 20, JavaFXTheme.IconTone.ACCENT));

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
                friendsManagementView.setEmbeddedTabsVisible(false);
            } else {
                friendsManagementView.refreshAll();
            }
            friendsManagementView.switchTab(currentFriendsCat);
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
            rebuildOnlineTray();
            if (!isChatMode) {
                buildFriendsSidebarList();
            }
        }));
    }

    private void openSettingsDialog() {
        UserSettingsDialog dialog = new UserSettingsDialog(primaryStage, api, currentUser, this::applyCurrentUser);
        dialog.showAndWait();
        updateThemeButtonIcon();
        if (chatConversationView != null) {
            chatConversationView.refreshTheme();
        }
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
        double savedSbW = Math.max(MIN_SIDEBAR_WIDTH, Math.min(MAX_SIDEBAR_WIDTH,
                LAYOUT_PREFS.getDouble("layout.sidebarWidth", DEFAULT_SIDEBAR_WIDTH)));
        subSidebar.setPrefWidth(savedSbW);
        subSidebar.setMinWidth(savedSbW);
        subSidebar.setMaxWidth(savedSbW);
        subSidebar.setPadding(new Insets(14, 12, 14, 12));
        subSidebar.getStyleClass().addAll("sub-sidebar", "island-panel");

        HBox topBox = new HBox(8);
        topBox.setAlignment(Pos.CENTER_LEFT);
        lblSidebarTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        btnNewGroup.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_PLUS, 17, JavaFXTheme.IconTone.DEFAULT));
        btnNewGroup.getStyleClass().add("btn-icon-subtle");
        btnNewGroup.setPrefSize(30, 30);
        btnNewGroup.setMinSize(30, 30);
        btnNewGroup.setMaxSize(30, 30);
        Tooltip.install(btnNewGroup, new Tooltip("Tạo nhóm trò chuyện mới"));
        JavaFXTheme.applyIconButton(btnNewGroup);
        btnNewGroup.setOnAction(e -> openCreateGroupDialog(null));

        Button btnCollapseSidebar = new Button();
        btnCollapseSidebar.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHEVRON_LEFT, 17, JavaFXTheme.IconTone.DEFAULT));
        btnCollapseSidebar.getStyleClass().add("btn-icon-subtle");
        btnCollapseSidebar.setPrefSize(30, 30);
        btnCollapseSidebar.setMinSize(30, 30);
        btnCollapseSidebar.setMaxSize(30, 30);
        Tooltip.install(btnCollapseSidebar, new Tooltip("Thu gọn danh sách đoạn chat (Ctrl+\\)"));
        JavaFXTheme.applyIconButton(btnCollapseSidebar);
        btnCollapseSidebar.setOnAction(e -> toggleSidebar());

        topBox.getChildren().addAll(lblSidebarTitle, sp, btnNewGroup, btnCollapseSidebar);

        HBox searchContainer = new HBox(8);
        searchContainer.setAlignment(Pos.CENTER_LEFT);
        searchContainer.setMinHeight(34);
        searchContainer.setPrefHeight(34);
        searchContainer.setMaxHeight(34);
        searchContainer.setStyle("-fx-background-color: -bg-input; -fx-border-color: -border-subtle; -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 2px 10px;");

        javafx.scene.Node lblSearchIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SEARCH, 15, JavaFXTheme.IconTone.DEFAULT);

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

        btnClearSearch.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 13, JavaFXTheme.IconTone.DEFAULT));
        btnClearSearch.getStyleClass().add("btn-icon-subtle");
        btnClearSearch.setStyle("-fx-padding: 2;");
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

        // Khay "Đang hoạt động" (Online Friends Tray) kiểu Locket / IG Notes
        Label lblOnlineTray = new Label("Đang hoạt động");
        lblOnlineTray.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");
        onlineTrayBox.setAlignment(Pos.CENTER_LEFT);
        ScrollPane trayScroll = new ScrollPane(onlineTrayBox);
        trayScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        trayScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        trayScroll.setFitToHeight(true);
        trayScroll.setPrefHeight(66);
        trayScroll.setMinHeight(66);
        trayScroll.getStyleClass().add("transparent-scroll");
        onlineTraySection.getChildren().addAll(lblOnlineTray, trayScroll);
        onlineTraySection.setVisible(false);
        onlineTraySection.setManaged(false);

        conversationScrollPane.setFitToWidth(true);
        conversationScrollPane.getStyleClass().add("transparent-scroll");
        VBox.setVgrow(conversationScrollPane, Priority.ALWAYS);

        buildConversationList();
        conversationScrollPane.setContent(conversationListBox);

        subSidebar.getChildren().addAll(topBox, searchContainer, onlineTraySection, pillFilterBar, conversationScrollPane);
    }

    private void rebuildOnlineTray() {
        onlineTrayBox.getChildren().clear();
        List<UserDTO> onlineFriends = cachedFriends.stream().filter(UserDTO::online).toList();
        boolean show = isChatMode && !onlineFriends.isEmpty();
        onlineTraySection.setVisible(show);
        onlineTraySection.setManaged(show);
        if (!show) return;

        for (UserDTO f : onlineFriends) {
            String displayName = f.fullName() != null && !f.fullName().isBlank() ? f.fullName() : f.username();
            UserUiModel.AvatarTone tone = UserUiModel.avatarTone(displayName);

            VBox item = new VBox(3);
            item.setAlignment(Pos.CENTER);
            item.getStyleClass().add("online-tray-item");
            item.setPrefWidth(54);

            StackPane avt = new StackPane();
            avt.setPrefSize(40, 40);
            avt.setMinSize(40, 40);
            avt.setMaxSize(40, 40);
            Circle c = new Circle(19, Color.web(tone.bgHex()));
            c.setStroke(Color.web("#3B5BDB"));
            c.setStrokeWidth(1.5);
            Label lblInit = new Label(UserUiModel.initials(displayName));
            lblInit.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
            Circle dot = new Circle(4.5, Color.web("#2FA86E"));
            dot.setStroke(Color.WHITE);
            dot.setStrokeWidth(1.5);
            StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
            avt.getChildren().addAll(c, lblInit, dot);

            String firstWord = displayName.trim().contains(" ")
                    ? displayName.trim().substring(displayName.trim().lastIndexOf(' ') + 1)
                    : displayName.trim();
            Label lblShortName = new Label(firstWord);
            lblShortName.setStyle("-fx-font-size: 10.5px; -fx-text-fill: -text-normal;");
            lblShortName.setMaxWidth(50);

            item.getChildren().addAll(avt, lblShortName);
            item.setOnMouseClicked(e -> openDirectConversation(f, null));
            onlineTrayBox.getChildren().add(item);
        }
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
        pill.getStyleClass().add("pill-filter-btn");
        pill.setOnAction(e -> {
            this.currentChatFilter = filterType;
            updateChatPillStyles();
            buildConversationList();
        });
        JavaFXTheme.applyTactileButton(pill);
    }

    private void updateChatPillStyles() {
        pillAll.getStyleClass().remove("pill-filter-btn-active");
        pillUnread.getStyleClass().remove("pill-filter-btn-active");
        pillGroups.getStyleClass().remove("pill-filter-btn-active");
        if ("all".equals(currentChatFilter)) pillAll.getStyleClass().add("pill-filter-btn-active");
        if ("unread".equals(currentChatFilter)) pillUnread.getStyleClass().add("pill-filter-btn-active");
        if ("groups".equals(currentChatFilter)) pillGroups.getStyleClass().add("pill-filter-btn-active");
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

        Button btnSearchGlobal = new Button("Tìm tin nhắn chứa \"" + (query.length() > 18 ? query.substring(0, 15) + "..." : query) + "\"...");
        btnSearchGlobal.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_GLOBE, 15, JavaFXTheme.IconTone.ACCENT));
        btnSearchGlobal.setGraphicTextGap(6);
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
        UserUiModel.AvatarTone tone = UserUiModel.avatarTone(conv.title());
        Circle c = new Circle(21, Color.web(tone.bgHex()));
        Label lblI = new Label(conv.initials());
        lblI.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        lblI.setAlignment(Pos.CENTER);
        StackPane.setAlignment(c, Pos.CENTER);
        StackPane.setAlignment(lblI, Pos.CENTER);
        avtBox.getChildren().addAll(c, lblI);

        if (!conv.key().group() && conv.online()) {
            Circle dot = new Circle(4.5, Color.web("#2FA86E"));
            dot.setStyle("-fx-stroke: -bg-card; -fx-stroke-width: 2;");
            StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
            avtBox.getChildren().add(dot);
        }

        VBox meta = new VBox(2);
        HBox titleRow = new HBox(6);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Label lblT = new Label(conv.title());
        lblT.getStyleClass().add("conversation-item-title");

        if (conv.encrypted()) {
            javafx.scene.Node lblLock = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_LOCK, 12, JavaFXTheme.IconTone.MUTED);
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
        rightBox.setMinWidth(Region.USE_PREF_SIZE);

        Label lblTime = new Label(UserUiModel.formatTimeShort(conv.lastTimeIso()));
        lblTime.setMinWidth(Region.USE_PREF_SIZE);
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
                createFriendsCategoryItem("all", JavaFXTheme.SVG_USERS, "Tất cả bạn bè", allCount),
                createFriendsCategoryItem("online", JavaFXTheme.SVG_USER, "Đang trực tuyến", onlineCount),
                createFriendsCategoryItem("pending", JavaFXTheme.SVG_MAIL, "Lời mời kết bạn", cachedPendingCount),
                createFriendsCategoryItem("add", JavaFXTheme.SVG_USER_PLUS, "Thêm bạn / Tìm kiếm", 0)
        );
    }

    private HBox createFriendsCategoryItem(String catId, String iconSvg, String title, int count) {
        HBox item = new HBox(10);
        item.setAlignment(Pos.CENTER_LEFT);
        item.getStyleClass().add("conversation-item");
        boolean active = catId.equals(currentFriendsCat);
        if (active) {
            item.getStyleClass().add("conversation-item-selected");
        }

        javafx.scene.Node ic = JavaFXTheme.createVectorIcon(
                iconSvg, 16, active ? JavaFXTheme.IconTone.ACCENT : JavaFXTheme.IconTone.DEFAULT);
        Label lbl = new Label(title);
        lbl.getStyleClass().add("conversation-item-title");
        HBox.setHgrow(lbl, Priority.ALWAYS);
        item.getChildren().addAll(ic, lbl);

        if (count > 0) {
            Label cnt = new Label(String.valueOf(count));
            cnt.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted; -fx-background-color: -bg-subtle; -fx-padding: 2 7; -fx-background-radius: 10px;");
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
        mainViewPane.getStyleClass().add("island-panel");
        emptyWelcomeView = new EmptyChatWelcomeView(() -> switchMode(false));
        chatConversationView = new ChatConversationView(
                primaryStage, api, currentUser,
                this::handleReportSpam,
                this::toggleRightDrawer,
                this::toggleSidebar);
        chatConversationView.setOnTriggerGlobalSearch(this::openGlobalSearchDialog);
        chatConversationView.setOnDirectMessagesChanged(partnerId -> refreshDmSummaryList());
        chatConversationView.setOnSharedMediaChanged(items -> {
            if (directUserDrawer != null) {
                directUserDrawer.setSharedMedia(items);
            }
            if (groupManagementDrawer != null) {
                groupManagementDrawer.setSharedMedia(items);
            }
        });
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
        double savedDrW = Math.max(MIN_DRAWER_WIDTH, Math.min(MAX_DRAWER_WIDTH,
                LAYOUT_PREFS.getDouble("layout.drawerWidth", DEFAULT_DRAWER_WIDTH)));
        rightDrawer.setPrefWidth(savedDrW);
        rightDrawer.setMinWidth(savedDrW);
        rightDrawer.setMaxWidth(savedDrW);
        rightDrawer.setStyle("-fx-background-color: transparent; -fx-border-width: 0;");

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
        VBox.setVgrow(groupManagementDrawer, Priority.ALWAYS);
        VBox.setVgrow(directUserDrawer, Priority.ALWAYS);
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
        if (chatConversationView != null) {
            chatConversationView.setSidebarActive(isSidebarOpen);
        }
        double targetW = Math.max(MIN_SIDEBAR_WIDTH, Math.min(MAX_SIDEBAR_WIDTH,
                LAYOUT_PREFS.getDouble("layout.sidebarWidth", DEFAULT_SIDEBAR_WIDTH)));
        if (isSidebarOpen) {
            JavaFXTheme.animateLeftDrawerOpen(subSidebar, targetW);
        } else {
            JavaFXTheme.animateLeftDrawerClose(subSidebar, targetW, () -> {
                subSidebar.setVisible(false);
                subSidebar.setManaged(false);
            });
        }
    }

    void previewDirectWorkspace(
            List<DirectConversationSummaryDTO> dms,
            List<GroupDTO> groups,
            List<UserDTO> friends,
            UserDTO activePartner,
            List<ChatConversationView.MessageItem> messages,
            List<ChatConversationView.SharedMediaItem> sharedMedia) {
        dmMap.clear();
        if (dms != null) {
            for (DirectConversationSummaryDTO s : dms) {
                dmMap.put(s.partner().id(), s);
            }
        }
        groupMap.clear();
        if (groups != null) {
            for (GroupDTO g : groups) {
                groupMap.put(g.id(), g);
            }
        }
        cachedFriends.clear();
        if (friends != null) {
            cachedFriends.addAll(friends);
        }
        rebuildOnlineTray();
        buildConversationList();
        if (activePartner != null) {
            this.currentKey = ConversationKey.direct(activePartner.id());
            if (mainViewPane.getCenter() != chatConversationView) {
                mainViewPane.setCenter(chatConversationView);
            }
            String displayName = activePartner.fullName() != null && !activePartner.fullName().isBlank()
                    ? activePartner.fullName() : "@" + activePartner.username();
            chatConversationView.setPreviewHeader(
                    displayName,
                    activePartner.online() ? "Đang trực tuyến · @" + activePartner.username() : "Ngoại tuyến",
                    UserUiModel.initials(displayName),
                    activePartner.online());
            if (messages != null) {
                chatConversationView.getMessagesList().setAll(messages);
            }
            directUserDrawer.setUser(activePartner);
            if (sharedMedia != null) {
                directUserDrawer.setSharedMedia(sharedMedia);
            }
            rightDrawer.setVisible(true);
            rightDrawer.setManaged(true);
            rightDrawer.getChildren().setAll(directUserDrawer);
            buildConversationList();
        }
    }

    private void toggleRightDrawer() {
        isDrawerOpen = !isDrawerOpen;
        if (chatConversationView != null) {
            chatConversationView.setDrawerActive(isDrawerOpen);
        }
        double targetW = Math.max(MIN_DRAWER_WIDTH, Math.min(MAX_DRAWER_WIDTH,
                LAYOUT_PREFS.getDouble("layout.drawerWidth", DEFAULT_DRAWER_WIDTH)));
        if (isDrawerOpen) {
            JavaFXTheme.animateDrawerOpen(rightDrawer, targetW);
        } else {
            JavaFXTheme.animateDrawerClose(rightDrawer, targetW, null);
        }
    }
}
