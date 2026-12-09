package server.service;

import com.google.gson.Gson;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import server.dao.AdvisoryLockUtil;
import server.dao.DbConnectionFactory;
import server.dao.DirectChatDAO;
import server.dao.DirectChatDAO.ConversationSummaryRow;
import server.dao.DirectChatDAO.DirectMessageRow;
import server.dao.FriendDAO;
import server.dao.SpamReportDAO;
import server.dao.UserDAO;
import server.dao.UserRow;
import server.network.SessionManager;
import shared.SocketAction;
import shared.SocketResponse;
import shared.dto.DirectConversationSummaryDTO;
import shared.dto.DirectMessageDTO;
import shared.dto.DmHistoryRequestDTO;
import shared.dto.DmSearchLocalRequestDTO;
import shared.dto.GlobalSearchHitDTO;
import shared.dto.GlobalSearchRequestDTO;
import shared.dto.HideMessagesRequestDTO;
import shared.dto.SendDirectMessageRequestDTO;
import shared.dto.SpamReportDTO;
import shared.dto.SpamReportRequestDTO;
import shared.dto.UserDTO;

/**
 * Nghiệp vụ Chat 1-1 realtime/offline, watermark xóa lịch sử 1 phía, ẩn lẻ tin nhắn,
 * tìm kiếm cục bộ/toàn cục và báo cáo spam.
 */
public final class DirectChatService {
    private static final String SQLSTATE_UNIQUE = "23505";

    private final DbConnectionFactory db;
    private final DirectChatDAO dmDao;
    private final FriendDAO friendDao;
    private final UserDAO userDao;
    private final SpamReportDAO spamDao;
    private final SessionManager sessionManager;
    private final Gson gson;
    private final UserInputValidator validator;

    public DirectChatService(
            DbConnectionFactory db,
            DirectChatDAO dmDao,
            FriendDAO friendDao,
            UserDAO userDao,
            SpamReportDAO spamDao,
            SessionManager sessionManager,
            Gson gson,
            Clock clock
    ) {
        this.db = Objects.requireNonNull(db, "db");
        this.dmDao = Objects.requireNonNull(dmDao, "dmDao");
        this.friendDao = Objects.requireNonNull(friendDao, "friendDao");
        this.userDao = Objects.requireNonNull(userDao, "userDao");
        this.spamDao = Objects.requireNonNull(spamDao, "spamDao");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
        this.gson = Objects.requireNonNull(gson, "gson");
        this.validator = new UserInputValidator(Objects.requireNonNull(clock, "clock"));
    }

    public List<DirectConversationSummaryDTO> listConversations(long myId) {
        validator.requirePositiveId(myId, "Người dùng");
        try (Connection conn = db.getConnection()) {
            return dmDao.listConversations(conn, myId).stream()
                    .map(this::toSummaryDto)
                    .toList();
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tải danh sách hội thoại.", ex);
        }
    }

