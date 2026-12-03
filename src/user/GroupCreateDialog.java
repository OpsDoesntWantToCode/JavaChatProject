package user;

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
import user.UserUiModel.GroupDetailResult;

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
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.initStyle(StageStyle.TRANSPARENT);
        dialog.initOwner(parentStage);
        dialog.setTitle("Tạo nhóm trò chuyện mới");

        VBox root = new VBox(16);
        root.setPadding(new Insets(24));
        root.getStyleClass().add("settings-dialog-card");
        root.setStyle(
            "-fx-background-color: #1A1C23; " +
            "-fx-border-color: #2A2D35; " +
            "-fx-border-radius: 14px; " +
            "-fx-background-radius: 14px; " +
            "-fx-border-width: 1px; " +
            "-fx-effect: dropshadow(three-pass-box, rgba(0, 0, 0, 0.65), 32, 0, 0, 10);"
        );

        // 1. Tiêu đề hộp thoại
        HBox headerRow = new HBox(8);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        Label lblHeader = new Label("Tạo nhóm trò chuyện mới");
        lblHeader.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_USERS, 0.85, "#4E6BF2"));
        lblHeader.setGraphicTextGap(8);
        lblHeader.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnClose = new Button();
        btnClose.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_CLOSE, 0.75, "#8E929B"));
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

        // 2. Ô nhập Tên nhóm (cao 44px, bo góc 9px)
        VBox nameGroup = new VBox(6);
        Label lblName = new Label("TÊN NHÓM *");
        lblName.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");

        TextField txtGroupName = new TextField();
        txtGroupName.setPromptText("Nhập tên nhóm trò chuyện (ví dụ: Nhóm Đồ Án Java 2026)...");
        txtGroupName.getStyleClass().add("text-field");
        txtGroupName.setStyle("-fx-pref-height: 44px; -fx-background-radius: 9px; -fx-border-radius: 9px; -fx-padding: 0 14px;");

        nameGroup.getChildren().addAll(lblName, txtGroupName);

        // 3. Công tắc mã hóa nhóm mô phỏng (Mục 12.g).
        HBox e2eeBox = new HBox(10);
        e2eeBox.setAlignment(Pos.CENTER_LEFT);
        e2eeBox.setStyle("-fx-background-color: #141824; -fx-border-color: #263354; -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 12px 14px;");

        CheckBox chkE2ee = new CheckBox("Bật mã hóa nhóm (AES-GCM 256-bit phía máy chủ)");
        chkE2ee.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_LOCK, 0.75, "#A0C0FF"));
        chkE2ee.setGraphicTextGap(6);
        chkE2ee.setSelected(true);
        chkE2ee.setStyle("-fx-text-fill: #A0C0FF; -fx-font-size: 13px; -fx-font-weight: bold;");

        VBox e2eeInfo = new VBox(2);
        Label lblSubE2ee = new Label("Tin nhắn nhóm được mã hóa AES-GCM khi lưu trên cơ sở dữ liệu.");
        lblSubE2ee.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted;");
        e2eeInfo.getChildren().addAll(chkE2ee, lblSubE2ee);
        e2eeBox.getChildren().add(e2eeInfo);

        // 4. Danh sách chọn thành viên từ Danh bạ bạn bè
        VBox friendsGroup = new VBox(6);
        Label lblSelectFriends = new Label("CHỌN THÀNH VIÊN BAN ĐẦU (Tối thiểu 1 người)");
        lblSelectFriends.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");

        ObservableList<FriendSelectable> friends = FXCollections.observableArrayList();
        IntegerProperty selectedCount = new SimpleIntegerProperty(0);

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
        txtExtraUsernames.setStyle("-fx-pref-height: 36px; -fx-background-radius: 8px; -fx-border-radius: 8px; -fx-padding: 0 12px;");

        ListView<FriendSelectable> listView = new ListView<>(friends);
        listView.setPrefHeight(160);
        listView.getStyleClass().add("transparent-scroll");
        listView.setStyle("-fx-background-color: -bg-input; -fx-control-inner-background: -bg-input; -fx-border-color: -border-subtle; -fx-border-radius: 8px; -fx-background-radius: 8px;");

        listView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(FriendSelectable item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    setStyle("-fx-background-color: transparent;");
                } else {
                    HBox row = new HBox(10);
                    row.setAlignment(Pos.CENTER_LEFT);
                    row.setPadding(new Insets(6, 10, 6, 10));
                    row.setStyle("-fx-background-color: transparent; -fx-background-radius: 6px;");
                    row.setCursor(javafx.scene.Cursor.HAND);
                    row.setOnMouseEntered(e -> row.setStyle("-fx-background-color: #1E2129; -fx-background-radius: 6px;"));
                    row.setOnMouseExited(e -> row.setStyle("-fx-background-color: transparent; -fx-background-radius: 6px;"));
                    row.setOnMouseClicked(e -> {
                        if (e.getTarget() != null && !e.getTarget().toString().contains("CheckBox") && !e.getTarget().toString().contains("box") && !e.getTarget().toString().contains("mark")) {
                            item.setSelected(!item.isSelected());
                        }
                    });

                    CheckBox chk = new CheckBox();
                    chk.selectedProperty().bindBidirectional(item.selectedProperty());

                    Circle avt = new Circle(14, Color.web("#4E6BF2"));
                    Label lblInitial = new Label(item.getName().substring(0, 1));
                    lblInitial.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #FFFFFF;");
                    StackPane avtBox = new StackPane(avt, lblInitial);

                    VBox meta = new VBox(1);
                    Label lblN = new Label(item.getName());
                    lblN.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
                    Label lblU = new Label(item.getUsername());
                    lblU.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted;");
                    meta.getChildren().addAll(lblN, lblU);

                    row.getChildren().addAll(chk, avtBox, meta);
                    setGraphic(row);
                    setText(null);
                    setStyle("-fx-background-color: transparent;");
                }
            }
        });

        friendsGroup.getChildren().addAll(lblSelectFriends, listView, txtExtraUsernames);

        // 5. Nút Thao tác dưới đáy
        HBox buttonBar = new HBox(10);
        buttonBar.setAlignment(Pos.CENTER_RIGHT);
        buttonBar.setPadding(new Insets(8, 0, 0, 0));

        Button btnCancel = new Button("Hủy");
        btnCancel.getStyleClass().add("btn-secondary");
        btnCancel.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(dialog, root));
        JavaFXTheme.applyTactileButton(btnCancel);

        Button btnCreate = new Button("Tạo nhóm");
        btnCreate.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_USERS, 0.8, "#FFFFFF"));
        btnCreate.setGraphicTextGap(6);
        btnCreate.getStyleClass().add("btn-primary");
        btnCreate.setStyle("-fx-pref-height: 40px; -fx-padding: 0 20px;");
        JavaFXTheme.applyTactileButton(btnCreate);

        // Ràng buộc bảo đảm: Chỉ kích hoạt khi tên không rỗng và có >= 1 thành viên
        btnCreate.disableProperty().bind(
            Bindings.createBooleanBinding(
                () -> txtGroupName.getText().trim().isEmpty()
                        || (selectedCount.get() <= 0 && txtExtraUsernames.getText().trim().isEmpty()),
                txtGroupName.textProperty(),
                selectedCount,
                txtExtraUsernames.textProperty()
            )
        );

        btnCreate.setOnAction(e -> {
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

            btnCancel.setDisable(true);
            api.createGroup(new GroupCreateRequestDTO(gName, isEncrypted, List.copyOf(chosenUsernames)))
                    .whenComplete((result, ex) -> Platform.runLater(() -> {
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

        Scene scene = new Scene(root, 460, 520);
        scene.setFill(Color.TRANSPARENT);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                JavaFXTheme.closeModalWithAnimation(dialog, root);
            }
        });
        java.net.URL cssUrl = getClass().getResource("theme.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        dialog.setScene(scene);
        dialog.setResizable(false);
        dialog.setOnShown(e -> JavaFXTheme.applyModalEntrance(root));
        dialog.showAndWait();
    }
}
