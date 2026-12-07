package server.handler;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.Objects;
import server.network.ClientSession;
import server.service.FriendService;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.FriendRespondRequestDTO;
import shared.dto.KeywordFilterDTO;
import shared.dto.UserTargetDTO;

/**
 * Handler socket cho 8 action Bạn bè, Chặn &amp; Tìm kiếm người dùng.
 */
public final class FriendHandlers {
    private final FriendService service;
    private final Gson gson;

    public FriendHandlers(FriendService service, Gson gson) {
        this.service = Objects.requireNonNull(service, "service");
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    public SocketResponse handleList(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.FRIEND_LIST, () -> {
            KeywordFilterDTO f = HandlerSupport.parse(gson, req, KeywordFilterDTO.class, false);
            return HandlerSupport.obj("friends",
                    gson.toJsonTree(service.listFriends(session.userId(), f == null ? null : f.keyword())));
        });
    }

    public SocketResponse handleOnlineList(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.FRIEND_ONLINE_LIST, () -> {
            KeywordFilterDTO f = HandlerSupport.parse(gson, req, KeywordFilterDTO.class, false);
            return HandlerSupport.obj("friends",
                    gson.toJsonTree(service.listOnlineFriends(session.userId(), f == null ? null : f.keyword())));
        });
    }

    public SocketResponse handleRequestList(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.FRIEND_REQUEST_LIST, () -> {
            KeywordFilterDTO f = HandlerSupport.parse(gson, req, KeywordFilterDTO.class, false);
            return HandlerSupport.obj("requests",
                    gson.toJsonTree(service.listPendingRequests(session.userId(), f == null ? null : f.keyword())));
        });
    }

    public SocketResponse handleSearchUsers(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.FRIEND_SEARCH_USERS, () -> {
            KeywordFilterDTO f = HandlerSupport.parse(gson, req, KeywordFilterDTO.class, true);
            return HandlerSupport.obj("users",
                    gson.toJsonTree(service.searchUsers(session.userId(), f == null ? null : f.keyword())));
        });
    }

    public SocketResponse handleSendRequest(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.FRIEND_SEND_REQUEST, () -> {
            UserTargetDTO dto = HandlerSupport.parse(gson, req, UserTargetDTO.class, true);
            return HandlerSupport.obj("request",
                    gson.toJsonTree(service.sendRequest(session.userId(), dto == null ? 0L : dto.targetUserId())));
        });
    }

    public SocketResponse handleRespondRequest(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.FRIEND_RESPOND_REQUEST, () -> {
            FriendRespondRequestDTO dto = HandlerSupport.parse(gson, req, FriendRespondRequestDTO.class, true);
            FriendService.RespondResult res = service.respondRequest(
                    session.userId(), dto == null ? 0L : dto.requestId(), dto != null && dto.accept());
            JsonObject out = HandlerSupport.obj("request", gson.toJsonTree(res.request()));
            out.addProperty("friendshipCreated", res.friendshipCreated());
            return out;
        });
    }

    public SocketResponse handleUnfriend(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.FRIEND_UNFRIEND, () -> {
            UserTargetDTO dto = HandlerSupport.parse(gson, req, UserTargetDTO.class, true);
            boolean removed = service.unfriend(session.userId(), dto == null ? 0L : dto.targetUserId());
            JsonObject out = new JsonObject();
            out.addProperty("removed", removed);
            return out;
        });
    }

    public SocketResponse handleBlock(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.FRIEND_BLOCK, () -> {
            UserTargetDTO dto = HandlerSupport.parse(gson, req, UserTargetDTO.class, true);
            long targetId = dto == null ? 0L : dto.targetUserId();
            service.blockUser(session.userId(), targetId);
            JsonObject out = new JsonObject();
            out.addProperty("blockedUserId", targetId);
            return out;
        });
    }
}
