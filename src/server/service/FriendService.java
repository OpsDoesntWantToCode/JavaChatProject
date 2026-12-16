package server.service;

import com.google.gson.Gson;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import server.dao.AdvisoryLockUtil;
import server.dao.DbConnectionFactory;
import server.dao.FriendDAO;
import server.dao.FriendDAO.FriendRequestRow;
import server.dao.UserDAO;
import server.dao.UserRow;
import server.network.SessionManager;
import shared.SocketAction;
import shared.SocketResponse;
import shared.dto.FriendRequestDTO;
import shared.dto.FriendStatusPushDTO;
import shared.dto.UserDTO;

/**
 * Nghiệp vụ Bạn bè, Lời mời kết bạn, Chặn người dùng và Broadcast trạng thái Online/Offline.
 */
public final class FriendService {
    public record RespondResult(FriendRequestDTO request, boolean friendshipCreated) {
    }

    private final DbConnectionFactory db;
    private final FriendDAO friendDao;
    private final UserDAO userDao;
    private final SessionManager sessionManager;
    private final Gson gson;
    private final UserInputValidator validator;

    public FriendService(
            DbConnectionFactory db,
            FriendDAO friendDao,
            UserDAO userDao,
            SessionManager sessionManager,
            Gson gson,
            Clock clock
    ) {
        this.db = Objects.requireNonNull(db, "db");
        this.friendDao = Objects.requireNonNull(friendDao, "friendDao");
        this.userDao = Objects.requireNonNull(userDao, "userDao");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
        this.gson = Objects.requireNonNull(gson, "gson");
        this.validator = new UserInputValidator(Objects.requireNonNull(clock, "clock"));
    }

