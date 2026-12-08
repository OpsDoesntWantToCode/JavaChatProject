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

/** Chi tiết A5: vai trò trong nhóm độc lập với quyền quản trị hệ thống. */
final class GroupDetailDialog extends Dialog<Void>
{
    private final AdminAsync.Latest load;

    GroupDetailDialog(Node owner, AdminServiceClient service, AdminRows.GroupRow group)
    {
        setTitle("Chi tiết nhóm chat");
        setHeaderText(group.name());
        AdminDialogs.prepare(this, owner);
        Label metadata = new Label("Đang tải…");
        metadata.setId("group-metadata");
        metadata.setWrapText(true);
        metadata.getStyleClass().add("muted");
        Label error = new Label();
        error.setId("group-detail-error");
        error.getStyleClass().add("validation-message");
        error.setWrapText(true);
        AdminTableSupport.showError(error, null);
        TableView<AdminRows.MemberRow> members = new TableView<>();
        AdminTableSupport.prepare(members, "group-members-table", "Thành viên nhóm " + group.name(),
                "Nhóm chưa có thành viên.");
        members.setMinHeight(120);
        members.setPrefHeight(200);
        members.getColumns().setAll(List.of(
                AdminTableSupport.column("Tên đăng nhập", AdminRows.MemberRow::username, 150, value -> value),
                AdminTableSupport.column("Họ tên", AdminRows.MemberRow::fullName, 190, value -> value),
                AdminTableSupport.column("Vai trò nhóm", row -> row.admin() ? "Admin nhóm" : "Thành viên",
                        110, value -> value),
                AdminTableSupport.column("Trực tuyến", row -> row.online() ? "Online" : "Offline",
                        100, value -> value),
                AdminTableSupport.column("Ngày tham gia", AdminRows.MemberRow::joinedAt, 140,
                        AdminFormat::dateTime)));
        TableView<AdminRows.MemberRow> admins = new TableView<>();
        AdminTableSupport.prepare(admins, "group-admins-table", "Admin nhóm " + group.name(),
                "Nhóm chưa có Admin.");
        admins.setMinHeight(100);
        admins.setPrefHeight(124);
        admins.getColumns().setAll(List.of(
                AdminTableSupport.column("Tên đăng nhập", AdminRows.MemberRow::username, 200, value -> value),
                AdminTableSupport.column("Họ tên", AdminRows.MemberRow::fullName, 300, value -> value),
                AdminTableSupport.column("Trực tuyến", row -> row.online() ? "Online" : "Offline",
                        130, value -> value)));
        Label memberCount = new Label("THÀNH VIÊN (0)");
        memberCount.setId("group-member-count");
        memberCount.getStyleClass().add("filter-label");
        Label adminCount = new Label("ADMIN NHÓM (0)");
        adminCount.setId("group-admin-count");
        adminCount.getStyleClass().add("filter-label");
        Label note = new Label("Vai trò Admin chỉ áp dụng trong nhóm này. Không hiển thị tài khoản đã xóa.");
        note.setWrapText(true);
        note.getStyleClass().add("muted");
        VBox body = new VBox(10, metadata, error, memberCount, members, adminCount, admins, note);
        body.getStyleClass().add("admin-data-view");
        VBox.setVgrow(members, Priority.ALWAYS);
        getDialogPane().setId("group-detail-dialog");
        getDialogPane().setPrefWidth(760);
        getDialogPane().setContent(body);
        getDialogPane().getButtonTypes().add(new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
        setResultConverter(button -> null);

        load = new AdminAsync.Latest(body);
        setOnHidden(event -> load.cancel());
        setOnShown(event -> load.run(() -> service.groupDetail(group.id()).thenApply(result ->
                        new Object[] {AdminRows.GroupRow.from(result.group()),
                                AdminRows.map(result.members(), AdminRows.MemberRow::from)}),
                result ->
                {
                    @SuppressWarnings("unchecked")
                    List<AdminRows.MemberRow> rows = (List<AdminRows.MemberRow>) result[1];
                    AdminRows.GroupRow detail = (AdminRows.GroupRow) result[0];
                    metadata.setText("Người tạo: " + detail.creatorUsername()
                            + " · Ngày tạo: " + AdminFormat.dateTime(detail.createdAt())
                            + "\nMã hóa nhóm: " + (detail.encrypted() ? "Bật" : "Tắt"));
                    members.setItems(FXCollections.observableArrayList(rows));
                    admins.setItems(FXCollections.observableArrayList(
                            rows.stream().filter(AdminRows.MemberRow::admin).toList()));
                    AdminTableSupport.showError(error, null);
                    memberCount.setText("THÀNH VIÊN (" + rows.size() + ")");
                    adminCount.setText("ADMIN NHÓM (" + admins.getItems().size() + ")");
                },
                message ->
                {
                    metadata.setText("");
                    members.getItems().clear();
                    admins.getItems().clear();
                    AdminTableSupport.showError(error, message);
                    memberCount.setText("THÀNH VIÊN (0)");
                    adminCount.setText("ADMIN NHÓM (0)");
                }));
    }
}
