package shared.dto;

/**
 * Payload yêu cầu trợ lý LLM gợi ý hoặc chỉnh sửa câu trả lời.
 */
public record LlmSuggestRequestDTO(
        String draftText,
        String style,
        String conversationContext
) {
}
