package admin.presentation;

import admin.network.AdminConnectionListener;
import admin.network.AdminServiceClient;
import admin.network.AdminSocketClient;
import e2e.CleanRoomE2EHarness;
import e2e.E2eFixtures;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import shared.ClientConfig;
import shared.dto.AccountLockedPushDTO;
import shared.dto.UserDTO;

/**
 * Layer B: Tự động mở & kiểm tra toàn bộ 9 màn hình Admin trên {@link CleanRoomE2EHarness} cô lập,
 * assert bộ lọc/sắp xếp client-side trên {@link TableView} thật (A3, A4, A5, A7, A8),
 * kiểm tra biểu đồ 12 tháng (A6, A9), giới hạn dòng & lỗi ngày ngược (X14),
 * chuyển Sáng/Tối và xuất PNG vào {@code target/ui-verification/admin/}.
 */
public final class AdminLiveUiWalkthroughRunner {
    private static final Path OUT_DIR = Path.of("target", "ui-verification", "admin");
    private static final List<Throwable> UNCAUGHT_ERRORS = new CopyOnWriteArrayList<>();

    private AdminLiveUiWalkthroughRunner() {
    }

    public static void main(String[] args) {
        try {
            runWalkthrough();
        } catch (Throwable ex) {
            ex.printStackTrace(System.err);
            System.exit(1);
        }
    }

