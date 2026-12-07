package shared.dto;

import java.util.List;

/**
 * Payload ẩn lẻ một hoặc nhiều tin nhắn 1-1 phía người dùng hiện tại.
 */
public record HideMessagesRequestDTO(
        long partnerId,
        List<Long> messageIds
) {
}
