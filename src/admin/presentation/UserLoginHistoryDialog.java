package admin.presentation;

import admin.network.AdminServiceClient;

import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;

final class UserLoginHistoryDialog extends Dialog<Void>
{
    UserLoginHistoryDialog(Node owner, AdminServiceClient service, UserRow user)
    {
        setTitle("Lịch sử đăng nhập người dùng");
        setHeaderText(user.username() + " · Lịch sử đăng nhập");
        AdminDialogs.prepare(this, owner);
        GlobalLoginHistoryView view = new GlobalLoginHistoryView(service, user.id());
        getDialogPane().setId("user-login-history-dialog");
        getDialogPane().setPrefWidth(720);
        getDialogPane().setContent(view);
        getDialogPane().getButtonTypes().add(new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
        setResultConverter(button -> null);
        setOnShown(event -> view.reload());
        setOnHidden(event -> view.deactivate());
    }
}
