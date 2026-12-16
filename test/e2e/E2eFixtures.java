package e2e;

import admin.network.AdminServiceClient;
import admin.network.AdminSocketClient;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import shared.dto.AccountLockedPushDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendStatusPushDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.GroupUpdatedPushDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UserDTO;
import user.network.UserPushListener;
import user.network.UserServiceClient;
import user.network.UserSocketClient;

/**
 * Tiện ích dùng chung cho các hành trình E2E thực tế: tạo tài khoản hậu tố ngẫu nhiên,
 * bọc phiên TCP Socket User/Admin với bộ ghi push realtime và hàm chờ điều kiện.
 */
public final class E2eFixtures {
    public static final String DEFAULT_PASS = "Pass@123";
    private static final Pattern RESET_PW_PATTERN = Pattern.compile("Mật khẩu mới của bạn là:\\s*(\\S+)");

    private E2eFixtures() {
    }

    public static String uid(String prefix) {
        String sfx = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return prefix + "_" + sfx;
    }

    public static UserSession openUser(CleanRoomE2EHarness h) {
        return new UserSession(h);
    }

    public static AdminSession openAdmin(CleanRoomE2EHarness h) {
        return new AdminSession(h);
    }

    public static UserDTO registerAndLogin(UserSession session, String prefix) throws Exception {
        String username = uid(prefix);
        UserDTO created = session.api().register(new RegisterRequestDTO(
                username,
                "E2E " + username,
                "TP.HCM",
                "2003-04-12",
                "MALE",
                username + "@example.test",
                DEFAULT_PASS)).get(8, TimeUnit.SECONDS);
        return session.api().login(created.username(), DEFAULT_PASS).get(8, TimeUnit.SECONDS);
    }

    public static String extractResetPassword(String emailBody) {
        if (emailBody == null) {
            throw new AssertionError("Nội dung email reset bị null");
        }
        Matcher m = RESET_PW_PATTERN.matcher(emailBody);
        if (!m.find()) {
            throw new AssertionError("Không tìm thấy mật khẩu mới trong email: " + emailBody);
        }
        return m.group(1).trim();
    }

    public static final class UserSession implements AutoCloseable {
        private final UserSocketClient socket;
        private final UserServiceClient api;
        private final List<DirectMessageDTO> dms = new CopyOnWriteArrayList<>();
        private final List<GroupMessageDTO> groupMsgs = new CopyOnWriteArrayList<>();
        private final List<FriendRequestDTO> friendRequests = new CopyOnWriteArrayList<>();
        private final List<FriendStatusPushDTO> friendStatuses = new CopyOnWriteArrayList<>();
        private final List<GroupUpdatedPushDTO> groupUpdates = new CopyOnWriteArrayList<>();
        private final List<AccountLockedPushDTO> accountLocks = new CopyOnWriteArrayList<>();
        private final List<UserPushListener.ConnectionState> states = new CopyOnWriteArrayList<>();

        UserSession(CleanRoomE2EHarness h) {
            this.socket = new UserSocketClient(h.clientConfig());
            this.api = new UserServiceClient(socket);
            this.socket.setPushListener(new UserPushListener() {
                @Override
                public void onDmNew(DirectMessageDTO message) {
                    dms.add(message);
                }

                @Override
                public void onGroupMessageNew(GroupMessageDTO message) {
                    groupMsgs.add(message);
                }

                @Override
                public void onFriendRequest(FriendRequestDTO request) {
                    friendRequests.add(request);
                }

                @Override
                public void onFriendStatus(FriendStatusPushDTO status) {
                    friendStatuses.add(status);
                }

                @Override
                public void onGroupUpdated(GroupUpdatedPushDTO update) {
                    groupUpdates.add(update);
                }

                @Override
                public void onAccountLocked(AccountLockedPushDTO locked) {
                    accountLocks.add(locked);
                }

                @Override
                public void onConnectionStateChanged(ConnectionState state, String detail) {
                    states.add(state);
                }
            });
        }

        public UserSocketClient socket() {
            return socket;
        }

        public UserServiceClient api() {
            return api;
        }

        public void clearEvents() {
            dms.clear();
            groupMsgs.clear();
            friendRequests.clear();
            friendStatuses.clear();
            groupUpdates.clear();
            accountLocks.clear();
            states.clear();
        }

        public DirectMessageDTO awaitDm(Predicate<DirectMessageDTO> match, Duration timeout) throws InterruptedException {
            return awaitMatch(dms, match, timeout, "PUSH_DM_NEW");
        }

        public GroupMessageDTO awaitGroupMsg(Predicate<GroupMessageDTO> match, Duration timeout) throws InterruptedException {
            return awaitMatch(groupMsgs, match, timeout, "PUSH_GROUP_MSG_NEW");
        }

        public FriendRequestDTO awaitFriendRequest(Predicate<FriendRequestDTO> match, Duration timeout)
                throws InterruptedException {
            return awaitMatch(friendRequests, match, timeout, "PUSH_FRIEND_REQUEST");
        }

        public FriendStatusPushDTO awaitFriendStatus(Predicate<FriendStatusPushDTO> match, Duration timeout)
                throws InterruptedException {
            return awaitMatch(friendStatuses, match, timeout, "PUSH_FRIEND_STATUS");
        }

        public GroupUpdatedPushDTO awaitGroupUpdate(Predicate<GroupUpdatedPushDTO> match, Duration timeout)
                throws InterruptedException {
            return awaitMatch(groupUpdates, match, timeout, "PUSH_GROUP_UPDATED");
        }

        public AccountLockedPushDTO awaitAccountLocked(Duration timeout) throws InterruptedException {
            return awaitMatch(accountLocks, x -> true, timeout, "PUSH_ACCOUNT_LOCKED");
        }

        public void awaitState(UserPushListener.ConnectionState expected, Duration timeout) throws InterruptedException {
            CleanRoomE2EHarness.awaitUntil(
                    () -> socket.connectionState() == expected || states.contains(expected),
                    timeout,
                    "ConnectionState=" + expected);
        }

        private static <T> T awaitMatch(List<T> items, Predicate<T> match, Duration timeout, String label)
                throws InterruptedException {
            long deadline = System.nanoTime() + timeout.toNanos();
            while (System.nanoTime() < deadline) {
                for (T item : items) {
                    if (match.test(item)) {
                        return item;
                    }
                }
                Thread.sleep(25);
            }
            throw new AssertionError("Timeout (" + timeout.toMillis() + "ms) chờ sự kiện " + label);
        }

        @Override
        public void close() {
            socket.close();
        }
    }

    public static final class AdminSession implements AutoCloseable {
        private final AdminSocketClient socket;
        private final AdminServiceClient api;

        AdminSession(CleanRoomE2EHarness h) {
            this.socket = new AdminSocketClient(h.clientConfig());
            this.api = new AdminServiceClient(socket);
        }

        public AdminSocketClient socket() {
            return socket;
        }

        public AdminServiceClient api() {
            return api;
        }

        public UserDTO loginDefault() throws Exception {
            return api.login("hai.admin", "Admin@123").get(8, TimeUnit.SECONDS);
        }

        @Override
        public void close() {
            socket.close();
        }
    }
}
