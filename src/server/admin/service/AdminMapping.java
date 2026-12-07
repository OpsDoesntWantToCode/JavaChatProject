package server.admin.service;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import server.admin.dao.AdminUserRow;
import shared.dto.UserDTO;

/** Ánh xạ dùng chung giữa dòng DAO và DTO, cùng định dạng với H3 (ISO có offset +07:00, cắt giây). */
public final class AdminMapping {
    private AdminMapping() {
    }

    public static String iso(OffsetDateTime t) {
        if (t == null) {
            return null;
        }
        return t.atZoneSameInstant(AdminUserValidator.ZONE).toOffsetDateTime()
                .truncatedTo(ChronoUnit.SECONDS)
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    public static UserDTO userDto(AdminUserRow r, boolean online) {
        return new UserDTO(r.id(), r.username(), r.fullName(), r.address(),
                r.dob() == null ? null : r.dob().toString(), r.gender(), r.email(), r.status(), r.role(),
                online, iso(r.lastSeenAt()), iso(r.createdAt()));
    }
}
