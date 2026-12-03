package shared.dto;

import java.util.List;

/**
 * Payload tạo nhóm chat mới (tối thiểu 1 thành viên ban đầu, tùy chọn mã hóa AES-GCM).
 */
public record GroupCreateRequestDTO(
        String groupName,
        boolean encrypted,
        List<String> memberUsernames
) {
}
