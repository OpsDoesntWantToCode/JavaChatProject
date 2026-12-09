package user.presentation;

import user.network.UserServiceClient;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.util.Optional;
import java.util.function.Consumer;
import shared.dto.GroupMemberDTO;

/**
 * Hộp thoại Modal Thêm Thành Viên Vào Nhóm Chat (Mục 12.c trong final-project.pdf)
 * Thay thế hoàn toàn TextInputDialog mặc định của hệ thống bằng giao diện Obsidian Dark cao cấp:
 * - Thiết kế chuẩn mực bo góc 14px (radius.2xl), viền hairline 1px solid #2A2D35
 * - Hiệu ứng mở applyModalEntrance (180ms) và hiệu ứng đóng closeModalWithAnimation (120ms)
 * - Kiểm tra rỗng, rung lắc (shake) báo lỗi trực quan
 */
public class MemberAddDialog {

    private final Stage parentStage;
    private final Consumer<String> onMemberAdded;
    private final long groupId;
    private final UserServiceClient api;
    private final Consumer<GroupMemberDTO> onAddedDto;
    private String resultText = null;

    public MemberAddDialog(Stage parentStage, Consumer<String> onMemberAdded) {
        this.parentStage = parentStage;
        this.onMemberAdded = onMemberAdded;
        this.groupId = 0L;
        this.api = null;
        this.onAddedDto = null;
    }

    public MemberAddDialog(Stage parentStage, long groupId, UserServiceClient api, Consumer<GroupMemberDTO> onAddedDto) {
        this.parentStage = parentStage;
        this.onMemberAdded = null;
        this.groupId = groupId;
        this.api = api;
        this.onAddedDto = onAddedDto;
    }

    public static void show(Stage parentStage, long groupId, UserServiceClient api, Consumer<GroupMemberDTO> onAddedDto) {
        new MemberAddDialog(parentStage, groupId, api, onAddedDto).showAndWait();
    }

    public static Optional<String> show(Stage parentStage) {
        final String[] holder = new String[1];
        MemberAddDialog dialog = new MemberAddDialog(parentStage, input -> holder[0] = input);
        dialog.showAndWait();
        return Optional.ofNullable(holder[0]);
    }

    public void showAndWait() {
        createDialogStage().showAndWait();
    }

    Stage createDialogStage() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.initStyle(StageStyle.TRANSPARENT);
        if (parentStage != null) {
            dialog.initOwner(parentStage);
        }
        dialog.setTitle("Thêm thành viên mới");
        dialog.setResizable(false);

        VBox root = new VBox(16);
        root.setPadding(new Insets(24));
        root.getStyleClass().add("lightbox-card");
        root.setPrefWidth(420);

        // 1. Tiêu đề hộp thoại
        HBox headerRow = new HBox(8);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        Label lblHeader = new Label("Thêm thành viên vào nhóm");
        lblHeader.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_USER_PLUS, 18, JavaFXTheme.IconTone.ACCENT));
        lblHeader.setGraphicTextGap(8);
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

        // 2. Ô nhập Username
        VBox inputGroup = new VBox(8);
        HBox lblPrompt = JavaFXTheme.createFieldLabel("Nhập username thành viên", true);

        TextField txtInput = new TextField();
        txtInput.setPromptText("Ví dụ: @lananh_design hoặc lan.nguyen...");
        txtInput.getStyleClass().add("text-field");
        txtInput.setStyle("-fx-pref-height: 42px; -fx-background-radius: 8px; -fx-border-radius: 8px; -fx-padding: 0 14px;");

        Label lblHint = new Label("Nhấn Enter để thêm ngay · Hệ thống tự kiểm tra tài khoản tồn tại.");
        lblHint.setWrapText(true);
        lblHint.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted; -fx-line-spacing: 2px;");

        inputGroup.getChildren().addAll(lblPrompt, txtInput, lblHint);

        // 3. Nút hành động
        HBox buttonRow = new HBox(10);
        buttonRow.setAlignment(Pos.CENTER_RIGHT);
        buttonRow.setPadding(new Insets(6, 0, 0, 0));

        Button btnCancel = new Button("Hủy");
        btnCancel.getStyleClass().add("btn-secondary");
        btnCancel.setStyle("-fx-font-size: 13px; -fx-pref-height: 40px; -fx-padding: 0 18px;");
        btnCancel.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(dialog, root));
        JavaFXTheme.applyTactileButton(btnCancel);

        Button btnAdd = new Button("Thêm vào nhóm");
        btnAdd.getStyleClass().add("btn-primary");
        btnAdd.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-pref-height: 40px; -fx-padding: 0 20px;");
        JavaFXTheme.applyTactileButton(btnAdd);
        btnAdd.setOnAction(e -> {
            String val = txtInput.getText().trim();
            if (val.isEmpty()) {
                JavaFXTheme.shakeNode(txtInput);
                txtInput.requestFocus();
                return;
            }
            if (api != null && groupId > 0) {
                btnAdd.setDisable(true);
                api.addGroupMember(groupId, val).whenComplete((member, ex) -> Platform.runLater(() -> {
                    btnAdd.setDisable(false);
                    if (ex != null) {
                        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                        JavaFXTheme.showInfoAlert(dialog, "Không thể thêm thành viên", null, cause.getMessage());
                        return;
                    }
                    if (onAddedDto != null) {
                        onAddedDto.accept(member);
                    }
                    JavaFXTheme.closeModalWithAnimation(dialog, root);
                }));
                return;
            }
            resultText = val;
            if (onMemberAdded != null) {
                onMemberAdded.accept(val);
            }
            JavaFXTheme.closeModalWithAnimation(dialog, root);
        });

        txtInput.setOnAction(e -> btnAdd.fire());

        buttonRow.getChildren().addAll(btnCancel, btnAdd);

        root.getChildren().addAll(headerRow, inputGroup, buttonRow);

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
        dialog.setOnShown(e -> {
            JavaFXTheme.centerStageOnOwner(dialog, parentStage);
            JavaFXTheme.applyModalEntrance(root);
            txtInput.requestFocus();
        });

        return dialog;
    }
}
