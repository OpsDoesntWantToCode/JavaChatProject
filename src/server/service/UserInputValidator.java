package server.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Kiểm tra và chuẩn hóa dữ liệu đầu vào cho các Service User/Auth (thuần Java, không chạm DB).
 */
public final class UserInputValidator {
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9_.-]{3,50}");
    private static final Pattern EMAIL_ASCII = Pattern.compile("[!-~]+");
    private static final Pattern EMAIL_SHAPE = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final Set<String> GENDERS = Set.of("MALE", "FEMALE", "OTHER");

    private final Clock clock;

    public UserInputValidator(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public String normalizeUsername(String username) {
        String s = strip(username);
        if (s != null && s.startsWith("@")) {
            s = strip(s.substring(1));
        }
        String u = s == null ? null : s.toLowerCase(Locale.ROOT);
        if (u == null || !USERNAME.matcher(u).matches()) {
            throw new ServiceException(
                    "Username cần 3–50 ký tự: a–z, 0–9, dấu chấm, gạch dưới hoặc gạch ngang.");
        }
        return u;
    }

    public String normalizeEmail(String email) {
        String s = strip(email);
        String mail = s == null ? null : s.toLowerCase(Locale.ROOT);
        if (mail == null || mail.length() > 100
                || !EMAIL_ASCII.matcher(mail).matches() || !EMAIL_SHAPE.matcher(mail).matches()) {
            throw new ServiceException(
                    "Email cần đúng dạng tên@miền, dùng ký tự ASCII và tối đa 100 ký tự.");
        }
        return mail;
    }

    public String validateFullName(String fullName) {
        String name = strip(fullName);
        if (name == null || name.codePointCount(0, name.length()) > 100) {
            throw new ServiceException("Họ tên bắt buộc nhập, tối đa 100 ký tự.");
        }
        return name;
    }

    public String validateAddress(String address) {
        String addr = strip(address);
        if (addr != null && addr.codePointCount(0, addr.length()) > 255) {
            throw new ServiceException("Địa chỉ tối đa 255 ký tự.");
        }
        return addr;
    }

    public LocalDate parseDob(String dobIso) {
        String s = strip(dobIso);
        if (s == null) {
            return null;
        }
        LocalDate dob;
        try {
            dob = LocalDate.parse(s);
        } catch (DateTimeException ex) {
            throw new ServiceException("Ngày sinh không hợp lệ hoặc nằm trong tương lai.");
        }
        if (dob.getYear() < MIN_YEAR || dob.getYear() > MAX_YEAR
                || dob.isAfter(LocalDate.now(clock.withZone(ZONE)))) {
            throw new ServiceException("Ngày sinh không hợp lệ hoặc nằm trong tương lai.");
        }
        return dob;
    }

    public String parseGender(String gender) {
        String g = strip(gender);
        if (g != null && !GENDERS.contains(g)) {
            throw new ServiceException("Giới tính không hợp lệ.");
        }
        return g;
    }

    public String validatePassword(String password) {
        if (password == null || password.isBlank()
                || password.codePointCount(0, password.length()) < 6
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ServiceException("Mật khẩu cần tối thiểu 6 ký tự và tối đa 72 byte.");
        }
        return password;
    }

    public long requirePositiveId(long id, String label) {
        if (id <= 0) {
            throw new ServiceException(label + " không hợp lệ.");
        }
        return id;
    }

    public String validateMessageContent(String content) {
        if (content == null || content.isBlank()) {
            throw new ServiceException("Nội dung tin nhắn không được để trống.");
        }
        if (content.getBytes(StandardCharsets.UTF_8).length > 65536) {
            throw new ServiceException("Nội dung tin nhắn vượt quá giới hạn 64 KB.");
        }
        return content;
    }

    public String validateGroupName(String groupName) {
        String name = strip(groupName);
        if (name == null || name.codePointCount(0, name.length()) > 100) {
            throw new ServiceException("Tên nhóm bắt buộc nhập, tối đa 100 ký tự.");
        }
        return name;
    }

    public String validateSpamReason(String reason) {
        String r = strip(reason);
        if (r != null && r.codePointCount(0, r.length()) > 2000) {
            throw new ServiceException("Lý do báo cáo tối đa 2000 ký tự.");
        }
        return r;
    }

    public int validateLimit(Integer limit, int defaultLimit, int maxLimit) {
        if (limit == null) {
            return defaultLimit;
        }
        if (limit < 1 || limit > maxLimit) {
            throw new ServiceException("Giới hạn số dòng phải từ 1 đến " + maxLimit + ".");
        }
        return limit;
    }

    public String requireKeyword(String keyword) {
        String k = strip(keyword);
        if (k == null) {
            throw new ServiceException("Vui lòng nhập từ khóa tìm kiếm.");
        }
        return k;
    }

    public static String likePattern(String input) {
        String s = strip(input);
        return s == null ? null : "%" + s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    public static String strip(String s) {
        if (s == null) {
            return null;
        }
        String t = s.strip();
        return t.isEmpty() ? null : t;
    }

    public static String formatInstant(Instant instant) {
        if (instant == null) {
            return null;
        }
        return OffsetDateTime.ofInstant(instant, ZONE).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }
}
