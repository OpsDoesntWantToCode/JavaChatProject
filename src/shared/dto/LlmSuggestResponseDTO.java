package shared.dto;

/**
 * Kết quả gợi ý tin nhắn trả về từ dịch vụ LLM.
 */
public record LlmSuggestResponseDTO(
        String suggestionText,
        String modelUsed
) {
}
