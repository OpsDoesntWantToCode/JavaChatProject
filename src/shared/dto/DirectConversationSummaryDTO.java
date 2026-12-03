package shared.dto;

/**
 * Tóm tắt một cuộc hội thoại 1-1 kèm tin nhắn cuối cùng và số tin chưa đọc.
 */
public record DirectConversationSummaryDTO(
        UserDTO partner,
        DirectMessageDTO lastMessage,
        int unreadCount
) {
}
