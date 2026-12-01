package server.admin.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import server.admin.service.AdminUserValidator.Profile;

/** Toàn bộ SQL của H3. Mỗi phương thức nhận {@link Connection} từ Service, không tự mở hay commit. */
public class AdminUserDAO {

    /** Một dòng lịch sử đăng nhập kèm thông tin user. */
    public record LoginRow(long id, long userId, String username, String fullName, OffsetDateTime loginTime) {
    }

    private static final String COLUMNS =
            "id, username, full_name, address, dob, gender, email, status, role, last_seen_at, created_at";
    private static final String FRIEND_COLUMNS =
            "u.id, u.username, u.full_name, u.address, u.dob, u.gender, u.email, u.status, u.role, "
                    + "u.last_seen_at, u.created_at";

    private static final String LIST_BASE = "SELECT " + COLUMNS + " FROM users "
            + "WHERE (CAST(? AS TEXT) IS NULL OR full_name ILIKE ? ESCAPE '\\') "
            + "AND (CAST(? AS TEXT) IS NULL OR username ILIKE ? ESCAPE '\\') "
            + "AND (CAST(? AS TEXT) IS NULL OR status = ?) ";
    private static final String LIST_CREATED_ASC = LIST_BASE + "ORDER BY created_at ASC, id ASC";
    private static final String LIST_CREATED_DESC = LIST_BASE + "ORDER BY created_at DESC, id DESC";
    private static final String LIST_NAME_ASC = LIST_BASE + "ORDER BY lower(full_name) ASC, id ASC";
    private static final String LIST_NAME_DESC = LIST_BASE + "ORDER BY lower(full_name) DESC, id DESC";

