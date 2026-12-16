package user.presentation;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.Optional;

/**
 * Lớp tiện ích giao diện chuẩn hóa cho JavaFX 21 (Theme & Micro-interactions)
 * Hỗ trợ các tương tác công thái học: Password Toggle Eye, Shake on Error, Strength Meter.
 * Tuân thủ chuẩn chuyển động Microsoft Fluent 2, Material 3 và Usability Heuristics (NN/g).
 */
public final class JavaFXTheme {

    // =========================================================================
    // VECTOR SVG ICONS CHUẨN LUCIDE / MATERIAL (Chống lỗi font và tofu box)
    // =========================================================================
    public static final String SVG_CHECKLIST = "M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-9 14l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z";
    public static final String SVG_SEARCH = "M15.5 14h-.79l-.28-.27A6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z";
    public static final String SVG_REPORT = "M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z";
    public static final String SVG_INFO = "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z";
    public static final String SVG_EDIT = "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z";
    public static final String SVG_SIDEBAR_TOGGLE = "M4 4h16c1.1 0 2 .9 2 2v12c0 1.1-.9 2-2 2H4c-1.1 0-2-.9-2-2V6c0-1.1.9-2 2-2zm5 14V6H4v12h5zm11 0V6h-9v12h9z";
    public static final String SVG_CHEVRON_LEFT = "M15.41 7.41L14 6l-6 6 6 6 1.41-1.41L10.83 12z";
    public static final String SVG_CHEVRON_RIGHT = "M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z";
    public static final String SVG_CLOSE = "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z";
    public static final String SVG_TRASH = "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z";
    public static final String SVG_BAN = "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.42 0-8-3.58-8-8 0-1.85.63-3.55 1.69-4.9L16.9 18.31C15.55 19.37 13.85 20 12 20zm6.31-3.1L7.1 5.69C8.45 4.63 10.15 4 12 4c4.42 0 8 3.58 8 8 0 1.85-.63 3.55-1.69 4.9z";
    public static final String SVG_USER_PLUS = "M15 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm-9-2V7H4v3H1v2h3v3h2v-3h3v-2H6zm9 4c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z";
    public static final String SVG_MESSAGE = "M20 2H4c-1.1 0-1.99.9-1.99 2L2 22l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-2 12H6v-2h12v2zm0-3H6V9h12v2zm0-3H6V6h12v2z";
    public static final String SVG_USERS = "M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5s-3 1.34-3 3 1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z";
    public static final String SVG_MORE_HORIZONTAL = "M6 10c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm12 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm-6 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z";
    public static final String SVG_CHECK = "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z";
    public static final String SVG_LOCK = "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z";
    public static final String SVG_SHIELD = "M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4z";
    public static final String SVG_PALETTE = "M12 3c-4.97 0-9 4.03-9 9 0 2.12.74 4.07 1.97 5.61L4.35 19.4c-.39.39-.39 1.02 0 1.41.39.39 1.02.39 1.41 0l2.08-2.08C9.28 19.46 10.59 20 12 20c4.97 0 9-4.03 9-9s-4.03-9-9-9zm-5.5 9c-.83 0-1.5-.67-1.5-1.5S5.67 9 6.5 9 8 9.67 8 10.5 7.33 12 6.5 12zm3-4C8.67 8 8 7.33 8 6.5S8.67 5 9.5 5s1.5.67 1.5 1.5S10.33 8 9.5 8zm5 0c-.83 0-1.5-.67-1.5-1.5S13.67 5 14.5 5s1.5.67 1.5 1.5S15.33 8 14.5 8zm3 4c-.83 0-1.5-.67-1.5-1.5S16.67 9 17.5 9s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z";
    public static final String SVG_SETTINGS = "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z";
    public static final String SVG_LOGOUT = "M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5zM4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z";
    public static final String SVG_PLUS = "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z";
    public static final String SVG_IMAGE = "M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z";
    public static final String SVG_EMOJI = "M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8zm3.5-9c.83 0 1.5-.67 1.5-1.5S16.33 8 15.5 8 14 8.67 14 9.5s.67 1.5 1.5 1.5zm-7 0c.83 0 1.5-.67 1.5-1.5S9.33 8 8.5 8 7 8.67 7 9.5 7.67 11 8.5 11zm3.5 6.5c2.33 0 4.31-1.46 5.11-3.5H6.89c.8 2.04 2.78 3.5 5.11 3.5z";
    public static final String SVG_REPLY = "M10 9V5l-7 7 7 7v-4.1c5 0 8.5 1.6 11 5.1-1-5-4-10-11-11z";
    public static final String SVG_SUN = "M6.76 4.84l-1.8-1.79-1.41 1.41 1.79 1.79 1.42-1.41zM4 10.5H1v2h3v-2zm9-9.95h-2V3.5h2V.55zm7.45 3.91l-1.41-1.41-1.79 1.79 1.41 1.41 1.79-1.79zm-3.21 13.7l1.79 1.8 1.41-1.41-1.8-1.79-1.4 1.4zM20 10.5v2h3v-2h-3zm-8-5c-3.31 0-6 2.69-6 6s2.69 6 6 6 6-2.69 6-6-2.69-6-6-6zm-1 16.95h2V19.5h-2v2.95zm-7.45-3.91l1.41 1.41 1.79-1.8-1.41-1.41-1.79 1.8z";
    public static final String SVG_MOON = "M12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9 9-4.03 9-9c0-.46-.04-.92-.1-1.36-.98 1.37-2.58 2.26-4.4 2.26-2.98 0-5.4-2.42-5.4-5.4 0-1.81.89-3.42 2.26-4.4-.44-.06-.9-.1-1.36-.1z";
    public static final String SVG_DOWNLOAD = "M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z";
    public static final String SVG_BOLD = "M15.6 10.79c.97-.67 1.65-1.77 1.65-2.79 0-2.26-1.75-4-4-4H7v14h7.04c2.09 0 3.71-1.7 3.71-3.79 0-1.52-.86-2.82-2.15-3.42zM10 6.5h3c.83 0 1.5.67 1.5 1.5s-.67 1.5-1.5 1.5h-3v-3zm3.5 9H10v-3h3.5c.83 0 1.5.67 1.5 1.5s-.67 1.5-1.5 1.5z";
    public static final String SVG_ITALIC = "M10 4v3h2.21l-3.42 8H6v3h8v-3h-2.21l3.42-8H18V4h-8z";
    public static final String SVG_CODE = "M9.4 16.6L4.8 12l4.6-4.6L8 6l-6 6 6 6 1.4-1.4zm5.2 0l4.6-4.6-4.6-4.6L16 6l6 6-6 6-1.4-1.4z";
    public static final String SVG_SEND = "M2.01 21L23 12 2.01 3 2 10l15 2-15 2z";
    public static final String SVG_SPARKLES = "M19 3l1.25 3.75L24 8l-3.75 1.25L19 13l-1.25-3.75L14 8l3.75-1.25L19 3zM9.5 5l2 6 6 2-6 2-2 6-2-6-6-2 6-2 2-6z";
    public static final String SVG_EYE = "M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z";
    public static final String SVG_EYE_OFF = "M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z";
    public static final String SVG_CHEVRON_UP = "M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z";
    public static final String SVG_CHEVRON_DOWN = "M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z";
    public static final String SVG_GLOBE = "M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zm6.93 6h-2.95c-.32-1.25-.78-2.45-1.38-3.56 1.84.63 3.37 1.91 4.33 3.56zM12 4.04c.83 1.2 1.48 2.53 1.91 3.96h-3.82c.43-1.43 1.08-2.76 1.91-3.96zM4.26 14C4.1 13.36 4 12.69 4 12s.1-1.36.26-2h3.38c-.08.66-.14 1.32-.14 2 0 .68.06 1.34.14 2H4.26zm.82 2h2.95c.32 1.25.78 2.45 1.38 3.56-1.84-.63-3.37-1.91-4.33-3.56zm2.95-8H5.08c.96-1.65 2.49-2.93 4.33-3.56C8.81 5.55 8.35 6.75 8.03 8zM12 19.96c-.83-1.2-1.48-2.53-1.91-3.96h3.82c-.43 1.43-1.08 2.76-1.91 3.96zM14.34 14H9.66c-.09-.66-.16-1.32-.16-2 0-.68.07-1.35.16-2h4.68c.09.65.16 1.32.16 2 0 .68-.07 1.34-.16 2zm.25 5.56c.6-1.11 1.06-2.31 1.38-3.56h2.95c-.96 1.65-2.49 2.93-4.33 3.56zM16.36 14c.08-.66.14-1.32.14-2 0-.68-.06-1.34-.14-2h3.38c.16.64.26 1.31.26 2s-.1 1.36-.26 2h-3.38z";
    public static final String SVG_MAIL = "M20 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4l-8 5-8-5V6l8 5 8-5v2z";
    public static final String SVG_USER = "M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z";
    public static final String SVG_COPY = "M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z";

