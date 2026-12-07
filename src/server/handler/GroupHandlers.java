package server.handler;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.Objects;
import server.network.ClientSession;
import server.service.GroupService;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.GroupAddMemberRequestDTO;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupMemberActionDTO;
import shared.dto.GroupRefDTO;
import shared.dto.GroupRenameRequestDTO;
import shared.dto.GroupSendMessageRequestDTO;

/**
 * Handler socket cho 10 action Nhóm chat &amp; Mã hóa AES-GCM.
 */
public final class GroupHandlers {
    private final GroupService service;
    private final Gson gson;

    public GroupHandlers(GroupService service, Gson gson) {
        this.service = Objects.requireNonNull(service, "service");
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    public SocketResponse handleList(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_LIST, () ->
                HandlerSupport.obj("groups", gson.toJsonTree(service.listGroups(session.userId()))));
    }

    public SocketResponse handleCreate(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_CREATE, () -> {
            GroupCreateRequestDTO dto = HandlerSupport.parse(gson, req, GroupCreateRequestDTO.class, true);
            GroupService.GroupDetailResult res = service.createGroup(session.userId(), dto);
            JsonObject out = HandlerSupport.obj("group", gson.toJsonTree(res.group()));
            out.add("members", gson.toJsonTree(res.members()));
            return out;
        });
    }

    public SocketResponse handleRename(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_RENAME, () -> {
            GroupRenameRequestDTO dto = HandlerSupport.parse(gson, req, GroupRenameRequestDTO.class, true);
            return HandlerSupport.obj("group", gson.toJsonTree(service.renameGroup(
                    session.userId(), dto == null ? 0L : dto.groupId(), dto == null ? null : dto.newName())));
        });
    }

    public SocketResponse handleDetail(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_DETAIL, () -> {
            GroupRefDTO dto = HandlerSupport.parse(gson, req, GroupRefDTO.class, true);
            GroupService.GroupDetailResult res = service.getGroupDetail(
                    session.userId(), dto == null ? 0L : dto.groupId());
            JsonObject out = HandlerSupport.obj("group", gson.toJsonTree(res.group()));
            out.add("members", gson.toJsonTree(res.members()));
            return out;
        });
    }

    public SocketResponse handleAddMember(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_ADD_MEMBER, () -> {
            GroupAddMemberRequestDTO dto = HandlerSupport.parse(gson, req, GroupAddMemberRequestDTO.class, true);
            return HandlerSupport.obj("member", gson.toJsonTree(service.addMember(
                    session.userId(), dto == null ? 0L : dto.groupId(), dto == null ? null : dto.username())));
        });
    }

    public SocketResponse handleAssignAdmin(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_ASSIGN_ADMIN, () -> {
            GroupMemberActionDTO dto = HandlerSupport.parse(gson, req, GroupMemberActionDTO.class, true);
            return HandlerSupport.obj("member", gson.toJsonTree(service.assignAdmin(
                    session.userId(), dto == null ? 0L : dto.groupId(), dto == null ? 0L : dto.targetUserId())));
        });
    }

    public SocketResponse handleRemoveMember(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_REMOVE_MEMBER, () -> {
            GroupMemberActionDTO dto = HandlerSupport.parse(gson, req, GroupMemberActionDTO.class, true);
            long groupId = dto == null ? 0L : dto.groupId();
            long targetUserId = dto == null ? 0L : dto.targetUserId();
            service.removeMember(session.userId(), groupId, targetUserId);
            JsonObject out = new JsonObject();
            out.addProperty("groupId", groupId);
            out.addProperty("removedUserId", targetUserId);
            return out;
        });
    }

    public SocketResponse handleLeave(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_LEAVE, () -> {
            GroupRefDTO dto = HandlerSupport.parse(gson, req, GroupRefDTO.class, true);
            GroupService.LeaveResult res = service.leaveGroup(
                    session.userId(), dto == null ? 0L : dto.groupId());
            JsonObject out = new JsonObject();
            out.addProperty("groupId", res.groupId());
            out.addProperty("left", res.left());
            if (res.promotedAdminUserId() != null) {
                out.addProperty("promotedAdminUserId", res.promotedAdminUserId());
            } else {
                out.add("promotedAdminUserId", com.google.gson.JsonNull.INSTANCE);
            }
            return out;
        });
    }

    public SocketResponse handleSendMessage(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_SEND_MESSAGE, () -> {
            GroupSendMessageRequestDTO dto = HandlerSupport.parse(gson, req, GroupSendMessageRequestDTO.class, true);
            return HandlerSupport.obj("message", gson.toJsonTree(service.sendMessage(session.userId(), dto)));
        });
    }

    public SocketResponse handleHistory(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.GROUP_HISTORY, () -> {
            GroupRefDTO dto = HandlerSupport.parse(gson, req, GroupRefDTO.class, true);
            return HandlerSupport.obj("messages", gson.toJsonTree(service.getHistory(session.userId(), dto)));
        });
    }
}
