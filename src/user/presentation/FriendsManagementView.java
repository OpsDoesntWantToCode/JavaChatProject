package user.presentation;

import user.network.UserServiceClient;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import javafx.util.Duration;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendStatusPushDTO;
import shared.dto.UserDTO;

/**
 * Trung tâm Quản lý Bạn bè & Danh bạ (Task U4, U5, U6, U7 — FriendsManagementView)
 * Kết nối trực tiếp TCP Socket Server qua {@link UserServiceClient}.
 */
public class FriendsManagementView extends BorderPane {

    private final Stage ownerStage;
    private final UserServiceClient api;
    private final Consumer<UserDTO> onOpenChatWithUser;
    private final Consumer<UserDTO> onCreateGroupWithUser;
    private final Runnable onDataChanged;
    private Consumer<Long> onUserBlocked;

    private final Button btnTabOnline = new Button("Đang Online (0)");
    private final Button btnTabAll = new Button("Tất cả bạn bè (0)");
    private final Button btnTabPending = new Button("Lời mời kết bạn (0)");
    private final Button btnTabAdd = new Button("+ Thêm bạn mới");

    private final TextField txtFilter = new TextField();
    private final VBox contentList = new VBox(8);
    private final ScrollPane scrollPane = new ScrollPane();
    private final PauseTransition searchDebounce = new PauseTransition(Duration.millis(300));
    private String currentTab = "online";

    private final List<UserDTO> friendsList = new ArrayList<>();
    private final List<FriendRequestDTO> pendingList = new ArrayList<>();
    private final List<UserDTO> searchResults = new ArrayList<>();
    private final Set<Long> requestedUserIds = new HashSet<>();

    public FriendsManagementView(
            Stage ownerStage,
            UserServiceClient api,
            Consumer<UserDTO> onOpenChatWithUser,
            Consumer<UserDTO> onCreateGroupWithUser,
            Runnable onDataChanged) {
        this.ownerStage = ownerStage;
        this.api = Objects.requireNonNull(api, "api");
        this.onOpenChatWithUser = onOpenChatWithUser;
        this.onCreateGroupWithUser = onCreateGroupWithUser;
        this.onDataChanged = onDataChanged;

        getStyleClass().add("island-panel");
        setPadding(new Insets(20, 24, 20, 24));

        buildTopBar();
        buildCenterArea();

        searchDebounce.setOnFinished(e -> executeRemoteUserSearch());
        switchTab("online");
        refreshAll();
    }

    public void refreshAll() {
        api.listFriends(null).thenAccept(friends -> Platform.runLater(() -> {
            friendsList.clear();
            friendsList.addAll(friends);
            updateTabCounts();
            if (!"add".equals(currentTab)) {
                renderCurrentTab();
            }
            if (onDataChanged != null) {
                onDataChanged.run();
            }
        }));

        api.listFriendRequests(null).thenAccept(requests -> Platform.runLater(() -> {
            pendingList.clear();
            pendingList.addAll(requests);
            updateTabCounts();
            if ("pending".equals(currentTab)) {
                renderCurrentTab();
            }
            if (onDataChanged != null) {
                onDataChanged.run();
            }
        }));
    }

    public void applyFriendStatus(FriendStatusPushDTO status) {
        if (status == null) {
            return;
        }
        boolean changed = false;
        for (int i = 0; i < friendsList.size(); i++) {
            UserDTO u = friendsList.get(i);
            if (u.id() == status.userId()) {
                friendsList.set(i, new UserDTO(
                        u.id(), u.username(), u.fullName(), u.address(), u.dobIso(),
                        u.gender(), u.email(), u.status(), u.role(),
                        status.online(),
                        status.lastSeenAtIso() != null ? status.lastSeenAtIso() : u.lastSeenAtIso(),
                        u.createdAtIso()));
                changed = true;
            }
        }
        if (changed) {
            updateTabCounts();
            if ("online".equals(currentTab) || "all".equals(currentTab)) {
                renderCurrentTab();
            }
        }
    }

