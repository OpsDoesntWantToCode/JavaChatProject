package server.dispatcher;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.LongFunction;
import java.util.logging.Level;
import java.util.logging.Logger;
import server.network.ClientSession;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;

/**
 * Bộ định tuyến gói tin TCP Socket 5 trường theo SocketAction.
 * Kiểm tra xác thực, phân quyền ADMIN_*, chặn PUSH_* từ client và cô lập ngoại lệ.
 */
public final class Dispatcher {
    private static final Logger LOGGER = Logger.getLogger(Dispatcher.class.getName());
    private static final Set<SocketAction> PUBLIC_ACTIONS = EnumSet.of(
            SocketAction.AUTH_REGISTER,
            SocketAction.AUTH_LOGIN,
            SocketAction.AUTH_FORGOT_PASSWORD
    );

    private final Gson gson;
    private final Map<SocketAction, BiFunction<SocketRequest, ClientSession, SocketResponse>> routes =
            new ConcurrentHashMap<>();
    private volatile LongFunction<String> sessionActiveValidator;

    public Dispatcher() {
        this(new Gson());
    }

    public Dispatcher(Gson gson) {
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    public void setSessionActiveValidator(LongFunction<String> sessionActiveValidator) {
        this.sessionActiveValidator = sessionActiveValidator;
    }

    public String validateSessionActive(long userId) {
        LongFunction<String> validator = this.sessionActiveValidator;
        return validator == null ? null : validator.apply(userId);
    }

    public void register(
            SocketAction action,
            BiFunction<SocketRequest, ClientSession, SocketResponse> handler
    ) {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(handler, "handler");
        routes.put(action, handler);
    }

    public Gson gson() {
        return gson;
    }

    public String dispatchJson(String rawJson, ClientSession session) {
        if (rawJson == null || rawJson.isBlank()) {
            return gson.toJson(SocketResponse.error(null, "Gói tin yêu cầu không hợp lệ."));
        }
        try {
            SocketRequest request = gson.fromJson(rawJson, SocketRequest.class);
            return gson.toJson(dispatch(request, session));
        } catch (JsonSyntaxException ex) {
            LOGGER.log(Level.WARNING, "Nhận gói JSON sai cú pháp từ client", ex);
            return gson.toJson(SocketResponse.error(null, "Định dạng JSON không hợp lệ."));
        }
    }

    public SocketResponse dispatch(SocketRequest request, ClientSession session) {
        if (request == null || request.action() == null) {
            return SocketResponse.error(null, "Gói tin yêu cầu không hợp lệ.");
        }

        SocketAction action = request.action();
        if (session == null) {
            return SocketResponse.error(action, "Phiên kết nối không hợp lệ.");
        }
        if (action.name().startsWith("PUSH_")) {
            return SocketResponse.error(action, "Hành động không hợp lệ từ client.");
        }
        if (!PUBLIC_ACTIONS.contains(action) && !session.isAuthenticated()) {
            return SocketResponse.error(action, "Phiên làm việc chưa đăng nhập hoặc đã hết hạn.");
        }
        if (!PUBLIC_ACTIONS.contains(action) && action != SocketAction.AUTH_LOGOUT) {
            String inactiveReason = validateSessionActive(session.userId());
            if (inactiveReason != null) {
                session.clear();
                return SocketResponse.error(action, inactiveReason);
            }
        }
        if (action.name().startsWith("ADMIN_") && !session.isAdmin()) {
            return SocketResponse.error(action, "Không có quyền truy cập chức năng quản trị.");
        }

        BiFunction<SocketRequest, ClientSession, SocketResponse> handler = routes.get(action);
        if (handler == null) {
            return SocketResponse.error(action, "Chức năng chưa được hỗ trợ trên máy chủ.");
        }

        try {
            SocketResponse response = handler.apply(request, session);
            return response != null
                    ? response
                    : SocketResponse.error(action, "Máy chủ không tạo được phản hồi.");
        } catch (RuntimeException ex) {
            LOGGER.log(Level.SEVERE, "Lỗi xử lý action " + action, ex);
            return SocketResponse.error(action, "Lỗi xử lý yêu cầu trên máy chủ.");
        }
    }
}
