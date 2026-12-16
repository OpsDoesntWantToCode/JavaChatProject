package server.service;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongConsumer;
import java.util.function.LongPredicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.postgresql.util.PSQLException;
import server.dao.DbConnectionFactory;
import server.dao.UserDAO;
import server.dao.UserRow;
import server.network.ClientSession;
import server.util.PasswordUtil;
import shared.dto.ChangePasswordRequestDTO;
import shared.dto.LoginRequestDTO;
import shared.dto.RegisterRequestDTO;
import shared.dto.UpdateProfileRequestDTO;
import shared.dto.UserDTO;

/**
 * Nghiệp vụ Xác thực, Phiên đăng nhập (`OPEN_APP` UUID idempotent), Hồ sơ &amp; Quên mật khẩu.
 */
public final class AuthService {
    private static final Logger LOGGER = Logger.getLogger(AuthService.class.getName());
    private static final String SQLSTATE_UNIQUE = "23505";
    private static final String RANDOM_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789@#$%";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final DbConnectionFactory db;
    private final UserDAO dao;
    private final MailSender mailSender;
    private final LongPredicate onlineCheck;
    private final LongConsumer onPasswordReset;
    private final UserInputValidator validator;

    public AuthService(
            DbConnectionFactory db,
            UserDAO dao,
            MailSender mailSender,
            LongPredicate onlineCheck,
            Clock clock
    ) {
        this(db, dao, mailSender, onlineCheck, id -> {}, clock);
    }

    public AuthService(
            DbConnectionFactory db,
            UserDAO dao,
            MailSender mailSender,
            LongPredicate onlineCheck,
            LongConsumer onPasswordReset,
            Clock clock
    ) {
        this.db = Objects.requireNonNull(db, "db");
        this.dao = Objects.requireNonNull(dao, "dao");
        this.mailSender = Objects.requireNonNull(mailSender, "mailSender");
        this.onlineCheck = Objects.requireNonNull(onlineCheck, "onlineCheck");
        this.onPasswordReset = Objects.requireNonNull(onPasswordReset, "onPasswordReset");
        this.validator = new UserInputValidator(Objects.requireNonNull(clock, "clock"));
    }

