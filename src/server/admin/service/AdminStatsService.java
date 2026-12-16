package server.admin.service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.LongPredicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.postgresql.util.PSQLException;
import server.admin.dao.AdminStatsDAO;
import server.admin.dao.AdminStatsRows.GroupRow;
import server.admin.service.AdminUserService.StatusChangeResult;
import server.dao.DbConnectionFactory;
import shared.dto.ActiveUserStatsDTO;
import shared.dto.AdminDateRangeDTO;
import shared.dto.AdminGroupRefDTO;
import shared.dto.AdminSpamLockDTO;
import shared.dto.AdminUserStatusDTO;
import shared.dto.AdminYearDTO;
import shared.dto.FriendStatsDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.MonthCountDTO;
import shared.dto.SpamReportDTO;
import shared.dto.UserDTO;

/** Nghiệp vụ nhóm, báo cáo spam và thống kê của Admin (H4). Mọi truy vấn chỉ đọc, auto-commit. */
public class AdminStatsService {
    private static final Logger LOGGER = Logger.getLogger(AdminStatsService.class.getName());
    private static final String MSG_DB = "Lỗi cơ sở dữ liệu, vui lòng thử lại sau.";
    private static final String MSG_BAD_PAYLOAD = "Dữ liệu yêu cầu không hợp lệ.";
    private static final String MSG_GROUP_NOT_FOUND = "Không tìm thấy nhóm đã chọn.";
    private static final String MSG_REPORT_NOT_FOUND = "Không tìm thấy báo cáo đã chọn.";
    private static final String MSG_BAD_YEAR = "Năm không hợp lệ, cần từ 1900 đến 2100.";
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;

    /** Chi tiết một nhóm: thông tin nhóm và thành viên (Admin nhóm đứng đầu). */
    public record GroupDetail(GroupDTO group, List<GroupMemberDTO> members) {
    }

    /** Dữ liệu biểu đồ 12 tháng kèm danh sách năm chọn được (giảm dần). */
    public record ChartResult(int year, List<MonthCountDTO> months, List<Integer> years) {
    }

    @FunctionalInterface
    private interface Work<T> {
        T run(Connection c) throws SQLException;
    }

    private final DbConnectionFactory db;
    private final AdminStatsDAO dao;
    private final LongPredicate isOnline;
    private final AdminUserService userService;
    private final Clock clock;
    private final AdminUserValidator validator;

    public AdminStatsService(DbConnectionFactory db, AdminStatsDAO dao, LongPredicate isOnline,
                             AdminUserService userService, Clock clock) {
        this.db = Objects.requireNonNull(db, "db");
        this.dao = Objects.requireNonNull(dao, "dao");
        this.isOnline = Objects.requireNonNull(isOnline, "isOnline");
        this.userService = Objects.requireNonNull(userService, "userService");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.validator = new AdminUserValidator(clock);
    }

    // ---------- nhóm ----------

    public List<GroupDTO> listGroups() {
        return read("ADMIN_GROUP_LIST", c -> dao.groups(c).stream().map(AdminStatsService::toDto).toList());
    }

    public GroupDetail groupDetail(AdminGroupRefDTO ref) {
        if (ref == null) {
            throw new AdminServiceException(MSG_BAD_PAYLOAD);
        }
        long groupId = ref.groupId();
        if (groupId <= 0) {
            throw new AdminServiceException(MSG_GROUP_NOT_FOUND);
        }
        return read("ADMIN_GROUP_DETAIL", c -> {
            GroupRow group = dao.findGroup(c, groupId)
                    .orElseThrow(() -> new AdminServiceException(MSG_GROUP_NOT_FOUND));
            List<GroupMemberDTO> members = dao.groupMembers(c, groupId).stream()
                    .map(m -> new GroupMemberDTO(m.groupId(), m.userId(), m.username(), m.fullName(),
                            m.admin(), isOnline.test(m.userId()), AdminMapping.iso(m.joinedAt())))
                    .toList();
            // memberCount lấy từ chính danh sách vừa đọc để hai số luôn khớp dù hai câu truy vấn không cùng snapshot.
            GroupDTO g = toDto(group);
            return new GroupDetail(new GroupDTO(g.id(), g.groupName(), g.createdBy(), g.creatorUsername(),
                    g.encrypted(), members.size(), g.createdAtIso()), members);
        });
    }

    // ---------- spam ----------

    public List<SpamReportDTO> listSpam(AdminDateRangeDTO range) {
        OffsetDateTime[] r = resolveRange(range);
        return read("ADMIN_SPAM_LIST", c -> dao.spamReports(c, r[0], r[1]).stream()
                .map(s -> new SpamReportDTO(s.id(), s.reporterId(), s.reporterUsername(), s.reportedId(),
                        s.reportedUsername(), s.reportedStatus(), s.reason(), AdminMapping.iso(s.createdAt()),
                        s.reportedEmail()))
                .toList());
    }