    public DirectMessageDTO sendMessage(long senderId, SendDirectMessageRequestDTO dto) {
        validator.requirePositiveId(senderId, "Người gửi");
        if (dto == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long receiverId = validator.requirePositiveId(dto.receiverId(), "Người nhận");
        if (senderId == receiverId) {
            throw new ServiceException("Không thể gửi tin nhắn cho chính mình.");
        }
        String content = validator.validateMessageContent(dto.content());

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // Lấy lock cặp DM TRƯỚC khi INSERT để đảm bảo bất biến watermark
                AdvisoryLockUtil.lockDmPair(conn, senderId, receiverId);
                UserRow receiver = userDao.findById(conn, receiverId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy người nhận."));
                if (!"ACTIVE".equals(receiver.status())) {
                    throw new ServiceException("Người nhận hiện không hoạt động.");
                }
                if (friendDao.isBlockedEitherWay(conn, senderId, receiverId)) {
                    throw new ServiceException("Không thể gửi tin nhắn do có trạng thái chặn giữa hai tài khoản.");
                }

                DirectMessageRow inserted = dmDao.insertMessage(conn, senderId, receiverId, content);
                conn.commit();

                DirectMessageDTO msgDto = toMessageDto(inserted);
                if (sessionManager.isOnline(receiverId)) {
                    sessionManager.sendToUser(receiverId, SocketResponse.success(
                            SocketAction.PUSH_DM_NEW, gson.toJsonTree(Map.of("message", msgDto))));
                }
                return msgDto;
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể gửi tin nhắn.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public List<DirectMessageDTO> getHistory(long myId, DmHistoryRequestDTO dto) {
        validator.requirePositiveId(myId, "Người dùng");
        if (dto == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long partnerId = validator.requirePositiveId(dto.partnerId(), "Đối tác");
        int limit = validator.validateLimit(dto.limit(), 100, 500);
        try (Connection conn = db.getConnection()) {
            return dmDao.listHistory(conn, myId, partnerId, dto.beforeMessageId(), limit).stream()
                    .map(DirectChatService::toMessageDto)
                    .toList();
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tải lịch sử tin nhắn.", ex);
        }
    }

    public int markRead(long myId, long partnerId) {
        validator.requirePositiveId(myId, "Người dùng");
        validator.requirePositiveId(partnerId, "Đối tác");
        try (Connection conn = db.getConnection()) {
            return dmDao.markRead(conn, myId, partnerId);
        } catch (SQLException ex) {
            throw new ServiceException("Không thể cập nhật trạng thái đã đọc.", ex);
        }
    }

    public long clearAll(long myId, long partnerId) {
        validator.requirePositiveId(myId, "Người dùng");
        validator.requirePositiveId(partnerId, "Đối tác");
        if (myId == partnerId) {
            throw new ServiceException("Thao tác không hợp lệ.");
        }
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                AdvisoryLockUtil.lockDmPair(conn, myId, partnerId);
                long cutoff = dmDao.findMaxMessageId(conn, myId, partnerId);
                dmDao.upsertConversationClear(conn, myId, partnerId, cutoff);
                conn.commit();
                return cutoff;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể xóa lịch sử trò chuyện.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public int hideMessages(long myId, HideMessagesRequestDTO dto) {
        validator.requirePositiveId(myId, "Người dùng");
        if (dto == null || dto.messageIds() == null || dto.messageIds().isEmpty()) {
            throw new ServiceException("Vui lòng chọn ít nhất một tin nhắn để xóa.");
        }
        if (dto.messageIds().size() > 200) {
            throw new ServiceException("Chỉ có thể xóa tối đa 200 tin nhắn mỗi lần.");
        }
        long partnerId = validator.requirePositiveId(dto.partnerId(), "Đối tác");
        List<Long> ids = dto.messageIds().stream().distinct().toList();
        for (Long id : ids) {
            if (id == null || id <= 0) {
                throw new ServiceException("Mã tin nhắn không hợp lệ.");
            }
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int ownedCount = dmDao.countMessagesBelongingToPair(conn, myId, partnerId, ids);
                if (ownedCount != ids.size()) {
                    throw new ServiceException("Không thể xóa tin nhắn không thuộc cuộc trò chuyện của bạn.");
                }
                int hidden = dmDao.insertHiddenMessages(conn, myId, ids);
                conn.commit();
                return hidden;
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể xóa tin nhắn đã chọn.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public List<DirectMessageDTO> searchLocal(long myId, DmSearchLocalRequestDTO dto) {
        validator.requirePositiveId(myId, "Người dùng");
        if (dto == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long partnerId = validator.requirePositiveId(dto.partnerId(), "Đối tác");
        String keyword = validator.requireKeyword(dto.keyword());
        int limit = validator.validateLimit(dto.limit(), 100, 500);
        try (Connection conn = db.getConnection()) {
            return dmDao.searchLocal(conn, myId, partnerId, UserInputValidator.likePattern(keyword), limit).stream()
                    .map(DirectChatService::toMessageDto)
                    .toList();
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tìm kiếm tin nhắn trong hội thoại.", ex);
        }
    }

    public List<GlobalSearchHitDTO> searchGlobal(long myId, GlobalSearchRequestDTO dto) {
        validator.requirePositiveId(myId, "Người dùng");
        if (dto == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        String keyword = validator.requireKeyword(dto.keyword());
        int limit = validator.validateLimit(dto.limit(), 50, 200);
        try (Connection conn = db.getConnection()) {
            return dmDao.searchGlobal(conn, myId, UserInputValidator.likePattern(keyword), limit);
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tìm kiếm tin nhắn toàn cục.", ex);
        }
    }

    public SpamReportDTO submitSpamReport(long reporterId, SpamReportRequestDTO dto) {
        validator.requirePositiveId(reporterId, "Người báo cáo");
        if (dto == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long reportedId = validator.requirePositiveId(dto.reportedUserId(), "Người bị báo cáo");
        if (reporterId == reportedId) {
            throw new ServiceException("Không thể tự báo cáo chính mình.");
        }
        String reason = validator.validateSpamReason(dto.reason());

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                userDao.findById(conn, reportedId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy người dùng bị báo cáo."));
                if (!dmDao.existsIncomingDmFrom(conn, reporterId, reportedId)) {
                    throw new ServiceException("Bạn chỉ có thể báo cáo spam người đã từng nhắn tin cho bạn.");
                }
                SpamReportDTO created = spamDao.insertReport(conn, reporterId, reportedId, reason);
                conn.commit();
                return created;
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                if (SQLSTATE_UNIQUE.equals(ex.getSQLState())) {
                    throw new ServiceException("Bạn đã từng báo cáo spam tài khoản này trước đó.");
                }
                throw new ServiceException("Không thể gửi báo cáo spam.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    private DirectConversationSummaryDTO toSummaryDto(ConversationSummaryRow row) {
        UserRow p = row.partner();
        UserDTO partnerDto = new UserDTO(
                p.id(), p.username(), p.fullName(), p.address(),
                p.dob() == null ? null : p.dob().toString(),
                p.gender(), p.email(), p.status(), p.role(),
                sessionManager.isOnline(p.id()),
                UserInputValidator.formatInstant(p.lastSeenAt()),
                UserInputValidator.formatInstant(p.createdAt())
        );
        return new DirectConversationSummaryDTO(partnerDto, toMessageDto(row.lastMessage()), row.unreadCount());
    }

    private static DirectMessageDTO toMessageDto(DirectMessageRow row) {
        return new DirectMessageDTO(
                row.id(),
                row.senderId(),
                row.senderUsername(),
                row.senderFullName(),
                row.receiverId(),
                row.content(),
                row.read(),
                UserInputValidator.formatInstant(row.createdAt())
        );
    }

    private static void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
        }
    }
}
