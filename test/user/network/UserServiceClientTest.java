package user.network;

import user.presentation.UserUiModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import shared.ClientConfig;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.DirectConversationSummaryDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.GlobalSearchHitDTO;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.LlmSuggestResponseDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UserDTO;

class UserServiceClientTest {
    private static final Gson GSON = new Gson();

    @Test
    void parsesTypedResponsesAndBusinessErrors() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread serverThread = Thread.ofVirtual().start(() -> {
                try (Socket s = server.accept();
                     BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                     BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    UserDTO lan = new UserDTO(2L, "lan.nguyen", "Nguyễn Thị Lan", null, null,
                            "FEMALE", "lan@test.vn", "ACTIVE", "USER", true, null, null);
                    DirectMessageDTO dm = new DirectMessageDTO(99L, 1L, "minh.dev", "Minh", 2L, "Alo", false, "2026-12-03T10:00:00+07:00");
                    FriendRequestDTO freq = new FriendRequestDTO(5L, 1L, "minh.dev", "Minh", "PENDING", "2026-12-03T10:00:00+07:00");
                    GroupDTO grp = new GroupDTO(7L, "Đồ án", 1L, "minh.dev", true, 2, "2026-12-03T10:00:00+07:00");
                    GroupMemberDTO gm = new GroupMemberDTO(7L, 1L, "minh.dev", "Minh", true, true, "2026-12-03T10:00:00+07:00");
                    while ((line = in.readLine()) != null) {
                        SocketRequest req = GSON.fromJson(line, SocketRequest.class);
                        SocketResponse resp = switch (req.action()) {
                            case AUTH_REGISTER, USER_GET_PROFILE, USER_UPDATE_PROFILE ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("user", lan)));
                            case AUTH_FORGOT_PASSWORD ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("message", "Đã gửi mail")));
                            case AUTH_CHANGE_PASSWORD, AUTH_LOGOUT, GROUP_REMOVE_MEMBER ->
                                    SocketResponse.success(req.action(), null);
                            case FRIEND_LIST, FRIEND_ONLINE_LIST ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("friends", List.of(lan))));
                            case FRIEND_SEARCH_USERS ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("users", List.of(lan))));
                            case FRIEND_REQUEST_LIST ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("requests", List.of(freq))));
                            case FRIEND_SEND_REQUEST ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("request", freq)));
                            case FRIEND_RESPOND_REQUEST ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("request", freq, "friendshipCreated", true)));
                            case FRIEND_UNFRIEND ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("removed", true)));
                            case FRIEND_BLOCK ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("blockedUserId", 2L)));
                            case DM_CONVERSATION_LIST ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("conversations",
                                            List.of(new DirectConversationSummaryDTO(lan, dm, 1)))));
                            case DM_SEND -> SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("message", dm)));
                            case DM_HISTORY, DM_SEARCH_LOCAL ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("messages", List.of(dm))));
                            case DM_MARK_READ ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("updatedCount", 2)));
                            case DM_CLEAR_ALL ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("lastClearedMessageId", 99L)));
                            case DM_HIDE_MESSAGES ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("hiddenCount", 1)));
                            case SEARCH_GLOBAL ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("hits",
                                            List.of(new GlobalSearchHitDTO("DIRECT", 2L, "Lan", 99L, "Minh", "Alo", "2026-12-03T10:00:00+07:00")))));
                            case LLM_SUGGEST -> SocketResponse.success(req.action(), GSON.toJsonTree(
                                    new LlmSuggestResponseDTO("Chào bạn, mình hỗ trợ ngay nhé.", "gpt-4o-mini")));
                            case GROUP_LIST ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("groups", List.of(grp))));
                            case GROUP_CREATE, GROUP_DETAIL ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("group", grp, "members", List.of(gm))));
                            case GROUP_RENAME ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("group", grp)));
                            case GROUP_ADD_MEMBER, GROUP_ASSIGN_ADMIN ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("member", gm)));
                            case GROUP_LEAVE ->
                                    SocketResponse.success(req.action(), null); // Kiểm tra null payload guard ở leaveGroup
                            case GROUP_SEND_MESSAGE ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("message",
                                            new GroupMessageDTO(12L, 7L, 1L, "minh.dev", "Minh", "Hello", false, "2026-12-03T10:00:00+07:00"))));
                            case GROUP_HISTORY ->
                                    SocketResponse.success(req.action(), GSON.toJsonTree(Map.of("messages", List.of(
                                            new GroupMessageDTO(12L, 7L, 1L, "minh.dev", "Minh", "Hello", false, "2026-12-03T10:00:00+07:00")))));
                            case SPAM_REPORT_SUBMIT -> SocketResponse.error(req.action(),
                                    "Bạn chỉ có thể báo cáo spam người đã từng nhắn tin cho bạn.");
                            default -> SocketResponse.error(req.action(), "Unknown");
                        };
                        out.write(GSON.toJson(resp) + "\n");
                        out.flush();
                    }
                } catch (Exception ignored) {
                }
            });

            try (UserSocketClient socket = new UserSocketClient(new ClientConfig("127.0.0.1", port, 3000))) {
                UserServiceClient api = new UserServiceClient(socket);

                List<UserDTO> friends = api.listFriends(null).get(5, TimeUnit.SECONDS);
                assertEquals(1, friends.size());
                assertEquals("lan.nguyen", friends.get(0).username());

                DirectMessageDTO dm = api.sendDirectMessage(2L, "Alo").get(5, TimeUnit.SECONDS);
                assertEquals(99L, dm.id());

                LlmSuggestResponseDTO llm = api.suggestLlm(
                        new LlmSuggestRequestDTO("alo", "Lịch sự hơn", null)).get(5, TimeUnit.SECONDS);
                assertEquals("gpt-4o-mini", llm.modelUsed());

                UserUiModel.GroupDetailResult grp = api.createGroup(
                        new GroupCreateRequestDTO("Đồ án", true, List.of("lan.nguyen"))).get(5, TimeUnit.SECONDS);
                assertTrue(grp.group().encrypted());
                assertEquals(1, grp.members().size());

                ExecutionException ex = assertThrows(ExecutionException.class,
                        () -> api.submitSpamReport(2L, "Spam").get(5, TimeUnit.SECONDS));
                assertTrue(ex.getCause() instanceof UserSocketException);
                assertFalse(((UserSocketException) ex.getCause()).isNetworkError());

                // Bao phủ các facade còn lại và null payload guard của leaveGroup
                assertEquals("lan.nguyen", api.register(new RegisterRequestDTO("lan.nguyen", "Lan", null, null, null, "l@t.vn", "User@123")).get(5, TimeUnit.SECONDS).username());
                assertEquals("Đã gửi mail", api.forgotPassword("lan").get(5, TimeUnit.SECONDS));
                api.changePassword("User@123", "NewPass#9").get(5, TimeUnit.SECONDS);
                assertEquals(2L, api.getProfile().get(5, TimeUnit.SECONDS).id());
                assertEquals(1, api.listOnlineFriends(null).get(5, TimeUnit.SECONDS).size());
                assertEquals(1, api.listFriendRequests(null).get(5, TimeUnit.SECONDS).size());
                assertEquals(1, api.searchUsers("lan").get(5, TimeUnit.SECONDS).size());
                assertEquals(5L, api.sendFriendRequest(2L).get(5, TimeUnit.SECONDS).requestId());
                assertTrue(api.respondFriendRequest(5L, true).get(5, TimeUnit.SECONDS).friendshipCreated());
                assertTrue(api.unfriend(2L).get(5, TimeUnit.SECONDS));
                assertEquals(2L, api.blockUser(2L).get(5, TimeUnit.SECONDS));
                assertEquals(1, api.listDmConversations().get(5, TimeUnit.SECONDS).size());
                assertEquals(1, api.getDmHistory(2L, 20, null).get(5, TimeUnit.SECONDS).size());
                assertEquals(2, api.markDmRead(2L).get(5, TimeUnit.SECONDS));
                assertEquals(99L, api.clearDmHistory(2L).get(5, TimeUnit.SECONDS));
                assertEquals(1, api.hideDmMessages(2L, List.of(99L)).get(5, TimeUnit.SECONDS));
                assertEquals(1, api.searchDmLocal(2L, "Alo", 10).get(5, TimeUnit.SECONDS).size());
                assertEquals(1, api.searchGlobal("Alo", 10).get(5, TimeUnit.SECONDS).size());
                assertEquals(1, api.listGroups().get(5, TimeUnit.SECONDS).size());
                assertEquals(7L, api.renameGroup(7L, "Team").get(5, TimeUnit.SECONDS).id());
                assertEquals(7L, api.getGroupDetail(7L).get(5, TimeUnit.SECONDS).group().id());
                assertEquals(1L, api.addGroupMember(7L, "minh.dev").get(5, TimeUnit.SECONDS).userId());
                assertEquals(1L, api.assignGroupAdmin(7L, 1L).get(5, TimeUnit.SECONDS).userId());
                api.removeGroupMember(7L, 2L).get(5, TimeUnit.SECONDS);
                UserUiModel.GroupLeaveResult leaveNull = api.leaveGroup(7L).get(5, TimeUnit.SECONDS);
                assertEquals(7L, leaveNull.groupId());
                assertTrue(leaveNull.left());
                assertEquals(12L, api.sendGroupMessage(7L, "Hello").get(5, TimeUnit.SECONDS).id());
                assertEquals(1, api.getGroupHistory(7L, 20, null).get(5, TimeUnit.SECONDS).size());
                api.logout().get(5, TimeUnit.SECONDS);
            }
            serverThread.join(2000);
        }
    }
}
