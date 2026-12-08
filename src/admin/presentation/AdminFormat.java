package admin.presentation;

import admin.network.AdminClientException;
import admin.network.AdminSocketClient;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Parse và định dạng thời gian hiển thị theo giờ Việt Nam. */
final class AdminFormat {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZONE);

    private AdminFormat() {
    }

    static OffsetDateTime parseTime(String iso) {
        if (iso == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(iso).atZoneSameInstant(ZONE).toOffsetDateTime();
        } catch (DateTimeException ex) {
            throw invalid();
        }
    }

    static LocalDate parseDate(String iso) {
        if (iso == null) {
            return null;
        }
        try {
            return LocalDate.parse(iso);
        } catch (DateTimeException ex) {
            throw invalid();
        }
    }

    static String dateTime(OffsetDateTime time) {
        return time == null ? "" : DATE_TIME.format(time);
    }

    static AdminClientException invalid() {
        return new AdminClientException(AdminSocketClient.MSG_INVALID, false);
    }
}
