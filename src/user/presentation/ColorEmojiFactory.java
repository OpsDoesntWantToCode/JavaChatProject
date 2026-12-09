package user.presentation;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/**
 * Bộ vẽ Emoji đa sắc thuần JavaFX 21 (Canvas 2D) giúp khắc phục hạn chế render đơn sắc
 * của font Segoe UI Emoji trên Prism Windows, giữ nguyên chuỗi Unicode chuẩn khi gửi qua Socket.
 */
public final class ColorEmojiFactory {

    private static final Set<String> SUPPORTED = Set.of(
            "😊", "😄", "😂", "😍", "😘", "🤔", "😎", "🎉", "😅", "😭", "😴", "😮",
            "👍", "💙", "🙌", "🤝", "👏", "🙏", "✌", "👌", "👀", "💪",
            "☕", "🍵", "🎂", "🌸", "✨", "🔥", "❤", "🌟", "🌈",
            "💻", "📚", "📌", "✅", "💡", "🚀", "📝", "🎵", "⏰", "🎯"
    );

    public record Token(String text, boolean emoji) {}

    private ColorEmojiFactory() {}

    public static String normalize(String raw) {
        if (raw == null) return "";
        return raw.replace("\uFE0F", "");
    }

    public static boolean supports(String raw) {
        return SUPPORTED.contains(normalize(raw));
    }

    /**
     * Tách một chuỗi thành các đoạn chữ thường và các token emoji đa sắc được hỗ trợ.
     */
    public static List<Token> tokenize(String input) {
        List<Token> out = new ArrayList<>();
        if (input == null || input.isEmpty()) return out;
        StringBuilder buf = new StringBuilder();
        int i = 0;
        int n = input.length();
        while (i < n) {
            int cp = input.codePointAt(i);
            int charCount = Character.charCount(cp);
            int end = i + charCount;
            if (end < n && input.charAt(end) == '\uFE0F') {
                end++;
            }
            String candidate = input.substring(i, end);
            if (supports(candidate)) {
                if (!buf.isEmpty()) {
                    out.add(new Token(buf.toString(), false));
                    buf.setLength(0);
                }
                out.add(new Token(candidate, true));
            } else {
                buf.append(candidate);
            }
            i = end;
        }
        if (!buf.isEmpty()) {
            out.add(new Token(buf.toString(), false));
        }
        return out;
    }

    public static Node create(String rawEmoji, double sizePx) {
        String key = normalize(rawEmoji);
        Canvas canvas = new Canvas(sizePx, sizePx);
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.save();
        g.scale(sizePx / 32.0, sizePx / 32.0);
        g.setLineCap(StrokeLineCap.ROUND);
        g.setLineJoin(StrokeLineJoin.ROUND);

        switch (key) {
            case "😊" -> drawSmileFace(g, "blush");
            case "😄" -> drawSmileFace(g, "grin");
            case "😂" -> drawSmileFace(g, "joy");
            case "😍" -> drawSmileFace(g, "heartEyes");
            case "😘" -> drawSmileFace(g, "kiss");
            case "🤔" -> drawSmileFace(g, "think");
            case "😎" -> drawSmileFace(g, "cool");
            case "😅" -> drawSmileFace(g, "sweat");
            case "😭" -> drawSmileFace(g, "cry");
            case "😴" -> drawSmileFace(g, "sleep");
            case "😮" -> drawSmileFace(g, "wow");
            case "❤" -> drawHeart(g, Color.web("#FA5252"), Color.web("#C92A2A"));
            case "💙" -> drawHeart(g, Color.web("#4DABF7"), Color.web("#1C7ED6"));
            case "👍" -> drawThumbsUp(g);
            case "🙌" -> drawRaisedHands(g);
            case "🤝" -> drawHandshake(g);
            case "👏" -> drawClap(g);
            case "🙏" -> drawPray(g);
            case "✌" -> drawPeace(g);
            case "👌" -> drawOkHand(g);
            case "👀" -> drawEyes(g);
            case "💪" -> drawMuscle(g);
            case "☕" -> drawCoffee(g, false);
            case "🍵" -> drawCoffee(g, true);
            case "🎂" -> drawCake(g);
            case "🌸" -> drawSakura(g);
            case "✨" -> drawSparkles(g);
            case "🔥" -> drawFire(g);
            case "🎉" -> drawParty(g);
            case "🌟" -> drawStar(g);
            case "🌈" -> drawRainbow(g);
            case "💻" -> drawLaptop(g);
            case "📚" -> drawBooks(g);
            case "📌" -> drawPin(g);
            case "✅" -> drawCheckBadge(g);
            case "💡" -> drawBulb(g);
            case "🚀" -> drawRocket(g);
            case "📝" -> drawMemo(g);
            case "🎵" -> drawMusic(g);
            case "⏰" -> drawAlarm(g);
            case "🎯" -> drawTarget(g);
            default -> drawSmileFace(g, "blush");
        }
        g.restore();

        StackPane box = new StackPane(canvas);
        box.setPrefSize(sizePx, sizePx);
        box.setMinSize(sizePx, sizePx);
        box.setMaxSize(sizePx, sizePx);
        return box;
    }

