package user.presentation;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;

import java.io.ByteArrayInputStream;
import java.util.List;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.TilePane;
import shared.dto.UserDTO;
import user.presentation.ChatConversationView.SharedMediaItem;

/**
 * Ngăn kéo Cột 4: Thông tin Người chat & Quản lý Hội thoại 1-1 (Task U8, U10 — UserDirectDrawer)
 * Triển khai theo chuẩn docs/ui-spec/base-ui-spec.md:
 * - Chiều rộng cố định 280px, chỉ có viền trái (Single Border Source: 1px solid #2A2D35)
 * - Nút ✕ đóng ngăn kéo
 * - Hiển thị Avatar kích thước lớn, Trạng thái Online/Offline, Tên, Username
 * - Các hành động: Báo cáo vi phạm (Mục 10), Xóa toàn bộ lịch sử (Mục 11.c), Chặn người dùng (Mục 8.d)
 */
public class UserDirectDrawer extends VBox {

    private final Stage primaryStage;
    private final Runnable onClose;
    private final Runnable onReportSpam;
    private final Runnable onClearHistory;
    private final Runnable onBlockUser;

    private final Circle avatarCircle = new Circle(32, Color.web("#4E6BF2"));
    private final Label lblInitials = new Label("?");
    private final Circle statusDot = new Circle(6, Color.web("#23A55A"));
    private final Label lblFullName = new Label("Người dùng");
    private final Label lblUsername = new Label("@username");
    private final Label lblStatusText = new Label("● Ngoại tuyến");

    private final Label lblEmailVal = new Label("Email: —");
    private final Label lblRoleVal = new Label("Địa chỉ: —");
    private final VBox mediaSection = new VBox(8);
    private final Label lblMediaHeader = new Label("ẢNH ĐÃ CHIA SẺ (0)");
    private final TilePane mediaGrid = new TilePane(6, 6);
    private String lastDisplayName = "Người dùng";
    private boolean lastOnline = false;

    public UserDirectDrawer(Stage primaryStage, Runnable onClose, Runnable onReportSpam, Runnable onClearHistory, Runnable onBlockUser) {
        this.primaryStage = primaryStage;
        this.onClose = onClose;
        this.onReportSpam = onReportSpam;
        this.onClearHistory = onClearHistory;
        this.onBlockUser = onBlockUser;

        setMinWidth(240);
        setPrefWidth(280);
        setMaxWidth(Double.MAX_VALUE);
        setPadding(new Insets(1));
        getStyleClass().addAll("right-drawer", "island-panel");

        buildUI();
    }

    private void buildUI() {
        ScrollPane scrollPane = new ScrollPane();
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.getStyleClass().add("transparent-scroll");
        JavaFXTheme.applyRoundedClip(scrollPane, 15);

        VBox content = new VBox(12);
        content.setPadding(new Insets(16));

        // 1. Header ngăn kéo
        HBox topRow = new HBox(8);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Label lblTitle = new Label("Thông tin người chat");
        lblTitle.setStyle("-fx-font-size: 14.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnClose = new Button();
        btnClose.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 15, JavaFXTheme.IconTone.DEFAULT));
        btnClose.setOnAction(e -> {
            if (onClose != null) onClose.run();
        });
        JavaFXTheme.applyCloseButton(btnClose);

        topRow.getChildren().addAll(lblTitle, spacer, btnClose);

        // 2. Avatar & Thẻ hồ sơ cá nhân (gọn gàng chuẩn ws_light / ws_dark Figma)
        VBox profileCard = new VBox(6);
        profileCard.setAlignment(Pos.CENTER);
        profileCard.setPadding(new Insets(4, 0, 4, 0));

        lblInitials.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #FFFFFF;");
        statusDot.setStyle("-fx-stroke: -bg-sidebar; -fx-stroke-width: 2;");

