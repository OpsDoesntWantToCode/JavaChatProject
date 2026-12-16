package user.presentation;

import user.network.UserServiceClient;

import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.application.Platform;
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
import javafx.stage.Window;
import shared.dto.UpdateProfileRequestDTO;
import shared.dto.UserDTO;

/**
 * Hộp thoại Cài đặt & Hồ sơ cá nhân (Mục 2 & Mục 4 trong đề bài)
 * - Tab 1: Cập nhật thông tin cá nhân (Họ tên, Địa chỉ, Ngày sinh, Giới tính)
 * - Tab 1: Cập nhật thông tin cá nhân (Họ tên, Địa chỉ, Ngày sinh, Giới tính)
 * - Tab 2: Bảo mật & Đổi mật khẩu (Mật khẩu cũ, Mật khẩu mới kèm thanh đo độ mạnh, Xác nhận)
 * - Tab 3: Giao diện & Chủ đề (Theme cards, Cỡ chữ tin nhắn slider, Tùy chọn xúc giác/bong bóng Telegram)
 * Thiết kế công thái học Obsidian Dark Surface, bo góc chọn lọc 14px, viền hairline 1px #2A2D35.
 */
public class UserSettingsDialog extends Stage {

    private final VBox rootNode = new VBox(16);
    private final VBox tabProfileContent = new VBox(14);
    private final VBox tabSecurityContent = new VBox(14);
    private final VBox tabAppearanceContent = new VBox(14);
    private final Button btnTabProfile = new Button("Hồ sơ cá nhân");
    private final Button btnTabSecurity = new Button("Bảo mật & Mật khẩu");
    private final Button btnTabAppearance = new Button("Giao diện & Chủ đề");

    private int currentTab = 0;

    // Các trường Tab 1: Hồ sơ
    private final UserServiceClient api;
    private UserDTO currentUser;
    private final Consumer<UserDTO> onProfileUpdated;

    private final Circle avatarCircle = new Circle(26, Color.web("#4E6BF2"));
    private final Label lblAvatarInitials = new Label("?");
    private final Label lblHeaderName = new Label();
    private final Label lblHeaderTag = new Label();

    private final TextField txtUsername = new TextField();
    private final TextField txtFullName = new TextField();
    private final TextField txtEmail = new TextField();
    private final DatePicker dpBirthDate = new DatePicker();
    private final ComboBox<String> cbGender = new ComboBox<>();
    private final TextField txtAddress = new TextField();
    private final Label lblProfileStatus = new Label();

    // Các trường Tab 2: Đổi mật khẩu
    private final JavaFXTheme.PasswordFieldWrapper passCurrent = new JavaFXTheme.PasswordFieldWrapper("", "Nhập mật khẩu hiện tại");
    private final JavaFXTheme.PasswordFieldWrapper passNew = new JavaFXTheme.PasswordFieldWrapper("", "Nhập mật khẩu mới (ít nhất 6 ký tự)");
    private final JavaFXTheme.PasswordFieldWrapper passConfirm = new JavaFXTheme.PasswordFieldWrapper("", "Nhập lại mật khẩu mới");
    private final HBox strengthMeterBox = new HBox(4);
    private final Region[] strengthSegments = new Region[4];
    private final Label lblStrength = new Label("Độ mạnh: Chưa nhập");
    private final Label lblSecurityStatus = new Label();

    // Các trường Tab 3: Giao diện & Chủ đề
    private int selectedThemeIndex = JavaFXTheme.getCurrentThemeIndex(); // 0: Obsidian Dark, 1: Midnight Blue, 2: Deep Emerald
    private final VBox[] themeCards = new VBox[3];
    private final Label[] themeBadges = new Label[3];
    private final Slider sliderFontSize = new Slider(12.0, 16.0, Math.round(JavaFXTheme.getCurrentFontSize()));
    private final Label lblFontSizeValue = new Label(Math.round(JavaFXTheme.getCurrentFontSize()) + "px");
    private final Label lblChatPreview = new Label("Xem trước: Giao diện Sương Mây nhẹ mắt, tin nhắn mẫu hiển thị rõ ràng và sắc nét.");
    private final Label lblAppearanceStatus = new Label();

