package server.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Tiện ích lấy PostgreSQL transaction-scoped advisory lock dương (&gt; 0) theo cặp người dùng.
 * Tách biệt hoàn toàn với khóa toàn cục {@code -1L} của phân hệ Admin.
 */
public final class AdvisoryLockUtil {
    private static final long NS_DM = 1_000_000_000_000L;
    private static final long NS_FRIEND = 2_000_000_000_000L;

    private AdvisoryLockUtil() {
    }

    /** Khóa cặp hội thoại DM (dùng trước khi INSERT DM và khi xóa lịch sử 1 phía). */
    public static void lockDmPair(Connection conn, long userA, long userB) throws SQLException {
        acquire(conn, pairKey(NS_DM, userA, userB));
    }

    /** Khóa cặp quan hệ bạn bè / block. */
    public static void lockFriendPair(Connection conn, long userA, long userB) throws SQLException {
        acquire(conn, pairKey(NS_FRIEND, userA, userB));
    }

    static long pairKey(long namespace, long userA, long userB) {
        long min = Math.min(userA, userB);
        long max = Math.max(userA, userB);
        long mixed = (min * 1_000_003L) ^ (max * 1_000_033L) ^ namespace;
        long positive = mixed & Long.MAX_VALUE;
        return positive == 0L ? 1L : positive;
    }

    private static void acquire(Connection conn, long key) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
            ps.setLong(1, key);
            ps.execute();
        }
    }
}
