package user.network;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import shared.SocketAction;
import shared.SocketResponse;
import shared.dto.ChangePasswordRequestDTO;
import shared.dto.DirectConversationSummaryDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.DmHistoryRequestDTO;
import shared.dto.DmSearchLocalRequestDTO;
import shared.dto.ForgotPasswordRequestDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendRespondRequestDTO;
import shared.dto.GlobalSearchHitDTO;
import shared.dto.GlobalSearchRequestDTO;
import shared.dto.GroupAddMemberRequestDTO;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberActionDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.GroupRefDTO;
import shared.dto.GroupRenameRequestDTO;
import shared.dto.GroupSendMessageRequestDTO;
import shared.dto.HideMessagesRequestDTO;
import shared.dto.KeywordFilterDTO;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.LlmSuggestResponseDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.SendDirectMessageRequestDTO;
import shared.dto.SpamReportDTO;
import shared.dto.SpamReportRequestDTO;
import shared.dto.UpdateProfileRequestDTO;
import shared.dto.UserDTO;
import shared.dto.UserTargetDTO;
import user.presentation.UserUiModel.FriendRespondResult;
import user.presentation.UserUiModel.GroupDetailResult;
import user.presentation.UserUiModel.GroupLeaveResult;

/**
 * Facade định kiểu cho toàn bộ 35 SocketAction của phân hệ User.
 */
public final class UserServiceClient {
    private static final Type USER_LIST_TYPE = new TypeToken<List<UserDTO>>() {}.getType();
    private static final Type FRIEND_REQ_LIST_TYPE = new TypeToken<List<FriendRequestDTO>>() {}.getType();
    private static final Type DM_CONV_LIST_TYPE = new TypeToken<List<DirectConversationSummaryDTO>>() {}.getType();
    private static final Type DM_MSG_LIST_TYPE = new TypeToken<List<DirectMessageDTO>>() {}.getType();
    private static final Type GLOBAL_HIT_LIST_TYPE = new TypeToken<List<GlobalSearchHitDTO>>() {}.getType();
    private static final Type GROUP_LIST_TYPE = new TypeToken<List<GroupDTO>>() {}.getType();
    private static final Type GROUP_MEMBER_LIST_TYPE = new TypeToken<List<GroupMemberDTO>>() {}.getType();
    private static final Type GROUP_MSG_LIST_TYPE = new TypeToken<List<GroupMessageDTO>>() {}.getType();

    private final UserSocketClient socket;
    private final Gson gson;

    public UserServiceClient(UserSocketClient socket) {
        this.socket = Objects.requireNonNull(socket, "socket");
        this.gson = socket.gson();
    }

    // -------------------------------------------------------------------------
    // Auth & Hồ sơ (7)
    // -------------------------------------------------------------------------
    public CompletableFuture<UserDTO> register(RegisterRequestDTO dto) {
        return call(SocketAction.AUTH_REGISTER, dto, p -> getObj(p, "user", UserDTO.class));
    }

    public CompletableFuture<UserDTO> login(String username, String password) {
        return socket.authenticate(username, password);
    }

    public CompletableFuture<Void> logout() {
        return socket.logout();
    }

    public CompletableFuture<String> forgotPassword(String identity) {
        return call(SocketAction.AUTH_FORGOT_PASSWORD, new ForgotPasswordRequestDTO(identity),
                p -> getString(p, "message", "Mật khẩu mới đã được gửi tới email đăng ký."));
    }

    public CompletableFuture<Void> changePassword(String currentPassword, String newPassword) {
        return call(SocketAction.AUTH_CHANGE_PASSWORD,
                new ChangePasswordRequestDTO(currentPassword, newPassword), p -> {
                    socket.updateActivePassword(newPassword);
                    return null;
                });
    }

    public CompletableFuture<UserDTO> getProfile() {
        return call(SocketAction.USER_GET_PROFILE, null, p -> getObj(p, "user", UserDTO.class));
    }

