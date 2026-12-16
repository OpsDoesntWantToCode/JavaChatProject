package admin.presentation;

import admin.network.AdminServiceClient;

import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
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
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import shared.dto.UserDTO;

/** A6: tra cứu báo cáo spam và khóa người bị báo cáo qua Server. */
final class SpamReportView extends VBox implements AdminPage
{
    private final AdminServiceClient service;
    private final UserDTO currentAdmin;
    private final ObservableList<AdminRows.SpamRow> rows = FXCollections.observableArrayList();
    private final FilteredList<AdminRows.SpamRow> filtered = new FilteredList<>(rows);
    private final TableView<AdminRows.SpamRow> table = new TableView<>();
    private final TextField username = new TextField();
    private final TextField email = new TextField();
    private final DatePicker from = AdminTableSupport.picker("spam-from");
    private final DatePicker to = AdminTableSupport.picker("spam-to");
    private final Label error = new Label();
    private final Label count = new Label();
    private final Label selectionHint = new Label();
    private final Label feedback = new Label("Khóa chỉ đổi trạng thái tài khoản, không xóa báo cáo.");
    private final Button lock = new Button("Khóa người bị báo cáo");
    private final AdminAsync.Latest load = new AdminAsync.Latest(this);
    private final AdminAsync.Latest action = new AdminAsync.Latest(this);
    private final AdminAsync.Debouncer debounce = new AdminAsync.Debouncer(this::autoReload);
    private boolean busy;
    private boolean rangeInvalid;
    private String lastKey;

    SpamReportView(AdminServiceClient service, UserDTO currentAdmin)
    {
        this.service = service;
        this.currentAdmin = currentAdmin;
        setId("spam-reports");
        getStyleClass().add("admin-data-view");
        setSpacing(12);
        setMinSize(0, 0);
        SortedList<AdminRows.SpamRow> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        AdminTableSupport.prepare(table, "spam-reports-table", "Danh sách báo cáo spam",
                "Không có báo cáo phù hợp. Hãy xóa bộ lọc để xem toàn bộ báo cáo.");
        TableColumn<AdminRows.SpamRow, OffsetDateTime> time = AdminTableSupport.column(
                "Thời gian", AdminRows.SpamRow::createdAt, 175, AdminFormat::dateTime);
        TableColumn<AdminRows.SpamRow, String> reporter = AdminTableSupport.column(
                "Người báo cáo", AdminRows.SpamRow::reporterUsername, 135, value -> value);
        reporter.setSortable(false);
        TableColumn<AdminRows.SpamRow, String> reported = AdminTableSupport.column(
                "Người bị báo cáo", AdminRows.SpamRow::reportedUsername, 150, value -> value);
        TableColumn<AdminRows.SpamRow, String> reportedEmail = AdminTableSupport.column(
                "Email bị báo cáo", AdminRows.SpamRow::reportedEmail, 180, value -> value);
        reportedEmail.setSortable(false);
        TableColumn<AdminRows.SpamRow, String> reason = AdminTableSupport.column(
                "Lý do", AdminRows.SpamRow::reason, 210, value -> value);
        reason.setSortable(false);
        TableColumn<AdminRows.SpamRow, UserRow.Status> status = AdminTableSupport.column(
                "Tài khoản", AdminRows.SpamRow::reportedStatus, 115, UserRow.Status::label);
        status.setSortable(false);
        table.getColumns().setAll(List.of(time, reporter, reported, reportedEmail, reason, status));
        time.setSortType(TableColumn.SortType.DESCENDING);
        table.getSortOrder().add(time);
        username.setId("spam-username");
        username.setPromptText("Username bị báo cáo…");
        email.setId("spam-email");
        email.setPromptText("Email bị báo cáo…");
        Button clear = new Button("Xóa bộ lọc");
        clear.setId("spam-clear");
        clear.getStyleClass().add("secondary-button");
        clear.setOnAction(event -> clearFilters());
        FlowPane filters = new FlowPane(10, 8, AdminTableSupport.field("Username bị báo cáo", username),
                AdminTableSupport.field("Email bị báo cáo", email),
                AdminTableSupport.field("Từ ngày", from), AdminTableSupport.field("Đến ngày", to), clear);
        filters.setAlignment(Pos.BOTTOM_LEFT);
        lock.setId("spam-lock");
        lock.getStyleClass().addAll("secondary-button", "danger-button");
        lock.setOnAction(event -> lockSelected());
        count.setId("spam-count");
        count.getStyleClass().add("muted");
        FlowPane actions = new FlowPane(12, 8, lock, count);
        actions.setAlignment(Pos.CENTER_LEFT);
        error.setId("spam-error");
        error.getStyleClass().add("validation-message");
        error.setWrapText(true);
        AdminTableSupport.showError(error, null);
        selectionHint.setId("spam-selection-hint");
        selectionHint.getStyleClass().add("muted");
        selectionHint.setWrapText(true);
        selectionHint.setMinHeight(Region.USE_PREF_SIZE);
        feedback.setId("spam-feedback");
        feedback.getStyleClass().add("muted");
        feedback.setWrapText(true);
        feedback.setMinHeight(Region.USE_PREF_SIZE);
        getChildren().addAll(filters, error, actions, table, selectionHint, feedback);
        VBox.setVgrow(table, Priority.ALWAYS);
        table.getSelectionModel().selectedItemProperty().addListener((observable, old, value) -> updateActions());
        // Lọc username/email chạy ngay ở client; khoảng ngày gửi Server sau debounce.
        username.textProperty().addListener((observable, old, value) -> applyClientFilter());
        email.textProperty().addListener((observable, old, value) -> applyClientFilter());
        from.getEditor().textProperty().addListener((observable, old, value) -> debounce.trigger());
        to.getEditor().textProperty().addListener((observable, old, value) -> debounce.trigger());
        from.valueProperty().addListener((observable, old, value) -> AdminTableSupport.syncPickerSelection(from, value, debounce));
        to.valueProperty().addListener((observable, old, value) -> AdminTableSupport.syncPickerSelection(to, value, debounce));
        updateActions();
    }

