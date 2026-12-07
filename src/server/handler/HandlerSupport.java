package server.handler;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import server.service.ServiceException;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;

/**
 * Tiện ích dùng chung cho các Handler socket User/Auth: parse JSON an toàn và đóng gói phản hồi.
 */
final class HandlerSupport {
    static final String MSG_BAD_PAYLOAD = "Dữ liệu yêu cầu không hợp lệ.";

    @FunctionalInterface
    interface Body {
        JsonElement run() throws ServiceException;
    }

    private HandlerSupport() {
    }

    static SocketResponse respond(SocketAction action, Body body) {
        try {
            return SocketResponse.success(action, body.run());
        } catch (ServiceException ex) {
            return SocketResponse.error(action, ex.getMessage());
        }
    }

    static <T> T parse(Gson gson, SocketRequest req, Class<T> type, boolean required) {
        JsonElement payload = req.payload();
        if (payload == null || payload.isJsonNull()) {
            if (required) {
                throw new ServiceException(MSG_BAD_PAYLOAD);
            }
            return null;
        }
        if (!payload.isJsonObject()) {
            throw new ServiceException(MSG_BAD_PAYLOAD);
        }
        try {
            return gson.fromJson(payload, type);
        } catch (JsonParseException ex) {
            throw new ServiceException(MSG_BAD_PAYLOAD);
        }
    }

    static JsonObject obj(String key, JsonElement value) {
        JsonObject o = new JsonObject();
        o.add(key, value);
        return o;
    }
}
