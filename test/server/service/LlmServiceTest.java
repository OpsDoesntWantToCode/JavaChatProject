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

            // Giới hạn kích thước đầu vào (draftText > 4000, contextMessages > 8000, styleInstruction > 100)
            assertThrows(ServiceException.class,
                    () -> okService.suggest(new LlmSuggestRequestDTO("a".repeat(4001), null, null)));
            assertThrows(ServiceException.class,
                    () -> okService.suggest(new LlmSuggestRequestDTO("hi", "s".repeat(101), null)));
            assertThrows(ServiceException.class,
                    () -> okService.suggest(new LlmSuggestRequestDTO("hi", null, "c".repeat(8001))));

            // HTTP 500 từ nhà cung cấp LLM
            server.createContext("/v1/fail500", ex -> {
                byte[] body = "{\"error\":\"boom\"}".getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(500, body.length);
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(body);
                }
            });
            LlmService err500 = new LlmService(
                    new ServerConfig.LlmConfig("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/fail500",
                            "test-key", "test-model"), new Gson());
            assertThrows(ServiceException.class,
                    () -> err500.suggest(new LlmSuggestRequestDTO("hi", null, null)));

            // JSON sai cấu trúc / thiếu choices
            server.createContext("/v1/badjson", ex -> {
                byte[] body = "{not-json".getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(200, body.length);
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(body);
                }
            });
            LlmService badJson = new LlmService(
                    new ServerConfig.LlmConfig("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/badjson",
                            "test-key", "test-model"), new Gson());
            assertThrows(ServiceException.class,
                    () -> badJson.suggest(new LlmSuggestRequestDTO("hi", null, null)));

            // URL không hợp lệ (scheme không phải http/https bị chặn ngay ở LlmConfig; host đóng cổng trả ServiceException)
            assertThrows(IllegalArgumentException.class,
                    () -> new ServerConfig.LlmConfig("ftp://invalid-host/chat", "test-key", "test-model"));
            LlmService closedPort = new LlmService(
                    new ServerConfig.LlmConfig("http://127.0.0.1:1/chat", "test-key", "test-model"), new Gson());
            assertThrows(ServiceException.class,
                    () -> closedPort.suggest(new LlmSuggestRequestDTO("hi", null, null)));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsDefaultPlaceholderApiUrl() {
        LlmService defaultUrl = new LlmService(
                new ServerConfig.LlmConfig(ServerConfig.LlmConfig.DEFAULT_API_URL, "real-looking-key", "test-model"),
                new Gson());
        ServiceException ex1 = assertThrows(ServiceException.class,
                () -> defaultUrl.suggest(new LlmSuggestRequestDTO("hi", null, null)));
        assertEquals("Máy chủ chưa cấu hình đường dẫn LLM API.", ex1.getMessage());

        LlmService mixedCaseUrl = new LlmService(
                new ServerConfig.LlmConfig("  HTTPS://API.EXAMPLE.COM/v1/chat/completions  ", "real-looking-key",
                        "test-model"),
                new Gson());
        ServiceException ex2 = assertThrows(ServiceException.class,
                () -> mixedCaseUrl.suggest(new LlmSuggestRequestDTO("hi", null, null)));
        assertEquals("Máy chủ chưa cấu hình đường dẫn LLM API.", ex2.getMessage());
    }
}
