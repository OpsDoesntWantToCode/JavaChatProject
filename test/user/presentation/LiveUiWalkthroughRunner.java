package user.presentation;

import user.network.UserServiceClient;
import user.network.UserSocketClient;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import shared.ClientConfig;
import shared.dto.FriendRequestDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UserDTO;

/**
 * Interactive end-to-end UI walkthrough runner against the real running TCP Server & PostgreSQL DB.
 * Launches the live UserLoginApp Stage and manually exercises every screen, dialog, drawer,
 * rich messaging flow, and Light/Dark theme switch while capturing real screenshots & checking layout bounds.
 */
public final class LiveUiWalkthroughRunner {
    private static final Path OUT_DIR = Path.of(
            System.getProperty("walkthrough.out.dir", "target/live-walkthrough"));
    private static final String PASS = "QaTest@2026";
    private static final String ALICE_USER = "qa_ui_alice";
    private static final String BOB_USER = "qa_ui_bob";

    private static final List<Throwable> UNCAUGHT_ERRORS = new CopyOnWriteArrayList<>();
    private static final List<String> AUDIT_NOTES = new CopyOnWriteArrayList<>();

    public static void main(String[] args) throws Exception {
        Files.createDirectories(OUT_DIR);
        System.setProperty("prism.lcdtext", "true");
        System.setProperty("prism.text", "native");

        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            UNCAUGHT_ERRORS.add(e);
            System.err.println("[UNCAUGHT:" + t.getName() + "] " + e);
        });

        CountDownLatch fxStarted = new CountDownLatch(1);
        Platform.startup(() -> {
            Thread.currentThread().setUncaughtExceptionHandler((t, e) -> {
                UNCAUGHT_ERRORS.add(e);
                System.err.println("[FX-UNCAUGHT] " + e);
            });
            Platform.setImplicitExit(false);
            fxStarted.countDown();
        });
        fxStarted.await(15, TimeUnit.SECONDS);

        UserLoginApp app = new UserLoginApp();
        Stage primaryStage = callFx(() -> {
            JavaFXTheme.applySavedTheme(null);
            Stage st = new Stage();
            app.start(st);
            return st;
        });

        // Ensure Peer Bob exists and stays logged in cleanly via a headless client
        UserSocketClient bobSocket = new UserSocketClient(ClientConfig.load());
        UserServiceClient bobApi = new UserServiceClient(bobSocket);
        try {
            UserDTO bob = ensureRegisteredAndLoggedIn(bobApi, BOB_USER, "Lê Minh Khoa", "bob.qa@javachat.local");
            System.out.println("[LIVE] Peer logged in: @" + bob.username() + " (id=" + bob.id() + ")");

            runAllScreens(primaryStage, bobApi, bob);
        } catch (Throwable ex) {
            UNCAUGHT_ERRORS.add(ex);
            ex.printStackTrace(System.err);
        } finally {
            try {
                bobApi.logout().get(3, TimeUnit.SECONDS);
            } catch (Exception ignored) {
            }
            bobSocket.close();
            Platform.runLater(() -> {
                for (Window w : new ArrayList<>(Window.getWindows())) {
                    if (w instanceof Stage s && s != primaryStage && s.isShowing()) {
                        s.close();
                    }
                }
            });
            Thread.sleep(150);
            Platform.runLater(() -> {
                try {
                    app.stop();
                } catch (Exception ignored) {
                }
                primaryStage.close();
                Platform.exit();
            });
            Thread.sleep(300);
        }

        System.out.println("=== WALKTHROUGH SUMMARY ===");
        System.out.println("Uncaught exceptions: " + UNCAUGHT_ERRORS.size());
        for (Throwable t : UNCAUGHT_ERRORS) {
            t.printStackTrace(System.out);
        }
        System.out.println("Audit findings (" + AUDIT_NOTES.size() + "):");
        for (String note : AUDIT_NOTES) {
            System.out.println(" - " + note);
        }
        if (!UNCAUGHT_ERRORS.isEmpty()) {
            System.exit(1);
        }
        System.out.println("LIVE_WALKTHROUGH_OK");
        System.exit(0);
    }

    private static void runAllScreens(Stage stage, UserServiceClient bobApi, UserDTO bob) throws Exception {
        // Ensure light theme at start
        callFx(() -> {
            if (JavaFXTheme.isDarkMode()) {
                JavaFXTheme.toggleDarkMode(stage.getScene());
            }
            return null;
        });
        sleep(250);

        // 1. LOGIN VIEW (Light Mode)
        auditWindow("01_login_light", stage);
        captureScene("01_login_light.png", stage.getScene());

        // Test wrong password inline error banner (#e2e-login-error)
        callFx(() -> {
            TextField txtUser = findOne(stage.getScene().getRoot(), TextField.class,
                    tf -> !(tf instanceof PasswordField) && tf.isVisible());
            PasswordField txtPass = findOne(stage.getScene().getRoot(), PasswordField.class, PasswordField::isVisible);
            Button btnLogin = findButtonByText(stage.getScene().getRoot(), "Đăng nhập");
            txtUser.setText(ALICE_USER);
            txtPass.setText("WrongPass!999");
            btnLogin.fire();
            return null;
        });
        waitUntil(8000, () -> callFx(() -> {
            Node err = stage.getScene().lookup("#e2e-login-error");
            return err instanceof Label lbl && lbl.isVisible() && lbl.getText() != null && !lbl.getText().isBlank();
        }));
        sleep(250);
        captureScene("01b_login_error_inline.png", stage.getScene());

        // 2. FORGOT PASSWORD VIEW
        callFx(() -> {
            javafx.scene.control.Hyperlink linkForgot = findOne(stage.getScene().getRoot(),
                    javafx.scene.control.Hyperlink.class,
                    l -> l.getText() != null && l.getText().contains("Quên mật khẩu"));
            linkForgot.fire();
            return null;
        });
        waitUntil(5000, () -> callFx(() -> stage.getScene().getRoot().lookupAll(".button").stream()
                .anyMatch(n -> n instanceof Button b && b.getText().contains("Gửi mật khẩu"))));
        sleep(300);

        // Test real server error feedback on unknown email/username
        callFx(() -> {
            TextField txtIdentity = findOne(stage.getScene().getRoot(), TextField.class, TextField::isVisible);
            Button btnSend = findButtonByText(stage.getScene().getRoot(), "Gửi mật khẩu ngẫu nhiên");
            txtIdentity.setText("nonexistent_qa_user_xyz@invalid.local");
            btnSend.fire();
            return null;
        });
        waitUntil(6000, () -> callFx(() -> stage.getScene().getRoot().lookupAll(".status-error").stream()
                .anyMatch(n -> n instanceof Label l && l.getText() != null && !l.getText().isBlank())));
        sleep(200);
        auditWindow("02_forgot_light", stage);
        captureScene("02_forgot_light.png", stage.getScene());

        // Back to Login
        callFx(() -> {
            javafx.scene.control.Hyperlink lblBack = findOne(stage.getScene().getRoot(),
                    javafx.scene.control.Hyperlink.class,
                    l -> l.getText() != null && l.getText().contains("Quay lại Đăng nhập"));
            lblBack.fire();
            return null;
        });
        waitUntil(5000, () -> callFx(() -> findOptionalButton(stage.getScene().getRoot(), "Đăng nhập").isPresent()));
        sleep(300);

        // 3. REGISTER VIEW
        callFx(() -> {
            javafx.scene.control.Hyperlink linkReg = findOne(stage.getScene().getRoot(),
                    javafx.scene.control.Hyperlink.class,
                    l -> l.getText() != null && l.getText().startsWith("Đăng ký"));
            linkReg.fire();
            return null;
        });
        waitUntil(5000, () -> callFx(() -> findOptionalButton(stage.getScene().getRoot(), "Đăng ký tài khoản").isPresent()));
        sleep(350);

        // Fill Register form & check password strength meter + gender combo
        boolean aliceAlreadyExists = tryCheckAliceExists();
        String previewUsername = aliceAlreadyExists ? ("qa_tmp_" + (System.currentTimeMillis() % 100000)) : ALICE_USER;
        callFx(() -> {
            Parent root = stage.getScene().getRoot();
            List<TextField> textFields = findAll(root, TextField.class,
                    tf -> tf.isVisible() && tf.getPromptText() != null);
            for (TextField tf : textFields) {
                String p = tf.getPromptText();
                if (p.contains("ten_dang_nhap") || p.contains("minh_tran")) tf.setText(previewUsername);
                else if (p.contains("Nhập họ tên")) tf.setText("Nguyễn Minh Anh");
                else if (p.contains("email@domain.com")) tf.setText(previewUsername + "@javachat.local");
                else if (p.contains("Địa chỉ")) tf.setText("Quận 1, TP. Hồ Chí Minh");
            }
            DatePicker dp = findOne(root, DatePicker.class, Node::isVisible);
            dp.setValue(LocalDate.of(2003, 8, 15));
            @SuppressWarnings("unchecked")
            ComboBox<String> cmb = findOne(root, ComboBox.class, Node::isVisible);
            cmb.getSelectionModel().select("Nữ");

            List<PasswordField> pfs = findAll(root, PasswordField.class, Node::isVisible);
            for (PasswordField pf : pfs) {
                pf.setText(PASS);
            }
            return null;
        });
        sleep(250);
        auditWindow("03_register_light", stage);
        captureScene("03_register_light.png", stage.getScene());

        if (!aliceAlreadyExists) {
            callFx(() -> {
                findButtonByText(stage.getScene().getRoot(), "Đăng ký tài khoản").fire();
                return null;
            });
            Stage regOkModal = waitForModalWindow(stage, 8000);
            sleep(200);
            dismissAlert(regOkModal);
            waitUntil(5000, () -> callFx(() -> findOptionalButton(stage.getScene().getRoot(), "Đăng nhập").isPresent()));
        } else {
            callFx(() -> {
                javafx.scene.control.Labeled lblLogin = findOne(stage.getScene().getRoot(),
                        javafx.scene.control.Labeled.class,
                        l -> l.getText() != null && l.getText().equals("Đăng nhập"));
                if (lblLogin instanceof javafx.scene.control.Hyperlink hl) {
                    hl.fire();
                } else {
                    fireMouseClick(lblLogin);
                }
                return null;
            });
            waitUntil(5000, () -> callFx(() -> findOptionalButton(stage.getScene().getRoot(), "Đăng nhập").isPresent()));
        }
        sleep(300);

        // 4. LOGIN AS ALICE -> WORKSPACE
        callFx(() -> {
            Parent root = stage.getScene().getRoot();
            TextField txtUser = findOne(root, TextField.class, tf -> !(tf instanceof PasswordField) && tf.isVisible());
            PasswordField txtPass = findOne(root, PasswordField.class, PasswordField::isVisible);
            txtUser.setText(ALICE_USER);
            txtPass.setText(PASS);
            findButtonByText(root, "Đăng nhập").fire();
            return null;
        });
        waitUntil(10000, () -> callFx(() -> stage.getScene().getRoot() instanceof UserMainWorkspace));
        sleep(700);
        auditWindow("04_workspace_initial", stage);
        captureScene("04_workspace_initial.png", stage.getScene());

        // 5. FRIENDS MANAGEMENT VIEW + REAL FRIEND REQUEST / ACCEPT
        callFx(() -> {
            Button btnFriends = findButtonByTooltip(stage.getScene().getRoot(), "Danh bạ & Bạn bè");
            btnFriends.fire();
            return null;
        });
        waitUntil(6000, () -> callFx(() -> findOptional(stage.getScene().getRoot(), FriendsManagementView.class, Node::isVisible).isPresent()));
        sleep(500);

        boolean alreadyFriends = bobApi.listFriends(null).get(5, TimeUnit.SECONDS).stream()
                .anyMatch(u -> ALICE_USER.equals(u.username()));
        if (!alreadyFriends) {
            callFx(() -> {
                FriendsManagementView fv = findOne(stage.getScene().getRoot(), FriendsManagementView.class, Node::isVisible);
                findButtonByText(fv, "Thêm bạn mới").fire();
                return null;
            });
            sleep(250);
            callFx(() -> {
                FriendsManagementView fv = findOne(stage.getScene().getRoot(), FriendsManagementView.class, Node::isVisible);
                TextField tf = findOne(fv, TextField.class, Node::isVisible);
                tf.setText(BOB_USER);
                return null;
            });
            waitUntil(6000, () -> callFx(() -> findOptionalButton(stage.getScene().getRoot(), "Kết bạn").isPresent()));
            callFx(() -> {
                findButtonByText(stage.getScene().getRoot(), "Kết bạn").fire();
                return null;
            });
            waitUntil(6000, () -> {
                List<FriendRequestDTO> reqs = bobApi.listFriendRequests(null).join();
                return reqs.stream().anyMatch(r -> ALICE_USER.equals(r.senderUsername()));
            });
            List<FriendRequestDTO> reqs = bobApi.listFriendRequests(null).get(5, TimeUnit.SECONDS);
            for (FriendRequestDTO req : reqs) {
                if (ALICE_USER.equals(req.senderUsername())) {
                    bobApi.respondFriendRequest(req.requestId(), true).get(5, TimeUnit.SECONDS);
                }
            }
            sleep(400);
        }

        // Visit tabs in FriendsManagementView
        callFx(() -> {
            FriendsManagementView fv = findOne(stage.getScene().getRoot(), FriendsManagementView.class, Node::isVisible);
            fv.refreshAll();
            return null;
        });
        sleep(500);
        callFx(() -> {
            FriendsManagementView fv = findOne(stage.getScene().getRoot(), FriendsManagementView.class, Node::isVisible);
            findButtonByText(fv, "Tất cả bạn bè").fire();
            return null;
        });
        waitUntil(8000, () -> callFx(() -> findOptionalButton(stage.getScene().getRoot(), "Nhắn tin").isPresent()));
        sleep(300);
        auditWindow("05_friends_light", stage);
        captureScene("05_friends_light.png", stage.getScene());

        // Open Direct Chat with Bob
        callFx(() -> {
            findButtonByText(stage.getScene().getRoot(), "Nhắn tin").fire();
            return null;
        });
        waitUntil(6000, () -> callFx(() -> findOptional(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible).isPresent()));
        sleep(400);

        // Have Bob send a real incoming markdown DM if conversation has no messages from Bob yet
        UserDTO aliceUser = bobApi.listFriends(null).get(5, TimeUnit.SECONDS).stream()
                .filter(u -> ALICE_USER.equals(u.username())).findFirst().orElseThrow();
        bobApi.sendDirectMessage(aliceUser.id(), "Chào Minh Anh! Tối nay **20:00** họp nhóm tại `meet.google.com` nha ☕").get(5, TimeUnit.SECONDS);
        waitUntil(6000, () -> callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            @SuppressWarnings("unchecked")
            ListView<ChatConversationView.MessageItem> lv = findOne(cv, ListView.class, Node::isVisible);
            return lv.getItems().stream().anyMatch(m -> !m.isOutgoing() && m.getContent().contains("Chào Minh Anh"));
        }));
        sleep(250);

        // 6. EMOJI PICKER POPOVER + JUMBO EMOJI + REPLY + PASTE PNG IMAGE IN DM
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            findButtonByText(cv, "Emoji").fire();
            return null;
        });
        waitUntil(4000, () -> callFx(() -> Window.getWindows().stream().anyMatch(w -> w instanceof PopupWindow && w.isShowing())));
        sleep(250);
        PopupWindow emojiWin = callFx(() -> Window.getWindows().stream()
                .filter(w -> w instanceof PopupWindow && w.isShowing())
                .map(w -> (PopupWindow) w)
                .findFirst().orElse(null));
        if (emojiWin != null && emojiWin.getScene() != null) {
            auditScene("06_emoji_picker", emojiWin.getScene(), 368, 360);
            captureScene("06_emoji_picker.png", emojiWin.getScene());
            callFx(() -> {
                Button btnEmojiChar = findAll(emojiWin.getScene().getRoot(), Button.class,
                        b -> b.getText() != null && !b.getText().isBlank() && b.getStyleClass().contains("emoji-cell-btn"))
                        .stream().findFirst().orElse(null);
                if (btnEmojiChar != null) btnEmojiChar.fire();
                emojiWin.hide();
                return null;
            });
        }

        // Send jumbo emoji message
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            RichTextComposer input = findOne(cv, RichTextComposer.class, Node::isVisible);
            input.setText("☕✨");
            findButtonByText(cv, "Gửi").fire();
            return null;
        });
        sleep(400);

        // Trigger reply to Bob's last incoming message via visible/hover reply button or context menu, then attach PNG via Ctrl+V
        BufferedImage samplePng = createSampleDiagramPng();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(samplePng, "png", baos);
        Image fxSampleImg = new Image(new ByteArrayInputStream(baos.toByteArray()));
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            Button hoverReply = findAll(cv, Button.class, b -> b.getStyleClass().contains("hover-reply-btn"))
                    .stream()
                    .filter(b -> b.getParent() != null && b.getParent().getParent() instanceof javafx.scene.control.ListCell<?> lc && lc.getItem() != null)
                    .findFirst().orElse(null);
            if (hoverReply == null) {
                hoverReply = findAll(cv, Button.class, b -> b.getStyleClass().contains("hover-reply-btn"))
                        .stream().findFirst().orElse(null);
            }
            if (hoverReply != null) {
                hoverReply.fire();
            }
            ClipboardContent cc = new ClipboardContent();
            cc.putImage(fxSampleImg);
            Clipboard.getSystemClipboard().setContent(cc);

            RichTextComposer input = findOne(cv, RichTextComposer.class, Node::isVisible);
            input.setText("Ok **chốt kèo** nhé cậu! Mình đính kèm mockup Mây & Chàm:");
            KeyEvent ctrlV = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.V, false, true, false, false);
            input.fireEvent(ctrlV);
            return null;
        });
        waitUntil(6000, () -> callFx(() -> {
            Node bar = stage.getScene().getRoot().lookup(".image-preview-bar");
            return bar != null && bar.isVisible();
        }));
        sleep(200);
        captureScene("07a_dm_composer_reply_image_preview.png", stage.getScene());

        // Send reply + image message!
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            findButtonByText(cv, "Gửi").fire();
            return null;
        });
        waitUntil(8000, () -> callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            @SuppressWarnings("unchecked")
            ListView<ChatConversationView.MessageItem> lv = findOne(cv, ListView.class, Node::isVisible);
            return lv.getItems().stream().anyMatch(m -> m.getRich().hasImage() && m.getRich().hasReply());
        }));
        sleep(400);
        auditWindow("07_dm_chat_light", stage);
        captureScene("07_dm_chat_light.png", stage.getScene());

        // 7. CLICK INLINE IMAGE -> IMAGE LIGHTBOX DIALOG
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            Node imgWrap = findAll(cv, Node.class, n -> n.getStyle() != null && n.getStyle().contains("-fx-cursor: hand")
                    && n instanceof javafx.scene.layout.StackPane sp
                    && sp.getChildren().stream().anyMatch(c -> c instanceof javafx.scene.image.ImageView))
                    .stream().reduce((a, b) -> b).orElse(null);
            if (imgWrap != null) {
                fireMouseClick(imgWrap);
            }
            return null;
        });
        Stage lightboxStage = waitForModalWindow(stage, 5000);
        sleep(300);
        auditWindow("08_lightbox_light", lightboxStage);
        captureScene("08_lightbox_light.png", lightboxStage.getScene());
        callFx(() -> {
            lightboxStage.close();
            return null;
        });
        sleep(250);

        // 8. INTERNAL SEARCH BAR + DIRECT RIGHT DRAWER (SHARED MEDIA)
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            findButtonByTooltip(cv, "Tìm kiếm trong cuộc trò chuyện").fire();
            return null;
        });
        sleep(200);
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            TextField searchField = findOne(cv, TextField.class,
                    tf -> tf.isVisible() && tf.getPromptText() != null && tf.getPromptText().contains("Tìm tin nhắn"));
            searchField.setText("chốt kèo");
            return null;
        });
        sleep(300);
        captureScene("08b_dm_internal_search.png", stage.getScene());
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, LiveUiWalkthroughRunner::isTreeVisible);
            findButtonByTooltip(cv, "Đóng tìm kiếm (Esc)").fire();
            if (findOptional(stage.getScene().getRoot(), UserDirectDrawer.class, LiveUiWalkthroughRunner::isTreeVisible).isEmpty()) {
                findButtonByTooltip(cv, "Thông tin chi tiết hội thoại").fire();
            }
            return null;
        });
        waitUntil(5000, () -> callFx(() -> findOptional(stage.getScene().getRoot(), UserDirectDrawer.class, LiveUiWalkthroughRunner::isTreeVisible).isPresent()));
        sleep(350);
        auditWindow("09_direct_drawer_light", stage);
        captureScene("09_direct_drawer_light.png", stage.getScene());

        // 9. GLOBAL SEARCH DIALOG (Ctrl+K)
        CompletableFuture.runAsync(() -> Platform.runLater(() -> {
            KeyEvent ctrlK = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.K, false, true, false, false);
            stage.getScene().getRoot().fireEvent(ctrlK);
        }));
        Stage globalSearchStage = waitForModalWindow(stage, 5000);
        sleep(250);
        callFx(() -> {
            TextField tf = findOne(globalSearchStage.getScene().getRoot(), TextField.class, Node::isVisible);
            tf.setText("chốt kèo");
            return null;
        });
        sleep(700);
        auditWindow("10_global_search_light", globalSearchStage);
        captureScene("10_global_search_light.png", globalSearchStage.getScene());
        callFx(() -> {
            globalSearchStage.close();
            return null;
        });
        sleep(250);

        // 10. CREATE GROUP DIALOG -> GROUP CHAT -> GROUP MANAGEMENT DRAWER -> MEMBER ADD -> SPAM REPORT
        CompletableFuture.runAsync(() -> Platform.runLater(() -> {
            findButtonByTooltip(stage.getScene().getRoot(), "Tạo nhóm trò chuyện mới").fire();
        }));
        Stage groupCreateStage = waitForModalWindow(stage, 5000);
        sleep(250);
        // Submit Group creation! (Check the member CheckBox inside ListView, skipping the E2EE toggle CheckBox)
        callFx(() -> {
            Parent root = groupCreateStage.getScene().getRoot();
            TextField txtGroupName = findOne(root, TextField.class, Node::isVisible);
            txtGroupName.setText("Nhóm QA Mây Chàm");
            CheckBox memberChk = findAll(root, CheckBox.class,
                    c -> c.isVisible() && (c.getText() == null || c.getText().isBlank()))
                    .stream().findFirst().orElse(null);
            if (memberChk != null && !memberChk.isSelected()) {
                memberChk.setSelected(true);
            }
            return null;
        });
        sleep(200);
        auditWindow("11_group_create_light", groupCreateStage);
        captureScene("11_group_create_light.png", groupCreateStage.getScene());

        // Submit Group creation!
        callFx(() -> {
            Button btnCreate = findButtonByText(groupCreateStage.getScene().getRoot(), "Tạo nhóm");
            if (btnCreate.isDisabled()) {
                throw new IllegalStateException("btnCreate stayed disabled after selecting member!");
            }
            btnCreate.fire();
            return null;
        });
        waitUntil(8000, () -> !callFx(groupCreateStage::isShowing));
        sleep(400);

        // Send AES-GCM Group message & open Group Drawer
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            RichTextComposer input = findOne(cv, RichTextComposer.class, Node::isVisible);
            input.setText("Kiểm thử **nhóm chat AES-GCM** trên Mây & Chàm 🔒✨");
            findButtonByText(cv, "Gửi").fire();
            return null;
        });
        sleep(450);
        callFx(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, LiveUiWalkthroughRunner::isTreeVisible);
            if (findOptional(stage.getScene().getRoot(), GroupManagementDrawer.class, LiveUiWalkthroughRunner::isTreeVisible).isEmpty()) {
                findButtonByTooltip(cv, "Thông tin chi tiết hội thoại").fire();
            }
            return null;
        });
        waitUntil(5000, () -> callFx(() -> findOptional(stage.getScene().getRoot(), GroupManagementDrawer.class, LiveUiWalkthroughRunner::isTreeVisible).isPresent()));
        sleep(400);
        auditWindow("12_group_chat_and_drawer_light", stage);
        captureScene("12_group_chat_and_drawer_light.png", stage.getScene());

        // Open MemberAddDialog from GroupManagementDrawer
        CompletableFuture.runAsync(() -> Platform.runLater(() -> {
            GroupManagementDrawer gd = findOne(stage.getScene().getRoot(), GroupManagementDrawer.class, LiveUiWalkthroughRunner::isTreeVisible);
            findButtonByText(gd, "+ Thêm").fire();
        }));
        Stage memberAddStage = waitForModalWindow(stage, 5000);
        sleep(250);
        auditWindow("13_member_add_light", memberAddStage);
        captureScene("13_member_add_light.png", memberAddStage.getScene());
        callFx(() -> {
            memberAddStage.close();
            return null;
        });
        sleep(250);

        // Switch back to Direct chat and open SpamReportDialog
        callFx(() -> {
            findButtonByTooltip(stage.getScene().getRoot(), "Danh bạ & Bạn bè").fire();
            return null;
        });
        waitUntil(5000, () -> callFx(() -> findOptionalButton(stage.getScene().getRoot(), "Nhắn tin").isPresent()));
        callFx(() -> {
            findButtonByText(stage.getScene().getRoot(), "Nhắn tin").fire();
            return null;
        });
        waitUntil(5000, () -> callFx(() -> findOptional(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible).isPresent()));
        sleep(300);

        CompletableFuture.runAsync(() -> Platform.runLater(() -> {
            ChatConversationView cv = findOne(stage.getScene().getRoot(), ChatConversationView.class, Node::isVisible);
            findButtonByTooltip(cv, "Báo cáo vi phạm").fire();
        }));
        Stage spamStage = waitForModalWindow(stage, 5000);
        sleep(250);
        auditWindow("14_spam_report_light", spamStage);
        captureScene("14_spam_report_light.png", spamStage.getScene());
        callFx(() -> {
            spamStage.close();
            return null;
        });
        sleep(250);

        // 11. SETTINGS DIALOG + LIVE DARK MODE SWITCH ("Chạng Vạng")
        CompletableFuture.runAsync(() -> Platform.runLater(() -> {
            findButtonByTooltip(stage.getScene().getRoot(), "Cài đặt hệ thống").fire();
        }));
        Stage settingsStage = waitForModalWindow(stage, 5000);
        sleep(300);

        // Switch through tabs in UserSettingsDialog & switch theme to Dark
        for (String tabName : List.of("Bảo mật & Mật khẩu", "Giao diện & Chủ đề")) {
            callFx(() -> {
                findButtonByText(settingsStage.getScene().getRoot(), tabName).fire();
                return null;
            });
            sleep(250);
        }
        callFx(() -> {
            Node darkCard = findOne(settingsStage.getScene().getRoot(), Node.class, n -> n.getStyleClass().contains("theme-card-item")
                    && !findAll(n, Label.class, l -> l.getText() != null && l.getText().contains("Chạng Vạng")).isEmpty());
            fireMouseClick(darkCard);
            return null;
        });
        sleep(300);
        auditWindow("15_settings_appearance_dark", settingsStage);
        captureScene("15_settings_appearance_dark.png", settingsStage.getScene());
        callFx(() -> {
            settingsStage.close();
            return null;
        });
        sleep(350);

        // Verify live Workspace in Dark mode right after Settings switched it!
        auditWindow("16_workspace_dark_after_settings", stage);
        captureScene("16_workspace_dark_after_settings.png", stage.getScene());

        // Toggle back to Light mode ("Mây & Chàm") via nav button
        callFx(() -> {
            findButtonByTooltip(stage.getScene().getRoot(), "Chuyển chế độ Sáng / Tối").fire();
            return null;
        });
        sleep(300);
        auditWindow("17_workspace_restored_light", stage);
        captureScene("17_workspace_restored_light.png", stage.getScene());

        // 12. LOGOUT -> RETURN TO LOGIN
        callFx(() -> {
            findButtonByTooltip(stage.getScene().getRoot(), "Đăng xuất tài khoản").fire();
            return null;
        });
        waitUntil(6000, () -> callFx(() -> findOptionalButton(stage.getScene().getRoot(), "Đăng nhập").isPresent()));
        sleep(300);
        captureScene("18_after_logout_login.png", stage.getScene());
    }

    private static UserDTO ensureRegisteredAndLoggedIn(UserServiceClient api, String username, String fullName, String email)
            throws Exception {
        try {
            return api.login(username, PASS).get(5, TimeUnit.SECONDS);
        } catch (Exception loginEx) {
            api.register(new RegisterRequestDTO(username, fullName, "Hà Nội", "2002-05-20", "MALE", email, PASS))
                    .get(5, TimeUnit.SECONDS);
            return api.login(username, PASS).get(5, TimeUnit.SECONDS);
        }
    }

    private static boolean tryCheckAliceExists() {
        try (UserSocketClient s = new UserSocketClient(ClientConfig.load())) {
            UserServiceClient c = new UserServiceClient(s);
            c.login(ALICE_USER, PASS).get(5, TimeUnit.SECONDS);
            c.logout().get(3, TimeUnit.SECONDS);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private static void auditWindow(String label, Stage stage) throws Exception {
        auditScene(label, stage.getScene(), stage.getWidth(), stage.getHeight());
    }

    private static void auditScene(String label, Scene scene, double maxW, double maxH) throws Exception {
        callFx(() -> {
            Parent root = scene.getRoot();
            root.applyCss();
            root.layout();
            Bounds b = root.getLayoutBounds();
            if (b.getWidth() > maxW + 3 || b.getHeight() > maxH + 3) {
                AUDIT_NOTES.add(label + ": root overflows container ("
                        + Math.round(b.getWidth()) + "x" + Math.round(b.getHeight())
                        + " > " + Math.round(maxW) + "x" + Math.round(maxH) + ")");
            }
            // Check genuinely visible buttons in tree for clipping/truncation
            for (Button btn : findAll(root, Button.class, LiveUiWalkthroughRunner::isTreeVisible)) {
                String txt = btn.getText();
                if (txt == null || txt.isBlank()) continue;
                Bounds bb = btn.getLayoutBounds();
                if (bb.getWidth() > 0 && btn.prefWidth(-1) > bb.getWidth() + 10) {
                    AUDIT_NOTES.add(label + ": button possibly clipped: '" + txt + "' actualW="
                            + Math.round(bb.getWidth()) + " prefW=" + Math.round(btn.prefWidth(-1)));
                }
            }
            return null;
        });
    }

    private static boolean isTreeVisible(Node node) {
        Node cur = node;
        while (cur != null) {
            if (!cur.isVisible() || !cur.isManaged()) {
                return false;
            }
            cur = cur.getParent();
        }
        return true;
    }

    private static void dismissAlert(Stage alertStage) throws Exception {
        callFx(() -> {
            Parent root = alertStage.getScene().getRoot();
            Optional<Button> ok = findOptionalButton(root, "OK");
            if (ok.isPresent()) {
                ok.get().fire();
            } else {
                findOptional(root, DialogPane.class, n -> true).ifPresent(dp -> {
                    dp.getButtonTypes().stream().findFirst().ifPresent(bt -> {
                        Node n = dp.lookupButton(bt);
                        if (n instanceof Button b) b.fire();
                    });
                });
                if (alertStage.isShowing()) {
                    alertStage.close();
                }
            }
            return null;
        });
        waitUntil(5000, () -> !callFx(alertStage::isShowing));
    }

    private static Stage waitForModalWindow(Stage mainStage, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            Stage found = callFx(() -> Window.getWindows().stream()
                    .filter(w -> w instanceof Stage s && s != mainStage && s.isShowing())
                    .map(w -> (Stage) w)
                    .findFirst().orElse(null));
            if (found != null) {
                return found;
            }
            Thread.sleep(60);
        }
        throw new AssertionError("Timed out waiting for modal window");
    }

    private static void waitUntil(long timeoutMs, CheckedBooleanSupplier cond) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (cond.getAsBoolean()) {
                return;
            }
            Thread.sleep(60);
        }
        throw new AssertionError("Timed out waiting for condition after " + timeoutMs + "ms");
    }

    @FunctionalInterface
    private interface CheckedBooleanSupplier {
        boolean getAsBoolean() throws Exception;
    }

    private static void captureScene(String fileName, Scene scene) throws Exception {
        boolean resized = callFx(() -> {
            if (scene.getWindow() instanceof Stage s && s.getOwner() == null && s.getWidth() >= 1000) {
                javafx.geometry.Rectangle2D vb = javafx.stage.Screen.getPrimary().getVisualBounds();
                if (s.getWidth() >= vb.getWidth() - 1) {
                    return false;
                }
                s.setX(vb.getMinX());
                s.setY(vb.getMinY());
                s.setWidth(vb.getWidth());
                s.setHeight(vb.getHeight());
                return true;
            }
            return false;
        });
        if (resized) {
            Thread.sleep(600);
        }
        BufferedImage img = callFx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            WritableImage snap = scene.snapshot(null);
            int w = (int) snap.getWidth();
            int h = (int) snap.getHeight();
            BufferedImage bimg = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            PixelReader pr = snap.getPixelReader();
            int[] buf = new int[w * h];
            pr.getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), buf, 0, w);
            bimg.setRGB(0, 0, w, h, buf, 0, w);
            return bimg;
        });
        ImageIO.write(img, "png", OUT_DIR.resolve(fileName).toFile());
        System.out.println("[CAPTURED] " + fileName + " (" + img.getWidth() + "x" + img.getHeight() + ")");
    }

    private static BufferedImage createSampleDiagramPng() {
        BufferedImage img = new BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(new java.awt.Color(0xE9, 0xEE, 0xF5));
        g.fillRect(0, 0, 320, 180);
        g.setColor(new java.awt.Color(0x3B, 0x5B, 0xDB));
        g.fillRoundRect(20, 20, 280, 140, 20, 20);
        g.setColor(java.awt.Color.WHITE);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 18));
        g.drawString("MÂY & CHÀM", 95, 88);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 12));
        g.drawString("Live E2E Image Attachment", 82, 112);
        g.dispose();
        return img;
    }

    private static void fireMouseClick(Node node) {
        MouseEvent evt = new MouseEvent(
                MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, true, null);
        node.fireEvent(evt);
    }

    private static Button findButtonByText(Parent root, String substring) {
        return findOptionalButton(root, substring)
                .orElseThrow(() -> new IllegalStateException("Button not found matching: " + substring));
    }

    private static Optional<Button> findOptionalButton(Parent root, String substring) {
        return findAll(root, Button.class, b -> b.isVisible() && b.getText() != null && b.getText().contains(substring))
                .stream().findFirst();
    }

    private static Button findButtonByTooltip(Parent root, String tooltipSub) {
        return findAll(root, Button.class, b -> b.isVisible() && hasTooltipMatching(b, tooltipSub))
                .stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Tooltip button not found: " + tooltipSub));
    }

    private static boolean hasTooltipMatching(Node node, String tooltipSub) {
        if (node instanceof javafx.scene.control.Control c && c.getTooltip() != null
                && c.getTooltip().getText() != null && c.getTooltip().getText().contains(tooltipSub)) {
            return true;
        }
        for (Object val : node.getProperties().values()) {
            if (val instanceof Tooltip tp && tp.getText() != null && tp.getText().contains(tooltipSub)) {
                return true;
            }
        }
        return false;
    }

    private static <T extends Node> T findOne(Node root, Class<T> type, Predicate<T> pred) {
        return findOptional(root, type, pred)
                .orElseThrow(() -> new IllegalStateException("Node not found: " + type.getSimpleName()));
    }

    private static <T extends Node> Optional<T> findOptional(Node root, Class<T> type, Predicate<T> pred) {
        return findAll(root, type, pred).stream().findFirst();
    }

    private static <T extends Node> List<T> findAll(Node root, Class<T> type, Predicate<T> pred) {
        List<T> result = new ArrayList<>();
        collect(root, type, pred, result);
        return result;
    }

    private static <T extends Node> void collect(Node node, Class<T> type, Predicate<T> pred, List<T> out) {
        if (node == null) return;
        if (type.isInstance(node)) {
            T cast = type.cast(node);
            if (pred.test(cast)) {
                out.add(cast);
            }
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, type, pred, out);
            }
        }
    }

    private static <T> T callFx(java.util.concurrent.Callable<T> task) throws Exception {
        if (Platform.isFxApplicationThread()) {
            return task.call();
        }
        CompletableFuture<T> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                fut.complete(task.call());
            } catch (Throwable ex) {
                fut.completeExceptionally(ex);
            }
        });
        return fut.get(15, TimeUnit.SECONDS);
    }

    private static void sleep(long ms) throws InterruptedException {
        Thread.sleep(ms);
    }
}
