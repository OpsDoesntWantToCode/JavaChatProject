package server.dao;

import java.sql.Array;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import shared.dto.GlobalSearchHitDTO;

/**
 * DAO truy xuất tin nhắn 1-1, watermark xóa 1 phía, ẩn tin nhắn và tìm kiếm toàn cục.
 */
public final class DirectChatDAO {
    public record DirectMessageRow(
            long id,
            long senderId,
            String senderUsername,
            String senderFullName,
            long receiverId,
            String content,
            boolean read,
            Instant createdAt
    ) {
    }

    public record ConversationSummaryRow(
            UserRow partner,
            DirectMessageRow lastMessage,
            int unreadCount
    ) {
    }

    public DirectMessageRow insertMessage(Connection conn, long senderId, long receiverId, String content)
            throws SQLException {
        String sql = "WITH ins AS ("
                + "  INSERT INTO direct_messages (sender_id, receiver_id, content) VALUES (?, ?, ?) RETURNING *"
                + ") "
                + "SELECT ins.id, ins.sender_id, u.username, u.full_name, ins.receiver_id, "
                + "ins.content, ins.is_read, ins.created_at "
                + "FROM ins JOIN users u ON u.id = ins.sender_id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, senderId);
            ps.setLong(2, receiverId);
            ps.setString(3, content);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return mapMessageRow(rs);
            }
        }
    }

    public List<ConversationSummaryRow> listConversations(Connection conn, long myId) throws SQLException {
        String sql = "WITH visible AS ("
                + "  SELECT m.id, m.sender_id, m.receiver_id, m.content, m.is_read, m.created_at, "
                + "         CASE WHEN m.sender_id = ? THEN m.receiver_id ELSE m.sender_id END AS partner_id "
                + "  FROM direct_messages m "
                + "  LEFT JOIN conversation_clears c ON c.user_id = ? "
                + "       AND c.partner_id = CASE WHEN m.sender_id = ? THEN m.receiver_id ELSE m.sender_id END "
                + "  WHERE (m.sender_id = ? OR m.receiver_id = ?) "
                + "    AND m.id > COALESCE(c.last_cleared_message_id, 0) "
                + "    AND NOT EXISTS (SELECT 1 FROM message_hidden h WHERE h.message_id = m.id AND h.user_id = ?)"
                + "), ranked AS ("
                + "  SELECT v.*, "
                + "         ROW_NUMBER() OVER (PARTITION BY v.partner_id ORDER BY v.id DESC) AS rn, "
                + "         SUM(CASE WHEN v.receiver_id = ? AND NOT v.is_read THEN 1 ELSE 0 END) "
                + "             OVER (PARTITION BY v.partner_id) AS unread_count "
                + "  FROM visible v"
                + ") "
                + "SELECT r.id AS m_id, r.sender_id, su.username AS sender_username, su.full_name AS sender_full_name, "
                + "       r.receiver_id, r.content, r.is_read, r.created_at AS m_created_at, r.unread_count, "
                + "       pu.id AS p_id, pu.username AS p_username, pu.full_name AS p_full_name, "
                + "       pu.address AS p_address, pu.dob AS p_dob, pu.gender AS p_gender, "
                + "       pu.email AS p_email, pu.status AS p_status, pu.role AS p_role, "
                + "       pu.last_seen_at AS p_last_seen_at, pu.created_at AS p_created_at "
                + "FROM ranked r "
                + "JOIN users su ON su.id = r.sender_id "
                + "JOIN users pu ON pu.id = r.partner_id "
                + "WHERE r.rn = 1 "
                + "ORDER BY r.id DESC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 1; i <= 7; i++) {
                ps.setLong(i, myId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<ConversationSummaryRow> out = new ArrayList<>();
                while (rs.next()) {
                    Date dob = rs.getDate("p_dob");
                    Timestamp pLastSeen = rs.getTimestamp("p_last_seen_at");
                    Timestamp pCreated = rs.getTimestamp("p_created_at");
                    UserRow partner = new UserRow(
                            rs.getLong("p_id"),
                            rs.getString("p_username"),
                            "",
                            rs.getString("p_full_name"),
                            rs.getString("p_address"),
                            dob == null ? null : dob.toLocalDate(),
                            rs.getString("p_gender"),
                            rs.getString("p_email"),
                            rs.getString("p_status"),
                            rs.getString("p_role"),
                            pLastSeen == null ? null : pLastSeen.toInstant(),
                            pCreated == null ? null : pCreated.toInstant()
                    );
                    Timestamp mCreated = rs.getTimestamp("m_created_at");
                    DirectMessageRow lastMsg = new DirectMessageRow(
                            rs.getLong("m_id"),
                            rs.getLong("sender_id"),
                            rs.getString("sender_username"),
                            rs.getString("sender_full_name"),
                            rs.getLong("receiver_id"),
                            rs.getString("content"),
                            rs.getBoolean("is_read"),
                            mCreated == null ? null : mCreated.toInstant()
                    );
                    out.add(new ConversationSummaryRow(partner, lastMsg, rs.getInt("unread_count")));
                }
                return out;
            }
        }
    }

    public List<DirectMessageRow> listHistory(
            Connection conn, long myId, long partnerId, Long beforeMessageId, int limit
    ) throws SQLException {
        String sql = "SELECT sub.id, sub.sender_id, sub.username, sub.full_name, sub.receiver_id, "
                + "sub.content, sub.is_read, sub.created_at FROM ("
                + "  SELECT m.id, m.sender_id, u.username, u.full_name, m.receiver_id, "
                + "         m.content, m.is_read, m.created_at "
                + "  FROM direct_messages m "
                + "  JOIN users u ON u.id = m.sender_id "
                + "  LEFT JOIN conversation_clears c ON c.user_id = ? AND c.partner_id = ? "
                + "  WHERE ((m.sender_id = ? AND m.receiver_id = ?) OR (m.sender_id = ? AND m.receiver_id = ?)) "
                + "    AND m.id > COALESCE(c.last_cleared_message_id, 0) "
                + "    AND (?::bigint IS NULL OR m.id < ?) "
                + "    AND NOT EXISTS (SELECT 1 FROM message_hidden h WHERE h.message_id = m.id AND h.user_id = ?) "
                + "  ORDER BY m.id DESC LIMIT ?"
                + ") sub ORDER BY sub.id ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, myId);
            ps.setLong(2, partnerId);
            ps.setLong(3, myId);
            ps.setLong(4, partnerId);
            ps.setLong(5, partnerId);
            ps.setLong(6, myId);
            if (beforeMessageId == null) {
                ps.setNull(7, Types.BIGINT);
                ps.setNull(8, Types.BIGINT);
            } else {
                ps.setLong(7, beforeMessageId);
                ps.setLong(8, beforeMessageId);
            }
            ps.setLong(9, myId);
            ps.setInt(10, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<DirectMessageRow> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapMessageRow(rs));
                }
                return out;
            }
        }
    }

    public int markRead(Connection conn, long myId, long partnerId) throws SQLException {
        String sql = "UPDATE direct_messages SET is_read = TRUE "
                + "WHERE sender_id = ? AND receiver_id = ? AND is_read = FALSE "
                + "AND id > COALESCE((SELECT last_cleared_message_id FROM conversation_clears "
                + "WHERE user_id = ? AND partner_id = ?), 0) "
                + "AND NOT EXISTS (SELECT 1 FROM message_hidden mh "
                + "WHERE mh.message_id = direct_messages.id AND mh.user_id = ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, partnerId);
            ps.setLong(2, myId);
            ps.setLong(3, myId);
            ps.setLong(4, partnerId);
            ps.setLong(5, myId);
            return ps.executeUpdate();
        }
    }

    public long findMaxMessageId(Connection conn, long userA, long userB) throws SQLException {
        String sql = "SELECT COALESCE(MAX(id), 0) FROM direct_messages "
                + "WHERE (sender_id = ? AND receiver_id = ?) OR (sender_id = ? AND receiver_id = ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userA);
            ps.setLong(2, userB);
            ps.setLong(3, userB);
            ps.setLong(4, userA);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public void upsertConversationClear(Connection conn, long userId, long partnerId, long cutoffId)
            throws SQLException {
        String sql = "INSERT INTO conversation_clears (user_id, partner_id, last_cleared_message_id, cleared_at) "
                + "VALUES (?, ?, ?, clock_timestamp()) "
                + "ON CONFLICT (user_id, partner_id) DO UPDATE SET "
                + "last_cleared_message_id = GREATEST(conversation_clears.last_cleared_message_id, EXCLUDED.last_cleared_message_id), "
                + "cleared_at = EXCLUDED.cleared_at";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, partnerId);
            ps.setLong(3, cutoffId);
            ps.executeUpdate();
        }
    }

    public int countMessagesBelongingToPair(Connection conn, long myId, long partnerId, List<Long> messageIds)
            throws SQLException {
        String sql = "SELECT COUNT(*) FROM direct_messages "
                + "WHERE id = ANY(?) AND ((sender_id = ? AND receiver_id = ?) OR (sender_id = ? AND receiver_id = ?))";
        Array idArray = conn.createArrayOf("bigint", messageIds.toArray(Long[]::new));
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setArray(1, idArray);
            ps.setLong(2, myId);
            ps.setLong(3, partnerId);
            ps.setLong(4, partnerId);
            ps.setLong(5, myId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        } finally {
            idArray.free();
        }
    }

    public int insertHiddenMessages(Connection conn, long myId, List<Long> messageIds) throws SQLException {
        String sql = "INSERT INTO message_hidden (message_id, user_id, hidden_at) "
                + "SELECT unnest(?::bigint[]), ?, NOW() ON CONFLICT DO NOTHING";
        Array idArray = conn.createArrayOf("bigint", messageIds.toArray(Long[]::new));
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setArray(1, idArray);
            ps.setLong(2, myId);
            return ps.executeUpdate();
        } finally {
            idArray.free();
        }
    }

    public List<DirectMessageRow> searchLocal(
            Connection conn, long myId, long partnerId, String likePattern, int limit
    ) throws SQLException {
        String sql = "SELECT m.id, m.sender_id, u.username, u.full_name, m.receiver_id, "
                + "m.content, m.is_read, m.created_at "
                + "FROM direct_messages m "
                + "JOIN users u ON u.id = m.sender_id "
                + "LEFT JOIN conversation_clears c ON c.user_id = ? AND c.partner_id = ? "
                + "WHERE ((m.sender_id = ? AND m.receiver_id = ?) OR (m.sender_id = ? AND m.receiver_id = ?)) "
                + "  AND m.id > COALESCE(c.last_cleared_message_id, 0) "
                + "  AND NOT EXISTS (SELECT 1 FROM message_hidden h WHERE h.message_id = m.id AND h.user_id = ?) "
                + "  AND m.content ILIKE ? ESCAPE '\\' "
                + "ORDER BY m.id DESC LIMIT ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, myId);
            ps.setLong(2, partnerId);
            ps.setLong(3, myId);
            ps.setLong(4, partnerId);
            ps.setLong(5, partnerId);
            ps.setLong(6, myId);
            ps.setLong(7, myId);
            ps.setString(8, likePattern);
            ps.setInt(9, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<DirectMessageRow> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(mapMessageRow(rs));
                }
                return out;
            }
        }
    }

    public List<GlobalSearchHitDTO> searchGlobal(Connection conn, long myId, String likePattern, int limit)
            throws SQLException {
        String sql = "SELECT chat_type, target_id, target_title, message_id, sender_name, content, created_at FROM ("
                + "  SELECT 'DIRECT' AS chat_type, "
                + "         CASE WHEN m.sender_id = ? THEN m.receiver_id ELSE m.sender_id END AS target_id, "
                + "         pu.full_name AS target_title, "
                + "         m.id AS message_id, su.full_name AS sender_name, m.content, m.created_at "
                + "  FROM direct_messages m "
                + "  JOIN users su ON su.id = m.sender_id "
                + "  JOIN users pu ON pu.id = CASE WHEN m.sender_id = ? THEN m.receiver_id ELSE m.sender_id END "
                + "  LEFT JOIN conversation_clears c ON c.user_id = ? "
                + "       AND c.partner_id = CASE WHEN m.sender_id = ? THEN m.receiver_id ELSE m.sender_id END "
                + "  WHERE (m.sender_id = ? OR m.receiver_id = ?) "
                + "    AND m.id > COALESCE(c.last_cleared_message_id, 0) "
                + "    AND NOT EXISTS (SELECT 1 FROM message_hidden h WHERE h.message_id = m.id AND h.user_id = ?) "
                + "    AND m.content ILIKE ? ESCAPE '\\' "
                + "  UNION ALL "
                + "  SELECT 'GROUP' AS chat_type, g.id AS target_id, g.group_name AS target_title, "
                + "         gm.id AS message_id, su.full_name AS sender_name, gm.content, gm.created_at "
                + "  FROM group_messages gm "
                + "  JOIN chat_groups g ON g.id = gm.group_id "
                + "  JOIN group_members mem ON mem.group_id = g.id AND mem.user_id = ? "
                + "  JOIN users su ON su.id = gm.sender_id "
                + "  WHERE g.is_encrypted = FALSE AND gm.content ILIKE ? ESCAPE '\\'"
                + ") hits ORDER BY created_at DESC, message_id DESC LIMIT ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, myId);
            ps.setLong(2, myId);
            ps.setLong(3, myId);
            ps.setLong(4, myId);
            ps.setLong(5, myId);
            ps.setLong(6, myId);
            ps.setLong(7, myId);
            ps.setString(8, likePattern);
            ps.setLong(9, myId);
            ps.setString(10, likePattern);
            ps.setInt(11, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<GlobalSearchHitDTO> out = new ArrayList<>();
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("created_at");
                    out.add(new GlobalSearchHitDTO(
                            rs.getString("chat_type"),
                            rs.getLong("target_id"),
                            rs.getString("target_title"),
                            rs.getLong("message_id"),
                            rs.getString("sender_name"),
                            rs.getString("content"),
                            ts == null ? null : server.service.UserInputValidator.formatInstant(ts.toInstant())
                    ));
                }
                return out;
            }
        }
    }

    public boolean existsIncomingDmFrom(Connection conn, long reporterId, long reportedId) throws SQLException {
        String sql = "SELECT 1 FROM direct_messages WHERE sender_id = ? AND receiver_id = ? LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, reportedId);
            ps.setLong(2, reporterId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static DirectMessageRow mapMessageRow(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        return new DirectMessageRow(
                rs.getLong("id"),
                rs.getLong("sender_id"),
                rs.getString("username"),
                rs.getString("full_name"),
                rs.getLong("receiver_id"),
                rs.getString("content"),
                rs.getBoolean("is_read"),
                ts == null ? null : ts.toInstant()
        );
    }
}