    /** Khóa người bị báo cáo; phần ghi nằm trọn trong {@link AdminUserService#changeStatus}. */
    public StatusChangeResult lockReportedUser(long actorId, AdminSpamLockDTO dto) {
        if (dto == null) {
            throw new AdminServiceException(MSG_BAD_PAYLOAD);
        }
        long reportId = dto.reportId();
        if (reportId <= 0) {
            throw new AdminServiceException(MSG_REPORT_NOT_FOUND);
        }
        long reportedId = read("ADMIN_SPAM_LOCK_USER", c -> dao.findReportedId(c, reportId)
                .orElseThrow(() -> new AdminServiceException(MSG_REPORT_NOT_FOUND)));
        StatusChangeResult result = userService.changeStatus(actorId, new AdminUserStatusDTO(reportedId, "LOCKED"));
        LOGGER.info("Admin " + actorId + " khóa user " + reportedId + " từ báo cáo spam " + reportId);
        return result;
    }

    // ---------- thống kê ----------

    public List<UserDTO> newUsers(AdminDateRangeDTO range) {
        OffsetDateTime[] r = resolveRange(range);
        return read("ADMIN_NEW_USERS_STATS", c -> dao.newUsers(c, r[0], r[1]).stream()
                .map(u -> AdminMapping.userDto(u, isOnline.test(u.id()))).toList());
    }

    public List<FriendStatsDTO> friendStats() {
        return read("ADMIN_FRIEND_STATS", c -> dao.friendStats(c).stream()
                .map(f -> new FriendStatsDTO(AdminMapping.userDto(f.user(), isOnline.test(f.user().id())),
                        f.direct(), f.fof()))
                .toList());
    }

    public List<ActiveUserStatsDTO> activeUsers(AdminDateRangeDTO range) {
        OffsetDateTime[] r = resolveRange(range);
        return read("ADMIN_ACTIVE_USERS_STATS", c -> dao.activeUsers(c, r[0], r[1]).stream()
                .map(a -> new ActiveUserStatsDTO(AdminMapping.userDto(a.user(), isOnline.test(a.user().id())),
                        a.opens(), a.partners(), a.groups()))
                .toList());
    }

    public ChartResult chartRegistrations(AdminYearDTO dto) {
        return chart("ADMIN_CHART_REGISTRATIONS", dto, dao::registrationsByMonth, dao::registrationYears);
    }

    public ChartResult chartActivity(AdminYearDTO dto) {
        return chart("ADMIN_CHART_ACTIVITY", dto, dao::activityByMonth, dao::activityYears);
    }

    // ---------- nội bộ ----------

    @FunctionalInterface
    private interface MonthQuery {
        int[] run(Connection c, OffsetDateTime start, OffsetDateTime end) throws SQLException;
    }

    @FunctionalInterface
    private interface YearQuery {
        List<Integer> run(Connection c) throws SQLException;
    }

    private ChartResult chart(String op, AdminYearDTO dto, MonthQuery months, YearQuery yearQuery) {
        int currentYear = LocalDate.now(clock.withZone(AdminUserValidator.ZONE)).getYear();
        Integer requested = dto == null ? null : dto.year();
        int year = requested == null ? currentYear : requested;
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new AdminServiceException(MSG_BAD_YEAR);
        }
        OffsetDateTime start = LocalDate.of(year, 1, 1).atStartOfDay(AdminUserValidator.ZONE).toOffsetDateTime();
        OffsetDateTime end = LocalDate.of(year + 1, 1, 1).atStartOfDay(AdminUserValidator.ZONE).toOffsetDateTime();
        return read(op, c -> {
            int[] counts = months.run(c, start, end);
            List<MonthCountDTO> list = new ArrayList<>(12);
            for (int m = 1; m <= 12; m++) {
                list.add(new MonthCountDTO(m, counts[m - 1]));
            }
            TreeSet<Integer> years = new TreeSet<>(Comparator.reverseOrder());
            years.add(currentYear);
            years.add(year);
            for (int y : yearQuery.run(c)) {
                if (y >= MIN_YEAR && y <= MAX_YEAR) {
                    years.add(y);
                }
            }
            return new ChartResult(year, list, List.copyOf(years));
        });
    }

    private OffsetDateTime[] resolveRange(AdminDateRangeDTO range) {
        return validator.resolveRange(range == null ? null : range.fromDate(), range == null ? null : range.toDate());
    }

    private <T> T read(String op, Work<T> work) {
        try (Connection c = db.getConnection()) {
            return work.run(c);
        } catch (SQLException ex) {
            // Không log nguyên SQLException: Detail của PostgreSQL có thể chứa dữ liệu dòng.
            String msg = ex instanceof PSQLException p && p.getServerErrorMessage() != null
                    ? p.getServerErrorMessage().getMessage() : ex.getClass().getSimpleName();
            LOGGER.log(Level.SEVERE, "Lỗi SQL ở " + op + " (SQLSTATE " + ex.getSQLState() + "): " + msg);
            throw new AdminServiceException(MSG_DB);
        }
    }

    private static GroupDTO toDto(GroupRow g) {
        return new GroupDTO(g.id(), g.groupName(), g.createdBy(), g.creatorUsername(), g.encrypted(),
                g.memberCount(), AdminMapping.iso(g.createdAt()));
    }
}
