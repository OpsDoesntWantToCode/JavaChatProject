package user;

import java.util.Objects;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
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
        root.setPadding(new Insets(16));
        root.setAlignment(Pos.CENTER);

        // Thẻ Card trung tâm — Bo góc thanh lịch 14px, nền Obsidian Dark
        VBox card = new VBox(22);
        card.getStyleClass().add("auth-card");
        card.setMaxWidth(460);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setAlignment(Pos.CENTER);

        // 1. Header căn giữa chuẩn mực
        VBox headerBox = new VBox(8);
        headerBox.setAlignment(Pos.CENTER);

        Label lblTitle = new Label("Chào mừng trở lại!");
        lblTitle.getStyleClass().add("header-title");

        Label lblSub = new Label("Rất vui được gặp lại bạn một lần nữa!");
        lblSub.getStyleClass().add("header-subtitle");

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
        txtUsername.textProperty().addListener((obs, oldVal, newVal) -> JavaFXTheme.clearError(txtUsername));
        txtUsername.setOnAction(e -> handleLogin());
        passWrapper.getPasswordField().setOnAction(e -> handleLogin());
        passWrapper.getTextField().setOnAction(e -> handleLogin());

        // Password với nút con mắt ẩn/hiện mật khẩu
        VBox passBox = new VBox(8);
        Label lblForgot = new Label("Quên mật khẩu?");
        lblForgot.getStyleClass().add("link-action");
        lblForgot.setOnMouseClicked(e -> {
            if (onNavigateToForgotPassword != null) {
                onNavigateToForgotPassword.run();
            }
        });

        passBox.getChildren().addAll(
            JavaFXTheme.createFieldLabel("Mật khẩu", true),
            passWrapper.getContainer(),
            lblForgot
        );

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

        Label lblRegister = new Label("Đăng ký");
        lblRegister.getStyleClass().add("link-action");
        lblRegister.setOnMouseClicked(e -> {
            if (onNavigateToRegister != null) {
                onNavigateToRegister.run();
            }
        });

        footerBox.getChildren().addAll(lblNeed, lblRegister);

        formBox.getChildren().addAll(userBox, passBox, btnLogin, footerBox);
        card.getChildren().addAll(headerBox, formBox);

        root.getChildren().add(card);
    }

    private void handleLogin() {
        String user = txtUsername.getText().trim();
        String pass = passWrapper.getText();

        if (user.isEmpty()) {
            JavaFXTheme.shakeNode(txtUsername);
            txtUsername.requestFocus();
            return;
        }
        if (pass.isEmpty()) {
            JavaFXTheme.shakeNode(passWrapper.getContainer());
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
                JavaFXTheme.showInfoAlert(
                        root.getScene() != null ? root.getScene().getWindow() : null,
                        "Đăng nhập thất bại",
                        null,
                        cause.getMessage());
                return;
            }
            passWrapper.clear();
            if (onLoginSuccess != null) {
                onLoginSuccess.accept(loggedInUser);
            }
        }));
    }
}