    private static void runWalkthrough() throws Exception {
        Files.createDirectories(OUT_DIR);
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            UNCAUGHT_ERRORS.add(e);
            e.printStackTrace(System.err);
        });

        try (CleanRoomE2EHarness harness = CleanRoomE2EHarness.start(CleanRoomE2EHarness.ProviderMode.LOOPBACK)) {
            try {
            final UserDTO[] uiUserHolder = new UserDTO[1];
            // Tạo thêm dữ liệu Spam, DM & Nhóm thực tế để bảng Spam/Groups/ActiveUsers có dòng lọc
            try (E2eFixtures.UserSession u1 = E2eFixtures.openUser(harness);
                 E2eFixtures.UserSession u2 = E2eFixtures.openUser(harness)) {
                UserDTO a = E2eFixtures.registerAndLogin(u1, "adm_ui_a");
                uiUserHolder[0] = a;
                UserDTO b = E2eFixtures.registerAndLogin(u2, "adm_ui_b");
                u2.api().sendDirectMessage(a.id(), "Tin làm phiền UI").get(8, TimeUnit.SECONDS);
                u1.api().submitSpamReport(b.id(), "Spam kiểm thử Admin UI").get(8, TimeUnit.SECONDS);
                u1.api().createGroup(new shared.dto.GroupCreateRequestDTO(
                        "Nhóm UI Admin", true, List.of(b.username()))).get(8, TimeUnit.SECONDS);
            }

            CleanRoomE2EHarness.ensureFxStarted();
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> Thread.currentThread()
                    .setUncaughtExceptionHandler((t, e) -> UNCAUGHT_ERRORS.add(e)));

            ClientConfig cfg = harness.clientConfig();
            AdminSocketClient socket = new AdminSocketClient(cfg);
            AdminServiceClient service = new AdminServiceClient(socket);
            AtomicBoolean loggedIn = new AtomicBoolean(false);
            AtomicBoolean loggedOutBack = new AtomicBoolean(false);

            final Stage[] stageHolder = new Stage[1];
            final Scene[] sceneHolder = new Scene[1];
            final AdminMainView[] mainHolder = new AdminMainView[1];

            socket.setListener(new AdminConnectionListener() {
                @Override
                public void onAccountLocked(AccountLockedPushDTO dto) {
                }

                @Override
                public void onConnectionLost(String message) {
                }
            });

            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                Stage stage = new Stage();
                AdminLoginDialog login = new AdminLoginDialog(service, cfg.host() + ":" + cfg.port(), admin -> {
                    AdminMainView main = new AdminMainView(admin, service, () -> service.logout()
                            .whenComplete((ignored, err) -> Platform.runLater(() -> loggedOutBack.set(true))),
                            updated -> {});
                    mainHolder[0] = main;
                    sceneHolder[0].setRoot(main);
                    loggedIn.set(true);
                });
                Scene scene = new Scene(login, 1000, 700);
                URL css = Objects.requireNonNull(
                        AdminApplication.class.getResource("/admin/admin.css"),
                        "Thiếu /admin/admin.css");
                scene.getStylesheets().add(css.toExternalForm());
                stage.setTitle("Java Chat System — Admin (Clean-Room UI)");
                stage.setScene(scene);
                stage.show();
                stage.setMaximized(true);
                stageHolder[0] = stage;
                sceneHolder[0] = scene;
            });

            // 1. Login lỗi -> #login-message hiển thị
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                Scene sc = sceneHolder[0];
                ((TextField) sc.lookup("#login-username")).setText("hai.admin");
                ((PasswordField) sc.lookup("#login-password")).setText("Wrong@999");
                ((Button) sc.lookup("#login-button")).fire();
            });
            CleanRoomE2EHarness.awaitUntil(() -> isErrorVisible(sceneHolder[0], "#login-message"),
                    Duration.ofSeconds(6), "#login-message hiển thị khi sai mật khẩu");
            harness.captureSceneEvidence(sceneHolder[0], OUT_DIR.resolve("01_admin_login_error.png"), null);

            // 2. Login đúng -> AdminMainView
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                Scene sc = sceneHolder[0];
                ((PasswordField) sc.lookup("#login-password")).setText("Admin@123");
                ((Button) sc.lookup("#login-button")).fire();
            });
            CleanRoomE2EHarness.awaitUntil(loggedIn::get, Duration.ofSeconds(8), "Admin đăng nhập vào AdminMainView");

            Scene scene = sceneHolder[0];

            // 3. Duyệt đủ 9 trang (Light Mode) + verify bộ lọc/sắp xếp/biểu đồ/X14
            visitAndVerifyPage(harness, scene, AdminNavigation.Page.USERS, "user-error", "02_admin_users_light.png");
            verifyRandomPasswordResetByEmail(harness, scene, stageHolder[0], uiUserHolder[0]);
            visitAndVerifyPage(harness, scene, AdminNavigation.Page.LOGIN_HISTORY, "login-error", "03_admin_login_history_light.png");
            verifyLoginLimit(scene);

            visitAndVerifyPage(harness, scene, AdminNavigation.Page.GROUPS, "group-error", "04_admin_groups_light.png");
            verifyGroupClientFilterAndSort(scene);

            visitAndVerifyPage(harness, scene, AdminNavigation.Page.SPAM_REPORTS, "spam-error", "05_admin_spam_light.png");
            verifySpamClientFilter(scene);
            verifySpamEmailFilter(harness, scene);

            visitAndVerifyPage(harness, scene, AdminNavigation.Page.NEW_USERS, "new-users-error", "06_admin_new_users_light.png");
            verifyNewUsersClientFilterAndBadRange(scene);
            verifyNewUsersEmailFilter(harness, scene);

            visitAndVerifyPage(harness, scene, AdminNavigation.Page.REGISTRATION_CHART, "registration-chart-error", "07_admin_reg_chart_light.png");
            verifyChart12Months(scene, "#registration-chart-plot");

            visitAndVerifyPage(harness, scene, AdminNavigation.Page.FRIEND_STATISTICS, "friend-stats-error", "08_admin_friend_stats_light.png");
            verifyFriendStatsClientOperators(scene);

            visitAndVerifyPage(harness, scene, AdminNavigation.Page.ACTIVE_USERS, "active-users-error", "09_admin_active_users_light.png");
            verifyActiveUsersClientOperators(scene);

            visitAndVerifyPage(harness, scene, AdminNavigation.Page.ACTIVITY_CHART, "activity-chart-error", "10_admin_activity_chart_light.png");
            verifyChart12Months(scene, "#activity-chart-plot");

            // 4. Chuyển Dark Mode và chụp trang đại diện
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> ((ToggleButton) scene.lookup("#theme-toggle")).fire());
            Thread.sleep(250);
            harness.captureSceneEvidence(scene, OUT_DIR.resolve("11_admin_activity_chart_dark.png"), null);

            visitAndVerifyPage(harness, scene, AdminNavigation.Page.USERS, "user-error", "12_admin_users_dark.png");
            visitAndVerifyPage(harness, scene, AdminNavigation.Page.GROUPS, "group-error", "13_admin_groups_dark.png");

            // 5. Logout (mở AdminDialogs.confirm showAndWait -> chạy non-blocking rồi bấm nút xác nhận)
            java.util.concurrent.CompletableFuture.runAsync(
                    () -> Platform.runLater(() -> ((Button) scene.lookup("#logout-button")).fire()));
            confirmOpenDialog(stageHolder[0], null, null, "Xác nhận hộp thoại Đăng xuất Admin");
            CleanRoomE2EHarness.awaitUntil(loggedOutBack::get, Duration.ofSeconds(6), "Admin logout sạch");

            socket.close();
            Platform.runLater(() -> {
                if (stageHolder[0] != null && stageHolder[0].isShowing()) {
                    stageHolder[0].close();
                }
                Platform.exit();
            });
            } catch (Throwable inner) {
                harness.dumpFailureArtifacts("AdminLiveUiWalkthrough", inner);
                throw inner;
            }
        } catch (Throwable ex) {
            ex.printStackTrace(System.err);
            System.exit(1);
        }

        System.out.println("ADMIN_UI_UNCAUGHT=" + UNCAUGHT_ERRORS.size());
        if (!UNCAUGHT_ERRORS.isEmpty()) {
            for (Throwable t : UNCAUGHT_ERRORS) {
                t.printStackTrace(System.err);
            }
            System.exit(1);
        }
        System.out.println("ADMIN_LIVE_WALKTHROUGH_OK -> " + OUT_DIR.toAbsolutePath());
        System.exit(0);
    }

    private static void visitAndVerifyPage(
            CleanRoomE2EHarness harness,
            Scene scene,
            AdminNavigation.Page page,
            String errorLabelId,
            String pngName) throws Exception {
        String navId = "#nav-" + page.name().toLowerCase(Locale.ROOT);
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            ToggleButton btn = (ToggleButton) scene.lookup(navId);
            if (btn == null) {
                throw new AssertionError("Không tìm thấy nút điều hướng " + navId);
            }
            btn.fire();
        });
        CleanRoomE2EHarness.awaitUntil(() -> {
            try {
                final String[] title = new String[1];
                CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                    Label lbl = (Label) scene.lookup("#page-title");
                    title[0] = lbl == null ? "" : lbl.getText();
                });
                return page.title().equals(title[0]);
            } catch (Exception ex) {
                return false;
            }
        }, Duration.ofSeconds(5), "Chuyển sang trang " + page.title());

        Thread.sleep(450);
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> ((Button) scene.lookup("#page-refresh")).fire());
        Thread.sleep(450);

        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            Label err = (Label) scene.lookup("#" + errorLabelId);
            if (err != null && err.isVisible() && err.getText() != null && !err.getText().isBlank()) {
                throw new AssertionError("Trang " + page + " hiển thị lỗi bất ngờ: " + err.getText());
            }
            assertNoSceneOverflow(scene, page.name());
        });
        harness.captureSceneEvidence(scene, OUT_DIR.resolve(pngName), null);
    }

    private static void verifyLoginLimit(Scene scene) throws Exception {
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<Integer> limit = (ComboBox<Integer>) scene.lookup("#login-limit");
            limit.setValue(500);
        });
        Thread.sleep(400);
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            Label err = (Label) scene.lookup("#login-error");
            if (err != null && err.isVisible() && !err.getText().isBlank()) {
                throw new AssertionError("Đổi giới hạn dòng 500 gây lỗi: " + err.getText());
            }
            @SuppressWarnings("unchecked")
            ComboBox<Integer> limit = (ComboBox<Integer>) scene.lookup("#login-limit");
            limit.setValue(200);
        });
    }

    private static void verifyGroupClientFilterAndSort(Scene scene) throws Exception {
        CleanRoomE2EHarness.awaitUntil(() -> {
            try {
                final int[] cnt = {0};
                CleanRoomE2EHarness.runOnFxThreadAndWait(() -> cnt[0] = findTable(scene.lookup("#group-management")).getItems().size());
                return cnt[0] > 0;
            } catch (Exception ex) {
                return false;
            }
        }, Duration.ofSeconds(5), "A3 TableView nhóm nạp xong dữ liệu");
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            TableView<?> table = findTable(scene.lookup("#group-management"));
            int total = table.getItems().size();
            if (total == 0) {
                throw new AssertionError("A3 TableView nhóm không có dữ liệu");
            }
            TextField filter = (TextField) scene.lookup("#group-name-filter");
            filter.setText("zzzz_khong_ton_tai");
            if (!table.getItems().isEmpty()) {
                throw new AssertionError("A3 lọc tên nhóm không khớp nhưng vẫn còn dòng");
            }
            ((Button) scene.lookup("#group-clear")).fire();
            if (table.getItems().size() != total) {
                throw new AssertionError("A3 xóa lọc không khôi phục đủ số dòng");
            }
            sortFirstColumn(table);
        });
    }

    private static <T> void sortFirstColumn(TableView<T> table) {
        if (!table.getColumns().isEmpty()) {
            table.getSortOrder().setAll(List.of(table.getColumns().get(0)));
            table.sort();
        }
    }

    /**
     * Bấm nút xác nhận của hộp thoại đang mở (khác cửa sổ chính); nếu có {@code pngOut} thì chụp hộp thoại trước khi bấm.
     */
    private static void confirmOpenDialog(Stage main, CleanRoomE2EHarness harness, Path pngOut, String description)
            throws Exception {
        CleanRoomE2EHarness.awaitUntil(() -> {
            final boolean[] clicked = {false};
            try {
                CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                    for (javafx.stage.Window w : javafx.stage.Window.getWindows()) {
                        if (w != main && w.isShowing() && w.getScene() != null
                                && w.getScene().getRoot() instanceof javafx.scene.control.DialogPane dp) {
                            Button ok = (Button) dp.lookupButton(javafx.scene.control.ButtonType.OK);
                            if (ok == null) {
                                ok = dp.getButtonTypes().stream()
                                        .filter(bt -> bt.getButtonData() == javafx.scene.control.ButtonBar.ButtonData.OK_DONE
                                                || bt.getButtonData() == javafx.scene.control.ButtonBar.ButtonData.YES)
                                        .map(bt -> (Button) dp.lookupButton(bt))
                                        .filter(Objects::nonNull)
                                        .findFirst().orElse(null);
                            }
                            if (ok != null) {
                                if (harness != null && pngOut != null) {
                                    harness.captureSceneEvidence(w.getScene(), pngOut, null);
                                }
                                ok.fire();
                                clicked[0] = true;
                                break;
                            }
                        }
                    }
                });
            } catch (Exception ignored) {
            }
            return clicked[0];
        }, Duration.ofSeconds(6), description);
    }

    /** 1.5: chọn user → "Khởi tạo lại mật khẩu" → xác nhận → email chứa mật khẩu mới tới hộp thư loopback. */
    private static void verifyRandomPasswordResetByEmail(CleanRoomE2EHarness harness, Scene scene, Stage main,
            UserDTO target) throws Exception {
        CleanRoomE2EHarness.runOnFxThreadAndWait(() ->
                ((TextField) scene.lookup("#filter-username")).setText(target.username()));
        CleanRoomE2EHarness.awaitUntil(() -> {
            final boolean[] selected = {false};
            try {
                CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                    TableView<?> table = (TableView<?>) scene.lookup("#users-table");
                    if (table.getItems().size() == 1) {
                        table.getSelectionModel().select(0);
                        selected[0] = true;
                    }
                });
            } catch (Exception ignored) {
            }
            return selected[0];
        }, Duration.ofSeconds(6), "1.5 lọc đúng 1 user " + target.username());
        String before = harness.queryScalar("SELECT password_hash FROM users WHERE id = ?", target.id());
        harness.smtpLoopback().clear();
        java.util.concurrent.CompletableFuture.runAsync(
                () -> Platform.runLater(() -> ((Button) scene.lookup("#user-password-random")).fire()));
        confirmOpenDialog(main, harness, OUT_DIR.resolve("02b_admin_random_reset_confirm.png"),
                "1.5 xác nhận khởi tạo lại mật khẩu");
        e2e.LocalSmtpLoopback.CapturedEmail mail =
                harness.smtpLoopback().awaitEmailFor(target.email(), Duration.ofSeconds(10));
        String emailed = E2eFixtures.extractResetPassword(mail.bodyUtf8());
        CleanRoomE2EHarness.awaitUntil(() -> {
            final String[] text = {""};
            try {
                CleanRoomE2EHarness.runOnFxThreadAndWait(() ->
                        text[0] = ((Label) scene.lookup("#user-feedback")).getText());
            } catch (Exception ignored) {
            }
            return text[0].startsWith("Đã khởi tạo lại mật khẩu");
        }, Duration.ofSeconds(6), "1.5 thông báo đã gửi email");
        String after = harness.queryScalar("SELECT password_hash FROM users WHERE id = ?", target.id());
        if (after.equals(before) || !server.util.PasswordUtil.verifyPassword(emailed, after)) {
            throw new AssertionError("1.5 mật khẩu trong email phải khớp password_hash mới");
        }
        harness.captureSceneEvidence(scene, OUT_DIR.resolve("02c_admin_random_reset_done.png"), null);
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> ((Button) scene.lookup("#clear-user-filters")).fire());
    }

    /** 4.2: lọc báo cáo spam theo email người bị báo cáo. */
    private static void verifySpamEmailFilter(CleanRoomE2EHarness harness, Scene scene) throws Exception {
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            TableView<?> table = findTable(scene.lookup("#spam-reports"));
            int total = table.getItems().size();
            TextField email = (TextField) scene.lookup("#spam-email");
            email.setText("@khong-co-domain-nay.test");
            if (!table.getItems().isEmpty()) {
                throw new AssertionError("4.2 lọc email không khớp phải rỗng bảng");
            }
            email.setText("ADM_UI_B");
            if (table.getItems().isEmpty() || table.getItems().size() > total) {
                throw new AssertionError("4.2 lọc email (không phân biệt hoa thường) phải thấy báo cáo adm_ui_b");
            }
        });
        harness.captureSceneEvidence(scene, OUT_DIR.resolve("05b_admin_spam_email_filter.png"), null);
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> ((Button) scene.lookup("#spam-clear")).fire());
        Thread.sleep(300);
    }

    /** 5.2: lọc người đăng ký mới theo email. */
    private static void verifyNewUsersEmailFilter(CleanRoomE2EHarness harness, Scene scene) throws Exception {
        // Bước trước vừa xóa bộ lọc ngày → bảng tải lại bất đồng bộ; chờ có dữ liệu.
        CleanRoomE2EHarness.awaitUntil(() -> {
            final int[] n = {0};
            try {
                CleanRoomE2EHarness.runOnFxThreadAndWait(() -> n[0] = findTable(scene.lookup("#new-users")).getItems().size());
            } catch (Exception ignored) {
            }
            return n[0] >= 2;
        }, Duration.ofSeconds(8), "5.2 bảng người đăng ký mới tải xong");
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            TableView<?> table = findTable(scene.lookup("#new-users"));
            int total = table.getItems().size();
            TextField email = (TextField) scene.lookup("#new-users-email");
            email.setText("adm_ui_a");
            int narrowed = table.getItems().size();
            if (narrowed == 0 || narrowed >= total) {
                throw new AssertionError("5.2 lọc email adm_ui_a phải thu hẹp còn user vừa đăng ký (" + narrowed + "/" + total + ")");
            }
            if (((TextField) scene.lookup("#new-users-email")).getText().isEmpty()) {
                throw new AssertionError("5.2 ô lọc email trống");
            }
        });
        harness.captureSceneEvidence(scene, OUT_DIR.resolve("06b_admin_new_users_email_filter.png"), null);
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            ((Button) scene.lookup("#new-users-clear")).fire();
            if (!((TextField) scene.lookup("#new-users-email")).getText().isEmpty()) {
                throw new AssertionError("5.2 Xóa bộ lọc phải xóa ô email");
            }
        });
        Thread.sleep(300);
    }

    private static void verifySpamClientFilter(Scene scene) throws Exception {
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            TableView<?> table = findTable(scene.lookup("#spam-reports"));
            int total = table.getItems().size();
            if (total == 0) {
                throw new AssertionError("A4 TableView spam không có dữ liệu");
            }
            TextField filter = (TextField) scene.lookup("#spam-username");
            filter.setText("adm_ui_b");
            if (table.getItems().isEmpty()) {
                throw new AssertionError("A4 lọc username adm_ui_b phải thấy dòng spam vừa tạo");
            }
            ((Button) scene.lookup("#spam-clear")).fire();
            if (table.getItems().size() != total) {
                throw new AssertionError("A4 xóa lọc không khôi phục đủ dòng");
            }
        });
    }

    private static void verifyNewUsersClientFilterAndBadRange(Scene scene) throws Exception {
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            TableView<?> table = findTable(scene.lookup("#new-users"));
            int total = table.getItems().size();
            TextField filter = (TextField) scene.lookup("#new-users-name");
            filter.setText("adm_ui_a");
            int narrowed = table.getItems().size();
            if (narrowed > total) {
                throw new AssertionError("A5 lọc tên làm tăng số dòng");
            }
            ((Button) scene.lookup("#new-users-clear")).fire();
            if (table.getItems().size() != total) {
                throw new AssertionError("A5 xóa lọc không khôi phục đủ dòng");
            }
            // X14: Từ ngày > Đến ngày phải hiện #new-users-error
            DatePicker from = (DatePicker) scene.lookup("#new-users-from");
            DatePicker to = (DatePicker) scene.lookup("#new-users-to");
            from.setValue(LocalDate.now());
            to.setValue(LocalDate.now().minusDays(5));
        });
        CleanRoomE2EHarness.awaitUntil(() -> isErrorVisible(scene, "#new-users-error"),
                Duration.ofSeconds(4), "X14 hiện #new-users-error khi Từ ngày > Đến ngày");
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> ((Button) scene.lookup("#new-users-clear")).fire());
        Thread.sleep(300);
    }

    private static void verifyFriendStatsClientOperators(Scene scene) throws Exception {
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            @SuppressWarnings("unchecked")
            TableView<AdminRows.FriendStatsRow> table =
                    (TableView<AdminRows.FriendStatsRow>) findTable(scene.lookup("#friend-statistics"));
            int total = table.getItems().size();
            if (total == 0) {
                throw new AssertionError("A7 TableView friend-statistics rỗng");
            }
            @SuppressWarnings("unchecked")
            ComboBox<String> op = (ComboBox<String>) scene.lookup("#friend-stats-operator");
            TextField num = (TextField) scene.lookup("#friend-stats-number");

            op.setValue(">");
            num.setText("0");
            for (AdminRows.FriendStatsRow row : table.getItems()) {
                if (row.directFriends() <= 0) {
                    throw new AssertionError("A7 toán tử > 0 trả về dòng có directFriends=" + row.directFriends());
                }
            }
            op.setValue("=");
            num.setText("0");
            for (AdminRows.FriendStatsRow row : table.getItems()) {
                if (row.directFriends() != 0) {
                    throw new AssertionError("A7 toán tử = 0 trả về dòng có directFriends=" + row.directFriends());
                }
            }
            op.setValue("<");
            num.setText("2");
            for (AdminRows.FriendStatsRow row : table.getItems()) {
                if (row.directFriends() >= 2) {
                    throw new AssertionError("A7 toán tử < 2 trả về dòng có directFriends=" + row.directFriends());
                }
            }
            ((Button) scene.lookup("#friend-stats-clear")).fire();
            if (table.getItems().size() != total) {
                throw new AssertionError("A7 xóa lọc không khôi phục đủ dòng");
            }
        });
    }

    private static void verifyActiveUsersClientOperators(Scene scene) throws Exception {
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            @SuppressWarnings("unchecked")
            TableView<AdminRows.ActivityRow> table =
                    (TableView<AdminRows.ActivityRow>) findTable(scene.lookup("#active-users"));
            int total = table.getItems().size();
            @SuppressWarnings("unchecked")
            ComboBox<String> op = (ComboBox<String>) scene.lookup("#active-users-operator");
            TextField num = (TextField) scene.lookup("#active-users-number");

            op.setValue(">");
            num.setText("0");
            for (AdminRows.ActivityRow row : table.getItems()) {
                if (row.openAppCount() <= 0) {
                    throw new AssertionError("A8 toán tử > 0 trả về dòng có openAppCount=" + row.openAppCount());
                }
            }
            ((Button) scene.lookup("#active-users-clear")).fire();
            if (table.getItems().size() != total) {
                throw new AssertionError("A8 xóa lọc không khôi phục đủ dòng");
            }
        });
    }

    private static void verifyChart12Months(Scene scene, String plotId) throws Exception {
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            @SuppressWarnings("unchecked")
            BarChart<String, Number> chart = (BarChart<String, Number>) scene.lookup(plotId);
            if (chart == null || chart.getData().isEmpty() || chart.getData().get(0).getData().size() != 12) {
                throw new AssertionError(plotId + " không có đủ 12 cột tháng");
            }
        });
    }

    private static TableView<?> findTable(Node root) {
        TableView<?> found = findTableNullable(root);
        if (found == null) {
            throw new AssertionError("Không tìm thấy TableView trong " + root);
        }
        return found;
    }

    private static TableView<?> findTableNullable(Node root) {
        if (root instanceof TableView<?> tv) {
            return tv;
        }
        if (root instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                TableView<?> found = findTableNullable(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean isErrorVisible(Scene scene, String selector) {
        try {
            final boolean[] ok = {false};
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                Label lbl = (Label) scene.lookup(selector);
                ok[0] = lbl != null && lbl.isVisible() && lbl.getText() != null && !lbl.getText().isBlank();
            });
            return ok[0];
        } catch (Exception ex) {
            return false;
        }
    }

    private static void assertNoSceneOverflow(Scene scene, String pageName) {
        Parent root = scene.getRoot();
        root.applyCss();
        root.layout();
        List<Node> stack = new ArrayList<>();
        stack.add(root);
        while (!stack.isEmpty()) {
            Node n = stack.remove(stack.size() - 1);
            if (!n.isVisible() || !n.isManaged()) {
                continue;
            }
            Bounds b = n.localToScene(n.getBoundsInLocal());
            if (b.getMaxX() > scene.getWidth() + 6 || b.getMaxY() > scene.getHeight() + 6) {
                throw new AssertionError("Tràn layout trên " + pageName + " ở node " + n);
            }
            if (n instanceof Parent p) {
                stack.addAll(p.getChildrenUnmodifiable());
            }
        }
    }
}
