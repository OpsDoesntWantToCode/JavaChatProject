package user.presentation;

import user.network.UserServiceClient;
import user.network.UserSocketClient;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import shared.ClientConfig;
import shared.dto.DirectConversationSummaryDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.GlobalSearchHitDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.UserDTO;
import user.presentation.ChatConversationView.MessageDeliveryStatus;
import user.presentation.ChatConversationView.MessageItem;
import user.presentation.ChatConversationView.SharedMediaItem;
import user.presentation.RichMessageCodec.ImagePayload;
import user.presentation.RichMessageCodec.ReplyRef;
import user.presentation.RichMessageCodec.RichMessage;
import user.presentation.UserUiModel.ConversationKey;
import user.presentation.UserUiModel.ConversationSummary;

/**
 * Tiện ích chụp ảnh toàn bộ màn hình User UI (Light & Dark) để kiểm tra lỗi màu, font, tràn khung.
 */
public final class UiVisualSnapshotRunner {
    private static final Path OUT_DIR = Path.of(
            System.getProperty("snapshot.out.dir", "target/ui-snapshots"));

    public static void main(String[] args) throws Exception {
        System.setProperty("prism.lcdtext", "true");
        Files.createDirectories(OUT_DIR);
        int originalTheme = JavaFXTheme.getCurrentThemeIndex();
        double originalFont = JavaFXTheme.getCurrentFontSize();

        CountDownLatch started = new CountDownLatch(1);
        Platform.startup(started::countDown);
        started.await(5, TimeUnit.SECONDS);

        UserSocketClient socketClient = new UserSocketClient(ClientConfig.load());
        UserServiceClient api = new UserServiceClient(socketClient);
        UserDTO me = new UserDTO(1L, "tuanminh_2026", "Trần Nguyễn Tuấn Minh", "TP.HCM",
                "2005-01-01", "MALE", "tuanminh@student.fit.hcmus.edu.vn", "ACTIVE", "USER", true, null, null);
        UserDTO hai = new UserDTO(2L, "chihai_2026", "Lưu Chí Hải", "Quận 5, TP.HCM",
                "2005-02-02", "MALE", "chihai@student.fit.hcmus.edu.vn", "ACTIVE", "USER", true, null, null);
        UserDTO lan = new UserDTO(3L, "lananh_design", "Nguyễn Lan Anh", "Đà Nẵng",
                "2005-04-12", "FEMALE", "lananh@student.fit.hcmus.edu.vn", "ACTIVE", "USER", true, null, null);
        UserDTO khoa = new UserDTO(4L, "minhkhoa_be", "Phạm Minh Khoa", "Hà Nội",
                "2004-09-20", "MALE", "khoa@student.fit.hcmus.edu.vn", "ACTIVE", "USER", false, "2026-12-04T09:15:00Z", null);

        CountDownLatch done = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Throwable> failure = new java.util.concurrent.atomic.AtomicReference<>();
        Platform.runLater(() -> {
            try {
                // 1. Auth Views (Light, Inline Error, Dark)
                JavaFXTheme.applyThemeToScene(null, 0, 14.0);
                capture(new UserLoginView(api, () -> {}, () -> {}, u -> {}).getView(), 840, 560, 0, "01_login_light.png");
                UserLoginView loginErr = new UserLoginView(api, () -> {}, () -> {}, u -> {});
                loginErr.showInlineErrorForPreview("Tên đăng nhập hoặc mật khẩu không chính xác.");
                capture(loginErr.getView(), 840, 560, 0, "01_login_error_light.png");
                JavaFXTheme.applyThemeToScene(null, 1, 14.0);
                capture(new UserLoginView(api, () -> {}, () -> {}, u -> {}).getView(), 840, 560, 1, "01_login_dark.png");
                JavaFXTheme.applyThemeToScene(null, 0, 14.0);
                capture(new UserRegisterView(api, () -> {}).getView(), 780, 720, 0, "02_register_light.png");
                capture(new UserForgotPasswordView(api, () -> {}).getView(), 540, 520, 0, "03_forgot_light.png");

                // 2. Empty Welcome View
                capture(new EmptyChatWelcomeView(() -> {}), 720, 560, 0, "04_welcome_light.png");

                // 3. Full 4-column Floating Island Workspace (Light & Dark)
                captureFullWorkspace(api, socketClient, me, hai, lan, khoa, 0, "05_chat_light.png");
                captureFullWorkspace(api, socketClient, me, hai, lan, khoa, 1, "05_chat_dark.png");

                // 4. Friends Management View with mock online friends & pending requests (embedded single-nav mode)
                JavaFXTheme.applyThemeToScene(null, 0, 14.0);
                FriendsManagementView friends = new FriendsManagementView(null, api, u -> {}, u -> {}, () -> {});
                friends.setEmbeddedTabsVisible(false);
                friends.setPreviewData(
                        List.of(hai, lan, khoa),
                        List.of(new FriendRequestDTO(91L, 5L, "quocbao_fe", "Trần Quốc Bảo", "PENDING", "2026-12-04T11:30:00Z")));
                BorderPane friendsShell = wrapInIslandShell(friends);
                capture(friendsShell, 860, 620, 0, "06_friends_light.png");

                // 5. Group Management Drawer + Shared Media Gallery
                captureGroupDrawer(me, hai, lan, khoa);

                // 6. Settings Dialog (Tab 2: Appearance Light & Dark)
                JavaFXTheme.applyThemeToScene(null, 0, 14.0);
                UserSettingsDialog settingsLight = new UserSettingsDialog(null, api, me, u -> {});
                settingsLight.selectTabForPreview(2);
                settingsLight.syncThemeSelectionForPreview(0);
                captureScene(settingsLight.getScene(), 0, "08_settings_appearance_light.png");
                JavaFXTheme.applyThemeToScene(null, 1, 14.0);
                UserSettingsDialog settingsDark = new UserSettingsDialog(null, api, me, u -> {});
                settingsDark.selectTabForPreview(2);
                settingsDark.syncThemeSelectionForPreview(1);
                captureScene(settingsDark.getScene(), 1, "08_settings_appearance_dark.png");
                JavaFXTheme.applyThemeToScene(null, 0, 14.0);

                // 7. Global Search, Group Create, Member Add, Spam Report, Lightbox Modals (Light)
                List<ConversationSummary> summaries = List.of(
                        ConversationSummary.fromDirect(new DirectConversationSummaryDTO(
                                hai,
                                new DirectMessageDTO(103L, me.id(), me.username(), me.fullName(), hai.id(),
                                        "Chốt giao diện Mây & Chàm nhé!", true, "2026-12-04T14:05:00Z"),
                                0)),
                        ConversationSummary.fromGroup(
                                new GroupDTO(10L, "Nhóm Đồ Án Java 21", me.id(), me.username(), true, 4, "2026-12-01T08:00:00Z"),
                                "Đã cập nhật schema PostgreSQL", "2026-12-04T13:20:00Z", 2)
                );
                GlobalSearchDialog searchDlg = new GlobalSearchDialog(new Stage(), "", summaries, api, (k, m) -> {});
                searchDlg.renderPreviewResults(
                        "database",
                        List.of(summaries.get(1)),
                        List.of(
                                new GlobalSearchHitDTO("DIRECT", hai.id(), hai.fullName(), 101L, hai.fullName(),
                                        "Đã kiểm thử script database.sql và hoàn tất migration PostgreSQL 16.", "2026-12-04T14:01:00Z"),
                                new GlobalSearchHitDTO("GROUP", 10L, "Nhóm Đồ Án Java 21", 205L, lan.fullName(),
                                        "Mình đẩy tài liệu schema database mới lên rồi nha.", "2026-12-04T13:20:00Z")
                        ));
                captureScene(searchDlg.getPreviewRoot().getScene(), 0, "09_global_search_light.png");

                GroupCreateDialog createDlg = new GroupCreateDialog(new Stage(), List.of(hai, lan, khoa), hai, api, r -> {});
                captureScene(createDlg.createDialogStage().getScene(), 0, "10_group_create_light.png");

                MemberAddDialog addDlg = new MemberAddDialog(new Stage(), 10L, api, m -> {});
                captureScene(addDlg.createDialogStage().getScene(), 0, "11_member_add_light.png");

                SpamReportDialog spamDlg = new SpamReportDialog(new Stage(), hai.id(), hai.fullName(), "@" + hai.username(), api, r -> {});
                captureScene(spamDlg.createDialogStage().getScene(), 0, "12_spam_report_light.png");

                byte[] lightboxJpg = createSampleJpeg(new java.awt.Color(54, 83, 196), new java.awt.Color(235, 240, 248));
                ImagePayload lightboxPayload = new ImagePayload("image/jpeg", 1280, 720, lightboxJpg.length,
                        "ui-soft-mist-preview.jpg", Base64.getEncoder().encodeToString(lightboxJpg));
                ImageLightboxDialog lightboxDlg = new ImageLightboxDialog(null, lightboxPayload, hai.fullName(), "15:46");
                captureScene(lightboxDlg.getStage().getScene(), 0, "13_lightbox_light.png");

                captureFullWorkspace(api, socketClient, me, hai, lan, khoa, 0, 900, 640, "14_minsize_light.png");

                // 8. Multi-color Emoji Picker (Dark) + Group Chat Workspace (Light & Dark) + Live Composer Typing Verification
                JavaFXTheme.applyThemeToScene(null, 1, 14.0);
                EmojiPickerPopover emojiPicker = new EmojiPickerPopover(em -> {});
                BorderPane emojiShell = wrapInIslandShell(emojiPicker.getPreviewRoot());
                capture(emojiShell, 392, 310, 1, "15_emoji_picker_dark.png");

                captureGroupWorkspace(api, socketClient, me, hai, lan, khoa, 0, "16_group_chat_light.png");
                captureGroupWorkspace(api, socketClient, me, hai, lan, khoa, 1, "16_group_chat_dark.png");

                verifyLiveComposerTyping(api, me);

                System.out.println("SNAPSHOTS_OK: " + OUT_DIR);
            } catch (Throwable ex) {
                failure.set(ex);
            } finally {
                JavaFXTheme.applyThemeToScene(null, originalTheme, originalFont);
                socketClient.close();
                done.countDown();
            }
        });
        try {
            if (!done.await(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException("UiVisualSnapshotRunner timeout sau 20 giây");
            }
            if (failure.get() != null) {
                throw new IllegalStateException("UiVisualSnapshotRunner thất bại", failure.get());
            }
        } finally {
            socketClient.close();
            Platform.exit();
        }
    }

    private static void captureFullWorkspace(
            UserServiceClient api,
            UserSocketClient socketClient,
            UserDTO me,
            UserDTO hai,
            UserDTO lan,
            UserDTO khoa,
            int themeIdx,
            String fileName) throws Exception {
        captureFullWorkspace(api, socketClient, me, hai, lan, khoa, themeIdx, 1340, 780, fileName);
    }

    private static void captureFullWorkspace(
            UserServiceClient api,
            UserSocketClient socketClient,
            UserDTO me,
            UserDTO hai,
            UserDTO lan,
            UserDTO khoa,
            int themeIdx,
            int width,
            int height,
            String fileName) throws Exception {
        JavaFXTheme.applyThemeToScene(null, themeIdx, 14.0);
        byte[] sampleJpg = createSampleJpeg(new java.awt.Color(59, 91, 219), new java.awt.Color(236, 229, 218));
        byte[] sampleJpg2 = createSampleJpeg(new java.awt.Color(16, 185, 129), new java.awt.Color(220, 244, 236));
        byte[] sampleJpg3 = createSampleJpeg(new java.awt.Color(245, 158, 11), new java.awt.Color(254, 243, 199));

        ImagePayload imgPayload = new ImagePayload("image/jpeg", 320, 180, sampleJpg.length,
                "erd_preview.jpg", Base64.getEncoder().encodeToString(sampleJpg));
        ImagePayload imgPayload2 = new ImagePayload("image/jpeg", 320, 180, sampleJpg2.length,
                "ui_flow.jpg", Base64.getEncoder().encodeToString(sampleJpg2));
        ImagePayload imgPayload3 = new ImagePayload("image/jpeg", 320, 180, sampleJpg3.length,
                "schema.jpg", Base64.getEncoder().encodeToString(sampleJpg3));

        String m2 = RichMessageCodec.encode(new RichMessage("Sơ đồ ERD mới nè!", null, imgPayload));
        String m3 = RichMessageCodec.encode(new RichMessage(
                "Quá chuẩn! Mình dùng **RichMessageCodec** và `ImageAttachmentCodec` *mượt* luôn.",
                new ReplyRef("101", "Lưu Chí Hải", "Chiều nay qua quán cà phê cũ họp chốt UI mới nha!"),
                null));

        List<MessageItem> msgs = List.of(
                new MessageItem("101", "Lưu Chí Hải", "14:01", "Chiều nay qua quán cà phê cũ họp chốt UI mới nha!", false, false, MessageDeliveryStatus.DELIVERED),
                new MessageItem("102", "Lưu Chí Hải", "14:03", m2, false, false, MessageDeliveryStatus.DELIVERED),
                new MessageItem("103", "Trần Nguyễn Tuấn Minh", "14:05", m3, true, false, MessageDeliveryStatus.SEEN),
                new MessageItem("104", "Lưu Chí Hải", "14:06", "☕✨", false, false, MessageDeliveryStatus.DELIVERED)
        );
        List<SharedMediaItem> media = List.of(
                new SharedMediaItem("102", "Lưu Chí Hải", "14:03", imgPayload),
                new SharedMediaItem("105", "Nguyễn Lan Anh", "14:10", imgPayload2),
                new SharedMediaItem("106", "Trần Nguyễn Tuấn Minh", "14:12", imgPayload3)
        );

        List<DirectConversationSummaryDTO> dms = List.of(
                new DirectConversationSummaryDTO(hai,
                        new DirectMessageDTO(104L, hai.id(), hai.username(), hai.fullName(), me.id(), "☕✨", true, "2026-12-04T14:06:00Z"),
                        0),
                new DirectConversationSummaryDTO(lan,
                        new DirectMessageDTO(108L, lan.id(), lan.username(), lan.fullName(), me.id(), "Mình đã gửi bộ icon mới rồi nha", false, "2026-12-04T13:50:00Z"),
                        2)
        );
        List<GroupDTO> groups = List.of(
                new GroupDTO(10L, "Nhóm Đồ Án Java 21", me.id(), me.username(), true, 4, "2026-12-01T08:00:00Z")
        );

        Stage dummyStage = new Stage();
        UserMainWorkspace workspace = new UserMainWorkspace(dummyStage, me, socketClient, api, () -> {});
        workspace.previewDirectWorkspace(dms, groups, List.of(hai, lan, khoa), hai, msgs, media);
        RichTextComposer composer = findComposer(workspace);
        if (composer != null) {
            composer.setText("Chốt **giao diện** `Sương Mây` *nhẹ mắt* nhé!");
        }
        capture(workspace, width, height, themeIdx, fileName);
    }

    private static void captureGroupWorkspace(
            UserServiceClient api,
            UserSocketClient socketClient,
            UserDTO me,
            UserDTO hai,
            UserDTO lan,
            UserDTO khoa,
            int themeIdx,
            String fileName) throws Exception {
        JavaFXTheme.applyThemeToScene(null, themeIdx, 14.0);
        byte[] sampleJpg = createSampleJpeg(new java.awt.Color(59, 91, 219), new java.awt.Color(236, 229, 218));
        byte[] sampleJpg2 = createSampleJpeg(new java.awt.Color(16, 185, 129), new java.awt.Color(220, 244, 236));
        ImagePayload p1 = new ImagePayload("image/jpeg", 320, 180, sampleJpg.length,
                "erd.jpg", Base64.getEncoder().encodeToString(sampleJpg));
        ImagePayload p2 = new ImagePayload("image/jpeg", 320, 180, sampleJpg2.length,
                "wireframe.jpg", Base64.getEncoder().encodeToString(sampleJpg2));

        GroupDTO activeGroup = new GroupDTO(10L, "Nhóm Đồ Án Java 21", me.id(), me.username(), true, 4, "2026-12-01T08:00:00Z");
        List<GroupMemberDTO> members = List.of(
                new GroupMemberDTO(10L, me.id(), me.username(), me.fullName(), true, true, "2026-12-01T08:00:00Z"),
                new GroupMemberDTO(10L, hai.id(), hai.username(), hai.fullName(), true, true, "2026-12-01T08:05:00Z"),
                new GroupMemberDTO(10L, lan.id(), lan.username(), lan.fullName(), false, true, "2026-12-01T08:10:00Z"),
                new GroupMemberDTO(10L, khoa.id(), khoa.username(), khoa.fullName(), false, false, "2026-12-01T08:15:00Z")
        );
        List<ChatConversationView.MessageItem> msgs = List.of(
                new ChatConversationView.MessageItem("201", hai.fullName(), "09:10",
                        "Mình đã chạy xong `script/database.sql` cho 3 bảng nhóm trên PostgreSQL 16.", false, false, MessageDeliveryStatus.DELIVERED),
                new ChatConversationView.MessageItem("202", lan.fullName(), "09:14",
                        "Đã kiểm tra **AES-GCM 256-bit** với IV 12-byte ngẫu nhiên mỗi tin nhắn!", false, false, MessageDeliveryStatus.DELIVERED),
                new ChatConversationView.MessageItem("203", me.fullName(), "09:18",
                        "Tuyệt vời! Mình vừa gán quyền **Admin nhóm** cho Hải và mở khóa nhóm mã hóa.", true, false, MessageDeliveryStatus.SEEN)
        );
        List<ChatConversationView.SharedMediaItem> media = List.of(
                new ChatConversationView.SharedMediaItem("201", hai.fullName(), "09:10", p1),
                new ChatConversationView.SharedMediaItem("202", lan.fullName(), "09:14", p2)
        );
        List<DirectConversationSummaryDTO> dms = List.of(
                new DirectConversationSummaryDTO(hai,
                        new DirectMessageDTO(104L, hai.id(), hai.username(), hai.fullName(), me.id(), "☕✨", true, "2026-12-04T14:06:00Z"),
                        0)
        );
        List<GroupDTO> groups = List.of(
                activeGroup,
                new GroupDTO(11L, "Nhóm Ôn Thi Cuối Kỳ", hai.id(), hai.username(), false, 6, "2026-12-02T10:00:00Z")
        );

        Stage dummyStage = new Stage();
        UserMainWorkspace workspace = new UserMainWorkspace(dummyStage, me, socketClient, api, () -> {});
        workspace.previewGroupWorkspace(dms, groups, List.of(hai, lan, khoa), activeGroup, members, msgs, media);
        capture(workspace, 1340, 780, themeIdx, fileName);
    }

    private static void verifyLiveComposerTyping(UserServiceClient api, UserDTO me) {
        ChatConversationView chat = new ChatConversationView(null, api, me, () -> {}, () -> {}, () -> {});
        Scene scene = new Scene(chat, 800, 600);
        java.net.URL css = UiVisualSnapshotRunner.class.getResource("/user/theme.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        JavaFXTheme.applyThemeToScene(scene, 1, 14.0);
        RichTextComposer composer = findComposer(chat);
        if (composer == null) {
            throw new AssertionError("Không tìm thấy RichTextComposer trong ChatConversationView");
        }
        composer.clear();
        for (char c : "Xin chàoo".toCharArray()) {
            composer.fireEvent(new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_TYPED, String.valueOf(c), "",
                    javafx.scene.input.KeyCode.UNDEFINED, false, false, false, false));
        }
        composer.fireEvent(new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
                javafx.scene.input.KeyCode.BACK_SPACE, false, false, false, false));
        composer.fireEvent(new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
                javafx.scene.input.KeyCode.B, false, true, false, false));
        for (char c : " bạn".toCharArray()) {
            composer.fireEvent(new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_TYPED, String.valueOf(c), "",
                    javafx.scene.input.KeyCode.UNDEFINED, false, false, false, false));
        }
        String actual = composer.getText();
        if (!"Xin chào** bạn**".equals(actual)) {
            throw new AssertionError("RichTextComposer typing check failed! Expected 'Xin chào** bạn**' but got: " + actual);
        }
        System.out.println("COMPOSER_TYPING_OK: " + actual);
    }

    private static RichTextComposer findComposer(javafx.scene.Node node) {
        if (node instanceof RichTextComposer rtc) {
            return rtc;
        }
        if (node instanceof javafx.scene.Parent p) {
            for (javafx.scene.Node child : p.getChildrenUnmodifiable()) {
                RichTextComposer found = findComposer(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void captureGroupDrawer(UserDTO me, UserDTO hai, UserDTO lan, UserDTO khoa) throws Exception {
        byte[] sampleJpg = createSampleJpeg(new java.awt.Color(59, 91, 219), new java.awt.Color(236, 229, 218));
        byte[] sampleJpg2 = createSampleJpeg(new java.awt.Color(16, 185, 129), new java.awt.Color(220, 244, 236));
        GroupManagementDrawer drawer = new GroupManagementDrawer(null, () -> {}, s -> {}, () -> {}, id -> {}, id -> {}, () -> {});
        GroupDTO group = new GroupDTO(10L, "Nhóm Đồ Án Java 21", me.id(), me.username(), true, 4, "2026-12-01T08:00:00Z");
        List<GroupMemberDTO> members = List.of(
                new GroupMemberDTO(10L, me.id(), me.username(), me.fullName(), true, true, "2026-12-01T08:00:00Z"),
                new GroupMemberDTO(10L, hai.id(), hai.username(), hai.fullName(), false, true, "2026-12-01T08:05:00Z"),
                new GroupMemberDTO(10L, lan.id(), lan.username(), lan.fullName(), false, true, "2026-12-01T08:10:00Z"),
                new GroupMemberDTO(10L, khoa.id(), khoa.username(), khoa.fullName(), false, false, "2026-12-01T08:15:00Z")
        );
        drawer.setGroupDetail(group, members, me.id());
        ImagePayload p1 = new ImagePayload("image/jpeg", 320, 180, sampleJpg.length,
                "erd.jpg", Base64.getEncoder().encodeToString(sampleJpg));
        ImagePayload p2 = new ImagePayload("image/jpeg", 320, 180, sampleJpg2.length,
                "wireframe.jpg", Base64.getEncoder().encodeToString(sampleJpg2));
        drawer.setSharedMedia(List.of(
                new SharedMediaItem("201", "Lưu Chí Hải", "09:10", p1),
                new SharedMediaItem("202", "Nguyễn Lan Anh", "09:42", p2)
        ));
        BorderPane shell = wrapInIslandShell(drawer);
        capture(shell, 304, 620, 0, "07_group_drawer_light.png");
    }

    private static BorderPane wrapInIslandShell(javafx.scene.Node content) {
        BorderPane shell = new BorderPane(content);
        shell.getStyleClass().add("island-shell");
        shell.setPadding(new Insets(12));
        return shell;
    }

    private static byte[] createSampleJpeg(java.awt.Color accent, java.awt.Color bg) throws Exception {
        BufferedImage sampleImg = new BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB);
        var g = sampleImg.createGraphics();
        g.setColor(bg);
        g.fillRect(0, 0, 320, 180);
        g.setColor(accent);
        g.fillRoundRect(24, 24, 272, 132, 16, 16);
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(sampleImg, "jpeg", baos);
        return baos.toByteArray();
    }

    private static void capture(Parent root, int w, int h, int themeIdx, String fileName) throws Exception {
        Scene scene = new Scene(root, w, h);
        java.net.URL css = UiVisualSnapshotRunner.class.getResource("/user/theme.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        captureScene(scene, themeIdx, fileName);
    }

    private static void captureScene(Scene scene, int themeIdx, String fileName) throws Exception {
        JavaFXTheme.applyThemeToScene(scene, themeIdx, 14.0);
        Parent root = scene.getRoot();
        root.applyCss();
        if (scene.getWidth() > 0 && scene.getHeight() > 0) {
            root.resizeRelocate(0, 0, scene.getWidth(), scene.getHeight());
        } else {
            root.autosize();
        }
        root.layout();
        root.applyCss();
        root.layout();

        WritableImage fxImg = scene.snapshot(null);
        BufferedImage bImg = new BufferedImage((int) fxImg.getWidth(), (int) fxImg.getHeight(), BufferedImage.TYPE_INT_ARGB);
        PixelReader pr = fxImg.getPixelReader();
        int[] buf = new int[bImg.getWidth() * bImg.getHeight()];
        pr.getPixels(0, 0, bImg.getWidth(), bImg.getHeight(), javafx.scene.image.PixelFormat.getIntArgbInstance(), buf, 0, bImg.getWidth());
        bImg.setRGB(0, 0, bImg.getWidth(), bImg.getHeight(), buf, 0, bImg.getWidth());
        ImageIO.write(bImg, "png", OUT_DIR.resolve(fileName).toFile());
    }
}