    public CompletableFuture<UserDTO> updateProfile(UpdateProfileRequestDTO dto) {
        return call(SocketAction.USER_UPDATE_PROFILE, dto, p -> getObj(p, "user", UserDTO.class));
    }

    // -------------------------------------------------------------------------
    // Bạn bè & Chặn (8)
    // -------------------------------------------------------------------------
    public CompletableFuture<List<UserDTO>> listFriends(String keyword) {
        return call(SocketAction.FRIEND_LIST, new KeywordFilterDTO(keyword),
                p -> getList(p, "friends", USER_LIST_TYPE));
    }

    public CompletableFuture<List<UserDTO>> listOnlineFriends(String keyword) {
        return call(SocketAction.FRIEND_ONLINE_LIST, new KeywordFilterDTO(keyword),
                p -> getList(p, "friends", USER_LIST_TYPE));
    }

    public CompletableFuture<List<FriendRequestDTO>> listFriendRequests(String keyword) {
        return call(SocketAction.FRIEND_REQUEST_LIST, new KeywordFilterDTO(keyword),
                p -> getList(p, "requests", FRIEND_REQ_LIST_TYPE));
    }

    public CompletableFuture<List<UserDTO>> searchUsers(String keyword) {
        return call(SocketAction.FRIEND_SEARCH_USERS, new KeywordFilterDTO(keyword),
                p -> getList(p, "users", USER_LIST_TYPE));
    }

    public CompletableFuture<FriendRequestDTO> sendFriendRequest(long targetUserId) {
        return call(SocketAction.FRIEND_SEND_REQUEST, new UserTargetDTO(targetUserId),
                p -> getObj(p, "request", FriendRequestDTO.class));
    }

    public CompletableFuture<FriendRespondResult> respondFriendRequest(long requestId, boolean accept) {
        return call(SocketAction.FRIEND_RESPOND_REQUEST, new FriendRespondRequestDTO(requestId, accept), p -> {
            FriendRequestDTO req = getObj(p, "request", FriendRequestDTO.class);
            boolean created = getBool(p, "friendshipCreated", accept);
            return new FriendRespondResult(req, created);
        });
    }

    public CompletableFuture<Boolean> unfriend(long targetUserId) {
        return call(SocketAction.FRIEND_UNFRIEND, new UserTargetDTO(targetUserId),
                p -> getBool(p, "removed", true));
    }

    public CompletableFuture<Long> blockUser(long targetUserId) {
        return call(SocketAction.FRIEND_BLOCK, new UserTargetDTO(targetUserId),
                p -> getLong(p, "blockedUserId", targetUserId));
    }

    // -------------------------------------------------------------------------
    // Chat 1-1, Tìm kiếm, Spam & LLM (10)
    // -------------------------------------------------------------------------
    public CompletableFuture<List<DirectConversationSummaryDTO>> listDmConversations() {
        return call(SocketAction.DM_CONVERSATION_LIST, null,
                p -> getList(p, "conversations", DM_CONV_LIST_TYPE));
    }

    public CompletableFuture<DirectMessageDTO> sendDirectMessage(long receiverId, String content) {
        return call(SocketAction.DM_SEND, new SendDirectMessageRequestDTO(receiverId, content),
                p -> getObj(p, "message", DirectMessageDTO.class));
    }

    public CompletableFuture<List<DirectMessageDTO>> getDmHistory(
            long partnerId, Integer limit, Long beforeMessageId) {
        return call(SocketAction.DM_HISTORY, new DmHistoryRequestDTO(partnerId, limit, beforeMessageId),
                p -> getList(p, "messages", DM_MSG_LIST_TYPE));
    }

    public CompletableFuture<Integer> markDmRead(long partnerId) {
        return call(SocketAction.DM_MARK_READ, new UserTargetDTO(partnerId),
                p -> getInt(p, "updatedCount", 0));
    }