    public enum IconTone {
        DEFAULT("svg-icon-default"),
        MUTED("svg-icon-muted"),
        ACCENT("svg-icon-accent"),
        ON_ACCENT("svg-icon-on-accent"),
        AI("svg-icon-ai"),
        INFO("svg-icon-info"),
        WARNING("svg-icon-warning"),
        DANGER("svg-icon-danger"),
        SUCCESS("svg-icon-success");

        private final String styleClass;
        IconTone(String styleClass) { this.styleClass = styleClass; }
        public String styleClass() { return styleClass; }
    }

    public static void applyRoundedClip(Region region, double radius) {
        if (region == null) return;
        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.setArcWidth(radius * 2.0);
        clip.setArcHeight(radius * 2.0);
        clip.widthProperty().bind(region.widthProperty());
        clip.heightProperty().bind(region.heightProperty());
        region.setClip(clip);
    }

    public static UserUiModel.AvatarTone avatarTone(String nameOrUsername) {
        return UserUiModel.avatarTone(nameOrUsername, isDarkMode());
    }

    /**
     * Tạo icon vector tỷ lệ đồng nhất 1:1 (không bao giờ kéo giãn dọc) bọc trong hộp vuông cố định.
     */
    public static StackPane createVectorIcon(String pathData, double boxPx, IconTone tone) {
        SVGPath svg = new SVGPath();
        svg.setContent(pathData);
        svg.getStyleClass().add((tone != null ? tone : IconTone.DEFAULT).styleClass());

        javafx.geometry.Bounds b = svg.getLayoutBounds();
        double maxSide = Math.max(b.getWidth(), b.getHeight());
        double scale = maxSide > 0.5 ? (boxPx * 0.85) / maxSide : (boxPx / 24.0);
        svg.setScaleX(scale);
        svg.setScaleY(scale);

        javafx.scene.Group group = new javafx.scene.Group(svg);
        StackPane box = new StackPane(group);
        box.setPrefSize(boxPx, boxPx);
        box.setMinSize(boxPx, boxPx);
        box.setMaxSize(boxPx, boxPx);
        box.setAlignment(Pos.CENTER);
        box.setMouseTransparent(true);
        return box;
    }

    /**
     * Tạo thumbnail hình vuông sắc nét bằng center-crop (giữ nguyên tỷ lệ gốc, không bóp méo ảnh).
     */
    public static javafx.scene.image.ImageView createSquareThumbnail(
            javafx.scene.image.Image image, double sizePx, double cornerRadiusPx) {
        javafx.scene.image.ImageView iv = new javafx.scene.image.ImageView(image);
        iv.setPreserveRatio(true);
        iv.setSmooth(true);
        if (image != null && image.getWidth() > 0 && image.getHeight() > 0) {
            double side = Math.min(image.getWidth(), image.getHeight());
            double vx = (image.getWidth() - side) / 2.0;
            double vy = (image.getHeight() - side) / 2.0;
            iv.setViewport(new javafx.geometry.Rectangle2D(vx, vy, side, side));
        }
        iv.setFitWidth(sizePx);
        iv.setFitHeight(sizePx);
        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(sizePx, sizePx);
        clip.setArcWidth(cornerRadiusPx * 2.0);
        clip.setArcHeight(cornerRadiusPx * 2.0);
        iv.setClip(clip);
        return iv;
    }

    /**
     * Tạo đối tượng SVGPath chuẩn sắc thái -icon-default (không bị đè màu bởi CSS cũ).
     */
    public static SVGPath createSvgIcon(String pathData, double scale) {
        SVGPath svg = new SVGPath();
        svg.setContent(pathData);
        svg.getStyleClass().add("svg-icon-default");
        if (scale != 1.0) {
            svg.setScaleX(scale);
            svg.setScaleY(scale);
        }
        return svg;
    }

    /**
     * Tạo đối tượng SVGPath với màu sắc tùy biến (giữ tỷ lệ đồng nhất 1:1).
     */
    public static SVGPath createSvgIcon(String pathData, double scale, String colorHex) {
        SVGPath svg = new SVGPath();
        svg.setContent(pathData);
        if (colorHex != null && !colorHex.isBlank()) {
            svg.setFill(Color.web(colorHex));
        } else {
            svg.getStyleClass().add("svg-icon-default");
        }
        if (scale != 1.0) {
            svg.setScaleX(scale);
            svg.setScaleY(scale);
        }
        return svg;
    }

