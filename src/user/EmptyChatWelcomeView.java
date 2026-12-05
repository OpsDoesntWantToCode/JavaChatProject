package user;

import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình Chào mừng & Giới thiệu Tính năng (Empty State Carousel — Chuẩn Zalo PC Ảnh 1, 2)
 * Hiển thị ở Cột 3 khi người dùng chưa chọn cuộc trò chuyện hoặc khi khởi động ứng dụng:
 * - Minh họa đồ họa vector phẳng trực quan (Mã hóa AES-GCM, Chat nhóm, Trợ lý AI)
 * - Tiêu đề chào mừng lớn và mô tả súc tích
 * - Phân trang dạng chấm (Dots Pagination Indicator)
 * - Nút mũi tên lướt slide (< và >) kèm hiệu ứng chuyển động mượt mà
 * - Nút kêu gọi hành động CTA "Bắt đầu trò chuyện ngay 💬"
 */
public class EmptyChatWelcomeView extends StackPane {

    public static class CarouselSlide {
        private final String title;
        private final String subtitle;
        private final String highlightText;
        private final Node illustration;

        public CarouselSlide(String title, String subtitle, String highlightText, Node illustration) {
            this.title = title;
            this.subtitle = subtitle;
            this.highlightText = highlightText;
            this.illustration = illustration;
        }

        public String getTitle() { return title; }
        public String getSubtitle() { return subtitle; }
        public String getHighlightText() { return highlightText; }
        public Node getIllustration() { return illustration; }
    }

    private final List<CarouselSlide> slides = new ArrayList<>();
    private int currentSlideIndex = 0;

    private final VBox slideContentBox = new VBox(14);
    private final Label lblTitle = new Label();
    private final Label lblSubtitle = new Label();
    private final Label lblHighlight = new Label();
    private final StackPane illustrationContainer = new StackPane();

    private final HBox dotsBox = new HBox(8);
    private final List<Rectangle> dotIndicators = new ArrayList<>();

    private final Button btnPrev = new Button();
    private final Button btnNext = new Button();
    private final Button btnStartAction = new Button("Bắt đầu trò chuyện ngay");

    private final Runnable onStartChat;

    public EmptyChatWelcomeView(Runnable onStartChat) {
        this.onStartChat = onStartChat;

        getStyleClass().add("empty-welcome-pane");
        setStyle("-fx-background-color: -bg-canvas;");

        initSlides();
        buildUI();
        displaySlide(0, true, false);
    }

    private void initSlides() {
        // Slide 1: Chào mừng nhẹ nhàng, tối giản (không đoạn kỹ thuật dài)
        slides.add(new CarouselSlide(
            "Chào mừng đến với Java Chat System!",
            "",
            "Nhắn tin nhanh, bảo mật và kết nối tức thì",
            createWelcomeBubbleIllustration()
        ));

        // Slide 2: Làm việc & Trò chuyện Nhóm hiệu quả
        slides.add(new CarouselSlide(
            "Kết nối & Trò chuyện Nhóm Hiệu quả",
            "Tạo nhóm chat đồ án, phân quyền Quản trị viên, trao đổi thông tin tức thời và bảo mật thông tin an toàn tuyệt đối.",
            "Giải quyết công việc nhóm nhanh hơn, tiện lợi hơn",
            createGroupIllustration()
        ));

        // Slide 3: Trợ lý AI Thông minh
        slides.add(new CarouselSlide(
            "Tăng tốc Công việc cùng Trợ lý AI",
            "Trợ lý AI sẵn sàng hỗ trợ tóm tắt nội dung cuộc họp, tra cứu cơ sở dữ liệu và đề xuất phản hồi thông minh với lệnh /ai.",
            "Tích hợp mô hình ngôn ngữ lớn (LLM API) trong từng hội thoại",
            createAiIllustration()
        ));
    }

