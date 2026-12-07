package server.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import server.config.ServerConfig;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.LlmSuggestResponseDTO;

class LlmServiceTest {
    @Test
    void suggestSuccessAndMissingKey() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            byte[] body = "{\"choices\":[{\"message\":{\"content\":\"Chào bạn, mình hỗ trợ ngay nhé!\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";
            LlmService okService = new LlmService(
                    new ServerConfig.LlmConfig(url, "test-key", "test-model"), new Gson());
            LlmSuggestResponseDTO res = okService.suggest(new LlmSuggestRequestDTO("chao ban", "Lịch sự", null));
            assertEquals("Chào bạn, mình hỗ trợ ngay nhé!", res.suggestionText());
            assertEquals("test-model", res.modelUsed());

            LlmService noKey = new LlmService(
                    new ServerConfig.LlmConfig(url, "", "test-model"), new Gson());
            assertThrows(ServiceException.class,
                    () -> noKey.suggest(new LlmSuggestRequestDTO("hi", null, null)));
        } finally {
            server.stop(0);
        }
    }
}
