package server.admin.handler;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.Objects;
import server.admin.service.AdminServiceException;
import server.admin.service.AdminUserService;
import server.admin.service.AdminUserService.StatusChangeResult;
import server.network.ClientSession;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.AdminLoginHistoryFilterDTO;
import shared.dto.AdminPasswordResetDTO;
import shared.dto.AdminUserCreateDTO;
import shared.dto.AdminUserFilterDTO;
import shared.dto.AdminUserRefDTO;
import shared.dto.AdminUserStatusDTO;
import shared.dto.AdminUserUpdateDTO;

/** Handler socket cho 8 action quản lý user của Admin: parse payload → Service → đóng gói phản hồi. */
public final class AdminUserHandlers {
    static final String MSG_BAD_PAYLOAD = "Dữ liệu yêu cầu không hợp lệ.";

    @FunctionalInterface
    private interface Body {
        JsonElement run() throws AdminServiceException;
    }

    private final AdminUserService service;
    private final Gson gson;

    public AdminUserHandlers(AdminUserService service, Gson gson) {
        this.service = Objects.requireNonNull(service, "service");
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    public SocketResponse handleList(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_USER_LIST, () -> {
            AdminUserFilterDTO f = parse(req, AdminUserFilterDTO.class, false);
            return obj("users", gson.toJsonTree(service.listUsers(f)));
        });
    }

    public SocketResponse handleCreate(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_USER_CREATE, () -> {
            AdminUserCreateDTO dto = parse(req, AdminUserCreateDTO.class, true);
            return obj("user", gson.toJsonTree(service.createUser(dto)));
        });
    }

    public SocketResponse handleUpdate(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_USER_UPDATE, () -> {
            AdminUserUpdateDTO dto = parse(req, AdminUserUpdateDTO.class, true);
            return obj("user", gson.toJsonTree(service.updateUser(dto)));
        });
    }

    public SocketResponse handleChangeStatus(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_USER_CHANGE_STATUS, () -> {
            AdminUserStatusDTO dto = parse(req, AdminUserStatusDTO.class, true);
            StatusChangeResult r = service.changeStatus(session.userId(), dto);
            JsonObject out = obj("user", gson.toJsonTree(r.user()));
            out.addProperty("sessionRevoked", r.sessionRevoked());
            return out;
        });
    }

    public SocketResponse handleResetPassword(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_USER_RESET_PASSWORD, () -> {
            AdminPasswordResetDTO dto = parse(req, AdminPasswordResetDTO.class, true);
            boolean emailed = service.resetPassword(dto);
            JsonObject out = new JsonObject();
            out.addProperty("userId", dto.userId());
            out.addProperty("emailed", emailed);
            return out;
        });
    }

    public SocketResponse handleLoginHistory(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_USER_LOGIN_HISTORY, () -> {
            AdminUserRefDTO dto = parse(req, AdminUserRefDTO.class, true);
            return obj("history", gson.toJsonTree(service.userLoginHistory(dto)));
        });
    }

    public SocketResponse handleFriends(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_USER_FRIENDS, () -> {
            AdminUserRefDTO dto = parse(req, AdminUserRefDTO.class, true);
            return obj("friends", gson.toJsonTree(service.friends(dto)));
        });
    }

    public SocketResponse handleGlobalLoginHistory(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_GLOBAL_LOGIN_HISTORY, () -> {
            AdminLoginHistoryFilterDTO dto = parse(req, AdminLoginHistoryFilterDTO.class, false);
            return obj("history", gson.toJsonTree(service.globalLoginHistory(dto)));
        });
    }

    private SocketResponse respond(SocketAction action, Body body) {
        try {
            return SocketResponse.success(action, body.run());
        } catch (AdminServiceException ex) {
            return SocketResponse.error(action, ex.getMessage());
        }
    }

    /**
     * Parse payload thành DTO. {@code required=false}: payload {@code null}/{@code {}} cho DTO rỗng ({@code null}).
     * Payload có mặt nhưng không phải JSON object hoặc sai kiểu → lỗi "Dữ liệu yêu cầu không hợp lệ.".
     */
    private <T> T parse(SocketRequest req, Class<T> type, boolean required) {
        JsonElement payload = req.payload();
        if (payload == null || payload.isJsonNull()) {
            if (required) {
                throw new AdminServiceException(MSG_BAD_PAYLOAD);
            }
            return null;
        }
        if (!payload.isJsonObject()) {
            throw new AdminServiceException(MSG_BAD_PAYLOAD);
        }
        try {
            return gson.fromJson(payload, type);
        } catch (JsonParseException ex) {
            throw new AdminServiceException(MSG_BAD_PAYLOAD);
        }
    }

    private static JsonObject obj(String key, JsonElement value) {
        JsonObject o = new JsonObject();
        o.add(key, value);
        return o;
    }
}
