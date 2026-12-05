package user;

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
    private HBox tabBar;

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
    }

    private void buildTopBar() {
        VBox topBox = new VBox(14);

        HBox headerRow = new HBox(12);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        lblHeaderTitle = new Label("Đang trực tuyến (0)");
        lblHeaderTitle.setStyle("-fx-font-size: 19px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        headerRow.getChildren().add(lblHeaderTitle);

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
        searchRow.setStyle(
                "-fx-background-color: -bg-input; " +
                "-fx-border-color: -border-subtle; " +
                "-fx-border-radius: 10px; " +
                "-fx-background-radius: 10px; " +
                "-fx-padding: 0 14px; " +
                "-fx-pref-height: 40px; " +
                "-fx-min-height: 40px;");

        javafx.scene.Node lblSearchIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SEARCH, 16, JavaFXTheme.IconTone.DEFAULT);
        txtFilter.setPromptText("Lọc bạn bè theo họ tên hoặc @username...");
        txtFilter.setStyle(
                "-fx-background-color: transparent; " +
                "-fx-border-width: 0; " +
                "-fx-padding: 0; " +
                "-fx-font-size: 13px; " +
                "-fx-text-fill: -text-normal; " +
                "-fx-prompt-text-fill: -text-muted;");
        HBox.setHgrow(txtFilter, Priority.ALWAYS);
        txtFilter.textProperty().addListener((obs, oldV, newV) -> {
            if ("add".equals(currentTab)) {
                searchDebounce.playFromStart();
            } else {
                renderCurrentTab();
            }
        });

        searchRow.getChildren().addAll(lblSearchIcon, txtFilter);
        topBox.getChildren().addAll(headerRow, tabBar, searchRow);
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
        row.getStyleClass().add("friend-row-item");
        row.setPadding(new Insets(10, 16, 10, 16));

        String displayName = friend.fullName() != null && !friend.fullName().isBlank()
                ? friend.fullName() : "@" + friend.username();
        UserUiModel.AvatarTone tone = UserUiModel.avatarTone(displayName);
        String avtColor = tone.bgHex();
        String initText = UserUiModel.initials(displayName);

        StackPane avtBox = new StackPane();
        Circle bg = new Circle(20, Color.web(tone.bgHex()));
        Label lblI = new Label(initText);
        lblI.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        avtBox.getChildren().addAll(bg, lblI);

        Circle dot = new Circle(4.5, friend.online() ? Color.web("#2FA86E") : Color.web("#8C96A6"));
        dot.setStyle("-fx-stroke: -bg-card; -fx-stroke-width: 2;");
        StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
        avtBox.getChildren().add(dot);

        avtBox.setStyle("-fx-cursor: hand;");
        avtBox.setOnMouseClicked(e -> JavaFXTheme.showMiniProfilePopover(
                avtBox, displayName, "@" + friend.username(), friend.online(), avtColor, initText));

        VBox meta = new VBox(2);
        HBox nameRow = new HBox(8);
        nameRow.setAlignment(Pos.CENTER_LEFT);

        Label lblName = new Label(displayName);
        lblName.setStyle("-fx-font-size: 14.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal; -fx-cursor: hand;");
        lblName.setOnMouseClicked(e -> JavaFXTheme.showMiniProfilePopover(
                lblName, displayName, "@" + friend.username(), friend.online(), avtColor, initText));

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
        btnChat.getStyleClass().add("btn-secondary");
        btnChat.setOnAction(e -> {
            if (onOpenChatWithUser != null) {
                onOpenChatWithUser.accept(friend);
            }
        });
        JavaFXTheme.applyTactileButton(btnChat);

        Button btnGroup = new Button("Tạo nhóm");
        btnGroup.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USERS, 15, JavaFXTheme.IconTone.DEFAULT));
        btnGroup.setGraphicTextGap(6);
        btnGroup.getStyleClass().add("btn-secondary");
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

            MenuItem miUnfriend = new MenuItem("Hủy kết bạn");
            miUnfriend.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 14, JavaFXTheme.IconTone.DANGER));
            miUnfriend.setOnAction(ev -> handleUnfriend(friend));

            MenuItem miBlock = new MenuItem("Chặn người dùng");
            miBlock.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_BAN, 14, JavaFXTheme.IconTone.DANGER));
            miBlock.setStyle("-fx-text-fill: -status-danger;");
            miBlock.setOnAction(ev -> handleBlock(friend));

            cm.getItems().addAll(miUnfriend, miBlock);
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
            updateTabCounts();
            renderCurrentTab();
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
        api.blockUser(friend.id()).whenComplete((blockedId, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                showError(ex);
                return;
            }
            friendsList.removeIf(u -> u.id() == friend.id());
            updateTabCounts();
            renderCurrentTab();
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
        row.getStyleClass().add("friend-row-item");
        row.setPadding(new Insets(10, 16, 10, 16));

        String displayName = req.senderFullName() != null && !req.senderFullName().isBlank()
                ? req.senderFullName() : "@" + req.senderUsername();
        Circle avt = new Circle(20, Color.web(UserUiModel.avatarColor(displayName)));
        VBox meta = new VBox(2);

        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Label lblName = new Label(displayName);
        lblName.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        Label lblTag = new Label("@" + req.senderUsername());
        lblTag.setStyle("-fx-font-size: 12.5px; -fx-text-fill: -text-muted;");
        titleRow.getChildren().addAll(lblName, lblTag);

        Label lblTime = new Label("Gửi lúc " + UserUiModel.formatTimeShort(req.createdAtIso()));
        lblTime.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        meta.getChildren().addAll(titleRow, lblTime);
        HBox.setHgrow(meta, Priority.ALWAYS);

        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Button btnAccept = new Button("Đồng ý");
        btnAccept.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHECK, 15, JavaFXTheme.IconTone.ON_ACCENT));
        btnAccept.setGraphicTextGap(6);
        btnAccept.getStyleClass().add("btn-primary");
        btnAccept.setOnAction(e -> respondRequest(req, true, btnAccept, null));
        JavaFXTheme.applyTactileButton(btnAccept);

        Button btnReject = new Button("Từ chối");
        btnReject.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 15, JavaFXTheme.IconTone.DANGER));
        btnReject.setGraphicTextGap(6);
        btnReject.getStyleClass().add("btn-secondary");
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
            if (ex != null) {
                return;
            }
            searchResults.clear();
            searchResults.addAll(users);
            if ("add".equals(currentTab)) {
                renderCurrentTab();
            }
        }));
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
        card.getStyleClass().add("friends-list-card");
        card.setPadding(new Insets(14, 18, 14, 18));

        String displayName = user.fullName() != null && !user.fullName().isBlank()
                ? user.fullName() : "@" + user.username();
        UserUiModel.AvatarTone tone = UserUiModel.avatarTone(displayName);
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
        btnAdd.getStyleClass().add((alreadyFriend || requested) ? "btn-secondary" : "btn-primary");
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
                btnAdd.getStyleClass().setAll("btn-secondary");
            }));
        });
        JavaFXTheme.applyTactileButton(btnAdd);

        Button btnChatNow = new Button("Nhắn tin ngay");
        btnChatNow.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 15, JavaFXTheme.IconTone.DEFAULT));
        btnChatNow.setGraphicTextGap(6);
        btnChatNow.getStyleClass().add("btn-secondary");
        btnChatNow.setOnAction(e -> {
            if (onOpenChatWithUser != null) {
                onOpenChatWithUser.accept(user);
            }
        });
        JavaFXTheme.applyTactileButton(btnChatNow);

        Button btnCreateGroup = new Button("Tạo nhóm");
        btnCreateGroup.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USERS, 15, JavaFXTheme.IconTone.DEFAULT));
        btnCreateGroup.setGraphicTextGap(6);
        btnCreateGroup.getStyleClass().add("btn-secondary");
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
