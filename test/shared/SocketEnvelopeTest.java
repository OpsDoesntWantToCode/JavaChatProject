package shared;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import shared.dto.LoginRequestDTO;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Smoke test xác nhận JUnit 5 hoạt động và phong bì SocketRequest/SocketResponse serialize đúng chuẩn.
 */
class SocketEnvelopeTest {

    private final Gson gson = new Gson();

    @Test
    void requestRoundTripUsesSessionIdSnakeCase() {
        LoginRequestDTO dto = new LoginRequestDTO("minh", "secret", "USER");
        SocketRequest req = new SocketRequest(SocketAction.AUTH_LOGIN, "uuid-123", gson.toJsonTree(dto));

        String json = gson.toJson(req);
        assertTrue(json.contains("\"session_id\":\"uuid-123\""));

        SocketRequest parsed = gson.fromJson(json, SocketRequest.class);
        assertEquals(SocketAction.AUTH_LOGIN, parsed.action());
        assertEquals("uuid-123", parsed.sessionId());
    }

    @Test
    void responseFactoriesPopulateStatusAndError() {
        JsonObject payload = new JsonObject();
        payload.addProperty("ok", true);

        SocketResponse ok = SocketResponse.success(SocketAction.AUTH_LOGIN, payload);
        assertTrue(ok.isSuccess());
        assertEquals(SocketResponse.STATUS_SUCCESS, ok.status());
        assertNull(ok.error());

        SocketResponse err = SocketResponse.error(SocketAction.AUTH_LOGIN, "Sai mật khẩu");
        assertFalse(err.isSuccess());
        assertEquals(SocketResponse.STATUS_ERROR, err.status());
        assertEquals("Sai mật khẩu", err.error());
        assertNull(err.payload());
    }
}
