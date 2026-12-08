package admin.presentation;

import admin.network.AdminServiceClient;

import java.text.Collator;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** A5: tra cứu nhóm; không thay đổi nhóm hoặc quyền thành viên. */
final class GroupManagementView extends VBox implements AdminPage
{
    private final AdminServiceClient service;
    private final ObservableList<AdminRows.GroupRow> rows = FXCollections.observableArrayList();
    private final TableView<AdminRows.GroupRow> table = new TableView<>();
    private final TextField nameFilter = new TextField();
    private final Label count = new Label();
    private final Label error = new Label();
    private final Button detail = new Button("Chi tiết nhóm");
    private final FilteredList<AdminRows.GroupRow> filtered = new FilteredList<>(rows);
    private final AdminAsync.Latest load = new AdminAsync.Latest(this);

    GroupManagementView(AdminServiceClient service)
    {
        this.service = service;
        setId("group-management");
        getStyleClass().add("admin-data-view");
        setSpacing(12);
        setMinSize(0, 0);
        SortedList<AdminRows.GroupRow> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        AdminTableSupport.prepare(table, "groups-table", "Danh sách nhóm chat",
                "Không có nhóm phù hợp. Hãy xóa bộ lọc để xem toàn bộ nhóm.");
        table.setAccessibleHelp("Dùng phím mũi tên để chọn nhóm; Enter hoặc nút Chi tiết nhóm để xem thành viên.");
        TableColumn<AdminRows.GroupRow, String> name = AdminTableSupport.column(
                "Tên nhóm", AdminRows.GroupRow::name, 220, value -> value);
        name.setComparator(Collator.getInstance(Locale.forLanguageTag("vi-VN"))::compare);
        TableColumn<AdminRows.GroupRow, String> creator = AdminTableSupport.column(
                "Người tạo", AdminRows.GroupRow::creatorUsername, 140, value -> value);
        creator.setSortable(false);
        TableColumn<AdminRows.GroupRow, Integer> members = AdminTableSupport.column(
                "Số thành viên", AdminRows.GroupRow::memberCount, 120, Object::toString);
        TableColumn<AdminRows.GroupRow, OffsetDateTime> created = AdminTableSupport.column(
                "Ngày tạo", AdminRows.GroupRow::createdAt, 160, AdminFormat::dateTime);
        TableColumn<AdminRows.GroupRow, Boolean> encrypted = AdminTableSupport.column(
                "Mã hóa nhóm", AdminRows.GroupRow::encrypted, 110, value -> value ? "Bật" : "Tắt");
        table.getColumns().setAll(List.of(name, creator, members, created, encrypted));
        created.setSortType(TableColumn.SortType.DESCENDING);
        table.getSortOrder().add(created);
        table.setRowFactory(ignored ->
        {
            TableRow<AdminRows.GroupRow> row = new TableRow<>();
            row.setOnMouseClicked(event ->
            {
                if (event.getClickCount() == 2 && !row.isEmpty())
                {
                    showDetails(row.getItem());
                }
            });
            return row;
        });
        table.setOnKeyPressed(event ->
        {
            if (event.getCode() == KeyCode.ENTER && !event.isAltDown()
                    && !event.isControlDown() && !event.isShiftDown())
            {
                showDetails(table.getSelectionModel().getSelectedItem());
                event.consume();
            }
        });
        nameFilter.setId("group-name-filter");
        nameFilter.setPromptText("Nhập tên nhóm…");
        nameFilter.setPrefColumnCount(23);
        nameFilter.textProperty().addListener((observable, old, value) -> applyFilter());
        Button clear = new Button("Xóa bộ lọc");
        clear.setId("group-clear");
        clear.getStyleClass().add("secondary-button");
        clear.setOnAction(event -> nameFilter.clear());
        detail.setId("group-detail");
        detail.getStyleClass().addAll("secondary-button", "primary-button");
        detail.setDisable(true);
        detail.setOnAction(event -> showDetails(table.getSelectionModel().getSelectedItem()));
        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, old, value) -> detail.setDisable(value == null));
        FlowPane filters = new FlowPane(10, 8, AdminTableSupport.field("Tên nhóm", nameFilter), clear, detail);
        filters.setAlignment(Pos.BOTTOM_LEFT);
        error.setId("group-error");
        error.getStyleClass().add("validation-message");
        error.setWrapText(true);
        AdminTableSupport.showError(error, null);
        count.setId("group-count");
        count.getStyleClass().add("muted");
        Label hint = new Label("Sắp xếp bằng tiêu đề Tên nhóm / Ngày tạo. Chọn một nhóm để xem chi tiết.");
        hint.setWrapText(true);
        hint.getStyleClass().add("muted");
        Label note = new Label("Số thành viên không tính tài khoản đã xóa.");
        note.setWrapText(true);
        note.getStyleClass().add("muted");
        getChildren().addAll(filters, error, count, table, hint, note);
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    @Override
    public void reload()
    {
        Long selectedId = table.getSelectionModel().getSelectedItem() == null ? null
                : table.getSelectionModel().getSelectedItem().id();
        count.setText("Đang tải…");
        load.run(() -> service.listGroups().thenApply(list -> AdminRows.map(list, AdminRows.GroupRow::from)),
                result ->
                {
                    rows.setAll(result);
                    AdminTableSupport.showError(error, null);
                    applyFilter();
                    if (selectedId != null)
                    {
                        table.getItems().stream().filter(row -> row.id() == selectedId).findFirst()
                                .ifPresent(row -> table.getSelectionModel().select(row));
                    }
                },
                message ->
                {
                    rows.clear();
                    AdminTableSupport.showError(error, message);
                    count.setText("Không tải được dữ liệu");
                });
    }

    private void applyFilter()
    {
        String query = nameFilter.getText();
        filtered.setPredicate(group -> AdminFilters.contains(group.name(), query));
        count.setText(filtered.size() + " / " + rows.size() + " nhóm");
    }

    private void showDetails(AdminRows.GroupRow group)
    {
        if (group != null)
        {
            new GroupDetailDialog(this, service, group).showAndWait();
        }
    }
}
