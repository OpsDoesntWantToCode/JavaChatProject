package user.presentation;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.prefs.Preferences;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Screen;

/**
 * Bảng chọn Emoji nổi (EmojiPickerPopover) phân nhóm, hỗ trợ tìm kiếm và lưu 14 emoji dùng gần nhất.
 */
public final class EmojiPickerPopover {
    private static final Preferences PREFS = Preferences.userRoot().node("com.chatapp.user.ui");
    private static final String PREF_RECENT = "emoji.recent";
    private static final int MAX_RECENT = 14;

    private record EmojiEntry(String emoji, String keywords) {}

    private static final Map<String, List<EmojiEntry>> CATEGORIES = new LinkedHashMap<>();
    static {
        CATEGORIES.put("Cảm xúc", List.of(
                new EmojiEntry("😊", "cuoi vui smile"),
                new EmojiEntry("😄", "cuoi tuoi grin"),
                new EmojiEntry("😂", "cuoi haha lol"),
                new EmojiEntry("😍", "tim me love"),
                new EmojiEntry("😘", "hon yeu kiss"),
                new EmojiEntry("🤔", "nghi suy nghi think"),
                new EmojiEntry("😎", "ngau cool"),
                new EmojiEntry("🎉", "tiec chuc mung party"),
                new EmojiEntry("😅", "ngai cuoi nhe"),
                new EmojiEntry("😭", "khoc cry"),
                new EmojiEntry("😴", "ngu buon ngu sleep"),
                new EmojiEntry("😮", "bat ngo wow")
        ));
        CATEGORIES.put("Cử chỉ", List.of(
                new EmojiEntry("👍", "like ok tot"),
                new EmojiEntry("💙", "tim xanh heart"),
                new EmojiEntry("🙌", "hoan ho yay"),
                new EmojiEntry("🤝", "bat tay hop tac"),
                new EmojiEntry("👏", "vo tay clap"),
                new EmojiEntry("🙏", "cam on xin chao"),
                new EmojiEntry("✌", "hi peace"),
                new EmojiEntry("👌", "ok chuan"),
                new EmojiEntry("👀", "nhin xem look"),
                new EmojiEntry("💪", "co len manh me")
        ));
        CATEGORIES.put("Đời sống", List.of(
                new EmojiEntry("☕", "ca phe coffee"),
                new EmojiEntry("🍵", "tra xanh matcha"),
                new EmojiEntry("🎂", "banh sinh nhat cake"),
                new EmojiEntry("🌸", "hoa giay sakura"),
                new EmojiEntry("✨", "lap lanh sparkle"),
                new EmojiEntry("🔥", "chay hot fire"),
                new EmojiEntry("❤", "tim do heart"),
                new EmojiEntry("🌟", "ngoi sao star"),
                new EmojiEntry("🌈", "cau vong rainbow")
        ));
        CATEGORIES.put("Học tập", List.of(
                new EmojiEntry("💻", "laptop code may tinh"),
                new EmojiEntry("📚", "sach hoc bai"),
                new EmojiEntry("📌", "ghim pin"),
                new EmojiEntry("✅", "xong hoan thanh check"),
                new EmojiEntry("💡", "y tuong idea"),
                new EmojiEntry("🚀", "ten lua launch"),
                new EmojiEntry("📝", "ghi chu note"),
                new EmojiEntry("🎵", "nhac music"),
                new EmojiEntry("⏰", "dong ho gio"),
                new EmojiEntry("🎯", "muc tieu target")
        ));
    }

    private final Popup popup = new Popup();
    private final VBox rootBox = new VBox(8);
    private final FlowPane grid = new FlowPane(4, 4);
    private final TextField txtSearch = new TextField();
    private final HBox tabsBar = new HBox(4);
    private final Consumer<String> onSelect;
    private String activeTab = "Hay dùng";

