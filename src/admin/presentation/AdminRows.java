package admin.presentation;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Function;
import shared.dto.ActiveUserStatsDTO;
import shared.dto.FriendStatsDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.LoginHistoryDTO;
import shared.dto.SpamReportDTO;

/** Các record dòng bảng (view-model) dựng từ DTO của Server. */
final class AdminRows {
    private AdminRows() {
    }

    record LoginRow(long id, long userId, String username, String fullName, OffsetDateTime loginTime) {
        static LoginRow from(LoginHistoryDTO dto) {
            return new LoginRow(dto.id(), dto.userId(), dto.username(), nz(dto.fullName()),
                    AdminFormat.parseTime(dto.loginTimeIso()));
        }
    }

    record GroupRow(long id, String name, String creatorUsername, int memberCount, boolean encrypted,
            OffsetDateTime createdAt) {
        static GroupRow from(GroupDTO dto) {
            return new GroupRow(dto.id(), nz(dto.groupName()), nz(dto.creatorUsername()), dto.memberCount(),
                    dto.encrypted(), AdminFormat.parseTime(dto.createdAtIso()));
        }
    }

    record MemberRow(long userId, String username, String fullName, boolean admin, boolean online,
            OffsetDateTime joinedAt) {
        static MemberRow from(GroupMemberDTO dto) {
            return new MemberRow(dto.userId(), dto.username(), nz(dto.fullName()), dto.admin(), dto.online(),
                    AdminFormat.parseTime(dto.joinedAtIso()));
        }
    }

    record SpamRow(long id, String reporterUsername, long reportedId, String reportedUsername,
            String reportedEmail, UserRow.Status reportedStatus, String reason, OffsetDateTime createdAt) {
        static SpamRow from(SpamReportDTO dto) {
            return new SpamRow(dto.id(), dto.reporterUsername(), dto.reportedId(), dto.reportedUsername(),
                    nz(dto.reportedEmail()), UserRow.parse(UserRow.Status.class, dto.reportedStatus()),
                    nz(dto.reason()), AdminFormat.parseTime(dto.createdAtIso()));
        }
    }

    record FriendStatsRow(UserRow user, int directFriends, int friendsOfFriends) {
        static FriendStatsRow from(FriendStatsDTO dto) {
            return new FriendStatsRow(UserRow.from(dto.user()), dto.directFriendsCount(),
                    dto.friendsOfFriendsCount());
        }
    }

    record ActivityRow(UserRow user, int openAppCount, int chatPartners, int chatGroups) {
        static ActivityRow from(ActiveUserStatsDTO dto) {
            return new ActivityRow(UserRow.from(dto.user()), dto.openAppCount(), dto.chatPartnersCount(),
                    dto.chatGroupsCount());
        }
    }

    static <D, R> List<R> map(List<D> items, Function<D, R> mapper) {
        return items.stream().map(mapper).toList();
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }
}
