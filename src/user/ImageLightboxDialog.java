package user;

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
import user.RichMessageCodec.ImagePayload;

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
        stage.setTitle(payload.fileName());

        VBox root = new VBox(0);
        root.getStyleClass().add("lightbox-card");
        root.setPrefWidth(760);
        root.setPrefHeight(560);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(12, 16, 12, 16));
        header.setStyle("-fx-border-color: transparent transparent -border-subtle transparent; -fx-border-width: 0 0 1px 0;");

        VBox metaBox = new VBox(2);
        Label lblFile = new Label(payload.fileName() != null && !payload.fileName().isBlank() ? payload.fileName() : "image.jpg");
        lblFile.setStyle("-fx-font-size: 13.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        int kb = Math.max(1, (payload.byteSize() + 1023) / 1024);
        Label lblMeta = new Label((senderName != null ? senderName : "")
                + (timeText != null && !timeText.isBlank() ? " · " + timeText : "")
                + " · " + payload.width() + "×" + payload.height() + " · " + kb + " KB");
        lblMeta.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted;");
        metaBox.getChildren().addAll(lblFile, lblMeta);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnZoom = new Button("Phóng 100%");
        btnZoom.getStyleClass().add("btn-secondary");
        btnZoom.setStyle("-fx-font-size: 12px; -fx-padding: 6 12;");

        Button btnSave = new Button("Lưu ảnh");
        btnSave.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_DOWNLOAD, 0.75, "#FFFFFF"));
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setStyle("-fx-font-size: 12px; -fx-padding: 6 14;");
        btnSave.setOnAction(e -> handleSave(payload));

        Button btnClose = new Button();
        btnClose.setGraphic(JavaFXTheme.createSvgIcon(JavaFXTheme.SVG_CLOSE, 0.75, "#647187"));
        btnClose.setOnAction(e -> JavaFXTheme.closeModalWithAnimation(stage, root));
        JavaFXTheme.applyCloseButton(btnClose);

        header.getChildren().addAll(metaBox, spacer, btnZoom, btnSave, btnClose);

        byte[] bytes = ImageAttachmentCodec.decodeBytes(payload);
        Image fxImage = new Image(new ByteArrayInputStream(bytes));
        ImageView imageView = new ImageView(fxImage);
        imageView.setPreserveRatio(true);
        imageView.setSmooth(true);
        imageView.setFitWidth(680);
        imageView.setFitHeight(450);

        StackPane imgWrap = new StackPane(imageView);
        imgWrap.setPadding(new Insets(16));
        imgWrap.setStyle("-fx-background-color: -bg-subtle;");

        ScrollPane scrollPane = new ScrollPane(imgWrap);
        scrollPane.setFitToWidth(true);
        scrollPane.setFitToHeight(true);
        scrollPane.getStyleClass().add("transparent-scroll");
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        btnZoom.setOnAction(e -> {
            fitToWindow = !fitToWindow;
            if (fitToWindow) {
                imageView.setFitWidth(680);
                imageView.setFitHeight(450);
                btnZoom.setText("Phóng 100%");
            } else {
                imageView.setFitWidth(0);
                imageView.setFitHeight(0);
                btnZoom.setText("Vừa khung");
            }
        });

        root.getChildren().addAll(header, scrollPane);

        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        java.net.URL cssUrl = getClass().getResource("theme.css");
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
        stage.setOnShown(e -> JavaFXTheme.applyModalEntrance(root));
    }

    public void show() {
        stage.show();
    }

    private void handleSave(ImagePayload payload) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Lưu hình ảnh");
        String defaultName = payload.fileName() != null && !payload.fileName().isBlank() ? payload.fileName() : "image.jpg";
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