    // =========================================================================
    // ĐƯỜNG CONG GIA TỐC VẬT LÝ CHUẨN MICROSOFT FLUENT 2
    // =========================================================================
    /** Gia tốc Decelerate (Phóng nhanh rồi phanh êm): Dùng khi xuất hiện / Enter */
    public static final Interpolator FLUENT_DECELERATE = Interpolator.SPLINE(0.1, 0.9, 0.2, 1.0);
    /** Gia tốc Accelerate (Tăng tốc rồi biến mất): Dùng khi rút lui / Exit */
    public static final Interpolator FLUENT_ACCELERATE = Interpolator.SPLINE(0.7, 0.0, 1.0, 0.5);
    /** Gia tốc Standard / Point-to-Point (Bắt đầu nhanh, lướt êm): Dùng khi chuyển vị trí */
    public static final Interpolator FLUENT_STANDARD = Interpolator.SPLINE(0.8, 0.0, 0.2, 1.0);

    private JavaFXTheme() {}

    /**
     * Tạo nhãn Field Label kèm dấu sao đỏ bắt buộc theo chuẩn UX
     */
    public static HBox createFieldLabel(String text, boolean isRequired) {
        HBox box = new HBox(2);
        box.setAlignment(Pos.CENTER_LEFT);

        Label lbl = new Label(text.toUpperCase());
        lbl.getStyleClass().add("field-label");
        box.getChildren().add(lbl);

        if (isRequired) {
            Label star = new Label("*");
            star.getStyleClass().add("required-star");
            box.getChildren().add(star);
        }
        return box;
    }

    /**
     * Component Password Field nâng cao có nút con mắt (Eye reveal button)
     * Đồng bộ 2 chiều giữa PasswordField (dấu chấm) và TextField (chữ thường).
     */
    public static class PasswordFieldWrapper {
        private final StackPane container = new StackPane();
        private final PasswordField passwordField = new PasswordField();
        private final TextField textField = new TextField();
        private final Button btnToggle = new Button();
        private boolean isRevealed = false;

        public PasswordFieldWrapper(String initialText, String promptText) {
            passwordField.setText(initialText);
            textField.setText(initialText);

            passwordField.setPromptText(promptText);
            textField.setPromptText(promptText);

            // TextField ban dau an di
            textField.setVisible(false);
            textField.setManaged(false);

            // Dong bo du lieu 2 chieu
            passwordField.textProperty().addListener((obs, oldVal, newVal) -> {
                if (!textField.getText().equals(newVal)) {
                    textField.setText(newVal);
                }
                clearError(container);
            });

            textField.textProperty().addListener((obs, oldVal, newVal) -> {
                if (!passwordField.getText().equals(newVal)) {
                    passwordField.setText(newVal);
                }
                clearError(container);
            });

            // Nut toggle con mat vector 1:1 co animation vi mo
            btnToggle.setGraphic(createVectorIcon(SVG_EYE, 16, IconTone.DEFAULT));
            btnToggle.getStyleClass().add("btn-eye-toggle");
            btnToggle.setFocusTraversable(false);
            btnToggle.setAccessibleText("Hiện hoặc ẩn mật khẩu");
            btnToggle.setOnAction(e -> toggleReveal());
            applyIconButton(btnToggle);

            StackPane.setAlignment(btnToggle, Pos.CENTER_RIGHT);
            StackPane.setMargin(btnToggle, new Insets(0, 8, 0, 0));

            // Set padding cho input de chu khong bi de len nut mat
            passwordField.setPadding(new Insets(8, 40, 8, 14));
            textField.setPadding(new Insets(8, 40, 8, 14));

            container.getChildren().addAll(passwordField, textField, btnToggle);
            HBox.setHgrow(container, Priority.ALWAYS);
        }

        private void toggleReveal() {
            isRevealed = !isRevealed;
            if (isRevealed) {
                textField.setText(passwordField.getText());
                textField.setVisible(true);
                textField.setManaged(true);
                passwordField.setVisible(false);
                passwordField.setManaged(false);
                btnToggle.setGraphic(createVectorIcon(SVG_EYE_OFF, 16, IconTone.ACCENT));
                textField.requestFocus();
                textField.positionCaret(textField.getText().length());
            } else {
                passwordField.setText(textField.getText());
                passwordField.setVisible(true);
                passwordField.setManaged(true);
                textField.setVisible(false);
                textField.setManaged(false);
                btnToggle.setGraphic(createVectorIcon(SVG_EYE, 16, IconTone.DEFAULT));
                passwordField.requestFocus();
                passwordField.positionCaret(passwordField.getText().length());
            }
        }

        public StackPane getContainer() {
            return container;
        }

        public String getText() {
            return isRevealed ? textField.getText() : passwordField.getText();
        }

        public void setText(String text) {
            passwordField.setText(text);
            textField.setText(text);
        }

        public void clear() {
            passwordField.clear();
            textField.clear();
        }

        public PasswordField getPasswordField() {
            return passwordField;
        }

        public TextField getTextField() {
            return textField;
        }

        public void requestFocus() {
            if (isRevealed) {
                textField.requestFocus();
            } else {
                passwordField.requestFocus();
            }
        }
    }

    /**
     * Hiệu ứng Horizontal Spring Shake 60fps khi lỗi validation (±8px trong 200ms)
     */
    public static void shakeNode(Node node) {
        if (!node.getStyleClass().contains("input-error")) {
            node.getStyleClass().add("input-error");
        }

        TranslateTransition tt = new TranslateTransition(Duration.millis(50), node);
        tt.setFromX(0);
        tt.setByX(8);
        tt.setCycleCount(4);
        tt.setAutoReverse(true);
        tt.setOnFinished(e -> node.setTranslateX(0));
        tt.play();
    }

    /**
     * Xóa viền đỏ báo lỗi khi người dùng bắt đầu gõ lại
     */
    public static void clearError(Node node) {
        node.getStyleClass().remove("input-error");
    }

    /**
     * Tính toán độ mạnh mật khẩu trả về điểm % từ 0 đến 100
     */
    public static int calculatePasswordStrength(String password) {
        if (password == null || password.isEmpty()) return 0;
        int score = 0;
        if (password.length() >= 6) score += 25;
        if (password.length() >= 9) score += 20;
        if (password.matches(".*[A-Z].*")) score += 20;
        if (password.matches(".*[0-9].*")) score += 20;
        if (password.matches(".*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>\\/?].*")) score += 15;
        return Math.min(score, 100);
    }

