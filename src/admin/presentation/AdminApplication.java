package admin.presentation;

import admin.network.AdminConnectionListener;
import admin.network.AdminServiceClient;
import admin.network.AdminSocketClient;

import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import javafx.stage.Window;
import shared.ClientConfig;
import shared.dto.AccountLockedPushDTO;
import shared.dto.UserDTO;

/**
 * Điều phối Admin Client: một Stage, một socket và một facade cho cả lần chạy; đổi root giữa
 * {@link AdminLoginDialog} và {@link AdminMainView}. Khởi chạy qua {@link AdminLauncher}.
 */
public final class AdminApplication extends Application {
    private Stage stage;
    private Scene scene;
    private AdminSocketClient socket;
    private AdminServiceClient service;
    private AdminLoginDialog login;
    private UserDTO currentAdmin;
    private String lastUsername;

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        ClientConfig config;
        try {
            config = ClientConfig.load();
        } catch (IllegalArgumentException | UncheckedIOException ex) {
            new Alert(Alert.AlertType.ERROR, "Cấu hình máy chủ không hợp lệ: " + ex.getMessage()).showAndWait();
            Platform.exit();
            return;
        }
        socket = new AdminSocketClient(config);
        service = new AdminServiceClient(socket);
        socket.setListener(new AdminConnectionListener() {
            @Override
            public void onAccountLocked(AccountLockedPushDTO dto) {
                String text = dto == null || dto.message() == null || dto.message().isBlank()
                        ? "Tài khoản của bạn đã bị khóa." : dto.message();
                Platform.runLater(() -> showLogin(text));
            }

            @Override
            public void onConnectionLost(String message) {
                Platform.runLater(() -> showLogin(message));
            }
        });

        login = new AdminLoginDialog(service, config.host() + ":" + config.port(), this::onLoginSuccess);
        scene = new Scene(login, 1000, 700);
        URL stylesheet = Objects.requireNonNull(
                AdminApplication.class.getResource("/admin/admin.css"),
                "Không tìm thấy tài nguyên /admin/admin.css");
        scene.getStylesheets().add(stylesheet.toExternalForm());
        stage.setTitle("Java Chat System — Admin");
        stage.setMinWidth(1000);
        stage.setMinHeight(700);
        stage.setScene(scene);
        stage.show();
    }

    private void onLoginSuccess(UserDTO admin) {
        currentAdmin = admin;
        lastUsername = admin.username();
        scene.setRoot(new AdminMainView(admin, service, this::logout));
    }

    private void logout() {
        scene.getRoot().setDisable(true);
        service.logout().whenComplete((ignored, error) ->
                Platform.runLater(() -> showLogin("Bạn đã đăng xuất.")));
    }

    /** Về màn đăng nhập (FX thread): đóng cửa sổ con, ngắt socket, giữ sẵn username. */
    private void showLogin(String message) {
        if (scene.getRoot() == login) {
            login.reset(lastUsername, message);
            return;
        }
        for (Window window : new ArrayList<>(Window.getWindows())) {
            if (window instanceof Stage child && child != stage && child.getOwner() == stage) {
                child.close();
            }
        }
        socket.disconnect();
        scene.setRoot(login);
        login.reset(lastUsername, message);
        currentAdmin = null;
    }

    @Override
    public void stop() {
        if (socket == null) {
            return;
        }
        try {
            service.logout().get(2, TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // đăng xuất là best-effort khi đóng cửa sổ
        } finally {
            socket.close();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
