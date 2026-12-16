package e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import admin.network.AdminClientException;
import admin.network.AdminResults;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import shared.dto.AccountLockedPushDTO;
import shared.dto.ActiveUserStatsDTO;
import shared.dto.AdminLoginHistoryFilterDTO;
import shared.dto.AdminUserCreateDTO;
import shared.dto.AdminUserFilterDTO;
import shared.dto.AdminUserUpdateDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendStatsDTO;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupDTO;
import shared.dto.LoginHistoryDTO;
import shared.dto.MonthCountDTO;
import shared.dto.SpamReportDTO;
import shared.dto.UserDTO;
import user.network.UserPushListener;

/**
 * Hành trình P0 cho Phân hệ Quản trị (A1a–A9) & Đồng bộ chéo 2 chiều User <-> Admin.
 */
final class AdminSyncJourneys {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private AdminSyncJourneys() {
    }

    static void adminRbacAndLastActiveAdminGuard(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.UserSession normalUser = E2eFixtures.openUser(h);
             E2eFixtures.AdminSession nonAdminSock = E2eFixtures.openAdmin(h);
             E2eFixtures.AdminSession adminSock = E2eFixtures.openAdmin(h)) {
            UserDTO u = E2eFixtures.registerAndLogin(normalUser, "rbac_u");

            // User thường không được đăng nhập kênh ADMIN
            ExecutionException nonAdminErr = assertThrows(ExecutionException.class,
                    () -> nonAdminSock.api().login(u.username(), E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS));
            assertTrue(nonAdminErr.getCause() instanceof AdminClientException);

            // Admin duy nhất (hai.admin) không thể tự khóa hoặc xóa mềm chính mình
            UserDTO hai = adminSock.loginDefault();
            assertEquals("ADMIN", hai.role());
            assertThrows(ExecutionException.class,
                    () -> adminSock.api().changeUserStatus(hai.id(), "LOCKED").get(8, TimeUnit.SECONDS));
            assertThrows(ExecutionException.class,
                    () -> adminSock.api().changeUserStatus(hai.id(), "DELETED").get(8, TimeUnit.SECONDS));
            assertEquals("ACTIVE", h.queryScalar("SELECT status FROM users WHERE id = ?", hai.id()));
        }
    }

    static void adminCrudUpdateSyncResetPasswordLockUnlockDelete(CleanRoomE2EHarness h) throws Exception {
        String uname = E2eFixtures.uid("adm_u");
        try (E2eFixtures.AdminSession admin = E2eFixtures.openAdmin(h);
             E2eFixtures.UserSession user = E2eFixtures.openUser(h)) {
            admin.loginDefault();

            // Admin tạo user mới -> User đăng nhập được
            UserDTO created = admin.api().createUser(new AdminUserCreateDTO(
                    uname, "Lê Thị Ban Đầu", "Quận 3", "2003-02-10", "FEMALE",
                    uname + "@example.test", E2eFixtures.DEFAULT_PASS)).get(8, TimeUnit.SECONDS);
            UserDTO loggedIn = user.api().login(uname, E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);
            assertEquals(created.id(), loggedIn.id());

            // Admin sửa hồ sơ -> User gọi getProfile() thấy 4 trường mới
            admin.api().updateUser(new AdminUserUpdateDTO(
                    created.id(), uname, "Lê Thị Đã Sửa", "Cần Thơ", "2001-08-22", "OTHER",
                    uname + "@example.test")).get(8, TimeUnit.SECONDS);
            UserDTO freshProfile = user.api().getProfile().get(8, TimeUnit.SECONDS);
            assertEquals("Lê Thị Đã Sửa", freshProfile.fullName());
            assertEquals("Cần Thơ", freshProfile.address());
            assertEquals("2001-08-22", freshProfile.dobIso());
            assertEquals("OTHER", freshProfile.gender());

            // Admin reset mật khẩu -> mật khẩu cũ lỗi, mới đăng nhập được
            admin.api().resetPassword(created.id(), "AdminReset@9").get(8, TimeUnit.SECONDS);
            user.api().logout().get(8, TimeUnit.SECONDS);
            assertThrows(ExecutionException.class,
                    () -> user.api().login(uname, E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS));
            user.api().login(uname, "AdminReset@9").get(8, TimeUnit.SECONDS);

            // 1.5: Admin khởi tạo lại mật khẩu ngẫu nhiên -> email tới hộp thư user, User đang online bị đăng xuất,
            // mật khẩu cũ lỗi, mật khẩu trong email đăng nhập được
            String email = uname + "@example.test";
            h.smtpLoopback().clear();
            user.clearEvents();
            admin.api().resetPasswordByEmail(created.id()).get(15, TimeUnit.SECONDS);
            LocalSmtpLoopback.CapturedEmail mail = h.smtpLoopback().awaitEmailFor(email, Duration.ofSeconds(8));
            assertTrue(mail.bodyUtf8().contains("Lê Thị Đã Sửa"), "Email phải chào đúng họ tên: " + mail.bodyUtf8());
            String emailedPw = E2eFixtures.extractResetPassword(mail.bodyUtf8());
            AccountLockedPushDTO resetPush = user.awaitAccountLocked(Duration.ofSeconds(5));
            assertEquals("PASSWORD_RESET", resetPush.status());
            user.awaitState(UserPushListener.ConnectionState.DISCONNECTED, Duration.ofSeconds(5));
            assertThrows(ExecutionException.class,
                    () -> user.api().login(uname, "AdminReset@9").get(8, TimeUnit.SECONDS));
            user.api().login(uname, emailedPw).get(8, TimeUnit.SECONDS);

            // Admin khóa User đang online -> nhận PUSH_ACCOUNT_LOCKED + DISCONNECTED + không login lại được
            user.clearEvents();
            AdminResults.StatusChangeResult lockRes = admin.api().changeUserStatus(created.id(), "LOCKED")
                    .get(8, TimeUnit.SECONDS);
            assertTrue(lockRes.sessionRevoked());
            AccountLockedPushDTO lockedPush = user.awaitAccountLocked(Duration.ofSeconds(5));
            assertEquals("LOCKED", lockedPush.status());
            user.awaitState(UserPushListener.ConnectionState.DISCONNECTED, Duration.ofSeconds(5));
            assertThrows(ExecutionException.class,
                    () -> user.api().login(uname, emailedPw).get(8, TimeUnit.SECONDS));

            // Admin mở khóa -> User đăng nhập lại được
            admin.api().changeUserStatus(created.id(), "ACTIVE").get(8, TimeUnit.SECONDS);
            user.api().login(uname, emailedPw).get(8, TimeUnit.SECONDS);

            // Admin xóa mềm -> bị khóa phiên & chặn đăng nhập
            admin.api().changeUserStatus(created.id(), "DELETED").get(8, TimeUnit.SECONDS);
            assertEquals("DELETED", h.queryScalar("SELECT status FROM users WHERE id = ?", created.id()));
            assertThrows(ExecutionException.class,
                    () -> user.api().login(uname, emailedPw).get(8, TimeUnit.SECONDS));
        }
    }

    static void adminUserFilterSortHistoryAndFriends(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.AdminSession admin = E2eFixtures.openAdmin(h);
             E2eFixtures.UserSession u1 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession u2 = E2eFixtures.openUser(h)) {
            admin.loginDefault();
            UserDTO a = E2eFixtures.registerAndLogin(u1, "flt_a");
            UserDTO b = E2eFixtures.registerAndLogin(u2, "flt_b");

            FriendRequestDTO req = u1.api().sendFriendRequest(b.id()).get(8, TimeUnit.SECONDS);
            u2.api().respondFriendRequest(req.requestId(), true).get(8, TimeUnit.SECONDS);

            // Lọc username + trạng thái ACTIVE
            List<UserDTO> activeMatch = admin.api().listUsers(
                    new AdminUserFilterDTO(null, a.username(), "ACTIVE", "FULL_NAME", "ASC"))
                    .get(8, TimeUnit.SECONDS);
            assertEquals(1, activeMatch.size());
            assertEquals(a.id(), activeMatch.get(0).id());

            // Lọc theo trạng thái LOCKED phải loại trừ a
            List<UserDTO> lockedList = admin.api().listUsers(
                    new AdminUserFilterDTO(null, a.username(), "LOCKED", "CREATED_AT", "DESC"))
                    .get(8, TimeUnit.SECONDS);
            assertTrue(lockedList.isEmpty());

            // Lịch sử đăng nhập & danh sách bạn bè của user khớp hoạt động thật
            List<LoginHistoryDTO> userHistory = admin.api().userLoginHistory(a.id(), 20).get(8, TimeUnit.SECONDS);
            assertFalse(userHistory.isEmpty());
            assertEquals(a.id(), userHistory.get(0).userId());

            List<UserDTO> userFriends = admin.api().userFriends(a.id()).get(8, TimeUnit.SECONDS);
            assertEquals(1, userFriends.size());
            assertEquals(b.id(), userFriends.get(0).id());
        }
    }

    static void adminGlobalLoginHistoryAndGroupsDetail(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.AdminSession admin = E2eFixtures.openAdmin(h);
             E2eFixtures.UserSession u1 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession u2 = E2eFixtures.openUser(h)) {
            admin.loginDefault();
            UserDTO a = E2eFixtures.registerAndLogin(u1, "glh_a");
            UserDTO b = E2eFixtures.registerAndLogin(u2, "glh_b");

            // A2: Lịch sử đăng nhập toàn cục mới nhất trước
            List<LoginHistoryDTO> global = admin.api().globalLoginHistory(
                    new AdminLoginHistoryFilterDTO(b.username(), null, null, 50)).get(8, TimeUnit.SECONDS);
            assertFalse(global.isEmpty());
            assertEquals(b.username(), global.get(0).username());

            // A3: User tạo nhóm -> Admin thấy trong listGroups() và đúng members/admins trong groupDetail()
            String groupName = "Nhóm Đồng Bộ " + E2eFixtures.uid("g");
            GroupDTO created = u1.api().createGroup(
                    new GroupCreateRequestDTO(groupName, true, List.of(b.username())))
                    .get(8, TimeUnit.SECONDS).group();

            List<GroupDTO> allGroups = admin.api().listGroups().get(8, TimeUnit.SECONDS);
            assertTrue(allGroups.stream().anyMatch(g -> g.id() == created.id() && groupName.equals(g.groupName())));

            AdminResults.GroupDetailResult detail = admin.api().groupDetail(created.id()).get(8, TimeUnit.SECONDS);
            assertEquals(2, detail.members().size());
            assertTrue(detail.members().stream().anyMatch(m -> m.userId() == a.id() && m.admin()));
            assertTrue(detail.members().stream().anyMatch(m -> m.userId() == b.id() && !m.admin()));
        }
    }

    static void adminSpamListDateRangeAndLiveSpamLockKick(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.AdminSession admin = E2eFixtures.openAdmin(h);
             E2eFixtures.UserSession reporter = E2eFixtures.openUser(h);
             E2eFixtures.UserSession victim = E2eFixtures.openUser(h)) {
            admin.loginDefault();
            UserDTO rep = E2eFixtures.registerAndLogin(reporter, "spr_r");
            UserDTO v = E2eFixtures.registerAndLogin(victim, "spr_v");

            victim.api().sendDirectMessage(rep.id(), "Tin nhắn làm phiền").get(8, TimeUnit.SECONDS);
            String reason = "Spam đồng bộ Admin " + E2eFixtures.uid("sp");
            SpamReportDTO report = reporter.api().submitSpamReport(v.id(), reason).get(8, TimeUnit.SECONDS);
            // Người báo cáo không nhận email của người bị báo cáo
            assertNull(report.reportedEmail());

            LocalDate today = LocalDate.now(VN_ZONE);
            List<SpamReportDTO> todayReports = admin.api().listSpamReports(today, today).get(8, TimeUnit.SECONDS);
            assertTrue(todayReports.stream().anyMatch(r -> r.id() == report.id() && reason.equals(r.reason())));
            // 4.2: Admin nhận email người bị báo cáo để lọc theo email
            assertTrue(todayReports.stream().anyMatch(r -> r.id() == report.id() && v.email().equals(r.reportedEmail())));

            List<SpamReportDTO> pastReports = admin.api().listSpamReports(today.minusDays(15), today.minusDays(10))
                    .get(8, TimeUnit.SECONDS);
            assertFalse(pastReports.stream().anyMatch(r -> r.id() == report.id()));

            // Khóa qua báo cáo spam -> đá văng victim đang online
            victim.clearEvents();
            AdminResults.SpamLockResult lockRes = admin.api().lockReportedUser(report.id()).get(8, TimeUnit.SECONDS);
            assertEquals("LOCKED", lockRes.user().status());
            assertTrue(lockRes.sessionRevoked());
            AccountLockedPushDTO push = victim.awaitAccountLocked(Duration.ofSeconds(5));
            assertEquals("LOCKED", push.status());
            victim.awaitState(UserPushListener.ConnectionState.DISCONNECTED, Duration.ofSeconds(5));
        }
    }

    static void adminNewUsersAndRegistrationChart12Months(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.AdminSession admin = E2eFixtures.openAdmin(h);
             E2eFixtures.UserSession user = E2eFixtures.openUser(h)) {
            admin.loginDefault();
            LocalDate today = LocalDate.now(VN_ZONE);
            int year = today.getYear();
            int month = today.getMonthValue();

            int beforeMonthCount = extractMonthCount(
                    admin.api().registrationChart(year).get(8, TimeUnit.SECONDS).months(), month);

            UserDTO u = E2eFixtures.registerAndLogin(user, "newu");

            // A5: Khoảng ngày hôm nay chứa user mới; quá khứ không chứa
            List<UserDTO> todayNew = admin.api().newUsers(today, today).get(8, TimeUnit.SECONDS);
            assertTrue(todayNew.stream().anyMatch(x -> x.id() == u.id()));
            List<UserDTO> oldNew = admin.api().newUsers(today.minusDays(20), today.minusDays(15))
                    .get(8, TimeUnit.SECONDS);
            assertFalse(oldNew.stream().anyMatch(x -> x.id() == u.id()));

            // A6: Biểu đồ 12 tháng trả đủ 12 tháng và tháng hiện tại tăng +1
            AdminResults.ChartResult chart = admin.api().registrationChart(year).get(8, TimeUnit.SECONDS);
            assertEquals(12, chart.months().size());
            assertEquals(beforeMonthCount + 1, extractMonthCount(chart.months(), month));
        }
    }

    static void adminFriendStatsFofTriad(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.AdminSession admin = E2eFixtures.openAdmin(h);
             E2eFixtures.UserSession ua = E2eFixtures.openUser(h);
             E2eFixtures.UserSession ub = E2eFixtures.openUser(h);
             E2eFixtures.UserSession uc = E2eFixtures.openUser(h);
             E2eFixtures.UserSession ud = E2eFixtures.openUser(h)) {
            admin.loginDefault();
            UserDTO a = E2eFixtures.registerAndLogin(ua, "fof_a");
            UserDTO b = E2eFixtures.registerAndLogin(ub, "fof_b");
            UserDTO c = E2eFixtures.registerAndLogin(uc, "fof_c");
            UserDTO d = E2eFixtures.registerAndLogin(ud, "fof_d");

            // Đồ thị cô lập: A-B, B-C, D đứng riêng
            FriendRequestDTO ab = ua.api().sendFriendRequest(b.id()).get(8, TimeUnit.SECONDS);
            ub.api().respondFriendRequest(ab.requestId(), true).get(8, TimeUnit.SECONDS);
            FriendRequestDTO bc = ub.api().sendFriendRequest(c.id()).get(8, TimeUnit.SECONDS);
            uc.api().respondFriendRequest(bc.requestId(), true).get(8, TimeUnit.SECONDS);

            List<FriendStatsDTO> stats = admin.api().friendStats().get(8, TimeUnit.SECONDS);
            FriendStatsDTO statA = findFriendStat(stats, a.id());
            FriendStatsDTO statB = findFriendStat(stats, b.id());
            FriendStatsDTO statD = findFriendStat(stats, d.id());

            assertEquals(1, statA.directFriendsCount());
            assertEquals(1, statA.friendsOfFriendsCount()); // chỉ có C
            assertEquals(2, statB.directFriendsCount());
            assertEquals(0, statB.friendsOfFriendsCount());
            assertEquals(0, statD.directFriendsCount());
            assertEquals(0, statD.friendsOfFriendsCount());
        }
    }

    static void adminActiveUsersAndActivityChart12Months(CleanRoomE2EHarness h) throws Exception {
        try (E2eFixtures.AdminSession admin = E2eFixtures.openAdmin(h);
             E2eFixtures.UserSession u1 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession u2 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession u3 = E2eFixtures.openUser(h);
             E2eFixtures.UserSession u1SecondSession = E2eFixtures.openUser(h)) {
            admin.loginDefault();
            LocalDate today = LocalDate.now(VN_ZONE);
            int year = today.getYear();
            int month = today.getMonthValue();

            int beforeActivityDistinct = extractMonthCount(
                    admin.api().activityChart(year).get(8, TimeUnit.SECONDS).months(), month);

            UserDTO a = E2eFixtures.registerAndLogin(u1, "act_a");
            UserDTO b = E2eFixtures.registerAndLogin(u2, "act_b");
            UserDTO c = E2eFixtures.registerAndLogin(u3, "act_c");

            // a chat DM với 2 người (b, c) và 1 nhóm với b
            u1.api().sendDirectMessage(b.id(), "Hi B").get(8, TimeUnit.SECONDS);
            u1.api().sendDirectMessage(c.id(), "Hi C").get(8, TimeUnit.SECONDS);
            GroupDTO g = u1.api().createGroup(
                    new GroupCreateRequestDTO("Nhóm Active", false, List.of(b.username())))
                    .get(8, TimeUnit.SECONDS).group();
            u1.api().sendGroupMessage(g.id(), "Hi Group").get(8, TimeUnit.SECONDS);

            ActiveUserStatsDTO stat1 = findActiveStat(
                    admin.api().activeUsers(today, today).get(8, TimeUnit.SECONDS), a.id());
            assertEquals(1, stat1.openAppCount());
            assertEquals(2, stat1.chatPartnersCount());
            assertEquals(1, stat1.chatGroupsCount());

            // Mở phiên thứ 2 (UUID khác) -> openAppCount thành 2, nhưng activityChart vẫn đếm DISTINCT user_id (+3 tổng cho a, b, c)
            u1SecondSession.api().login(a.username(), E2eFixtures.DEFAULT_PASS).get(8, TimeUnit.SECONDS);
            ActiveUserStatsDTO stat2 = findActiveStat(
                    admin.api().activeUsers(today, today).get(8, TimeUnit.SECONDS), a.id());
            assertEquals(2, stat2.openAppCount());

            AdminResults.ChartResult actChart = admin.api().activityChart(year).get(8, TimeUnit.SECONDS);
            assertEquals(12, actChart.months().size());
            assertEquals(beforeActivityDistinct + 3, extractMonthCount(actChart.months(), month));
            assertNotEquals(beforeActivityDistinct + 4, extractMonthCount(actChart.months(), month));
        }
    }

    private static int extractMonthCount(List<MonthCountDTO> months, int month) {
        return months.stream()
                .filter(m -> m.month() == month)
                .mapToInt(MonthCountDTO::count)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Thiếu tháng " + month + " trong biểu đồ"));
    }

    private static FriendStatsDTO findFriendStat(List<FriendStatsDTO> list, long userId) {
        return list.stream()
                .filter(s -> s.user().id() == userId)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Thiếu FriendStats cho userId=" + userId));
    }

    private static ActiveUserStatsDTO findActiveStat(List<ActiveUserStatsDTO> list, long userId) {
        return list.stream()
                .filter(s -> s.user().id() == userId)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Thiếu ActiveUserStats cho userId=" + userId));
    }
}
