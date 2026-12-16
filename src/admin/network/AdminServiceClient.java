package admin.network;

import admin.network.AdminResults.ChartResult;
import admin.network.AdminResults.GroupDetailResult;
import admin.network.AdminResults.SpamLockResult;
import admin.network.AdminResults.StatusChangeResult;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import shared.SocketAction;
import shared.SocketResponse;
import shared.dto.ActiveUserStatsDTO;
import shared.dto.AdminDateRangeDTO;
import shared.dto.AdminGroupRefDTO;
import shared.dto.AdminLoginHistoryFilterDTO;
import shared.dto.AdminPasswordResetDTO;
import shared.dto.AdminSpamLockDTO;
import shared.dto.AdminUserCreateDTO;
import shared.dto.AdminUserFilterDTO;
import shared.dto.AdminUserRefDTO;
import shared.dto.AdminUserStatusDTO;
import shared.dto.AdminUserUpdateDTO;
import shared.dto.AdminYearDTO;
import shared.dto.FriendStatsDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.LoginHistoryDTO;
import shared.dto.LoginRequestDTO;
import shared.dto.MonthCountDTO;
import shared.dto.SpamReportDTO;
import shared.dto.UserDTO;

/** Facade định kiểu cho 17 action {@code ADMIN_*} cùng đăng nhập/đăng xuất của phân hệ Admin. */
public final class AdminServiceClient {
    private static final String MSG_FAILED = "Thao tác thất bại.";
    private static final Type USERS = new TypeToken<List<UserDTO>>() { }.getType();
    private static final Type HISTORY = new TypeToken<List<LoginHistoryDTO>>() { }.getType();
    private static final Type GROUPS = new TypeToken<List<GroupDTO>>() { }.getType();
    private static final Type MEMBERS = new TypeToken<List<GroupMemberDTO>>() { }.getType();
    private static final Type REPORTS = new TypeToken<List<SpamReportDTO>>() { }.getType();
    private static final Type FRIEND_STATS = new TypeToken<List<FriendStatsDTO>>() { }.getType();
    private static final Type ACTIVE_STATS = new TypeToken<List<ActiveUserStatsDTO>>() { }.getType();
    private static final Type MONTHS = new TypeToken<List<MonthCountDTO>>() { }.getType();
    private static final Type YEARS = new TypeToken<List<Integer>>() { }.getType();

    private final AdminSocketClient socket;
    private final Gson gson = new Gson();

    public AdminServiceClient(AdminSocketClient socket) {
        this.socket = Objects.requireNonNull(socket, "socket");
    }

    // ---- Auth ----

    public CompletableFuture<UserDTO> login(String username, String password) {
        return call(SocketAction.AUTH_LOGIN, new LoginRequestDTO(username, password, "ADMIN"),
                p -> obj(p, "user", UserDTO.class), "user")
                .thenCompose(user -> {
                    if (!"ADMIN".equals(user.role())) {
                        return logout().thenCompose(ignored -> CompletableFuture.<UserDTO>failedFuture(
                                new AdminClientException("Tài khoản này không có quyền quản trị.", false)));
                    }
                    return CompletableFuture.completedFuture(user);
                });
    }

    /** Best-effort: luôn đóng socket và hoàn tất bình thường. */
    public CompletableFuture<Void> logout() {
        if (!socket.isConnected()) {
            return CompletableFuture.completedFuture(null);
        }
        return socket.send(SocketAction.AUTH_LOGOUT, null).handle((resp, error) -> {
            socket.disconnect();
            return null;
        });
    }

    // ---- H3: người dùng ----

    public CompletableFuture<List<UserDTO>> listUsers(AdminUserFilterDTO filter) {
        return call(SocketAction.ADMIN_USER_LIST, filter, p -> list(p, "users", USERS), "users");
    }

    public CompletableFuture<UserDTO> createUser(AdminUserCreateDTO dto) {
        return call(SocketAction.ADMIN_USER_CREATE, dto, p -> obj(p, "user", UserDTO.class), "user");
    }

    public CompletableFuture<UserDTO> updateUser(AdminUserUpdateDTO dto) {
        return call(SocketAction.ADMIN_USER_UPDATE, dto, p -> obj(p, "user", UserDTO.class), "user");
    }

    public CompletableFuture<StatusChangeResult> changeUserStatus(long userId, String status) {
        return call(SocketAction.ADMIN_USER_CHANGE_STATUS, new AdminUserStatusDTO(userId, status),
                p -> new StatusChangeResult(obj(p, "user", UserDTO.class), bool(p, "sessionRevoked")),
                "user", "sessionRevoked");
    }

    public CompletableFuture<Void> resetPassword(long userId, String newPassword) {
        return call(SocketAction.ADMIN_USER_RESET_PASSWORD,
                new AdminPasswordResetDTO(userId, Objects.requireNonNull(newPassword, "newPassword")),
                p -> null, "userId");
    }

    /** Khởi tạo lại mật khẩu: Server sinh mật khẩu ngẫu nhiên và gửi tới email của người dùng. */
    public CompletableFuture<Void> resetPasswordByEmail(long userId) {
        return call(SocketAction.ADMIN_USER_RESET_PASSWORD, new AdminPasswordResetDTO(userId, null),
                p -> null, "userId", "emailed");
    }

