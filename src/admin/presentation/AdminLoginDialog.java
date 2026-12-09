package admin.presentation;

import admin.network.AdminClientException;
import admin.network.AdminServiceClient;

import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import shared.dto.UserDTO;

/** Màn đăng nhập quản trị: thẻ căn giữa, dùng chung một Stage với {@link AdminMainView}. */
public final class AdminLoginDialog extends StackPane {
    private final AdminServiceClient service;
    private final Consumer<UserDTO> onSuccess;
    private final TextField username = new TextField();
    private final PasswordField password = new PasswordField();
    private final Label message = new Label();
    private final Button submit = new Button("Đăng nhập");

    public AdminLoginDialog(AdminServiceClient service, String serverLabel, Consumer<UserDTO> onSuccess) {
        this.service = java.util.Objects.requireNonNull(service);
        this.onSuccess = java.util.Objects.requireNonNull(onSuccess);
        getStyleClass().addAll("admin-root", "login-root");
        setId("admin-login");

        Label brand = new Label("JAVA CHAT SYSTEM");
        brand.getStyleClass().add("breadcrumb");
        Label title = new Label("Đăng nhập quản trị");
        title.getStyleClass().add("login-title");
        Label description = new Label("Chỉ tài khoản có quyền quản trị mới truy cập được phân hệ này.");
        description.getStyleClass().add("page-description");
        description.setWrapText(true);

        username.setId("login-username");
        password.setId("login-password");
        message.setId("login-message");
        message.getStyleClass().add("validation-message");
        message.setWrapText(true);
        message.setVisible(false);
        message.managedProperty().bind(message.visibleProperty());
        submit.setId("login-button");
        submit.getStyleClass().add("primary-button");
        submit.setDefaultButton(true);
        submit.setMaxWidth(Double.MAX_VALUE);
        Label server = new Label("Máy chủ: " + serverLabel);
        server.setId("login-server");
        server.getStyleClass().add("muted");

        VBox card = new VBox(14, brand, title, description,
                new VBox(6, new Label("Tên đăng nhập"), username),
                new VBox(6, new Label("Mật khẩu"), password),
                message, submit, server);
        card.getStyleClass().add("login-card");
        card.setMaxWidth(400);
        card.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        setAlignment(Pos.CENTER);
        getChildren().add(card);

        submit.setOnAction(e -> submit());
        username.setOnAction(e -> submit());
        password.setOnAction(e -> submit());
    }

    /** Dùng lại cùng đối tượng khi quay về màn đăng nhập. */
    public void reset(String lastUsername, String notice) {
        if (lastUsername != null) {
            username.setText(lastUsername);
        }
        password.clear();
        setBusy(false);
        showMessage(notice);
        if (lastUsername != null && !lastUsername.isBlank()) {
            password.requestFocus();
        } else {
            username.requestFocus();
        }
    }

    private void submit() {
        if (submit.isDisable()) {
            return;
        }
        String user = username.getText() == null ? "" : username.getText().strip();
        String pass = password.getText() == null ? "" : password.getText();
        if (user.isEmpty()) {
            showMessage("Vui lòng nhập tên đăng nhập.");
            username.requestFocus();
            return;
        }
        if (pass.isEmpty()) {
            showMessage("Vui lòng nhập mật khẩu.");
            password.requestFocus();
            return;
        }
        showMessage(null);
        setBusy(true);
        service.login(user, pass).whenComplete((admin, error) -> Platform.runLater(() -> {
            password.clear();
            setBusy(false);
            if (error == null) {
                onSuccess.accept(admin);
                return;
            }
            Throwable cause = error instanceof java.util.concurrent.CompletionException && error.getCause() != null
                    ? error.getCause() : error;
            showMessage(cause instanceof AdminClientException
                    ? cause.getMessage() : "Không thể đăng nhập lúc này.");
            password.requestFocus();
        }));
    }

    private void setBusy(boolean busy) {
        username.setDisable(busy);
        password.setDisable(busy);
        submit.setDisable(busy);
        submit.setText(busy ? "Đang đăng nhập…" : "Đăng nhập");
    }

    private void showMessage(String text) {
        boolean has = text != null && !text.isBlank();
        message.setText(has ? text : "");
        message.setVisible(has);
    }
}
