package admin.presentation;

import admin.network.AdminServiceClient;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import shared.dto.AdminUserCreateDTO;
import shared.dto.AdminUserUpdateDTO;
import shared.dto.UserDTO;

/** Form hồ sơ thêm/sửa/xem trong A2; lưu qua Server. */
final class UserEditDialog extends Dialog<UserDTO> {
    private boolean busy;

    UserEditDialog(Node owner, AdminServiceClient service, UserRow current, boolean readOnly) {
        boolean creating = current == null;
        setTitle(readOnly ? "Chi tiết người dùng" : creating ? "Thêm người dùng" : "Cập nhật hồ sơ");
        setHeaderText(creating ? "Hồ sơ mới · Trạng thái Hoạt động · Vai trò USER" : current.username());
        AdminDialogs.prepare(this, owner);
        getDialogPane().setPrefWidth(520);
        getDialogPane().setId("user-edit-dialog");
        TextField username = field("profile-username", creating ? "" : current.username());
        TextField name = field("profile-name", creating ? "" : current.fullName());
        TextField email = field("profile-email", creating ? "" : current.email());
        TextArea address = new TextArea(creating || current.address() == null ? "" : current.address());
        address.setId("profile-address");
        address.setPrefRowCount(2);
        address.setWrapText(true);
        DatePicker dob = new DatePicker(creating ? null : current.dob());
        dob.setConverter(new StringConverter<>() {
            @Override public String toString(LocalDate value) {
                return AdminDateRange.format(value);
            }
            @Override public LocalDate fromString(String value) {
                try {
                    return AdminDateRange.parseDate(value);
                } catch (DateTimeException ex) {
                    return dob.getValue();
                }
            }
        });
        dob.setId("profile-dob");
        dob.setPromptText("dd/MM/yyyy");
        ComboBox<UserRow.Gender> gender = new ComboBox<>();
        gender.getItems().addAll(UserRow.Gender.values());
        gender.setValue(creating ? null : current.gender());
        gender.setPromptText("Chưa cung cấp");
        gender.setId("profile-gender");
        Button clearGender = new Button("Bỏ chọn");
        clearGender.getStyleClass().add("secondary-button");
        clearGender.setOnAction(event -> gender.setValue(null));
        HBox genders = new HBox(8, gender, clearGender);
        PasswordField password = new PasswordField();
        password.setId("profile-password");
        PasswordField confirm = new PasswordField();
        confirm.setId("profile-password-confirm");

        GridPane form = new GridPane();
        form.setHgap(16);
        form.setVgap(12);
        form.setPadding(new Insets(8, 0, 8, 0));
        ColumnConstraints labelColumn = new ColumnConstraints(130);
        ColumnConstraints fieldColumn = new ColumnConstraints(0, 300, Double.MAX_VALUE);
        fieldColumn.setHgrow(Priority.ALWAYS);
        form.getColumnConstraints().setAll(labelColumn, fieldColumn);
        Node[] controls = {username, name, address, dob, genders, email};
        String[] labels = {"Username *", "Họ tên *", "Địa chỉ", "Ngày sinh", "Giới tính", "Email *"};
        int row = 0;
        for (int index = 0; index < controls.length; index++) {
            Label label = new Label(labels[index]);
            label.setLabelFor(controls[index] == genders ? gender : controls[index]);
            form.add(label, 0, row);
            form.add(controls[index], 1, row);
            GridPane.setHgrow(controls[index], Priority.ALWAYS);
            row++;
        }
        if (creating) {
            Label passwordLabel = new Label("Mật khẩu *");
            passwordLabel.setLabelFor(password);
            Label confirmLabel = new Label("Xác nhận mật khẩu *");
            confirmLabel.setLabelFor(confirm);
            form.addRow(row++, passwordLabel, password);
            form.addRow(row++, confirmLabel, confirm);
        } else {
            form.addRow(row++, new Label("Trạng thái / Quyền"),
                    new Label(current.status().label() + " / " + current.role().name()));
            if (readOnly) {
                form.addRow(row++, new Label("Trực tuyến"), new Label(current.online() ? "Online" : "Offline"));
            }
            form.addRow(row++, new Label("Ngày tạo"), new Label(AdminFormat.dateTime(current.createdAt())));
        }
        username.setEditable(!readOnly);
        name.setEditable(!readOnly);
        email.setEditable(!readOnly);
        address.setEditable(!readOnly);
        dob.setDisable(readOnly);
        gender.setDisable(readOnly);
        clearGender.setDisable(readOnly);
        Label error = new Label();
        error.setId("profile-error");
        error.getStyleClass().add("validation-message");
        error.setWrapText(true);
        error.setFocusTraversable(true);
        AdminTableSupport.showError(error, null);
        Label note = new Label(readOnly ? "Chế độ chỉ xem."
                : creating ? "* Bắt buộc. Mật khẩu từ 6 ký tự, tối đa 72 byte."
                : "* Bắt buộc. Không đổi được trạng thái, vai trò và mật khẩu ở đây.");
        note.setWrapText(true);
        note.getStyleClass().add("muted");
        VBox body = new VBox(8, form, error, note);
        getDialogPane().setContent(body);

        ButtonType close = new ButtonType(readOnly ? "Đóng" : "Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
        getDialogPane().getButtonTypes().add(close);
        // Dialog chỉ xem không trả ButtonType thành UserDTO khi đóng.
        setResultConverter(button -> null);
        if (readOnly) {
            return;
        }
        AdminAsync.Latest save = new AdminAsync.Latest(body);
        setOnHidden(event -> {
            save.cancel();
            password.clear();
            confirm.clear();
        });
        ButtonType saveType = new ButtonType("Lưu", ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().add(saveType);
        Button saveButton = (Button) getDialogPane().lookupButton(saveType);
        Button closeButton = (Button) getDialogPane().lookupButton(close);
        Node[] inputs = {username, name, address, dob, gender, clearGender, email, password, confirm};
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            // Không để Dialog tự đóng: kết quả chỉ được đặt khi Server xác nhận.
            event.consume();
            if (busy) {
                return;
            }
            try {
                LocalDate birth = dob.getEditor().getText().isBlank() ? null
                        : AdminDateRange.parseDate(dob.getEditor().getText());
                dob.setValue(birth);
                String pass = password.getText();
                if (creating && (pass.isEmpty() || !pass.equals(confirm.getText()))) {
                    fail(error, "Mật khẩu không được trống và hai ô phải giống nhau.");
                    return;
                }
                String addressText = address.getText() == null || address.getText().isBlank()
                        ? null : address.getText();
                String genderName = gender.getValue() == null ? null : gender.getValue().name();
                String dobIso = birth == null ? null : birth.toString();
                busy = true;
                setBusy(inputs, saveButton, closeButton, true);
                AdminTableSupport.showError(error, null);
                save.run(() -> creating
                                ? service.createUser(new AdminUserCreateDTO(username.getText(), name.getText(),
                                        addressText, dobIso, genderName, email.getText(), pass))
                                : service.updateUser(new AdminUserUpdateDTO(current.id(), username.getText(),
                                        name.getText(), addressText, dobIso, genderName, email.getText())),
                        user -> {
                            busy = false;
                            password.clear();
                            confirm.clear();
                            setResult(user);
                            close();
                        },
                        message -> {
                            busy = false;
                            setBusy(inputs, saveButton, closeButton, false);
                            password.clear();
                            confirm.clear();
                            fail(error, message);
                        });
            } catch (DateTimeParseException exception) {
                fail(error, "Ngày sinh không hợp lệ. Hãy chọn bằng lịch hoặc nhập đúng dd/MM/yyyy.");
            }
        });
    }

    private void setBusy(Node[] inputs, Button save, Button close, boolean busy) {
        for (Node input : inputs) {
            input.setDisable(busy);
        }
        save.setDisable(busy);
        close.setDisable(false);
        save.setText(busy ? "Đang lưu…" : "Lưu");
    }

    private void fail(Label error, String message) {
        AdminTableSupport.showError(error, message);
        getDialogPane().getScene().getWindow().sizeToScene();
        error.requestFocus();
    }

    private static TextField field(String id, String value) {
        TextField input = new TextField(value);
        input.setId(id);
        return input;
    }
}