    public void onIncomingFriendRequest(FriendRequestDTO req) {
        if (req == null) {
            return;
        }
        boolean exists = pendingList.stream().anyMatch(r -> r.requestId() == req.requestId());
        if (!exists) {
            pendingList.add(0, req);
            updateTabCounts();
            if ("pending".equals(currentTab)) {
                renderCurrentTab();
            }
        }
    }

    public int getAllFriendsCount() {
        return friendsList.size();
    }

    public int getOnlineFriendsCount() {
        return (int) friendsList.stream().filter(UserDTO::online).count();
    }

    public int getPendingRequestsCount() {
        return pendingList.size();
    }

    public void setExternalFilterText(String text) {
        txtFilter.setText(text != null ? text : "");
    }

    void setPreviewData(List<UserDTO> friends, List<FriendRequestDTO> requests) {
        friendsList.clear();
        if (friends != null) {
            friendsList.addAll(friends);
        }
        pendingList.clear();
        if (requests != null) {
            pendingList.addAll(requests);
        }
        updateTabCounts();
        contentList.setOpacity(1.0);
        contentList.setTranslateX(0);
        renderCurrentTab();
    }

    private Label lblHeaderTitle;
    private Label lblHeaderSubtitle;
    private HBox tabBar;

    public void refreshTheme() {
        renderCurrentTab();
    }

    private void updateTabCounts() {
        long onlineCount = friendsList.stream().filter(UserDTO::online).count();
        btnTabOnline.setText("Đang Online (" + onlineCount + ")");
        btnTabAll.setText("Tất cả bạn bè (" + friendsList.size() + ")");
        btnTabPending.setText("Lời mời (" + pendingList.size() + ")");
        updateSectionHeading();
    }

    public void setEmbeddedTabsVisible(boolean visible) {
        if (tabBar != null) {
            tabBar.setVisible(visible);
            tabBar.setManaged(visible);
        }
    }

    private void updateSectionHeading() {
        if (lblHeaderTitle == null) return;
        long onlineCount = friendsList.stream().filter(UserDTO::online).count();
        String title = switch (currentTab) {
            case "online" -> "Đang trực tuyến (" + onlineCount + ")";
            case "all" -> "Tất cả bạn bè (" + friendsList.size() + ")";
            case "pending" -> "Lời mời kết bạn (" + pendingList.size() + ")";
            case "add" -> "Thêm bạn mới & Tìm kiếm";
            default -> "Quản lý Bạn bè & Danh bạ";
        };
        lblHeaderTitle.setText(title);
        if (lblHeaderSubtitle != null) {
            String sub = switch (currentTab) {
                case "online" -> "Bạn bè đang hoạt động ngay lúc này · Nhấp ··· để hủy kết bạn hoặc chặn";
                case "all" -> "Danh sách toàn bộ bạn bè đã kết nối · Nhấp ··· để quản lý";
                case "pending" -> "Chấp nhận hoặc từ chối lời mời kết bạn đang chờ phản hồi";
                case "add" -> "Tìm kiếm người dùng theo họ tên hoặc @username trên toàn hệ thống";
                default -> "";
            };
            lblHeaderSubtitle.setText(sub);
        }
    }

