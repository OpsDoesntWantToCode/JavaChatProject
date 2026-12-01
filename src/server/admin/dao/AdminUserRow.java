package server.admin.dao;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Một dòng bảng {@code users} (không có password_hash), chỉ dùng trong server. */
public record AdminUserRow(
        long id,
        String username,
        String fullName,
        String address,
        LocalDate dob,
        String gender,
        String email,
        String status,
        String role,
        OffsetDateTime lastSeenAt,
        OffsetDateTime createdAt
) {
}
