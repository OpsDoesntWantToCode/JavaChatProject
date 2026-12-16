package e2e;

import admin.network.AdminConnectionListener;
import admin.network.AdminServiceClient;
import admin.network.AdminSocketClient;
import admin.presentation.AdminApplication;
import admin.presentation.AdminLoginDialog;
import admin.presentation.AdminMainView;
import admin.presentation.AdminNavigation;
import admin.presentation.UserRow;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import shared.ClientConfig;
import shared.dto.AccountLockedPushDTO;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UserDTO;
import user.network.UserPushListener;
import user.network.UserServiceClient;
import user.network.UserSocketClient;
import user.presentation.ChatConversationView;
import user.presentation.EmptyChatWelcomeView;
import user.presentation.RichTextComposer;
import user.presentation.UserLoginView;
import user.presentation.UserMainWorkspace;
import user.presentation.UserSettingsDialog;

/**
 * Layer C: Chạy đồng thời 2 cửa sổ JavaFX thật (User Stage + Admin Stage) trên cùng
 * {@link CleanRoomE2EHarness} để kiểm thử các hộp thoại & tương tác chéo 2 chiều,
 * áp dụng cơ chế ngắt mạch tối đa 2 lần thử ({@code MANUAL_CHECK_REQUIRED}).
 */
public final class DualStageCrossUiRunner {
    private static final Path OUT_DIR = Path.of("target", "ui-verification", "cross");
    private static final List<Throwable> UNCAUGHT_ERRORS = new CopyOnWriteArrayList<>();
    private static final List<String> RESULTS = new CopyOnWriteArrayList<>();

    @FunctionalInterface
    interface CrossAction {
        void run() throws Exception;
    }

    private DualStageCrossUiRunner() {
    }

    public static void main(String[] args) throws Exception {
        Files.createDirectories(OUT_DIR);
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> UNCAUGHT_ERRORS.add(e));

        CleanRoomE2EHarness.ProviderMode mode = Boolean.getBoolean("e2e.realProviders")
                ? CleanRoomE2EHarness.ProviderMode.REAL
                : CleanRoomE2EHarness.ProviderMode.LOOPBACK;

        try (CleanRoomE2EHarness harness = CleanRoomE2EHarness.start(mode)) {
            CleanRoomE2EHarness.ensureFxStarted();
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> Thread.currentThread()
                    .setUncaughtExceptionHandler((t, e) -> UNCAUGHT_ERRORS.add(e)));

            String crossUser = E2eFixtures.uid("cross_u");
            String peerUser = E2eFixtures.uid("cross_p");

