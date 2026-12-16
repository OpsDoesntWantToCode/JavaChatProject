package server.service;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import server.config.ServerConfig;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.LlmSuggestResponseDTO;

/**
 * Dịch vụ gọi LLM API chuẩn OpenAI Chat Completions qua {@link HttpClient} (JDK 21).
 */
public final class LlmService {
    private static final String PLACEHOLDER_KEY = "your_llm_api_key_here";
    private static final int MAX_STYLE_CHARS = 100;
    private static final int MAX_DRAFT_CHARS = 4000;
    private static final int MAX_CONTEXT_CHARS = 8000;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private final ServerConfig.LlmConfig config;
    private final HttpClient httpClient;
    private final Gson gson;

    public LlmService(ServerConfig.LlmConfig config, Gson gson) {
        this(config, HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build(), gson);
    }

    LlmService(ServerConfig.LlmConfig config, HttpClient httpClient, Gson gson) {
        this.config = Objects.requireNonNull(config, "config");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    public LlmSuggestResponseDTO suggest(LlmSuggestRequestDTO req) {
        if (req == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        String draft = UserInputValidator.strip(req.draftText());
        String context = UserInputValidator.strip(req.conversationContext());
        if (draft == null && context == null) {
            throw new ServiceException("Vui lòng nhập nội dung nháp hoặc ngữ cảnh hội thoại để AI gợi ý.");
        }
        if (draft != null && draft.length() > MAX_DRAFT_CHARS) {
            throw new ServiceException("Nội dung nháp vượt quá giới hạn " + MAX_DRAFT_CHARS + " ký tự.");
        }
        if (context != null && context.length() > MAX_CONTEXT_CHARS) {
            throw new ServiceException("Ngữ cảnh hội thoại vượt quá giới hạn " + MAX_CONTEXT_CHARS + " ký tự.");
        }
        if (config.apiUrl().equalsIgnoreCase(ServerConfig.LlmConfig.DEFAULT_API_URL)) {
            throw new ServiceException("Máy chủ chưa cấu hình đường dẫn LLM API.");
        }
        if (config.apiKey().isBlank() || PLACEHOLDER_KEY.equals(config.apiKey())) {
            throw new ServiceException("Máy chủ chưa cấu hình khóa LLM API.");
        }

        String style = UserInputValidator.strip(req.style());
        if (style != null && style.length() > MAX_STYLE_CHARS) {
            throw new ServiceException("Phong cách gợi ý vượt quá giới hạn " + MAX_STYLE_CHARS + " ký tự.");
        }
        String bodyJson = buildPayload(draft, style, context);
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(config.apiUrl()))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("Authorization", "Bearer " + config.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(bodyJson, StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(
                    httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ServiceException("Dịch vụ AI hiện không phản hồi hợp lệ (HTTP " + response.statusCode() + ").");
            }
            String text = extractContent(response.body());
            return new LlmSuggestResponseDTO(text, config.model());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceException("Yêu cầu gợi ý AI bị gián đoạn.", ex);
        } catch (IOException ex) {
            throw new ServiceException("Không thể kết nối tới dịch vụ AI. Vui lòng thử lại sau.", ex);
        }
    }

    private String buildPayload(String draft, String style, String context) {
        JsonObject root = new JsonObject();
        root.addProperty("model", config.model());

        JsonArray messages = new JsonArray();
        JsonObject sys = new JsonObject();
        sys.addProperty("role", "system");
        sys.addProperty("content", "Bạn là trợ lý soạn tin nhắn tiếng Việt ngắn gọn, tự nhiên, lịch sự. Chỉ trả về nội dung gợi ý.");
        messages.add(sys);

        StringBuilder userPrompt = new StringBuilder();
        if (style != null) {
            userPrompt.append("Phong cách: ").append(style).append('\n');
        }
        if (context != null) {
            userPrompt.append("Ngữ cảnh hội thoại:\n").append(context).append('\n');
        }
        if (draft != null) {
            userPrompt.append("Nội dung nháp: ").append(draft);
        }
        JsonObject usr = new JsonObject();
        usr.addProperty("role", "user");
        usr.addProperty("content", userPrompt.toString().strip());
        messages.add(usr);

        root.add("messages", messages);
        return gson.toJson(root);
    }

    private static String extractContent(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            throw new ServiceException("Dịch vụ AI trả về phản hồi rỗng.");
        }
        try {
            JsonObject obj = JsonParser.parseString(rawBody).getAsJsonObject();
            JsonArray choices = obj.getAsJsonArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new ServiceException("Dịch vụ AI không trả về gợi ý nào.");
            }
            JsonElement contentEl = choices.get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content");
            String text = contentEl == null ? null : UserInputValidator.strip(contentEl.getAsString());
            if (text == null) {
                throw new ServiceException("Dịch vụ AI không trả về nội dung hợp lệ.");
            }
            return text;
        } catch (RuntimeException ex) {
            if (ex instanceof ServiceException se) {
                throw se;
            }
            throw new ServiceException("Không thể đọc phản hồi từ dịch vụ AI.", ex);
        }
    }
}