        StackPane avtBox = new StackPane(avatarCircle, lblInitials, statusDot);
        avtBox.setPrefSize(66, 66);
        avtBox.setMinSize(66, 66);
        avtBox.setMaxSize(66, 66);
        StackPane.setAlignment(statusDot, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(statusDot, new Insets(0, 2, 2, 0));

        lblFullName.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        lblUsername.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted;");
        lblStatusText.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -status-online; -fx-font-weight: bold;");

        profileCard.getChildren().addAll(avtBox, lblFullName, lblUsername, lblStatusText);

        // 3. Kho ảnh đã chia sẻ (Media Gallery 3 cột vừa khít 1 hàng trong drawer 280px)
        mediaSection.getStyleClass().add("drawer-section-box");
        lblMediaHeader.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");
        mediaGrid.setPrefColumns(3);
        mediaGrid.setPrefTileWidth(68);
        mediaGrid.setPrefTileHeight(68);
        mediaGrid.setTileAlignment(Pos.CENTER);
        mediaSection.getChildren().addAll(lblMediaHeader, mediaGrid);
        mediaSection.setVisible(false);
        mediaSection.setManaged(false);

        // 4. Khối thông tin chi tiết gọn 1 dòng/mục (chuẩn ws_light / ws_dark)
        VBox infoSection = new VBox(6);
        infoSection.getStyleClass().add("drawer-section-box");

        Label lblInfoTitle = new Label("THÔNG TIN CHI TIẾT");
        lblInfoTitle.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");

        lblEmailVal.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-secondary;");
        lblEmailVal.setWrapText(true);

        lblRoleVal.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-secondary;");
        lblRoleVal.setWrapText(true);

        infoSection.getChildren().addAll(lblInfoTitle, lblEmailVal, lblRoleVal);

        // 5. Ba thẻ hành động nổi có viền hairline (vừa khít không bị cắt ở 720px)
        VBox actionSection = new VBox(8);

        Button btnReport = createActionButton(
            "Báo cáo vi phạm / Spam",
            JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_REPORT, 15, JavaFXTheme.IconTone.WARNING),
            "drawer-action-card",
            () -> {
                if (onReportSpam != null) onReportSpam.run();
            }
        );

