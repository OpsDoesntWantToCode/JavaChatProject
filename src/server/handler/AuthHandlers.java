package server.handler;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.Objects;
import server.network.ClientSession;
import server.service.AuthService;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.ChangePasswordRequestDTO;
import shared.dto.ForgotPasswordRequestDTO;
import shared.dto.LoginRequestDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UpdateProfileRequestDTO;

/**
 * Handler socket cho 7 action Auth &amp; Hồ sơ.
 */
public final class AuthHandlers {
    private final AuthService service;
    private final Gson gson;

    public AuthHandlers(AuthService service, Gson gson) {
        this.service = Objects.requireNonNull(service, "service");
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    public SocketResponse handleRegister(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.AUTH_REGISTER, () -> {
            RegisterRequestDTO dto = HandlerSupport.parse(gson, req, RegisterRequestDTO.class, true);
            return HandlerSupport.obj("user", gson.toJsonTree(service.register(dto)));
        });
    }

    public SocketResponse handleLogin(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.AUTH_LOGIN, () -> {
            LoginRequestDTO dto = HandlerSupport.parse(gson, req, LoginRequestDTO.class, true);
            return HandlerSupport.obj("user", gson.toJsonTree(service.login(dto, req.sessionId(), session)));
        });
    }

    public SocketResponse handleLogout(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.AUTH_LOGOUT, () -> {
            service.logout(session);
            JsonObject out = new JsonObject();
            out.addProperty("loggedOut", true);
            return out;
        });
    }

    public SocketResponse handleForgotPassword(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.AUTH_FORGOT_PASSWORD, () -> {
            ForgotPasswordRequestDTO dto = HandlerSupport.parse(gson, req, ForgotPasswordRequestDTO.class, true);
            service.forgotPassword(dto == null ? null : dto.identity());
            JsonObject out = new JsonObject();
            out.addProperty("message", "Mật khẩu mới đã được gửi tới email đăng ký của tài khoản.");
            return out;
        });
    }

    public SocketResponse handleChangePassword(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.AUTH_CHANGE_PASSWORD, () -> {
            ChangePasswordRequestDTO dto = HandlerSupport.parse(gson, req, ChangePasswordRequestDTO.class, true);
            service.changePassword(session.userId(), dto);
            JsonObject out = new JsonObject();
            out.addProperty("changed", true);
            return out;
        });
    }

    public SocketResponse handleGetProfile(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.USER_GET_PROFILE, () ->
                HandlerSupport.obj("user", gson.toJsonTree(service.getProfile(session.userId()))));
    }

    public SocketResponse handleUpdateProfile(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.USER_UPDATE_PROFILE, () -> {
            UpdateProfileRequestDTO dto = HandlerSupport.parse(gson, req, UpdateProfileRequestDTO.class, true);
            return HandlerSupport.obj("user", gson.toJsonTree(service.updateProfile(session.userId(), dto)));
        });
    }
}