    public EmojiPickerPopover(Consumer<String> onSelect) {
        this.onSelect = onSelect;
        popup.setAutoHide(true);

        VBox root = rootBox;
        root.getStyleClass().add("emoji-popover");
        root.setPrefWidth(368);
        root.setMaxWidth(368);

        java.net.URL cssUrl = EmojiPickerPopover.class.getResource("/user/theme.css");
        if (cssUrl != null) {
            root.getStylesheets().add(cssUrl.toExternalForm());
        }
        if (JavaFXTheme.isDarkMode()) {
            root.getStyleClass().add("theme-dark");
        }

        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);
        Label lblTitle = new Label("Chọn biểu tượng");
        lblTitle.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: -text-normal;");
        header.getChildren().add(lblTitle);

        HBox searchRow = new HBox(6);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        searchRow.setMinHeight(32);
        searchRow.setPrefHeight(32);
        searchRow.setMaxHeight(32);
        searchRow.setPadding(new Insets(2, 10, 2, 10));
        searchRow.getStyleClass().add("search-bar-container");

        javafx.scene.Node searchIcon = JavaFXTheme.createVectorIcon(JavaFXTheme.SVG_SEARCH, 14, JavaFXTheme.IconTone.ACCENT);
        txtSearch.setPromptText("Tìm emoji (vd: ca phe, like, tim)...");
        txtSearch.getStyleClass().add("search-inner-input");
        txtSearch.setStyle("-fx-font-size: 12px;");
        HBox.setHgrow(txtSearch, Priority.ALWAYS);
        txtSearch.focusedProperty().addListener((o, ov, focused) -> {
            searchRow.getStyleClass().remove("search-bar-container-focused");
            if (focused) {
                searchRow.getStyleClass().add("search-bar-container-focused");
            }
        });
        txtSearch.textProperty().addListener((o, ov, nv) -> {
            updateTabStyles();
            renderGrid();
        });
        txtSearch.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                hide();
                e.consume();
            }
        });
        searchRow.getChildren().addAll(searchIcon, txtSearch);

        tabsBar.setAlignment(Pos.CENTER_LEFT);
        List<String> tabNames = new ArrayList<>();
        tabNames.add("Hay dùng");
        tabNames.addAll(CATEGORIES.keySet());
        for (String name : tabNames) {
            Button tabBtn = new Button(name);
            tabBtn.getStyleClass().add("emoji-tab-btn");
            tabBtn.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            tabBtn.setOnAction(e -> {
                activeTab = name;
                txtSearch.clear();
                updateTabStyles();
                renderGrid();
            });
            tabsBar.getChildren().add(tabBtn);
        }
        updateTabStyles();

        grid.setPrefWrapLength(328);
        grid.setPadding(new Insets(2));
        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefHeight(96);
        scroll.setMaxHeight(132);
        scroll.getStyleClass().add("transparent-scroll");

        StackPane gridWrap = new StackPane(scroll);
        gridWrap.getStyleClass().add("emoji-grid-box");
        VBox.setVgrow(gridWrap, Priority.ALWAYS);

        root.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                hide();
                e.consume();
            }
        });

        renderGrid();
        root.getChildren().addAll(header, searchRow, tabsBar, gridWrap);
        popup.getContent().add(root);
    }

    public void show(Node anchor) {
        if (anchor == null || anchor.getScene() == null) return;
        syncTheme();
        Bounds b = anchor.localToScreen(anchor.getBoundsInLocal());
        if (b == null) return;

        rootBox.applyCss();
        rootBox.layout();
        double popW = 368.0;
        double popH = rootBox.prefHeight(popW);
        if (popH <= 0) popH = 216.0;

        List<Screen> screens = Screen.getScreensForRectangle(b.getMinX(), b.getMinY(), Math.max(1, b.getWidth()), Math.max(1, b.getHeight()));
        Rectangle2D vb = (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getVisualBounds();

        double posX = Math.max(vb.getMinX() + 12, Math.min(b.getMinX(), vb.getMaxX() - popW - 12));
        double posY = b.getMinY() - popH - 8;
        if (posY < vb.getMinY() + 12) {
            posY = Math.min(b.getMaxY() + 8, vb.getMaxY() - popH - 12);
        }
        popup.show(anchor.getScene().getWindow(), posX, posY);
    }

    private void syncTheme() {
        rootBox.getStyleClass().remove("theme-dark");
        if (JavaFXTheme.isDarkMode()) {
            rootBox.getStyleClass().add("theme-dark");
        }
    }

    public boolean isShowing() {
        return popup.isShowing();
    }

    public void hide() {
        popup.hide();
    }

    VBox getPreviewRoot() {
        return rootBox;
    }

    private void updateTabStyles() {
        boolean searching = txtSearch.getText() != null && !txtSearch.getText().trim().isEmpty();
        for (Node n : tabsBar.getChildren()) {
            if (n instanceof Button b) {
                boolean active = !searching && b.getText().equals(activeTab);
                b.getStyleClass().remove("emoji-tab-btn-active");
                if (active) {
                    b.getStyleClass().add("emoji-tab-btn-active");
                }
            }
        }
    }

    private static String normalizeVietnamese(String input) {
        if (input == null) return "";
        String lower = input.trim().toLowerCase(Locale.ROOT).replace('đ', 'd');
        String nfd = Normalizer.normalize(lower, Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{M}+", "");
    }

    private void renderGrid() {
        grid.getChildren().clear();
        String rawQuery = txtSearch.getText() != null ? txtSearch.getText().trim() : "";
        String query = normalizeVietnamese(rawQuery);

        List<String> items = new ArrayList<>();
        if (!query.isEmpty()) {
            Set<String> dedup = new LinkedHashSet<>();
            for (List<EmojiEntry> group : CATEGORIES.values()) {
                for (EmojiEntry e : group) {
                    if (normalizeVietnamese(e.keywords()).contains(query) || e.emoji().contains(rawQuery)) {
                        dedup.add(e.emoji());
                    }
                }
            }
            items.addAll(dedup);
        } else if ("Hay dùng".equals(activeTab)) {
            items.addAll(loadRecent());
        } else {
            for (EmojiEntry e : CATEGORIES.getOrDefault(activeTab, List.of())) {
                items.add(e.emoji());
            }
        }

        if (items.isEmpty()) {
            Label empty = new Label("Không tìm thấy biểu tượng phù hợp");
            empty.setStyle("-fx-font-size: 11.5px; -fx-text-fill: -text-muted; -fx-padding: 12 4;");
            grid.getChildren().add(empty);
            return;
        }

        for (String em : items) {
            Button b = new Button();
            b.getStyleClass().add("emoji-cell-btn");
            if (ColorEmojiFactory.supports(em)) {
                b.setGraphic(ColorEmojiFactory.create(em, 22));
                b.setPrefSize(38, 38);
                b.setMinSize(38, 38);
                b.setMaxSize(38, 38);
                b.setStyle("-fx-padding: 0;");
            } else {
                b.setText(em);
            }
            b.setAccessibleText(em);
            b.setOnAction(e -> {
                saveRecent(em);
                if (onSelect != null) {
                    onSelect.accept(em);
                }
            });
            grid.getChildren().add(b);
        }
    }

    private List<String> loadRecent() {
        String raw = PREFS.get(PREF_RECENT, "😊,👍,☕,✨,❤,😂,🙌,✅,📌,🔥,🍵,💡,🚀,👀");
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !s.contains("🧋") && !s.contains("❤️"))
                .limit(MAX_RECENT)
                .toList();
    }

    private void saveRecent(String emoji) {
        List<String> list = new ArrayList<>(loadRecent());
        list.remove(emoji);
        list.add(0, emoji);
        if (list.size() > MAX_RECENT) {
            list = list.subList(0, MAX_RECENT);
        }
        PREFS.put(PREF_RECENT, String.join(",", list));
    }
}