    @Override
    public void deactivate()
    {
        debounce.stop();
        load.cancel();
        action.cancel();
        if (busy)
        {
            busy = false;
            updateActions();
        }
    }

    private void autoReload()
    {
        fetch(false, null);
    }

    @Override
    public void reload()
    {
        fetch(true, null);
    }

    private void fetch(boolean force, Long reselectId)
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
        Long keepId = reselectId != null ? reselectId : selectedId();
        count.setText("Đang tải…");
        load.run(() -> service.listSpamReports(range.start(), range.end())
                        .thenApply(list -> AdminRows.map(list, AdminRows.SpamRow::from)),
                result ->
                {
                    rows.setAll(result);
                    AdminTableSupport.showError(error, null);
                    applyClientFilter();
                    if (keepId != null)
                    {
                        table.getItems().stream().filter(row -> row.id() == keepId).findFirst()
                                .ifPresent(row -> table.getSelectionModel().select(row));
                    }
                    updateActions();
                },
                message ->
                {
                    lastKey = null;
                    rows.clear();
                    AdminTableSupport.showError(error, message);
                    count.setText("Không tải được dữ liệu");
                    updateActions();
                });
    }

    private Long selectedId()
    {
        AdminRows.SpamRow selected = table.getSelectionModel().getSelectedItem();
        return selected == null ? null : selected.id();
    }

    private void applyClientFilter()
    {
        if (rangeInvalid)
        {
            return;
        }
        String userQuery = username.getText();
        String emailQuery = email.getText();
        filtered.setPredicate(report -> AdminFilters.contains(report.reportedUsername(), userQuery)
                && AdminFilters.contains(report.reportedEmail(), emailQuery));
        count.setText(filtered.size() + " / " + rows.size() + " báo cáo");
        updateActions();
    }

    private String cannotLock(AdminRows.SpamRow report)
    {
        if (report.reportedStatus() != UserRow.Status.ACTIVE)
        {
            return "Tài khoản " + report.reportedUsername() + " đang ở trạng thái “"
                    + report.reportedStatus().label() + "”, không thể khóa tiếp.";
        }
        return report.reportedId() == currentAdmin.id() ? "Không thể tự khóa tài khoản đang đăng nhập." : null;
    }

    private void updateActions()
    {
        AdminRows.SpamRow report = table.getSelectionModel().getSelectedItem();
        if (report == null)
        {
            lock.setDisable(true);
            selectionHint.setText("Chọn báo cáo để xem lý do và khóa người bị báo cáo.");
            return;
        }
        String blocked = cannotLock(report);
        lock.setDisable(blocked != null || busy);
        selectionHint.setText("Người bị báo cáo: " + report.reportedUsername() + " · "
                + (blocked == null ? "Có thể khóa tài khoản này." : blocked) + "\nLý do: " + report.reason());
    }

    private void lockSelected()
    {
        AdminRows.SpamRow report = table.getSelectionModel().getSelectedItem();
        if (report == null || busy || cannotLock(report) != null)
        {
            return;
        }
        if (!AdminDialogs.confirm(this, "Khóa tài khoản", "Khóa “" + report.reportedUsername()
                + "” — người bị báo cáo trong báo cáo #" + report.id()
                + "? Người dùng đang trực tuyến sẽ bị đăng xuất ngay; báo cáo được giữ nguyên."))
        {
            return;
        }
        busy = true;
        updateActions();
        action.run(() -> service.lockReportedUser(report.id()),
                result ->
                {
                    busy = false;
                    feedback.setText("Đã khóa tài khoản " + report.reportedUsername()
                            + ". Báo cáo được giữ nguyên." + (result.sessionRevoked() ? " Phiên đang mở đã bị ngắt." : ""));
                    fetch(true, report.id());
                },
                message ->
                {
                    busy = false;
                    feedback.setText(message);
                    updateActions();
                });
    }

    private void clearFilters()
    {
        debounce.suppressDuring(() ->
        {
            username.clear();
            email.clear();
            AdminTableSupport.clearDate(from);
            AdminTableSupport.clearDate(to);
        });
        debounce.now();
    }
}
