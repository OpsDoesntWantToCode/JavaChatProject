package server.dao;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Bản ghi nội bộ ánh xạ bảng {@code users} (có {@code passwordHash} phục vụ xác thực, không gửi ra mạng).
 */
public record UserRow(
        long id,
        String username,
        String passwordHash,
        String fullName,
        String address,
        LocalDate dob,
        String gender,
        String email,
        String status,
        String role,
        Instant lastSeenAt,
        Instant createdAt
) {
}