    public CompletableFuture<Long> clearDmHistory(long partnerId) {
        return call(SocketAction.DM_CLEAR_ALL, new UserTargetDTO(partnerId),
                p -> getLong(p, "lastClearedMessageId", 0L));
    }

    public CompletableFuture<Integer> hideDmMessages(long partnerId, List<Long> messageIds) {
        return call(SocketAction.DM_HIDE_MESSAGES, new HideMessagesRequestDTO(partnerId, messageIds),
                p -> getInt(p, "hiddenCount", 0));
    }

    public CompletableFuture<List<DirectMessageDTO>> searchDmLocal(
            long partnerId, String keyword, Integer limit) {
        return call(SocketAction.DM_SEARCH_LOCAL, new DmSearchLocalRequestDTO(partnerId, keyword, limit),
                p -> getList(p, "messages", DM_MSG_LIST_TYPE));
    }

    public CompletableFuture<List<GlobalSearchHitDTO>> searchGlobal(String keyword, Integer limit) {
        return call(SocketAction.SEARCH_GLOBAL, new GlobalSearchRequestDTO(keyword, limit),
                p -> getList(p, "hits", GLOBAL_HIT_LIST_TYPE));
    }

    public CompletableFuture<SpamReportDTO> submitSpamReport(long reportedUserId, String reason) {
        return call(SocketAction.SPAM_REPORT_SUBMIT, new SpamReportRequestDTO(reportedUserId, reason),
                p -> getObj(p, "report", SpamReportDTO.class));
    }

    public CompletableFuture<LlmSuggestResponseDTO> suggestLlm(LlmSuggestRequestDTO dto) {
        return call(SocketAction.LLM_SUGGEST, dto, p -> gson.fromJson(p, LlmSuggestResponseDTO.class));
    }

    // -------------------------------------------------------------------------
    // Nhóm chat & AES-GCM (10)
    // -------------------------------------------------------------------------
    public CompletableFuture<List<GroupDTO>> listGroups() {
        return call(SocketAction.GROUP_LIST, null, p -> getList(p, "groups", GROUP_LIST_TYPE));
    }

    public CompletableFuture<GroupDetailResult> createGroup(GroupCreateRequestDTO dto) {
        return call(SocketAction.GROUP_CREATE, dto, p -> new GroupDetailResult(
                getObj(p, "group", GroupDTO.class),
                getList(p, "members", GROUP_MEMBER_LIST_TYPE)));
    }

    public CompletableFuture<GroupDTO> renameGroup(long groupId, String newName) {
        return call(SocketAction.GROUP_RENAME, new GroupRenameRequestDTO(groupId, newName),
                p -> getObj(p, "group", GroupDTO.class));
    }

    public CompletableFuture<GroupDetailResult> getGroupDetail(long groupId) {
        return call(SocketAction.GROUP_DETAIL, new GroupRefDTO(groupId, null, null),
                p -> new GroupDetailResult(
                        getObj(p, "group", GroupDTO.class),
                        getList(p, "members", GROUP_MEMBER_LIST_TYPE)));
    }

    public CompletableFuture<GroupMemberDTO> addGroupMember(long groupId, String username) {
        return call(SocketAction.GROUP_ADD_MEMBER, new GroupAddMemberRequestDTO(groupId, username),
                p -> getObj(p, "member", GroupMemberDTO.class));
    }

    public CompletableFuture<GroupMemberDTO> assignGroupAdmin(long groupId, long targetUserId) {
        return call(SocketAction.GROUP_ASSIGN_ADMIN, new GroupMemberActionDTO(groupId, targetUserId),
                p -> getObj(p, "member", GroupMemberDTO.class));
    }

    public CompletableFuture<Void> removeGroupMember(long groupId, long targetUserId) {
        return call(SocketAction.GROUP_REMOVE_MEMBER, new GroupMemberActionDTO(groupId, targetUserId), p -> null);
    }

