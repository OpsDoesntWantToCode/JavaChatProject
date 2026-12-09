package admin.presentation;

import admin.network.AdminServiceClient;

import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import shared.dto.MonthCountDTO;

/** A10/A11: biểu đồ 12 tháng và giá trị bằng chữ lấy từ Server. */
final class MonthlyStatisticsView extends VBox implements AdminPage
{
    private final AdminServiceClient service;
    private final boolean registrations;
    private final ComboBox<String> year = new ComboBox<>();
    private final Label error = new Label();
    private final Label summary = new Label();
    private final FlowPane values = new FlowPane(16, 6);
    private final BarChart<String, Number> chart;
    private final AdminAsync.Latest load = new AdminAsync.Latest(this);
    private final AdminAsync.Debouncer debounce = new AdminAsync.Debouncer(this::autoReload);
    private boolean updatingYears;
    private boolean firstLoad = true;
    private String lastKey;

    MonthlyStatisticsView(AdminServiceClient service, boolean registrations)
    {
        this.service = service;
        this.registrations = registrations;
        String id = registrations ? "registration-chart" : "activity-chart";
        setId(id);
        getStyleClass().addAll("admin-data-view", "monthly-statistics");
        setSpacing(12);
        setMinSize(0, 0);
        CategoryAxis months = new CategoryAxis();
        months.setLabel("Tháng");
        NumberAxis counts = new NumberAxis();
        counts.setLabel(registrations ? "Số tài khoản đăng ký" : "Số người mở ứng dụng");
        counts.setForceZeroInRange(true);
        counts.setMinorTickVisible(false);
        chart = new BarChart<>(months, counts);
        chart.setId(id + "-plot");
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setMinHeight(180);
        chart.setPrefHeight(280);
        chart.setCategoryGap(12);
        chart.setAccessibleText(registrations ? "Biểu đồ đăng ký theo tháng" : "Biểu đồ người mở ứng dụng theo tháng");
        year.setId(id + "-year");
        year.setEditable(true);
        year.setPrefWidth(160);
        year.getEditor().setPromptText("Nhập năm, ví dụ 2026");
        year.setAccessibleHelp("Chọn năm có dữ liệu hoặc nhập năm khác để tra cứu.");
        Label hint = new Label("Chọn hoặc nhập năm khác để tra cứu.");
        hint.getStyleClass().add("muted");
        FlowPane filters = new FlowPane(12, 8, AdminTableSupport.field("Năm", year), hint);
        filters.setAlignment(Pos.BOTTOM_LEFT);
        error.setId(id + "-error");
        error.setWrapText(true);
        error.setMinHeight(Region.USE_PREF_SIZE);
        error.getStyleClass().add("validation-message");
        AdminTableSupport.showError(error, null);
        summary.setId(id + "-summary");
        summary.setWrapText(true);
        summary.setMinHeight(Region.USE_PREF_SIZE);
        summary.getStyleClass().add("muted");
        values.setId(id + "-values");
        values.setMinHeight(Region.USE_PREF_SIZE);
        Label note = new Label(registrations
                ? "Tính theo ngày tạo, gồm tài khoản hiện đã khóa/xóa."
                : "Mỗi người mở ứng dụng chỉ tính một lần trong từng tháng; giữ lịch sử tài khoản đã khóa/xóa.");
        note.setWrapText(true);
        note.setMinHeight(Region.USE_PREF_SIZE);
        note.getStyleClass().add("muted");
        getChildren().addAll(filters, error, summary, chart, values, note);
        VBox.setVgrow(chart, Priority.ALWAYS);
        // Chọn từ danh sách: gửi ngay. Gõ chữ: debounce.
        year.valueProperty().addListener((observable, old, value) ->
        {
            if (!updatingYears && value != null)
            {
                if (!value.equals(year.getEditor().getText()))
                {
                    debounce.suppressDuring(() -> year.getEditor().setText(value));
                }
                debounce.now();
            }
        });
        year.getEditor().textProperty().addListener((observable, old, value) ->
        {
            if (!updatingYears)
            {
                debounce.trigger();
            }
        });
    }

    @Override
    public void deactivate()
    {
        debounce.stop();
        load.cancel();
    }

    private void autoReload()
    {
        fetch(false);
    }

    @Override
    public void reload()
    {
        fetch(true);
    }

    private void fetch(boolean force)
    {
        String input = year.getEditor().getText() == null ? "" : year.getEditor().getText().strip();
        Integer requested = null;
        if (!input.isEmpty() && !firstLoad)
        {
            if (!input.matches("[0-9]{4}"))
            {
                load.cancel();
                lastKey = null;
                chart.getData().clear();
                values.getChildren().clear();
                AdminTableSupport.showError(error, "Năm phải gồm 4 chữ số. Chọn hoặc nhập lại năm.");
                summary.setText("Năm chưa hợp lệ");
                return;
            }
            requested = Integer.parseInt(input);
        }
        String key = String.valueOf(requested);
        if (!force && key.equals(lastKey))
        {
            return;
        }
        lastKey = key;
        summary.setText("Đang tải…");
        Integer yearToSend = requested;
        load.run(() -> registrations ? service.registrationChart(yearToSend) : service.activityChart(yearToSend),
                result ->
                {
                    firstLoad = false;
                    updatingYears = true;
                    try
                    {
                        year.getItems().setAll(result.years().stream().map(Object::toString).toList());
                        year.setValue(Integer.toString(result.year()));
                        year.getEditor().setText(Integer.toString(result.year()));
                    }
                    finally
                    {
                        updatingYears = false;
                    }
                    lastKey = String.valueOf(result.year());
                    AdminTableSupport.showError(error, null);
                    draw(result.year(), result.months());
                },
                message ->
                {
                    lastKey = null;
                    chart.getData().clear();
                    values.getChildren().clear();
                    AdminTableSupport.showError(error, message);
                    summary.setText("Không tải được dữ liệu");
                });
    }

    private void draw(int selectedYear, List<MonthCountDTO> months)
    {
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        values.getChildren().clear();
        for (MonthCountDTO month : months)
        {
            String text = "Tháng " + month.month() + ": " + month.count();
            XYChart.Data<String, Number> bar = new XYChart.Data<>(Integer.toString(month.month()), month.count());
            bar.nodeProperty().addListener((observable, old, node) ->
            {
                if (node != null)
                {
                    Tooltip.install(node, new Tooltip(text));
                }
            });
            series.getData().add(bar);
            Label label = new Label(text);
            label.setMinWidth(95);
            values.getChildren().add(label);
        }
        chart.getData().setAll(List.of(series));
        NumberAxis axis = (NumberAxis) chart.getYAxis();
        long peak = months.stream().mapToLong(MonthCountDTO::count).max().orElse(0);
        double tick = Math.max(1, Math.ceil(peak / 5.0));
        axis.setAutoRanging(false);
        axis.setLowerBound(0);
        axis.setTickUnit(tick);
        axis.setUpperBound(Math.max(tick, Math.ceil(peak / tick) * tick));
        long total = months.stream().mapToLong(MonthCountDTO::count).sum();
        summary.setText(total == 0 ? "Không có dữ liệu năm " + selectedYear + ". Vẫn hiển thị đủ 12 tháng."
                : registrations ? "Năm " + selectedYear + " · " + total + " tài khoản đăng ký"
                : "Năm " + selectedYear + " · " + months.stream().filter(month -> month.count() > 0).count()
                        + " tháng có người mở ứng dụng");
    }
}
