package admin.presentation;

import admin.network.AdminServiceClient;

import java.text.Collator;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import shared.dto.AdminUserFilterDTO;

/** Bảng quản trị A2: lọc ở Server, thao tác qua {@link AdminServiceClient}. */
public final class UserManagementView extends VBox implements AdminPage {
    private static final String ALL_STATUSES = "Tất cả trạng thái";

    private final AdminServiceClient service;
    private final Consumer<shared.dto.UserDTO> onSelfUpdated;
    private shared.dto.UserDTO currentAdmin;
    private final ObservableList<UserRow> rows = FXCollections.observableArrayList();
    private final TableView<UserRow> table = new TableView<>();
    private final TextField nameFilter = new TextField();
    private final TextField usernameFilter = new TextField();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final Label summary = new Label();
    private final Label resultCount = new Label();
    private final Label selectionHint = new Label("Chọn một người dùng để xem hoặc thao tác.");
    private final Label error = new Label();
    private final Label feedback = new Label();
    private final Button detail = button("Chi tiết", "user-detail");
    private final Button edit = button("Cập nhật", "user-edit");
    private final Button remove = button("Xóa mềm", "user-delete");
    private final Button lock = button("Khóa", "user-lock");
    private final Button password = button("Cập nhật mật khẩu", "user-password");
    private final Button randomPassword = button("Khởi tạo lại mật khẩu", "user-password-random");
    private final Button loginHistory = button("Lịch sử đăng nhập", "user-login-history");
    private final Button friends = button("Bạn bè", "user-friends");
    private final AdminAsync.Latest load = new AdminAsync.Latest(this);
    private final AdminAsync.Latest action = new AdminAsync.Latest(this);
    private final AdminAsync.Debouncer debounce = new AdminAsync.Debouncer(this::autoReload);
    private boolean busy;
    private String lastKey;

    UserManagementView(AdminServiceClient service, shared.dto.UserDTO currentAdmin) {
        this(service, currentAdmin, updated -> {});
    }