    private static void drawFaceBase(GraphicsContext g) {
        RadialGradient grad = new RadialGradient(
                0, 0, 12, 10, 18, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#FFE066")),
                new Stop(0.7, Color.web("#FFD43B")),
                new Stop(1.0, Color.web("#F59F00")));
        g.setFill(grad);
        g.fillOval(2.5, 2.5, 27, 27);
        g.setStroke(Color.web("#E67700", 0.55));
        g.setLineWidth(1.1);
        g.strokeOval(2.5, 2.5, 27, 27);
    }

    private static void drawSmileFace(GraphicsContext g, String mood) {
        drawFaceBase(g);
        Color ink = Color.web("#3E2723");
        g.setStroke(ink);
        g.setFill(ink);

        switch (mood) {
            case "blush" -> {
                g.setFill(Color.web("#FF8787", 0.55));
                g.fillOval(5.5, 16.5, 5.2, 3.6);
                g.fillOval(21.3, 16.5, 5.2, 3.6);
                g.setLineWidth(2.0);
                g.strokeArc(9.0, 11.2, 4.5, 4.0, 15, 150, ArcType.OPEN);
                g.strokeArc(18.5, 11.2, 4.5, 4.0, 15, 150, ArcType.OPEN);
                g.strokeArc(10.0, 16.0, 12.0, 8.0, 200, 140, ArcType.OPEN);
            }
            case "grin" -> {
                g.setLineWidth(2.0);
                g.strokeArc(8.8, 10.5, 4.8, 4.2, 15, 150, ArcType.OPEN);
                g.strokeArc(18.4, 10.5, 4.8, 4.2, 15, 150, ArcType.OPEN);
                g.setFill(Color.web("#5C2D22"));
                g.fillArc(9.0, 14.5, 14.0, 11.0, 180, 180, ArcType.CHORD);
                g.setFill(Color.WHITE);
                g.fillRect(10.8, 19.6, 10.4, 2.3);
            }
            case "joy" -> {
                g.setLineWidth(2.0);
                g.strokeArc(8.6, 10.5, 4.8, 4.2, 15, 150, ArcType.OPEN);
                g.strokeArc(18.6, 10.5, 4.8, 4.2, 15, 150, ArcType.OPEN);
                g.setFill(Color.web("#339AF0"));
                g.fillOval(3.2, 14.8, 4.6, 5.8);
                g.fillOval(24.2, 14.8, 4.6, 5.8);
                g.setFill(Color.web("#5C2D22"));
                g.fillArc(9.2, 15.0, 13.6, 10.6, 180, 180, ArcType.CHORD);
                g.setFill(Color.WHITE);
                g.fillRect(11.0, 20.0, 10.0, 2.1);
            }
            case "heartEyes" -> {
                drawTinyHeart(g, 11.2, 12.2, 5.0, Color.web("#FA5252"));
                drawTinyHeart(g, 20.8, 12.2, 5.0, Color.web("#FA5252"));
                g.setFill(Color.web("#5C2D22"));
                g.fillArc(9.5, 16.0, 13.0, 9.5, 180, 180, ArcType.CHORD);
                g.setFill(Color.web("#FF8787"));
                g.fillArc(12.2, 20.5, 7.6, 4.5, 180, 180, ArcType.CHORD);
            }
            case "kiss" -> {
                g.fillOval(9.6, 11.5, 3.0, 3.4);
                g.setLineWidth(2.0);
                g.strokeArc(18.5, 11.4, 4.6, 3.8, 15, 150, ArcType.OPEN);
                g.strokeArc(14.5, 17.5, 3.6, 3.0, -70, 160, ArcType.OPEN);
                g.strokeArc(14.5, 20.0, 3.6, 3.0, -90, 170, ArcType.OPEN);
                drawTinyHeart(g, 24.5, 21.8, 5.4, Color.web("#FA5252"));
            }
            case "think" -> {
                g.fillOval(9.5, 11.5, 2.8, 3.2);
                g.fillOval(19.6, 10.8, 2.8, 3.2);
                g.setLineWidth(1.6);
                g.strokeLine(8.2, 8.8, 13.0, 9.4);
                g.strokeArc(18.2, 7.4, 5.4, 3.0, 15, 150, ArcType.OPEN);
                g.strokeLine(12.2, 19.6, 19.2, 18.8);
                g.setFill(Color.web("#F08C00"));
                g.fillRoundRect(9.0, 22.8, 11.0, 5.0, 4, 4);
                g.fillRoundRect(8.4, 19.5, 3.4, 7.2, 3, 3);
            }
            case "cool" -> {
                g.setFill(Color.web("#212529"));
                g.fillRoundRect(6.0, 10.2, 9.2, 6.2, 3, 3);
                g.fillRoundRect(16.8, 10.2, 9.2, 6.2, 3, 3);
                g.fillRect(14.6, 11.6, 2.8, 2.0);
                g.setStroke(Color.web("#74C0FC", 0.55));
                g.setLineWidth(1.3);
                g.strokeLine(7.8, 12.2, 10.5, 14.5);
                g.strokeLine(18.6, 12.2, 21.3, 14.5);
                g.setStroke(ink);
                g.setLineWidth(2.0);
                g.strokeArc(10.5, 16.5, 11.0, 7.0, 205, 130, ArcType.OPEN);
            }
            case "sweat" -> {
                g.setLineWidth(2.0);
                g.strokeArc(8.8, 11.0, 4.5, 4.0, 15, 150, ArcType.OPEN);
                g.strokeArc(18.6, 11.0, 4.5, 4.0, 15, 150, ArcType.OPEN);
                g.setFill(Color.web("#5C2D22"));
                g.fillArc(9.6, 15.6, 12.8, 9.5, 180, 180, ArcType.CHORD);
                g.setFill(Color.WHITE);
                g.fillRect(11.4, 20.1, 9.2, 2.0);
                g.setFill(Color.web("#339AF0"));
                g.fillOval(23.0, 6.0, 4.6, 6.6);
            }
            case "cry" -> {
                g.setFill(Color.web("#4DABF7", 0.85));
                g.fillRect(8.4, 14.0, 4.0, 12.0);
                g.fillRect(19.6, 14.0, 4.0, 12.0);
                g.setLineWidth(2.0);
                g.strokeArc(8.4, 11.2, 4.6, 3.6, 195, 150, ArcType.OPEN);
                g.strokeArc(19.0, 11.2, 4.6, 3.6, 195, 150, ArcType.OPEN);
                g.setFill(Color.web("#5C2D22"));
                g.fillOval(12.2, 18.2, 7.6, 6.8);
            }
            case "sleep" -> {
                g.setLineWidth(2.0);
                g.strokeArc(8.6, 12.2, 4.6, 3.6, 195, 150, ArcType.OPEN);
                g.strokeArc(18.8, 12.2, 4.6, 3.6, 195, 150, ArcType.OPEN);
                g.setFill(Color.web("#5C2D22"));
                g.fillOval(13.8, 19.5, 4.4, 4.2);
                g.setFill(Color.web("#339AF0"));
                g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 9.5));
                g.fillText("z", 21.5, 11.0);
                g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 7.2));
                g.fillText("z", 26.2, 7.4);
            }
            case "wow" -> {
                g.fillOval(9.6, 11.0, 3.0, 3.6);
                g.fillOval(19.4, 11.0, 3.0, 3.6);
                g.setFill(Color.web("#5C2D22"));
                g.fillOval(12.4, 17.5, 7.2, 8.2);
            }
        }
    }

    private static void drawTinyHeart(GraphicsContext g, double cx, double cy, double s, Color color) {
        g.setFill(color);
        g.fillOval(cx - s * 0.55, cy - s * 0.45, s * 0.62, s * 0.62);
        g.fillOval(cx - s * 0.05, cy - s * 0.45, s * 0.62, s * 0.62);
        g.fillPolygon(
                new double[]{cx - s * 0.52, cx + s * 0.54, cx},
                new double[]{cy - s * 0.04, cy - s * 0.04, cy + s * 0.62},
                3);
    }

    private static void drawHeart(GraphicsContext g, Color top, Color bottom) {
        LinearGradient grad = new LinearGradient(0, 4, 0, 28, false, CycleMethod.NO_CYCLE,
                new Stop(0, top), new Stop(1, bottom));
        g.setFill(grad);
        g.fillOval(3.2, 5.2, 13.6, 13.6);
        g.fillOval(15.2, 5.2, 13.6, 13.6);
        g.fillPolygon(new double[]{4.2, 27.8, 16.0}, new double[]{14.5, 14.5, 28.5}, 3);
        g.setFill(Color.web("#FFFFFF", 0.35));
        g.fillOval(7.4, 8.2, 4.0, 2.8);
    }

    private static void drawThumbsUp(GraphicsContext g) {
        g.setFill(Color.web("#339AF0"));
        g.fillRoundRect(3.0, 14.0, 6.4, 13.5, 3, 3);
        g.setFill(Color.web("#FFD43B"));
        g.fillRoundRect(10.0, 13.0, 16.5, 14.0, 5, 5);
        g.fillRoundRect(13.0, 4.0, 5.5, 11.5, 4, 4);
        g.setStroke(Color.web("#E67700", 0.65));
        g.setLineWidth(1.2);
        g.strokeLine(19.5, 17.5, 25.5, 17.5);
        g.strokeLine(19.5, 21.2, 25.0, 21.2);
    }

    private static void drawRaisedHands(GraphicsContext g) {
        g.setFill(Color.web("#FFD43B"));
        g.fillRoundRect(4.0, 11.0, 9.0, 16.5, 5, 5);
        g.fillRoundRect(19.0, 11.0, 9.0, 16.5, 5, 5);
        g.setStroke(Color.web("#FA5252"));
        g.setLineWidth(1.8);
        g.strokeLine(16.0, 3.0, 16.0, 7.5);
        g.strokeLine(10.5, 5.0, 12.5, 8.5);
        g.strokeLine(21.5, 5.0, 19.5, 8.5);
    }

    private static void drawHandshake(GraphicsContext g) {
        g.setFill(Color.web("#FCC419"));
        g.fillRoundRect(3.5, 11.5, 15.0, 10.0, 5, 5);
        g.setFill(Color.web("#F08C00"));
        g.fillRoundRect(13.5, 12.5, 15.0, 10.0, 5, 5);
        g.setStroke(Color.web("#FFF3BF"));
        g.setLineWidth(1.4);
        g.strokeLine(12.5, 16.0, 19.5, 16.0);
        g.strokeLine(13.5, 19.2, 18.8, 19.2);
    }

    private static void drawClap(GraphicsContext g) {
        g.setFill(Color.web("#F59F00"));
        g.fillRoundRect(6.0, 11.5, 11.5, 15.5, 5, 5);
        g.setFill(Color.web("#FFD43B"));
        g.fillRoundRect(12.5, 10.0, 12.0, 16.5, 5, 5);
        g.setStroke(Color.web("#339AF0"));
        g.setLineWidth(1.8);
        g.strokeLine(10.0, 4.0, 12.0, 8.0);
        g.strokeLine(17.5, 3.2, 17.5, 7.5);
        g.strokeLine(25.0, 5.5, 22.0, 8.8);
    }

    private static void drawPray(GraphicsContext g) {
        g.setFill(Color.web("#339AF0"));
        g.fillRoundRect(3.0, 22.0, 8.0, 6.5, 3, 3);
        g.fillRoundRect(21.0, 22.0, 8.0, 6.5, 3, 3);
        g.setFill(Color.web("#FFD43B"));
        g.fillPolygon(new double[]{16.0, 9.0, 15.5}, new double[]{5.0, 24.5, 24.5}, 3);
        g.setFill(Color.web("#FCC419"));
        g.fillPolygon(new double[]{16.0, 23.0, 16.5}, new double[]{5.0, 24.5, 24.5}, 3);
    }

    private static void drawPeace(GraphicsContext g) {
        g.setFill(Color.web("#FFD43B"));
        g.fillRoundRect(9.5, 4.0, 4.6, 14.0, 3, 3);
        g.fillRoundRect(16.8, 4.0, 4.6, 14.0, 3, 3);
        g.fillRoundRect(8.5, 14.5, 15.0, 13.0, 6, 6);
        g.setStroke(Color.web("#E67700", 0.6));
        g.setLineWidth(1.3);
        g.strokeOval(12.5, 17.0, 8.0, 6.0);
    }

    private static void drawOkHand(GraphicsContext g) {
        g.setFill(Color.web("#FFD43B"));
        g.fillRoundRect(14.5, 4.0, 4.0, 13.0, 3, 3);
        g.fillRoundRect(19.2, 6.0, 4.0, 12.5, 3, 3);
        g.fillRoundRect(7.5, 14.0, 16.5, 13.5, 6, 6);
        g.setStroke(Color.web("#E67700"));
        g.setLineWidth(2.2);
        g.strokeOval(8.8, 15.8, 7.6, 7.6);
    }

    private static void drawEyes(GraphicsContext g) {
        g.setFill(Color.WHITE);
        g.setStroke(Color.web("#ADB5BD"));
        g.setLineWidth(1.2);
        g.fillOval(3.0, 7.0, 12.2, 18.0);
        g.strokeOval(3.0, 7.0, 12.2, 18.0);
        g.fillOval(16.8, 7.0, 12.2, 18.0);
        g.strokeOval(16.8, 7.0, 12.2, 18.0);
        g.setFill(Color.web("#192230"));
        g.fillOval(5.0, 12.2, 5.6, 7.4);
        g.fillOval(18.8, 12.2, 5.6, 7.4);
        g.setFill(Color.WHITE);
        g.fillOval(6.4, 13.6, 2.0, 2.0);
        g.fillOval(20.2, 13.6, 2.0, 2.0);
    }

    private static void drawMuscle(GraphicsContext g) {
        g.setFill(Color.web("#FCC419"));
        g.fillOval(10.5, 12.0, 15.5, 13.5);
        g.fillRoundRect(5.5, 17.5, 14.0, 9.0, 5, 5);
        g.fillRoundRect(6.5, 8.0, 6.5, 12.5, 4, 4);
        g.setFill(Color.web("#F08C00"));
        g.fillOval(6.0, 6.5, 7.5, 6.2);
    }

    private static void drawCoffee(GraphicsContext g, boolean matcha) {
        g.setStroke(Color.web("#ADB5BD"));
        g.setLineWidth(1.6);
        g.strokeArc(11.0, 3.2, 3.0, 6.0, 100, 160, ArcType.OPEN);
        g.strokeArc(17.5, 3.2, 3.0, 6.0, 100, 160, ArcType.OPEN);
        g.setFill(Color.web("#F1F3F5"));
        g.setStroke(Color.web("#CED4DA"));
        g.setLineWidth(1.3);
        g.fillRoundRect(5.5, 10.5, 18.5, 15.5, 6, 6);
        g.strokeRoundRect(5.5, 10.5, 18.5, 15.5, 6, 6);
        g.setStroke(Color.web("#DEE2E6"));
        g.setLineWidth(2.4);
        g.strokeArc(21.5, 13.2, 6.8, 9.2, -90, 180, ArcType.OPEN);
        g.setFill(matcha ? Color.web("#51CF66") : Color.web("#8D5524"));
        g.fillOval(7.2, 11.4, 15.0, 4.6);
        g.setFill(Color.web("#DEE2E6"));
        g.fillOval(4.5, 25.0, 21.0, 3.8);
    }

    private static void drawCake(GraphicsContext g) {
        g.setFill(Color.web("#F783AC"));
        g.fillRoundRect(4.5, 15.0, 23.0, 13.0, 4, 4);
        g.setFill(Color.web("#FFF0F6"));
        g.fillRoundRect(4.5, 13.5, 23.0, 5.5, 4, 4);
        g.setFill(Color.web("#4DABF7"));
        g.fillRect(14.6, 7.5, 2.8, 6.5);
        g.setFill(Color.web("#FF922B"));
        g.fillOval(13.8, 3.0, 4.4, 5.2);
    }

    private static void drawSakura(GraphicsContext g) {
        g.setFill(Color.web("#FAA2C1"));
        double cx = 16.0, cy = 16.0;
        for (int i = 0; i < 5; i++) {
            double ang = Math.toRadians(i * 72 - 90);
            double px = cx + Math.cos(ang) * 7.2;
            double py = cy + Math.sin(ang) * 7.2;
            g.fillOval(px - 5.4, py - 5.4, 10.8, 10.8);
        }
        g.setFill(Color.web("#E64980"));
        g.fillOval(12.2, 12.2, 7.6, 7.6);
        g.setFill(Color.web("#FFE066"));
        g.fillOval(14.0, 14.0, 4.0, 4.0);
    }

    private static void drawSparkles(GraphicsContext g) {
        drawFourPointStar(g, 13.0, 17.5, 10.0, Color.web("#FFD43B"), Color.web("#F59F00"));
        drawFourPointStar(g, 23.5, 9.0, 6.2, Color.web("#FFE066"), Color.web("#FAB005"));
        drawFourPointStar(g, 24.5, 22.5, 4.2, Color.web("#FFF3BF"), Color.web("#FCC419"));
    }

    private static void drawFourPointStar(GraphicsContext g, double cx, double cy, double r, Color fill, Color stroke) {
        double inner = r * 0.30;
        double[] xs = {cx, cx + inner, cx + r, cx + inner, cx, cx - inner, cx - r, cx - inner};
        double[] ys = {cy - r, cy - inner, cy, cy + inner, cy + r, cy + inner, cy, cy - inner};
        g.setFill(fill);
        g.fillPolygon(xs, ys, 8);
        g.setStroke(stroke);
        g.setLineWidth(0.9);
        g.strokePolygon(xs, ys, 8);
    }

    private static void drawFire(GraphicsContext g) {
        g.setFill(Color.web("#FA5252"));
        g.fillOval(6.5, 11.0, 19.0, 18.0);
        g.fillPolygon(new double[]{8.0, 16.5, 24.5}, new double[]{17.0, 3.0, 17.0}, 3);
        g.setFill(Color.web("#FF922B"));
        g.fillOval(9.2, 14.5, 13.6, 13.5);
        g.fillPolygon(new double[]{10.5, 16.2, 21.8}, new double[]{19.5, 8.5, 19.5}, 3);
        g.setFill(Color.web("#FFE066"));
        g.fillOval(12.2, 19.2, 7.6, 8.0);
    }

    private static void drawParty(GraphicsContext g) {
        g.setFill(Color.web("#FCC419"));
        g.fillPolygon(new double[]{4.5, 20.5, 12.5}, new double[]{27.5, 19.5, 11.5}, 3);
        g.setStroke(Color.web("#FA5252"));
        g.setLineWidth(2.0);
        g.strokeLine(19.0, 12.0, 26.5, 5.5);
        g.setFill(Color.web("#339AF0"));
        g.fillOval(16.0, 4.5, 4.2, 4.2);
        g.setFill(Color.web("#40C057"));
        g.fillOval(23.5, 13.0, 4.2, 4.2);
        g.setFill(Color.web("#E64980"));
        g.fillOval(24.5, 21.5, 3.8, 3.8);
    }

    private static void drawStar(GraphicsContext g) {
        double[] xs = new double[10];
        double[] ys = new double[10];
        for (int i = 0; i < 10; i++) {
            double r = (i % 2 == 0) ? 13.0 : 5.6;
            double a = Math.toRadians(i * 36 - 90);
            xs[i] = 16.0 + Math.cos(a) * r;
            ys[i] = 16.5 + Math.sin(a) * r;
        }
        g.setFill(Color.web("#FFD43B"));
        g.fillPolygon(xs, ys, 10);
        g.setStroke(Color.web("#F08C00"));
        g.setLineWidth(1.2);
        g.strokePolygon(xs, ys, 10);
    }

    private static void drawRainbow(GraphicsContext g) {
        Color[] bands = {Color.web("#FA5252"), Color.web("#FF922B"), Color.web("#FFD43B"), Color.web("#40C057"), Color.web("#339AF0")};
        g.setLineWidth(2.6);
        for (int i = 0; i < bands.length; i++) {
            double inset = 3.5 + i * 2.4;
            g.setStroke(bands[i]);
            g.strokeArc(inset, 8.0 + i * 2.4, 32.0 - inset * 2, 28.0 - i * 4.8, 0, 180, ArcType.OPEN);
        }
    }

    private static void drawLaptop(GraphicsContext g) {
        g.setFill(Color.web("#495057"));
        g.fillRoundRect(5.0, 6.5, 22.0, 15.5, 3, 3);
        g.setFill(Color.web("#4DABF7"));
        g.fillRoundRect(7.0, 8.5, 18.0, 11.5, 2, 2);
        g.setFill(Color.web("#ADB5BD"));
        g.fillRoundRect(2.5, 22.2, 27.0, 3.8, 2, 2);
    }

    private static void drawBooks(GraphicsContext g) {
        g.setFill(Color.web("#FA5252"));
        g.fillRoundRect(5.5, 6.0, 21.0, 6.8, 2.5, 2.5);
        g.setFill(Color.web("#40C057"));
        g.fillRoundRect(4.5, 13.0, 22.0, 6.8, 2.5, 2.5);
        g.setFill(Color.web("#339AF0"));
        g.fillRoundRect(6.0, 20.0, 20.5, 6.8, 2.5, 2.5);
        g.setFill(Color.WHITE);
        g.fillRect(8.5, 8.2, 13.0, 2.0);
        g.fillRect(7.8, 15.2, 14.0, 2.0);
        g.fillRect(9.2, 22.2, 12.5, 2.0);
    }

    private static void drawPin(GraphicsContext g) {
        g.setStroke(Color.web("#868E96"));
        g.setLineWidth(2.2);
        g.strokeLine(16.0, 17.5, 16.0, 28.5);
        g.setFill(Color.web("#FA5252"));
        g.fillOval(8.5, 4.0, 15.0, 14.0);
        g.setFill(Color.web("#FF8787", 0.55));
        g.fillOval(11.2, 6.4, 4.5, 4.0);
    }

    private static void drawCheckBadge(GraphicsContext g) {
        g.setFill(Color.web("#2F9E44"));
        g.fillRoundRect(3.5, 3.5, 25.0, 25.0, 7, 7);
        g.setStroke(Color.WHITE);
        g.setLineWidth(3.0);
        g.strokePolyline(new double[]{9.5, 14.2, 22.8}, new double[]{16.5, 21.2, 11.2}, 3);
    }

    private static void drawBulb(GraphicsContext g) {
        g.setFill(Color.web("#FFD43B"));
        g.fillOval(7.5, 4.0, 17.0, 16.5);
        g.fillRoundRect(11.5, 17.5, 9.0, 5.2, 3, 3);
        g.setFill(Color.web("#868E96"));
        g.fillRoundRect(11.8, 22.8, 8.4, 4.8, 2, 2);
        g.setFill(Color.web("#FFF9DB"));
        g.fillOval(11.2, 7.2, 5.0, 5.5);
    }

    private static void drawRocket(GraphicsContext g) {
        g.setFill(Color.web("#FF922B"));
        g.fillPolygon(new double[]{6.0, 12.0, 11.0}, new double[]{26.0, 24.0, 19.5}, 3);
        g.setFill(Color.web("#E9ECEF"));
        g.fillOval(9.0, 6.0, 16.0, 17.0);
        g.setFill(Color.web("#FA5252"));
        g.fillPolygon(new double[]{17.5, 26.5, 24.5}, new double[]{6.0, 5.5, 14.5}, 3);
        g.setFill(Color.web("#339AF0"));
        g.fillOval(14.5, 11.5, 5.5, 5.5);
    }

    private static void drawMemo(GraphicsContext g) {
        g.setFill(Color.web("#FFF9DB"));
        g.setStroke(Color.web("#CED4DA"));
        g.setLineWidth(1.2);
        g.fillRoundRect(5.5, 4.0, 19.0, 24.0, 3, 3);
        g.strokeRoundRect(5.5, 4.0, 19.0, 24.0, 3, 3);
        g.setStroke(Color.web("#ADB5BD"));
        g.strokeLine(9.0, 10.5, 20.5, 10.5);
        g.strokeLine(9.0, 15.5, 20.5, 15.5);
        g.strokeLine(9.0, 20.5, 16.5, 20.5);
        g.setStroke(Color.web("#FCC419"));
        g.setLineWidth(3.0);
        g.strokeLine(19.0, 23.0, 27.0, 14.5);
    }

    private static void drawMusic(GraphicsContext g) {
        g.setFill(Color.web("#845EF7"));
        g.setStroke(Color.web("#845EF7"));
        g.setLineWidth(2.6);
        g.strokeLine(12.5, 22.0, 12.5, 8.0);
        g.strokeLine(24.0, 19.5, 24.0, 5.5);
        g.strokeLine(12.5, 8.0, 24.0, 5.5);
        g.fillOval(6.5, 19.5, 7.2, 5.6);
        g.fillOval(18.0, 17.0, 7.2, 5.6);
    }

    private static void drawAlarm(GraphicsContext g) {
        g.setFill(Color.web("#FA5252"));
        g.fillOval(5.5, 6.0, 21.0, 21.0);
        g.fillOval(4.0, 4.5, 6.0, 6.0);
        g.fillOval(22.0, 4.5, 6.0, 6.0);
        g.setFill(Color.WHITE);
        g.fillOval(8.2, 8.7, 15.6, 15.6);
        g.setStroke(Color.web("#192230"));
        g.setLineWidth(1.8);
        g.strokeLine(16.0, 16.5, 16.0, 11.5);
        g.strokeLine(16.0, 16.5, 20.2, 16.5);
    }

    private static void drawTarget(GraphicsContext g) {
        g.setFill(Color.web("#FA5252"));
        g.fillOval(3.5, 3.5, 25.0, 25.0);
        g.setFill(Color.WHITE);
        g.fillOval(7.5, 7.5, 17.0, 17.0);
        g.setFill(Color.web("#FA5252"));
        g.fillOval(11.5, 11.5, 9.0, 9.0);
        g.setStroke(Color.web("#339AF0"));
        g.setLineWidth(2.2);
        g.strokeLine(16.5, 15.5, 26.5, 5.5);
    }
}
