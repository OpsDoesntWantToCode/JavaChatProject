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
import server.admin.dao.AdminStatsRows.ActivityRow;
import server.admin.dao.AdminStatsRows.FriendStatsRow;
import server.admin.dao.AdminStatsRows.GroupMemberRow;
import server.admin.dao.AdminStatsRows.GroupRow;
import server.admin.dao.AdminStatsRows.SpamRow;

/** Toàn bộ SQL của H4 (chỉ đọc). Nhận {@link Connection} từ Service, không tự mở hay commit. */
public class AdminStatsDAO {
    private static final String USER_COLS =
            "u.id, u.username, u.full_name, u.address, u.dob, u.gender, u.email, u.status, u.role, "
                    + "u.last_seen_at, u.created_at";

    private static final String RANGE = "(CAST(? AS TIMESTAMPTZ) IS NULL OR %1$s >= ?) "
            + "AND (CAST(? AS TIMESTAMPTZ) IS NULL OR %1$s < ?)";

    private static final String GROUP_SELECT =
            "SELECT g.id, g.group_name, g.created_by, cu.username AS creator_username, g.is_encrypted, "
                    + "COUNT(mu.id) AS member_count, g.created_at "
                    + "FROM chat_groups g "
                    + "JOIN users cu ON cu.id = g.created_by "
                    + "LEFT JOIN group_members m ON m.group_id = g.id "
                    + "LEFT JOIN users mu ON mu.id = m.user_id AND mu.status <> 'DELETED' ";
    private static final String GROUP_ORDER = "GROUP BY g.id, cu.username ORDER BY g.created_at DESC, g.id DESC";