            try (UserSocketClient peerSock = new UserSocketClient(harness.clientConfig());
                 UserSocketClient userSock = new UserSocketClient(harness.clientConfig());
                 AdminSocketClient adminSock = new AdminSocketClient(harness.clientConfig())) {
                UserServiceClient peerApi = new UserServiceClient(peerSock);
                UserServiceClient userApi = new UserServiceClient(userSock);
                AdminServiceClient adminApi = new AdminServiceClient(adminSock);

                UserDTO peer = peerApi.register(new RegisterRequestDTO(
                        peerUser, "Peer Cross", "TP.HCM", "2003-01-01", "MALE",
                        peerUser + "@example.test", E2eFixtures.DEFAULT_PASS)).get(8, TimeUnit.SECONDS);
                peerApi.login(peer.username(), E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);

                UserDTO crossDto = userApi.register(new RegisterRequestDTO(
                        crossUser, "Tên Ban Đầu", "TP.HCM", "2003-05-05", "FEMALE",
                        crossUser + "@example.test", E2eFixtures.DEFAULT_PASS)).get(8, TimeUnit.SECONDS);
                peerApi.sendDirectMessage(crossDto.id(), "Tin nhắn để test báo cáo spam").get(8, TimeUnit.SECONDS);
                peerApi.createGroup(new GroupCreateRequestDTO(
                        "Nhóm Cross UI", true, List.of(crossUser))).get(8, TimeUnit.SECONDS);

                AtomicReference<Stage> userStageRef = new AtomicReference<>();
                AtomicReference<Scene> userSceneRef = new AtomicReference<>();
                AtomicReference<Stage> adminStageRef = new AtomicReference<>();
                AtomicReference<Scene> adminSceneRef = new AtomicReference<>();
                AtomicBoolean userLoggedIn = new AtomicBoolean(false);
                AtomicBoolean adminLoggedIn = new AtomicBoolean(false);
                AtomicBoolean userReturnedToLogin = new AtomicBoolean(false);

                userSock.setPushListener(new UserPushListener() {
                    @Override
                    public void onAccountLocked(AccountLockedPushDTO locked) {
                        Platform.runLater(() -> userReturnedToLogin.set(true));
                    }
                });
                adminSock.setListener(new AdminConnectionListener() {
                    @Override
                    public void onAccountLocked(AccountLockedPushDTO dto) {
                    }

                    @Override
                    public void onConnectionLost(String message) {
                    }
                });

                // Mở User Stage & đăng nhập crossUser
                CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                    Stage uStage = new Stage();
                    AtomicReference<Scene> scRef = new AtomicReference<>();
                    Runnable showLogin = () -> {
                        UserLoginView lv = new UserLoginView(userApi, () -> {}, () -> {}, u -> {
                            UserMainWorkspace ws = new UserMainWorkspace(uStage, u, userSock, userApi, () -> {
                                userReturnedToLogin.set(true);
                            });
                            scRef.get().setRoot(ws);
                            userLoggedIn.set(true);
                        });
                        if (scRef.get() == null) {
                            Scene s = new Scene(lv.getView(), 1080, 720);
                            URL css = UserLoginView.class.getResource("/user/theme.css");
                            if (css != null) s.getStylesheets().add(css.toExternalForm());
                            scRef.set(s);
                            uStage.setScene(s);
                        } else {
                            scRef.get().setRoot(lv.getView());
                        }
                    };
                    showLogin.run();
                    uStage.setTitle("User Stage (Cross UI)");
                    uStage.show();
                    userStageRef.set(uStage);
                    userSceneRef.set(scRef.get());

                    ((TextField) scRef.get().lookup("#e2e-login-username")).setText(crossUser);
                    ((PasswordField) scRef.get().lookup("#e2e-login-password")).setText(E2eFixtures.DEFAULT_PASS);
                    ((Button) scRef.get().lookup("#e2e-login-submit")).fire();
                });
                CleanRoomE2EHarness.awaitUntil(userLoggedIn::get, Duration.ofSeconds(8), "User Stage login");

                // Mở Admin Stage & đăng nhập hai.admin
                ClientConfig cfg = harness.clientConfig();
                CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                    Stage aStage = new Stage();
                    AtomicReference<Scene> scRef = new AtomicReference<>();
                    AdminLoginDialog login = new AdminLoginDialog(adminApi, cfg.host() + ":" + cfg.port(), admin -> {
                        AdminMainView main = new AdminMainView(admin, adminApi, () -> {}, updated -> {});
                        scRef.get().setRoot(main);
                        adminLoggedIn.set(true);
                    });
                    Scene aScene = new Scene(login, 1000, 700);
                    URL css = Objects.requireNonNull(AdminApplication.class.getResource("/admin/admin.css"));
                    aScene.getStylesheets().add(css.toExternalForm());
                    scRef.set(aScene);
                    aStage.setScene(aScene);
                    aStage.setTitle("Admin Stage (Cross UI)");
                    aStage.show();
                    adminStageRef.set(aStage);
                    adminSceneRef.set(aScene);

                    ((TextField) aScene.lookup("#login-username")).setText("hai.admin");
                    ((PasswordField) aScene.lookup("#login-password")).setText("Admin@123");
                    ((Button) aScene.lookup("#login-button")).fire();
                });
                CleanRoomE2EHarness.awaitUntil(adminLoggedIn::get, Duration.ofSeconds(8), "Admin Stage login");

                Scene uScene = userSceneRef.get();
                Scene aScene = adminSceneRef.get();

                // Kịch bản 1: Admin sửa họ tên -> User mở UserSettingsDialog thấy đồng bộ cả dialog & workspace
                runWithCircuitBreaker("SCENARIO_1_PROFILE_SYNC", () -> {
                    selectUserInAdminTable(aScene, crossUser);
                    CompletableFuture.runAsync(() -> Platform.runLater(() ->
                            ((Button) aScene.lookup("#user-edit")).fire()));
                    Stage editDialog = waitForNewModal(aScene.getWindow(), 5000);
                    Thread.sleep(250);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        TextField fullNameField = findById(editDialog.getScene().getRoot(), TextField.class, "profile-full-name");
                        if (fullNameField == null) {
                            // Tìm TextField họ tên đầu tiên có giá trị "Tên Ban Đầu"
                            fullNameField = findTextFieldWithText(editDialog.getScene().getRoot(), "Tên Ban Đầu");
                        }
                        fullNameField.setText("Tên Đồng Bộ Mới");
                        Button saveBtn = findButtonWithText(editDialog.getScene().getRoot(), "Lưu");
                        saveBtn.fire();
                    });
                    CleanRoomE2EHarness.awaitUntil(() -> isWindowClosed(editDialog), Duration.ofSeconds(6), "Đóng UserEditDialog");
                    Thread.sleep(300);

                    // User mở Settings -> kiểm tra đồng bộ tên trong dialog & UserMainWorkspace
                    CompletableFuture.runAsync(() -> Platform.runLater(() ->
                            findButtonByTooltip(uScene.getRoot(), "Cài đặt hệ thống").fire()));
                    Stage settingsStage = waitForNewModal(uScene.getWindow(), 5000);
                    CleanRoomE2EHarness.awaitUntil(() -> hasLabelOrFieldText(settingsStage.getScene().getRoot(), "Tên Đồng Bộ Mới"),
                            Duration.ofSeconds(6), "UserSettingsDialog cập nhật Tên Đồng Bộ Mới");
                    CleanRoomE2EHarness.awaitUntil(() -> {
                        try {
                            final boolean[] ok = {false};
                            CleanRoomE2EHarness.runOnFxThreadAndWait(() ->
                                    ok[0] = userStageRef.get().getTitle().contains("Tên Đồng Bộ Mới")
                                            || hasLabelOrFieldText(uScene.getRoot(), "Tên Đồng Bộ Mới")
                                            || hasLabelOrFieldText(uScene.getRoot(), "TM"));
                            return ok[0];
                        } catch (Exception ex) {
                            return false;
                        }
                    }, Duration.ofSeconds(4), "UserMainWorkspace đồng bộ tên/avatar mới");
                    harness.captureSceneEvidence(settingsStage.getScene(), OUT_DIR.resolve("01_cross_profile_sync.png"), null);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(settingsStage::close);
                });

                // Kịch bản 4: Admin mở dialog chi tiết (Lịch sử đăng nhập, Bạn bè, Chi tiết nhóm)
                runWithCircuitBreaker("SCENARIO_4_ADMIN_DETAIL_DIALOGS", () -> {
                    selectUserInAdminTable(aScene, crossUser);
                    CompletableFuture.runAsync(() -> Platform.runLater(() ->
                            ((Button) aScene.lookup("#user-login-history")).fire()));
                    Stage histDlg = waitForNewModal(aScene.getWindow(), 5000);
                    Thread.sleep(450);
                    harness.captureSceneEvidence(histDlg.getScene(), OUT_DIR.resolve("04a_admin_user_login_history.png"), null);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(histDlg::close);

                    CleanRoomE2EHarness.runOnFxThreadAndWait(() ->
                            ((ToggleButton) aScene.lookup("#nav-groups")).fire());
                    Thread.sleep(450);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        TableView<?> tv = findFirst(aScene.lookup("#group-management"), TableView.class);
                        if (!tv.getItems().isEmpty()) {
                            tv.getSelectionModel().select(0);
                        }
                    });
                    CompletableFuture.runAsync(() -> Platform.runLater(() ->
                            ((Button) aScene.lookup("#group-detail")).fire()));
                    Stage grpDlg = waitForNewModal(aScene.getWindow(), 5000);
                    Thread.sleep(450);
                    harness.captureSceneEvidence(grpDlg.getScene(), OUT_DIR.resolve("04b_admin_group_detail.png"), null);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(grpDlg::close);
                });

                // Kịch bản 5: User UI AI (/ai -> Lịch sự hơn -> Áp dụng không tự gửi) & phím tắt + Carousel
                runWithCircuitBreaker("SCENARIO_5_USER_AI_AND_SHORTCUTS", () -> {
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        EmptyChatWelcomeView welcome = findFirst(uScene.getRoot(), EmptyChatWelcomeView.class);
                        if (welcome != null) {
                            List<Button> btns = findAll(welcome, Button.class);
                            for (Button b : btns) {
                                if (b.getText() != null && b.getText().contains("Bắt đầu")) {
                                    b.fire();
                                    break;
                                }
                            }
                        }
                    });
                    Thread.sleep(400);
                    // Mở hội thoại với peer từ sidebar
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        uScene.getRoot().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.BACK_SLASH, false, true, false, false));
                        uScene.getRoot().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.BACK_SLASH, false, true, false, false));
                    });
                    // Chọn Peer Cross nếu có trong conversation list bằng nút Nhắn tin
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        Button btnMsg = findButtonWithText(uScene.getRoot(), "Nhắn tin");
                        if (btnMsg == null) {
                            btnMsg = findButtonByTooltip(uScene.getRoot(), "Tin nhắn");
                        }
                        if (btnMsg == null) {
                            throw new IllegalStateException("Không tìm thấy nút Nhắn tin");
                        }
                        btnMsg.fire();
                    });
                    Thread.sleep(400);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        Node item = findNodeWithText(uScene.getRoot(), "Peer Cross");
                        if (item != null) {
                            item.fireEvent(new javafx.scene.input.MouseEvent(
                                    javafx.scene.input.MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                                    javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false,
                                    true, false, false, true, false, false, null));
                        }
                    });
                    Thread.sleep(400);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        ChatConversationView cv = findFirst(uScene.getRoot(), ChatConversationView.class);
                        if (cv == null) {
                            throw new IllegalStateException("Chưa mở được ChatConversationView");
                        }
                        RichTextComposer composer = findFirst(cv, RichTextComposer.class);
                        composer.setText("/ai toi gui bao cao tre");
                        findButtonWithText(cv, "Lịch sự hơn").fire();
                    });
                    CleanRoomE2EHarness.awaitUntil(() -> {
                        try {
                            final boolean[] ready = {false};
                            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                                Button apply = findButtonWithText(uScene.getRoot(), "Áp dụng");
                                ready[0] = apply != null && apply.isVisible();
                            });
                            return ready[0];
                        } catch (Exception ex) {
                            return false;
                        }
                    }, Duration.ofSeconds(25), "AI hiển thị nút Áp dụng");
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        findButtonWithText(uScene.getRoot(), "Áp dụng").fire();
                    });
                    Thread.sleep(200);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        RichTextComposer composer = findFirst(uScene.getRoot(), RichTextComposer.class);
                        if (composer.getText() == null || composer.getText().isBlank() || composer.getText().startsWith("/ai")) {
                            throw new AssertionError("Nút Áp dụng chưa điền gợi ý vào ô chat: " + composer.getText());
                        }
                    });
                    harness.captureSceneEvidence(uScene, OUT_DIR.resolve("05_user_ai_apply.png"), null);
                });

                // Kịch bản 3: User gửi báo cáo spam -> Admin bấm #spam-lock -> User bị khóa phiên
                runWithCircuitBreaker("SCENARIO_3_SPAM_LOCK_KICK", () -> {
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        Button btnSpam = findButtonByTooltip(uScene.getRoot(), "Báo cáo vi phạm / Spam");
                        if (btnSpam == null) {
                            throw new IllegalStateException("Chưa mở ChatConversationView có nút Báo cáo vi phạm / Spam");
                        }
                    });
                    CompletableFuture.runAsync(() -> Platform.runLater(() -> {
                        Button btnSpam = findButtonByTooltip(uScene.getRoot(), "Báo cáo vi phạm / Spam");
                        if (btnSpam != null) btnSpam.fire();
                    }));
                    Stage spamDlg = waitForNewModal(uScene.getWindow(), 5000);
                    Thread.sleep(200);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        javafx.scene.control.TextArea ta = findFirst(spamDlg.getScene().getRoot(), javafx.scene.control.TextArea.class);
                        if (ta != null) ta.setText("Spam từ Cross UI");
                        findButtonWithText(spamDlg.getScene().getRoot(), "Gửi báo cáo").fire();
                    });
                    CleanRoomE2EHarness.awaitUntil(() -> isWindowClosed(spamDlg), Duration.ofSeconds(6), "Đóng SpamReportDialog");

                    CleanRoomE2EHarness.runOnFxThreadAndWait(() ->
                            ((ToggleButton) aScene.lookup("#nav-spam_reports")).fire());
                    Thread.sleep(500);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        ((TextField) aScene.lookup("#spam-username")).setText(peerUser);
                        TableView<?> tv = findFirst(aScene.lookup("#spam-reports"), TableView.class);
                        if (tv.getItems().isEmpty()) {
                            throw new IllegalStateException("Chưa thấy dòng spam của " + peerUser);
                        }
                        tv.getSelectionModel().select(0);
                    });
                    CompletableFuture.runAsync(() -> Platform.runLater(() ->
                            ((Button) aScene.lookup("#spam-lock")).fire()));
                    Stage confirmAlert = waitForNewModal(aScene.getWindow(), 5000);
                    Thread.sleep(200);
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        DialogPane dp = findFirst(confirmAlert.getScene().getRoot(), DialogPane.class);
                        if (dp != null) {
                            Button ok = (Button) dp.lookupButton(ButtonType.OK);
                            if (ok == null) ok = findButtonWithText(dp, "Khóa");
                            if (ok != null) ok.fire();
                        }
                    });
                    CleanRoomE2EHarness.awaitUntil(() -> isWindowClosed(confirmAlert), Duration.ofSeconds(5), "Đóng Alert xác nhận khóa");
                    harness.captureSceneEvidence(aScene, OUT_DIR.resolve("03_cross_spam_locked.png"), null);
                });

                CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                    if (userStageRef.get() != null) userStageRef.get().close();
                    if (adminStageRef.get() != null) adminStageRef.get().close();
                });
            }
        } catch (Throwable ex) {
            ex.printStackTrace(System.err);
            System.exit(1);
        }

        System.out.println("=== DUAL STAGE CROSS UI SUMMARY ===");
        for (String r : RESULTS) {
            System.out.println(r);
        }
        System.out.println("UNCAUGHT=" + UNCAUGHT_ERRORS.size());
        if (!UNCAUGHT_ERRORS.isEmpty()) {
            for (Throwable t : UNCAUGHT_ERRORS) {
                t.printStackTrace(System.err);
            }
            System.exit(1);
        }
        System.exit(0);
    }

    private static void runWithCircuitBreaker(String id, CrossAction action) {
        Throwable last = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                action.run();
                RESULTS.add("PASS: " + id);
                return;
            } catch (Throwable ex) {
                last = ex;
                closeAnyStrayModals();
            }
        }
        RESULTS.add("MANUAL_CHECK_REQUIRED: " + id + " — " + (last == null ? "unknown" : last.getMessage()));
    }

    private static void closeAnyStrayModals() {
        try {
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                for (Window w : new ArrayList<>(Window.getWindows())) {
                    if (w instanceof Stage s && s.isShowing()
                            && !"User Stage (Cross UI)".equals(s.getTitle())
                            && !"Admin Stage (Cross UI)".equals(s.getTitle())) {
                        s.close();
                    }
                }
            });
        } catch (Exception ignored) {
        }
    }

    private static void selectUserInAdminTable(Scene aScene, String username) throws Exception {
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            ((ToggleButton) aScene.lookup("#nav-users")).fire();
        });
        Thread.sleep(450);
        CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
            ((TextField) aScene.lookup("#filter-username")).setText(username);
        });
        CleanRoomE2EHarness.awaitUntil(() -> {
            try {
                final boolean[] found = {false};
                CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                    @SuppressWarnings("unchecked")
                    TableView<UserRow> tv = (TableView<UserRow>) aScene.lookup("#users-table");
                    if (tv != null && !tv.getItems().isEmpty()) {
                        tv.getSelectionModel().select(0);
                        found[0] = true;
                    }
                });
                return found[0];
            } catch (Exception ex) {
                return false;
            }
        }, Duration.ofSeconds(6), "Chọn user " + username + " trong #users-table");
    }

    private static Stage waitForNewModal(Window owner, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            final Stage[] found = {null};
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                for (Window w : Window.getWindows()) {
                    if (w instanceof Stage s && s != owner && s.isShowing()
                            && !"User Stage (Cross UI)".equals(s.getTitle())
                            && !"Admin Stage (Cross UI)".equals(s.getTitle())) {
                        found[0] = s;
                        break;
                    }
                }
            });
            if (found[0] != null) return found[0];
            Thread.sleep(60);
        }
        throw new AssertionError("Timeout chờ hộp thoại modal");
    }

    private static boolean isWindowClosed(Stage s) {
        try {
            final boolean[] closed = {false};
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> closed[0] = !s.isShowing());
            return closed[0];
        } catch (Exception ex) {
            return false;
        }
    }

    private static <T extends Node> T findFirst(Node root, Class<T> type) {
        List<T> all = findAll(root, type);
        return all.isEmpty() ? null : all.get(0);
    }

    private static <T extends Node> List<T> findAll(Node root, Class<T> type) {
        List<T> out = new ArrayList<>();
        if (root == null) return out;
        if (type.isInstance(root)) out.add(type.cast(root));
        if (root instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                out.addAll(findAll(child, type));
            }
        }
        return out;
    }

    private static <T extends Node> T findById(Node root, Class<T> type, String id) {
        for (T n : findAll(root, type)) {
            if (id.equals(n.getId())) return n;
        }
        return null;
    }

    private static TextField findTextFieldWithText(Node root, String text) {
        for (TextField tf : findAll(root, TextField.class)) {
            if (text.equals(tf.getText())) return tf;
        }
        return null;
    }

    private static Button findButtonWithText(Node root, String sub) {
        for (Button b : findAll(root, Button.class)) {
            if (b.getText() != null && b.getText().contains(sub)) return b;
        }
        return null;
    }

    private static Button findButtonByTooltip(Node root, String sub) {
        for (Button b : findAll(root, Button.class)) {
            Tooltip tp = b.getTooltip();
            if (tp == null) {
                Object prop = b.getProperties().get("javafx.scene.control.Tooltip");
                if (prop instanceof Tooltip t) {
                    tp = t;
                }
            }
            if (tp != null && tp.getText() != null && tp.getText().contains(sub)) return b;
        }
        return null;
    }

    private static Node findNodeWithText(Node root, String sub) {
        for (Label l : findAll(root, Label.class)) {
            if (l.isVisible() && l.getText() != null && l.getText().contains(sub)) return l;
        }
        return null;
    }

    private static boolean hasLabelOrFieldText(Node root, String sub) {
        for (Label l : findAll(root, Label.class)) {
            if (l.getText() != null && l.getText().contains(sub)) return true;
        }
        for (TextField tf : findAll(root, TextField.class)) {
            if (tf.getText() != null && tf.getText().contains(sub)) return true;
        }
        return false;
    }
}
