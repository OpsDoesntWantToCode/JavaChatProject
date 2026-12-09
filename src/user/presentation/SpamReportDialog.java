package user.presentation;

import user.network.UserServiceClient;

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

import java.util.Objects;
import java.util.function.Consumer;
import javafx.application.Platform;
import shared.dto.SpamReportDTO;

/**
 * Hộp thoại Modal Báo Cáo Vi Phạm / Spam (Task U13 — SpamReportDialog)
 * Triển khai theo chuẩn docs/ui-spec/chat-messaging.md (Mục 10):
 * - Hộp thoại modal căn giữa, bo góc radius.2xl (14px), nền -bg-card (#1B1D22)
 * - Hiển thị danh tính người bị báo cáo
 * - Phân loại lý do vi phạm (RadioButtons chuẩn)
 * - Vùng nhập chi tiết mô tả vi phạm
 * - Nút "Gửi báo cáo vi phạm" lưu vết vào bảng spam_reports
 */
public class SpamReportDialog {

    private final Stage parentStage;
    private final long reportedUserId;
    private final String targetName;
    private final String targetUsername;
    private final UserServiceClient api;
    private final Consumer<SpamReportDTO> onSubmitted;

    public SpamReportDialog(
            Stage parentStage,
            long reportedUserId,
            String targetName,
            String targetUsername,
            UserServiceClient api,
            Consumer<SpamReportDTO> onSubmitted) {
        this.parentStage = parentStage;
        this.reportedUserId = reportedUserId;
        this.targetName = targetName;
        this.targetUsername = targetUsername;
        this.api = Objects.requireNonNull(api, "api");
        this.onSubmitted = onSubmitted;
    }

    public void show() {
        createDialogStage().showAndWait();
    }

    Stage createDialogStage() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.initStyle(StageStyle.TRANSPARENT);
        dialog.initOwner(parentStage);
        dialog.setTitle("Báo cáo vi phạm / Spam");

        VBox root = new VBox(16);
        root.setPadding(new Insets(24));
        root.getStyleClass().add("lightbox-card");

