package user.presentation;

import user.network.UserServiceClient;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.UserDTO;
import user.presentation.UserUiModel.GroupDetailResult;

/**
 * Hộp thoại Modal Tạo Nhóm Chat Mới (Task U12 — GroupCreateDialog)
 * Triển khai theo chuẩn docs/ui-spec/group-chat-encryption.md (Mục 12.a):
 * - Hộp thoại modal căn giữa, bo góc radius.2xl (14px), nền -bg-card (#1B1D22)
 * - Ô nhập Tên nhóm (cao 44px, bo góc 9px)
 * - Công tắc lựa chọn mã hóa nhóm mô phỏng
 * - Danh sách chọn bạn bè với CheckBox (lấy từ ma trận dummy-data-matrix.md)
 * - Ràng buộc: Nút "Tạo nhóm" chỉ kích hoạt khi có tên nhóm và tối thiểu 1 thành viên được chọn
 */
public class GroupCreateDialog {

    public static class FriendSelectable {
        private final String id;
        private final String name;
        private final String username;
        private final BooleanProperty selected = new SimpleBooleanProperty(false);

        public FriendSelectable(String id, String name, String username) {
            this.id = id;
            this.name = name;
            this.username = username;
        }

        public String getId() { return id; }
        public String getName() { return name; }
        public String getUsername() { return username; }
        public boolean isSelected() { return selected.get(); }
        public void setSelected(boolean val) { selected.set(val); }
        public BooleanProperty selectedProperty() { return selected; }
    }

    public static class GroupResult {
        private final String groupName;
        private final boolean encrypted;
        private final List<String> memberNames;

        public GroupResult(String groupName, boolean encrypted, List<String> memberNames) {
            this.groupName = groupName;
            this.encrypted = encrypted;
            this.memberNames = memberNames;
        }

        public String getGroupName() { return groupName; }
        public boolean isEncrypted() { return encrypted; }
        public List<String> getMemberNames() { return memberNames; }
    }

    private final Stage parentStage;
    private final List<UserDTO> friendsSource;
    private final UserDTO preselectedUser;
    private final UserServiceClient api;
    private final Consumer<GroupDetailResult> onCreated;

    public GroupCreateDialog(
            Stage parentStage,
            List<UserDTO> friendsSource,
            UserDTO preselectedUser,
            UserServiceClient api,
            Consumer<GroupDetailResult> onCreated) {
        this.parentStage = parentStage;
        this.friendsSource = friendsSource != null ? friendsSource : List.of();
        this.preselectedUser = preselectedUser;
        this.api = Objects.requireNonNull(api, "api");
        this.onCreated = onCreated;
    }

    public void show() {
        createDialogStage().showAndWait();
    }

    Stage createDialogStage() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.initStyle(StageStyle.TRANSPARENT);
        dialog.initOwner(parentStage);
        dialog.setTitle("Tạo nhóm trò chuyện mới");

        VBox root = new VBox(16);
        root.setPadding(new Insets(24));
        root.getStyleClass().add("lightbox-card");

