package admin.presentation;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/** Thành phần bảng dùng chung cho các trang dữ liệu Admin. */
final class AdminTableSupport
{
    private AdminTableSupport()
    {
    }

    static <R, V> TableColumn<R, V> column(String title, Function<R, V> value,
            double width, Function<V, String> display)
    {
        TableColumn<R, V> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        column.setPrefWidth(width);
        column.setMinWidth(110);
        column.setCellFactory(ignored -> new TableCell<>()
        {
            @Override
            protected void updateItem(V item, boolean empty)
            {
                super.updateItem(item, empty);
                String text = empty || item == null ? null : display.apply(item);
                setText(text);
                setTooltip(text == null ? null : new Tooltip(text));
                setAccessibleText(text);
            }
        });
        return column;
    }

    static void prepare(TableView<?> table, String id, String accessibleText, String emptyText)
    {
        table.setId(id);
        table.setAccessibleText(accessibleText);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setMinHeight(160);
        table.setPrefHeight(300);
        Label empty = new Label(emptyText);
        empty.setWrapText(true);
        empty.getStyleClass().addAll("empty-state", "empty-state-title");
        table.setPlaceholder(empty);
    }

    static DatePicker picker(String id)
    {
        DatePicker picker = new DatePicker();
        picker.setId(id);
        picker.setPromptText("dd/MM/yyyy");
        picker.setConverter(new StringConverter<>()
        {
            @Override
            public String toString(LocalDate value)
            {
                return AdminDateRange.format(value);
            }

            @Override
            public LocalDate fromString(String value)
            {
                try
                {
                    return AdminDateRange.parseDate(value);
                }
                catch (DateTimeException exception)
                {
                    // Giữ nội dung sai để màn hình báo lỗi, kể cả khi commit do mất focus.
                    return picker.getValue();
                }
            }
        });
        return picker;
    }

    /** ComboBox Số dòng tối đa 200 / 500 / 1000, mặc định 200. */
    static ComboBox<Integer> limitBox(String id)
    {
        ComboBox<Integer> box = new ComboBox<>();
        box.setId(id);
        box.getItems().setAll(200, 500, 1000);
        box.setValue(200);
        box.setPrefWidth(110);
        return box;
    }

    /** Hiện nhãn lỗi với {@code text}, hoặc ẩn khi {@code text} rỗng/null. */
    static void showError(Label label, String text)
    {
        boolean has = text != null && !text.isBlank();
        label.setText(has ? text : "");
        label.setVisible(has);
        label.setManaged(has);
    }

    static void clearDate(DatePicker picker)
    {
        picker.getEditor().clear();
        picker.setValue(null);
    }

    static void syncPickerSelection(DatePicker picker, LocalDate value, AdminAsync.Debouncer debounce)
    {
        String formatted = value == null ? "" : AdminDateRange.format(value);
        if (!formatted.equals(picker.getEditor().getText()))
        {
            debounce.suppressDuring(() -> picker.getEditor().setText(formatted));
        }
        debounce.now();
    }

    static VBox field(String text, Node input)
    {
        Label label = new Label(text);
        label.setLabelFor(input);
        label.getStyleClass().add("filter-label");
        VBox box = new VBox(5, label, input);
        box.setMinWidth(130);
        return box;
    }
}
