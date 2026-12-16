package admin.presentation;

import admin.network.AdminServiceClient;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import shared.dto.UserDTO;

/** Khung Admin: header danh tính, sidebar và 9 trang dữ liệu lấy từ Server. */
public final class AdminMainView extends BorderPane {
    private final Label pageTitle = new Label();
    private final Label pageDescription = new Label();
    private final StackPane content = new StackPane();
    private final AdminServiceClient service;
    private final Consumer<UserDTO> onSelfUpdated;
    private UserDTO admin;
    private Label headerAvatar;
    private Label headerName;
    private Label headerRole;
    private final Map<AdminNavigation.Page, Node> pages =
            new EnumMap<>(AdminNavigation.Page.class);
    private AdminNavigation.Page current;

    public AdminMainView(UserDTO admin, AdminServiceClient service, Runnable onLogout) {
        this(admin, service, onLogout, updated -> {});
    }

    public AdminMainView(
            UserDTO admin,
            AdminServiceClient service,
            Runnable onLogout,
            Consumer<UserDTO> onSelfUpdated) {
        this.admin = Objects.requireNonNull(admin);
        this.service = Objects.requireNonNull(service);
        this.onSelfUpdated = Objects.requireNonNull(onSelfUpdated);
        Objects.requireNonNull(onLogout);
        getStyleClass().add("admin-root");
        setId("admin-root");
        setCenter(createWorkspace(admin, onLogout));
        setLeft(new AdminNavigation(this::showPage));
        addEventFilter(KeyEvent.KEY_PRESSED, event ->
        {
            if (event.getCode() == KeyCode.F5)
            {
                refresh();
                event.consume();
            }
        });
    }

    private BorderPane createWorkspace(UserDTO admin, Runnable onLogout) {
        Label breadcrumb = new Label("QUẢN TRỊ  /  JAVA CHAT SYSTEM");
        breadcrumb.getStyleClass().add("breadcrumb");
        Label avatar = new Label();
        avatar.getStyleClass().add("avatar");
        Label name = new Label();
        name.getStyleClass().add("identity-name");
        Label role = new Label();
        role.getStyleClass().add("muted");
        this.headerAvatar = avatar;
        this.headerName = name;
        this.headerRole = role;
        updateIdentityHeader(admin);
        HBox identity = new HBox(10, avatar, new VBox(2, name, role));
        identity.setAlignment(Pos.CENTER_LEFT);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        Button logout = new Button("Đăng xuất");
        logout.setId("logout-button");
        logout.getStyleClass().add("secondary-button");
        logout.setOnAction(event -> {
            if (AdminDialogs.confirm(this, "Đăng xuất",
                    "Phiên quản trị trên máy này sẽ kết thúc. Bạn có thể đăng nhập lại bất cứ lúc nào.")) {
                onLogout.run();
            }
        });
        HBox header = new HBox(16, breadcrumb, gap, identity, logout);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("admin-header");

        pageTitle.setId("page-title");
        pageTitle.getStyleClass().add("page-title");
        pageTitle.setWrapText(true);
        pageDescription.getStyleClass().add("page-description");
        pageDescription.setWrapText(true);
        VBox titles = new VBox(6, pageTitle, pageDescription);
        HBox.setHgrow(titles, Priority.ALWAYS);
        ToggleButton theme = new ToggleButton("Giao diện tối");
        theme.setAccessibleHelp("Chuyển giữa giao diện sáng và tối cho không gian Admin.");
        theme.setId("theme-toggle");
        theme.getStyleClass().add("secondary-button");
        theme.setMinWidth(116);
        theme.setOnAction(event -> {
            getStyleClass().remove("theme-dark");
            if (theme.isSelected()) { getStyleClass().add("theme-dark"); }
            theme.setText(theme.isSelected() ? "Giao diện sáng" : "Giao diện tối");
        });
        Button refreshButton = new Button("Làm mới");
        refreshButton.setId("page-refresh");
        refreshButton.getStyleClass().add("secondary-button");
        refreshButton.setTooltip(new Tooltip("Tải lại dữ liệu từ máy chủ (F5)"));
        refreshButton.setOnAction(event -> refresh());
        HBox heading = new HBox(16, titles, refreshButton, theme);
        heading.setAlignment(Pos.TOP_LEFT);
        heading.getStyleClass().add("page-heading");
        content.getStyleClass().add("page-content");
        BorderPane body = new BorderPane(content);
        body.setTop(heading);
        BorderPane workspace = new BorderPane(body);
        workspace.setTop(header);
        return workspace;
    }

    private void showPage(AdminNavigation.Page page) {
        if (current != null && current != page && pages.get(current) instanceof AdminPage prev) {
            prev.deactivate();
        }
        pageTitle.setText(page.title());
        pageDescription.setText(page.description());
        current = page;
        Node node = pages.computeIfAbsent(page, selected -> switch (selected)
        {
            case USERS -> new UserManagementView(service, admin, updated -> {
                this.admin = updated;
                updateIdentityHeader(updated);
                onSelfUpdated.accept(updated);
            });
            case LOGIN_HISTORY -> new GlobalLoginHistoryView(service);
            case GROUPS -> new GroupManagementView(service);
            case SPAM_REPORTS -> new SpamReportView(service, admin);
            case NEW_USERS -> new NewUsersView(service);
            case FRIEND_STATISTICS -> new FriendStatisticsView(service);
            case ACTIVE_USERS -> new ActiveUsersView(service);
            case REGISTRATION_CHART -> new MonthlyStatisticsView(service, true);
            case ACTIVITY_CHART -> new MonthlyStatisticsView(service, false);
        });
        content.getChildren().setAll(node);
        ((AdminPage) node).reload();
    }

    private void updateIdentityHeader(UserDTO identityAdmin) {
        String fullName = identityAdmin.fullName() == null ? "" : identityAdmin.fullName().strip();
        String displayName = fullName.isEmpty() ? identityAdmin.username() : fullName;
        String lastWord = displayName.substring(displayName.lastIndexOf(' ') + 1);
        headerAvatar.setText(lastWord.isEmpty() ? "?"
                : lastWord.substring(0, lastWord.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT));
        headerName.setText(displayName);
        headerRole.setText("Quản trị viên · @" + identityAdmin.username());
    }

    void deactivateAll() {
        for (Node node : pages.values()) {
            if (node instanceof AdminPage page) {
                page.deactivate();
            }
        }
    }

    private void refresh() {
        if (current != null && pages.get(current) instanceof AdminPage page) {
            page.reload();
        }
    }
}
