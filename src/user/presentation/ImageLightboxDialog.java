package user.presentation;

import java.io.ByteArrayInputStream;
import java.io.File;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import user.presentation.RichMessageCodec.ImagePayload;

/**
 * Hộp thoại xem ảnh phóng to (ImageLightboxDialog) hỗ trợ thu phóng và lưu ảnh về máy.
 */
public final class ImageLightboxDialog {
    private final Stage stage = new Stage();
    private boolean fitToWindow = true;

    public ImageLightboxDialog(Window owner, ImagePayload payload, String senderName, String timeText) {
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.initStyle(StageStyle.TRANSPARENT);
        String safeTitle = ImageAttachmentCodec.sanitizeFileName(payload.fileName());
        stage.setTitle(safeTitle);

        VBox root = new VBox(0);
        root.getStyleClass().add("lightbox-card");
        root.setPrefWidth(760);
        root.setPrefHeight(560);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(16, 20, 14, 20));

        VBox metaBox = new VBox(2);
        Label lblFile = new Label(payload.fileName() != null && !payload.fileName().isBlank() ? payload.fileName() : "image.jpg");
        lblFile.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        int kb = Math.max(1, (payload.byteSize() + 1023) / 1024);
        String jpegNote = "image/jpeg".equalsIgnoreCase(payload.mime()) ? " (đã nén JPEG)" : "";
        Label lblMeta = new Label((senderName != null ? senderName : "")
                + (timeText != null && !timeText.isBlank() ? " · " + timeText : "")
                + " · " + payload.width() + "×" + payload.height() + " · " + kb + " KB" + jpegNote);
        lblMeta.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        metaBox.getChildren().addAll(lblFile, lblMeta);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnZoom = new Button("Phóng 100%");
        btnZoom.getStyleClass().add("btn-secondary");
        btnZoom.setStyle("-fx-font-size: 12.5px; -fx-pref-height: 34px; -fx-padding: 0 14px;");
        JavaFXTheme.applyTactileButton(btnZoom);

        Button btnSave = new Button("Lưu ảnh");
        btnSave.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_DOWNLOAD, 14, JavaFXTheme.IconTone.ON_ACCENT));
        btnSave.setGraphicTextGap(6);
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setStyle("-fx-font-size: 12.5px; -fx-pref-height: 34px; -fx-padding: 0 14px;");
        btnSave.setOnAction(e -> handleSave(payload));
        JavaFXTheme.applyTactileButton(btnSave);

        Button btnClose = new Button();
        btnClose.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CLOSE, 13, JavaFXTheme.IconTone.DEFAULT));
        btnClose.getStyleClass().add("dialog-close-btn");
        btnClose.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(stage, root));
        JavaFXTheme.applyCloseButton(btnClose);

        header.getChildren().addAll(metaBox, spacer, btnZoom, btnSave, btnClose);

        final double[] dragDelta = new double[2];
        header.setOnMousePressed(e -> {
            dragDelta[0] = stage.getX() - e.getScreenX();
            dragDelta[1] = stage.getY() - e.getScreenY();
        });
        header.setOnMouseDragged(e -> {
            stage.setX(e.getScreenX() + dragDelta[0]);
            stage.setY(e.getScreenY() + dragDelta[1]);
        });

        byte[] bytes = ImageAttachmentCodec.decodeBytes(payload);
        Image fxImage = new Image(new ByteArrayInputStream(bytes));
        ImageView imageView = new ImageView(fxImage);
        imageView.setPreserveRatio(true);
        imageView.setSmooth(true);
        imageView.setFitWidth(660);
        imageView.setFitHeight(430);

        StackPane imgWrap = new StackPane(imageView);
        imgWrap.setPadding(new Insets(16));
        imgWrap.setStyle("-fx-background-color: transparent;");

        ScrollPane scrollPane = new ScrollPane(imgWrap);
        scrollPane.setFitToWidth(true);
        scrollPane.setFitToHeight(true);
        scrollPane.getStyleClass().add("transparent-scroll");

        StackPane viewportFrame = new StackPane(scrollPane);
        viewportFrame.setStyle(
                "-fx-background-color: -bg-subtle; -fx-border-color: -border-subtle; -fx-border-width: 1px; "
                        + "-fx-background-radius: 12px; -fx-border-radius: 12px;");
        VBox.setMargin(viewportFrame, new Insets(0, 20, 20, 20));
        VBox.setVgrow(viewportFrame, Priority.ALWAYS);

        btnZoom.setOnAction(e -> {
            fitToWindow = !fitToWindow;
            if (fitToWindow) {
                imageView.setFitWidth(660);
                imageView.setFitHeight(430);
                btnZoom.setText("Phóng 100%");
            } else {
                imageView.setFitWidth(0);
                imageView.setFitHeight(0);
                btnZoom.setText("Vừa khung");
            }
        });

        root.getChildren().addAll(header, viewportFrame);

        StackPane modalWrap = JavaFXTheme.wrapModalCard(root);
        Scene scene = new Scene(modalWrap);
        scene.setFill(Color.TRANSPARENT);
        java.net.URL cssUrl = getClass().getResource("/user/theme.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }
        JavaFXTheme.applySavedTheme(scene);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                JavaFXTheme.closeModalWithAnimation(stage, root);
            }
        });

        stage.setScene(scene);
        stage.setOnShown(e -> {
            JavaFXTheme.centerStageOnOwner(stage, owner);
            JavaFXTheme.applyModalEntrance(root);
        });
    }

    public void show() {
        stage.show();
    }

    Stage getStage() {
        return stage;
    }

    private void handleSave(ImagePayload payload) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Lưu hình ảnh");
        String defaultName = ImageAttachmentCodec.sanitizeFileName(payload.fileName());
        if (!defaultName.toLowerCase().endsWith(".jpg") && !defaultName.toLowerCase().endsWith(".jpeg")) {
            defaultName = defaultName + ".jpg";
        }
        chooser.setInitialFileName(defaultName);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JPEG Image", "*.jpg", "*.jpeg"));
        File out = chooser.showSaveDialog(stage);
        if (out != null) {
            try {
                ImageAttachmentCodec.saveToFile(payload, out.toPath());
                JavaFXTheme.showInfoAlert(stage, "Đã lưu ảnh", null, "Đã lưu thành công tới:\n" + out.getAbsolutePath());
            } catch (Exception ex) {
                JavaFXTheme.showInfoAlert(stage, "Không thể lưu ảnh", null, ex.getMessage());
            }
        }
    }
}
