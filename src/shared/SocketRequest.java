package shared;

import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;

/**
 * Phong bì gói tin yêu cầu (Client -> Server) theo chuẩn NDJSON.
 */
public record SocketRequest(
        SocketAction action,
        @SerializedName("session_id") String sessionId,
        JsonElement payload
) {
}
