package server.service;

import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.crypto.SecretKey;
import server.dao.DbConnectionFactory;
import server.dao.FriendDAO;
import server.dao.GroupDAO;
import server.dao.GroupDAO.GroupMemberRow;
import server.dao.GroupDAO.GroupMessageRow;
import server.dao.GroupDAO.GroupRow;
import server.dao.UserDAO;
import server.dao.UserRow;
import server.network.SessionManager;
import server.service.GroupCryptoService.EncryptedPayload;
import shared.SocketAction;
import shared.SocketResponse;
import shared.dto.GroupCreateRequestDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.GroupMessageDTO;
import shared.dto.GroupRefDTO;
import shared.dto.GroupSendMessageRequestDTO;
import shared.dto.GroupUpdatedPushDTO;

/**
 * Nghiệp vụ Nhóm chat (tạo nhóm, đổi tên, thêm/xóa thành viên, gán Admin, rời nhóm,
 * gửi/đọc tin nhắn nhóm có mã hóa AES-GCM phía Server).
 */
public final class GroupService {
    public record GroupDetailResult(GroupDTO group, List<GroupMemberDTO> members) {
    }

    public record LeaveResult(long groupId, boolean left, Long promotedAdminUserId) {
    }

    private final DbConnectionFactory db;
    private final GroupDAO groupDao;
    private final UserDAO userDao;
    private final FriendDAO friendDao;
    private final GroupCryptoService crypto;
    private final SessionManager sessionManager;
    private final Gson gson;
    private final UserInputValidator validator;

    public GroupService(
            DbConnectionFactory db,
            GroupDAO groupDao,
            UserDAO userDao,
            FriendDAO friendDao,
            GroupCryptoService crypto,
            SessionManager sessionManager,
            Gson gson,
            Clock clock
    ) {
        this.db = Objects.requireNonNull(db, "db");
        this.groupDao = Objects.requireNonNull(groupDao, "groupDao");
        this.userDao = Objects.requireNonNull(userDao, "userDao");
        this.friendDao = Objects.requireNonNull(friendDao, "friendDao");
        this.crypto = Objects.requireNonNull(crypto, "crypto");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
        this.gson = Objects.requireNonNull(gson, "gson");
        this.validator = new UserInputValidator(Objects.requireNonNull(clock, "clock"));
    }

    public List<GroupDTO> listGroups(long userId) {
        validator.requirePositiveId(userId, "Người dùng");
        try (Connection conn = db.getConnection()) {
            return groupDao.listGroupsForUser(conn, userId).stream()
                    .map(GroupService::toGroupDto)
                    .toList();
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tải danh sách nhóm chat.", ex);
        }
    }

