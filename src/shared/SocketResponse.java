package shared;

import com.google.gson.JsonElement;

/**
 * Phong bì gói tin phản hồi / đẩy realtime (Server -> Client) theo chuẩn NDJSON.
 */
public record SocketResponse(
        SocketAction action,
        String status,
        String error,
        JsonElement payload
) {
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_ERROR = "ERROR";

    public static SocketResponse success(SocketAction action, JsonElement payload) {
        return new SocketResponse(action, STATUS_SUCCESS, null, payload);
    }

    public static SocketResponse error(SocketAction action, String error) {
        return new SocketResponse(action, STATUS_ERROR, error, null);
    }

    public boolean isSuccess() {
        return STATUS_SUCCESS.equals(status);
    }
}
