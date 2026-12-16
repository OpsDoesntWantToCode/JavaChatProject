package user.presentation;

import user.network.UserServiceClient;
import user.network.UserSocketClient;

import javafx.animation.FadeTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import shared.ClientConfig;
import shared.dto.UserDTO;
import java.io.UncheckedIOException;

/**
 * Ứng dụng JavaFX chính thức cho phân hệ User (Minh phụ trách)
 * Chuẩn thiết kế Centered Card sang trọng (như Telegram Desktop, Discord, Zalo):
 * - Thẻ Đăng nhập / Đăng ký luôn căn giữa màn hình ở mọi kích thước.
 * - Nền Ambient Canvas Obsidian tối giản với quầng sáng mềm (Subtle Glow).
 * - 100% Vector & CSS: Không bể hạt, không răng cưa, sắc nét tuyệt đối trên mọi độ phân giải.
 */
public class UserLoginApp extends Application {

    private Stage primaryStage;
    private Scene scene;
    private BorderPane authShell;
    private CustomTitleBar authTitleBar;
    private StackPane masterRoot;
    private StackPane formContainer;

    private UserSocketClient socketClient;
    private UserServiceClient api;

    private UserLoginView loginView;
    private UserRegisterView registerView;
    private UserForgotPasswordView forgotPasswordView;
    private UserMainWorkspace mainWorkspace;

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        ClientConfig config;
        try {
            config = ClientConfig.load();
        } catch (IllegalArgumentException | UncheckedIOException ex) {
            new Alert(Alert.AlertType.ERROR, "Cấu hình máy chủ không hợp lệ: " + ex.getMessage()).showAndWait();
            Platform.exit();
            return;
        }
        this.socketClient = new UserSocketClient(config);
        this.api = new UserServiceClient(socketClient);

        stage.initStyle(StageStyle.UNDECORATED);
        stage.setTitle("Java Chat System — User Portal (JavaFX 21)");

        // Khởi tạo các Views với Navigation Callbacks
        loginView = new UserLoginView(api, this::showRegisterView, this::showForgotPasswordView, this::showMainWorkspace);
        registerView = new UserRegisterView(api, this::showLoginView);
        forgotPasswordView = new UserForgotPasswordView(api, this::showLoginView);

        stage.setOnCloseRequest(e -> shutdownSocket());

        // Khởi tạo khung chứa chính (Master Shell)
        masterRoot = new StackPane();
        masterRoot.getStyleClass().add("ambient-canvas");
        masterRoot.setAlignment(Pos.CENTER);

        // Form Container luôn căn giữa tuyệt đối (padding do từng view quản lý đồng nhất)
        formContainer = new StackPane();
        formContainer.setAlignment(Pos.CENTER);
        formContainer.setPadding(Insets.EMPTY);

        // Đặt LoginView vào formContainer ban đầu
        formContainer.getChildren().add(loginView.getView());
        masterRoot.getChildren().add(formContainer);

        // Shell chứa Custom Title Bar cho phân hệ Auth
        authTitleBar = new CustomTitleBar(stage, "Java Chat System — Cổng đăng nhập", null);
        authShell = new BorderPane();
        authShell.getStyleClass().add("ambient-canvas");
        authShell.setTop(authTitleBar);
        authShell.setCenter(masterRoot);

        // Khởi tạo Scene ban đầu bố cục Split 2 cột Mây & Chàm (820 x 540)
        scene = new Scene(authShell, 820, 540);

        // Nạp stylesheet CSS chính thức của hệ thống (theme.css)
        java.net.URL cssUrl = getClass().getResource("/user/theme.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        } else {
            java.util.logging.Logger.getLogger(UserLoginApp.class.getName())
                    .warning("Không tìm thấy tài nguyên /user/theme.css trong classpath.");
        }
        JavaFXTheme.applySavedTheme(scene);

        stage.setScene(scene);
        stage.setMinWidth(520);
        stage.setMinHeight(500);
        stage.centerOnScreen();

        // Gắn tính năng kéo giãn mép cửa sổ Undecorated chuẩn ngành
        WindowResizeHelper.attach(stage, scene);

