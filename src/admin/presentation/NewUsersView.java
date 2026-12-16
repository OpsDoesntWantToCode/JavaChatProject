package admin.presentation;

import admin.network.AdminServiceClient;

import java.text.Collator;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** A7: lịch sử đăng ký, giữ cả hồ sơ hiện đã khóa/xóa. */
final class NewUsersView extends VBox implements AdminPage
{
    private final AdminServiceClient service;
    private final ObservableList<UserRow> rows = FXCollections.observableArrayList();
    private final List<UserRow> loaded = new ArrayList<>();
    private final TextField name = new TextField();
    private final TextField emailFilter = new TextField();
    private final DatePicker from = AdminTableSupport.picker("new-users-from");
    private final DatePicker to = AdminTableSupport.picker("new-users-to");
    private final Label error = new Label();
    private final Label count = new Label();
    private final AdminAsync.Latest load = new AdminAsync.Latest(this);
    private final AdminAsync.Debouncer debounce = new AdminAsync.Debouncer(this::autoReload);
    private boolean rangeInvalid;
    private String lastKey;

    NewUsersView(AdminServiceClient service)
    {
        this.service = service;
        setId("new-users");
        getStyleClass().add("admin-data-view");
        setSpacing(12);
        setMinSize(0, 0);
        TableView<UserRow> table = new TableView<>();
        AdminTableSupport.prepare(table, "new-users-table", "Người dùng đăng ký mới",
                "Không có người đăng ký phù hợp. Hãy xóa bộ lọc để xem toàn bộ lịch sử.");
        TableColumn<UserRow, String> username = AdminTableSupport.column("Tên đăng nhập", UserRow::username, 140, value -> value);
        TableColumn<UserRow, String> fullName = AdminTableSupport.column("Họ tên", UserRow::fullName, 170, value -> value);
        fullName.setComparator(Collator.getInstance(Locale.forLanguageTag("vi-VN"))::compare);
        TableColumn<UserRow, String> email = AdminTableSupport.column("Email", UserRow::email, 180, value -> value);
        TableColumn<UserRow, UserRow.Status> status = AdminTableSupport.column("Trạng thái", UserRow::status, 110, UserRow.Status::label);
        TableColumn<UserRow, OffsetDateTime> created = AdminTableSupport.column("Ngày tạo", UserRow::createdAt, 170, AdminFormat::dateTime);
        table.getColumns().setAll(List.of(username, fullName, email, status, created));
        SortedList<UserRow> sorted = new SortedList<>(rows);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        created.setSortType(TableColumn.SortType.DESCENDING);
        table.getSortOrder().add(created);
        name.setId("new-users-name");
        name.setPromptText("Nhập họ tên…");
        emailFilter.setId("new-users-email");
        emailFilter.setPromptText("Nhập email…");
        Button clear = new Button("Xóa bộ lọc");
        clear.setId("new-users-clear");
        clear.getStyleClass().add("secondary-button");
        clear.setOnAction(event ->
        {
            debounce.suppressDuring(() ->
            {
                name.clear();
                emailFilter.clear();
                AdminTableSupport.clearDate(from);
                AdminTableSupport.clearDate(to);
            });
            debounce.now();
        });
        FlowPane filters = new FlowPane(10, 8, AdminTableSupport.field("Họ tên", name),
                AdminTableSupport.field("Email", emailFilter),
                AdminTableSupport.field("Từ ngày", from), AdminTableSupport.field("Đến ngày", to), clear);
        filters.setAlignment(Pos.BOTTOM_LEFT);
        error.setId("new-users-error");
        error.setWrapText(true);
        error.getStyleClass().add("validation-message");
        AdminTableSupport.showError(error, null);
        count.setId("new-users-count");
        count.getStyleClass().add("muted");
        Label note = new Label("Lịch sử đăng ký · Giữ cả tài khoản đã khóa/xóa. Sắp xếp bằng tiêu đề Họ tên / Ngày tạo.");
        note.setWrapText(true);
        note.getStyleClass().add("muted");
        getChildren().addAll(filters, error, count, table, note);
        VBox.setVgrow(table, Priority.ALWAYS);
        name.textProperty().addListener((observable, old, value) -> applyClientFilter());
        emailFilter.textProperty().addListener((observable, old, value) -> applyClientFilter());
        from.getEditor().textProperty().addListener((observable, old, value) -> debounce.trigger());
        to.getEditor().textProperty().addListener((observable, old, value) -> debounce.trigger());
        from.valueProperty().addListener((observable, old, value) -> AdminTableSupport.syncPickerSelection(from, value, debounce));
        to.valueProperty().addListener((observable, old, value) -> AdminTableSupport.syncPickerSelection(to, value, debounce));
    }

    @Override
    public void deactivate()
    {
        debounce.stop();
        load.cancel();
    }

    private void autoReload()
    {
        fetch(false);
    }

    @Override
    public void reload()
    {
        fetch(true);
    }

    private void fetch(boolean force)
    {
        AdminDateRange range;
        try
        {
            range = AdminDateRange.parse(from.getEditor().getText(), to.getEditor().getText());
            rangeInvalid = false;
        }
        catch (DateTimeException | IllegalArgumentException exception)
        {
            load.cancel();
            lastKey = null;
            rangeInvalid = true;
            loaded.clear();
            rows.clear();
            AdminTableSupport.showError(error, exception instanceof DateTimeException
                    ? "Ngày không hợp lệ. Nhập đúng dd/MM/yyyy hoặc chọn bằng lịch." : exception.getMessage());
            count.setText("Bộ lọc chưa hợp lệ");
            return;
        }
        String key = range.fromIso() + "|" + range.toIso();
        if (!force && key.equals(lastKey))
        {
            return;
        }
        lastKey = key;
        count.setText("Đang tải…");
        load.run(() -> service.newUsers(range.start(), range.end())
                        .thenApply(list -> AdminRows.map(list, UserRow::from)),
                result ->
                {
                    loaded.clear();
                    loaded.addAll(result);
                    AdminTableSupport.showError(error, null);
                    applyClientFilter();
                },
                message ->
                {
                    lastKey = null;
                    loaded.clear();
                    rows.clear();
                    AdminTableSupport.showError(error, message);
                    count.setText("Không tải được dữ liệu");
                });
    }

    private void applyClientFilter()
    {
        if (rangeInvalid)
        {
            return;
        }
        String nameQuery = name.getText();
        String emailQuery = emailFilter.getText();
        rows.setAll(loaded.stream().filter(user -> AdminFilters.contains(user.fullName(), nameQuery)
                && AdminFilters.contains(user.email(), emailQuery)).toList());
        count.setText(rows.size() + " / " + loaded.size() + " người đăng ký");
    }
}
