package user.presentation;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Kiểm tra tuân thủ hệ thống token Mây & Chàm (Sáng/Tối):
 * 1. Không rò rỉ mã màu tối Obsidian cũ trong theme.css ngoài khối khai báo .root / .theme-dark.
 * 2. Không rò rỉ inline hex tối cũ trong src/user/presentation/*.java.
 * 3. Không sót nhãn học thuật ("(Mục ...", "(Cột 4)", "Mã hóa nhóm · Mẫu") trên UI.
 * 4. Tất cả Dialog đều gọi JavaFXTheme.applySavedTheme hoặc applyDialogTheme.
 */
class UiThemeComplianceTest {

    private static final Path USER_SRC = Path.of("src/user");
    private static final Path USER_JAVA = USER_SRC.resolve("presentation");
    private static final Path THEME_CSS = USER_SRC.resolve("theme.css");

    private static final List<String> FORBIDDEN_CSS_DARK_HEX = List.of(
            "#0F1013", "#141619", "#181A1F", "#1A1C22", "#1C1E25", "#1E2026",
            "#1E2128", "#1F222A", "#22252C", "#231F32", "#242730", "#252832",
            "#262A34", "#262A35", "#282C35", "#282C37", "#2E323D", "#303442",
            "#424756", "#A0A5B0"
    );

    private static final List<String> FORBIDDEN_JAVA_DARK_HEX = List.of(
            "#0F1013", "#141619", "#18191E", "#181A1F", "#1A1C23", "#1B1D22",
            "#1E2128", "#1E2129", "#1F222A", "#22252C", "#242730", "#252832",
            "#262932", "#262933", "#2A2D35", "#2D313D", "#2E323D",
            "#EDEDED", "#D0D2DC", "#A0C0FF", "#141E34", "#1A284A", "#231838", "#3A3D46"
    );

    private static final Pattern STRING_LITERAL = Pattern.compile("\"([^\"\\\\]|\\\\.)*\"");

    @Test
    void themeCssHasNoHardcodedDarkHexOutsideTokenBlocks() throws IOException {
        List<String> lines = Files.readAllLines(THEME_CSS, StandardCharsets.UTF_8);
        List<String> violations = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            int lineNo = i + 1;
            if (lineNo <= 102) continue; // Cho phép trong khối khai báo token .root và .theme-dark
            String line = lines.get(i);
            String trimmed = line.trim();
            if (trimmed.startsWith("/*") || trimmed.startsWith("*")) continue;
            for (String hex : FORBIDDEN_CSS_DARK_HEX) {
                if (line.toUpperCase().contains(hex)) {
                    violations.add("theme.css:" + lineNo + " -> " + hex + " (" + trimmed + ")");
                }
            }
        }
        assertTrue(violations.isEmpty(), "Còn màu tối hardcode trong theme.css:\n" + String.join("\n", violations));
    }

    @Test
    void userJavaFilesHaveNoHardcodedDarkObsidianHex() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.list(USER_JAVA)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    String trimmed = line.trim();
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) continue;
                    for (String hex : FORBIDDEN_JAVA_DARK_HEX) {
                        if (line.toUpperCase().contains(hex)) {
                            violations.add(p.getFileName() + ":" + (i + 1) + " -> " + hex);
                        }
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Còn hex tối hardcode trong src/user/presentation/*.java:\n" + String.join("\n", violations));
    }

    @Test
    void userUiStringsContainNoAcademicRubricLabels() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.list(USER_JAVA)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    Matcher m = STRING_LITERAL.matcher(line);
                    while (m.find()) {
                        String lit = m.group();
                        if (lit.contains("(Mục ") || lit.contains("(Cột 4)") || lit.contains("Mã hóa nhóm · Mẫu")) {
                            violations.add(p.getFileName() + ":" + (i + 1) + " -> " + lit);
                        }
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Còn nhãn học thuật trong chuỗi UI:\n" + String.join("\n", violations));
    }

    @Test
    void allModalDialogsApplySavedTheme() throws IOException {
        List<String> dialogs = List.of(
                "UserSettingsDialog.java",
                "GlobalSearchDialog.java",
                "GroupCreateDialog.java",
                "MemberAddDialog.java",
                "SpamReportDialog.java",
                "ImageLightboxDialog.java"
        );
        for (String name : dialogs) {
            String src = Files.readString(USER_JAVA.resolve(name), StandardCharsets.UTF_8);
            boolean appliesTheme = src.contains("JavaFXTheme.applySavedTheme(") || src.contains("JavaFXTheme.applyDialogTheme(");
            assertTrue(appliesTheme, name + " chưa đồng bộ Sáng/Tối qua JavaFXTheme.applySavedTheme / applyDialogTheme!");
        }
    }

    @Test
    void lightThemeSurfacesAvoidPureWhiteGlareAndDefineIconTokens() throws IOException {
        String css = Files.readString(THEME_CSS, StandardCharsets.UTF_8);
        int darkIdx = css.indexOf(".theme-dark");
        assertTrue(darkIdx > 0, "theme.css thiếu khối .theme-dark");
        String lightBlock = css.substring(0, darkIdx);
        assertFalse(lightBlock.contains("-bg-canvas: #FFFFFF"), "Light Mode -bg-canvas không được dùng #FFFFFF gây chói");
        assertFalse(lightBlock.contains("-bg-card: #FFFFFF"), "Light Mode -bg-card không được dùng #FFFFFF gây chói");
        assertFalse(lightBlock.contains("-bg-nav-rail: #FFFFFF"), "Light Mode -bg-nav-rail không được dùng #FFFFFF gây chói");
        assertTrue(css.contains("-icon-default:"), "theme.css phải định nghĩa token -icon-default");
        assertTrue(css.contains("-icon-active:"), "theme.css phải định nghĩa token -icon-active");
        assertFalse(css.contains(".header-svg-icon {\n    -fx-fill: -text-muted;")
                || css.contains(".header-svg-icon {\r\n    -fx-fill: -text-muted;"),
                "Không để .header-svg-icon ép màu -text-muted đè lên semantic color của icon");
    }

    @Test
    void userJavaFilesNeverDistortImagesOrUseChromeEmojiButtons() throws IOException {
        List<String> violations = new ArrayList<>();
        List<String> chromeEmojiLiterals = List.of("\"💬\"", "\"👥\"", "\"⚙\"", "\"🚪\"", "\"🔍\"", "\"➕\"");
        try (Stream<Path> files = Files.list(USER_JAVA)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    String trimmed = line.trim();
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) continue;
                    if (line.contains("setPreserveRatio(false)")) {
                        violations.add(p.getFileName() + ":" + (i + 1) + " -> setPreserveRatio(false) làm méo tỷ lệ ảnh");
                    }
                    for (String em : chromeEmojiLiterals) {
                        if (line.contains(em)) {
                            violations.add(p.getFileName() + ":" + (i + 1) + " -> dùng emoji UI chrome " + em);
                        }
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Vi phạm tỷ lệ ảnh / emoji UI chrome:\n" + String.join("\n", violations));
    }
}
