package admin.presentation;

import admin.network.AdminServiceClient;

import java.util.List;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

final class UserFriendsDialog extends Dialog<Void>
{
    private static final String DELETED_TEXT = "Tài khoản đã xóa không còn danh sách bạn bè hiện tại.";

    private final AdminAsync.Latest load;

    UserFriendsDialog(Node owner, AdminServiceClient service, UserRow user)
    {
        setTitle("Danh sách bạn bè");
        setHeaderText(user.username() + " · Bạn bè hiện tại");
        AdminDialogs.prepare(this, owner);
        TableView<UserRow> table = new TableView<>();
        AdminTableSupport.prepare(table, "user-friends-table", "Bạn bè hiện tại của người dùng",
                "Người dùng chưa có bạn bè hiện tại.");
        table.getColumns().setAll(List.of(
                AdminTableSupport.column("Tên đăng nhập", UserRow::username, 170, value -> value),
                AdminTableSupport.column("Họ tên", UserRow::fullName, 190, value -> value),
                AdminTableSupport.column("Trực tuyến", row -> row.online() ? "Online" : "Offline",
                        110, value -> value),
                AdminTableSupport.column("Tài khoản", UserRow::status, 110, UserRow.Status::label)));
        Label count = new Label();
        count.setId("user-friends-count");
        count.getStyleClass().add("muted");
        Label error = new Label();
        error.setId("user-friends-error");
        error.getStyleClass().add("validation-message");
        error.setWrapText(true);
        AdminTableSupport.showError(error, null);
        Label note = new Label("Không tính bạn đã xóa; bạn bị khóa vẫn được giữ.");
        note.setWrapText(true);
        note.getStyleClass().add("muted");
        VBox body = new VBox(12, count, error, table, note);
        body.getStyleClass().add("admin-data-view");
        VBox.setVgrow(table, Priority.ALWAYS);
        getDialogPane().setId("user-friends-dialog");
        getDialogPane().setPrefWidth(720);
        getDialogPane().setContent(body);
        getDialogPane().getButtonTypes().add(new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
        setResultConverter(button -> null);

        load = new AdminAsync.Latest(body);
        setOnHidden(event -> load.cancel());
        setOnShown(event ->
        {
            if (user.status() == UserRow.Status.DELETED)
            {
                count.setText("0 bạn bè");
                ((Label) table.getPlaceholder()).setText(DELETED_TEXT);
                note.setText(DELETED_TEXT);
                return;
            }
            count.setText("Đang tải…");
            load.run(() -> service.userFriends(user.id())
                            .thenApply(list -> AdminRows.map(list, UserRow::from)),
                    friends ->
                    {
                        table.setItems(FXCollections.observableArrayList(friends));
                        table.sort();
                        count.setText(friends.size() + " bạn bè");
                    },
                    message ->
                    {
                        table.getItems().clear();
                        AdminTableSupport.showError(error, message);
                        count.setText("Không tải được dữ liệu");
                    });
        });
    }
}
