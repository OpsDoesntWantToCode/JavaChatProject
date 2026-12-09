package admin.presentation;

import admin.network.AdminServiceClient;

import java.text.Collator;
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
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** A8: thống kê quan hệ bạn bè hiện tại, cùng đồ thị với danh sách bạn bè ở A3. */
final class FriendStatisticsView extends VBox implements AdminPage
{
    private final AdminServiceClient service;
    private final ObservableList<AdminRows.FriendStatsRow> rows = FXCollections.observableArrayList();
    private final List<AdminRows.FriendStatsRow> loaded = new ArrayList<>();
    private final TextField name = new TextField();
    private final ComboBox<String> operator = new ComboBox<>();
    private final TextField number = new TextField();
    private final Label error = new Label();
    private final Label count = new Label();
    private final AdminAsync.Latest load = new AdminAsync.Latest(this);

    FriendStatisticsView(AdminServiceClient service)
    {
        this.service = service;
        setId("friend-statistics");
        getStyleClass().add("admin-data-view");
        setSpacing(12);
        setMinSize(0, 0);
        TableView<AdminRows.FriendStatsRow> table = new TableView<>();
        AdminTableSupport.prepare(table, "friend-statistics-table", "Thống kê bạn bè hiện tại",
                "Không có người dùng phù hợp. Hãy xóa bộ lọc để xem toàn bộ thống kê.");
        TableColumn<AdminRows.FriendStatsRow, String> username = AdminTableSupport.column(
                "Tên đăng nhập", row -> row.user().username(), 145, value -> value);
        TableColumn<AdminRows.FriendStatsRow, String> fullName = AdminTableSupport.column(
                "Họ tên", row -> row.user().fullName(), 180, value -> value);
        fullName.setComparator(Collator.getInstance(Locale.forLanguageTag("vi-VN"))::compare);
        TableColumn<AdminRows.FriendStatsRow, OffsetDateTime> created = AdminTableSupport.column(
                "Ngày tạo", row -> row.user().createdAt(), 170, AdminFormat::dateTime);
        TableColumn<AdminRows.FriendStatsRow, Integer> direct = AdminTableSupport.column(
                "Bạn trực tiếp", AdminRows.FriendStatsRow::directFriends, 125, Object::toString);
        TableColumn<AdminRows.FriendStatsRow, Integer> second = AdminTableSupport.column(
                "Bạn của bạn", AdminRows.FriendStatsRow::friendsOfFriends, 125, Object::toString);
        table.getColumns().setAll(List.of(username, fullName, created, direct, second));
        SortedList<AdminRows.FriendStatsRow> sorted = new SortedList<>(rows);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.getSortOrder().add(fullName);
        name.setId("friend-stats-name");
        name.setPromptText("Nhập họ tên…");
        operator.setId("friend-stats-operator");
        operator.getItems().setAll("=", "<", ">");
        operator.setValue("=");
        operator.setPrefWidth(100);
        number.setId("friend-stats-number");
        number.setPromptText("Số nguyên không âm");
        number.setPrefColumnCount(12);
        Button clear = new Button("Xóa bộ lọc");
        clear.setId("friend-stats-clear");
        clear.getStyleClass().add("secondary-button");
        clear.setOnAction(event ->
        {
            name.clear();
            number.clear();
            operator.setValue("=");
            applyClientFilter();
        });
        FlowPane filters = new FlowPane(10, 8, AdminTableSupport.field("Họ tên", name),
                AdminTableSupport.field("So sánh", operator), AdminTableSupport.field("Số bạn trực tiếp", number), clear);
        filters.setAlignment(Pos.BOTTOM_LEFT);
        error.setId("friend-stats-error");
        error.setWrapText(true);
        error.getStyleClass().add("validation-message");
        AdminTableSupport.showError(error, null);
        count.setId("friend-stats-count");
        count.getStyleClass().add("muted");
        Label note = new Label("Bạn của bạn không trùng, không gồm chính mình hoặc bạn trực tiếp. Không tính tài khoản đã xóa.");
        note.setWrapText(true);
        note.getStyleClass().add("muted");
        getChildren().addAll(filters, error, count, table, note);
        VBox.setVgrow(table, Priority.ALWAYS);
        name.textProperty().addListener((observable, old, value) -> applyClientFilter());
        number.textProperty().addListener((observable, old, value) -> applyClientFilter());
        operator.valueProperty().addListener((observable, old, value) -> applyClientFilter());
    }

    @Override
    public void reload()
    {
        count.setText("Đang tải…");
        load.run(() -> service.friendStats().thenApply(list -> AdminRows.map(list, AdminRows.FriendStatsRow::from)),
                result ->
                {
                    loaded.clear();
                    loaded.addAll(result);
                    applyClientFilter();
                },
                message ->
                {
                    loaded.clear();
                    rows.clear();
                    AdminTableSupport.showError(error, message);
                    count.setText("Không tải được dữ liệu");
                });
    }

    private void applyClientFilter()
    {
        try
        {
            Long threshold = AdminFilters.threshold(number.getText(), "Số bạn trực tiếp phải là số nguyên không âm.");
            String operation = operator.getValue();
            String query = name.getText();
            rows.setAll(loaded.stream()
                    .filter(row -> AdminFilters.contains(row.user().fullName(), query))
                    .filter(row -> AdminFilters.compare(row.directFriends(), operation, threshold)).toList());
            AdminTableSupport.showError(error, null);
            count.setText(rows.size() + " / " + loaded.size() + " người dùng chưa xóa");
        }
        catch (IllegalArgumentException exception)
        {
            rows.clear();
            AdminTableSupport.showError(error, exception.getMessage());
            count.setText("Bộ lọc chưa hợp lệ");
        }
    }
}
