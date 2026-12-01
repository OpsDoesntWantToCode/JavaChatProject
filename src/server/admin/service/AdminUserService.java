package server.admin.service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.function.LongPredicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.postgresql.util.PSQLException;
import server.admin.dao.AdminUserDAO;
import server.admin.dao.AdminUserDAO.LoginRow;
import server.admin.dao.AdminUserRow;
import server.admin.service.AdminUserValidator.Profile;
import server.dao.DbConnectionFactory;
import server.util.PasswordUtil;
import shared.dto.AdminLoginHistoryFilterDTO;
import shared.dto.AdminPasswordResetDTO;
import shared.dto.AdminUserCreateDTO;
import shared.dto.AdminUserFilterDTO;
import shared.dto.AdminUserRefDTO;
import shared.dto.AdminUserStatusDTO;
import shared.dto.AdminUserUpdateDTO;
import shared.dto.LoginHistoryDTO;
import shared.dto.UserDTO;

/** Nghiệp vụ quản lý người dùng của Admin (H3): transaction, advisory lock, ánh xạ sang DTO. */
public class AdminUserService {
    private static final Logger LOGGER = Logger.getLogger(AdminUserService.class.getName());
    private static final String MSG_DB = "Lỗi cơ sở dữ liệu, vui lòng thử lại sau.";
    private static final String MSG_NOT_FOUND = "Không tìm thấy người dùng đã chọn.";
    private static final String MSG_DELETED_FINAL =
            "Tài khoản đã xóa chỉ được xem, không thể sửa hoặc khôi phục.";
    private static final String MSG_LAST_ADMIN =
            "Không thể khóa/hạ quyền Admin hoạt động cuối cùng của hệ thống!";

    /** Kết quả đổi trạng thái. */
    public record StatusChangeResult(UserDTO user, boolean sessionRevoked) {
    }

    @FunctionalInterface
    private interface TxWork<T> {
        T run(Connection c) throws SQLException;
    }

    private final DbConnectionFactory db;
    private final AdminUserDAO dao;
    private final LongPredicate isOnline;
    private final AccountSessionRevoker revoker;
    private final AdminUserValidator validator;

    public AdminUserService(DbConnectionFactory db, AdminUserDAO dao, LongPredicate isOnline,
                            AccountSessionRevoker revoker, Clock clock) {
        this.db = Objects.requireNonNull(db, "db");
        this.dao = Objects.requireNonNull(dao, "dao");
        this.isOnline = Objects.requireNonNull(isOnline, "isOnline");
        this.revoker = Objects.requireNonNull(revoker, "revoker");
        this.validator = new AdminUserValidator(clock);
    }

    // ---------- đọc ----------

    public List<UserDTO> listUsers(AdminUserFilterDTO f) {
        AdminUserFilterDTO filter = f != null ? f : new AdminUserFilterDTO(null, null, null, null, null);
        String status = validator.validateStatusFilter(filter.status());
        String sortBy = validator.validateSortBy(filter.sortBy());
        String sortDir = validator.validateSortDir(filter.sortDir());
        String nameLike = AdminUserValidator.likePattern(filter.fullName());
        String userLike = AdminUserValidator.likePattern(filter.username());
        return read("ADMIN_USER_LIST", c -> dao.list(c, nameLike, userLike, status, sortBy, sortDir)
                .stream().map(this::toDto).toList());
    }

