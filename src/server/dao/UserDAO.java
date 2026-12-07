package server.dao;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * DAO truy xuất bảng {@code users}, {@code login_history} và {@code activity_logs} qua pgJDBC.
 * Mọi phương thức nhận {@link Connection} từ Service, không tự mở hay commit giao dịch.
 */
public final class UserDAO {
    private static final String SELECT_COLS =
            "id, username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at";

    public UserRow insertUser(
            Connection conn,
            String username,
            String passwordHash,
            String fullName,
            String address,
            LocalDate dob,
            String gender,
            String email
    ) throws SQLException {
        String sql = "INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', 'USER') RETURNING " + SELECT_COLS;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, passwordHash);
            ps.setString(3, fullName);
            setNullableString(ps, 4, address);
            setNullableDate(ps, 5, dob);
            setNullableString(ps, 6, gender);
            ps.setString(7, email);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return mapRow(rs);
            }
        }
    }

    public Optional<UserRow> findById(Connection conn, long userId) throws SQLException {
        String sql = "SELECT " + SELECT_COLS + " FROM users WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<UserRow> findByUsername(Connection conn, String username) throws SQLException {
        String sql = "SELECT " + SELECT_COLS + " FROM users WHERE username = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    /** Tìm tài khoản ACTIVE theo email (lowercase) hoặc username; không bao giờ chọn tài khoản LOCKED/DELETED. */
    public Optional<UserRow> findActiveByIdentity(Connection conn, String normalizedIdentity) throws SQLException {
        String sql = "SELECT " + SELECT_COLS + " FROM users "
                + "WHERE status = 'ACTIVE' AND (email = ? OR username = ?) LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, normalizedIdentity);
            ps.setString(2, normalizedIdentity);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<UserRow> updateProfile(
            Connection conn,
            long userId,
            String fullName,
            String address,
            LocalDate dob,
            String gender
    ) throws SQLException {
        String sql = "UPDATE users SET full_name = ?, address = ?, dob = ?, gender = ? "
                + "WHERE id = ? AND status = 'ACTIVE' RETURNING " + SELECT_COLS;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, fullName);
            setNullableString(ps, 2, address);
            setNullableDate(ps, 3, dob);
            setNullableString(ps, 4, gender);
            ps.setLong(5, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public boolean updatePasswordHash(Connection conn, long userId, String passwordHash) throws SQLException {
        String sql = "UPDATE users SET password_hash = ? WHERE id = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, passwordHash);
            ps.setLong(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public void updateLastSeenAt(Connection conn, long userId) throws SQLException {
        String sql = "UPDATE users SET last_seen_at = NOW() WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.executeUpdate();
        }
    }

    public void insertLoginHistory(Connection conn, long userId) throws SQLException {
        String sql = "INSERT INTO login_history (user_id, login_time) VALUES (?, NOW())";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.executeUpdate();
        }
    }

    public void insertOpenAppActivity(Connection conn, long userId, UUID sessionId) throws SQLException {
        String sql = "INSERT INTO activity_logs (user_id, action_type, session_id, created_at) "
                + "VALUES (?, 'OPEN_APP', ?, NOW()) ON CONFLICT (session_id) DO NOTHING";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setObject(2, sessionId);
            ps.executeUpdate();
        }
    }

    private static UserRow mapRow(ResultSet rs) throws SQLException {
        Date dob = rs.getDate("dob");
        Timestamp lastSeen = rs.getTimestamp("last_seen_at");
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new UserRow(
                rs.getLong("id"),
                rs.getString("username"),
                rs.getString("password_hash"),
                rs.getString("full_name"),
                rs.getString("address"),
                dob == null ? null : dob.toLocalDate(),
                rs.getString("gender"),
                rs.getString("email"),
                rs.getString("status"),
                rs.getString("role"),
                lastSeen == null ? null : lastSeen.toInstant(),
                createdAt == null ? null : createdAt.toInstant()
        );
    }

    private static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, value);
        }
    }

    private static void setNullableDate(PreparedStatement ps, int index, LocalDate value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DATE);
        } else {
            ps.setDate(index, Date.valueOf(value));
        }
    }
}
