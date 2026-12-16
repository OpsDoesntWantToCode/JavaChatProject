package server.admin.dao;

import java.time.OffsetDateTime;

/** Các dòng kết quả nội bộ của {@link AdminStatsDAO}; không đưa ra ngoài server. */
public final class AdminStatsRows {
    private AdminStatsRows() {
    }

    public record GroupRow(long id, String groupName, long createdBy, String creatorUsername,
                           boolean encrypted, int memberCount, OffsetDateTime createdAt) {
    }

    public record GroupMemberRow(long groupId, long userId, String username, String fullName,
                                 boolean admin, OffsetDateTime joinedAt) {
    }

    public record SpamRow(long id, long reporterId, String reporterUsername, long reportedId,
                          String reportedUsername, String reportedStatus, String reason,
                          OffsetDateTime createdAt, String reportedEmail) {
    }

    public record FriendStatsRow(AdminUserRow user, int direct, int fof) {
    }

    public record ActivityRow(AdminUserRow user, int opens, int partners, int groups) {
    }
}