    private void buildTopBar() {
        VBox topBox = new VBox(12);

        VBox headerCol = new VBox(3);
        headerCol.setAlignment(Pos.CENTER_LEFT);

        lblHeaderTitle = new Label("Đang trực tuyến (0)");
        lblHeaderTitle.setStyle("-fx-font-size: 19px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        lblHeaderSubtitle = new Label("Bạn bè đang hoạt động ngay lúc này · Nhấp ··· để hủy kết bạn hoặc chặn");
        lblHeaderSubtitle.setStyle("-fx-font-size: 12.5px; -fx-text-fill: -text-muted;");
        headerCol.getChildren().addAll(lblHeaderTitle, lblHeaderSubtitle);

        tabBar = new HBox(8);
        tabBar.setAlignment(Pos.CENTER_LEFT);
        tabBar.getStyleClass().add("settings-tab-bar");

        setupTabBtn(btnTabOnline, "online");
        setupTabBtn(btnTabAll, "all");
        setupTabBtn(btnTabPending, "pending");
        setupTabBtn(btnTabAdd, "add");
        tabBar.getChildren().addAll(btnTabOnline, btnTabAll, btnTabPending, btnTabAdd);

        HBox searchRow = new HBox(10);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        searchRow.setPadding(new Insets(0, 14, 0, 14));
        searchRow.setPrefHeight(40);
        searchRow.setMinHeight(40);
        searchRow.getStyleClass().add("search-bar-container");

        javafx.scene.Node lblSearchIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SEARCH, 16, JavaFXTheme.IconTone.DEFAULT);
        txtFilter.setPromptText("Lọc bạn bè theo họ tên hoặc @username...");
        txtFilter.getStyleClass().add("search-inner-input");
        txtFilter.setStyle("-fx-font-size: 13px;");
        HBox.setHgrow(txtFilter, Priority.ALWAYS);
        txtFilter.focusedProperty().addListener((obs, ov, focused) -> {
            searchRow.getStyleClass().remove("search-bar-container-focused");
            if (focused) {
                searchRow.getStyleClass().add("search-bar-container-focused");
            }
        });
        txtFilter.textProperty().addListener((obs, oldV, newV) -> {
            if ("add".equals(currentTab)) {
                searchDebounce.playFromStart();
            } else {
                renderCurrentTab();
            }
        });

        searchRow.getChildren().addAll(lblSearchIcon, txtFilter);
        topBox.getChildren().addAll(headerCol, tabBar, searchRow);
        setTop(topBox);
        BorderPane.setMargin(topBox, new Insets(0, 0, 14, 0));
    }

    private void setupTabBtn(Button btn, String tabId) {
        btn.getStyleClass().add("settings-tab-btn");
        btn.setOnAction(e -> switchTab(tabId));
        JavaFXTheme.applyTactileButton(btn);
    }

    private void buildCenterArea() {
        scrollPane.setContent(contentList);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("transparent-scroll");
        setCenter(scrollPane);
    }

    public void switchTab(String tabId) {
        if (!"online".equals(tabId) && !"all".equals(tabId)
                && !"pending".equals(tabId) && !"add".equals(tabId)) {
            return;
        }
        this.currentTab = tabId;

        btnTabOnline.getStyleClass().remove("settings-tab-btn-active");
        btnTabAll.getStyleClass().remove("settings-tab-btn-active");
        btnTabPending.getStyleClass().remove("settings-tab-btn-active");
        btnTabAdd.getStyleClass().remove("settings-tab-btn-active");

        switch (tabId) {
            case "online" -> {
                btnTabOnline.getStyleClass().add("settings-tab-btn-active");
                txtFilter.setPromptText("Lọc bạn bè đang Online theo họ tên hoặc @username...");
            }
            case "all" -> {
                btnTabAll.getStyleClass().add("settings-tab-btn-active");
                txtFilter.setPromptText("Tìm kiếm trong toàn bộ bạn bè...");
            }
            case "pending" -> {
                btnTabPending.getStyleClass().add("settings-tab-btn-active");
                txtFilter.setPromptText("Lọc danh sách lời mời kết bạn...");
            }
            case "add" -> {
                btnTabAdd.getStyleClass().add("settings-tab-btn-active");
                txtFilter.setPromptText("Nhập họ tên hoặc @username để tìm người dùng hệ thống...");
                executeRemoteUserSearch();
            }
        }
        updateSectionHeading();

        renderCurrentTab();
        if (getScene() != null && getScene().getWindow() != null && getScene().getWindow().isShowing()) {
            JavaFXTheme.applyTabContentTransition(contentList, true);
        } else {
            contentList.setOpacity(1.0);
            contentList.setTranslateX(0);
        }
    }

    private void renderCurrentTab() {
        contentList.getChildren().clear();
        String query = txtFilter.getText().trim().toLowerCase(Locale.ROOT);

        switch (currentTab) {
            case "online" -> renderOnlineTab(query);
            case "all" -> renderAllTab(query);
            case "pending" -> renderPendingTab(query);
            case "add" -> renderAddTab(query);
        }
    }

