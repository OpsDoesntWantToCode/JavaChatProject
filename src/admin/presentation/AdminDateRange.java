package admin.presentation;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

/** Khoảng ngày Admin tính cả hai đầu theo giờ Việt Nam; ô trống không giới hạn. */
record AdminDateRange(LocalDate start, LocalDate end)
{
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    AdminDateRange
    {
        if (start != null && end != null && start.isAfter(end))
        {
            throw new IllegalArgumentException("Từ ngày phải nhỏ hơn hoặc bằng Đến ngày.");
        }
    }

    /** @throws java.time.DateTimeException khi sai định dạng dd/MM/yyyy */
    static AdminDateRange parse(String fromText, String toText)
    {
        return new AdminDateRange(parseDate(fromText), parseDate(toText));
    }

    /** Ô trống → {@code null}; dùng cho converter của DatePicker. */
    static LocalDate parseDate(String text)
    {
        return text == null || text.isBlank() ? null : LocalDate.parse(text.strip(), DATE);
    }

    static String format(LocalDate date)
    {
        return date == null ? "" : DATE.format(date);
    }

    String fromIso()
    {
        return start == null ? null : start.toString();
    }

    String toIso()
    {
        return end == null ? null : end.toString();
    }
}
