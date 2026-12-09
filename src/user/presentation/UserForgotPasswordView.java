package user.presentation;

import user.network.UserServiceClient;

import java.util.Objects;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/**
 * Giao diện Khởi tạo lại mật khẩu JavaFX — UserForgotPasswordView (Mục 3 Đề bài)
 * Quy định: Mật khẩu sẽ được random và gửi tới email của người dùng.
 * Form tối giản: Nhập Email/Tên đăng nhập, hiển thị loading ProgressBar indeterminate.
 */
public class UserForgotPasswordView {

    private final StackPane root = new StackPane();
    private final TextField txtIdentity = new TextField();
    private final Button btnSend = new Button("Gửi mật khẩu ngẫu nhiên qua Email");
    private final ProgressBar progressBar = new ProgressBar();
    private final Label lblStatus = new Label();
    private final UserServiceClient api;
    private final Runnable onNavigateToLogin;

    public UserForgotPasswordView(UserServiceClient api, Runnable onNavigateToLogin) {
        this.api = Objects.requireNonNull(api, "api");
        this.onNavigateToLogin = onNavigateToLogin;
        initUI();
    }

    public Parent getView() {
        return root;
    }

    private void initUI() {
        root.getStyleClass().add("ambient-canvas");
        root.setPadding(new Insets(16));
        root.setAlignment(Pos.CENTER);

        VBox card = new VBox(20);
        card.getStyleClass().add("island-panel");
        card.setPadding(new Insets(32, 36, 32, 36));
        card.setMaxWidth(460);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setAlignment(Pos.CENTER);

        // Header kèm Lock Icon Badge căn giữa chuẩn S01c Figma
        VBox headerBox = new VBox(10);
        headerBox.setAlignment(Pos.CENTER);

        StackPane lockBadge = new StackPane(
                JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_LOCK, 22, JavaFXTheme.IconTone.ACCENT));
        lockBadge.setPrefSize(52, 52);
        lockBadge.setMinSize(52, 52);
        lockBadge.setMaxSize(52, 52);
        lockBadge.setStyle("-fx-background-color: -accent-soft; -fx-background-radius: 999px;");

        Label lblTitle = new Label("Khởi tạo lại mật khẩu");
        lblTitle.getStyleClass().add("header-title");

        Label lblSub = new Label("Nhập email hoặc tên đăng nhập. Hệ thống sẽ tạo mật khẩu ngẫu nhiên và gửi tới hộp thư của bạn.");
        lblSub.getStyleClass().add("header-subtitle");
        lblSub.setWrapText(true);
        lblSub.setAlignment(Pos.CENTER);
        lblSub.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        lblSub.setMaxWidth(380);

        headerBox.getChildren().addAll(lockBadge, lblTitle, lblSub);

        // Form Fields
        VBox formBox = new VBox(14);
        formBox.setAlignment(Pos.CENTER_LEFT);

        VBox inputBlock = new VBox(8);
        inputBlock.getChildren().addAll(
            JavaFXTheme.createFieldLabel("Email hoặc Tên đăng nhập", true),
            txtIdentity
        );
        txtIdentity.setPromptText("Nhập email đã đăng ký...");
        txtIdentity.textProperty().addListener((obs, oldVal, newVal) -> {
            JavaFXTheme.clearError(txtIdentity);
            lblStatus.setText("");
        });
        txtIdentity.setOnAction(e -> handleResetPassword());

        // Thẻ ghi chú bảo mật BCrypt + Jakarta Mail chuẩn S01c Figma
        HBox infoNoteCard = new HBox(10);
        infoNoteCard.setAlignment(Pos.CENTER_LEFT);
        infoNoteCard.getStyleClass().add("info-note-card");
        StackPane shieldIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SHIELD, 18, JavaFXTheme.IconTone.ACCENT);
        Label lblSecurityNote = new Label("Mật khẩu mới được mã hóa BCrypt & gửi tự động qua Jakarta Mail.");
        lblSecurityNote.setWrapText(true);
        lblSecurityNote.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-secondary;");
        HBox.setHgrow(lblSecurityNote, Priority.ALWAYS);
        infoNoteCard.getChildren().addAll(shieldIcon, lblSecurityNote);

        // Loading bar (ẩn ban đầu)
        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressBar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
        progressBar.getStyleClass().add("indeterminate-bar");
        progressBar.setVisible(false);
        progressBar.setManaged(false);

        lblStatus.getStyleClass().add("status-message");
        lblStatus.setWrapText(true);
        lblStatus.setVisible(false);
        lblStatus.setManaged(false);
        lblStatus.textProperty().addListener((obs, ov, nv) -> {
            boolean show = nv != null && !nv.isBlank();
            lblStatus.setVisible(show);
            lblStatus.setManaged(show);
        });

        // CTA Button
        btnSend.getStyleClass().add("btn-primary");
        btnSend.setMaxWidth(Double.MAX_VALUE);
        JavaFXTheme.applyTactileButton(btnSend);
        btnSend.setOnAction(e -> handleResetPassword());

        // Footer Back to Login Link với icon vector chevron-left
        HBox footerBox = new HBox(4);
        footerBox.setAlignment(Pos.CENTER);

        Hyperlink lblBack = new Hyperlink("Quay lại Đăng nhập");
        lblBack.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHEVRON_LEFT, 14, JavaFXTheme.IconTone.ACCENT));
        lblBack.setGraphicTextGap(4);
        lblBack.getStyleClass().add("link-action");
        lblBack.setStyle("-fx-font-weight: bold;");
        lblBack.setOnAction(e -> {
            if (onNavigateToLogin != null) {
                onNavigateToLogin.run();
            }
        });

        footerBox.getChildren().add(lblBack);

        formBox.getChildren().addAll(inputBlock, infoNoteCard, progressBar, lblStatus, btnSend, footerBox);
        card.getChildren().addAll(headerBox, formBox);

        root.getChildren().add(card);
    }

    private void handleResetPassword() {
        String identity = txtIdentity.getText().trim();
        if (identity.isEmpty()) {
            JavaFXTheme.shakeNode(txtIdentity);
            txtIdentity.requestFocus();
            return;
        }

        btnSend.setDisable(true);
        btnSend.setText("Đang gửi yêu cầu...");
        progressBar.setVisible(true);
        progressBar.setManaged(true);
        lblStatus.setText("Đang khởi tạo mật khẩu ngẫu nhiên và gửi tới hộp thư...");
        lblStatus.getStyleClass().removeAll("status-success", "status-error");

        api.forgotPassword(identity).whenComplete((msg, ex) -> Platform.runLater(() -> {
            btnSend.setDisable(false);
            btnSend.setText("Gửi mật khẩu ngẫu nhiên qua Email");
            progressBar.setVisible(false);
            progressBar.setManaged(false);

            if (ex != null) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                lblStatus.setText("✕ " + cause.getMessage());
                lblStatus.getStyleClass().setAll("status-message", "status-error");
                return;
            }

            lblStatus.setText("✓ " + msg);
            lblStatus.getStyleClass().setAll("status-message", "status-success");

            JavaFXTheme.showInfoAlert(
                root.getScene() != null ? root.getScene().getWindow() : null,
                "Gửi Email Thành công",
                "Đã cấp lại mật khẩu qua Email",
                msg + "\nBạn có thể quay lại màn hình Đăng nhập để truy cập tài khoản."
            );
        }));
    }
}