        Button btnClear = createActionButton(
            "Xóa lịch sử trò chuyện",
            JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_TRASH, 15, JavaFXTheme.IconTone.DANGER),
            "drawer-danger-card",
            () -> {
                boolean ok = JavaFXTheme.showDestructiveConfirmDialog(
                    primaryStage,
                    "Xác nhận xóa lịch sử",
                    "Xóa toàn bộ tin nhắn phía bạn?",
                    "Hành động này sẽ cập nhật Watermark và ẩn toàn bộ tin nhắn cũ khỏi khung nhìn của bạn. Thao tác không thể hoàn tác.",
                    "Xóa lịch sử"
                );
                if (ok && onClearHistory != null) {
                    onClearHistory.run();
                }
            }
        );

        Button btnBlock = createActionButton(
            "Chặn người dùng",
            JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_BAN, 15, JavaFXTheme.IconTone.DANGER),
            "drawer-danger-card",
            () -> {
                boolean ok = JavaFXTheme.showDestructiveConfirmDialog(
                    primaryStage,
                    "Xác nhận chặn",
                    "Chặn người dùng " + lblFullName.getText() + "?",
                    "Sau khi chặn, quan hệ bạn bè sẽ bị hủy và người này không thể tìm thấy hoặc gửi tin nhắn cho bạn.",
                    "Chặn người dùng"
                );
                if (ok && onBlockUser != null) {
                    onBlockUser.run();
                }
            }
        );

        actionSection.getChildren().addAll(btnReport, btnClear, btnBlock);

        content.getChildren().addAll(topRow, profileCard, mediaSection, infoSection, actionSection);
        scrollPane.setContent(content);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        getChildren().setAll(scrollPane);
    }

    private Button createActionButton(String text, javafx.scene.Node graphic, String styleClass, Runnable action) {
        Button btn = new Button(text);
        if (graphic != null) {
            btn.setGraphic(graphic);
            btn.setGraphicTextGap(8);
        }
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.getStyleClass().add(styleClass);
        btn.setOnAction(e -> {
            if (action != null) action.run();
        });
        JavaFXTheme.applyTactileButton(btn);
        return btn;
    }

    public void setSharedMedia(List<SharedMediaItem> items) {
        mediaGrid.getChildren().clear();
        if (items == null || items.isEmpty()) {
            mediaSection.setVisible(false);
            mediaSection.setManaged(false);
            return;
        }
        lblMediaHeader.setText("ẢNH ĐÃ CHIA SẺ (" + items.size() + ")");
        int limit = Math.min(9, items.size());
        for (int i = 0; i < limit; i++) {
            SharedMediaItem item = items.get(i);
            byte[] bytes = ImageAttachmentCodec.decodeBytes(item.image());
            if (bytes.length == 0) {
                continue;
            }
            ImageView iv = JavaFXTheme.createSquareThumbnail(new Image(new ByteArrayInputStream(bytes)), 60, 8);

            Button thumbBtn = new Button();
            thumbBtn.setGraphic(iv);
            thumbBtn.getStyleClass().add("media-thumb-btn");
            thumbBtn.setOnAction(e -> new ImageLightboxDialog(
                    primaryStage, item.image(), item.senderName(), item.timestamp()).show());
            Tooltip.install(thumbBtn, new Tooltip(ImageAttachmentCodec.sanitizeFileName(item.image().fileName())));
            mediaGrid.getChildren().add(thumbBtn);
        }
        mediaSection.setVisible(true);
        mediaSection.setManaged(true);
    }

    public void setUser(UserDTO user) {
        if (user == null) {
            return;
        }
        String displayName = user.fullName() != null && !user.fullName().isBlank()
                ? user.fullName() : "@" + user.username();
        String addressInfo = user.address() != null && !user.address().isBlank()
                ? user.address() : "Chưa cập nhật địa chỉ";
        setUser(
                displayName,
                "@" + user.username(),
                user.email(),
                addressInfo,
                user.online(),
                UserUiModel.avatarColor(displayName),
                UserUiModel.initials(displayName)
        );
    }

    public void setUser(String name, String username, String email, String bio, boolean isOnline, String color, String initials) {
        this.lastDisplayName = name != null ? name : "Người dùng";
        this.lastOnline = isOnline;
        lblFullName.setText(lastDisplayName);
        lblUsername.setText(username);
        lblEmailVal.setText("Email: " + (email != null && !email.isEmpty() ? email : "chưa cập nhật"));
        lblRoleVal.setText("Địa chỉ: " + (bio != null && !bio.isEmpty() ? bio : "Chưa cập nhật"));

        lblInitials.setText(initials != null ? initials : (lastDisplayName.length() >= 2 ? lastDisplayName.substring(0, 2).toUpperCase() : "U"));
        refreshTheme();
    }

    public void refreshTheme() {
        UserUiModel.AvatarTone tone = JavaFXTheme.avatarTone(lastDisplayName);
        lblInitials.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        avatarCircle.setFill(Color.web(tone.bgHex()));

        String onlineHex = JavaFXTheme.isDarkMode() ? "#49B882" : "#2FA86E";
        String offlineHex = JavaFXTheme.isDarkMode() ? "#7E8899" : "#8C96A6";
        if (lastOnline) {
            statusDot.setFill(Color.web(onlineHex));
            lblStatusText.setText("● Đang hoạt động");
            lblStatusText.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -status-online; -fx-font-weight: bold;");
        } else {
            statusDot.setFill(Color.web(offlineHex));
            lblStatusText.setText("○ Ngoại tuyến");
            lblStatusText.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted; -fx-font-weight: normal;");
        }
    }
}