    public List<UserDTO> listFriends(long userId, String keyword) {
        validator.requirePositiveId(userId, "Người dùng");
        String pattern = UserInputValidator.likePattern(keyword);
        try (Connection conn = db.getConnection()) {
            return friendDao.listFriends(conn, userId, pattern).stream()
                    .map(this::toUserDto)
                    .sorted(Comparator.comparing(UserDTO::online).reversed()
                            .thenComparing(UserDTO::fullName, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tải danh sách bạn bè.", ex);
        }
    }

    public List<UserDTO> listOnlineFriends(long userId, String keyword) {
        return listFriends(userId, keyword).stream()
                .filter(UserDTO::online)
                .toList();
    }

    public List<FriendRequestDTO> listPendingRequests(long userId, String keyword) {
        validator.requirePositiveId(userId, "Người dùng");
        String pattern = UserInputValidator.likePattern(keyword);
        try (Connection conn = db.getConnection()) {
            return friendDao.listPendingRequests(conn, userId, pattern).stream()
                    .map(FriendService::toRequestDto)
                    .toList();
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tải danh sách lời mời kết bạn.", ex);
        }
    }

    public List<UserDTO> searchUsers(long userId, String keyword) {
        validator.requirePositiveId(userId, "Người dùng");
        String k = validator.requireKeyword(keyword);
        String pattern = UserInputValidator.likePattern(k);
        try (Connection conn = db.getConnection()) {
            return friendDao.searchUsersExcludingBlockers(conn, userId, pattern, 50).stream()
                    .map(this::toUserDto)
                    .toList();
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tìm kiếm người dùng.", ex);
        }
    }

    public FriendRequestDTO sendRequest(long senderId, long targetUserId) {
        validator.requirePositiveId(senderId, "Người gửi");
        validator.requirePositiveId(targetUserId, "Người nhận");
        if (senderId == targetUserId) {
            throw new ServiceException("Không thể gửi lời mời kết bạn cho chính mình.");
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                AdvisoryLockUtil.lockFriendPair(conn, senderId, targetUserId);
                UserRow target = userDao.findById(conn, targetUserId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy người dùng."));
                if (!"ACTIVE".equals(target.status())) {
                    throw new ServiceException("Người dùng này hiện không hoạt động.");
                }
                if (friendDao.isBlockedEitherWay(conn, senderId, targetUserId)) {
                    throw new ServiceException("Không thể gửi lời mời kết bạn do có trạng thái chặn giữa hai tài khoản.");
                }
                if (friendDao.areFriends(conn, senderId, targetUserId)) {
                    throw new ServiceException("Hai người đã là bạn bè.");
                }
                if (friendDao.hasPendingRequestEitherWay(conn, senderId, targetUserId)) {
                    throw new ServiceException("Đã có lời mời kết bạn đang chờ xử lý giữa hai người.");
                }

                FriendRequestRow created = friendDao.insertFriendRequest(conn, senderId, targetUserId);
                conn.commit();

                FriendRequestDTO dto = toRequestDto(created);
                pushToUser(targetUserId, SocketAction.PUSH_FRIEND_REQUEST,
                        gson.toJsonTree(java.util.Map.of("request", dto)));
                return dto;
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể gửi lời mời kết bạn.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public RespondResult respondRequest(long userId, long requestId, boolean accept) {
        validator.requirePositiveId(userId, "Người dùng");
        validator.requirePositiveId(requestId, "Lời mời kết bạn");

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                FriendRequestRow req = friendDao.findRequestById(conn, requestId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy lời mời kết bạn."));
                if (req.receiverId() != userId) {
                    throw new ServiceException("Bạn không có quyền xử lý lời mời kết bạn này.");
                }
                if (!"PENDING".equals(req.status())) {
                    throw new ServiceException("Lời mời kết bạn này đã được xử lý trước đó.");
                }

                AdvisoryLockUtil.lockFriendPair(conn, req.senderId(), req.receiverId());
                if (accept) {
                    UserRow sender = userDao.findById(conn, req.senderId())
                            .orElseThrow(() -> new ServiceException("Tài khoản người gửi lời mời không còn tồn tại."));
                    if (!"ACTIVE".equals(sender.status())) {
                        throw new ServiceException("Tài khoản người gửi lời mời hiện không hoạt động.");
                    }
                    if (friendDao.isBlockedEitherWay(conn, req.senderId(), req.receiverId())) {
                        throw new ServiceException("Không thể kết bạn do có trạng thái chặn giữa hai tài khoản.");
                    }
                }

                String newStatus = accept ? "ACCEPTED" : "REJECTED";
                if (!friendDao.updateRequestStatus(conn, requestId, newStatus)) {
                    throw new ServiceException("Lời mời kết bạn không còn ở trạng thái chờ.");
                }
                if (accept) {
                    friendDao.insertFriendship(conn, req.senderId(), req.receiverId());
                }
                conn.commit();

                FriendRequestDTO updated = new FriendRequestDTO(
                        req.requestId(),
                        req.senderId(),
                        req.senderUsername(),
                        req.senderFullName(),
                        newStatus,
                        UserInputValidator.formatInstant(req.createdAt())
                );
                return new RespondResult(updated, accept);
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể xử lý lời mời kết bạn.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public boolean unfriend(long userId, long targetUserId) {
        validator.requirePositiveId(userId, "Người dùng");
        validator.requirePositiveId(targetUserId, "Bạn bè");
        if (userId == targetUserId) {
            throw new ServiceException("Thao tác không hợp lệ.");
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                AdvisoryLockUtil.lockFriendPair(conn, userId, targetUserId);
                boolean removed = friendDao.deleteFriendship(conn, userId, targetUserId);
                conn.commit();
                return removed;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể hủy kết bạn lúc này.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public void blockUser(long blockerId, long blockedId) {
        validator.requirePositiveId(blockerId, "Người chặn");
        validator.requirePositiveId(blockedId, "Người bị chặn");
        if (blockerId == blockedId) {
            throw new ServiceException("Không thể tự chặn chính mình.");
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                AdvisoryLockUtil.lockFriendPair(conn, blockerId, blockedId);
                userDao.findById(conn, blockedId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy người dùng cần chặn."));
                friendDao.insertBlock(conn, blockerId, blockedId);
                friendDao.deleteFriendship(conn, blockerId, blockedId);
                friendDao.rejectPendingRequestsBetween(conn, blockerId, blockedId);
                conn.commit();
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể chặn người dùng lúc này.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    /** Phát thông báo trạng thái Online/Offline tới các bạn bè đang trực tuyến. */
    public void broadcastPresence(long userId, boolean online) {
        try (Connection conn = db.getConnection()) {
            if (!online) {
                userDao.updateLastSeenAt(conn, userId);
            }
            UserRow user = userDao.findById(conn, userId).orElse(null);
            if (user == null) {
                return;
            }
            List<Long> friendIds = friendDao.listFriendIds(conn, userId);
            if (friendIds.isEmpty()) {
                return;
            }
            FriendStatusPushDTO push = new FriendStatusPushDTO(
                    userId,
                    user.username(),
                    online,
                    UserInputValidator.formatInstant(user.lastSeenAt())
            );
            SocketResponse resp = SocketResponse.success(SocketAction.PUSH_FRIEND_STATUS, gson.toJsonTree(push));
            for (Long friendId : friendIds) {
                if (sessionManager.isOnline(friendId)) {
                    sessionManager.sendToUser(friendId, resp);
                }
            }
        } catch (SQLException ex) {
            java.util.logging.Logger.getLogger(FriendService.class.getName())
                    .log(java.util.logging.Level.WARNING, "Không thể phát trạng thái online/offline cho userId=" + userId, ex);
        }
    }

    private void pushToUser(long targetUserId, SocketAction action, com.google.gson.JsonElement payload) {
        if (sessionManager.isOnline(targetUserId)) {
            sessionManager.sendToUser(targetUserId, SocketResponse.success(action, payload));
        }
    }

    private UserDTO toUserDto(UserRow row) {
        return new UserDTO(
                row.id(),
                row.username(),
                row.fullName(),
                row.address(),
                row.dob() == null ? null : row.dob().toString(),
                row.gender(),
                row.email(),
                row.status(),
                row.role(),
                sessionManager.isOnline(row.id()),
                UserInputValidator.formatInstant(row.lastSeenAt()),
                UserInputValidator.formatInstant(row.createdAt())
        );
    }

    private static FriendRequestDTO toRequestDto(FriendRequestRow row) {
        return new FriendRequestDTO(
                row.requestId(),
                row.senderId(),
                row.senderUsername(),
                row.senderFullName(),
                row.status(),
                UserInputValidator.formatInstant(row.createdAt())
        );
    }

    private static void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ex) {
            java.util.logging.Logger.getLogger(FriendService.class.getName())
                    .log(java.util.logging.Level.WARNING, "Rollback thất bại", ex);
        }
    }
}