    public List<GroupRow> groups(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(GROUP_SELECT + GROUP_ORDER);
             ResultSet rs = ps.executeQuery()) {
            List<GroupRow> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(mapGroup(rs));
            }
            return rows;
        }
    }

    public Optional<GroupRow> findGroup(Connection c, long groupId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(GROUP_SELECT + "WHERE g.id = ? " + GROUP_ORDER)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapGroup(rs)) : Optional.empty();
            }
        }
    }

    public List<GroupMemberRow> groupMembers(Connection c, long groupId) throws SQLException {
        String sql = "SELECT m.group_id, m.user_id, u.username, u.full_name, m.is_admin, m.joined_at "
                + "FROM group_members m JOIN users u ON u.id = m.user_id "
                + "WHERE m.group_id = ? AND u.status <> 'DELETED' "
                + "ORDER BY m.is_admin DESC, lower(u.full_name), u.id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                List<GroupMemberRow> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(new GroupMemberRow(rs.getLong(1), rs.getLong(2), rs.getString(3),
                            rs.getString(4), rs.getBoolean(5), rs.getObject(6, OffsetDateTime.class)));
                }
                return rows;
            }
        }
    }

    public List<SpamRow> spamReports(Connection c, OffsetDateTime from, OffsetDateTime toExclusive)
            throws SQLException {
        String sql = "SELECT s.id, s.reporter_id, r.username, s.reported_id, d.username, d.status, "
                + "s.reason, s.created_at, d.email "
                + "FROM spam_reports s "
                + "JOIN users r ON r.id = s.reporter_id "
                + "JOIN users d ON d.id = s.reported_id "
                + "WHERE " + RANGE.formatted("s.created_at") + " "
                + "ORDER BY s.created_at DESC, s.id DESC";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            setRange(ps, 1, from, toExclusive);
            try (ResultSet rs = ps.executeQuery()) {
                List<SpamRow> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(new SpamRow(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getLong(4),
                            rs.getString(5), rs.getString(6), rs.getString(7),
                            rs.getObject(8, OffsetDateTime.class), rs.getString(9)));
                }
                return rows;
            }
        }
    }

    /** @return {@code reported_id} của báo cáo, rỗng nếu không có báo cáo. */
    public Optional<Long> findReportedId(Connection c, long reportId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT reported_id FROM spam_reports WHERE id = ?")) {
            ps.setLong(1, reportId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getLong(1)) : Optional.empty();
            }
        }
    }

    public List<AdminUserRow> newUsers(Connection c, OffsetDateTime from, OffsetDateTime toExclusive)
            throws SQLException {
        String sql = "SELECT " + USER_COLS + " FROM users u WHERE " + RANGE.formatted("u.created_at")
                + " ORDER BY u.created_at DESC, u.id DESC";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            setRange(ps, 1, from, toExclusive);
            try (ResultSet rs = ps.executeQuery()) {
                List<AdminUserRow> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(mapUser(rs));
                }
                return rows;
            }
        }
    }

    public List<FriendStatsRow> friendStats(Connection c) throws SQLException {
        String sql = "WITH alive AS (SELECT id FROM users WHERE status <> 'DELETED'), "
                + "edges AS ("
                + " SELECT f.user_id_1 AS a, f.user_id_2 AS b FROM friendships f"
                + "  JOIN alive x ON x.id = f.user_id_1 JOIN alive y ON y.id = f.user_id_2"
                + " UNION ALL"
                + " SELECT f.user_id_2, f.user_id_1 FROM friendships f"
                + "  JOIN alive x ON x.id = f.user_id_1 JOIN alive y ON y.id = f.user_id_2), "
                + "direct AS (SELECT a, COUNT(*) AS cnt FROM edges GROUP BY a), "
                + "fof AS ("
                + " SELECT e1.a, COUNT(DISTINCT e2.b) AS cnt"
                + " FROM edges e1 JOIN edges e2 ON e2.a = e1.b"
                + " WHERE e2.b <> e1.a"
                + "  AND NOT EXISTS (SELECT 1 FROM edges e3 WHERE e3.a = e1.a AND e3.b = e2.b)"
                + " GROUP BY e1.a) "
                + "SELECT " + USER_COLS + ", COALESCE(d.cnt, 0) AS direct_count, COALESCE(f.cnt, 0) AS fof_count "
                + "FROM users u "
                + "LEFT JOIN direct d ON d.a = u.id "
                + "LEFT JOIN fof f ON f.a = u.id "
                + "WHERE u.status <> 'DELETED' "
                + "ORDER BY lower(u.full_name), u.id";
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<FriendStatsRow> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(new FriendStatsRow(mapUser(rs), rs.getInt("direct_count"), rs.getInt("fof_count")));
            }
            return rows;
        }
    }

    public List<ActivityRow> activeUsers(Connection c, OffsetDateTime from, OffsetDateTime toExclusive)
            throws SQLException {
        String range = RANGE.formatted("created_at");
        String sql = "SELECT " + USER_COLS + ", "
                + "COALESCE(act.cnt, 0) AS open_app_count, "
                + "COALESCE(dm.cnt, 0) AS chat_partners_count, "
                + "COALESCE(gm.cnt, 0) AS chat_groups_count "
                + "FROM users u "
                + "LEFT JOIN (SELECT user_id, COUNT(*) AS cnt FROM activity_logs "
                + " WHERE action_type = 'OPEN_APP' AND " + range + " GROUP BY user_id) act ON act.user_id = u.id "
                + "LEFT JOIN (SELECT sender_id, COUNT(DISTINCT receiver_id) AS cnt FROM direct_messages "
                + " WHERE " + range + " GROUP BY sender_id) dm ON dm.sender_id = u.id "
                + "LEFT JOIN (SELECT sender_id, COUNT(DISTINCT group_id) AS cnt FROM group_messages "
                + " WHERE " + range + " GROUP BY sender_id) gm ON gm.sender_id = u.id "
                + "WHERE COALESCE(act.cnt, 0) > 0 OR COALESCE(dm.cnt, 0) > 0 OR COALESCE(gm.cnt, 0) > 0 "
                + "ORDER BY lower(u.full_name), u.id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < 3; i++) {
                setRange(ps, 1 + i * 4, from, toExclusive);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<ActivityRow> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(new ActivityRow(mapUser(rs), rs.getInt("open_app_count"),
                            rs.getInt("chat_partners_count"), rs.getInt("chat_groups_count")));
                }
                return rows;
            }
        }
    }

    /** Số user đăng ký theo tháng (giờ VN) trong [start, end); khóa là tháng 1..12. */
    public int[] registrationsByMonth(Connection c, OffsetDateTime start, OffsetDateTime end) throws SQLException {
        return byMonth(c, "SELECT EXTRACT(MONTH FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::int AS m, "
                + "COUNT(*) AS cnt FROM users WHERE created_at >= ? AND created_at < ? GROUP BY m", start, end);
    }

    /** Số user khác nhau có OPEN_APP theo tháng (giờ VN) trong [start, end). */
    public int[] activityByMonth(Connection c, OffsetDateTime start, OffsetDateTime end) throws SQLException {
        return byMonth(c, "SELECT EXTRACT(MONTH FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::int AS m, "
                + "COUNT(DISTINCT user_id) AS cnt FROM activity_logs "
                + "WHERE action_type = 'OPEN_APP' AND created_at >= ? AND created_at < ? GROUP BY m", start, end);
    }

    public List<Integer> registrationYears(Connection c) throws SQLException {
        return years(c, "SELECT DISTINCT EXTRACT(YEAR FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::int "
                + "FROM users");
    }

    public List<Integer> activityYears(Connection c) throws SQLException {
        return years(c, "SELECT DISTINCT EXTRACT(YEAR FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::int "
                + "FROM activity_logs WHERE action_type = 'OPEN_APP'");
    }

    // ---------- helpers ----------

    private static int[] byMonth(Connection c, String sql, OffsetDateTime start, OffsetDateTime end)
            throws SQLException {
        int[] counts = new int[12];
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, start);
            ps.setObject(2, end);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int m = rs.getInt(1);
                    if (m >= 1 && m <= 12) {
                        counts[m - 1] = rs.getInt(2);
                    }
                }
            }
        }
        return counts;
    }

    private static List<Integer> years(Connection c, String sql) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<Integer> years = new ArrayList<>();
            while (rs.next()) {
                years.add(rs.getInt(1));
            }
            return years;
        }
    }

    /** Gán khoảng thời gian cho 4 tham số liên tiếp từ {@code idx}: (from, from, to, to). */
    private static void setRange(PreparedStatement ps, int idx, OffsetDateTime from, OffsetDateTime to)
            throws SQLException {
        setTs(ps, idx, from);
        setTs(ps, idx + 1, from);
        setTs(ps, idx + 2, to);
        setTs(ps, idx + 3, to);
    }

    private static void setTs(PreparedStatement ps, int idx, OffsetDateTime value) throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.TIMESTAMP_WITH_TIMEZONE);
        } else {
            ps.setObject(idx, value);
        }
    }

    private static GroupRow mapGroup(ResultSet rs) throws SQLException {
        return new GroupRow(rs.getLong("id"), rs.getString("group_name"), rs.getLong("created_by"),
                rs.getString("creator_username"), rs.getBoolean("is_encrypted"), rs.getInt("member_count"),
                rs.getObject("created_at", OffsetDateTime.class));
    }

    private static AdminUserRow mapUser(ResultSet rs) throws SQLException {
        return new AdminUserRow(
                rs.getLong("id"), rs.getString("username"), rs.getString("full_name"),
                rs.getString("address"), rs.getObject("dob", LocalDate.class), rs.getString("gender"),
                rs.getString("email"), rs.getString("status"), rs.getString("role"),
                rs.getObject("last_seen_at", OffsetDateTime.class),
                rs.getObject("created_at", OffsetDateTime.class));
    }
}
