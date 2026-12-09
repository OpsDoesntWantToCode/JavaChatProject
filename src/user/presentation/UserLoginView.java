package user.presentation;

import user.network.UserServiceClient;

import java.util.Objects;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import shared.dto.UserDTO;

/**
 * Giao diện Đăng nhập JavaFX — UserLoginView
 * Phong cách: Modern Obsidian Dark Surface (Thẻ Card bo góc 14px, Nút con mắt ẩn/hiện mật khẩu)
 */
public class UserLoginView {

    private final StackPane root = new StackPane();
    private final TextField txtUsername = new TextField();
    private final JavaFXTheme.PasswordFieldWrapper passWrapper =
        new JavaFXTheme.PasswordFieldWrapper("", "Nhập mật khẩu của bạn...");
    private final HBox errorBanner = new HBox(8);
    private final Label lblInlineError = new Label();
    private final Button btnLogin = new Button("Đăng nhập");

    private final UserServiceClient api;
    private final Runnable onNavigateToRegister;
    private final Runnable onNavigateToForgotPassword;
    private final Consumer<UserDTO> onLoginSuccess;

    public UserLoginView(
            UserServiceClient api,
            Runnable onNavigateToRegister,
            Runnable onNavigateToForgotPassword,
            Consumer<UserDTO> onLoginSuccess) {
        this.api = Objects.requireNonNull(api, "api");
        this.onNavigateToRegister = onNavigateToRegister;
        this.onNavigateToForgotPassword = onNavigateToForgotPassword;
        this.onLoginSuccess = onLoginSuccess;
        initUI();
    }

    public Parent getView() {
        return root;
    }