    public List<LoginHistoryDTO> userLoginHistory(AdminUserRefDTO ref) {
        if (ref == null) {
            throw new AdminServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long userId = validator.validateUserId(ref.userId());
        int limit = validator.validateLimit(ref.limit());
        return read("ADMIN_USER_LOGIN_HISTORY", c -> {
            if (!dao.exists(c, userId)) {
                throw new AdminServiceException(MSG_NOT_FOUND);
            }
            return dao.userLoginHistory(c, userId, limit).stream().map(this::toDto).toList();
        });
    }

    public List<UserDTO> friends(AdminUserRefDTO ref) {
        long userId = validator.validateUserId(ref == null ? 0 : ref.userId());
        return read("ADMIN_USER_FRIENDS", c -> {
            AdminUserRow owner = dao.findById(c, userId, false)
                    .orElseThrow(() -> new AdminServiceException(MSG_NOT_FOUND));
            if ("DELETED".equals(owner.status())) {
                return List.<UserDTO>of();
            }
            return dao.friends(c, userId).stream().map(this::toDto).toList();
        });
    }

    public List<LoginHistoryDTO> globalLoginHistory(AdminLoginHistoryFilterDTO f) {
        AdminLoginHistoryFilterDTO filter = f != null ? f : new AdminLoginHistoryFilterDTO(null, null, null, null);
        LocalDate from = validator.parseFilterDate(filter.fromDate());
        LocalDate to = validator.parseFilterDate(filter.toDate());
        if (from != null && to != null && from.isAfter(to)) {
            throw new AdminServiceException("Ngày bắt đầu không được sau ngày kết thúc.");
        }
        int limit = validator.validateLimit(filter.limit());
        String userLike = AdminUserValidator.likePattern(filter.username());
        OffsetDateTime fromTs = from == null ? null
                : from.atStartOfDay(AdminUserValidator.ZONE).toOffsetDateTime();
        OffsetDateTime toTs = to == null ? null
                : to.plusDays(1).atStartOfDay(AdminUserValidator.ZONE).toOffsetDateTime();
        return read("ADMIN_GLOBAL_LOGIN_HISTORY", c ->
                dao.globalLoginHistory(c, userLike, fromTs, toTs, limit).stream().map(this::toDto).toList());
    }

    // ---------- ghi ----------

    public UserDTO createUser(AdminUserCreateDTO dto) {
        if (dto == null) {
            throw new AdminServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        Profile p = validator.validateProfile(dto.username(), dto.fullName(), dto.address(),
                dto.dobIso(), dto.gender(), dto.email());
        String password = validator.validatePassword(dto.password());
        String hash = PasswordUtil.hashPassword(password);
        AdminUserRow row = write("ADMIN_USER_CREATE", c -> dao.insert(c, p, hash));
        return toDto(row);
    }

    public UserDTO updateUser(AdminUserUpdateDTO dto) {
        if (dto == null) {
            throw new AdminServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long id = validator.validateUserId(dto.userId());
        Profile p = validator.validateProfile(dto.username(), dto.fullName(), dto.address(),
                dto.dobIso(), dto.gender(), dto.email());
        AdminUserRow row = write("ADMIN_USER_UPDATE", c -> {
            AdminUserRow current = dao.findById(c, id, true)
                    .orElseThrow(() -> new AdminServiceException(MSG_NOT_FOUND));
            if ("DELETED".equals(current.status())) {
                throw new AdminServiceException(MSG_DELETED_FINAL);
            }
            dao.updateProfile(c, id, p);
            return dao.findById(c, id, false).orElseThrow(() -> new AdminServiceException(MSG_NOT_FOUND));
        });
        return toDto(row);
    }

    public StatusChangeResult changeStatus(long actorId, AdminUserStatusDTO dto) {
        if (dto == null) {
            throw new AdminServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long id = validator.validateUserId(dto.userId());
        String newStatus = validator.validateStatus(dto.status());
        if (id == actorId && !"ACTIVE".equals(newStatus)) {
            throw new AdminServiceException("Không thể tự khóa hoặc xóa tài khoản của chính mình.");
        }
        String[] oldStatus = new String[1];
        AdminUserRow updated = write("ADMIN_USER_CHANGE_STATUS", c -> {
            dao.lockAdminGuard(c);
            AdminUserRow current = dao.findById(c, id, true)
                    .orElseThrow(() -> new AdminServiceException(MSG_NOT_FOUND));
            checkTransition(current.status(), newStatus);
            oldStatus[0] = current.status();
            dao.updateStatus(c, id, newStatus);
            if ("ADMIN".equals(current.role()) && !"ACTIVE".equals(newStatus)
                    && dao.countActiveAdmins(c) < 1) {
                throw new AdminServiceException(MSG_LAST_ADMIN);
            }
            return dao.findById(c, id, false).orElseThrow(() -> new AdminServiceException(MSG_NOT_FOUND));
        });
        LOGGER.info("Admin " + actorId + " đổi trạng thái user " + id + ": " + oldStatus[0] + " -> " + newStatus);

        boolean revoked = false;
        if ("LOCKED".equals(newStatus) || "DELETED".equals(newStatus)) {
            try {
                revoked = revoker.revoke(id, newStatus);
            } catch (RuntimeException ex) {
                LOGGER.log(Level.WARNING, "Không ngắt được phiên của user " + id + " sau khi đổi trạng thái", ex);
            }
        }
        return new StatusChangeResult(toDto(updated), revoked);
    }

    public void resetPassword(AdminPasswordResetDTO dto) {
        if (dto == null) {
            throw new AdminServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long id = validator.validateUserId(dto.userId());
        String password = validator.validatePassword(dto.newPassword());
        String hash = PasswordUtil.hashPassword(password);
        write("ADMIN_USER_RESET_PASSWORD", c -> {
            AdminUserRow current = dao.findById(c, id, true)
                    .orElseThrow(() -> new AdminServiceException(MSG_NOT_FOUND));
            if ("DELETED".equals(current.status())) {
                throw new AdminServiceException(MSG_DELETED_FINAL);
            }
            dao.updatePassword(c, id, hash);
            return Boolean.TRUE;
        });
    }

    // ---------- nội bộ ----------

    private static void checkTransition(String from, String to) {
        if ("DELETED".equals(from)) {
            throw new AdminServiceException(MSG_DELETED_FINAL);
        }
        if (from.equals(to)) {
            throw new AdminServiceException("Tài khoản đã ở trạng thái này.");
        }
    }

    private <T> T read(String op, TxWork<T> work) {
        try (Connection c = db.getConnection()) {
            return work.run(c);
        } catch (SQLException ex) {
            throw mapSql(op, ex);
        }
    }

    private <T> T write(String op, TxWork<T> work) {
        try (Connection c = db.getConnection()) {
            c.setAutoCommit(false);
            try {
                T result = work.run(c);
                c.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                try {
                    c.rollback();
                } catch (SQLException rb) {
                    LOGGER.log(Level.WARNING, "Rollback thất bại ở " + op, rb);
                }
                throw ex;
            }
        } catch (SQLException ex) {
            throw mapSql(op, ex);
        }
    }

    private static AdminServiceException mapSql(String op, SQLException ex) {
        String state = ex.getSQLState();
        if ("23505".equals(state)) {
            String constraint = constraintOf(ex);
            if ("uq_users_username".equals(constraint)) {
                return new AdminServiceException("Username đã được sử dụng, kể cả ở tài khoản đã xóa.");
            }
            if ("uq_users_email_not_deleted".equals(constraint)) {
                return new AdminServiceException(
                        "Email đang được sử dụng bởi tài khoản hoạt động hoặc bị khóa.");
            }
            return new AdminServiceException("Dữ liệu người dùng bị trùng với tài khoản khác.");
        }
        if ("23514".equals(state)) {
            LOGGER.log(Level.WARNING, "Vi phạm CHECK ở " + op + " (SQLSTATE 23514)");
            return new AdminServiceException("Dữ liệu người dùng không hợp lệ.");
        }
        // Không log nguyên SQLException: getDetail() của PostgreSQL có thể chứa cả dòng dữ liệu (hash, email).
        LOGGER.log(Level.SEVERE, "Lỗi SQL ở " + op + " (SQLSTATE " + state + "): " + safeMessage(ex));
        return new AdminServiceException(MSG_DB);
    }

    /** Chỉ lấy thông điệp chính của server, bỏ phần Detail/Where. */
    private static String safeMessage(SQLException ex) {
        if (ex instanceof PSQLException p && p.getServerErrorMessage() != null) {
            return p.getServerErrorMessage().getMessage();
        }
        return ex.getClass().getSimpleName();
    }

    private static String constraintOf(SQLException ex) {
        if (ex instanceof PSQLException p && p.getServerErrorMessage() != null) {
            return p.getServerErrorMessage().getConstraint();
        }
        return null;
    }

    private UserDTO toDto(AdminUserRow r) {
        return new UserDTO(r.id(), r.username(), r.fullName(), r.address(),
                r.dob() == null ? null : r.dob().toString(), r.gender(), r.email(), r.status(), r.role(),
                isOnline.test(r.id()), iso(r.lastSeenAt()), iso(r.createdAt()));
    }

    private LoginHistoryDTO toDto(LoginRow r) {
        return new LoginHistoryDTO(r.id(), r.userId(), r.username(), r.fullName(), iso(r.loginTime()));
    }

    private static String iso(OffsetDateTime t) {
        if (t == null) {
            return null;
        }
        return t.atZoneSameInstant(AdminUserValidator.ZONE).toOffsetDateTime()
                .truncatedTo(ChronoUnit.SECONDS)
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }
}