    /** {@code sortBy}/{@code sortDir} đã được Validator kiểm tra; chọn SQL dựng sẵn, không nối input. */
    public List<AdminUserRow> list(Connection c, String fullNameLike, String usernameLike, String status,
                                   String sortBy, String sortDir) throws SQLException {
        boolean asc = "ASC".equals(sortDir);
        String sql = "FULL_NAME".equals(sortBy)
                ? (asc ? LIST_NAME_ASC : LIST_NAME_DESC)
                : (asc ? LIST_CREATED_ASC : LIST_CREATED_DESC);
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            setPair(ps, 1, fullNameLike);
            setPair(ps, 3, usernameLike);
            setPair(ps, 5, status);
            return readUsers(ps);
        }
    }

    public AdminUserRow insert(Connection c, Profile p, String passwordHash) throws SQLException {
        String sql = "INSERT INTO users (username, password_hash, full_name, address, dob, gender, email) "
                + "VALUES (?,?,?,?,?,?,?) RETURNING " + COLUMNS;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, p.username());
            ps.setString(2, passwordHash);
            ps.setString(3, p.fullName());
            setNullableText(ps, 4, p.address());
            setDate(ps, 5, p.dob());
            setNullableText(ps, 6, p.gender());
            ps.setString(7, p.email());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    public Optional<AdminUserRow> findById(Connection c, long id, boolean forUpdate) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM users WHERE id = ?" + (forUpdate ? " FOR UPDATE" : "");
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public boolean exists(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM users WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public void updateProfile(Connection c, long id, Profile p) throws SQLException {
        String sql = "UPDATE users SET username=?, full_name=?, address=?, dob=?, gender=?, email=? WHERE id=?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, p.username());
            ps.setString(2, p.fullName());
            setNullableText(ps, 3, p.address());
            setDate(ps, 4, p.dob());
            setNullableText(ps, 5, p.gender());
            ps.setString(6, p.email());
            ps.setLong(7, id);
            ps.executeUpdate();
        }
    }

    /** Khóa advisory toàn cục (tự nhả khi kết thúc transaction). */
    public void lockAdminGuard(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT pg_advisory_xact_lock(-1::bigint)")) {
            ps.execute();
        }
    }

    public void updateStatus(Connection c, long id, String status) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE users SET status = ? WHERE id = ?")) {
            ps.setString(1, status);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    public int countActiveAdmins(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public void updatePassword(Connection c, long id, String passwordHash) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE users SET password_hash = ? WHERE id = ?")) {
            ps.setString(1, passwordHash);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    public List<LoginRow> userLoginHistory(Connection c, long userId, int limit) throws SQLException {
        String sql = "SELECT lh.id, lh.user_id, u.username, u.full_name, lh.login_time "
                + "FROM login_history lh JOIN users u ON u.id = lh.user_id "
                + "WHERE lh.user_id = ? ORDER BY lh.login_time DESC, lh.id DESC LIMIT ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setInt(2, limit);
            return readLogins(ps);
        }
    }

    public List<LoginRow> globalLoginHistory(Connection c, String usernameLike, OffsetDateTime from,
                                             OffsetDateTime toExclusive, int limit) throws SQLException {
        String sql = "SELECT lh.id, lh.user_id, u.username, u.full_name, lh.login_time "
                + "FROM login_history lh JOIN users u ON u.id = lh.user_id "
                + "WHERE (CAST(? AS TEXT) IS NULL OR u.username ILIKE ? ESCAPE '\\') "
                + "AND (CAST(? AS TIMESTAMPTZ) IS NULL OR lh.login_time >= ?) "
                + "AND (CAST(? AS TIMESTAMPTZ) IS NULL OR lh.login_time < ?) "
                + "ORDER BY lh.login_time DESC, lh.id DESC LIMIT ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            setPair(ps, 1, usernameLike);
            setNullableTimestamp(ps, 3, from);
            setNullableTimestamp(ps, 5, toExclusive);
            ps.setInt(7, limit);
            return readLogins(ps);
        }
    }

    public List<AdminUserRow> friends(Connection c, long userId) throws SQLException {
        String sql = "SELECT " + FRIEND_COLUMNS + " FROM friendships f "
                + "JOIN users u ON u.id = CASE WHEN f.user_id_1 = ? THEN f.user_id_2 ELSE f.user_id_1 END "
                + "WHERE (f.user_id_1 = ? OR f.user_id_2 = ?) AND u.status <> 'DELETED' "
                + "ORDER BY lower(u.full_name), u.id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            ps.setLong(3, userId);
            return readUsers(ps);
        }
    }

    // ---------- helpers ----------

    /** Gán cùng một giá trị cho hai tham số liên tiếp (idx, idx+1) của mẫu {@code IS NULL OR ...}. */
    private static void setPair(PreparedStatement ps, int idx, String value) throws SQLException {
        setNullableText(ps, idx, value);
        setNullableText(ps, idx + 1, value);
    }

    private static void setNullableText(PreparedStatement ps, int idx, String value) throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.VARCHAR);
        } else {
            ps.setString(idx, value);
        }
    }

    private static void setNullableTimestamp(PreparedStatement ps, int idx, OffsetDateTime value)
            throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.TIMESTAMP_WITH_TIMEZONE);
            ps.setNull(idx + 1, Types.TIMESTAMP_WITH_TIMEZONE);
        } else {
            ps.setObject(idx, value);
            ps.setObject(idx + 1, value);
        }
    }

    private static void setDate(PreparedStatement ps, int idx, LocalDate value) throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.DATE);
        } else {
            ps.setObject(idx, value, Types.DATE);
        }
    }

    private static List<AdminUserRow> readUsers(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            List<AdminUserRow> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(map(rs));
            }
            return rows;
        }
    }

    private static List<LoginRow> readLogins(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            List<LoginRow> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(new LoginRow(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                        rs.getObject(5, OffsetDateTime.class)));
            }
            return rows;
        }
    }

    private static AdminUserRow map(ResultSet rs) throws SQLException {
        return new AdminUserRow(
                rs.getLong("id"), rs.getString("username"), rs.getString("full_name"),
                rs.getString("address"), rs.getObject("dob", LocalDate.class), rs.getString("gender"),
                rs.getString("email"), rs.getString("status"), rs.getString("role"),
                rs.getObject("last_seen_at", OffsetDateTime.class),
                rs.getObject("created_at", OffsetDateTime.class));
    }
}
