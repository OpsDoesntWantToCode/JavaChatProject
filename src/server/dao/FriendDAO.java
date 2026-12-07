package server.dao;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO truy xuất quan hệ bạn bè, lời mời kết bạn và danh sách chặn người dùng.
 */
public final class FriendDAO {
    public record FriendRequestRow(
            long requestId,
            long senderId,
            long receiverId,
            String senderUsername,
            String senderFullName,
            String status,
            java.time.Instant createdAt
    ) {
    }

    public List<UserRow> listFriends(Connection conn, long userId, String likePattern) throws SQLException {
        String sql = "SELECT u.id, u.username, '' AS password_hash, u.full_name, u.address, u.dob, u.gender, "
                + "u.email, u.status, u.role, u.last_seen_at, u.created_at "
                + "FROM friendships f "
                + "JOIN users u ON u.id = CASE WHEN f.user_id_1 = ? THEN f.user_id_2 ELSE f.user_id_1 END "
                + "WHERE (f.user_id_1 = ? OR f.user_id_2 = ?) AND u.status = 'ACTIVE' "
                + "AND (?::text IS NULL OR u.username ILIKE ? ESCAPE '\\' OR u.full_name ILIKE ? ESCAPE '\\') "
                + "ORDER BY u.full_name ASC, u.id ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            ps.setLong(3, userId);
            ps.setString(4, likePattern);
            ps.setString(5, likePattern);
            ps.setString(6, likePattern);
            try (ResultSet rs = ps.executeQuery()) {
                List<UserRow> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapUserRow(rs));
                }
                return out;
            }
        }
    }

    public List<FriendRequestRow> listPendingRequests(Connection conn, long receiverId, String likePattern)
            throws SQLException {
        String sql = "SELECT fr.id, fr.sender_id, fr.receiver_id, u.username, u.full_name, fr.status, fr.created_at "
                + "FROM friend_requests fr "
                + "JOIN users u ON u.id = fr.sender_id "
                + "WHERE fr.receiver_id = ? AND fr.status = 'PENDING' AND u.status = 'ACTIVE' "
                + "AND (?::text IS NULL OR u.username ILIKE ? ESCAPE '\\' OR u.full_name ILIKE ? ESCAPE '\\') "
                + "ORDER BY fr.created_at DESC, fr.id DESC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, receiverId);
            ps.setString(2, likePattern);
            ps.setString(3, likePattern);
            ps.setString(4, likePattern);
            try (ResultSet rs = ps.executeQuery()) {
                List<FriendRequestRow> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapRequestRow(rs));
                }
                return out;
            }
        }
    }

    public List<UserRow> searchUsersExcludingBlockers(Connection conn, long myId, String likePattern, int limit)
            throws SQLException {
        String sql = "SELECT u.id, u.username, '' AS password_hash, u.full_name, u.address, u.dob, u.gender, "
                + "u.email, u.status, u.role, u.last_seen_at, u.created_at "
                + "FROM users u "
                + "WHERE u.status = 'ACTIVE' AND u.id <> ? "
                + "AND (u.username ILIKE ? ESCAPE '\\' OR u.full_name ILIKE ? ESCAPE '\\') "
                + "AND NOT EXISTS (SELECT 1 FROM user_blocks b WHERE b.blocker_id = u.id AND b.blocked_id = ?) "
                + "ORDER BY u.full_name ASC, u.id ASC LIMIT ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, myId);
            ps.setString(2, likePattern);
            ps.setString(3, likePattern);
            ps.setLong(4, myId);
            ps.setInt(5, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<UserRow> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapUserRow(rs));
                }
                return out;
            }
        }
    }

    public boolean areFriends(Connection conn, long userA, long userB) throws SQLException {
        String sql = "SELECT 1 FROM friendships WHERE user_id_1 = LEAST(?, ?) AND user_id_2 = GREATEST(?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userA);
            ps.setLong(2, userB);
            ps.setLong(3, userA);
            ps.setLong(4, userB);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public boolean isBlockedEitherWay(Connection conn, long userA, long userB) throws SQLException {
        String sql = "SELECT 1 FROM user_blocks WHERE (blocker_id = ? AND blocked_id = ?) "
                + "OR (blocker_id = ? AND blocked_id = ?) LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userA);
            ps.setLong(2, userB);
            ps.setLong(3, userB);
            ps.setLong(4, userA);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public boolean hasPendingRequestEitherWay(Connection conn, long userA, long userB) throws SQLException {
        String sql = "SELECT 1 FROM friend_requests "
                + "WHERE LEAST(sender_id, receiver_id) = LEAST(?, ?) "
                + "AND GREATEST(sender_id, receiver_id) = GREATEST(?, ?) "
                + "AND status = 'PENDING' LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userA);
            ps.setLong(2, userB);
            ps.setLong(3, userA);
            ps.setLong(4, userB);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public FriendRequestRow insertFriendRequest(Connection conn, long senderId, long receiverId) throws SQLException {
        String sql = "WITH ins AS ("
                + "  INSERT INTO friend_requests (sender_id, receiver_id, status) VALUES (?, ?, 'PENDING') RETURNING *"
                + ") "
                + "SELECT ins.id, ins.sender_id, ins.receiver_id, u.username, u.full_name, ins.status, ins.created_at "
                + "FROM ins JOIN users u ON u.id = ins.sender_id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, senderId);
            ps.setLong(2, receiverId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return mapRequestRow(rs);
            }
        }
    }

    public Optional<FriendRequestRow> findRequestById(Connection conn, long requestId) throws SQLException {
        String sql = "SELECT fr.id, fr.sender_id, fr.receiver_id, u.username, u.full_name, fr.status, fr.created_at "
                + "FROM friend_requests fr JOIN users u ON u.id = fr.sender_id WHERE fr.id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRequestRow(rs)) : Optional.empty();
            }
        }
    }

    public boolean updateRequestStatus(Connection conn, long requestId, String newStatus) throws SQLException {
        String sql = "UPDATE friend_requests SET status = ? WHERE id = ? AND status = 'PENDING'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus);
            ps.setLong(2, requestId);
            return ps.executeUpdate() > 0;
        }
    }

    public void insertFriendship(Connection conn, long userA, long userB) throws SQLException {
        String sql = "INSERT INTO friendships (user_id_1, user_id_2, created_at) "
                + "VALUES (LEAST(?, ?), GREATEST(?, ?), NOW()) ON CONFLICT (user_id_1, user_id_2) DO NOTHING";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userA);
            ps.setLong(2, userB);
            ps.setLong(3, userA);
            ps.setLong(4, userB);
            ps.executeUpdate();
        }
    }

    public boolean deleteFriendship(Connection conn, long userA, long userB) throws SQLException {
        String sql = "DELETE FROM friendships WHERE user_id_1 = LEAST(?, ?) AND user_id_2 = GREATEST(?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userA);
            ps.setLong(2, userB);
            ps.setLong(3, userA);
            ps.setLong(4, userB);
            return ps.executeUpdate() > 0;
        }
    }

    public void insertBlock(Connection conn, long blockerId, long blockedId) throws SQLException {
        String sql = "INSERT INTO user_blocks (blocker_id, blocked_id, created_at) VALUES (?, ?, NOW()) ON CONFLICT DO NOTHING";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, blockerId);
            ps.setLong(2, blockedId);
            ps.executeUpdate();
        }
    }

    public void rejectPendingRequestsBetween(Connection conn, long userA, long userB) throws SQLException {
        String sql = "UPDATE friend_requests SET status = 'REJECTED' "
                + "WHERE LEAST(sender_id, receiver_id) = LEAST(?, ?) "
                + "AND GREATEST(sender_id, receiver_id) = GREATEST(?, ?) "
                + "AND status = 'PENDING'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userA);
            ps.setLong(2, userB);
            ps.setLong(3, userA);
            ps.setLong(4, userB);
            ps.executeUpdate();
        }
    }

    public List<Long> listFriendIds(Connection conn, long userId) throws SQLException {
        String sql = "SELECT CASE WHEN user_id_1 = ? THEN user_id_2 ELSE user_id_1 END AS friend_id "
                + "FROM friendships WHERE user_id_1 = ? OR user_id_2 = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            ps.setLong(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                List<Long> ids = new ArrayList<>();
                while (rs.next()) {
                    ids.add(rs.getLong("friend_id"));
                }
                return ids;
            }
        }
    }

    private static UserRow mapUserRow(ResultSet rs) throws SQLException {
        Date dob = rs.getDate("dob");
        Timestamp lastSeen = rs.getTimestamp("last_seen_at");
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new UserRow(
                rs.getLong("id"),
                rs.getString("username"),
                "",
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

    private static FriendRequestRow mapRequestRow(ResultSet rs) throws SQLException {
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new FriendRequestRow(
                rs.getLong("id"),
                rs.getLong("sender_id"),
                rs.getLong("receiver_id"),
                rs.getString("username"),
                rs.getString("full_name"),
                rs.getString("status"),
                createdAt == null ? null : createdAt.toInstant()
        );
    }
}
