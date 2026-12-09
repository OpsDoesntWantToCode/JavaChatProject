package server.util;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Tiện ích định dạng thời gian chuẩn ISO-8601 theo múi giờ {@code Asia/Ho_Chi_Minh}.
 */
public final class TimestampUtil {
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private TimestampUtil() {
    }

    public static String formatInstant(Instant instant) {
        if (instant == null) {
            return null;
        }
        return OffsetDateTime.ofInstant(instant, ZONE).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }
}
