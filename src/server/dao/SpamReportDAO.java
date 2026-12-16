package server.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import server.util.TimestampUtil;
import shared.dto.SpamReportDTO;

/**
 * DAO ghi nhận báo cáo vi phạm / spam vào bảng {@code spam_reports}.
 */
public final class SpamReportDAO {
    public SpamReportDTO insertReport(Connection conn, long reporterId, long reportedId, String reason)
            throws SQLException {
        String sql = "WITH ins AS ("
                + "  INSERT INTO spam_reports (reporter_id, reported_id, reason) VALUES (?, ?, ?) RETURNING *"
                + ") "
                + "SELECT ins.id, ins.reporter_id, r1.username AS reporter_username, "
                + "       ins.reported_id, r2.username AS reported_username, r2.status AS reported_status, "
                + "       ins.reason, ins.created_at "
                + "FROM ins "
                + "JOIN users r1 ON r1.id = ins.reporter_id "
                + "JOIN users r2 ON r2.id = ins.reported_id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, reporterId);
            ps.setLong(2, reportedId);
            if (reason == null) {
                ps.setNull(3, Types.VARCHAR);
            } else {
                ps.setString(3, reason);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                Timestamp ts = rs.getTimestamp("created_at");
                return new SpamReportDTO(
                        rs.getLong("id"),
                        rs.getLong("reporter_id"),
                        rs.getString("reporter_username"),
                        rs.getLong("reported_id"),
                        rs.getString("reported_username"),
                        rs.getString("reported_status"),
                        rs.getString("reason"),
                        ts == null ? null : TimestampUtil.formatInstant(ts.toInstant()),
                        null // không trả email người bị báo cáo cho người báo cáo
                );
            }
        }
    }
}
