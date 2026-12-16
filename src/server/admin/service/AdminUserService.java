package server.admin.service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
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
import server.service.MailSender;
import server.service.ServiceException;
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

    /** Độ dài mật khẩu ngẫu nhiên khi Admin khởi tạo lại mật khẩu (cùng độ dài với luồng quên mật khẩu của User). */
    static final int RANDOM_PASSWORD_LENGTH = 12;

    /** Dùng khi Server không truyền dịch vụ mail (test cũ): báo lỗi thay vì âm thầm bỏ qua email. */
    private static final MailSender NO_MAIL = (to, name, pwd) -> {
        throw new ServiceException("Máy chủ chưa cấu hình dịch vụ gửi email SMTP.");
    };

    @FunctionalInterface
    private interface TxWork<T> {
        T run(Connection c) throws SQLException;
    }

    private final DbConnectionFactory db;
    private final AdminUserDAO dao;
    private final LongPredicate isOnline;
    private final AccountSessionRevoker revoker;
    private final AdminUserValidator validator;
    private final MailSender mailSender;

    public AdminUserService(DbConnectionFactory db, AdminUserDAO dao, LongPredicate isOnline,
                            AccountSessionRevoker revoker, Clock clock) {
        this(db, dao, isOnline, revoker, clock, NO_MAIL);
    }

    public AdminUserService(DbConnectionFactory db, AdminUserDAO dao, LongPredicate isOnline,
                            AccountSessionRevoker revoker, Clock clock, MailSender mailSender) {
        this.db = Objects.requireNonNull(db, "db");
        this.dao = Objects.requireNonNull(dao, "dao");
        this.isOnline = Objects.requireNonNull(isOnline, "isOnline");
        this.revoker = Objects.requireNonNull(revoker, "revoker");
        this.validator = new AdminUserValidator(clock);
        this.mailSender = Objects.requireNonNull(mailSender, "mailSender");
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
        OffsetDateTime[] range = validator.resolveRange(filter.fromDate(), filter.toDate());
        int limit = validator.validateLimit(filter.limit());
        String userLike = AdminUserValidator.likePattern(filter.username());
        OffsetDateTime fromTs = range[0];
        OffsetDateTime toTs = range[1];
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

    /**
     * Đặt lại mật khẩu. {@code newPassword} khác {@code null}: Admin tự nhập (1.4).
     * {@code newPassword == null}: sinh mật khẩu ngẫu nhiên và gửi tới email của người dùng (1.5).
     *
     * @return {@code true} nếu mật khẩu mới đã được gửi qua email
     */
    public boolean resetPassword(AdminPasswordResetDTO dto) {
        if (dto == null) {
            throw new AdminServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        long id = validator.validateUserId(dto.userId());
        boolean random = dto.newPassword() == null;
        String password = random
                ? PasswordUtil.generateRandomPassword(RANDOM_PASSWORD_LENGTH)
                : validator.validatePassword(dto.newPassword());
        String hash = PasswordUtil.hashPassword(password);
        write("ADMIN_USER_RESET_PASSWORD", c -> {
            AdminUserRow current = dao.findById(c, id, true)
                    .orElseThrow(() -> new AdminServiceException(MSG_NOT_FOUND));
            if ("DELETED".equals(current.status())) {
                throw new AdminServiceException(MSG_DELETED_FINAL);
            }
            dao.updatePassword(c, id, hash);
            if (random) {
                // Gửi mail trước khi commit: gửi lỗi thì rollback, người dùng giữ mật khẩu cũ.
                sendResetMail(current, password);
            }
            return Boolean.TRUE;
        });
        if (random) {
            LOGGER.info("Admin khởi tạo lại mật khẩu ngẫu nhiên cho user " + id + " và đã gửi email");
        }
        try {
            revoker.revoke(id, "PASSWORD_RESET");
        } catch (RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Không ngắt được phiên của user " + id + " sau khi đặt lại mật khẩu", ex);
        }
        return random;
    }

    private void sendResetMail(AdminUserRow user, String rawPassword) {
        try {
            mailSender.sendPasswordResetEmail(user.email(), user.fullName(), rawPassword);
        } catch (ServiceException ex) {
            // Thông điệp của MailService đã an toàn để trả cho client.
            throw new AdminServiceException(ex.getMessage());
        }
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
        return AdminMapping.userDto(r, isOnline.test(r.id()));
    }

    private LoginHistoryDTO toDto(LoginRow r) {
        return new LoginHistoryDTO(r.id(), r.userId(), r.username(), r.fullName(),
                AdminMapping.iso(r.loginTime()));
    }
}
