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
import shared.dto.DirectMessageDTO;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.LlmSuggestResponseDTO;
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
                    while ((line = in.readLine()) != null) {
                        SocketRequest req = GSON.fromJson(line, SocketRequest.class);
                        SocketResponse resp = switch (req.action()) {
                            case FRIEND_LIST -> SocketResponse.success(req.action(), GSON.toJsonTree(Map.of(
                                    "friends", List.of(new UserDTO(2L, "lan.nguyen", "Nguyễn Thị Lan", null, null,
                                            "FEMALE", "lan@test.vn", "ACTIVE", "USER", true, null, null)))));
                            case DM_SEND -> SocketResponse.success(req.action(), GSON.toJsonTree(Map.of(
                                    "message", new DirectMessageDTO(99L, 1L, "minh.dev", "Minh", 2L, "Alo", false, "2026-12-03T10:00:00+07:00"))));
                            case LLM_SUGGEST -> SocketResponse.success(req.action(), GSON.toJsonTree(
                                    new LlmSuggestResponseDTO("Chào bạn, mình hỗ trợ ngay nhé.", "gpt-4o-mini")));
                            case GROUP_CREATE -> SocketResponse.success(req.action(), GSON.toJsonTree(Map.of(
                                    "group", new GroupDTO(7L, "Đồ án", 1L, "minh.dev", true, 2, "2026-12-03T10:00:00+07:00"),
                                    "members", List.of(new GroupMemberDTO(7L, 1L, "minh.dev", "Minh", true, true, "2026-12-03T10:00:00+07:00")))));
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
            }
            serverThread.join(2000);
        }
    }
}