    public GroupDetailResult createGroup(long creatorId, GroupCreateRequestDTO dto) {
        validator.requirePositiveId(creatorId, "Người tạo nhóm");
        if (dto == null || dto.memberUsernames() == null || dto.memberUsernames().isEmpty()) {
            throw new ServiceException("Vui lòng chọn ít nhất 1 thành viên để tạo nhóm.");
        }
        if (dto.memberUsernames().size() > 100) {
            throw new ServiceException("Chỉ có thể thêm tối đa 100 thành viên khi tạo nhóm.");
        }
        String groupName = validator.validateGroupName(dto.groupName());

        Set<String> normalizedUsernames = new LinkedHashSet<>();
        for (String raw : dto.memberUsernames()) {
            normalizedUsernames.add(validator.normalizeUsername(raw));
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                UserRow creator = userDao.findById(conn, creatorId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy tài khoản."));
                List<UserRow> targets = new ArrayList<>();
                for (String uname : normalizedUsernames) {
                    if (uname.equals(creator.username())) {
                        continue;
                    }
                    UserRow target = userDao.findByUsername(conn, uname)
                            .orElseThrow(() -> new ServiceException("Không tìm thấy người dùng @" + uname + "."));
                    if (!"ACTIVE".equals(target.status())) {
                        throw new ServiceException("Người dùng @" + uname + " hiện không hoạt động.");
                    }
                    if (friendDao.isBlockedEitherWay(conn, creatorId, target.id())) {
                        throw new ServiceException("Không thể thêm @" + uname + " do có trạng thái chặn.");
                    }
                    targets.add(target);
                }
                if (targets.isEmpty()) {
                    throw new ServiceException("Nhóm mới cần ít nhất 1 thành viên khác ngoài bạn.");
                }

                String wrappedKey = dto.encrypted() ? crypto.generateWrappedDek() : null;
                long groupId = groupDao.insertGroup(conn, groupName, creatorId, dto.encrypted(), wrappedKey);
                groupDao.insertMember(conn, groupId, creatorId, true);
                for (UserRow target : targets) {
                    groupDao.insertMember(conn, groupId, target.id(), false);
                }

                GroupRow groupRow = groupDao.findGroupSummary(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không thể khởi tạo nhóm."));
                List<GroupMemberRow> memberRows = groupDao.listMembers(conn, groupId);
                conn.commit();

                GroupDTO groupDto = toGroupDto(groupRow);
                List<GroupMemberDTO> members = memberRows.stream().map(this::toMemberDto).toList();
                List<Long> notifyIds = targets.stream().map(UserRow::id).toList();
                pushGroupUpdated(notifyIds, "CREATED", groupDto, null, "Bạn đã được thêm vào nhóm " + groupName);
                return new GroupDetailResult(groupDto, members);
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể tạo nhóm chat.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public GroupDTO renameGroup(long userId, long groupId, String newNameRaw) {
        validator.requirePositiveId(userId, "Người dùng");
        validator.requirePositiveId(groupId, "Nhóm chat");
        String newName = validator.validateGroupName(newNameRaw);

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                groupDao.findGroupForUpdate(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                if (!groupDao.isMember(conn, groupId, userId)) {
                    throw new ServiceException("Bạn không phải thành viên của nhóm này.");
                }
                groupDao.updateGroupName(conn, groupId, newName);
                GroupRow updated = groupDao.findGroupSummary(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                List<Long> memberIds = groupDao.listMemberUserIds(conn, groupId);
                conn.commit();

                GroupDTO dto = toGroupDto(updated);
                pushGroupUpdated(memberIds, "RENAMED", dto, null, "Tên nhóm đã đổi thành " + newName);
                return dto;
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể đổi tên nhóm.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public GroupDetailResult getGroupDetail(long userId, long groupId) {
        validator.requirePositiveId(userId, "Người dùng");
        validator.requirePositiveId(groupId, "Nhóm chat");
        try (Connection conn = db.getConnection()) {
            GroupRow group = groupDao.findGroupSummary(conn, groupId)
                    .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
            if (!groupDao.isMember(conn, groupId, userId)) {
                throw new ServiceException("Bạn không phải thành viên của nhóm này.");
            }
            List<GroupMemberDTO> members = groupDao.listMembers(conn, groupId).stream()
                    .map(this::toMemberDto)
                    .toList();
            return new GroupDetailResult(toGroupDto(group), members);
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tải thông tin nhóm.", ex);
        }
    }

    public GroupMemberDTO addMember(long actorId, long groupId, String usernameRaw) {
        validator.requirePositiveId(actorId, "Người dùng");
        validator.requirePositiveId(groupId, "Nhóm chat");
        String username = validator.normalizeUsername(usernameRaw);

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                groupDao.findGroupForUpdate(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                if (!groupDao.isMember(conn, groupId, actorId)) {
                    throw new ServiceException("Bạn không phải thành viên của nhóm này.");
                }
                UserRow target = userDao.findByUsername(conn, username)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy người dùng @" + username + "."));
                if (!"ACTIVE".equals(target.status())) {
                    throw new ServiceException("Người dùng này hiện không hoạt động.");
                }
                if (friendDao.isBlockedEitherWay(conn, actorId, target.id())) {
                    throw new ServiceException("Không thể thêm thành viên do có trạng thái chặn.");
                }
                if (groupDao.isMember(conn, groupId, target.id())) {
                    throw new ServiceException("Người dùng đã ở trong nhóm này.");
                }

                groupDao.insertMember(conn, groupId, target.id(), false);
                GroupRow updatedGroup = groupDao.findGroupSummary(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                GroupMemberRow added = groupDao.listMembers(conn, groupId).stream()
                        .filter(m -> m.userId() == target.id())
                        .findFirst()
                        .orElseThrow();
                List<Long> memberIds = groupDao.listMemberUserIds(conn, groupId);
                conn.commit();

                pushGroupUpdated(memberIds, "MEMBER_ADDED", toGroupDto(updatedGroup), target.id(),
                        "@" + target.username() + " đã được thêm vào nhóm.");
                return toMemberDto(added);
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể thêm thành viên vào nhóm.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public GroupMemberDTO assignAdmin(long actorId, long groupId, long targetUserId) {
        validator.requirePositiveId(actorId, "Người dùng");
        validator.requirePositiveId(groupId, "Nhóm chat");
        validator.requirePositiveId(targetUserId, "Thành viên");

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                groupDao.findGroupForUpdate(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                if (!groupDao.isGroupAdmin(conn, groupId, actorId)) {
                    throw new ServiceException("Chỉ Admin nhóm mới có quyền gán quyền quản trị.");
                }
                if (!groupDao.isMember(conn, groupId, targetUserId)) {
                    throw new ServiceException("Người dùng không phải thành viên của nhóm.");
                }
                UserRow targetUser = userDao.findById(conn, targetUserId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy người dùng."));
                if (!"ACTIVE".equals(targetUser.status())) {
                    throw new ServiceException("Chỉ có thể gán quyền Admin nhóm cho tài khoản đang hoạt động.");
                }

                groupDao.updateMemberAdmin(conn, groupId, targetUserId, true);
                GroupRow updatedGroup = groupDao.findGroupSummary(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                GroupMemberRow member = groupDao.listMembers(conn, groupId).stream()
                        .filter(m -> m.userId() == targetUserId)
                        .findFirst()
                        .orElseThrow();
                List<Long> memberIds = groupDao.listMemberUserIds(conn, groupId);
                conn.commit();

                pushGroupUpdated(memberIds, "ADMIN_ASSIGNED", toGroupDto(updatedGroup), targetUserId,
                        "@" + member.username() + " đã trở thành Admin nhóm.");
                return toMemberDto(member);
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể gán quyền Admin nhóm.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public void removeMember(long actorId, long groupId, long targetUserId) {
        validator.requirePositiveId(actorId, "Người dùng");
        validator.requirePositiveId(groupId, "Nhóm chat");
        validator.requirePositiveId(targetUserId, "Thành viên");
        if (actorId == targetUserId) {
            throw new ServiceException("Vui lòng dùng chức năng Rời nhóm để tự rời khỏi nhóm.");
        }

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                groupDao.findGroupForUpdate(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                if (!groupDao.isGroupAdmin(conn, groupId, actorId)) {
                    throw new ServiceException("Chỉ Admin nhóm mới có quyền xóa thành viên.");
                }
                if (!groupDao.deleteMember(conn, groupId, targetUserId)) {
                    throw new ServiceException("Người dùng không phải thành viên của nhóm.");
                }
                GroupRow updatedGroup = groupDao.findGroupSummary(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                List<Long> notifyIds = new ArrayList<>(groupDao.listMemberUserIds(conn, groupId));
                notifyIds.add(targetUserId);
                conn.commit();

                pushGroupUpdated(notifyIds, "MEMBER_REMOVED", toGroupDto(updatedGroup), targetUserId,
                        "Một thành viên đã bị xóa khỏi nhóm.");
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể xóa thành viên khỏi nhóm.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public LeaveResult leaveGroup(long userId, long groupId) {
        validator.requirePositiveId(userId, "Người dùng");
        validator.requirePositiveId(groupId, "Nhóm chat");

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                groupDao.findGroupForUpdate(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                if (!groupDao.deleteMember(conn, groupId, userId)) {
                    throw new ServiceException("Bạn không phải thành viên của nhóm này.");
                }
                Long promotedId = null;
                if (groupDao.countAdmins(conn, groupId) == 0) {
                    promotedId = groupDao.findEarliestMemberId(conn, groupId).orElse(null);
                    if (promotedId != null) {
                        groupDao.updateMemberAdmin(conn, groupId, promotedId, true);
                    }
                }
                GroupRow updatedGroup = groupDao.findGroupSummary(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                List<Long> remainingIds = groupDao.listMemberUserIds(conn, groupId);
                conn.commit();

                if (!remainingIds.isEmpty()) {
                    pushGroupUpdated(remainingIds, "MEMBER_LEFT", toGroupDto(updatedGroup), userId,
                            "Một thành viên đã rời khỏi nhóm.");
                }
                return new LeaveResult(groupId, true, promotedId);
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể rời khỏi nhóm.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public GroupMessageDTO sendMessage(long senderId, GroupSendMessageRequestDTO dto) {
        validator.requirePositiveId(senderId, "Người gửi");
        if (dto == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long groupId = validator.requirePositiveId(dto.groupId(), "Nhóm chat");
        String plaintext = validator.validateMessageContent(dto.content());

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                GroupRow group = groupDao.findGroupSummary(conn, groupId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
                if (!groupDao.isMember(conn, groupId, senderId)) {
                    throw new ServiceException("Bạn không phải thành viên của nhóm này.");
                }

                String dbContent = plaintext;
                String iv = null;
                if (group.encrypted()) {
                    SecretKey dek = crypto.unwrapDek(group.wrappedEncryptionKey());
                    EncryptedPayload enc = crypto.encrypt(dek, groupId, plaintext);
                    if (enc.ciphertextBase64().getBytes(StandardCharsets.UTF_8).length > 65536) {
                        throw new ServiceException("Tin nhắn sau mã hóa vượt quá giới hạn 64 KB.");
                    }
                    dbContent = enc.ciphertextBase64();
                    iv = enc.ivBase64();
                }

                GroupMessageRow inserted = groupDao.insertGroupMessage(conn, groupId, senderId, dbContent, iv);
                List<Long> memberIds = groupDao.listMemberUserIds(conn, groupId);
                conn.commit();

                GroupMessageDTO msgDto = new GroupMessageDTO(
                        inserted.id(),
                        inserted.groupId(),
                        inserted.senderId(),
                        inserted.senderUsername(),
                        inserted.senderFullName(),
                        plaintext,
                        group.encrypted(),
                        UserInputValidator.formatInstant(inserted.createdAt())
                );

                SocketResponse push = SocketResponse.success(
                        SocketAction.PUSH_GROUP_MSG_NEW, gson.toJsonTree(Map.of("message", msgDto)));
                for (Long memberId : memberIds) {
                    if (memberId != senderId && sessionManager.isOnline(memberId)) {
                        sessionManager.sendToUser(memberId, push);
                    }
                }
                return msgDto;
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể gửi tin nhắn nhóm.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public List<GroupMessageDTO> getHistory(long userId, GroupRefDTO dto) {
        validator.requirePositiveId(userId, "Người dùng");
        if (dto == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long groupId = validator.requirePositiveId(dto.groupId(), "Nhóm chat");
        int limit = validator.validateLimit(dto.limit(), 100, 500);

        try (Connection conn = db.getConnection()) {
            GroupRow group = groupDao.findGroupSummary(conn, groupId)
                    .orElseThrow(() -> new ServiceException("Không tìm thấy nhóm chat."));
            if (!groupDao.isMember(conn, groupId, userId)) {
                throw new ServiceException("Bạn không phải thành viên của nhóm này.");
            }
            List<GroupMessageRow> rows = groupDao.listGroupMessages(conn, groupId, dto.beforeMessageId(), limit);
            SecretKey dek = group.encrypted() ? crypto.unwrapDek(group.wrappedEncryptionKey()) : null;
            List<GroupMessageDTO> out = new ArrayList<>(rows.size());
            for (GroupMessageRow row : rows) {
                String content = group.encrypted()
                        ? crypto.decrypt(dek, groupId, row.content(), row.iv())
                        : row.content();
                out.add(new GroupMessageDTO(
                        row.id(),
                        row.groupId(),
                        row.senderId(),
                        row.senderUsername(),
                        row.senderFullName(),
                        content,
                        group.encrypted(),
                        UserInputValidator.formatInstant(row.createdAt())
                ));
            }
            return out;
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tải lịch sử tin nhắn nhóm.", ex);
        }
    }

    private void pushGroupUpdated(
            List<Long> targetUserIds, String eventType, GroupDTO group, Long affectedUserId, String message
    ) {
        GroupUpdatedPushDTO payload = new GroupUpdatedPushDTO(eventType, group, affectedUserId, message);
        SocketResponse push = SocketResponse.success(SocketAction.PUSH_GROUP_UPDATED, gson.toJsonTree(payload));
        for (Long targetId : targetUserIds) {
            if (sessionManager.isOnline(targetId)) {
                sessionManager.sendToUser(targetId, push);
            }
        }
    }

    private GroupMemberDTO toMemberDto(GroupMemberRow row) {
        return new GroupMemberDTO(
                row.groupId(),
                row.userId(),
                row.username(),
                row.fullName(),
                row.admin(),
                sessionManager.isOnline(row.userId()),
                UserInputValidator.formatInstant(row.joinedAt())
        );
    }

    private static GroupDTO toGroupDto(GroupRow row) {
        return new GroupDTO(
                row.id(),
                row.groupName(),
                row.createdBy(),
                row.creatorUsername(),
                row.encrypted(),
                row.memberCount(),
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