        // 1. Tiêu đề hộp thoại
        HBox headerRow = new HBox(8);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        Label lblHeader = new Label("Tạo nhóm trò chuyện mới");
        lblHeader.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnClose = new Button();
        btnClose.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 13, JavaFXTheme.IconTone.DEFAULT));
        btnClose.getStyleClass().add("dialog-close-btn");
        btnClose.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(dialog, root));
        JavaFXTheme.applyCloseButton(btnClose);

        headerRow.getChildren().addAll(lblHeader, sp, btnClose);

        // Kéo thả di chuyển hộp thoại trên màn hình
        final double[] dragDelta = new double[2];
        headerRow.setOnMousePressed(e -> {
            dragDelta[0] = dialog.getX() - e.getScreenX();
            dragDelta[1] = dialog.getY() - e.getScreenY();
        });
        headerRow.setOnMouseDragged(e -> {
            dialog.setX(e.getScreenX() + dragDelta[0]);
            dialog.setY(e.getScreenY() + dragDelta[1]);
        });

        // 2. Ô nhập Tên nhóm (cao 42px, bo góc 8px chuẩn lưới 8pt)
        VBox nameGroup = new VBox(6);
        HBox lblName = JavaFXTheme.createFieldLabel("Tên nhóm", true);

        TextField txtGroupName = new TextField();
        txtGroupName.setPromptText("Nhập tên nhóm trò chuyện (ví dụ: Nhóm Đồ Án Java 21)...");
        txtGroupName.getStyleClass().add("text-field");
        txtGroupName.setStyle("-fx-pref-height: 42px; -fx-background-radius: 8px; -fx-border-radius: 8px; -fx-padding: 0 14px;");

        nameGroup.getChildren().addAll(lblName, txtGroupName);

        // 3. Công tắc mã hóa nhóm AES-GCM phía máy chủ
        HBox e2eeBox = new HBox(10);
        e2eeBox.setAlignment(Pos.CENTER_LEFT);
        e2eeBox.getStyleClass().addAll("e2ee-option-box", "e2ee-option-box-active");
        e2eeBox.setCursor(javafx.scene.Cursor.HAND);

        CheckBox chkE2ee = new CheckBox("Bật mã hóa nhóm (AES-GCM 256-bit phía máy chủ)");
        chkE2ee.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_LOCK, 15, JavaFXTheme.IconTone.ACCENT));
        chkE2ee.setGraphicTextGap(7);
        chkE2ee.setSelected(true);
        chkE2ee.setStyle("-fx-text-fill: -accent-primary; -fx-font-size: 13px; -fx-font-weight: bold;");

        chkE2ee.selectedProperty().addListener((obs, ov, selected) -> {
            if (Boolean.TRUE.equals(selected)) {
                if (!e2eeBox.getStyleClass().contains("e2ee-option-box-active")) {
                    e2eeBox.getStyleClass().add("e2ee-option-box-active");
                }
                chkE2ee.setStyle("-fx-text-fill: -accent-primary; -fx-font-size: 13px; -fx-font-weight: bold;");
            } else {
                e2eeBox.getStyleClass().remove("e2ee-option-box-active");
                chkE2ee.setStyle("-fx-text-fill: -text-normal; -fx-font-size: 13px; -fx-font-weight: bold;");
            }
        });
        e2eeBox.setOnMouseClicked(e -> {
            if (e.getTarget() == e2eeBox) {
                chkE2ee.setSelected(!chkE2ee.isSelected());
            }
        });
        e2eeBox.getChildren().add(chkE2ee);

        // 4. Danh sách chọn thành viên từ Danh bạ bạn bè
        VBox friendsGroup = new VBox(8);
        Label lblSelectFriends = new Label();
        lblSelectFriends.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");

        ObservableList<FriendSelectable> friends = FXCollections.observableArrayList();
        IntegerProperty selectedCount = new SimpleIntegerProperty(0);
        lblSelectFriends.textProperty().bind(Bindings.createStringBinding(
                () -> "CHỌN THÀNH VIÊN TỪ BẠN BÈ (Đã chọn: " + selectedCount.get() + ")",
                selectedCount));

        boolean preselectedInFriends = false;
        for (UserDTO f : friendsSource) {
            String displayName = f.fullName() != null && !f.fullName().isBlank() ? f.fullName() : "@" + f.username();
            FriendSelectable item = new FriendSelectable(String.valueOf(f.id()), displayName, f.username());
            item.selectedProperty().addListener((obs, ov, nv) ->
                    selectedCount.set(selectedCount.get() + (Boolean.TRUE.equals(nv) ? 1 : -1)));
            if (preselectedUser != null && f.id() == preselectedUser.id()) {
                item.setSelected(true);
                preselectedInFriends = true;
            }
            friends.add(item);
        }
        if (preselectedUser != null && !preselectedInFriends) {
            String displayName = preselectedUser.fullName() != null && !preselectedUser.fullName().isBlank()
                    ? preselectedUser.fullName() : "@" + preselectedUser.username();
            FriendSelectable extra = new FriendSelectable(
                    String.valueOf(preselectedUser.id()), displayName, preselectedUser.username());
            extra.selectedProperty().addListener((obs, ov, nv) ->
                    selectedCount.set(selectedCount.get() + (Boolean.TRUE.equals(nv) ? 1 : -1)));
            extra.setSelected(true);
            friends.add(0, extra);
        }

        TextField txtExtraUsernames = new TextField();
        txtExtraUsernames.setPromptText("Hoặc nhập thêm @username (cách nhau bởi dấu phẩy)...");
        txtExtraUsernames.getStyleClass().add("text-field");
        txtExtraUsernames.setStyle("-fx-pref-height: 40px; -fx-background-radius: 8px; -fx-border-radius: 8px; -fx-padding: 0 12px;");

        ListView<FriendSelectable> listView = new ListView<>(friends);
        double dynamicListH = Math.max(88, Math.min(200, friends.size() * 48.0 + 16));
        listView.setMinHeight(88);
        listView.setPrefHeight(dynamicListH);
        listView.setMaxHeight(200);
        listView.getStyleClass().add("transparent-scroll");
        listView.setStyle("-fx-background-color: -bg-card; -fx-control-inner-background: -bg-card; -fx-border-color: -border-subtle; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-padding: 4px;");

        listView.setCellFactory(lv -> new ListCell<>() {
            private FriendSelectable boundItem;
            private final CheckBox chk = new CheckBox();
            private final Circle avt = new Circle(14);
            private final Label lblInitial = new Label();
            private final StackPane avtBox = new StackPane(avt, lblInitial);
            private final Label lblDisplay = new Label();
            private final HBox row = new HBox(10, chk, avtBox, lblDisplay);
            private final javafx.beans.value.ChangeListener<Boolean> selectionListener =
                    (obs, ov, nv) -> applyRowState(Boolean.TRUE.equals(nv), false);

            {
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(7, 10, 7, 10));
                row.setCursor(javafx.scene.Cursor.HAND);
                lblInitial.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");
                lblDisplay.setStyle("-fx-font-size: 13px; -fx-font-weight: 500; -fx-text-fill: -text-normal;");
                row.setOnMouseEntered(e -> {
                    if (boundItem != null && !boundItem.isSelected()) {
                        applyRowState(false, true);
                    }
                });
                row.setOnMouseExited(e -> {
                    if (boundItem != null) {
                        applyRowState(boundItem.isSelected(), false);
                    }
                });
                row.setOnMouseClicked(e -> {
                    if (boundItem != null && e.getTarget() != null
                            && !e.getTarget().toString().contains("CheckBox")
                            && !e.getTarget().toString().contains("box")
                            && !e.getTarget().toString().contains("mark")) {
                        boundItem.setSelected(!boundItem.isSelected());
                    }
                });
            }

            private void applyRowState(boolean selected, boolean hovered) {
                if (selected) {
                    row.setStyle("-fx-background-color: -accent-soft; -fx-background-radius: 8px;");
                } else if (hovered) {
                    row.setStyle("-fx-background-color: -bg-hover; -fx-background-radius: 8px;");
                } else {
                    row.setStyle("-fx-background-color: transparent; -fx-background-radius: 8px;");
                }
            }

            @Override
            protected void updateItem(FriendSelectable item, boolean empty) {
                super.updateItem(item, empty);
                if (boundItem != null) {
                    chk.selectedProperty().unbindBidirectional(boundItem.selectedProperty());
                    boundItem.selectedProperty().removeListener(selectionListener);
                    boundItem = null;
                }
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    setStyle("-fx-background-color: transparent;");
                } else {
                    boundItem = item;
                    chk.selectedProperty().bindBidirectional(item.selectedProperty());
                    item.selectedProperty().addListener(selectionListener);

                    UserUiModel.AvatarTone tone = JavaFXTheme.avatarTone(item.getName());
                    avt.setFill(Color.web(tone.bgHex()));
                    lblInitial.setText(UserUiModel.initials(item.getName()));
                    lblInitial.setStyle("-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");

                    String rawUser = item.getUsername() != null ? item.getUsername().trim() : "";
                    String handle = rawUser.startsWith("@") ? rawUser : ("@" + rawUser);
                    lblDisplay.setText(rawUser.isEmpty() ? item.getName() : item.getName() + " (" + handle + ")");

                    applyRowState(item.isSelected(), false);
                    setGraphic(row);
                    setText(null);
                    setStyle("-fx-background-color: transparent; -fx-padding: 2 4 2 4;");
                }
            }
        });

        friendsGroup.getChildren().addAll(lblSelectFriends, listView, txtExtraUsernames);

        // 5. Nút Thao tác dưới đáy
        HBox buttonBar = new HBox(10);
        buttonBar.setAlignment(Pos.CENTER_RIGHT);
        buttonBar.setPadding(new Insets(4, 0, 0, 0));

        Button btnCancel = new Button("Hủy");
        btnCancel.getStyleClass().add("btn-secondary");
        btnCancel.setStyle("-fx-pref-height: 40px; -fx-padding: 0 18px;");
        btnCancel.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(dialog, root));
        JavaFXTheme.applyTactileButton(btnCancel);

        Button btnCreate = new Button();
        btnCreate.textProperty().bind(Bindings.createStringBinding(
                () -> selectedCount.get() > 0 ? "Tạo nhóm (" + selectedCount.get() + ")" : "Tạo nhóm",
                selectedCount));
        btnCreate.getStyleClass().add("btn-primary");
        btnCreate.setStyle("-fx-pref-height: 40px; -fx-padding: 0 20px;");
        JavaFXTheme.applyTactileButton(btnCreate);

        javafx.beans.property.BooleanProperty submitting = new javafx.beans.property.SimpleBooleanProperty(false);

        // Ràng buộc bảo đảm: Chỉ kích hoạt khi tên không rỗng, có >= 1 thành viên và không đang gửi
        btnCreate.disableProperty().bind(
            submitting.or(Bindings.createBooleanBinding(
                () -> txtGroupName.getText().trim().isEmpty()
                        || (selectedCount.get() <= 0 && txtExtraUsernames.getText().trim().isEmpty()),
                txtGroupName.textProperty(),
                selectedCount,
                txtExtraUsernames.textProperty()
            ))
        );

        btnCreate.setOnAction(e -> {
            if (submitting.get()) {
                return;
            }
            String gName = txtGroupName.getText().trim();
            boolean isEncrypted = chkE2ee.isSelected();
            Set<String> chosenUsernames = new LinkedHashSet<>();
            for (FriendSelectable f : friends) {
                if (f.isSelected()) {
                    chosenUsernames.add(f.getUsername());
                }
            }
            String extraRaw = txtExtraUsernames.getText().trim();
            if (!extraRaw.isEmpty()) {
                for (String token : extraRaw.split("[,;\\s]+")) {
                    String cleaned = token.trim();
                    if (!cleaned.isEmpty()) {
                        chosenUsernames.add(cleaned);
                    }
                }
            }

            submitting.set(true);
            btnCancel.setDisable(true);
            api.createGroup(new GroupCreateRequestDTO(gName, isEncrypted, List.copyOf(chosenUsernames)))
                    .whenComplete((result, ex) -> Platform.runLater(() -> {
                        submitting.set(false);
                        btnCancel.setDisable(false);
                        if (ex != null) {
                            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                            JavaFXTheme.showInfoAlert(dialog, "Không thể tạo nhóm", null, cause.getMessage());
                            return;
                        }
                        if (onCreated != null) {
                            onCreated.accept(result);
                        }
                        JavaFXTheme.closeModalWithAnimation(dialog, root);
                    }));
        });

        buttonBar.getChildren().addAll(btnCancel, btnCreate);

        root.getChildren().addAll(headerRow, nameGroup, e2eeBox, friendsGroup, buttonBar);
        root.setPrefWidth(500);

        StackPane modalWrap = JavaFXTheme.wrapModalCard(root);
        Scene scene = new Scene(modalWrap);
        scene.setFill(Color.TRANSPARENT);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                JavaFXTheme.closeModalWithAnimation(dialog, root);
            }
        });
        java.net.URL cssUrl = getClass().getResource("/user/theme.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }
        JavaFXTheme.applySavedTheme(scene);

        dialog.setScene(scene);
        dialog.setResizable(false);
        dialog.setOnShown(e -> {
            JavaFXTheme.centerStageOnOwner(dialog, parentStage);
            JavaFXTheme.applyModalEntrance(root);
        });
        return dialog;
    }
}