    private void initUI() {
        root.getStyleClass().add("ambient-canvas");
        root.setPadding(new Insets(16));
        root.setAlignment(Pos.CENTER);

        // Thẻ Split 2 cột Mây & Chàm (Trái: giới thiệu + bong bóng mẫu; Phải: form đăng nhập)
        HBox splitCard = new HBox(0);
        splitCard.getStyleClass().add("island-panel");
        splitCard.setPadding(new Insets(1));
        splitCard.setMaxWidth(760);
        splitCard.setMaxHeight(Region.USE_PREF_SIZE);

        // Cột trái: Brand & Preview (ẩn tự động khi cửa sổ < 680px theo chuẩn S07 Min-Size)
        VBox brandCol = new VBox(18);
        brandCol.getStyleClass().add("split-login-brand");
        brandCol.setPrefWidth(320);
        brandCol.setMinWidth(280);
        brandCol.setPadding(new Insets(32, 28, 32, 28));
        brandCol.setAlignment(Pos.TOP_LEFT);

        HBox brandHeader = new HBox(10);
        brandHeader.setAlignment(Pos.CENTER_LEFT);
        StackPane brandLogoBadge = new StackPane(
                JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 16, JavaFXTheme.IconTone.ON_ACCENT));
        brandLogoBadge.setPrefSize(32, 32);
        brandLogoBadge.setMinSize(32, 32);
        brandLogoBadge.setMaxSize(32, 32);
        brandLogoBadge.setStyle("-fx-background-color: -accent-primary; -fx-background-radius: 8px;");
        Label lblBrandTitle = new Label("Java Chat System");
        lblBrandTitle.setStyle("-fx-font-size: 15.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        brandHeader.getChildren().addAll(brandLogoBadge, lblBrandTitle);

        Label lblHeadline = new Label("Nhắn tin nhẹ nhàng,\nrõ mạch chuyện mỗi ngày.");
        lblHeadline.setWrapText(true);
        lblHeadline.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Label lblDesc = new Label(
                "Trò chuyện thời gian thực qua TCP Socket, hỗ trợ gửi ảnh sắc nét, trích dẫn câu trả lời, nhóm mã hóa AES-GCM và trợ lý AI.");
        lblDesc.setWrapText(true);
        lblDesc.setStyle("-fx-font-size: 12.5px; -fx-text-fill: -text-muted; -fx-line-spacing: 2px;");

        Region brandSpacer = new Region();
        VBox.setVgrow(brandSpacer, Priority.ALWAYS);

        VBox previewCard = new VBox(8);
        previewCard.setPadding(new Insets(12));
        previewCard.setStyle("-fx-background-color: -bg-elevated; -fx-border-color: -border-subtle; -fx-border-radius: 12px; -fx-background-radius: 12px;");
        Label msgIn = new Label("Chiều nay ghé quán cũ nha");
        msgIn.setStyle("-fx-background-color: -bubble-in; -fx-border-color: -bubble-in-border; -fx-border-radius: 12px 12px 12px 3px; -fx-text-fill: -text-normal; -fx-padding: 7 12; -fx-background-radius: 12px 12px 12px 3px; -fx-font-size: 12px;");
        HBox outRow = new HBox(new Region());
        HBox.setHgrow(outRow.getChildren().get(0), Priority.ALWAYS);
        Label msgOut = new Label("Ok cậu, 3h mình có mặt liền");
        msgOut.setStyle("-fx-background-color: -bubble-out; -fx-text-fill: -bubble-out-text; -fx-padding: 7 12; -fx-background-radius: 12px 12px 3px 12px; -fx-font-size: 12px;");
        outRow.getChildren().add(msgOut);
        previewCard.getChildren().addAll(msgIn, outRow);

        brandCol.getChildren().addAll(brandHeader, lblHeadline, lblDesc, brandSpacer, previewCard);

        root.widthProperty().addListener((obs, ov, w) -> {
            boolean showBrand = w.doubleValue() <= 0 || w.doubleValue() >= 660;
            brandCol.setVisible(showBrand);
            brandCol.setManaged(showBrand);
        });

        // Cột phải: Form đăng nhập
        VBox formCol = new VBox(20);
        formCol.setPadding(new Insets(32, 36, 32, 36));
        formCol.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(formCol, Priority.ALWAYS);

        VBox headerBox = new VBox(6);
        headerBox.setAlignment(Pos.CENTER_LEFT);

        Label lblTitle = new Label("Đăng nhập");
        lblTitle.getStyleClass().add("header-title");

        Label lblSub = new Label("Đăng nhập để tiếp tục các cuộc trò chuyện của bạn.");
        lblSub.getStyleClass().add("header-subtitle");
        lblSub.setWrapText(true);

        headerBox.getChildren().addAll(lblTitle, lblSub);

        // 2. Form Fields
        VBox formBox = new VBox(16);
        formBox.setAlignment(Pos.CENTER_LEFT);

        // Username
        VBox userBox = new VBox(8);
        userBox.getChildren().addAll(
            JavaFXTheme.createFieldLabel("Tên đăng nhập", true),
            txtUsername
        );
        txtUsername.setPromptText("Nhập tên đăng nhập...");
        txtUsername.textProperty().addListener((obs, oldVal, newVal) -> {
            JavaFXTheme.clearError(txtUsername);
            clearInlineError();
        });
        passWrapper.getPasswordField().textProperty().addListener((obs, o, n) -> clearInlineError());
        passWrapper.getTextField().textProperty().addListener((obs, o, n) -> clearInlineError());
        txtUsername.setOnAction(e -> handleLogin());
        passWrapper.getPasswordField().setOnAction(e -> handleLogin());
        passWrapper.getTextField().setOnAction(e -> handleLogin());

        // Password với nút con mắt ẩn/hiện mật khẩu
        VBox passBox = new VBox(8);
        Hyperlink lblForgot = new Hyperlink("Quên mật khẩu?");
        lblForgot.getStyleClass().add("link-action");
        lblForgot.setOnAction(e -> {
            if (onNavigateToForgotPassword != null) {
                onNavigateToForgotPassword.run();
            }
        });

        passBox.getChildren().addAll(
            JavaFXTheme.createFieldLabel("Mật khẩu", true),
            passWrapper.getContainer(),
            lblForgot
        );

        txtUsername.setId("e2e-login-username");
        passWrapper.getPasswordField().setId("e2e-login-password");
        lblInlineError.setId("e2e-login-error");
        btnLogin.setId("e2e-login-submit");

        // Banner lỗi nội tuyến (không dùng dialog popup làm gián đoạn thao tác)
        errorBanner.getStyleClass().add("inline-error-banner");
        errorBanner.setAlignment(Pos.CENTER_LEFT);
        StackPane errIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_REPORT, 16, JavaFXTheme.IconTone.DANGER);
        lblInlineError.setWrapText(true);
        lblInlineError.setStyle("-fx-text-fill: -status-danger; -fx-font-size: 12.5px; -fx-font-weight: 600;");
        HBox.setHgrow(lblInlineError, Priority.ALWAYS);
        errorBanner.getChildren().addAll(errIcon, lblInlineError);
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);

        // CTA Button
        btnLogin.getStyleClass().add("btn-primary");
        btnLogin.setMaxWidth(Double.MAX_VALUE);
        JavaFXTheme.applyTactileButton(btnLogin);
        btnLogin.setOnAction(e -> handleLogin());

        // Footer Register Link
        HBox footerBox = new HBox(4);
        footerBox.setAlignment(Pos.CENTER_LEFT);

        Label lblNeed = new Label("Cần một tài khoản? ");
        lblNeed.getStyleClass().add("text-muted");

        Hyperlink lblRegister = new Hyperlink("Đăng ký ngay");
        lblRegister.getStyleClass().add("link-action");
        lblRegister.setStyle("-fx-font-weight: bold;");
        lblRegister.setOnAction(e -> {
            if (onNavigateToRegister != null) {
                onNavigateToRegister.run();
            }
        });

        footerBox.getChildren().addAll(lblNeed, lblRegister);

        formBox.getChildren().addAll(userBox, passBox, errorBanner, btnLogin, footerBox);
        formCol.getChildren().addAll(headerBox, formBox);
        splitCard.getChildren().addAll(brandCol, formCol);

        root.getChildren().add(splitCard);
    }

    private void showInlineError(String message) {
        String text = (message != null && !message.isBlank()) ? message : "Đăng nhập thất bại. Vui lòng thử lại.";
        lblInlineError.setText(text);
        errorBanner.setVisible(true);
        errorBanner.setManaged(true);
        JavaFXTheme.shakeNode(errorBanner);
    }

    private void clearInlineError() {
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
        lblInlineError.setText("");
    }

    void showInlineErrorForPreview(String message) {
        showInlineError(message);
    }

    private void handleLogin() {
        clearInlineError();
        String user = txtUsername.getText().trim();
        String pass = passWrapper.getText();

        if (user.isEmpty()) {
            JavaFXTheme.shakeNode(txtUsername);
            showInlineError("Vui lòng nhập tên đăng nhập.");
            txtUsername.requestFocus();
            return;
        }
        if (pass.isEmpty()) {
            JavaFXTheme.shakeNode(passWrapper.getContainer());
            showInlineError("Vui lòng nhập mật khẩu.");
            passWrapper.requestFocus();
            return;
        }

        btnLogin.setDisable(true);
        btnLogin.setText("Đang đăng nhập...");

        api.login(user, pass).whenComplete((loggedInUser, ex) -> Platform.runLater(() -> {
            btnLogin.setDisable(false);
            btnLogin.setText("Đăng nhập");
            if (ex != null) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                showInlineError(cause.getMessage());
                return;
            }
            clearInlineError();
            passWrapper.clear();
            if (onLoginSuccess != null) {
                onLoginSuccess.accept(loggedInUser);
            }
        }));
    }
}