    public UserSettingsDialog(
            Window owner,
            UserServiceClient api,
            UserDTO currentUser,
            Consumer<UserDTO> onProfileUpdated) {
        this.api = Objects.requireNonNull(api, "api");
        this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
        this.onProfileUpdated = onProfileUpdated;

        initModality(Modality.APPLICATION_MODAL);
        initStyle(StageStyle.TRANSPARENT);
        if (owner != null) {
            initOwner(owner);
        }
        setTitle("Cài đặt tài khoản & Hồ sơ cá nhân");
        setResizable(false);

        rootNode.getStyleClass().addAll("settings-dialog-card", "lightbox-card");
        rootNode.setPadding(new Insets(24));
        rootNode.setPrefWidth(640);

        // 1. Header hộp thoại
        HBox headerBox = createHeader();

        // 2. Bộ chuyển đổi Tab dạng Segmented Control (3 Tabs)
        HBox tabSelector = createTabSelector();

        // 3. Khởi tạo nội dung 3 Tabs
        initProfileTab();
        initSecurityTab();
        initAppearanceTab();

        StackPane contentStack = new StackPane();
        contentStack.getChildren().addAll(tabProfileContent, tabSecurityContent, tabAppearanceContent);

        // Mặc định hiển thị Tab 1
        selectTab(0);

        rootNode.getChildren().addAll(headerBox, tabSelector, contentStack);

        StackPane modalWrap = JavaFXTheme.wrapModalCard(rootNode);
        Scene scene = new Scene(modalWrap);
        scene.setFill(Color.TRANSPARENT);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                JavaFXTheme.closeModalWithAnimation(this, rootNode);
            }
        });
        java.net.URL cssUrl = getClass().getResource("/user/theme.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        setScene(scene);
        JavaFXTheme.applySavedTheme(scene);

        // Hiệu ứng phóng nhẹ 0.96x -> 1.0x + Fade-in + căn giữa theo owner Stage
        setOnShown(e -> {
            JavaFXTheme.centerStageOnOwner(this, owner);
            JavaFXTheme.applyModalEntrance(rootNode);
        });
    }

    private HBox createHeader() {
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);

        VBox titleBox = new VBox(3);
        Label lblTitle = new Label("Cài đặt & Hồ sơ cá nhân");
        lblTitle.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Label lblSub = new Label("Quản lý thông tin tài khoản, bảo mật và thiết lập giao diện trực tiếp");
        lblSub.setStyle("-fx-font-size: 12.5px; -fx-text-fill: -text-muted;");
        titleBox.getChildren().addAll(lblTitle, lblSub);
        HBox.setHgrow(titleBox, Priority.ALWAYS);

        Button btnClose = new Button();
        btnClose.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 13, JavaFXTheme.IconTone.DEFAULT));
        btnClose.getStyleClass().add("dialog-close-btn");
        btnClose.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(this, rootNode));
        JavaFXTheme.applyCloseButton(btnClose);

        header.getChildren().addAll(titleBox, btnClose);

        // Kéo thả di chuyển hộp thoại trên màn hình
        final double[] dragDelta = new double[2];
        header.setOnMousePressed(e -> {
            dragDelta[0] = getX() - e.getScreenX();
            dragDelta[1] = getY() - e.getScreenY();
        });
        header.setOnMouseDragged(e -> {
            setX(e.getScreenX() + dragDelta[0]);
            setY(e.getScreenY() + dragDelta[1]);
        });

        return header;
    }

    private HBox createTabSelector() {
        HBox bar = new HBox(4);
        bar.setAlignment(Pos.CENTER);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.getStyleClass().add("settings-tab-bar");

        btnTabProfile.setGraphicTextGap(8);
        btnTabProfile.setAlignment(Pos.CENTER);
        btnTabProfile.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(btnTabProfile, Priority.ALWAYS);

        btnTabSecurity.setGraphicTextGap(8);
        btnTabSecurity.setAlignment(Pos.CENTER);
        btnTabSecurity.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(btnTabSecurity, Priority.ALWAYS);

        btnTabAppearance.setGraphicTextGap(8);
        btnTabAppearance.setAlignment(Pos.CENTER);
        btnTabAppearance.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(btnTabAppearance, Priority.ALWAYS);

        btnTabProfile.getStyleClass().add("settings-tab-btn");
        btnTabSecurity.getStyleClass().add("settings-tab-btn");
        btnTabAppearance.getStyleClass().add("settings-tab-btn");

        btnTabProfile.setOnAction(e -> selectTab(0));
        btnTabSecurity.setOnAction(e -> selectTab(1));
        btnTabAppearance.setOnAction(e -> selectTab(2));

        bar.getChildren().addAll(btnTabProfile, btnTabSecurity, btnTabAppearance);
        return bar;
    }

    void selectTabForPreview(int index) {
        selectTab(index);
    }

    private void selectTab(int index) {
        boolean fromRight = index > currentTab;
        currentTab = index;

        tabProfileContent.setVisible(index == 0);
        tabProfileContent.setManaged(index == 0);
        tabSecurityContent.setVisible(index == 1);
        tabSecurityContent.setManaged(index == 1);
        tabAppearanceContent.setVisible(index == 2);
        tabAppearanceContent.setManaged(index == 2);

        btnTabProfile.getStyleClass().remove("settings-tab-btn-active");
        btnTabSecurity.getStyleClass().remove("settings-tab-btn-active");
        btnTabAppearance.getStyleClass().remove("settings-tab-btn-active");

        btnTabProfile.setGraphic(JavaFXTheme.createVectorIcon(
                JavaFXTheme.SVG_USERS, 15, index == 0 ? JavaFXTheme.IconTone.ACCENT : JavaFXTheme.IconTone.MUTED));
        btnTabSecurity.setGraphic(JavaFXTheme.createVectorIcon(
                JavaFXTheme.SVG_LOCK, 15, index == 1 ? JavaFXTheme.IconTone.ACCENT : JavaFXTheme.IconTone.MUTED));
        btnTabAppearance.setGraphic(JavaFXTheme.createVectorIcon(
                JavaFXTheme.SVG_SUN, 15, index == 2 ? JavaFXTheme.IconTone.ACCENT : JavaFXTheme.IconTone.MUTED));

        VBox activeTabNode;
        if (index == 0) {
            btnTabProfile.getStyleClass().add("settings-tab-btn-active");
            activeTabNode = tabProfileContent;
        } else if (index == 1) {
            btnTabSecurity.getStyleClass().add("settings-tab-btn-active");
            activeTabNode = tabSecurityContent;
        } else {
            btnTabAppearance.getStyleClass().add("settings-tab-btn-active");
            activeTabNode = tabAppearanceContent;
        }
        if (isShowing()) {
            JavaFXTheme.applyTabContentTransition(activeTabNode, fromRight);
        } else {
            activeTabNode.setOpacity(1.0);
            activeTabNode.setTranslateX(0);
        }
    }

    private void initProfileTab() {
        // Avatar Mini Preview
        HBox avatarBox = new HBox(14);
        avatarBox.setAlignment(Pos.CENTER_LEFT);
        avatarBox.getStyleClass().add("settings-avatar-row");

        StackPane avatarCirclePane = new StackPane();
        lblAvatarInitials.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #FFFFFF;");
        avatarCirclePane.getChildren().addAll(avatarCircle, lblAvatarInitials);

        VBox avatarMeta = new VBox(4);
        lblHeaderName.setStyle("-fx-font-size: 14.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        lblHeaderTag.setStyle("-fx-font-size: 12px; -fx-text-fill: -status-online;");
        avatarMeta.getChildren().addAll(lblHeaderName, lblHeaderTag);

        HBox.setHgrow(avatarMeta, Priority.ALWAYS);
        avatarBox.getChildren().addAll(avatarCirclePane, avatarMeta);

        // GridPane 2 Cột trường nhập
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(12);

        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50);
        grid.getColumnConstraints().addAll(col1, col2);

        // Hàng 0: Username (Chỉ đọc) & Email (Chỉ đọc)
        txtUsername.setDisable(true);
        txtUsername.setStyle("-fx-opacity: 0.75;");
        VBox pnlUser = createFieldBlock("Tên đăng nhập (Cố định)", false, txtUsername);

        txtEmail.setDisable(true);
        txtEmail.setStyle("-fx-opacity: 0.75;");
        VBox pnlEmail = createFieldBlock("Hộp thư Email (Cố định)", false, txtEmail);
        grid.add(pnlUser, 0, 0);
        grid.add(pnlEmail, 1, 0);

        // Hàng 1: Họ tên & Ngày sinh
        VBox pnlName = createFieldBlock("Họ và tên", true, txtFullName);
        dpBirthDate.setMaxWidth(Double.MAX_VALUE);
        VBox pnlDob = createFieldBlock("Ngày sinh", true, dpBirthDate);
        grid.add(pnlName, 0, 1);
        grid.add(pnlDob, 1, 1);

        // Hàng 2: Giới tính & Địa chỉ
        cbGender.getItems().addAll("Nam", "Nữ", "Khác");
        cbGender.setValue("Nam");
        cbGender.setMaxWidth(Double.MAX_VALUE);
        VBox pnlGender = createFieldBlock("Giới tính", true, cbGender);

        VBox pnlAddress = createFieldBlock("Địa chỉ cư trú", true, txtAddress);
        grid.add(pnlGender, 0, 2);
        grid.add(pnlAddress, 1, 2);

        // Nút lưu & Status
        HBox actionRow = new HBox(12);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        lblProfileStatus.getStyleClass().add("status-message");
        HBox.setHgrow(lblProfileStatus, Priority.ALWAYS);

        Button btnCancel = new Button("Đóng");
        btnCancel.getStyleClass().add("btn-secondary");
        btnCancel.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(this, rootNode));
        JavaFXTheme.applyTactileButton(btnCancel);

        Button btnSave = new Button("Lưu thay đổi hồ sơ");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> handleSaveProfile());
        JavaFXTheme.applyTactileButton(btnSave);

        actionRow.getChildren().addAll(lblProfileStatus, btnCancel, btnSave);

        tabProfileContent.getChildren().addAll(avatarBox, grid, actionRow);
        populateProfileFields(currentUser);
        final boolean[] profileEdited = {false};
        txtFullName.textProperty().addListener((o, ov, nv) -> profileEdited[0] = true);
        txtAddress.textProperty().addListener((o, ov, nv) -> profileEdited[0] = true);
        dpBirthDate.valueProperty().addListener((o, ov, nv) -> profileEdited[0] = true);
        cbGender.valueProperty().addListener((o, ov, nv) -> profileEdited[0] = true);
        api.getProfile().thenAccept(fresh -> {
            if (fresh != null) {
                Platform.runLater(() -> {
                    if (!profileEdited[0]) {
                        populateProfileFields(fresh);
                        profileEdited[0] = false;
                        if (onProfileUpdated != null) {
                            onProfileUpdated.accept(fresh);
                        }
                    }
                });
            }
        });
    }

    private void populateProfileFields(UserDTO u) {
        if (u == null) {
            return;
        }
        this.currentUser = u;
        String displayName = u.fullName() != null && !u.fullName().isBlank() ? u.fullName() : u.username();
        UserUiModel.AvatarTone tone = JavaFXTheme.avatarTone(displayName);
        avatarCircle.setFill(Color.web(tone.bgHex()));
        lblAvatarInitials.setText(UserUiModel.initials(displayName));
        lblAvatarInitials.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        lblHeaderName.setText(displayName);
        lblHeaderTag.setText("@" + u.username() + " • Đang trực tuyến");

        txtUsername.setText(u.username());
        txtEmail.setText(u.email() != null ? u.email() : "");
        txtFullName.setText(u.fullName() != null ? u.fullName() : "");
        txtAddress.setText(u.address() != null ? u.address() : "");
        cbGender.setValue(UserUiModel.toGenderLabel(u.gender()));
        if (u.dobIso() != null && !u.dobIso().isBlank()) {
            try {
                dpBirthDate.setValue(LocalDate.parse(u.dobIso()));
            } catch (Exception ignored) {
                dpBirthDate.setValue(null);
            }
        } else {
            dpBirthDate.setValue(null);
        }
    }

    private void handleSaveProfile() {
        String name = txtFullName.getText().trim();
        String addr = txtAddress.getText().trim();

        if (name.isEmpty()) {
            JavaFXTheme.shakeNode(txtFullName);
            lblProfileStatus.setText("Vui lòng không để trống Họ và tên!");
            lblProfileStatus.getStyleClass().setAll("status-message", "status-error");
            txtFullName.requestFocus();
            return;
        }

        String dobIso = dpBirthDate.getValue() != null ? dpBirthDate.getValue().toString() : null;
        String gender = UserUiModel.toGenderCode(cbGender.getValue());
        UpdateProfileRequestDTO dto = new UpdateProfileRequestDTO(
                name, addr.isEmpty() ? null : addr, dobIso, gender);

        lblProfileStatus.setText("Đang lưu thay đổi...");
        lblProfileStatus.getStyleClass().setAll("status-message");

        api.updateProfile(dto).whenComplete((updated, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                lblProfileStatus.setText("✕ " + cause.getMessage());
                lblProfileStatus.getStyleClass().setAll("status-message", "status-error");
                return;
            }
            populateProfileFields(updated);
            lblProfileStatus.setText("✓ Đã cập nhật thông tin hồ sơ thành công!");
            lblProfileStatus.getStyleClass().setAll("status-message", "status-success");
            if (onProfileUpdated != null) {
                onProfileUpdated.accept(updated);
            }
        }));
    }

    private void initSecurityTab() {
        VBox pnlCurrent = createFieldBlock("Mật khẩu hiện tại", true, passCurrent.getContainer());
        VBox pnlNew = createFieldBlock("Mật khẩu mới", true, passNew.getContainer());

        // Thanh đo độ mạnh mật khẩu 4 phân đoạn
        initStrengthMeter();
        passNew.getPasswordField().textProperty().addListener((obs, oldV, newV) -> updatePasswordStrength(newV));
        passNew.getTextField().textProperty().addListener((obs, oldV, newV) -> updatePasswordStrength(newV));

        VBox pnlConfirm = createFieldBlock("Xác nhận mật khẩu mới", true, passConfirm.getContainer());

        // Hàng nút bấm & Status
        HBox actionRow = new HBox(12);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        lblSecurityStatus.getStyleClass().add("status-message");
        HBox.setHgrow(lblSecurityStatus, Priority.ALWAYS);

        Button btnCancel = new Button("Đóng");
        btnCancel.getStyleClass().add("btn-secondary");
        btnCancel.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(this, rootNode));
        JavaFXTheme.applyTactileButton(btnCancel);

        Button btnChangePass = new Button("Cập nhật mật khẩu");
        btnChangePass.getStyleClass().add("btn-primary");
        btnChangePass.setOnAction(e -> handleChangePassword());
        JavaFXTheme.applyTactileButton(btnChangePass);

        actionRow.getChildren().addAll(lblSecurityStatus, btnCancel, btnChangePass);

        tabSecurityContent.getChildren().addAll(
            pnlCurrent,
            pnlNew,
            strengthMeterBox,
            lblStrength,
            pnlConfirm,
            actionRow
        );
    }

    private void initStrengthMeter() {
        strengthMeterBox.getStyleClass().add("strength-meter");
        for (int i = 0; i < 4; i++) {
            strengthSegments[i] = new Region();
            strengthSegments[i].getStyleClass().add("strength-segment");
            HBox.setHgrow(strengthSegments[i], Priority.ALWAYS);
            strengthMeterBox.getChildren().add(strengthSegments[i]);
        }
        lblStrength.getStyleClass().add("strength-label");
        lblStrength.setStyle("-fx-text-fill: -text-muted;");
    }

    private void updatePasswordStrength(String password) {
        int score = JavaFXTheme.calculatePasswordStrength(password);
        for (int i = 0; i < 4; i++) {
            strengthSegments[i].getStyleClass().removeAll(
                "strength-segment-weak",
                "strength-segment-medium",
                "strength-segment-good",
                "strength-segment-strong"
            );
        }

        if (password == null || password.isEmpty()) {
            lblStrength.setText("Độ mạnh: Chưa nhập");
            lblStrength.setStyle("-fx-text-fill: -text-muted;");
            return;
        }

        if (score <= 25) {
            strengthSegments[0].getStyleClass().add("strength-segment-weak");
            lblStrength.setText("Độ mạnh: Yếu (Cần thêm số/chữ hoa/ký tự)");
            lblStrength.setStyle("-fx-text-fill: -status-danger;");
        } else if (score <= 50) {
            strengthSegments[0].getStyleClass().add("strength-segment-medium");
            strengthSegments[1].getStyleClass().add("strength-segment-medium");
            lblStrength.setText("Độ mạnh: Trung bình (Có thể an toàn hơn)");
            lblStrength.setStyle("-fx-text-fill: -status-warning;");
        } else if (score <= 75) {
            strengthSegments[0].getStyleClass().add("strength-segment-good");
            strengthSegments[1].getStyleClass().add("strength-segment-good");
            strengthSegments[2].getStyleClass().add("strength-segment-good");
            lblStrength.setText("Độ mạnh: Khá (Bảo mật tốt)");
            lblStrength.setStyle("-fx-text-fill: -accent-primary;");
        } else {
            for (int i = 0; i < 4; i++) {
                strengthSegments[i].getStyleClass().add("strength-segment-strong");
            }
            lblStrength.setText("Độ mạnh: Rất an toàn ✓");
            lblStrength.setStyle("-fx-text-fill: -status-online;");
        }
    }

    private void handleChangePassword() {
        String cur = passCurrent.getText();
        String nw = passNew.getText();
        String cf = passConfirm.getText();

        if (cur.isEmpty()) {
            JavaFXTheme.shakeNode(passCurrent.getContainer());
            lblSecurityStatus.setText("Vui lòng nhập mật khẩu hiện tại!");
            lblSecurityStatus.getStyleClass().setAll("status-message", "status-error");
            passCurrent.requestFocus();
            return;
        }

        if (nw.length() < 6) {
            JavaFXTheme.shakeNode(passNew.getContainer());
            lblSecurityStatus.setText("Mật khẩu mới phải có ít nhất 6 ký tự!");
            lblSecurityStatus.getStyleClass().setAll("status-message", "status-error");
            passNew.requestFocus();
            return;
        }

        if (!nw.equals(cf)) {
            JavaFXTheme.shakeNode(passConfirm.getContainer());
            lblSecurityStatus.setText("Xác nhận mật khẩu mới không khớp!");
            lblSecurityStatus.getStyleClass().setAll("status-message", "status-error");
            passConfirm.requestFocus();
            return;
        }

        lblSecurityStatus.setText("Đang cập nhật mật khẩu...");
        lblSecurityStatus.getStyleClass().setAll("status-message");

        api.changePassword(cur, nw).whenComplete((ignored, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                lblSecurityStatus.setText("✕ " + cause.getMessage());
                lblSecurityStatus.getStyleClass().setAll("status-message", "status-error");
                return;
            }
            lblSecurityStatus.setText("✓ Đổi mật khẩu thành công! Hãy dùng mật khẩu mới ở lần đăng nhập tiếp theo.");
            lblSecurityStatus.getStyleClass().setAll("status-message", "status-success");
            passCurrent.clear();
            passNew.clear();
            passConfirm.clear();
        }));
    }

    private VBox createFieldBlock(String label, boolean isRequired, javafx.scene.Node inputNode) {
        VBox box = new VBox(6);
        box.getChildren().addAll(JavaFXTheme.createFieldLabel(label, isRequired), inputNode);
        return box;
    }

    private void initAppearanceTab() {
        // Section 1: Chủ đề màu sắc (Themes)
        VBox secTheme = new VBox(8);
        Label lblThemeTitle = new Label("CHỦ ĐỀ GIAO DIỆN (COLOR THEMES)");
        lblThemeTitle.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");

        HBox themeCardsBox = new HBox(10);
        themeCardsBox.setAlignment(Pos.CENTER_LEFT);

        // 2 Theme Cards: Sương Mây (Sáng dịu) và Chạng Vạng (Tối dịu) — Swatch Circles chuẩn S05 Figma
        themeCards[0] = createThemeCard(0, "Sương Mây (Sáng dịu)", "Nền xám xanh dịu mắt, giảm chói", "#DDE3EC", "#F4F6F9", "#3653C4");
        themeCards[1] = createThemeCard(1, "Chạng Vạng (Tối dịu)", "Xám trầm êm dịu làm việc ban đêm", "#12151B", "#1C2029", "#6B84EC");
        themeCards[2] = null;

        for (VBox card : themeCards) {
            if (card != null) {
                HBox.setHgrow(card, Priority.ALWAYS);
                themeCardsBox.getChildren().add(card);
            }
        }
        updateThemeSelection(selectedThemeIndex);

        secTheme.getChildren().addAll(lblThemeTitle, themeCardsBox);

        // Section 2: Cỡ chữ tin nhắn (Font Size Slider chuẩn Control/FontSlider Figma)
        VBox secFontSize = new VBox(8);
        HBox fontHeader = new HBox(8);
        fontHeader.setAlignment(Pos.CENTER_LEFT);
        Label lblFontTitle = new Label("CỠ CHỮ HIỂN THỊ TIN NHẮN");
        lblFontTitle.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        lblFontSizeValue.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: -accent-primary;");
        fontHeader.getChildren().addAll(lblFontTitle, sp, lblFontSizeValue);

        HBox sliderRow = new HBox(10);
        sliderRow.setAlignment(Pos.CENTER);
        Label lblSmallA = new Label("A");
        lblSmallA.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted; -fx-font-weight: bold;");
        Label lblLargeA = new Label("A");
        lblLargeA.setStyle("-fx-font-size: 16px; -fx-text-fill: -text-normal; -fx-font-weight: bold;");

        sliderFontSize.setMajorTickUnit(1.0);
        sliderFontSize.setMinorTickCount(0);
        sliderFontSize.setBlockIncrement(1.0);
        sliderFontSize.setSnapToTicks(true);
        HBox.setHgrow(sliderFontSize, Priority.ALWAYS);

        sliderRow.getChildren().addAll(lblSmallA, sliderFontSize, lblLargeA);

        // Preview box
        VBox previewBox = new VBox(6);
        previewBox.setPadding(new Insets(12, 14, 12, 14));
        previewBox.getStyleClass().add("drawer-section-box");
        lblChatPreview.setWrapText(true);
        updateFontPreview(Math.round(sliderFontSize.getValue()));
        previewBox.getChildren().add(lblChatPreview);

        sliderFontSize.valueProperty().addListener((obs, oldV, newV) -> {
            long px = Math.round(newV.doubleValue());
            updateFontPreview(px);
            updateSliderTrackFill();
            applyActiveThemeLive();
        });
        sliderFontSize.skinProperty().addListener((obs, ov, nv) -> {
            if (nv != null) {
                updateSliderTrackFill();
            }
        });
        sliderFontSize.layoutBoundsProperty().addListener((obs, ov, nv) -> updateSliderTrackFill());
        Platform.runLater(this::updateSliderTrackFill);

        secFontSize.getChildren().addAll(fontHeader, sliderRow, previewBox);

        // Nút lưu & Status (chuẩn S05 Figma)
        HBox actionRow = new HBox(12);
        actionRow.setAlignment(Pos.CENTER_LEFT);
        actionRow.setPadding(new Insets(10, 0, 0, 0));

        lblAppearanceStatus.setText("✓ Thay đổi áp dụng trực tiếp & tự lưu Preferences");
        lblAppearanceStatus.getStyleClass().setAll("status-message", "status-success");
        lblAppearanceStatus.setMaxWidth(Double.MAX_VALUE);
        lblAppearanceStatus.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(lblAppearanceStatus, Priority.ALWAYS);

        Button btnCancel = new Button("Đóng");
        btnCancel.getStyleClass().add("btn-secondary");
        btnCancel.setStyle("-fx-pref-height: 40px; -fx-padding: 0 18px;");
        btnCancel.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(this, rootNode));
        JavaFXTheme.applyTactileButton(btnCancel);

        Button btnSaveAppearance = new Button("Lưu cài đặt");
        btnSaveAppearance.getStyleClass().add("btn-primary");
        btnSaveAppearance.setStyle("-fx-pref-height: 40px; -fx-padding: 0 20px; -fx-font-size: 13.5px;");
        btnSaveAppearance.setOnAction(e -> {
            applyActiveThemeLive();
            String[] names = { "Sương Mây (Sáng dịu)", "Chạng Vạng (Tối dịu)" };
            lblAppearanceStatus.setText("✓ Đã lưu chủ đề " + names[selectedThemeIndex == 1 ? 1 : 0] + "!");
            lblAppearanceStatus.getStyleClass().setAll("status-message", "status-success");
        });
        JavaFXTheme.applyTactileButton(btnSaveAppearance);

        actionRow.getChildren().addAll(lblAppearanceStatus, btnCancel, btnSaveAppearance);

        tabAppearanceContent.getChildren().addAll(secTheme, secFontSize, actionRow);
    }

    private void updateFontPreview(long px) {
        lblFontSizeValue.setText(px + "px");
        String themeName = (selectedThemeIndex == 1) ? "Chạng Vạng" : "Sương Mây";
        lblChatPreview.setText("Xem trước: Giao diện " + themeName + " nhẹ mắt, tin nhắn mẫu hiển thị rõ ràng và sắc nét ở cỡ " + px + "px.");
        lblChatPreview.setStyle("-fx-font-size: " + px + "px; -fx-text-fill: -text-normal;");
    }

    private void updateSliderTrackFill() {
        javafx.scene.Node track = sliderFontSize.lookup(".track");
        if (track == null) return;
        double min = sliderFontSize.getMin();
        double max = sliderFontSize.getMax();
        double pct = max > min ? (sliderFontSize.getValue() - min) / (max - min) : 0.5;
        int pctInt = (int) Math.round(pct * 100.0);
        String fillHex = JavaFXTheme.isDarkMode() ? "#6B84EC" : "#3653C4";
        String restHex = JavaFXTheme.isDarkMode() ? "#2C3342" : "#D1DAE7";
        track.setStyle(String.format(
                "-fx-background-color: linear-gradient(to right, %s 0%%, %s %d%%, %s %d%%, %s 100%%); -fx-background-radius: 3px; -fx-pref-height: 5px;",
                fillHex, fillHex, pctInt, restHex, pctInt, restHex));
    }

    private void applyActiveThemeLive() {
        double snappedFont = Math.round(sliderFontSize.getValue());
        if (getOwner() != null && getOwner().getScene() != null) {
            JavaFXTheme.applyThemeToScene(getOwner().getScene(), selectedThemeIndex, snappedFont);
        }
        if (getScene() != null) {
            JavaFXTheme.applyThemeToScene(getScene(), selectedThemeIndex, snappedFont);
        }
        Platform.runLater(this::updateSliderTrackFill);
    }

    void syncThemeSelectionForPreview(int themeIndex) {
        updateThemeSelection(themeIndex);
        Platform.runLater(this::updateSliderTrackFill);
    }

    private VBox createThemeCard(int index, String name, String subtitle, String bgCol, String cardCol, String accentCol) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(14));
        card.getStyleClass().add("theme-card-item");

        // Hàng trên: 3 chấm màu Swatch + Pill trạng thái bên phải (chuẩn S05 Figma)
        HBox topRow = new HBox(6);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Circle sw1 = new Circle(7, Color.web(bgCol));
        sw1.setStyle("-fx-stroke: -border-subtle; -fx-stroke-width: 1;");
        Circle sw2 = new Circle(7, Color.web(cardCol));
        sw2.setStyle("-fx-stroke: -border-subtle; -fx-stroke-width: 1;");
        Circle sw3 = new Circle(7, Color.web(accentCol));

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Label lblBadge = new Label("Chọn chủ đề");
        lblBadge.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted; -fx-background-color: -bg-subtle; -fx-padding: 3px 10px; -fx-background-radius: 999px;");
        themeBadges[index] = lblBadge;

        topRow.getChildren().addAll(sw1, sw2, sw3, sp, lblBadge);

        VBox textGroup = new VBox(3);
        Label lblName = new Label(name);
        lblName.setStyle("-fx-font-size: 13.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

        Label lblSub = new Label(subtitle);
        lblSub.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        textGroup.getChildren().addAll(lblName, lblSub);

        card.getChildren().addAll(topRow, textGroup);

        card.setFocusTraversable(true);
        card.setOnMouseClicked(e -> updateThemeSelection(index));
        card.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                updateThemeSelection(index);
                e.consume();
            }
        });
        return card;
    }

    private void updateThemeSelection(int index) {
        selectedThemeIndex = index;
        applyActiveThemeLive();
        updateFontPreview(Math.round(sliderFontSize.getValue()));
        for (int i = 0; i < 3; i++) {
            if (themeCards[i] == null) continue;
            themeCards[i].getStyleClass().remove("theme-card-selected");
            if (i == index) {
                themeCards[i].getStyleClass().add("theme-card-selected");
                if (themeBadges[i] != null) {
                    themeBadges[i].setText("✓ Đang áp dụng");
                    themeBadges[i].setStyle("-fx-font-size: 11px; -fx-text-fill: #FFFFFF; -fx-background-color: -accent-primary; -fx-padding: 3px 10px; -fx-background-radius: 999px; -fx-font-weight: bold;");
                }
            } else {
                if (themeBadges[i] != null) {
                    themeBadges[i].setText("Chọn chủ đề");
                    themeBadges[i].setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted; -fx-background-color: -bg-subtle; -fx-padding: 3px 10px; -fx-background-radius: 999px;");
                }
            }
        }
    }
}