    private void buildUI() {
        // Cấu hình khối nội dung slide
        slideContentBox.setAlignment(Pos.CENTER);
        slideContentBox.setMaxWidth(560);
        slideContentBox.setPadding(new Insets(24));

        lblTitle.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: -text-normal; -fx-text-alignment: center;");
        lblTitle.setWrapText(true);

        lblSubtitle.setStyle("-fx-font-size: 13.5px; -fx-text-fill: -text-muted; -fx-text-alignment: center; -fx-line-spacing: 3px;");
        lblSubtitle.setWrapText(true);
        lblSubtitle.setMaxWidth(500);

        lblHighlight.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: -accent-primary; -fx-text-alignment: center;");
        lblHighlight.setWrapText(true);

        illustrationContainer.setMinHeight(160);
        illustrationContainer.setPrefHeight(180);
        illustrationContainer.setMaxHeight(180);
        illustrationContainer.setAlignment(Pos.CENTER);

        // Dots Pagination
        dotsBox.setAlignment(Pos.CENTER);
        dotsBox.setPadding(new Insets(10, 0, 14, 0));
        for (int i = 0; i < slides.size(); i++) {
            final int targetIndex = i;
            Rectangle dot = new Rectangle(8, 8);
            dot.setArcWidth(8);
            dot.setArcHeight(8);
            dot.setStyle("-fx-fill: -border-strong; -fx-cursor: hand;");
            dot.setOnMouseClicked(e -> displaySlide(targetIndex, targetIndex > currentSlideIndex));
            dotIndicators.add(dot);
            dotsBox.getChildren().add(dot);
        }

        // Nút CTA Bắt đầu trò chuyện
        btnStartAction.getStyleClass().add("btn-primary");
        btnStartAction.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 16, JavaFXTheme.IconTone.ON_ACCENT));
        btnStartAction.setGraphicTextGap(8);
        btnStartAction.setStyle("-fx-font-size: 13.5px; -fx-padding: 10px 24px; -fx-background-radius: 20px;");
        btnStartAction.setOnAction(e -> {
            if (onStartChat != null) {
                onStartChat.run();
            }
        });
        JavaFXTheme.applyTactileButton(btnStartAction);

        slideContentBox.getChildren().addAll(
            illustrationContainer,
            lblTitle,
            lblSubtitle,
            dotsBox,
            lblHighlight,
            btnStartAction
        );

        // Các nút điều hướng < và > dùng SVG 1:1 + token semantic
        btnPrev.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHEVRON_LEFT, 16, JavaFXTheme.IconTone.DEFAULT));
        btnPrev.getStyleClass().add("btn-secondary");
        btnPrev.setStyle("-fx-background-radius: 20px; -fx-border-radius: 20px; -fx-pref-width: 40px; -fx-pref-height: 40px; -fx-padding: 0;");
        btnPrev.setOnAction(e -> navigatePrev());
        JavaFXTheme.applyIconButton(btnPrev);

        btnNext.setGraphic(JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_CHEVRON_RIGHT, 16, JavaFXTheme.IconTone.DEFAULT));
        btnNext.getStyleClass().add("btn-secondary");
        btnNext.setStyle("-fx-background-radius: 20px; -fx-border-radius: 20px; -fx-pref-width: 40px; -fx-pref-height: 40px; -fx-padding: 0;");
        btnNext.setOnAction(e -> navigateNext());
        JavaFXTheme.applyIconButton(btnNext);

        getChildren().addAll(slideContentBox, btnPrev, btnNext);
        StackPane.setAlignment(slideContentBox, Pos.CENTER);
        StackPane.setAlignment(btnPrev, Pos.CENTER_LEFT);
        StackPane.setMargin(btnPrev, new Insets(0, 0, 0, 32));
        StackPane.setAlignment(btnNext, Pos.CENTER_RIGHT);
        StackPane.setMargin(btnNext, new Insets(0, 32, 0, 0));
    }

    public void navigateNext() {
        int nextIndex = (currentSlideIndex + 1) % slides.size();
        displaySlide(nextIndex, true);
    }

    public void navigatePrev() {
        int prevIndex = (currentSlideIndex - 1 + slides.size()) % slides.size();
        displaySlide(prevIndex, false);
    }

    private void displaySlide(int index, boolean slideFromRight) {
        displaySlide(index, slideFromRight, true);
    }

    private void displaySlide(int index, boolean slideFromRight, boolean animate) {
        if (index < 0 || index >= slides.size()) return;
        this.currentSlideIndex = index;

        CarouselSlide slide = slides.get(index);

        // Cập nhật text & hình ảnh
        lblTitle.setText(slide.getTitle());
        boolean hasSubtitle = slide.getSubtitle() != null && !slide.getSubtitle().isBlank();
        lblSubtitle.setText(hasSubtitle ? slide.getSubtitle() : "");
        lblSubtitle.setVisible(hasSubtitle);
        lblSubtitle.setManaged(hasSubtitle);
        lblHighlight.setText(slide.getHighlightText());
        illustrationContainer.getChildren().setAll(slide.getIllustration());

        // Cập nhật trạng thái thanh Dots
        for (int i = 0; i < dotIndicators.size(); i++) {
            Rectangle dot = dotIndicators.get(i);
            if (i == index) {
                dot.setWidth(22);
                dot.setStyle("-fx-fill: -accent-primary; -fx-cursor: hand;");
            } else {
                dot.setWidth(8);
                dot.setStyle("-fx-fill: -border-strong; -fx-cursor: hand;");
            }
        }

        if (animate) {
            slideContentBox.setOpacity(0.0);
            slideContentBox.setTranslateX(slideFromRight ? 18 : -18);

            TranslateTransition tt = new TranslateTransition(Duration.millis(200), slideContentBox);
            tt.setToX(0);
            tt.setInterpolator(JavaFXTheme.FLUENT_DECELERATE);

            FadeTransition ft = new FadeTransition(Duration.millis(200), slideContentBox);
            ft.setToValue(1.0);
            ft.setInterpolator(JavaFXTheme.FLUENT_DECELERATE);

            new ParallelTransition(tt, ft).play();
        } else {
            slideContentBox.setOpacity(1.0);
            slideContentBox.setTranslateX(0);
        }
    }

    // =========================================================================
    // HỌA TIẾT MINH HỌA VECTOR PHẲNG NHẸ NHÀNG (FLAT VECTOR ART)
    // =========================================================================
    private Node createWelcomeBubbleIllustration() {
        StackPane box = new StackPane();
        box.setPrefSize(148, 148);

        Circle outer = new Circle(60);
        outer.setStyle("-fx-fill: -accent-soft; -fx-stroke: -border-subtle; -fx-stroke-width: 1.5;");

        Circle inner = new Circle(44);
        inner.setStyle("-fx-fill: -bg-card; -fx-stroke: -border-subtle; -fx-stroke-width: 1;");

        // Bong bóng chat phía sau (màu dịu nhẹ lệch góc trên phải)
        Rectangle backBubble = new Rectangle(48, 34);
        backBubble.setArcWidth(14);
        backBubble.setArcHeight(14);
        backBubble.setStyle("-fx-fill: -accent-soft; -fx-stroke: -accent-primary; -fx-stroke-width: 1.4;");
        backBubble.setTranslateX(14);
        backBubble.setTranslateY(-10);

        // Bong bóng chat chính phía trước với 3 chấm trò chuyện thân thiện
        Rectangle frontBubble = new Rectangle(54, 38);
        frontBubble.setArcWidth(16);
        frontBubble.setArcHeight(16);
        frontBubble.setStyle("-fx-fill: -accent-primary;");

        Circle tail = new Circle(5);
        tail.setStyle("-fx-fill: -accent-primary;");
        tail.setTranslateX(-21);
        tail.setTranslateY(15);

        HBox dots = new HBox(5);
        dots.setAlignment(Pos.CENTER);
        for (int i = 0; i < 3; i++) {
            Circle dot = new Circle(3.2, Color.web("#F9FAFC"));
            dot.setOpacity(0.94);
            dots.getChildren().add(dot);
        }

        StackPane frontGroup = new StackPane(tail, frontBubble, dots);
        frontGroup.setTranslateX(-8);
        frontGroup.setTranslateY(6);

        box.getChildren().addAll(outer, inner, backBubble, frontGroup);
        return box;
    }

    private Node createGroupIllustration() {
        HBox box = new HBox(-12);
        box.setAlignment(Pos.CENTER);

        box.getChildren().addAll(
            createAvatarCircle("TM", 26),
            createAvatarCircle("CH", 32),
            createAvatarCircle("LA", 26)
        );
        return box;
    }

    private StackPane createAvatarCircle(String initials, double radius) {
        StackPane sp = new StackPane();
        UserUiModel.AvatarTone tone = UserUiModel.avatarTone(initials);
        Circle c = new Circle(radius, Color.web(tone.bgHex()));
        c.setStyle("-fx-stroke: -bg-canvas; -fx-stroke-width: 2.5;");

        Label lbl = new Label(initials);
        lbl.setStyle("-fx-font-size: " + (radius * 0.72) + "px; -fx-font-weight: bold; -fx-text-fill: " + tone.fgHex() + ";");
        sp.getChildren().addAll(c, lbl);
        return sp;
    }

    private Node createAiIllustration() {
        StackPane box = new StackPane();
        Circle outer = new Circle(56);
        outer.setStyle("-fx-fill: -accent-soft; -fx-stroke: -border-subtle; -fx-stroke-width: 1.5;");

        Circle inner = new Circle(40);
        inner.setStyle("-fx-fill: -bg-card; -fx-stroke: -border-subtle; -fx-stroke-width: 1;");

        StackPane sparkleIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SPARKLES, 30, JavaFXTheme.IconTone.ACCENT);
        StackPane chatBadge = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_MESSAGE, 16, JavaFXTheme.IconTone.DEFAULT);
        StackPane.setAlignment(chatBadge, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(chatBadge, new Insets(0, 14, 14, 0));

        box.getChildren().addAll(outer, inner, sparkleIcon, chatBadge);
        return box;
    }
}