    public UserDTO register(RegisterRequestDTO dto) {
        if (dto == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        String username = validator.normalizeUsername(dto.username());
        String fullName = validator.validateFullName(dto.fullName());
        String address = validator.validateAddress(dto.address());
        LocalDate dob = validator.parseDob(dto.dobIso());
        String gender = validator.parseGender(dto.gender());
        String email = validator.normalizeEmail(dto.email());
        String password = validator.validatePassword(dto.password());
        String hash = PasswordUtil.hashPassword(password);

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                UserRow created = dao.insertUser(conn, username, hash, fullName, address, dob, gender, email);
                conn.commit();
                return toDto(created);
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                if (SQLSTATE_UNIQUE.equals(ex.getSQLState())) {
                    String constraint = (ex instanceof PSQLException psql && psql.getServerErrorMessage() != null)
                            ? psql.getServerErrorMessage().getConstraint()
                            : null;
                    if ("uq_users_email_not_deleted".equals(constraint)) {
                        throw new ServiceException("Email này đã được sử dụng bởi tài khoản khác.");
                    }
                    if ("uq_users_username".equals(constraint)) {
                        throw new ServiceException("Tên đăng nhập đã tồn tại.");
                    }
                    String msg = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase(Locale.ROOT);
                    if (msg.contains("uq_users_email") || msg.contains("key (lower(email")) {
                        throw new ServiceException("Email này đã được sử dụng bởi tài khoản khác.");
                    }
                    throw new ServiceException("Tên đăng nhập đã tồn tại.");
                }
                throw new ServiceException("Không thể đăng ký tài khoản lúc này.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public UserDTO login(LoginRequestDTO dto, String sessionIdRaw, ClientSession session) {
        if (dto == null || session == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        String username = validator.normalizeUsername(dto.username());
        if (dto.password() == null || dto.password().isEmpty()) {
            throw new ServiceException("Vui lòng nhập mật khẩu.");
        }
        String clientType = parseClientType(dto.clientType());
        UUID sessionUuid = parseSessionUuid(sessionIdRaw);

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                UserRow user = dao.findByUsername(conn, username)
                        .orElseThrow(() -> new ServiceException("Tên đăng nhập hoặc mật khẩu không đúng."));

                if (!PasswordUtil.verifyPassword(dto.password(), user.passwordHash())) {
                    throw new ServiceException("Tên đăng nhập hoặc mật khẩu không đúng.");
                }
                if ("LOCKED".equals(user.status())) {
                    throw new ServiceException("Tài khoản của bạn đang bị khóa. Vui lòng liên hệ quản trị viên.");
                }
                if ("DELETED".equals(user.status()) || !"ACTIVE".equals(user.status())) {
                    throw new ServiceException("Tài khoản không còn hoạt động.");
                }
                if ("ADMIN".equals(clientType) && !"ADMIN".equalsIgnoreCase(user.role())) {
                    throw new ServiceException("Tài khoản này không có quyền quản trị.");
                }

                dao.insertLoginHistory(conn, user.id());
                if ("USER".equals(clientType)) {
                    // Admin.jar không tính là lượt mở ứng dụng chat (A9/A11)
                    dao.insertOpenAppActivity(conn, user.id(), sessionUuid);
                }
                dao.updateLastSeenAt(conn, user.id());
                UserRow refreshed = dao.findById(conn, user.id()).orElse(user);
                conn.commit();

                // Nếu đăng nhập từ User.jar, hạ effective role về USER để không bao giờ gọi được ADMIN_*
                String effectiveRole = "ADMIN".equals(clientType) ? "ADMIN" : "USER";
                session.bindUser(refreshed.id(), refreshed.username(), effectiveRole, sessionUuid.toString());
                return toDto(refreshed, "USER".equals(clientType) || onlineCheck.test(refreshed.id()));
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể đăng nhập lúc này.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public void logout(ClientSession session) {
        if (session == null || !session.isAuthenticated()) {
            return;
        }
        long userId = session.userId();
        session.clear();
        try (Connection conn = db.getConnection()) {
            dao.updateLastSeenAt(conn, userId);
        } catch (SQLException ex) {
            LOGGER.log(Level.WARNING, "Không cập nhật được last_seen_at khi đăng xuất userId=" + userId, ex);
        }
    }

    public void forgotPassword(String identityRaw) {
        String s = UserInputValidator.strip(identityRaw);
        if (s != null && s.startsWith("@")) {
            s = s.substring(1).strip();
        }
        if (s == null || s.isEmpty()) {
            throw new ServiceException("Vui lòng nhập email hoặc tên đăng nhập.");
        }
        String normalized = s.toLowerCase(Locale.ROOT);

        UserRow user;
        try (Connection conn = db.getConnection()) {
            user = dao.findActiveByIdentity(conn, normalized)
                    .orElseThrow(() -> new ServiceException(
                            "Không tìm thấy tài khoản đang hoạt động khớp với thông tin đã nhập."));
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }

        String newRawPassword = generateRandomPassword(12);
        String newHash = PasswordUtil.hashPassword(newRawPassword);

        // Gửi email trước khi mở transaction cập nhật DB để không giữ row lock qua I/O SMTP
        mailSender.sendPasswordResetEmail(user.email(), user.fullName(), newRawPassword);

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                if (!dao.updatePasswordHash(conn, user.id(), newHash)) {
                    throw new ServiceException("Không thể đặt lại mật khẩu cho tài khoản này.");
                }
                conn.commit();
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể xử lý yêu cầu quên mật khẩu.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }

        try {
            onPasswordReset.accept(user.id());
        } catch (RuntimeException ignored) {
        }
    }

    /** Kiểm tra nhanh tài khoản còn ACTIVE để chặn phiên bị khóa/xóa giữ kết nối cũ. */
    public String checkUserActive(long userId) {
        try (Connection conn = db.getConnection()) {
            UserRow user = dao.findById(conn, userId).orElse(null);
            if (user == null || "DELETED".equals(user.status())) {
                return "Tài khoản không còn hoạt động.";
            }
            if ("LOCKED".equals(user.status())) {
                return "Tài khoản của bạn đang bị khóa. Vui lòng liên hệ quản trị viên.";
            }
            if (!"ACTIVE".equals(user.status())) {
                return "Tài khoản không còn hoạt động.";
            }
            return null;
        } catch (SQLException ex) {
            return null;
        }
    }

    public void changePassword(long userId, ChangePasswordRequestDTO dto) {
        validator.requirePositiveId(userId, "Người dùng");
        if (dto == null || dto.currentPassword() == null || dto.currentPassword().isEmpty()) {
            throw new ServiceException("Vui lòng nhập mật khẩu hiện tại.");
        }
        String newPassword = validator.validatePassword(dto.newPassword());

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                UserRow user = dao.findById(conn, userId)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy tài khoản."));
                if (!"ACTIVE".equals(user.status())) {
                    throw new ServiceException("Tài khoản không ở trạng thái hoạt động.");
                }
                if (!PasswordUtil.verifyPassword(dto.currentPassword(), user.passwordHash())) {
                    throw new ServiceException("Mật khẩu hiện tại không đúng.");
                }
                dao.updatePasswordHash(conn, userId, PasswordUtil.hashPassword(newPassword));
                conn.commit();
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể đổi mật khẩu lúc này.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    public UserDTO getProfile(long userId) {
        validator.requirePositiveId(userId, "Người dùng");
        try (Connection conn = db.getConnection()) {
            UserRow user = dao.findById(conn, userId)
                    .orElseThrow(() -> new ServiceException("Không tìm thấy tài khoản."));
            return toDto(user);
        } catch (SQLException ex) {
            throw new ServiceException("Không thể tải thông tin hồ sơ.", ex);
        }
    }

    public UserDTO updateProfile(long userId, UpdateProfileRequestDTO dto) {
        validator.requirePositiveId(userId, "Người dùng");
        if (dto == null) {
            throw new ServiceException("Dữ liệu yêu cầu không hợp lệ.");
        }
        String fullName = validator.validateFullName(dto.fullName());
        String address = validator.validateAddress(dto.address());
        LocalDate dob = validator.parseDob(dto.dobIso());
        String gender = validator.parseGender(dto.gender());

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                UserRow updated = dao.updateProfile(conn, userId, fullName, address, dob, gender)
                        .orElseThrow(() -> new ServiceException("Không tìm thấy tài khoản đang hoạt động."));
                conn.commit();
                return toDto(updated);
            } catch (ServiceException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (SQLException ex) {
                rollbackQuietly(conn);
                throw new ServiceException("Không thể cập nhật hồ sơ.", ex);
            }
        } catch (SQLException ex) {
            throw new ServiceException("Không thể kết nối cơ sở dữ liệu.", ex);
        }
    }

    private UserDTO toDto(UserRow row) {
        return toDto(row, onlineCheck.test(row.id()));
    }

    private static UserDTO toDto(UserRow row, boolean online) {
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
                online,
                UserInputValidator.formatInstant(row.lastSeenAt()),
                UserInputValidator.formatInstant(row.createdAt())
        );
    }

    private static String parseClientType(String raw) {
        String s = UserInputValidator.strip(raw);
        if (s == null) {
            return "USER";
        }
        String upper = s.toUpperCase(Locale.ROOT);
        if (!"USER".equals(upper) && !"ADMIN".equals(upper)) {
            throw new ServiceException("Loại ứng dụng khách không hợp lệ.");
        }
        return upper;
    }

    private static UUID parseSessionUuid(String raw) {
        String s = UserInputValidator.strip(raw);
        if (s == null) {
            throw new ServiceException("Thiếu mã phiên session_id hợp lệ.");
        }
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException("Mã phiên session_id không đúng định dạng UUID.");
        }
    }

    private static String generateRandomPassword(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(RANDOM_CHARS.charAt(RANDOM.nextInt(RANDOM_CHARS.length())));
        }
        return sb.toString();
    }

    private static void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
        }
    }
}