    public CompletableFuture<GroupLeaveResult> leaveGroup(long groupId) {
        return call(SocketAction.GROUP_LEAVE, new GroupRefDTO(groupId, null, null), p -> {
            if (p == null || !p.isJsonObject()) {
                return new GroupLeaveResult(groupId, true, null);
            }
            JsonObject obj = p.getAsJsonObject();
            long gid = getLong(p, "groupId", groupId);
            boolean left = getBool(p, "left", true);
            JsonElement promotedEl = obj.get("promotedAdminUserId");
            Long promoted = (promotedEl == null || promotedEl.isJsonNull()) ? null : promotedEl.getAsLong();
            return new GroupLeaveResult(gid, left, promoted);
        });
    }

    public CompletableFuture<GroupMessageDTO> sendGroupMessage(long groupId, String content) {
        return call(SocketAction.GROUP_SEND_MESSAGE, new GroupSendMessageRequestDTO(groupId, content),
                p -> getObj(p, "message", GroupMessageDTO.class));
    }

    public CompletableFuture<List<GroupMessageDTO>> getGroupHistory(
            long groupId, Integer limit, Long beforeMessageId) {
        return call(SocketAction.GROUP_HISTORY, new GroupRefDTO(groupId, limit, beforeMessageId),
                p -> getList(p, "messages", GROUP_MSG_LIST_TYPE));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------
    @FunctionalInterface
    private interface PayloadExtractor<T> {
        T extract(JsonElement payload);
    }

    private <T> CompletableFuture<T> call(
            SocketAction action, Object requestPayload, PayloadExtractor<T> extractor) {
        return socket.sendAsync(action, requestPayload).thenApply(resp -> {
            requireSuccess(resp);
            return extractor.extract(resp.payload());
        });
    }

    private static void requireSuccess(SocketResponse resp) {
        if (resp == null) {
            throw new UserSocketException("Phản hồi từ máy chủ không hợp lệ.", true);
        }
        if (!resp.isSuccess()) {
            throw new UserSocketException(
                    resp.error() != null && !resp.error().isBlank() ? resp.error() : "Thao tác thất bại.",
                    false);
        }
    }

    private <T> T getObj(JsonElement payload, String key, Class<T> type) {
        if (payload == null || !payload.isJsonObject()) {
            return null;
        }
        JsonElement el = payload.getAsJsonObject().get(key);
        return el == null || el.isJsonNull() ? null : gson.fromJson(el, type);
    }

    private <T> List<T> getList(JsonElement payload, String key, Type listType) {
        if (payload == null || !payload.isJsonObject()) {
            return List.of();
        }
        JsonElement el = payload.getAsJsonObject().get(key);
        if (el == null || el.isJsonNull()) {
            return List.of();
        }
        List<T> parsed = gson.fromJson(el, listType);
        return parsed != null ? parsed : List.of();
    }

    private static String getString(JsonElement payload, String key, String fallback) {
        if (payload == null || !payload.isJsonObject()) {
            return fallback;
        }
        JsonElement el = payload.getAsJsonObject().get(key);
        return el == null || el.isJsonNull() ? fallback : el.getAsString();
    }

    private static boolean getBool(JsonElement payload, String key, boolean fallback) {
        if (payload == null || !payload.isJsonObject()) {
            return fallback;
        }
        JsonElement el = payload.getAsJsonObject().get(key);
        return el == null || el.isJsonNull() ? fallback : el.getAsBoolean();
    }

    private static int getInt(JsonElement payload, String key, int fallback) {
        if (payload == null || !payload.isJsonObject()) {
            return fallback;
        }
        JsonElement el = payload.getAsJsonObject().get(key);
        return el == null || el.isJsonNull() ? fallback : el.getAsInt();
    }

    private static long getLong(JsonElement payload, String key, long fallback) {
        if (payload == null || !payload.isJsonObject()) {
            return fallback;
        }
        JsonElement el = payload.getAsJsonObject().get(key);
        return el == null || el.isJsonNull() ? fallback : el.getAsLong();
    }
}
