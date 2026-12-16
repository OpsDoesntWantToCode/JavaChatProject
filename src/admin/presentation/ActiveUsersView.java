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
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** A9: hoạt động của người dùng trong khoảng ngày, đếm đối tượng chat khác nhau. */
final class ActiveUsersView extends VBox implements AdminPage
{
    private enum Metric
    {
        OPEN_APP("Lượt mở app"), CHAT_PARTNERS("Số người đã chat"), CHAT_GROUPS("Số nhóm đã chat");

        private final String label;

        Metric(String label)
        {
            this.label = label;
        }

        long value(AdminRows.ActivityRow row)
        {
            return switch (this)
            {
                case OPEN_APP -> row.openAppCount();
                case CHAT_PARTNERS -> row.chatPartners();
                case CHAT_GROUPS -> row.chatGroups();
            };
        }

        @Override
        public String toString()
        {
            return label;
        }
    }

    private final AdminServiceClient service;
    private final ObservableList<AdminRows.ActivityRow> rows = FXCollections.observableArrayList();
    private final List<AdminRows.ActivityRow> loaded = new ArrayList<>();
    private final TextField name = new TextField();
    private final DatePicker from = AdminTableSupport.picker("active-users-from");
    private final DatePicker to = AdminTableSupport.picker("active-users-to");
    private final ComboBox<Metric> metric = new ComboBox<>();
    private final ComboBox<String> operator = new ComboBox<>();
    private final TextField number = new TextField();
    private final Label error = new Label();
    private final Label count = new Label();
    private final AdminAsync.Latest load = new AdminAsync.Latest(this);
    private final AdminAsync.Debouncer debounce = new AdminAsync.Debouncer(this::autoReload);
    private String lastKey;
    private boolean rangeInvalid;

    ActiveUsersView(AdminServiceClient service)
    {
        this.service = service;
        setId("active-users");
        getStyleClass().add("admin-data-view");
        setSpacing(12);
        setMinSize(0, 0);
        TableView<AdminRows.ActivityRow> table = new TableView<>();
        AdminTableSupport.prepare(table, "active-users-table", "Người dùng hoạt động",
                "Không có người dùng hoạt động phù hợp. Hãy xóa bộ lọc để xem toàn bộ lịch sử.");
        TableColumn<AdminRows.ActivityRow, String> username = AdminTableSupport.column(
                "Tên đăng nhập", row -> row.user().username(), 120, value -> value);
        TableColumn<AdminRows.ActivityRow, String> fullName = AdminTableSupport.column(
                "Họ tên", row -> row.user().fullName(), 150, value -> value);
        fullName.setComparator(Collator.getInstance(Locale.forLanguageTag("vi-VN"))::compare);
        TableColumn<AdminRows.ActivityRow, OffsetDateTime> created = AdminTableSupport.column(
                "Ngày tạo", row -> row.user().createdAt(), 160, AdminFormat::dateTime);
        created.setMinWidth(150);
        TableColumn<AdminRows.ActivityRow, Integer> opens = AdminTableSupport.column(
                "Lượt mở app", AdminRows.ActivityRow::openAppCount, 110, Object::toString);
        TableColumn<AdminRows.ActivityRow, Integer> partners = AdminTableSupport.column(
                "Người đã chat", AdminRows.ActivityRow::chatPartners, 115, Object::toString);
        TableColumn<AdminRows.ActivityRow, Integer> groups = AdminTableSupport.column(
                "Nhóm đã chat", AdminRows.ActivityRow::chatGroups, 115, Object::toString);
        table.getColumns().setAll(List.of(username, fullName, created, opens, partners, groups));
        SortedList<AdminRows.ActivityRow> sorted = new SortedList<>(rows);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.getSortOrder().add(fullName);
        name.setId("active-users-name");
        name.setPromptText("Nhập họ tên…");
        metric.setId("active-users-metric");
        metric.getItems().setAll(Metric.values());
        metric.setValue(Metric.OPEN_APP);
        metric.setPrefWidth(180);
        operator.setId("active-users-operator");
        operator.getItems().setAll("=", "<", ">");
        operator.setValue("=");
        operator.setPrefWidth(130);
        number.setId("active-users-number");
        number.setPromptText("Số nguyên không âm");
        number.setPrefColumnCount(12);
        Button clear = new Button("Xóa bộ lọc");
        clear.setId("active-users-clear");
        clear.getStyleClass().add("secondary-button");
        clear.setOnAction(event ->
        {
            debounce.suppressDuring(() ->
            {
                name.clear();
                number.clear();
                metric.setValue(Metric.OPEN_APP);
                operator.setValue("=");
                AdminTableSupport.clearDate(from);
                AdminTableSupport.clearDate(to);
            });
            debounce.now();
        });
        FlowPane dates = new FlowPane(10, 8, AdminTableSupport.field("Họ tên", name),
                AdminTableSupport.field("Từ ngày", from), AdminTableSupport.field("Đến ngày", to));
        FlowPane numbers = new FlowPane(10, 8, AdminTableSupport.field("Chỉ số cần lọc", metric),
                AdminTableSupport.field("So sánh", operator), AdminTableSupport.field("Số lượng", number), clear);
        dates.setAlignment(Pos.BOTTOM_LEFT);
        numbers.setAlignment(Pos.BOTTOM_LEFT);
        error.setId("active-users-error");
        error.setWrapText(true);
        error.setMinHeight(Region.USE_PREF_SIZE);
        error.getStyleClass().add("validation-message");
        AdminTableSupport.showError(error, null);
        count.setId("active-users-count");
        count.getStyleClass().add("muted");
        Label note = new Label("Đếm người/nhóm khác nhau đã chủ động gửi tin, không đếm số tin. Giữ lịch sử tài khoản đã khóa/xóa.");
        note.setWrapText(true);
        note.setMinHeight(Region.USE_PREF_SIZE);
        note.getStyleClass().add("muted");
        getChildren().addAll(dates, numbers, error, count, table, note);
        VBox.setVgrow(table, Priority.ALWAYS);
        name.textProperty().addListener((observable, old, value) -> applyClientFilter());
        metric.valueProperty().addListener((observable, old, value) -> applyClientFilter());
        operator.valueProperty().addListener((observable, old, value) -> applyClientFilter());
        number.textProperty().addListener((observable, old, value) -> applyClientFilter());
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
        load.run(() -> service.activeUsers(range.start(), range.end())
                        .thenApply(list -> AdminRows.map(list, AdminRows.ActivityRow::from)),
                result ->
                {
                    loaded.clear();
                    loaded.addAll(result);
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
        try
        {
            Long threshold = AdminFilters.threshold(number.getText(),
                    "Số lượng phải là số nguyên không âm; để trống nếu không lọc số.");
            Metric selected = metric.getValue();
            String operation = operator.getValue();
            if (selected == null)
            {
                throw new IllegalArgumentException("Chọn chỉ số và toán tử =, < hoặc >.");
            }
            String query = name.getText();
            rows.setAll(loaded.stream()
                    .filter(row -> AdminFilters.contains(row.user().fullName(), query))
                    .filter(row -> AdminFilters.compare(selected.value(row), operation, threshold)).toList());
            AdminTableSupport.showError(error, null);
            count.setText(rows.size() + " / " + loaded.size() + " người hoạt động trong khoảng ngày");
        }
        catch (IllegalArgumentException exception)
        {
            rows.clear();
            AdminTableSupport.showError(error, exception.getMessage());
            count.setText("Bộ lọc chưa hợp lệ");
        }
    }
}