    /**
     * Hiệu ứng nảy xúc giác cao cấp (Tactile Micro-press & Hover Elevation):
     * - Khi di chuột (Hover): Nâng nhẹ lên 1.025x trong 110ms với Fluent 2 Decelerate.
     * - Khi nhấn (Pressed): Co lún 0.965x trong 65ms mang lại cảm giác phản hồi cơ học rõ rệt.
     * - Khi nhả (Released): Đàn hồi phục hồi về 1.025x trong 85ms.
     * - Khi rời chuột (Exited): Trở về kích thước chuẩn 1.0x trong 100ms.
     */
    public static void applyTactileButton(Button button) {
        if (button == null) return;

        ScaleTransition hoverAnim = new ScaleTransition(Duration.millis(110), button);
        hoverAnim.setInterpolator(FLUENT_DECELERATE);

        ScaleTransition pressAnim = new ScaleTransition(Duration.millis(65), button);
        pressAnim.setInterpolator(FLUENT_DECELERATE);

        button.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
            if (!button.isDisabled()) {
                hoverAnim.stop();
                hoverAnim.setToX(1.025);
                hoverAnim.setToY(1.025);
                hoverAnim.playFromStart();
            }
        });

        button.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            hoverAnim.stop();
            pressAnim.stop();
            hoverAnim.setToX(1.0);
            hoverAnim.setToY(1.0);
            hoverAnim.playFromStart();
        });

        button.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            if (!button.isDisabled()) {
                hoverAnim.stop();
                pressAnim.stop();
                pressAnim.setToX(0.965);
                pressAnim.setToY(0.965);
                pressAnim.playFromStart();
            }
        });

        button.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            if (!button.isDisabled()) {
                pressAnim.stop();
                hoverAnim.stop();
                hoverAnim.setToX(1.025);
                hoverAnim.setToY(1.025);
                hoverAnim.playFromStart();
            }
        });
    }

    /**
     * Hiệu ứng vi mô cho nút Icon (phóng nhẹ khi hover, co nhẹ khi bấm):
     * - Khi di chuột vào (Hover): Phóng nhẹ 1.08x trong 100ms.
     * - Khi rời chuột (Exit): Khôi phục 1.0x trong 100ms.
     * - Khi nhấn (Pressed): Co nhẹ 0.94x trong 60ms.
     */
    public static void applyIconButton(Button button) {
        if (button == null) return;

        ScaleTransition hoverAnim = new ScaleTransition(Duration.millis(100), button);
        hoverAnim.setInterpolator(FLUENT_DECELERATE);

        ScaleTransition clickAnim = new ScaleTransition(Duration.millis(60), button);
        clickAnim.setInterpolator(FLUENT_DECELERATE);

        button.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
            if (!button.isDisabled()) {
                hoverAnim.stop();
                hoverAnim.setToX(1.08);
                hoverAnim.setToY(1.08);
                hoverAnim.playFromStart();
            }
        });

        button.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            hoverAnim.stop();
            clickAnim.stop();
            hoverAnim.setToX(1.0);
            hoverAnim.setToY(1.0);
            hoverAnim.playFromStart();
        });

        button.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            if (!button.isDisabled()) {
                clickAnim.stop();
                clickAnim.setToX(0.94);
                clickAnim.setToY(0.94);
                clickAnim.playFromStart();
            }
        });

        button.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            clickAnim.stop();
            hoverAnim.stop();
            hoverAnim.setToX(1.08);
            hoverAnim.setToY(1.08);
            hoverAnim.playFromStart();
        });
    }

    /**
     * Hiệu ứng cho nút Đóng / Thoát ✕ với sắc đỏ cảnh báo (Destructive Red Hover):
     * - Khi hover: Đổi màu icon sang đỏ rực #FA777C và phóng nhẹ 1.1x.
     * - Khi nhấn (Pressed): Co nhẹ 0.92x.
     * - Khi thoát: Trở về màu muted #8E929B và tỉ lệ 1.0x.
     */
    public static void applyCloseButton(Button button) {
        if (button == null) return;
        if (!button.getStyleClass().contains("dialog-close-btn")) {
            button.getStyleClass().add("dialog-close-btn");
        }

        ScaleTransition hoverAnim = new ScaleTransition(Duration.millis(100), button);
        hoverAnim.setInterpolator(FLUENT_DECELERATE);

        ScaleTransition clickAnim = new ScaleTransition(Duration.millis(60), button);
        clickAnim.setInterpolator(FLUENT_DECELERATE);

        button.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
            if (!button.isDisabled()) {
                hoverAnim.stop();
                hoverAnim.setToX(1.1);
                hoverAnim.setToY(1.1);
                hoverAnim.playFromStart();
            }
        });

        button.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            hoverAnim.stop();
            clickAnim.stop();
            hoverAnim.setToX(1.0);
            hoverAnim.setToY(1.0);
            hoverAnim.playFromStart();
        });

        button.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            if (!button.isDisabled()) {
                clickAnim.stop();
                clickAnim.setToX(0.92);
                clickAnim.setToY(0.92);
                clickAnim.playFromStart();
            }
        });

        button.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            clickAnim.stop();
            hoverAnim.stop();
            hoverAnim.setToX(1.1);
            hoverAnim.setToY(1.1);
            hoverAnim.playFromStart();
        });
    }

    /**
     * Hiệu ứng xuất hiện cho Modal Dialog theo chuẩn Fluent 2 / macOS:
     * - Phóng nhẹ từ 0.96x lên 1.0x kết hợp Fade-in trong 180ms.
     * - Easing: Decelerate phanh êm.
     */
    public static void applyModalEntrance(Parent rootNode) {
        if (rootNode == null) return;
        rootNode.setOpacity(0.0);
        rootNode.setScaleX(0.96);
        rootNode.setScaleY(0.96);

        ScaleTransition st = new ScaleTransition(Duration.millis(180), rootNode);
        st.setFromX(0.96);
        st.setFromY(0.96);
        st.setToX(1.0);
        st.setToY(1.0);
        st.setInterpolator(FLUENT_DECELERATE);

        FadeTransition ft = new FadeTransition(Duration.millis(180), rootNode);
        ft.setFromValue(0.0);
        ft.setToValue(1.0);
        ft.setInterpolator(FLUENT_DECELERATE);

        new ParallelTransition(st, ft).play();
    }

    /**
     * Hiệu ứng đóng Modal Dialog:
     * - Co nhẹ xuống 0.97x kết hợp Fade-out trong 120ms (đóng nhanh hơn mở theo chuẩn Fluent 2).
     * - Easing: Accelerate rút nhanh.
     */
    public static void closeModalWithAnimation(Stage dialog, Parent rootNode) {
        if (dialog == null) return;
        if (rootNode == null) {
            dialog.close();
            return;
        }

        ScaleTransition st = new ScaleTransition(Duration.millis(120), rootNode);
        st.setToX(0.97);
        st.setToY(0.97);
        st.setInterpolator(FLUENT_ACCELERATE);

        FadeTransition ft = new FadeTransition(Duration.millis(120), rootNode);
        ft.setToValue(0.0);
        ft.setInterpolator(FLUENT_ACCELERATE);

        ParallelTransition pt = new ParallelTransition(st, ft);
        pt.setOnFinished(e -> dialog.close());
        pt.play();
    }

    /**
     * Hiệu ứng chuyển đổi nội dung Tab / View (Short-distance Slide 8px + Fade):
     * - Thời lượng 150ms, gia tốc Decelerate.
     */
    public static void applyTabContentTransition(Node contentNode, boolean fromRight) {
        if (contentNode == null) return;
        contentNode.setOpacity(0.0);
        contentNode.setTranslateX(fromRight ? 8 : -8);

        TranslateTransition tt = new TranslateTransition(Duration.millis(150), contentNode);
        tt.setToX(0);
        tt.setInterpolator(FLUENT_DECELERATE);

        FadeTransition ft = new FadeTransition(Duration.millis(150), contentNode);
        ft.setToValue(1.0);
        ft.setInterpolator(FLUENT_DECELERATE);

        new ParallelTransition(tt, ft).play();
    }

    private static final String COLLAPSE_ANIM_KEY = "jfx.collapsible.anim";
    private static final String COLLAPSE_CLIP_KEY = "jfx.collapsible.clip";
    private static final double RESIZE_HANDLE_WIDTH = 8.0;

    /**
     * Dừng animation đóng/mở đang chạy (nếu có) trên một panel có thể thu gọn.
     */
    public static void stopCollapsibleAnimation(Node slot) {
        if (slot == null) return;
        Object running = slot.getProperties().remove(COLLAPSE_ANIM_KEY);
        if (running instanceof Animation anim) {
            anim.stop();
        }
    }

    /**
     * Hiệu ứng đóng/mở mượt cho cột bên (Sidebar trái / Drawer phải) nằm trong StackPane cắt khung (clip):
     * - Nội dung bên trong ({@code content}) luôn giữ nguyên bề rộng {@code targetWidth} nên không bị bóp/nhảy chữ.
     * - Khung chứa ({@code slot}) co giãn mượt từ 0 ↔ {@code targetWidth} kèm clip tạm thời trong lúc chạy,
     *   giúp vùng chat ở giữa giãn/co đồng bộ theo từng khung hình, không chồng chéo lên NavRail hay khung chat.
     * - Tự động hủy và đảo chiều mượt từ vị trí hiện tại nếu người dùng bấm liên tiếp.
     */
    public static void animateCollapsiblePanel(
            StackPane slot,
            Region content,
            Region resizeHandle,
            double targetWidth,
            boolean open,
            Runnable onComplete) {
        if (slot == null || content == null) return;
        stopCollapsibleAnimation(slot);

        double safeTargetW = Math.max(0.0, targetWidth);
        content.setMinWidth(safeTargetW);
        content.setPrefWidth(safeTargetW);
        content.setMaxWidth(safeTargetW);
        content.setTranslateX(0);

        double currentW = (slot.isVisible() && slot.isManaged())
                ? Math.max(0.0, slot.getWidth() > 0 ? slot.getWidth() : slot.getPrefWidth())
                : 0.0;
        double startProgress = safeTargetW > 0
                ? Math.max(0.0, Math.min(1.0, currentW / safeTargetW))
                : (open ? 0.0 : 1.0);
        double endProgress = open ? 1.0 : 0.0;

        if (open) {
            slot.setVisible(true);
            slot.setManaged(true);
        }

        if (Math.abs(endProgress - startProgress) < 1e-3) {
            applyCollapsibleFinalState(slot, content, resizeHandle, safeTargetW, open);
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }

        Rectangle clip = (Rectangle) slot.getProperties().get(COLLAPSE_CLIP_KEY);
        if (clip == null) {
            clip = new Rectangle();
            clip.widthProperty().bind(slot.widthProperty());
            clip.heightProperty().bind(slot.heightProperty());
            slot.getProperties().put(COLLAPSE_CLIP_KEY, clip);
        }
        slot.setClip(clip);

        applyCollapsibleFrame(slot, content, resizeHandle, safeTargetW, startProgress);

        DoubleProperty progress = new SimpleDoubleProperty(startProgress);
        progress.addListener((obs, ov, nv) ->
                applyCollapsibleFrame(slot, content, resizeHandle, safeTargetW, nv.doubleValue()));

        double baseMs = open ? 220.0 : 190.0;
        double durationMs = Math.max(85.0, baseMs * Math.abs(endProgress - startProgress));
        Timeline tl = new Timeline(
                new KeyFrame(Duration.millis(durationMs),
                        new KeyValue(progress, endProgress, FLUENT_DECELERATE)));
        slot.getProperties().put(COLLAPSE_ANIM_KEY, tl);
        tl.setOnFinished(e -> {
            if (slot.getProperties().get(COLLAPSE_ANIM_KEY) == tl) {
                slot.getProperties().remove(COLLAPSE_ANIM_KEY);
            }
            applyCollapsibleFinalState(slot, content, resizeHandle, safeTargetW, open);
            if (onComplete != null) {
                onComplete.run();
            }
        });
        tl.play();
    }

    private static void applyCollapsibleFrame(
            StackPane slot, Region content, Region resizeHandle, double targetW, double rawProgress) {
        double p = Math.max(0.0, Math.min(1.0, rawProgress));
        double w = targetW * p;
        slot.setMinWidth(w);
        slot.setPrefWidth(w);
        slot.setMaxWidth(w);
        content.setOpacity(p);
        if (resizeHandle != null) {
            double hw = RESIZE_HANDLE_WIDTH * p;
            resizeHandle.setMinWidth(hw);
            resizeHandle.setPrefWidth(hw);
            resizeHandle.setMaxWidth(hw);
            resizeHandle.setOpacity(p);
        }
    }

    private static void applyCollapsibleFinalState(
            StackPane slot, Region content, Region resizeHandle, double targetW, boolean open) {
        slot.setClip(null);
        content.setOpacity(1.0);
        if (open) {
            slot.setVisible(true);
            slot.setManaged(true);
            slot.setMinWidth(targetW);
            slot.setPrefWidth(targetW);
            slot.setMaxWidth(targetW);
        } else {
            slot.setVisible(false);
            slot.setManaged(false);
            slot.setMinWidth(0);
            slot.setPrefWidth(0);
            slot.setMaxWidth(0);
        }
        if (resizeHandle != null) {
            resizeHandle.setMinWidth(RESIZE_HANDLE_WIDTH);
            resizeHandle.setPrefWidth(RESIZE_HANDLE_WIDTH);
            resizeHandle.setMaxWidth(RESIZE_HANDLE_WIDTH);
            resizeHandle.setOpacity(1.0);
        }
    }

    /**
     * Hiệu ứng trượt mở Drawer cạnh bên (Fluent 2 Decelerate 220ms, TranslateX -> 0 + Opacity 0 -> 1)
     */
    public static void animateDrawerOpen(Region drawer, double width) {
        if (drawer == null) return;
        stopCollapsibleAnimation(drawer);
        drawer.setVisible(true);
        drawer.setManaged(true);
        drawer.setOpacity(0.0);
        drawer.setTranslateX(width);

        TranslateTransition tt = new TranslateTransition(Duration.millis(220), drawer);
        tt.setToX(0);
        tt.setInterpolator(FLUENT_DECELERATE);

        FadeTransition ft = new FadeTransition(Duration.millis(220), drawer);
        ft.setToValue(1.0);
        ft.setInterpolator(FLUENT_DECELERATE);

        ParallelTransition pt = new ParallelTransition(tt, ft);
        drawer.getProperties().put(COLLAPSE_ANIM_KEY, pt);
        pt.setOnFinished(e -> {
            if (drawer.getProperties().get(COLLAPSE_ANIM_KEY) == pt) {
                drawer.getProperties().remove(COLLAPSE_ANIM_KEY);
            }
        });
        pt.play();
    }

    /**
     * Hiệu ứng trượt đóng Drawer cạnh bên (Fluent 2 Accelerate 160ms, TranslateX 0 -> width + Opacity 1 -> 0)
     */
    public static void animateDrawerClose(Region drawer, double width, Runnable onComplete) {
        if (drawer == null) return;
        stopCollapsibleAnimation(drawer);

        TranslateTransition tt = new TranslateTransition(Duration.millis(160), drawer);
        tt.setToX(width);
        tt.setInterpolator(FLUENT_ACCELERATE);

        FadeTransition ft = new FadeTransition(Duration.millis(160), drawer);
        ft.setToValue(0.0);
        ft.setInterpolator(FLUENT_ACCELERATE);

        ParallelTransition pt = new ParallelTransition(tt, ft);
        drawer.getProperties().put(COLLAPSE_ANIM_KEY, pt);
        pt.setOnFinished(e -> {
            if (drawer.getProperties().get(COLLAPSE_ANIM_KEY) == pt) {
                drawer.getProperties().remove(COLLAPSE_ANIM_KEY);
            }
            drawer.setVisible(false);
            drawer.setManaged(false);
            drawer.setTranslateX(0);
            drawer.setOpacity(1.0);
            if (onComplete != null) {
                onComplete.run();
            }
        });
        pt.play();
    }

    /**
     * Hiệu ứng trượt mở Drawer cạnh trái (Fluent 2 Decelerate 220ms, TranslateX -width -> 0)
     */
    public static void animateLeftDrawerOpen(Region drawer, double width) {
        if (drawer == null) return;
        stopCollapsibleAnimation(drawer);
        drawer.setVisible(true);
        drawer.setManaged(true);
        drawer.setOpacity(0.0);
        drawer.setTranslateX(-width);

        TranslateTransition tt = new TranslateTransition(Duration.millis(220), drawer);
        tt.setToX(0);
        tt.setInterpolator(FLUENT_DECELERATE);

        FadeTransition ft = new FadeTransition(Duration.millis(220), drawer);
        ft.setToValue(1.0);
        ft.setInterpolator(FLUENT_DECELERATE);

        ParallelTransition pt = new ParallelTransition(tt, ft);
        drawer.getProperties().put(COLLAPSE_ANIM_KEY, pt);
        pt.setOnFinished(e -> {
            if (drawer.getProperties().get(COLLAPSE_ANIM_KEY) == pt) {
                drawer.getProperties().remove(COLLAPSE_ANIM_KEY);
            }
        });
        pt.play();
    }

    /**
     * Hiệu ứng trượt đóng Drawer cạnh trái (Fluent 2 Accelerate 160ms, TranslateX 0 -> -width)
     */
    public static void animateLeftDrawerClose(Region drawer, double width, Runnable onComplete) {
        if (drawer == null) return;
        stopCollapsibleAnimation(drawer);

        TranslateTransition tt = new TranslateTransition(Duration.millis(160), drawer);
        tt.setToX(-width);
        tt.setInterpolator(FLUENT_ACCELERATE);

        FadeTransition ft = new FadeTransition(Duration.millis(160), drawer);
        ft.setToValue(0.0);
        ft.setInterpolator(FLUENT_ACCELERATE);

        ParallelTransition pt = new ParallelTransition(tt, ft);
        drawer.getProperties().put(COLLAPSE_ANIM_KEY, pt);
        pt.setOnFinished(e -> {
            if (drawer.getProperties().get(COLLAPSE_ANIM_KEY) == pt) {
                drawer.getProperties().remove(COLLAPSE_ANIM_KEY);
            }
            drawer.setVisible(false);
            drawer.setManaged(false);
            drawer.setTranslateX(0);
            drawer.setOpacity(1.0);
            if (onComplete != null) {
                onComplete.run();
            }
        });
        pt.play();
    }

    /**
     * Gắn stylesheet Obsidian Dark và cấu hình hiển thị chuẩn cho ContextMenu
     */
    public static void applyContextMenuTheme(ContextMenu cm) {
        if (cm == null) return;
        java.net.URL cssUrl = JavaFXTheme.class.getResource("/user/theme.css");
        cm.addEventHandler(javafx.stage.WindowEvent.WINDOW_SHOWING, e -> {
            if (cm.getScene() != null) {
                if (cssUrl != null && !cm.getScene().getStylesheets().contains(cssUrl.toExternalForm())) {
                    cm.getScene().getStylesheets().add(cssUrl.toExternalForm());
                }
                javafx.scene.Parent root = cm.getScene().getRoot();
                if (root != null) {
                    root.getStyleClass().remove("theme-dark");
                    if (isDarkMode()) {
                        root.getStyleClass().add("theme-dark");
                    }
                }
            }
            cm.getStyleClass().remove("theme-dark");
            if (isDarkMode()) {
                cm.getStyleClass().add("theme-dark");
            }
        });
    }

    /**
     * Chuẩn hóa DialogPane của JavaFX Dialog (Alert, TextInputDialog) theo Obsidian Dark
     * Loại bỏ icon Modena mặc định thô ráp, nạp stylesheet theme.css và hiệu ứng phóng êm.
     */
    public static void applyDialogTheme(Dialog<?> dialog) {
        if (dialog == null) return;
        try {
            dialog.initStyle(StageStyle.TRANSPARENT);
        } catch (Exception ignored) {}
        DialogPane pane = dialog.getDialogPane();
        java.net.URL cssUrl = JavaFXTheme.class.getResource("/user/theme.css");
        if (cssUrl != null) {
            if (!pane.getStylesheets().contains(cssUrl.toExternalForm())) {
                pane.getStylesheets().add(cssUrl.toExternalForm());
            }
        }
        dialog.setGraphic(null);
        applySavedTheme(pane.getScene());
        pane.getStyleClass().remove("theme-dark");
        if (isDarkMode()) {
            pane.getStyleClass().add("theme-dark");
        }
        dialog.setOnShowing(e -> {
            DialogPane p = dialog.getDialogPane();
            p.getStyleClass().remove("theme-dark");
            if (isDarkMode()) {
                p.getStyleClass().add("theme-dark");
            }
            if (p.getScene() != null) {
                p.getScene().setFill(Color.TRANSPARENT);
                Stage stg = (Stage) p.getScene().getWindow();
                if (stg != null) {
                    final double[] dragDelta = new double[2];
                    p.setOnMousePressed(me -> {
                        dragDelta[0] = stg.getX() - me.getScreenX();
                        dragDelta[1] = stg.getY() - me.getScreenY();
                    });
                    p.setOnMouseDragged(me -> {
                        stg.setX(me.getScreenX() + dragDelta[0]);
                        stg.setY(me.getScreenY() + dragDelta[1]);
                    });
                }
            }
            applyModalEntrance(p);
        });
    }

    /**
     * Hộp thoại nhập văn bản chuẩn hóa Obsidian Dark (thay thế TextInputDialog gốc của JavaFX)
     */
    public static Optional<String> showInputDialog(Window owner, String title, String header, String prompt, String initialValue) {
        TextInputDialog dialog = new TextInputDialog(initialValue != null ? initialValue : "");
        if (owner != null) dialog.initOwner(owner);
        dialog.setTitle(title);
        dialog.setHeaderText(header);
        dialog.setContentText(prompt);
        applyDialogTheme(dialog);
        TextField editor = dialog.getEditor();
        if (editor != null) {
            editor.getStyleClass().add("text-field");
            editor.setStyle("-fx-font-size: 13.5px; -fx-padding: 8px 12px;");
        }
        return dialog.showAndWait();
    }

    /**
     * Hộp thoại xác nhận thao tác chuẩn hóa Obsidian Dark (thay thế Alert.CONFIRMATION gốc)
     */
    public static boolean showConfirmDialog(Window owner, String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        if (owner != null) alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        applyDialogTheme(alert);

        DialogPane pane = alert.getDialogPane();
        Button okBtn = (Button) pane.lookupButton(ButtonType.OK);
        if (okBtn != null) {
            okBtn.getStyleClass().add("btn-primary");
            applyTactileButton(okBtn);
        }
        Button cancelBtn = (Button) pane.lookupButton(ButtonType.CANCEL);
        if (cancelBtn != null) {
            cancelBtn.getStyleClass().add("btn-secondary");
            applyTactileButton(cancelBtn);
        }

        Optional<ButtonType> res = alert.showAndWait();
        return res.isPresent() && res.get() == ButtonType.OK;
    }

    /**
     * Hộp thoại cảnh báo & xác nhận thao tác nguy hiểm / hủy bỏ / xóa dữ liệu (Destructive Confirmation):
     * - Nút Xác nhận mang sắc đỏ cảnh báo (#ED4245 / .btn-danger), có tactile feedback.
     * - Nút Hủy bỏ mang sắc thứ cấp (.btn-secondary) an toàn.
     */
    public static boolean showDestructiveConfirmDialog(Window owner, String title, String header, String content, String confirmText) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        if (owner != null) alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        applyDialogTheme(alert);

        ButtonType btnConfirm = new ButtonType(confirmText != null ? confirmText : "Xác nhận xóa", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnCancel = new ButtonType("Hủy bỏ", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(btnConfirm, btnCancel);

        DialogPane pane = alert.getDialogPane();
        pane.setStyle(pane.getStyle() + "; -fx-border-color: rgba(237, 66, 69, 0.4);");

        Button okBtn = (Button) pane.lookupButton(btnConfirm);
        if (okBtn != null) {
            okBtn.setStyle(
                "-fx-background-color: #ED4245; " +
                "-fx-text-fill: #FFFFFF; " +
                "-fx-font-weight: bold; " +
                "-fx-font-size: 13px; " +
                "-fx-padding: 8px 16px; " +
                "-fx-background-radius: 8px; " +
                "-fx-cursor: hand;"
            );
            applyTactileButton(okBtn);
        }

        Button cancelBtn = (Button) pane.lookupButton(btnCancel);
        if (cancelBtn != null) {
            cancelBtn.getStyleClass().add("btn-secondary");
            applyTactileButton(cancelBtn);
        }

        Optional<ButtonType> res = alert.showAndWait();
        return res.isPresent() && res.get() == btnConfirm;
    }

    /**
     * Hộp thoại thông báo thông tin chuẩn hóa Obsidian Dark (thay thế Alert.INFORMATION gốc)
     */
    public static void showInfoAlert(Window owner, String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        if (owner != null) alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        applyDialogTheme(alert);
        alert.showAndWait();
    }

    /**
     * Mini-Profile Popover hiển thị thẻ định danh người dùng (260x280px)
     * Kích hoạt khi click vào Avatar hoặc Tên người dùng trong cuộc hội thoại hoặc danh sách thành viên.
     * Hiển thị Avatar, Tên, Username, Trạng thái online, Huy hiệu thành viên, cùng 2 nút hành động nhanh:
     * - "💬 Nhắn tin trực tiếp" (Mục 11.a)
     * - "🚫 Chặn người dùng" (Mục 6.d)
     */
    public static StackPane wrapModalCard(Node card) {
        StackPane wrap = new StackPane(card);
        wrap.getStyleClass().add("modal-shadow-wrap");
        wrap.setAlignment(Pos.CENTER);
        return wrap;
    }

    public static void centerStageOnOwner(Stage dialog, Window owner) {
        if (dialog == null) return;
        if (owner != null && owner.isShowing() && owner.getWidth() > 0 && owner.getHeight() > 0) {
            double dw = dialog.getWidth();
            double dh = dialog.getHeight();
            if (dw > 0 && dh > 0) {
                dialog.setX(owner.getX() + (owner.getWidth() - dw) / 2.0);
                dialog.setY(owner.getY() + (owner.getHeight() - dh) / 2.0);
                return;
            }
        }
        dialog.centerOnScreen();
    }

    public static void showMiniProfilePopover(Node anchor, String fullName, String username, boolean online, String avatarColor, String initials) {
        showMiniProfilePopover(anchor, fullName, username, online, avatarColor, initials, null, null);
    }

    public static void showMiniProfilePopover(
            Node anchor,
            String fullName,
            String username,
            boolean online,
            String avatarColor,
            String initials,
            Runnable onDirectMessage,
            Runnable onBlockUser) {
        if (anchor == null || anchor.getScene() == null) return;

        Popup popup = new Popup();
        popup.setAutoHide(true);

        VBox card = new VBox(12);
        card.setPrefWidth(312);
        card.setPadding(new Insets(16));
        card.getStyleClass().add("lightbox-card");
        if (isDarkMode()) {
            card.getStyleClass().add("theme-dark");
        }

        // Header: Avatar lớn 48px + chấm online
        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);

        UserUiModel.AvatarTone tone = avatarTone(fullName);
        StackPane avtStack = new StackPane();
        avtStack.setPrefSize(48, 48);
        avtStack.setMinSize(48, 48);
        avtStack.setMaxSize(48, 48);
        Circle circle = new Circle(24, Color.web(tone.bgHex()));
        Label lblInit = new Label(initials != null ? initials : "?");
        lblInit.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        avtStack.getChildren().addAll(circle, lblInit);

        String onlineHex = isDarkMode() ? "#49B882" : "#2FA86E";
        String offlineHex = isDarkMode() ? "#7E8899" : "#8C96A6";
        Circle statusDot = new Circle(5, Color.web(online ? onlineHex : offlineHex));
        statusDot.setStyle("-fx-stroke: -bg-elevated; -fx-stroke-width: 2;");
        StackPane.setAlignment(statusDot, Pos.BOTTOM_RIGHT);
        avtStack.getChildren().add(statusDot);

        VBox nameBox = new VBox(2);
        Label lblName = new Label(fullName != null ? fullName : "Người dùng");
        lblName.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        String cleanUser = (username != null && !username.isBlank())
                ? (username.startsWith("@") ? username : "@" + username)
                : "";
        Label lblUser = new Label(cleanUser);
        lblUser.setStyle("-fx-font-size: 12px; -fx-text-fill: -text-muted;");
        lblUser.setVisible(!cleanUser.isEmpty());
        lblUser.setManaged(!cleanUser.isEmpty());
        Label lblStatus = new Label(online ? "● Đang hoạt động" : "○ Ngoại tuyến");
        lblStatus.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + (online ? "-status-online;" : "-text-muted;"));
        nameBox.getChildren().addAll(lblName, lblUser, lblStatus);

        topRow.getChildren().addAll(avtStack, nameBox);
        card.getChildren().add(topRow);

        if (onDirectMessage != null || onBlockUser != null) {
            Separator sep = new Separator();
            HBox actions = new HBox(8);
            actions.setAlignment(Pos.CENTER);

            if (onDirectMessage != null) {
                Button btnDm = new Button("Nhắn tin trực tiếp");
                btnDm.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(btnDm, Priority.ALWAYS);
                btnDm.getStyleClass().add("btn-primary");
                btnDm.setStyle("-fx-font-size: 12px; -fx-pref-height: 34px; -fx-padding: 6 10;");
                btnDm.setOnAction(e -> {
                    popup.hide();
                    onDirectMessage.run();
                });
                applyTactileButton(btnDm);
                actions.getChildren().add(btnDm);
            }

            if (onBlockUser != null) {
                Button btnBlock = new Button("Chặn người dùng");
                btnBlock.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(btnBlock, Priority.ALWAYS);
                btnBlock.getStyleClass().add("btn-danger-outline");
                btnBlock.setStyle("-fx-font-size: 12px; -fx-pref-height: 34px; -fx-padding: 6 10;");
                btnBlock.setOnAction(e -> {
                    popup.hide();
                    boolean ok = showDestructiveConfirmDialog(
                        anchor.getScene().getWindow(),
                        "Xác nhận chặn",
                        "Chặn người dùng " + fullName + "?",
                        "Bạn có chắc chắn muốn chặn " + fullName + (cleanUser.isEmpty() ? "" : " (" + cleanUser + ")") + " không? Người này sẽ không thể gửi tin nhắn cho bạn.",
                        "Chặn người dùng"
                    );
                    if (ok) {
                        onBlockUser.run();
                    }
                });
                applyTactileButton(btnBlock);
                actions.getChildren().add(btnBlock);
            }

            card.getChildren().addAll(sep, actions);
        }

        card.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                popup.hide();
                e.consume();
            }
        });

        // Đăng ký CSS
        java.net.URL cssUrl = JavaFXTheme.class.getResource("/user/theme.css");
        if (cssUrl != null) {
            card.getStylesheets().add(cssUrl.toExternalForm());
        }

        popup.getContent().add(card);

        // Vị trí hiển thị bên dưới hoặc cạnh anchor, clamp vào màn hình
        Bounds bounds = anchor.localToScreen(anchor.getBoundsInLocal());
        if (bounds != null) {
            card.applyCss();
            card.layout();
            double popW = 312.0;
            double popH = Math.max(120.0, card.prefHeight(popW));
            javafx.collections.ObservableList<javafx.stage.Screen> screens = javafx.stage.Screen.getScreensForRectangle(
                    bounds.getMinX(), bounds.getMinY(), Math.max(1, bounds.getWidth()), Math.max(1, bounds.getHeight()));
            javafx.geometry.Rectangle2D vb = (screens.isEmpty() ? javafx.stage.Screen.getPrimary() : screens.get(0)).getVisualBounds();
            double posX = Math.max(vb.getMinX() + 12, Math.min(bounds.getMinX() - 10, vb.getMaxX() - popW - 12));
            double posY = bounds.getMaxY() + 6;
            if (posY + popH > vb.getMaxY() - 12) {
                posY = Math.max(vb.getMinY() + 12, bounds.getMinY() - popH - 6);
            }
            popup.show(anchor.getScene().getWindow(), posX, posY);
            applyModalEntrance(card);
        }
    }

    private static final java.util.prefs.Preferences UI_PREFS =
            java.util.prefs.Preferences.userRoot().node("com.chatapp.user.ui");
    private static int currentThemeIndex = "dark".equals(UI_PREFS.get("theme.mode", "light")) ? 1 : 0;
    private static double currentFontSize = Math.round(UI_PREFS.getDouble("theme.fontSize", 14.0));

    public static int getCurrentThemeIndex() { return currentThemeIndex; }
    public static double getCurrentFontSize() { return currentFontSize; }
    public static boolean isDarkMode() { return currentThemeIndex == 1; }

    public static void applySavedTheme(Scene scene) {
        applyThemeToScene(scene, currentThemeIndex, currentFontSize);
    }

    public static void toggleDarkMode(Scene scene) {
        applyThemeToScene(scene, isDarkMode() ? 0 : 1, currentFontSize);
    }

    /**
     * Chuyển đổi và áp dụng Theme toàn diện cho ứng dụng ngay lập tức (Real-time Dynamic Theming)
     * - 0: Sương Mây (Sáng dịu — Mặc định)
     * - 1: Chạng Vạng (Tối dịu — .theme-dark)
     */
    public static void applyThemeToScene(Scene scene, int themeIndex, double fontSize) {
        currentThemeIndex = (themeIndex == 1) ? 1 : 0;
        if (fontSize > 0) {
            currentFontSize = Math.round(fontSize);
        }
        UI_PREFS.put("theme.mode", currentThemeIndex == 1 ? "dark" : "light");
        UI_PREFS.putDouble("theme.fontSize", currentFontSize);

        if (scene == null || scene.getRoot() == null) return;

        scene.getRoot().getStyleClass().removeAll("theme-dark", "theme-midnight", "theme-emerald");
        if (currentThemeIndex == 1) {
            scene.getRoot().getStyleClass().add("theme-dark");
        }
        String fontRule = currentFontSize > 0
                ? "-fx-font-size: " + String.format(java.util.Locale.US, "%.0f", currentFontSize) + "px;"
                : "";
        scene.getRoot().setStyle(fontRule);
        scene.getRoot().applyCss();
    }
}