    private void renderOnlineTab(String query) {
        List<UserDTO> filtered = friendsList.stream()
                .filter(UserDTO::online)
                .filter(f -> matchesQuery(f.fullName(), f.username(), query))
                .toList();

        if (filtered.isEmpty()) {
            contentList.getChildren().add(createEmptyState("Hiện không có bạn bè nào đang trực tuyến."));
            return;
        }
        for (UserDTO friend : filtered) {
            contentList.getChildren().add(createFriendRowNode(friend));
        }
    }

    private void renderAllTab(String query) {
        List<UserDTO> filtered = friendsList.stream()
                .filter(f -> matchesQuery(f.fullName(), f.username(), query))
                .toList();

        if (filtered.isEmpty()) {
            contentList.getChildren().add(createEmptyState("Danh sách bạn bè trống hoặc không có kết quả phù hợp."));
            return;
        }
        for (UserDTO friend : filtered) {
            contentList.getChildren().add(createFriendRowNode(friend));
        }
    }

    private Node createFriendRowNode(UserDTO friend) {
        HBox row = new HBox(14);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("friend-card-row");

        String displayName = friend.fullName() != null && !friend.fullName().isBlank()
                ? friend.fullName() : "@" + friend.username();
        UserUiModel.AvatarTone tone = JavaFXTheme.avatarTone(displayName);
        String avtColor = tone.bgHex();
        String initText = UserUiModel.initials(displayName);

        StackPane avtBox = new StackPane();
        avtBox.setPrefSize(40, 40);
        avtBox.setMinSize(40, 40);
        avtBox.setMaxSize(40, 40);
        Circle bg = new Circle(20, Color.web(tone.bgHex()));
        Label lblI = new Label(initText);
        lblI.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        avtBox.getChildren().addAll(bg, lblI);

        String onlineHex = JavaFXTheme.isDarkMode() ? "#49B882" : "#2FA86E";
        String offlineHex = JavaFXTheme.isDarkMode() ? "#7E8899" : "#8C96A6";
        Circle dot = new Circle(4.5, Color.web(friend.online() ? onlineHex : offlineHex));
        dot.setStyle("-fx-stroke: -bg-elevated; -fx-stroke-width: 2;");
        StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
        avtBox.getChildren().add(dot);

        Runnable openDmCb = onOpenChatWithUser != null ? () -> onOpenChatWithUser.accept(friend) : null;
        Runnable blockCb = () -> executeBlockDirect(friend);

        avtBox.setStyle("-fx-cursor: hand;");
        avtBox.setOnMouseClicked(e -> JavaFXTheme.showMiniProfilePopover(
                avtBox, displayName, "@" + friend.username(), friend.online(), avtColor, initText, openDmCb, blockCb));

        VBox meta = new VBox(2);
        HBox nameRow = new HBox(8);
        nameRow.setAlignment(Pos.CENTER_LEFT);

        Label lblName = new Label(displayName);
        lblName.setStyle("-fx-font-size: 14.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal; -fx-cursor: hand;");
        lblName.setOnMouseClicked(e -> JavaFXTheme.showMiniProfilePopover(
                lblName, displayName, "@" + friend.username(), friend.online(), avtColor, initText, openDmCb, blockCb));

        Label lblTag = new Label("@" + friend.username());
        lblTag.setStyle("-fx-font-size: 12.5px; -fx-text-fill: -text-muted;");
        nameRow.getChildren().addAll(lblName, lblTag);

        String subText = friend.online()
                ? "Đang trực tuyến"
                : (friend.lastSeenAtIso() != null
                        ? "Hoạt động lần cuối: " + UserUiModel.formatTimeShort(friend.lastSeenAtIso())
                        : "Ngoại tuyến");
        Label lblSub = new Label(subText);
        lblSub.setStyle("-fx-font-size: 12px; -fx-text-fill: " + (friend.online() ? "-status-online;" : "-text-muted;"));

        meta.getChildren().addAll(nameRow, lblSub);
        HBox.setHgrow(meta, Priority.ALWAYS);

        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Button btnChat = new Button("Nhắn tin");
        btnChat.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 15, JavaFXTheme.IconTone.DEFAULT));
        btnChat.setGraphicTextGap(6);
        btnChat.getStyleClass().addAll("btn-secondary", "btn-friend-action");
        btnChat.setOnAction(e -> {
            if (onOpenChatWithUser != null) {
                onOpenChatWithUser.accept(friend);
            }
        });
        JavaFXTheme.applyTactileButton(btnChat);

        Button btnGroup = new Button("Tạo nhóm");
        btnGroup.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USERS, 15, JavaFXTheme.IconTone.DEFAULT));
        btnGroup.setGraphicTextGap(6);
        btnGroup.getStyleClass().addAll("btn-secondary", "btn-friend-action");
        btnGroup.setOnAction(e -> {
            if (onCreateGroupWithUser != null) {
                onCreateGroupWithUser.accept(friend);
            }
        });
        JavaFXTheme.applyTactileButton(btnGroup);

        Button btnMore = new Button();
        btnMore.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MORE_HORIZONTAL, 16, JavaFXTheme.IconTone.DEFAULT));
        btnMore.getStyleClass().add("btn-icon-subtle");
        JavaFXTheme.applyIconButton(btnMore);
        btnMore.setOnAction(e -> {
            ContextMenu cm = new ContextMenu();
            JavaFXTheme.applyContextMenuTheme(cm);

            MenuItem miChat = new MenuItem("Nhắn tin trực tiếp");
            miChat.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 14, JavaFXTheme.IconTone.DEFAULT));
            miChat.setOnAction(ev -> {
                if (onOpenChatWithUser != null) onOpenChatWithUser.accept(friend);
            });

            MenuItem miGroup = new MenuItem("Tạo nhóm chung");
            miGroup.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USERS, 14, JavaFXTheme.IconTone.DEFAULT));
            miGroup.setOnAction(ev -> {
                if (onCreateGroupWithUser != null) onCreateGroupWithUser.accept(friend);
            });

            MenuItem miUnfriend = new MenuItem("Hủy kết bạn");
            miUnfriend.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_TRASH, 14, JavaFXTheme.IconTone.DANGER));
            miUnfriend.getStyleClass().add("menu-item-danger");
            miUnfriend.setOnAction(ev -> handleUnfriend(friend));

            MenuItem miBlock = new MenuItem("Chặn người dùng");
            miBlock.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_BAN, 14, JavaFXTheme.IconTone.DANGER));
            miBlock.getStyleClass().add("menu-item-danger");
            miBlock.setOnAction(ev -> handleBlock(friend));

            cm.getItems().addAll(miChat, miGroup, new javafx.scene.control.SeparatorMenuItem(), miUnfriend, miBlock);
            cm.show(btnMore, javafx.geometry.Side.BOTTOM, 0, 0);
        });

        actions.getChildren().addAll(btnChat, btnGroup, btnMore);
        row.getChildren().addAll(avtBox, meta, actions);
        return row;
    }

    private void handleUnfriend(UserDTO friend) {
        boolean ok = JavaFXTheme.showDestructiveConfirmDialog(
                ownerStage,
                "Hủy kết bạn",
                "Hủy kết bạn với " + friend.fullName() + " (@" + friend.username() + ")?",
                "Hai bạn sẽ trở thành người lạ và không còn nằm trong danh sách bạn bè của nhau.",
                "Hủy kết bạn");
        if (!ok) {
            return;
        }
        api.unfriend(friend.id()).whenComplete((removed, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                showError(ex);
                return;
            }
            friendsList.removeIf(u -> u.id() == friend.id());
            requestedUserIds.remove(friend.id());
            updateTabCounts();
            renderCurrentTab();
            if (onUserBlocked != null) {
                onUserBlocked.accept(friend.id());
            }
            if (onDataChanged != null) {
                onDataChanged.run();
            }
        }));
    }

    private void handleBlock(UserDTO friend) {
        boolean ok = JavaFXTheme.showDestructiveConfirmDialog(
                ownerStage,
                "Chặn người dùng",
                "Chặn " + friend.fullName() + " (@" + friend.username() + ")?",
                "Sau khi chặn:\n- Quan hệ bạn bè và lời mời kết bạn sẽ bị hủy.\n- Người này không thể tìm thấy bạn, gửi tin nhắn hoặc gửi lời mời kết bạn.",
                "Chặn người dùng");
        if (!ok) {
            return;
        }
        executeBlockDirect(friend);
    }

    private void executeBlockDirect(UserDTO friend) {
        api.blockUser(friend.id()).whenComplete((blockedId, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                showError(ex);
                return;
            }
            friendsList.removeIf(u -> u.id() == friend.id());
            requestedUserIds.remove(friend.id());
            updateTabCounts();
            renderCurrentTab();
            if (onUserBlocked != null) {
                onUserBlocked.accept(friend.id());
            }
            if (onDataChanged != null) {
                onDataChanged.run();
            }
        }));
    }

    private void renderPendingTab(String query) {
        List<FriendRequestDTO> filtered = pendingList.stream()
                .filter(p -> matchesQuery(p.senderFullName(), p.senderUsername(), query))
                .toList();

        if (filtered.isEmpty()) {
            contentList.getChildren().add(createEmptyState("Bạn không có lời mời kết bạn nào đang chờ xử lý."));
            return;
        }
        for (FriendRequestDTO req : filtered) {
            contentList.getChildren().add(createPendingRowNode(req));
        }
    }

    private Node createPendingRowNode(FriendRequestDTO req) {
        HBox row = new HBox(14);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("friend-card-row");

        String displayName = req.senderFullName() != null && !req.senderFullName().isBlank()
                ? req.senderFullName() : "@" + req.senderUsername();
        UserUiModel.AvatarTone tone = JavaFXTheme.avatarTone(displayName);
        StackPane avt = new StackPane();
        avt.setPrefSize(40, 40);
        avt.setMinSize(40, 40);
        avt.setMaxSize(40, 40);
        Circle avtBg = new Circle(20, Color.web(tone.bgHex()));
        Label lblAvtInit = new Label(UserUiModel.initials(displayName));
        lblAvtInit.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        avt.getChildren().addAll(avtBg, lblAvtInit);

        VBox meta = new VBox(2);

        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Label lblName = new Label(displayName);
        lblName.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        Label lblTag = new Label("@" + req.senderUsername());
        lblTag.setStyle("-fx-font-size: 12.5px; -fx-text-fill: -text-muted;");
        titleRow.getChildren().addAll(lblName, lblTag);

        Label lblTime = new Label("@" + req.senderUsername() + " · Gửi lúc " + UserUiModel.formatTimeShort(req.createdAtIso()));
        lblTime.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        meta.getChildren().addAll(lblName, lblTime);
        HBox.setHgrow(meta, Priority.ALWAYS);

        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Button btnAccept = new Button("Đồng ý");
        Button btnReject = new Button("Từ chối");
        btnAccept.getStyleClass().add("btn-primary");
        btnAccept.setStyle("-fx-font-size: 12.5px; -fx-pref-height: 34px; -fx-min-height: 34px; -fx-padding: 4 16;");
        btnAccept.setOnAction(e -> respondRequest(req, true, btnAccept, btnReject));
        JavaFXTheme.applyTactileButton(btnAccept);

        btnReject.getStyleClass().add("btn-danger-outline");
        btnReject.setStyle("-fx-font-size: 12.5px; -fx-pref-height: 34px; -fx-min-height: 34px; -fx-padding: 4 14;");
        btnReject.setOnAction(e -> {
            boolean ok = JavaFXTheme.showDestructiveConfirmDialog(
                    ownerStage,
                    "Từ chối lời mời",
                    "Từ chối lời mời kết bạn từ " + displayName + " (@" + req.senderUsername() + ")?",
                    "Bạn có chắc chắn muốn từ chối lời mời kết bạn này không?",
                    "Từ chối");
            if (ok) {
                respondRequest(req, false, btnAccept, btnReject);
            }
        });
        JavaFXTheme.applyTactileButton(btnReject);

        actions.getChildren().addAll(btnAccept, btnReject);
        row.getChildren().addAll(avt, meta, actions);
        return row;
    }

    private void respondRequest(FriendRequestDTO req, boolean accept, Button btnAccept, Button btnReject) {
        if (btnAccept != null) {
            btnAccept.setDisable(true);
        }
        if (btnReject != null) {
            btnReject.setDisable(true);
        }
        api.respondFriendRequest(req.requestId(), accept).whenComplete((res, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                if (btnAccept != null) {
                    btnAccept.setDisable(false);
                }
                if (btnReject != null) {
                    btnReject.setDisable(false);
                }
                showError(ex);
                return;
            }
            pendingList.removeIf(r -> r.requestId() == req.requestId());
            if (accept) {
                refreshAll();
                JavaFXTheme.showInfoAlert(
                        ownerStage,
                        "Kết bạn thành công",
                        null,
                        "✓ Bạn và " + req.senderFullName() + " đã trở thành bạn bè!");
            } else {
                updateTabCounts();
                renderCurrentTab();
                if (onDataChanged != null) {
                    onDataChanged.run();
                }
            }
        }));
    }

    private void executeRemoteUserSearch() {
        String keyword = txtFilter.getText().trim();
        if (keyword.isEmpty()) {
            searchResults.clear();
            if ("add".equals(currentTab)) {
                renderCurrentTab();
            }
            return;
        }
        api.searchUsers(keyword).whenComplete((users, ex) -> Platform.runLater(() -> {
            if (!keyword.equals(txtFilter.getText().trim())) {
                return;
            }
            if (ex != null) {
                showError(ex);
                return;
            }
            searchResults.clear();
            searchResults.addAll(users);
            if ("add".equals(currentTab)) {
                renderCurrentTab();
            }
        }));
    }

    public void setOnUserBlocked(Consumer<Long> onUserBlocked) {
        this.onUserBlocked = onUserBlocked;
    }

    private void renderAddTab(String query) {
        VBox addContainer = new VBox(14);
        Label lblGuide = new Label("Tìm kiếm người dùng trong hệ thống để kết bạn, nhắn tin trực tiếp hoặc tạo nhóm mới:");
        lblGuide.setStyle("-fx-font-size: 13.5px; -fx-text-fill: -text-muted;");
        addContainer.getChildren().add(lblGuide);

        if (query.isEmpty()) {
            addContainer.getChildren().add(createEmptyState("Nhập họ tên hoặc @username vào ô phía trên để tìm kiếm."));
        } else if (searchResults.isEmpty()) {
            addContainer.getChildren().add(createEmptyState("Không tìm thấy người dùng nào phù hợp với từ khóa '" + query + "'."));
        } else {
            for (UserDTO user : searchResults) {
                addContainer.getChildren().add(createStrangerCardNode(user));
            }
        }
        contentList.getChildren().add(addContainer);
    }

    private Node createStrangerCardNode(UserDTO user) {
        HBox card = new HBox(16);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().add("friend-card-row");

        String displayName = user.fullName() != null && !user.fullName().isBlank()
                ? user.fullName() : "@" + user.username();
        UserUiModel.AvatarTone tone = JavaFXTheme.avatarTone(displayName);
        StackPane avt = new StackPane();
        avt.setPrefSize(44, 44);
        avt.setMinSize(44, 44);
        avt.setMaxSize(44, 44);
        Circle avtBg = new Circle(22, Color.web(tone.bgHex()));
        Label lblAvtInit = new Label(UserUiModel.initials(displayName));
        lblAvtInit.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        avt.getChildren().addAll(avtBg, lblAvtInit);
        VBox info = new VBox(3);

        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Label lblN = new Label(displayName);
        lblN.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        Label lblT = new Label("@" + user.username());
        lblT.setStyle("-fx-font-size: 13px; -fx-text-fill: -text-muted;");
        titleRow.getChildren().addAll(lblN, lblT);

        String sub = user.address() != null && !user.address().isBlank()
                ? user.address() : "Người dùng hệ thống";
        Label lblBio = new Label(sub);
        lblBio.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted;");
        info.getChildren().addAll(titleRow, lblBio);
        HBox.setHgrow(info, Priority.ALWAYS);

        HBox actionRow = new HBox(8);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        boolean alreadyFriend = friendsList.stream().anyMatch(f -> f.id() == user.id());
        boolean requested = requestedUserIds.contains(user.id());

        Button btnAdd = new Button(alreadyFriend ? "Đã là bạn bè" : (requested ? "Đã gửi lời mời" : "Kết bạn"));
        btnAdd.setGraphic((alreadyFriend || requested)
                ? JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHECK, 15, JavaFXTheme.IconTone.MUTED)
                : JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USER_PLUS, 15, JavaFXTheme.IconTone.ON_ACCENT));
        btnAdd.setGraphicTextGap(6);
        btnAdd.getStyleClass().addAll((alreadyFriend || requested) ? "btn-secondary" : "btn-primary", "btn-friend-action");
        btnAdd.setDisable(alreadyFriend || requested);
        btnAdd.setOnAction(e -> {
            btnAdd.setDisable(true);
            api.sendFriendRequest(user.id()).whenComplete((req, ex) -> Platform.runLater(() -> {
                if (ex != null) {
                    btnAdd.setDisable(false);
                    showError(ex);
                    return;
                }
                requestedUserIds.add(user.id());
                btnAdd.setText("Đã gửi lời mời");
                btnAdd.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHECK, 15, JavaFXTheme.IconTone.MUTED));
                btnAdd.getStyleClass().remove("btn-primary");
                if (!btnAdd.getStyleClass().contains("btn-secondary")) {
                    btnAdd.getStyleClass().add("btn-secondary");
                }
            }));
        });
        JavaFXTheme.applyTactileButton(btnAdd);

        Button btnChatNow = new Button("Nhắn tin ngay");
        btnChatNow.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 15, JavaFXTheme.IconTone.DEFAULT));
        btnChatNow.setGraphicTextGap(6);
        btnChatNow.getStyleClass().addAll("btn-secondary", "btn-friend-action");
        btnChatNow.setOnAction(e -> {
            if (onOpenChatWithUser != null) {
                onOpenChatWithUser.accept(user);
            }
        });
        JavaFXTheme.applyTactileButton(btnChatNow);

        Button btnCreateGroup = new Button("Tạo nhóm");
        btnCreateGroup.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USERS, 15, JavaFXTheme.IconTone.DEFAULT));
        btnCreateGroup.setGraphicTextGap(6);
        btnCreateGroup.getStyleClass().addAll("btn-secondary", "btn-friend-action");
        btnCreateGroup.setOnAction(e -> {
            if (onCreateGroupWithUser != null) {
                onCreateGroupWithUser.accept(user);
            }
        });
        JavaFXTheme.applyTactileButton(btnCreateGroup);

        actionRow.getChildren().addAll(btnAdd, btnChatNow, btnCreateGroup);
        card.getChildren().addAll(avt, info, actionRow);
        return card;
    }

    private Node createEmptyState(String text) {
        VBox empty = new VBox(10);
        empty.setAlignment(Pos.CENTER);
        empty.setPadding(new Insets(40, 20, 40, 20));
        Node icon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USERS, 36, JavaFXTheme.IconTone.MUTED);
        Label lbl = new Label(text);
        lbl.setStyle("-fx-font-size: 13.5px; -fx-text-fill: -text-muted;");
        empty.getChildren().addAll(icon, lbl);
        return empty;
    }

    private void showError(Throwable ex) {
        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
        JavaFXTheme.showInfoAlert(ownerStage, "Thông báo", null, cause.getMessage());
    }

    private static boolean matchesQuery(String name, String username, String query) {
        if (query == null || query.isEmpty()) {
            return true;
        }
        String n = name != null ? name.toLowerCase(Locale.ROOT) : "";
        String u = username != null ? username.toLowerCase(Locale.ROOT) : "";
        return n.contains(query) || u.contains(query);
    }
}