        stage.show();
    }

    private void showRegisterView() {
        switchViewSmooth(registerView.getView(), 760, 720);
    }

    private void showLoginView() {
        if (scene.getRoot() != authShell) {
            primaryStage.getProperties().put("custom_maximized", Boolean.FALSE);
            scene.setRoot(authShell);
            primaryStage.setTitle("Java Chat System — User Portal (JavaFX 21)");
            primaryStage.setMinWidth(520);
            primaryStage.setMinHeight(500);
            primaryStage.setWidth(820);
            primaryStage.setHeight(540);
            primaryStage.centerOnScreen();
        }
        switchViewSmooth(loginView.getView(), 820, 540);
    }

    private void showForgotPasswordView() {
        switchViewSmooth(forgotPasswordView.getView(), 540, 580);
    }

    /**
     * Chuyển sang Khung Không gian Làm việc Chính (UserMainWorkspace — Task U3)
     * Kích thước chuẩn 1000x700 responsive theo quy chuẩn đồ án
     */
    private void showMainWorkspace(UserDTO user) {
        primaryStage.getProperties().put("custom_maximized", Boolean.FALSE);
        mainWorkspace = new UserMainWorkspace(primaryStage, user, socketClient, api, this::handleLogout);
        mainWorkspace.setOpacity(0.0);

        scene.setRoot(mainWorkspace);
        JavaFXTheme.applySavedTheme(scene);
        primaryStage.setTitle("Java Chat System — Không gian làm việc (@" + user.username() + ")");
        primaryStage.setMinWidth(960);
        primaryStage.setMinHeight(640);
        primaryStage.setWidth(1080);
        primaryStage.setHeight(720);
        primaryStage.centerOnScreen();

        FadeTransition fadeIn = new FadeTransition(Duration.millis(180), mainWorkspace);
        fadeIn.setFromValue(0.0);
        fadeIn.setToValue(1.0);
        fadeIn.play();
    }

    private void handleLogout() {
        socketClient.setPushListener(null);
        api.logout().whenComplete((v, ex) -> Platform.runLater(() -> {
            mainWorkspace = null;
            showLoginView();
        }));
    }

    private void shutdownSocket() {
        if (socketClient != null) {
            socketClient.setPushListener(null);
            socketClient.close();
        }
    }

    @Override
    public void stop() {
        shutdownSocket();
    }

    /**
     * Chuyển cảnh mượt mà Fade & Slide (120ms - 60fps) bên trong formContainer
     */
    private void switchViewSmooth(Parent newView, double targetWidth, double targetHeight) {
        Node oldView = formContainer.getChildren().isEmpty() ? null : formContainer.getChildren().get(0);

        if (oldView == null) {
            formContainer.getChildren().setAll(newView);
            return;
        }

        // 1. Fade out view cũ
        FadeTransition fadeOut = new FadeTransition(Duration.millis(90), oldView);
        fadeOut.setFromValue(1.0);
        fadeOut.setToValue(0.1);
        fadeOut.setOnFinished(e -> {
            formContainer.getChildren().setAll(newView);

            // Chỉ thay đổi kích thước stage nếu không ở chế độ Maximize hoặc Fullscreen
            Boolean customMax = (Boolean) primaryStage.getProperties().get("custom_maximized");
            boolean isMax = (customMax != null && customMax) || primaryStage.isMaximized() || primaryStage.isFullScreen();
            if (!isMax) {
                primaryStage.setWidth(targetWidth);
                primaryStage.setHeight(targetHeight);
            }

            // 2. Slide nhẹ và Fade in view mới
            newView.setOpacity(0.0);
            newView.setTranslateY(10);

            FadeTransition fadeIn = new FadeTransition(Duration.millis(110), newView);
            fadeIn.setFromValue(0.0);
            fadeIn.setToValue(1.0);

            TranslateTransition slideIn = new TranslateTransition(Duration.millis(110), newView);
            slideIn.setFromY(10);
            slideIn.setToY(0);

            fadeIn.play();
            slideIn.play();
        });
        fadeOut.play();
    }

    public static void main(String[] args) {
        System.setProperty("prism.lcdtext", "true");
        System.setProperty("prism.text", "native");
        launch(args);
    }
}