    UserManagementView(
            AdminServiceClient service,
            shared.dto.UserDTO currentAdmin,
            Consumer<shared.dto.UserDTO> onSelfUpdated) {
        this.service = Objects.requireNonNull(service);
        this.currentAdmin = Objects.requireNonNull(currentAdmin);
        this.onSelfUpdated = Objects.requireNonNull(onSelfUpdated);
        setId("user-management");
        getStyleClass().add("user-management");
        getStyleClass().add("admin-data-view");
        setSpacing(12);
        setMinSize(0, 0);
        SortedList<UserRow> sorted = new SortedList<>(rows);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        buildTable();

        summary.getStyleClass().add("muted");
        summary.setId("user-summary");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox top = new HBox(12, gap, summary);
        top.setAlignment(Pos.CENTER_LEFT);
        nameFilter.setPromptText("Nhập họ tên…");
        nameFilter.setId("filter-full-name");
        usernameFilter.setPromptText("Nhập username…");
        usernameFilter.setId("filter-username");
        statusFilter.getItems().add(ALL_STATUSES);
        for (UserRow.Status value : UserRow.Status.values()) { statusFilter.getItems().add(value.label()); }
        statusFilter.getSelectionModel().selectFirst();
        statusFilter.setId("filter-status");
        statusFilter.setPrefWidth(150);
        Button clear = button("Xóa bộ lọc", "clear-user-filters");
        clear.setOnAction(event -> clearFilters());
        HBox filters = new HBox(10, filterField("Họ tên", nameFilter),
                filterField("Tên đăng nhập", usernameFilter), filterField("Trạng thái", statusFilter), clear);
        filters.setAlignment(Pos.BOTTOM_LEFT);
        nameFilter.textProperty().addListener((observable, old, value) -> debounce.trigger());
        usernameFilter.textProperty().addListener((observable, old, value) -> debounce.trigger());
        statusFilter.valueProperty().addListener((observable, old, value) -> debounce.now());

        Button add = button("+ Thêm người dùng", "user-add");
        add.getStyleClass().add("primary-button");
        add.setOnAction(event -> new UserEditDialog(this, service, null, false).showAndWait()
                .ifPresent(user -> afterSave(user, "Đã thêm người dùng " + user.username() + ".")));
        detail.setOnAction(event -> openProfile(true));
        edit.setOnAction(event -> openProfile(false));
        lock.setOnAction(event -> changeStatus(false));
        remove.setOnAction(event -> changeStatus(true));
        password.setOnAction(event -> openPasswordDialog());
        randomPassword.setOnAction(event -> resetPasswordByEmail());
        loginHistory.setOnAction(event -> openRelatedDialog(true));
        friends.setOnAction(event -> openRelatedDialog(false));
        FlowPane actions = new FlowPane(8, 8, add, detail, edit, lock, remove, password, randomPassword,
                loginHistory, friends);
        remove.getStyleClass().add("danger-button");
        resultCount.setId("user-result-count");
        resultCount.getStyleClass().add("muted");
        Label sortHint = new Label("Sắp xếp bằng tiêu đề Họ tên / Ngày tạo");
        sortHint.getStyleClass().add("muted");
        Region sortGap = new Region();
        HBox.setHgrow(sortGap, Priority.ALWAYS);
        HBox counts = new HBox(12, resultCount, sortGap, sortHint);
        error.setId("user-error");
        error.getStyleClass().add("validation-message");
        error.setWrapText(true);
        AdminTableSupport.showError(error, null);
        selectionHint.setId("user-selection-hint");
        selectionHint.setWrapText(true);
        selectionHint.getStyleClass().add("muted");
        feedback.setId("user-feedback");
        feedback.setWrapText(true);
        feedback.getStyleClass().add("muted");
        getChildren().addAll(top, filters, actions, error, counts, table, selectionHint, feedback);
        VBox.setVgrow(table, Priority.ALWAYS);
        table.getSelectionModel().selectedItemProperty().addListener((observable, old, row) -> updateActions());
        // Chỉ nhấp đúp lên dòng có dữ liệu; nhấp đúp tiêu đề cột (sắp xếp) không mở chi tiết.
        table.setRowFactory(ignored -> {
            TableRow<UserRow> tableRow = new TableRow<>();
            tableRow.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !tableRow.isEmpty()) {
                    table.getSelectionModel().select(tableRow.getItem());
                    openProfile(true);
                }
            });
            return tableRow;
        });
        table.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER && !event.isAltDown()
                    && !event.isControlDown() && !event.isShiftDown()) {
                openProfile(true);
                event.consume();
            }
        });
        updateCounts();
        updateActions();
    }

    private void buildTable() {
        table.setId("users-table");
        table.setAccessibleText("Danh sách người dùng");
        table.setAccessibleHelp("Dùng phím mũi tên để chọn, Enter hoặc nút Chi tiết để xem đầy đủ hồ sơ.");
        Label emptyTitle = new Label("Không có người dùng phù hợp với bộ lọc.");
        emptyTitle.setWrapText(true);
        emptyTitle.getStyleClass().add("empty-state-title");
        Button reset = button("Xóa bộ lọc", "empty-clear-user-filters");
        reset.setOnAction(event -> clearFilters());
        VBox empty = new VBox(12, emptyTitle, reset);
        empty.setAlignment(Pos.CENTER);
        empty.getStyleClass().add("empty-state");
        table.setPlaceholder(empty);
        table.setMinHeight(160);
        table.setPrefHeight(300);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        TableColumn<UserRow, Long> id = column("ID", UserRow::id, 40);
        id.setMaxWidth(56);
        TableColumn<UserRow, String> username = column("Tên đăng nhập", UserRow::username, 105);
        TableColumn<UserRow, String> name = column("Họ tên", UserRow::fullName, 110);
        TableColumn<UserRow, String> email = column("Email", UserRow::email, 130);
        TableColumn<UserRow, UserRow.Status> status = column("Trạng thái", UserRow::status, 96);
        status.setMaxWidth(112);
        status.setCellFactory(ignored -> new TableCell<>() {
            private final Label badge = new Label();
            @Override protected void updateItem(UserRow.Status value, boolean empty) {
                super.updateItem(value, empty);
                setText(null);
                setGraphic(null);
                setAccessibleText(null);
                if (!empty && value != null) {
                    badge.setText(value.label());
                    badge.getStyleClass().setAll("status-badge", "status-" + value.name().toLowerCase(Locale.ROOT));
                    setGraphic(badge);
                    setAccessibleText(value.label());
                }
            }
        });
        TableColumn<UserRow, Boolean> online = column("Trực tuyến", UserRow::online, 90);
        online.setMaxWidth(100);
        online.setCellFactory(ignored -> new TableCell<>() {
            @Override protected void updateItem(Boolean value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : value ? "Online" : "—");
            }
        });
        TableColumn<UserRow, OffsetDateTime> created = column("Ngày tạo", UserRow::createdAt, 125);
        created.setMaxWidth(160);
        created.setCellFactory(ignored -> new TableCell<>() {
            @Override protected void updateItem(OffsetDateTime value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : AdminFormat.dateTime(value));
            }
        });
        // So sánh ngày bằng kiểu thời gian, không sắp xếp chuỗi dd/MM/yyyy.
        created.setSortType(TableColumn.SortType.DESCENDING);
        name.setComparator(Collator.getInstance(Locale.forLanguageTag("vi-VN"))::compare);
        table.getColumns().addAll(List.of(id, username, name, email, status, online, created));
        table.getSortOrder().add(created);
    }

    private static <T> TableColumn<UserRow, T> column(String title,
            java.util.function.Function<UserRow, T> value, double width) {
        TableColumn<UserRow, T> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        column.setPrefWidth(width);
        column.setMinWidth(width);
        column.setCellFactory(ignored -> new TableCell<>() {
            private final Tooltip fullValue = new Tooltip();
            @Override protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                String text = empty || item == null ? null : item.toString();
                setText(text);
                fullValue.setText(text);
                setTooltip(text == null ? null : fullValue);
                setAccessibleText(text);
            }
        });
        return column;
    }

    // ---- Tải dữ liệu ----

    private void autoReload() {
        fetch(false, selectedId(), null);
    }

    @Override
    public void reload() {
        fetch(true, selectedId(), null);
    }

    private Long selectedId() {
        UserRow selected = table.getSelectionModel().getSelectedItem();
        return selected == null ? null : selected.id();
    }

    @Override
    public void deactivate() {
        debounce.stop();
        load.cancel();
        action.cancel();
        if (busy) {
            busy = false;
            updateActions();
        }
    }

    /**
     * Tải lại danh sách từ Server và chọn lại dòng theo {@code reselectId}.
     * {@code notShownNote} được nối vào phản hồi nếu dòng không còn khớp bộ lọc.
     */
    private void fetch(boolean force, Long reselectId, String notShownNote) {
        String fullName = AdminFilters.blankToNull(nameFilter.getText());
        String username = AdminFilters.blankToNull(usernameFilter.getText());
        int statusIndex = statusFilter.getSelectionModel().getSelectedIndex() - 1;
        String status = statusIndex < 0 ? null : UserRow.Status.values()[statusIndex].name();
        String key = Objects.toString(fullName, "\u0000")
                + "|" + Objects.toString(username, "\u0000")
                + "|" + Objects.toString(status, "\u0000");
        if (!force && key.equals(lastKey)) {
            return;
        }
        lastKey = key;
        resultCount.setText("Đang tải…");
        load.run(() -> service.listUsers(new AdminUserFilterDTO(fullName, username, status, "CREATED_AT", "DESC"))
                        .thenApply(list -> AdminRows.map(list, UserRow::from)),
                result -> {
                    rows.setAll(result);
                    AdminTableSupport.showError(error, null);
                    updateCounts();
                    boolean selected = false;
                    if (reselectId != null) {
                        UserRow match = rows.stream().filter(row -> row.id() == reselectId).findFirst().orElse(null);
                        if (match != null) {
                            table.getSelectionModel().select(match);
                            table.scrollTo(match);
                            selected = true;
                        }
                    }
                    if (!selected && notShownNote != null) {
                        feedback.setText(feedback.getText() + notShownNote);
                    }
                    updateActions();
                },
                message -> {
                    lastKey = null;
                    rows.clear();
                    AdminTableSupport.showError(error, message);
                    summary.setText("");
                    resultCount.setText("Không tải được dữ liệu");
                    updateActions();
                });
    }

    private void clearFilters() {
        nameFilter.clear();
        usernameFilter.clear();
        statusFilter.getSelectionModel().selectFirst();
        debounce.now();
    }

    private void updateCounts() {
        long active = rows.stream().filter(row -> row.status() == UserRow.Status.ACTIVE).count();
        long locked = rows.stream().filter(row -> row.status() == UserRow.Status.LOCKED).count();
        summary.setText("%d kết quả · %d hoạt động · %d đã khóa · %d đã xóa".formatted(
                rows.size(), active, locked, rows.size() - active - locked));
        resultCount.setText("%d người dùng khớp bộ lọc".formatted(rows.size()));
    }

    private boolean isSelf(UserRow row) {
        return row.id() == currentAdmin.id();
    }

    private void updateActions() {
        UserRow row = table.getSelectionModel().getSelectedItem();
        boolean missing = row == null;
        boolean deleted = !missing && row.status() == UserRow.Status.DELETED;
        boolean self = !missing && isSelf(row);
        detail.setDisable(missing);
        loginHistory.setDisable(missing);
        friends.setDisable(missing);
        edit.setDisable(missing || deleted || busy);
        password.setDisable(missing || deleted || busy);
        randomPassword.setDisable(missing || deleted || busy);
        lock.setDisable(missing || deleted || self || busy);
        remove.setDisable(missing || deleted || self || busy);
        lock.setText(!missing && row.status() == UserRow.Status.LOCKED ? "Mở khóa" : "Khóa");
        String reason = missing ? "Chọn một người dùng để xem hoặc thao tác."
                : deleted ? row.username() + " · Tài khoản đã xóa chỉ được xem, không thể khôi phục."
                : self ? row.username() + " · Không thể tự khóa hoặc tự xóa tài khoản đang đăng nhập."
                : row.username() + " · " + row.fullName();
        selectionHint.setText(reason);
        lock.setTooltip(new Tooltip(reason));
        remove.setTooltip(new Tooltip(reason));
    }

    // ---- Thao tác ----

    private void openProfile(boolean readOnly) {
        UserRow row = table.getSelectionModel().getSelectedItem();
        if (row == null) { return; }
        new UserEditDialog(this, service, row, readOnly).showAndWait()
                .ifPresent(saved -> afterSave(saved, "Đã cập nhật hồ sơ " + saved.username() + "."));
    }

    private void afterSave(shared.dto.UserDTO saved, String message) {
        if (saved.id() == currentAdmin.id()) {
            currentAdmin = saved;
            onSelfUpdated.accept(saved);
        }
        feedback.setText(message);
        fetch(true, saved.id(), " Người dùng này không khớp bộ lọc hiện tại.");
    }

    private void openRelatedDialog(boolean history) {
        UserRow row = table.getSelectionModel().getSelectedItem();
        if (row == null) {
            return;
        }
        if (history) {
            new UserLoginHistoryDialog(this, service, row).showAndWait();
        } else {
            new UserFriendsDialog(this, service, row).showAndWait();
        }
    }

    private void changeStatus(boolean deleting) {
        UserRow row = table.getSelectionModel().getSelectedItem();
        if (row == null || busy || isSelf(row)) { return; }
        UserRow.Status next = deleting ? UserRow.Status.DELETED
                : row.status() == UserRow.Status.LOCKED ? UserRow.Status.ACTIVE : UserRow.Status.LOCKED;
        String title = deleting ? "Xóa mềm" : next == UserRow.Status.LOCKED ? "Khóa tài khoản" : "Mở khóa tài khoản";
        String question = deleting
                ? "Xóa mềm “" + row.username() + "”? Tài khoản đã xóa không thể sửa hoặc khôi phục; "
                        + "người dùng đang trực tuyến sẽ bị đăng xuất ngay."
                : next == UserRow.Status.LOCKED
                        ? "Khóa tài khoản “" + row.username() + "”? Người dùng đang trực tuyến sẽ bị đăng xuất ngay."
                        : "Mở khóa tài khoản “" + row.username() + "”?";
        if (!AdminDialogs.confirm(this, title, question)) { return; }
        busy = true;
        updateActions();
        action.run(() -> service.changeUserStatus(row.id(), next.name()),
                result -> {
                    busy = false;
                    String done = deleting ? "Đã xóa mềm tài khoản " : next == UserRow.Status.LOCKED
                            ? "Đã khóa tài khoản " : "Đã mở khóa tài khoản ";
                    feedback.setText(done + row.username() + "."
                            + (result.sessionRevoked() ? " Phiên đang mở của người dùng đã bị ngắt." : ""));
                    fetch(true, row.id(), null);
                },
                message -> {
                    busy = false;
                    updateActions();
                    AdminDialogs.information(this, "Không thể thực hiện", message);
                });
    }

    private void resetPasswordByEmail() {
        UserRow row = table.getSelectionModel().getSelectedItem();
        if (row == null || busy || row.status() == UserRow.Status.DELETED) { return; }
        if (!AdminDialogs.confirm(this, "Khởi tạo lại mật khẩu",
                "Tạo mật khẩu ngẫu nhiên cho “" + row.username() + "” và gửi tới email " + row.email()
                        + "? Mật khẩu cũ không dùng được nữa; người dùng đang trực tuyến sẽ bị đăng xuất.")) {
            return;
        }
        busy = true;
        updateActions();
        feedback.setText("Đang tạo mật khẩu mới và gửi email cho " + row.username() + "…");
        action.run(() -> service.resetPasswordByEmail(row.id()),
                ignored -> {
                    busy = false;
                    updateActions();
                    feedback.setText("Đã khởi tạo lại mật khẩu cho " + row.username()
                            + " và gửi mật khẩu mới tới " + row.email() + ".");
                },
                message -> {
                    busy = false;
                    updateActions();
                    feedback.setText("");
                    AdminDialogs.information(this, "Không thể khởi tạo lại mật khẩu", message);
                });
    }

    private void openPasswordDialog() {
        UserRow row = table.getSelectionModel().getSelectedItem();
        if (row == null || busy) { return; }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Cập nhật mật khẩu");
        dialog.setHeaderText(row.username());
        AdminDialogs.prepare(dialog, this);
        PasswordField first = new PasswordField();
        PasswordField second = new PasswordField();
        first.setId("password-new");
        second.setId("password-confirm");
        Label dialogError = new Label();
        dialogError.getStyleClass().add("validation-message");
        dialogError.setWrapText(true);
        dialogError.setMaxWidth(380);
        dialogError.setFocusTraversable(true);
        AdminTableSupport.showError(dialogError, null);
        Label note = new Label("Mật khẩu từ 6 ký tự, tối đa 72 byte. Người dùng đang trực tuyến sẽ bị đăng xuất.");
        note.setWrapText(true);
        note.getStyleClass().add("muted");
        VBox body = new VBox(10, filterField("Mật khẩu mới", first),
                filterField("Xác nhận mật khẩu", second), dialogError, note);
        dialog.getDialogPane().setContent(body);
        ButtonType cancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType submit = new ButtonType("Cập nhật", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(cancel, submit);
        Button submitButton = (Button) dialog.getDialogPane().lookupButton(submit);
        AdminAsync.Latest update = new AdminAsync.Latest(body);
        dialog.setOnHidden(event -> {
            update.cancel();
            first.clear();
            second.clear();
        });
        boolean[] working = {false};
        submitButton.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            if (working[0]) { return; }
            if (first.getText().isEmpty() || !first.getText().equals(second.getText())) {
                AdminTableSupport.showError(dialogError, "Mật khẩu không được trống và hai ô phải giống nhau.");
                dialog.getDialogPane().getScene().getWindow().sizeToScene();
                dialogError.requestFocus();
                return;
            }
            working[0] = true;
            AdminTableSupport.showError(dialogError, null);
            first.setDisable(true);
            second.setDisable(true);
            submitButton.setDisable(true);
            submitButton.setText("Đang cập nhật…");
            String newPassword = first.getText();
            update.run(() -> service.resetPassword(row.id(), newPassword),
                    ignored -> {
                        working[0] = false;
                        feedback.setText("Đã cập nhật mật khẩu cho " + row.username() + ".");
                        dialog.close();
                    },
                    message -> {
                        working[0] = false;
                        first.setDisable(false);
                        second.setDisable(false);
                        submitButton.setDisable(false);
                        submitButton.setText("Cập nhật");
                        AdminTableSupport.showError(dialogError, message);
                        dialog.getDialogPane().getScene().getWindow().sizeToScene();
                    });
        });
        dialog.showAndWait();
    }

    private static VBox filterField(String labelText, Node control) {
        Label label = new Label(labelText);
        label.setLabelFor(control);
        label.getStyleClass().add("filter-label");
        VBox box = new VBox(5, label, control);
        if (control instanceof TextField) {
            HBox.setHgrow(box, Priority.ALWAYS);
            box.setMinWidth(110);
        }
        return box;
    }

    private static Button button(String label, String id) {
        Button button = new Button(label);
        button.setId(id);
        button.getStyleClass().add("secondary-button");
        return button;
    }
}
