package server.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO truy xuất {@code chat_groups}, {@code group_members} và {@code group_messages}.
 */
public final class GroupDAO {
    public record GroupRow(
            long id,
            String groupName,
            long createdBy,
            String creatorUsername,
            boolean encrypted,
            String wrappedEncryptionKey,
            int memberCount,
            Instant createdAt
    ) {
    }

    public record GroupMemberRow(
            long groupId,
            long userId,
            String username,
            String fullName,
            boolean admin,
            Instant joinedAt
    ) {
    }

    public record GroupMessageRow(
            long id,
            long groupId,
            long senderId,
            String senderUsername,
            String senderFullName,
            String content,
            String iv,
            Instant createdAt
    ) {
    }

    public long insertGroup(
            Connection conn, String groupName, long createdBy, boolean encrypted, String wrappedKey
    ) throws SQLException {
        String sql = "INSERT INTO chat_groups (group_name, created_by, is_encrypted, wrapped_encryption_key) "
                + "VALUES (?, ?, ?, ?) RETURNING id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, groupName);
            ps.setLong(2, createdBy);
            ps.setBoolean(3, encrypted);
            if (wrappedKey == null) {
                ps.setNull(4, Types.VARCHAR);
            } else {
                ps.setString(4, wrappedKey);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public Optional<GroupRow> findGroupForUpdate(Connection conn, long groupId) throws SQLException {
        String sql = "SELECT g.id, g.group_name, g.created_by, u.username AS creator_username, "
                + "g.is_encrypted, g.wrapped_encryption_key, "
                + "(SELECT COUNT(*) FROM group_members gm JOIN users mu ON mu.id = gm.user_id "
                + " WHERE gm.group_id = g.id AND mu.status <> 'DELETED') AS member_count, "
                + "g.created_at "
                + "FROM chat_groups g JOIN users u ON u.id = g.created_by "
                + "WHERE g.id = ? FOR UPDATE OF g";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapGroupRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<GroupRow> findGroupSummary(Connection conn, long groupId) throws SQLException {
        String sql = "SELECT g.id, g.group_name, g.created_by, u.username AS creator_username, "
                + "g.is_encrypted, g.wrapped_encryption_key, "
                + "(SELECT COUNT(*) FROM group_members gm JOIN users mu ON mu.id = gm.user_id "
                + " WHERE gm.group_id = g.id AND mu.status <> 'DELETED') AS member_count, "
                + "g.created_at "
                + "FROM chat_groups g JOIN users u ON u.id = g.created_by WHERE g.id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapGroupRow(rs)) : Optional.empty();
            }
        }
    }

    public List<GroupRow> listGroupsForUser(Connection conn, long userId) throws SQLException {
        String sql = "SELECT g.id, g.group_name, g.created_by, u.username AS creator_username, "
                + "g.is_encrypted, g.wrapped_encryption_key, "
                + "(SELECT COUNT(*) FROM group_members gm2 JOIN users mu ON mu.id = gm2.user_id "
                + " WHERE gm2.group_id = g.id AND mu.status <> 'DELETED') AS member_count, "
                + "g.created_at "
                + "FROM chat_groups g "
                + "JOIN group_members gm ON gm.group_id = g.id AND gm.user_id = ? "
                + "JOIN users u ON u.id = g.created_by "
                + "ORDER BY g.created_at DESC, g.id DESC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                List<GroupRow> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapGroupRow(rs));
                }
                return out;
            }
        }
    }

    public void updateGroupName(Connection conn, long groupId, String newName) throws SQLException {
        String sql = "UPDATE chat_groups SET group_name = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newName);
            ps.setLong(2, groupId);
            ps.executeUpdate();
        }
    }

    public boolean isMember(Connection conn, long groupId, long userId) throws SQLException {
        String sql = "SELECT 1 FROM group_members gm JOIN users u ON u.id = gm.user_id "
                + "WHERE gm.group_id = ? AND gm.user_id = ? AND u.status <> 'DELETED'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            ps.setLong(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public boolean isGroupAdmin(Connection conn, long groupId, long userId) throws SQLException {
        String sql = "SELECT gm.is_admin FROM group_members gm JOIN users u ON u.id = gm.user_id "
                + "WHERE gm.group_id = ? AND gm.user_id = ? AND u.status <> 'DELETED'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            ps.setLong(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean("is_admin");
            }
        }
    }

    public List<GroupMemberRow> listMembers(Connection conn, long groupId) throws SQLException {
        String sql = "SELECT gm.group_id, gm.user_id, u.username, u.full_name, gm.is_admin, gm.joined_at "
                + "FROM group_members gm JOIN users u ON u.id = gm.user_id "
                + "WHERE gm.group_id = ? AND u.status <> 'DELETED' "
                + "ORDER BY gm.is_admin DESC, u.full_name ASC, u.id ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                List<GroupMemberRow> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapMemberRow(rs));
                }
                return out;
            }
        }
    }

    public List<Long> listMemberUserIds(Connection conn, long groupId) throws SQLException {
        String sql = "SELECT gm.user_id FROM group_members gm JOIN users u ON u.id = gm.user_id "
                + "WHERE gm.group_id = ? AND u.status <> 'DELETED'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                List<Long> ids = new ArrayList<>();
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
                return ids;
            }
        }
    }

    public void insertMember(Connection conn, long groupId, long userId, boolean isAdmin) throws SQLException {
        String sql = "INSERT INTO group_members (group_id, user_id, is_admin) VALUES (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            ps.setLong(2, userId);
            ps.setBoolean(3, isAdmin);
            ps.executeUpdate();
        }
    }

    public void updateMemberAdmin(Connection conn, long groupId, long userId, boolean isAdmin) throws SQLException {
        String sql = "UPDATE group_members SET is_admin = ? WHERE group_id = ? AND user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, isAdmin);
            ps.setLong(2, groupId);
            ps.setLong(3, userId);
            ps.executeUpdate();
        }
    }

    public boolean deleteMember(Connection conn, long groupId, long userId) throws SQLException {
        String sql = "DELETE FROM group_members WHERE group_id = ? AND user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            ps.setLong(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public int countAdmins(Connection conn, long groupId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM group_members gm JOIN users u ON u.id = gm.user_id "
                + "WHERE gm.group_id = ? AND gm.is_admin = TRUE AND u.status <> 'DELETED'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public Optional<Long> findEarliestMemberId(Connection conn, long groupId) throws SQLException {
        String sql = "SELECT gm.user_id FROM group_members gm JOIN users u ON u.id = gm.user_id "
                + "WHERE gm.group_id = ? AND u.status <> 'DELETED' "
                + "ORDER BY CASE WHEN u.status = 'ACTIVE' THEN 0 ELSE 1 END, gm.joined_at ASC, gm.user_id ASC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getLong(1)) : Optional.empty();
            }
        }
    }

    public GroupMessageRow insertGroupMessage(
            Connection conn, long groupId, long senderId, String content, String iv
    ) throws SQLException {
        String sql = "WITH ins AS ("
                + "  INSERT INTO group_messages (group_id, sender_id, content, iv) VALUES (?, ?, ?, ?) RETURNING *"
                + ") "
                + "SELECT ins.id, ins.group_id, ins.sender_id, u.username, u.full_name, "
                + "ins.content, ins.iv, ins.created_at "
                + "FROM ins JOIN users u ON u.id = ins.sender_id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            ps.setLong(2, senderId);
            ps.setString(3, content);
            if (iv == null) {
                ps.setNull(4, Types.VARCHAR);
            } else {
                ps.setString(4, iv);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return mapMessageRow(rs);
            }
        }
    }

    public List<GroupMessageRow> listGroupMessages(
            Connection conn, long groupId, Long beforeMessageId, int limit
    ) throws SQLException {
        String sql = "SELECT sub.id, sub.group_id, sub.sender_id, sub.username, sub.full_name, "
                + "sub.content, sub.iv, sub.created_at FROM ("
                + "  SELECT gm.id, gm.group_id, gm.sender_id, u.username, u.full_name, "
                + "         gm.content, gm.iv, gm.created_at "
                + "  FROM group_messages gm JOIN users u ON u.id = gm.sender_id "
                + "  WHERE gm.group_id = ? AND (?::bigint IS NULL OR gm.id < ?) "
                + "  ORDER BY gm.id DESC LIMIT ?"
                + ") sub ORDER BY sub.id ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            if (beforeMessageId == null) {
                ps.setNull(2, Types.BIGINT);
                ps.setNull(3, Types.BIGINT);
            } else {
                ps.setLong(2, beforeMessageId);
                ps.setLong(3, beforeMessageId);
            }
            ps.setInt(4, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<GroupMessageRow> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapMessageRow(rs));
                }
                return out;
            }
        }
    }

    private static GroupRow mapGroupRow(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        return new GroupRow(
                rs.getLong("id"),
                rs.getString("group_name"),
                rs.getLong("created_by"),
                rs.getString("creator_username"),
                rs.getBoolean("is_encrypted"),
                rs.getString("wrapped_encryption_key"),
                rs.getInt("member_count"),
                ts == null ? null : ts.toInstant()
        );
    }

    private static GroupMemberRow mapMemberRow(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("joined_at");
        return new GroupMemberRow(
                rs.getLong("group_id"),
                rs.getLong("user_id"),
                rs.getString("username"),
                rs.getString("full_name"),
                rs.getBoolean("is_admin"),
                ts == null ? null : ts.toInstant()
        );
    }

    private static GroupMessageRow mapMessageRow(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        return new GroupMessageRow(
                rs.getLong("id"),
                rs.getLong("group_id"),
                rs.getLong("sender_id"),
                rs.getString("username"),
                rs.getString("full_name"),
                rs.getString("content"),
                rs.getString("iv"),
                ts == null ? null : ts.toInstant()
        );
    }
}