        // 1. Tiêu đề
        HBox headerRow = new HBox(8);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        Label lblHeader = new Label("Báo cáo vi phạm người dùng");
        lblHeader.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_REPORT, 18, JavaFXTheme.IconTone.DANGER));
        lblHeader.setGraphicTextGap(8);
        lblHeader.setStyle("-fx-font-size: 15.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");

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

        // 2. Thẻ hiển thị đối tượng bị báo cáo
        HBox targetBox = new HBox(12);
        targetBox.setAlignment(Pos.CENTER_LEFT);
        targetBox.setStyle("-fx-background-color: -bg-input; -fx-border-color: -border-subtle; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-padding: 12px 14px;");

        Circle avt = new Circle(18);
        avt.setStyle("-fx-fill: -status-danger;");
        StackPane avtIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SHIELD, 17, JavaFXTheme.IconTone.ON_ACCENT);
        StackPane avtBox = new StackPane(avt, avtIcon);

        VBox targetMeta = new VBox(2);
        Label lblTName = new Label("Đối tượng: " + targetName);
        lblTName.setStyle("-fx-font-size: 13.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        String cleanHandle = targetUsername != null ? targetUsername.trim() : "";
        String displayHandle = cleanHandle.isEmpty() ? "" : (cleanHandle.startsWith("@") ? cleanHandle : "@" + cleanHandle);
        String subMetaText = displayHandle.isEmpty()
                ? "Lịch sử đối soát lưu vào spam_reports"
                : displayHandle + " · Lịch sử đối soát lưu vào spam_reports";
        Label lblTUser = new Label(subMetaText);
        lblTUser.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        targetMeta.getChildren().addAll(lblTName, lblTUser);

        targetBox.getChildren().addAll(avtBox, targetMeta);

        // 3. Phân loại lý do vi phạm
        VBox reasonsBox = new VBox(10);
        Label lblReasonTitle = new Label("LÝ DO BÁO CÁO VI PHẠM");
        lblReasonTitle.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");
        Label lblReasonStar = new Label("*");
        lblReasonStar.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: -status-danger;");
        HBox reasonHeader = new HBox(3, lblReasonTitle, lblReasonStar);
        reasonHeader.setAlignment(Pos.CENTER_LEFT);

        ToggleGroup reasonGroup = new ToggleGroup();
        RadioButton rb1 = new RadioButton("Gửi tin nhắn Spam / Quảng cáo rác phiền toái");
        RadioButton rb2 = new RadioButton("Hành vi quấy rối, xúc phạm hoặc đe dọa");
        RadioButton rb3 = new RadioButton("Nghi vấn lừa đảo hoặc giả mạo danh tính");
        RadioButton rb4 = new RadioButton("Lý do khác");

        rb1.setToggleGroup(reasonGroup);
        rb2.setToggleGroup(reasonGroup);
        rb3.setToggleGroup(reasonGroup);
        rb4.setToggleGroup(reasonGroup);
        rb1.setSelected(true);

        reasonsBox.getChildren().addAll(reasonHeader, rb1, rb2, rb3, rb4);

        // 4. Vùng nhập chi tiết
        VBox detailBox = new VBox(6);
        Label lblDetail = new Label("MÔ TẢ CHI TIẾT NỘI DUNG VI PHẠM");
        lblDetail.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: -text-muted;");

        TextArea txtDetail = new TextArea();
        txtDetail.setPromptText("Cung cấp thêm thông tin hoặc bối cảnh cuộc trò chuyện để Ban quản trị đối soát lịch sử...");
        txtDetail.setPrefRowCount(3);
        txtDetail.setWrapText(true);
        txtDetail.getStyleClass().add("text-area");

        detailBox.getChildren().addAll(lblDetail, txtDetail);

        // 5. Nút bấm thao tác
        HBox buttonBar = new HBox(10);
        buttonBar.setAlignment(Pos.CENTER_RIGHT);
        buttonBar.setPadding(new Insets(6, 0, 0, 0));

        Button btnCancel = new Button("Hủy bỏ");
        btnCancel.getStyleClass().add("btn-secondary");
        btnCancel.setStyle("-fx-pref-height: 40px; -fx-padding: 0 18px;");
        btnCancel.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(dialog, root));
        JavaFXTheme.applyTactileButton(btnCancel);

        Button btnSubmit = new Button("Gửi báo cáo vi phạm");
        btnSubmit.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_REPORT, 15, JavaFXTheme.IconTone.ON_ACCENT));
        btnSubmit.setGraphicTextGap(6);
        btnSubmit.getStyleClass().add("btn-danger-solid");
        btnSubmit.setStyle("-fx-pref-height: 40px; -fx-padding: 0 18px;");
        JavaFXTheme.applyTactileButton(btnSubmit);
        btnSubmit.setOnAction(e -> {
            RadioButton selected = (RadioButton) reasonGroup.getSelectedToggle();
            String baseReason = selected != null ? selected.getText() : "Spam";
            String detail = txtDetail.getText() != null ? txtDetail.getText().trim() : "";
            String fullReason = detail.isEmpty() ? baseReason : baseReason + " — " + detail;

            btnSubmit.setDisable(true);
            btnCancel.setDisable(true);
            api.submitSpamReport(reportedUserId, fullReason).whenComplete((report, ex) -> Platform.runLater(() -> {
                btnSubmit.setDisable(false);
                btnCancel.setDisable(false);
                if (ex != null) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    JavaFXTheme.showInfoAlert(dialog, "Không thể gửi báo cáo", null, cause.getMessage());
                    return;
                }
                JavaFXTheme.showInfoAlert(
                    parentStage,
                    "Báo cáo đã gửi",
                    "Báo cáo vi phạm đã được ghi nhận",
                    "Thông tin vi phạm đối với " + targetName + " đã được chuyển đến Ban quản trị."
                );
                if (onSubmitted != null) {
                    onSubmitted.accept(report);
                }
                JavaFXTheme.closeModalWithAnimation(dialog, root);
            }));
        });

        buttonBar.getChildren().addAll(btnCancel, btnSubmit);

        root.getChildren().addAll(headerRow, targetBox, reasonsBox, detailBox, buttonBar);
        root.setPrefWidth(480);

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
