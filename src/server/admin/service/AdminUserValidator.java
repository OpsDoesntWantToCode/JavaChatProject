package server.admin.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** Kiểm tra và chuẩn hóa dữ liệu đầu vào Admin; lớp thuần, không đụng DB. */
public final class AdminUserValidator {
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final Set<String> STATUSES = Set.of("ACTIVE", "LOCKED", "DELETED");
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9_.-]{3,50}");
    private static final Pattern EMAIL_ASCII = Pattern.compile("[!-~]+");
    private static final Pattern EMAIL_SHAPE = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final Set<String> GENDERS = Set.of("MALE", "FEMALE", "OTHER");

    /** Hồ sơ đã chuẩn hóa, sẵn sàng ghi DB. */
    public record Profile(String username, String fullName, String address,
                          LocalDate dob, String gender, String email) {
    }

    private final Clock clock;

    public AdminUserValidator(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Profile validateProfile(String username, String fullName, String address,
                                   String dobIso, String gender, String email) {
        String u = strip(username);
        u = u == null ? null : u.toLowerCase(Locale.ROOT);
        if (u == null || !USERNAME.matcher(u).matches()) {
            throw new AdminServiceException(
                    "Username cần 3–50 ký tự: a–z, 0–9, dấu chấm, gạch dưới hoặc gạch ngang.");
        }
        String name = strip(fullName);
        if (name == null || name.codePointCount(0, name.length()) > 100) {
            throw new AdminServiceException("Họ tên bắt buộc nhập, tối đa 100 ký tự.");
        }
        String mail = strip(email);
        mail = mail == null ? null : mail.toLowerCase(Locale.ROOT);
        if (mail == null || mail.length() > 100
                || !EMAIL_ASCII.matcher(mail).matches() || !EMAIL_SHAPE.matcher(mail).matches()) {
            throw new AdminServiceException(
                    "Email cần đúng dạng tên@miền, dùng ký tự ASCII và tối đa 100 ký tự.");
        }
        String addr = strip(address);
        if (addr != null && addr.codePointCount(0, addr.length()) > 255) {
            throw new AdminServiceException("Địa chỉ tối đa 255 ký tự.");
        }
        return new Profile(u, name, addr, parseDob(dobIso), parseGender(gender), mail);
    }

    private LocalDate parseDob(String dobIso) {
        String s = strip(dobIso);
        if (s == null) {
            return null;
        }
        LocalDate dob;
        try {
            dob = LocalDate.parse(s);
        } catch (DateTimeException ex) {
            throw new AdminServiceException("Ngày sinh không hợp lệ hoặc nằm trong tương lai.");
        }
        if (!yearInRange(dob) || dob.isAfter(LocalDate.now(clock.withZone(ZONE)))) {
            throw new AdminServiceException("Ngày sinh không hợp lệ hoặc nằm trong tương lai.");
        }
        return dob;
    }

    private static String parseGender(String gender) {
        String g = strip(gender);
        if (g != null && !GENDERS.contains(g)) {
            throw new AdminServiceException("Giới tính không hợp lệ.");
        }
        return g;
    }

    /** Mật khẩu không bị strip; trả nguyên giá trị nếu hợp lệ. */
    public String validatePassword(String password) {
        if (password == null || password.isBlank()
                || password.codePointCount(0, password.length()) < 6
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new AdminServiceException("Mật khẩu cần tối thiểu 6 ký tự và tối đa 72 byte.");
        }
        return password;
    }

    public String validateStatus(String status) {
        if (status == null || !STATUSES.contains(status)) {
            throw new AdminServiceException("Trạng thái không hợp lệ.");
        }
        return status;
    }

    public long validateUserId(long userId) {
        if (userId <= 0) {
            throw new AdminServiceException("Không tìm thấy người dùng đã chọn.");
        }
        return userId;
    }

    /** Trả về {@code null} nếu bộ lọc trạng thái rỗng, ngược lại phải hợp lệ. */
    public String validateStatusFilter(String status) {
        String s = strip(status);
        return s == null ? null : validateStatus(s);
    }

    public String validateSortBy(String sortBy) {
        String s = strip(sortBy);
        if (s == null) {
            return "CREATED_AT";
        }
        if (!s.equals("FULL_NAME") && !s.equals("CREATED_AT")) {
            throw new AdminServiceException("Tiêu chí sắp xếp không hợp lệ.");
        }
        return s;
    }

    public String validateSortDir(String sortDir) {
        String s = strip(sortDir);
        if (s == null) {
            return "DESC";
        }
        if (!s.equals("ASC") && !s.equals("DESC")) {
            throw new AdminServiceException("Chiều sắp xếp không hợp lệ.");
        }
        return s;
    }

    public int validateLimit(Integer limit) {
        if (limit == null) {
            return 200;
        }
        if (limit < 1 || limit > 1000) {
            throw new AdminServiceException("Giới hạn số dòng phải từ 1 đến 1000.");
        }
        return limit;
    }

    /**
     * Đổi cặp ngày lọc thành {@code [from, toExclusive]} theo giờ VN; mỗi đầu có thể {@code null}.
     * Dùng chung cho H3 và H4 để định dạng và thông báo lỗi không lệch nhau.
     */
    public OffsetDateTime[] resolveRange(String fromDate, String toDate) {
        LocalDate from = parseFilterDate(fromDate);
        LocalDate to = parseFilterDate(toDate);
        if (from != null && to != null && from.isAfter(to)) {
            throw new AdminServiceException("Ngày bắt đầu không được sau ngày kết thúc.");
        }
        return new OffsetDateTime[] {
                from == null ? null : from.atStartOfDay(ZONE).toOffsetDateTime(),
                to == null ? null : to.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime()};
    }

    /** Parse ngày lọc {@code yyyy-MM-dd}; {@code null} nếu rỗng. */
    public LocalDate parseFilterDate(String value) {
        String s = strip(value);
        if (s == null) {
            return null;
        }
        LocalDate d;
        try {
            d = LocalDate.parse(s);
        } catch (DateTimeException ex) {
            throw new AdminServiceException("Ngày không hợp lệ, cần định dạng yyyy-MM-dd.");
        }
        if (!yearInRange(d)) {
            throw new AdminServiceException("Ngày không hợp lệ, cần định dạng yyyy-MM-dd.");
        }
        return d;
    }

    /** Chặn năm cực đoan làm {@code plusDays} tràn hoặc PostgreSQL báo lỗi 22008. */
    private static boolean yearInRange(LocalDate d) {
        return d.getYear() >= MIN_YEAR && d.getYear() <= MAX_YEAR;
    }

    /** Escape {@code \}, {@code %}, {@code _} và bọc {@code %…%}; {@code null} nếu rỗng. */
    public static String likePattern(String input) {
        String s = strip(input);
        return s == null ? null : "%" + escapeLike(s) + "%";
    }

    public static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** strip(); rỗng → null. */
    public static String strip(String s) {
        if (s == null) {
            return null;
        }
        String t = s.strip();
        return t.isEmpty() ? null : t;
    }
}
