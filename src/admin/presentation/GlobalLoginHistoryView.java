package admin.presentation;

import admin.network.AdminServiceClient;

import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import shared.dto.AdminLoginHistoryFilterDTO;

/** A4 và bảng lịch sử theo user ở A3; cùng nguồn dữ liệu, chỉ khác phạm vi. */
final class GlobalLoginHistoryView extends VBox implements AdminPage
{
    private static final String NOTE_TRUNCATED =
            " · Đang hiển thị %d lượt mới nhất; thu hẹp bộ lọc hoặc tăng số dòng để xem cũ hơn.";

    private final AdminServiceClient service;
    private final Long userId;
    private final ObservableList<AdminRows.LoginRow> rows = FXCollections.observableArrayList();
    private final TextField username = new TextField();
    private final DatePicker from = AdminTableSupport.picker("login-from");
    private final DatePicker to = AdminTableSupport.picker("login-to");
    private final ComboBox<Integer> limit;
    private final Label error = new Label();
    private final Label count = new Label();
    private final AdminAsync.Latest load = new AdminAsync.Latest(this);
    private final AdminAsync.Debouncer debounce = new AdminAsync.Debouncer(this::autoReload);
    private String lastKey;

    GlobalLoginHistoryView(AdminServiceClient service)
    {
        this(service, null);
    }

    GlobalLoginHistoryView(AdminServiceClient service, Long userId)
    {
        this.service = service;
        this.userId = userId;
        limit = AdminTableSupport.limitBox(userId == null ? "login-limit" : "user-login-limit");
        setId("login-history");
        getStyleClass().add("admin-data-view");
        setSpacing(12);
        setMinSize(0, 0);
        TableView<AdminRows.LoginRow> table = new TableView<>();
        AdminTableSupport.prepare(table, "login-history-table", "Lịch sử đăng nhập",
                "Không có lịch sử đăng nhập phù hợp.");
        TableColumn<AdminRows.LoginRow, OffsetDateTime> time = AdminTableSupport.column(
                "Thời gian đăng nhập", AdminRows.LoginRow::loginTime, 210, AdminFormat::dateTime);
        TableColumn<AdminRows.LoginRow, String> account = AdminTableSupport.column(
                "Tên đăng nhập", AdminRows.LoginRow::username, 180, value -> value);
        TableColumn<AdminRows.LoginRow, String> name = AdminTableSupport.column(
                "Họ tên", AdminRows.LoginRow::fullName, 210, value -> value);
        table.getColumns().setAll(List.of(time, account, name));
        time.setSortType(TableColumn.SortType.DESCENDING);
        table.getSortOrder().add(time);
        SortedList<AdminRows.LoginRow> sorted = new SortedList<>(rows);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);

        username.setId("login-username");
        username.setPromptText("Nhập username…");
        Button clear = new Button("Xóa bộ lọc");
        clear.setId("login-clear");
        clear.getStyleClass().add("secondary-button");
        clear.setOnAction(event -> clearFilters());
        FlowPane filters = userId == null
                ? new FlowPane(10, 8, AdminTableSupport.field("Tên đăng nhập", username),
                        AdminTableSupport.field("Từ ngày", from), AdminTableSupport.field("Đến ngày", to),
                        AdminTableSupport.field("Số dòng tối đa", limit), clear)
                : new FlowPane(10, 8, AdminTableSupport.field("Số dòng tối đa", limit));
        filters.setAlignment(Pos.BOTTOM_LEFT);
        error.setId("login-error");
        error.getStyleClass().add("validation-message");
        error.setWrapText(true);
        error.setAccessibleText("Lỗi bộ lọc lịch sử đăng nhập");
        AdminTableSupport.showError(error, null);
        count.setId("login-count");
        count.getStyleClass().add("muted");
        count.setWrapText(true);
        Label note = new Label("Giữ cả lịch sử của tài khoản đã khóa/xóa. Mới nhất trước.");
        note.setWrapText(true);
        note.getStyleClass().add("muted");
        getChildren().addAll(filters, error, count, table, note);
        VBox.setVgrow(table, Priority.ALWAYS);
        username.textProperty().addListener((observable, old, value) -> debounce.trigger());
        from.getEditor().textProperty().addListener((observable, old, value) -> debounce.trigger());
        to.getEditor().textProperty().addListener((observable, old, value) -> debounce.trigger());
        from.valueProperty().addListener((observable, old, value) -> AdminTableSupport.syncPickerSelection(from, value, debounce));
        to.valueProperty().addListener((observable, old, value) -> AdminTableSupport.syncPickerSelection(to, value, debounce));
        limit.valueProperty().addListener((observable, old, value) -> debounce.now());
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
        }
        catch (DateTimeException | IllegalArgumentException exception)
        {
            load.cancel();
            lastKey = null;
            rows.clear();
            AdminTableSupport.showError(error, exception instanceof DateTimeException
                    ? "Ngày không hợp lệ. Nhập đúng dd/MM/yyyy hoặc chọn bằng lịch." : exception.getMessage());
            count.setText("Bộ lọc chưa hợp lệ");
            return;
        }
        int max = limit.getValue() == null ? 200 : limit.getValue();
        String name = AdminFilters.blankToNull(username.getText());
        String key = java.util.Objects.toString(name, "\u0000")
                + "|" + java.util.Objects.toString(range.fromIso(), "\u0000")
                + "|" + java.util.Objects.toString(range.toIso(), "\u0000")
                + "|" + max;
        if (!force && key.equals(lastKey))
        {
            return;
        }
        lastKey = key;
        AdminTableSupport.showError(error, null);
        count.setText("Đang tải…");
        load.run(() -> (userId == null
                        ? service.globalLoginHistory(new AdminLoginHistoryFilterDTO(name, range.fromIso(),
                                range.toIso(), max))
                        : service.userLoginHistory(userId, max))
                .thenApply(list -> AdminRows.map(list, AdminRows.LoginRow::from)),
                result ->
                {
                    rows.setAll(result);
                    AdminTableSupport.showError(error, null);
                    String text = result.size() + " lượt đăng nhập";
                    count.setText(result.size() >= max ? text + NOTE_TRUNCATED.formatted(result.size()) : text);
                },
                message ->
                {
                    lastKey = null;
                    rows.clear();
                    AdminTableSupport.showError(error, message);
                    count.setText("Không tải được dữ liệu");
                });
    }

    private void clearFilters()
    {
        debounce.suppressDuring(() ->
        {
            username.clear();
            AdminTableSupport.clearDate(from);
            AdminTableSupport.clearDate(to);
        });
        debounce.now();
    }
}
