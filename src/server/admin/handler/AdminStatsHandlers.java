package server.admin.handler;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.Objects;
import server.admin.service.AdminServiceException;
import server.admin.service.AdminStatsService;
import server.admin.service.AdminStatsService.ChartResult;
import server.admin.service.AdminStatsService.GroupDetail;
import server.admin.service.AdminUserService.StatusChangeResult;
import server.network.ClientSession;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.AdminDateRangeDTO;
import shared.dto.AdminGroupRefDTO;
import shared.dto.AdminSpamLockDTO;
import shared.dto.AdminYearDTO;

/** Handler socket cho 9 action nhóm, spam và thống kê của Admin: parse payload → Service → đóng gói phản hồi. */
public final class AdminStatsHandlers {
    static final String MSG_BAD_PAYLOAD = "Dữ liệu yêu cầu không hợp lệ.";

    @FunctionalInterface
    private interface Body {
        JsonElement run() throws AdminServiceException;
    }

    private final AdminStatsService service;
    private final Gson gson;

    public AdminStatsHandlers(AdminStatsService service, Gson gson) {
        this.service = Objects.requireNonNull(service, "service");
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    public SocketResponse handleGroupList(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_GROUP_LIST, () -> obj("groups", gson.toJsonTree(service.listGroups())));
    }

    public SocketResponse handleGroupDetail(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_GROUP_DETAIL, () -> {
            AdminGroupRefDTO dto = parse(req, AdminGroupRefDTO.class, true);
            GroupDetail d = service.groupDetail(dto);
            JsonObject out = obj("group", gson.toJsonTree(d.group()));
            out.add("members", gson.toJsonTree(d.members()));
            return out;
        });
    }

    public SocketResponse handleSpamList(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_SPAM_LIST, () -> {
            AdminDateRangeDTO dto = parse(req, AdminDateRangeDTO.class, false);
            return obj("reports", gson.toJsonTree(service.listSpam(dto)));
        });
    }

    public SocketResponse handleSpamLockUser(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_SPAM_LOCK_USER, () -> {
            AdminSpamLockDTO dto = parse(req, AdminSpamLockDTO.class, true);
            StatusChangeResult r = service.lockReportedUser(session.userId(), dto);
            JsonObject out = new JsonObject();
            out.addProperty("reportId", dto.reportId());
            out.add("user", gson.toJsonTree(r.user()));
            out.addProperty("sessionRevoked", r.sessionRevoked());
            return out;
        });
    }

    public SocketResponse handleNewUsers(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_NEW_USERS_STATS, () -> {
            AdminDateRangeDTO dto = parse(req, AdminDateRangeDTO.class, false);
            return obj("users", gson.toJsonTree(service.newUsers(dto)));
        });
    }

    public SocketResponse handleFriendStats(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_FRIEND_STATS, () -> obj("stats", gson.toJsonTree(service.friendStats())));
    }

    public SocketResponse handleActiveUsers(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_ACTIVE_USERS_STATS, () -> {
            AdminDateRangeDTO dto = parse(req, AdminDateRangeDTO.class, false);
            return obj("stats", gson.toJsonTree(service.activeUsers(dto)));
        });
    }

    public SocketResponse handleChartRegistrations(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_CHART_REGISTRATIONS, () -> {
            AdminYearDTO dto = parse(req, AdminYearDTO.class, false);
            return chart(service.chartRegistrations(dto));
        });
    }

    public SocketResponse handleChartActivity(SocketRequest req, ClientSession session) {
        return respond(SocketAction.ADMIN_CHART_ACTIVITY, () -> {
            AdminYearDTO dto = parse(req, AdminYearDTO.class, false);
            return chart(service.chartActivity(dto));
        });
    }

    private JsonObject chart(ChartResult r) {
        JsonObject out = new JsonObject();
        out.addProperty("year", r.year());
        out.add("months", gson.toJsonTree(r.months()));
        out.add("years", gson.toJsonTree(r.years()));
        return out;
    }

    private SocketResponse respond(SocketAction action, Body body) {
        try {
            return SocketResponse.success(action, body.run());
        } catch (AdminServiceException ex) {
            return SocketResponse.error(action, ex.getMessage());
        }
    }

    /** Payload {@code null}/{@code {}} cho DTO tùy chọn trả {@code null}; sai hình dạng/kiểu → lỗi chung. */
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
