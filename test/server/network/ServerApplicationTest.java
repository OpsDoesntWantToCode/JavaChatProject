package server.network;

import com.google.gson.Gson;
import com.google.gson.JsonNull;
import org.junit.jupiter.api.Test;
import server.ServerApplication;
import server.dispatcher.Dispatcher;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử tích hợp TCP Socket cục bộ cho ServerApplication + ClientHandler + SessionManager.
 */
class ServerApplicationTest {

    @Test
    void acceptsClientHandlesUtf8LoginPushAndGracefulDisconnect() throws Exception {
        SessionManager sessionManager = new SessionManager();
        Dispatcher dispatcher = new Dispatcher();
        Gson gson = dispatcher.gson();

        CountDownLatch onlineLatch = new CountDownLatch(1);
        CountDownLatch offlineLatch = new CountDownLatch(1);
        sessionManager.setOnUserOnline(uid -> {
            if (uid == 42L) {
                onlineLatch.countDown();
            }
        });
        sessionManager.setOnUserOffline(uid -> {
            if (uid == 42L) {
                offlineLatch.countDown();
            }
        });

        dispatcher.register(SocketAction.AUTH_LOGIN, (req, session) -> {
            session.bindUser(42L, "minh", "USER", req.sessionId());
            return SocketResponse.success(SocketAction.AUTH_LOGIN,
                    gson.toJsonTree("Xin chào tiếng Việt có dấu!"));
        });

        ServerApplication server = new ServerApplication(0, sessionManager, dispatcher);
        int port = server.bind();
        Thread acceptThread = Thread.ofVirtual().start(server::acceptLoop);

        try {
            try (Socket client = new Socket("127.0.0.1", port);
                 BufferedWriter out = new BufferedWriter(
                         new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                 BufferedReader in = new BufferedReader(
                         new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {
                client.setSoTimeout(3000);

                String reqJson = gson.toJson(new SocketRequest(SocketAction.AUTH_LOGIN, "uuid-42", JsonNull.INSTANCE));
                out.write(reqJson);
                out.write('\n');
                out.flush();

                String respLine = in.readLine();
                assertNotNull(respLine);
                SocketResponse loginResp = gson.fromJson(respLine, SocketResponse.class);
                assertTrue(loginResp.isSuccess());
                assertEquals("Xin chào tiếng Việt có dấu!", loginResp.payload().getAsString());

                assertTrue(onlineLatch.await(2, TimeUnit.SECONDS));
                assertTrue(sessionManager.isOnline(42L));

                // Server Push tới user đang online
                assertTrue(sessionManager.sendToUser(42L,
                        SocketResponse.success(SocketAction.PUSH_DM_NEW, gson.toJsonTree("Tin nhắn realtime"))));
                String pushLine = in.readLine();
                assertNotNull(pushLine);
                SocketResponse pushResp = gson.fromJson(pushLine, SocketResponse.class);
                assertEquals(SocketAction.PUSH_DM_NEW, pushResp.action());
                assertEquals("Tin nhắn realtime", pushResp.payload().getAsString());
            }
            // Đóng client socket xong -> phải kích hoạt Graceful Disconnect
            assertTrue(offlineLatch.await(3, TimeUnit.SECONDS));
            assertFalse(sessionManager.isOnline(42L));
            assertEquals(0, sessionManager.onlineCount());
        } finally {
            server.stop();
            acceptThread.join(1000);
        }
    }
}
