package e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import admin.network.AdminClientException;
import admin.network.AdminConnectionListener;
import admin.network.AdminServiceClient;
import admin.network.AdminSocketClient;
import admin.presentation.AdminLoginDialog;
import admin.presentation.AdminMainView;
import com.google.gson.Gson;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestWatcher;
import shared.dto.AccountLockedPushDTO;
import shared.dto.AdminUserFilterDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.LlmSuggestResponseDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UserDTO;
import user.network.UserPushListener;
import user.network.UserServiceClient;
import user.network.UserSocketClient;
import user.network.UserSocketException;
import user.presentation.UserLoginView;
import user.presentation.UserMainWorkspace;
import user.presentation.UserUiModel;

/**
 * Bộ kiểm thử End-to-End Clean-Room theo 7 nguyên tắc cốt lõi:
 * chạy trên 3 Fat JAR thật ({@code Server.jar} tiến trình riêng) + PostgreSQL {@code java_chat_e2e_test}.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SystemCriticalJourneysE2ETest {
    private static final Gson GSON = new Gson();
    private static CleanRoomE2EHarness harness;

    @RegisterExtension
    final TestWatcher failureArtifactDumper = new TestWatcher() {
        @Override
        public void testFailed(ExtensionContext context, Throwable cause) {
            if (harness != null) {
                harness.dumpFailureArtifacts(context.getDisplayName(), cause);
            }
        }
    };

    @BeforeAll
    static void startEnvironment() throws Exception {
        harness = CleanRoomE2EHarness.start();
    }

    @AfterAll
    static void stopEnvironment() {
        if (harness != null) {
            harness.close();
        }
    }

    @BeforeEach
    void initScenario(TestInfo info) {
        harness.clearLogsForNewScenario(info.getDisplayName());
    }

    @Test
    @Order(1)
    @Tag("e2e-smoke")
    void cuj1RegisterLoginAndAuthErrorPathsVerifyDbState() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        String username = "e2e_u1_" + suffix;
        String email = username + "@example.test";

        try (UserSocketClient sock = new UserSocketClient(harness.clientConfig())) {
            UserServiceClient api = new UserServiceClient(sock);

            harness.trace("Register " + username);
            UserDTO created = api.register(new RegisterRequestDTO(
                    username, "E2E User One", "TP.HCM", "2004-05-15", "MALE", email, "Pass@123"))
                    .get(5, TimeUnit.SECONDS);
            harness.recordNetwork("RES AUTH_REGISTER", GSON.toJson(created));
            assertEquals(username, created.username());
            assertEquals("ACTIVE", harness.queryScalar("SELECT status FROM users WHERE id = ?", created.id()));

            // Error path 1: sai mật khẩu -> từ chối, không ghi login_history/activity_logs
            ExecutionException wrongPw = assertThrows(ExecutionException.class,
                    () -> api.login(username, "Wrong@999").get(5, TimeUnit.SECONDS));
            assertTrue(wrongPw.getCause() instanceof UserSocketException);
            assertEquals("0", harness.queryScalar("SELECT COUNT(*) FROM login_history WHERE user_id = ?", created.id()));

            // Error path 2: tài khoản LOCKED & DELETED bị từ chối đăng nhập
            ExecutionException lockedErr = assertThrows(ExecutionException.class,
                    () -> api.login("ngoc.vo", "User@123").get(5, TimeUnit.SECONDS));
            assertTrue(lockedErr.getCause().getMessage().contains("khóa"));
            ExecutionException deletedErr = assertThrows(ExecutionException.class,
                    () -> api.login("dung.do", "User@123").get(5, TimeUnit.SECONDS));
            assertFalse(deletedErr.getCause().getMessage().isBlank());

            // Happy path: login -> DB có login_history & activity_logs
            UserDTO loggedIn = api.login(username, "Pass@123").get(5, TimeUnit.SECONDS);
            harness.recordNetwork("RES AUTH_LOGIN", GSON.toJson(loggedIn));
            assertTrue(loggedIn.online());
            assertEquals("1", harness.queryScalar("SELECT COUNT(*) FROM login_history WHERE user_id = ?", created.id()));
            assertEquals("1", harness.queryScalar("SELECT COUNT(*) FROM activity_logs WHERE user_id = ?", created.id()));

            api.logout().get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    @Order(2)
    @Tag("e2e-smoke")
    void cuj2FriendLifecycleRealtimeDmPersistenceAndBlockGuard() throws Exception {
        String sfx = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        String aliceUser = "e2e_al_" + sfx;
        String bobUser = "e2e_bo_" + sfx;
        CountDownLatch bobFriendReqLatch = new CountDownLatch(1);
        CountDownLatch bobDmLatch = new CountDownLatch(1);
        AtomicReference<FriendRequestDTO> pushedReq = new AtomicReference<>();
        AtomicReference<DirectMessageDTO> pushedDm = new AtomicReference<>();

        try (UserSocketClient aliceSock = new UserSocketClient(harness.clientConfig());
             UserSocketClient bobSock = new UserSocketClient(harness.clientConfig())) {
            UserServiceClient aliceApi = new UserServiceClient(aliceSock);
            UserServiceClient bobApi = new UserServiceClient(bobSock);

            bobSock.setPushListener(new UserPushListener() {
                @Override
                public void onFriendRequest(FriendRequestDTO req) {
                    harness.recordNetwork("PUSH_FRIEND_REQUEST", GSON.toJson(req));
                    pushedReq.set(req);
                    bobFriendReqLatch.countDown();
                }

                @Override
                public void onDmNew(DirectMessageDTO msg) {
                    harness.recordNetwork("PUSH_DM_NEW", GSON.toJson(msg));
                    pushedDm.set(msg);
                    bobDmLatch.countDown();
                }
            });

            UserDTO alice = aliceApi.register(new RegisterRequestDTO(
                    aliceUser, "Alice E2E", null, null, "FEMALE", aliceUser + "@example.test", "Pass@123"))
                    .get(5, TimeUnit.SECONDS);
            UserDTO bob = bobApi.register(new RegisterRequestDTO(
                    bobUser, "Bob E2E", null, null, "MALE", bobUser + "@example.test", "Pass@123"))
                    .get(5, TimeUnit.SECONDS);

            aliceApi.login(aliceUser, "Pass@123").get(5, TimeUnit.SECONDS);
            bobApi.login(bobUser, "Pass@123").get(5, TimeUnit.SECONDS);

            FriendRequestDTO req = aliceApi.sendFriendRequest(bob.id()).get(5, TimeUnit.SECONDS);
            assertTrue(bobFriendReqLatch.await(4, TimeUnit.SECONDS));
            assertEquals(req.requestId(), pushedReq.get().requestId());

            UserUiModel.FriendRespondResult accepted = bobApi.respondFriendRequest(req.requestId(), true)
                    .get(5, TimeUnit.SECONDS);
            assertTrue(accepted.friendshipCreated());
            long lo = Math.min(alice.id(), bob.id());
            long hi = Math.max(alice.id(), bob.id());
            assertEquals("1", harness.queryScalar(
                    "SELECT COUNT(*) FROM friendships WHERE user_id_1 = ? AND user_id_2 = ?", lo, hi));

            String msgText = "Tin nhan E2E #" + sfx;
            DirectMessageDTO sent = aliceApi.sendDirectMessage(bob.id(), msgText).get(5, TimeUnit.SECONDS);
            assertTrue(bobDmLatch.await(4, TimeUnit.SECONDS));
            assertEquals(msgText, pushedDm.get().content());
            assertEquals(msgText, harness.queryScalar("SELECT content FROM direct_messages WHERE id = ?", sent.id()));

            // Ngắt kết nối & đăng nhập lại -> lịch sử DM vẫn còn nguyên từ PostgreSQL
            bobApi.logout().get(5, TimeUnit.SECONDS);
            bobApi.login(bobUser, "Pass@123").get(5, TimeUnit.SECONDS);
            List<DirectMessageDTO> history = bobApi.getDmHistory(alice.id(), 20, null).get(5, TimeUnit.SECONDS);
            assertTrue(history.stream().anyMatch(m -> m.id() == sent.id() && msgText.equals(m.content())));

            // Error path: Bob chặn Alice -> Alice gửi DM bị từ chối & DB ghi user_blocks
            bobApi.blockUser(alice.id()).get(5, TimeUnit.SECONDS);
            assertEquals("1", harness.queryScalar(
                    "SELECT COUNT(*) FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?", bob.id(), alice.id()));
            assertThrows(ExecutionException.class,
                    () -> aliceApi.sendDirectMessage(bob.id(), "Blocked msg").get(5, TimeUnit.SECONDS));
        }
    }

    @Test
    @Order(3)
    @Tag("e2e-full")
    void cuj3EncryptedGroupAesGcmLlmSandboxAndAdminLeaveSuccession() throws Exception {
        String sfx = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        String u1 = "e2e_g1_" + sfx;
        String u2 = "e2e_g2_" + sfx;
        String u3 = "e2e_g3_" + sfx;
        CountDownLatch memberMsgLatch = new CountDownLatch(1);
        AtomicReference<GroupMessageDTO> receivedGroupMsg = new AtomicReference<>();

        try (UserSocketClient c1 = new UserSocketClient(harness.clientConfig());
             UserSocketClient c2 = new UserSocketClient(harness.clientConfig());
             UserSocketClient c3 = new UserSocketClient(harness.clientConfig())) {
            UserServiceClient api1 = new UserServiceClient(c1);
            UserServiceClient api2 = new UserServiceClient(c2);
            UserServiceClient api3 = new UserServiceClient(c3);

            c2.setPushListener(new UserPushListener() {
                @Override
                public void onGroupMessageNew(GroupMessageDTO msg) {
                    receivedGroupMsg.set(msg);
                    memberMsgLatch.countDown();
                }
            });

            UserDTO d1 = api1.register(new RegisterRequestDTO(u1, "G1", null, null, null, u1 + "@example.test", "Pass@123")).get(5, TimeUnit.SECONDS);
            UserDTO d2 = api2.register(new RegisterRequestDTO(u2, "G2", null, null, null, u2 + "@example.test", "Pass@123")).get(5, TimeUnit.SECONDS);
            UserDTO d3 = api3.register(new RegisterRequestDTO(u3, "G3", null, null, null, u3 + "@example.test", "Pass@123")).get(5, TimeUnit.SECONDS);
            api1.login(u1, "Pass@123").get(5, TimeUnit.SECONDS);
            api2.login(u2, "Pass@123").get(5, TimeUnit.SECONDS);
            api3.login(u3, "Pass@123").get(5, TimeUnit.SECONDS);

            UserUiModel.GroupDetailResult created = api1.createGroup(
                    new GroupCreateRequestDTO("Nhóm Mật E2E", true, List.of(u2))).get(5, TimeUnit.SECONDS);
            GroupDTO group = created.group();
            assertTrue(group.encrypted());
            assertEquals("t", harness.queryScalar("SELECT is_encrypted FROM chat_groups WHERE id = ?", group.id()));
            assertNotNull(harness.queryScalar("SELECT wrapped_encryption_key FROM chat_groups WHERE id = ?", group.id()));

            // LLM sandbox qua local HttpServer của clean-room
            LlmSuggestResponseDTO llm = api1.suggestLlm(new LlmSuggestRequestDTO("chao team", "Lịch sự", null))
                    .get(10, TimeUnit.SECONDS);
            assertEquals("e2e-sandbox-model", llm.modelUsed());
            assertFalse(llm.suggestionText().isBlank());

            String secretPlain = "Tai lieu mat E2E " + sfx;
            GroupMessageDTO sent = api1.sendGroupMessage(group.id(), secretPlain).get(5, TimeUnit.SECONDS);
            assertEquals(secretPlain, sent.content());
            assertTrue(memberMsgLatch.await(4, TimeUnit.SECONDS));
            assertEquals(secretPlain, receivedGroupMsg.get().content());

            // Kiểm tra DB lưu ciphertext + IV 16 ký tự (AES-GCM)
            String dbContent = harness.queryScalar("SELECT content FROM group_messages WHERE id = ?", sent.id());
            String dbIv = harness.queryScalar("SELECT iv FROM group_messages WHERE id = ?", sent.id());
            assertNotEquals(secretPlain, dbContent);
            assertEquals(16, dbIv.length());
            assertEquals(secretPlain, api2.getGroupHistory(group.id(), 20, null).get(5, TimeUnit.SECONDS).get(0).content());

            // Error path: d3 chưa vào nhóm bị từ chối đọc/gửi tin
            assertThrows(ExecutionException.class,
                    () -> api3.getGroupHistory(group.id(), 20, null).get(5, TimeUnit.SECONDS));

            // Admin duy nhất rời nhóm -> d2 tự động được thăng Admin trong DB
            UserUiModel.GroupLeaveResult leave = api1.leaveGroup(group.id()).get(5, TimeUnit.SECONDS);
            assertEquals(d2.id(), leave.promotedAdminUserId());
            assertEquals("t", harness.queryScalar(
                    "SELECT is_admin FROM group_members WHERE group_id = ? AND user_id = ?", group.id(), d2.id()));
        }
    }

    @Test
    @Order(4)
    @Tag("e2e-full")
    void cuj4AdminLiveUserLockRevokesOnlineSessionAndGuardsAdminRbac() throws Exception {
        String sfx = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        String victimName = "e2e_v_" + sfx;
        CountDownLatch victimLockedLatch = new CountDownLatch(1);
        CountDownLatch victimDisconnectedLatch = new CountDownLatch(1);
        AtomicReference<AccountLockedPushDTO> lockedPush = new AtomicReference<>();

        try (UserSocketClient victimSock = new UserSocketClient(harness.clientConfig());
             AdminSocketClient adminSock = new AdminSocketClient(harness.clientConfig());
             AdminSocketClient nonAdminSock = new AdminSocketClient(harness.clientConfig())) {
            UserServiceClient victimApi = new UserServiceClient(victimSock);
            AdminServiceClient adminApi = new AdminServiceClient(adminSock);
            AdminServiceClient nonAdminApi = new AdminServiceClient(nonAdminSock);

            victimSock.setPushListener(new UserPushListener() {
                @Override
                public void onAccountLocked(AccountLockedPushDTO dto) {
                    lockedPush.set(dto);
                    victimLockedLatch.countDown();
                }

                @Override
                public void onConnectionStateChanged(ConnectionState state, String detail) {
                    if (state == ConnectionState.DISCONNECTED) {
                        victimDisconnectedLatch.countDown();
                    }
                }
            });

            UserDTO victim = victimApi.register(new RegisterRequestDTO(
                    victimName, "Victim E2E", null, null, null, victimName + "@example.test", "Pass@123"))
                    .get(5, TimeUnit.SECONDS);
            victimApi.login(victimName, "Pass@123").get(5, TimeUnit.SECONDS);

            // Error path RBAC: user thường đăng nhập kênh ADMIN bị từ chối
            ExecutionException nonAdminErr = assertThrows(ExecutionException.class,
                    () -> nonAdminApi.login(victimName, "Pass@123").get(5, TimeUnit.SECONDS));
            assertTrue(nonAdminErr.getCause() instanceof AdminClientException);

            // Admin đăng nhập thật & khóa victim khi đang online
            UserDTO hai = adminApi.login("hai.admin", "Admin@123").get(5, TimeUnit.SECONDS);
            assertEquals("ADMIN", hai.role());
            assertTrue(adminApi.listUsers(new AdminUserFilterDTO(null, victimName, null, null, null))
                    .get(5, TimeUnit.SECONDS).stream().anyMatch(u -> u.id() == victim.id()));

            adminApi.changeUserStatus(victim.id(), "LOCKED").get(5, TimeUnit.SECONDS);
            assertEquals("LOCKED", harness.queryScalar("SELECT status FROM users WHERE id = ?", victim.id()));

            // User đang online nhận PUSH_ACCOUNT_LOCKED & ngắt kết nối (không auto-reconnect)
            assertTrue(victimLockedLatch.await(5, TimeUnit.SECONDS));
            assertTrue(victimDisconnectedLatch.await(5, TimeUnit.SECONDS));
            assertEquals("LOCKED", lockedPush.get().status());
            assertEquals(UserPushListener.ConnectionState.DISCONNECTED, victimSock.connectionState());

            // Error path: không thể tự khóa Admin hoạt động cuối cùng
            assertThrows(ExecutionException.class,
                    () -> adminApi.changeUserStatus(hai.id(), "LOCKED").get(5, TimeUnit.SECONDS));
            assertEquals("ACTIVE", harness.queryScalar("SELECT status FROM users WHERE id = ?", hai.id()));

            // Đăng nhập lại bằng tài khoản đã bị khóa -> bị từ chối
            assertThrows(ExecutionException.class,
                    () -> victimApi.login(victimName, "Pass@123").get(5, TimeUnit.SECONDS));
        }
    }

    @Test
    @Order(5)
    @Tag("e2e-full")
    void cuj5LiveJavaFxUserAndAdminStagesAgainstCleanRoomServer() throws Exception {
        try (UserSocketClient uiUserSock = new UserSocketClient(harness.clientConfig());
             AdminSocketClient uiAdminSock = new AdminSocketClient(harness.clientConfig())) {
            UserServiceClient uiUserApi = new UserServiceClient(uiUserSock);
            AdminServiceClient uiAdminApi = new AdminServiceClient(uiAdminSock);

            CountDownLatch userLoggedInLatch = new CountDownLatch(1);
            CountDownLatch adminLoggedInLatch = new CountDownLatch(1);
            AtomicReference<Stage> userStageRef = new AtomicReference<>();
            AtomicReference<Stage> adminStageRef = new AtomicReference<>();
            AtomicReference<Scene> userSceneRef = new AtomicReference<>();
            AtomicReference<Scene> adminSceneRef = new AtomicReference<>();

            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                Stage userStage = new Stage();
                UserLoginView loginView = new UserLoginView(uiUserApi, () -> {}, () -> {}, loggedIn -> {
                    UserMainWorkspace ws = new UserMainWorkspace(userStage, loggedIn, uiUserSock, uiUserApi, () -> {});
                    userSceneRef.get().setRoot(ws);
                    userLoggedInLatch.countDown();
                });
                Scene scene = new Scene(loginView.getView(), 960, 640);
                var css = UserLoginView.class.getResource("/user/theme.css");
                if (css != null) {
                    scene.getStylesheets().add(css.toExternalForm());
                }
                userStage.setScene(scene);
                userStage.show();
                userStageRef.set(userStage);
                userSceneRef.set(scene);
                harness.setActiveSceneForDiagnostics(scene);
            });

            // Error path trên UI User: sai mật khẩu -> hiện #e2e-login-error
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                Scene scene = userSceneRef.get();
                ((TextField) scene.lookup("#e2e-login-username")).setText("minh.dev");
                ((PasswordField) scene.lookup("#e2e-login-password")).setText("Wrong@123");
                ((Button) scene.lookup("#e2e-login-submit")).fire();
            });
            CleanRoomE2EHarness.awaitUntil(() -> {
                AtomicReference<String> errText = new AtomicReference<>("");
                try {
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        Label lbl = (Label) userSceneRef.get().lookup("#e2e-login-error");
                        if (lbl != null && lbl.isVisible()) {
                            errText.set(lbl.getText());
                        }
                    });
                } catch (Exception ex) {
                    return false;
                }
                return !errText.get().isBlank();
            }, Duration.ofSeconds(6), "Hiển thị lỗi đăng nhập User trên #e2e-login-error");

            // Happy path trên UI User: đăng nhập minh.dev -> chuyển sang UserMainWorkspace
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                Scene scene = userSceneRef.get();
                ((PasswordField) scene.lookup("#e2e-login-password")).setText("User@123");
                ((Button) scene.lookup("#e2e-login-submit")).fire();
            });
            assertTrue(userLoggedInLatch.await(8, TimeUnit.SECONDS));
            CleanRoomE2EHarness.awaitUntil(() -> {
                AtomicReference<Boolean> hasNav = new AtomicReference<>(false);
                try {
                    CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                        Scene s = userSceneRef.get();
                        hasNav.set(s.lookup("#e2e-nav-friends") != null && s.lookup("#e2e-nav-chat") != null);
                    });
                } catch (Exception ex) {
                    return false;
                }
                return hasNav.get();
            }, Duration.ofSeconds(5), "Render #e2e-nav-chat & #e2e-nav-friends trên UserMainWorkspace");
            harness.captureSceneEvidence(userSceneRef.get(), "01_user_workspace_e2e.png");

            // UI Admin Stage thật -> đăng nhập hai.admin -> chuyển sang AdminMainView
            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                Stage adminStage = new Stage();
                adminStageRef.set(adminStage);
                AtomicReference<Scene> ref = new AtomicReference<>();
                AdminLoginDialog adminLogin = new AdminLoginDialog(uiAdminApi, "127.0.0.1:" + harness.serverPort(), admin -> {
                    AdminMainView main = new AdminMainView(admin, uiAdminApi, () -> {}, updated -> {});
                    ref.get().setRoot(main);
                    adminLoggedInLatch.countDown();
                });
                Scene scene = new Scene(adminLogin, 1000, 700);
                var css = AdminLoginDialog.class.getResource("/admin/admin.css");
                if (css != null) {
                    scene.getStylesheets().add(css.toExternalForm());
                }
                ref.set(scene);
                adminSceneRef.set(scene);
                adminStage.setScene(scene);
                adminStage.show();
                harness.setActiveSceneForDiagnostics(scene);

                ((TextField) scene.lookup("#login-username")).setText("hai.admin");
                ((PasswordField) scene.lookup("#login-password")).setText("Admin@123");
                ((Button) scene.lookup("#login-button")).fire();
            });
            assertTrue(adminLoggedInLatch.await(8, TimeUnit.SECONDS));
            harness.captureSceneEvidence(adminSceneRef.get(), "02_admin_workspace_e2e.png");

            CleanRoomE2EHarness.runOnFxThreadAndWait(() -> {
                if (userStageRef.get() != null) userStageRef.get().close();
                if (adminStageRef.get() != null) adminStageRef.get().close();
            });
        }
    }
}