    public CompletableFuture<List<LoginHistoryDTO>> userLoginHistory(long userId, Integer limit) {
        return call(SocketAction.ADMIN_USER_LOGIN_HISTORY, new AdminUserRefDTO(userId, limit),
                p -> list(p, "history", HISTORY), "history");
    }

    public CompletableFuture<List<UserDTO>> userFriends(long userId) {
        return call(SocketAction.ADMIN_USER_FRIENDS, new AdminUserRefDTO(userId, null),
                p -> list(p, "friends", USERS), "friends");
    }

    public CompletableFuture<List<LoginHistoryDTO>> globalLoginHistory(AdminLoginHistoryFilterDTO filter) {
        return call(SocketAction.ADMIN_GLOBAL_LOGIN_HISTORY, filter, p -> list(p, "history", HISTORY), "history");
    }

    // ---- H4: nhóm, spam, thống kê ----

    public CompletableFuture<List<GroupDTO>> listGroups() {
        return call(SocketAction.ADMIN_GROUP_LIST, null, p -> list(p, "groups", GROUPS), "groups");
    }

    public CompletableFuture<GroupDetailResult> groupDetail(long groupId) {
        return call(SocketAction.ADMIN_GROUP_DETAIL, new AdminGroupRefDTO(groupId),
                p -> new GroupDetailResult(obj(p, "group", GroupDTO.class), list(p, "members", MEMBERS)),
                "group", "members");
    }

    public CompletableFuture<List<SpamReportDTO>> listSpamReports(LocalDate from, LocalDate to) {
        return call(SocketAction.ADMIN_SPAM_LIST, range(from, to), p -> list(p, "reports", REPORTS), "reports");
    }

    public CompletableFuture<SpamLockResult> lockReportedUser(long reportId) {
        return call(SocketAction.ADMIN_SPAM_LOCK_USER, new AdminSpamLockDTO(reportId),
                p -> new SpamLockResult(p.get("reportId").getAsLong(), obj(p, "user", UserDTO.class),
                        bool(p, "sessionRevoked")),
                "reportId", "user", "sessionRevoked");
    }

    public CompletableFuture<List<UserDTO>> newUsers(LocalDate from, LocalDate to) {
        return call(SocketAction.ADMIN_NEW_USERS_STATS, range(from, to), p -> list(p, "users", USERS), "users");
    }

    public CompletableFuture<List<FriendStatsDTO>> friendStats() {
        return call(SocketAction.ADMIN_FRIEND_STATS, null, p -> list(p, "stats", FRIEND_STATS), "stats");
    }

    public CompletableFuture<List<ActiveUserStatsDTO>> activeUsers(LocalDate from, LocalDate to) {
        return call(SocketAction.ADMIN_ACTIVE_USERS_STATS, range(from, to),
                p -> list(p, "stats", ACTIVE_STATS), "stats");
    }

    public CompletableFuture<ChartResult> registrationChart(Integer year) {
        return chart(SocketAction.ADMIN_CHART_REGISTRATIONS, year);
    }

    public CompletableFuture<ChartResult> activityChart(Integer year) {
        return chart(SocketAction.ADMIN_CHART_ACTIVITY, year);
    }

    // ---- Nội bộ ----

    private CompletableFuture<ChartResult> chart(SocketAction action, Integer year) {
        return call(action, new AdminYearDTO(year),
                p -> new ChartResult(p.get("year").getAsInt(), list(p, "months", MONTHS), list(p, "years", YEARS)),
                "year", "months", "years");
    }

    private static AdminDateRangeDTO range(LocalDate from, LocalDate to) {
        return new AdminDateRangeDTO(from == null ? null : from.toString(), to == null ? null : to.toString());
    }

    private <T> CompletableFuture<T> call(SocketAction action, Object payload,
                                          Function<JsonObject, T> mapper, String... requiredKeys) {
        return socket.send(action, payload).thenApply(resp -> {
            if (!SocketResponse.STATUS_SUCCESS.equals(resp.status())) {
                String error = resp.error();
                throw new AdminClientException(error == null || error.isBlank() ? MSG_FAILED : error, false);
            }
            JsonElement el = resp.payload();
            if (el == null || !el.isJsonObject()) {
                throw invalid();
            }
            JsonObject obj = el.getAsJsonObject();
            for (String key : requiredKeys) {
                JsonElement v = obj.get(key);
                if (v == null || v.isJsonNull()) {
                    throw invalid();
                }
            }
            try {
                return mapper.apply(obj);
            } catch (JsonParseException | IllegalStateException | UnsupportedOperationException
                     | NumberFormatException | NullPointerException ex) {
                throw invalid();
            }
        });
    }

    private <T> T obj(JsonObject p, String key, Class<T> type) {
        return gson.fromJson(p.get(key), type);
    }

    private <T> List<T> list(JsonObject p, String key, Type type) {
        JsonElement el = p.get(key);
        if (!el.isJsonArray()) {
            throw invalid();
        }
        List<T> items = gson.fromJson(el, type);
        return List.copyOf(items);
    }

    private static boolean bool(JsonObject p, String key) {
        return p.get(key).getAsBoolean();
    }

    private static AdminClientException invalid() {
        return new AdminClientException(AdminSocketClient.MSG_INVALID, false);
    }
}
