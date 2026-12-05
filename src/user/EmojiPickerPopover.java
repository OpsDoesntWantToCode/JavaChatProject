package user;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.prefs.Preferences;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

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
                new EmojiEntry("🎉", "phao hoa chuc mung"),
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
    private final FlowPane grid = new FlowPane(4, 4);
    private final TextField txtSearch = new TextField();
    private final HBox tabsBar = new HBox(4);
    private final Consumer<String> onSelect;
    private String activeTab = "Hay dùng";

    public EmojiPickerPopover(Consumer<String> onSelect) {
        this.onSelect = onSelect;
        popup.setAutoHide(true);

        VBox root = new VBox(8);
        root.getStyleClass().add("emoji-popover");
        root.setPrefWidth(368);
        root.setMaxWidth(368);

        java.net.URL cssUrl = EmojiPickerPopover.class.getResource("theme.css");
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

        txtSearch.setPromptText("Tìm emoji (vd: ca phe, like, tim)...");
        txtSearch.setPrefHeight(30);
        txtSearch.setMinHeight(30);
        txtSearch.setStyle("-fx-font-size: 12px; -fx-padding: 4px 10px;");
        txtSearch.textProperty().addListener((o, ov, nv) -> renderGrid());

        tabsBar.setAlignment(Pos.CENTER_LEFT);
        List<String> tabNames = new ArrayList<>();
        tabNames.add("Hay dùng");
        tabNames.addAll(CATEGORIES.keySet());
        for (String name : tabNames) {
            Button tabBtn = new Button(name);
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

        grid.setPrefWrapLength(334);
        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(168);
        scroll.setMaxHeight(168);
        scroll.getStyleClass().add("transparent-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        renderGrid();
        root.getChildren().addAll(header, txtSearch, tabsBar, scroll);
        popup.getContent().add(root);
    }

    public void show(Node anchor) {
        if (anchor == null || anchor.getScene() == null) return;
        Bounds b = anchor.localToScreen(anchor.getBoundsInLocal());
        if (b == null) return;
        popup.show(anchor.getScene().getWindow(), Math.max(12, b.getMinX()), Math.max(12, b.getMinY() - 280));
    }

    public boolean isShowing() {
        return popup.isShowing();
    }

    public void hide() {
        popup.hide();
    }

    private void updateTabStyles() {
        for (Node n : tabsBar.getChildren()) {
            if (n instanceof Button b) {
                boolean active = b.getText().equals(activeTab);
                b.setStyle(active
                        ? "-fx-background-color: -accent-soft; -fx-text-fill: -accent-primary; -fx-font-size: 10.5px; -fx-font-weight: bold; -fx-background-radius: 10px; -fx-padding: 3 7; -fx-cursor: hand;"
                        : "-fx-background-color: transparent; -fx-text-fill: -text-muted; -fx-font-size: 10.5px; -fx-background-radius: 10px; -fx-padding: 3 7; -fx-cursor: hand;");
            }
        }
    }

    private void renderGrid() {
        grid.getChildren().clear();
        String query = txtSearch.getText() != null ? txtSearch.getText().trim().toLowerCase(Locale.ROOT) : "";

        List<String> items = new ArrayList<>();
        if (!query.isEmpty()) {
            for (List<EmojiEntry> group : CATEGORIES.values()) {
                for (EmojiEntry e : group) {
                    if (e.keywords().contains(query) || e.emoji().contains(query)) {
                        items.add(e.emoji());
                    }
                }
            }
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
            Button b = new Button(em);
            b.getStyleClass().add("emoji-cell-btn");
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
