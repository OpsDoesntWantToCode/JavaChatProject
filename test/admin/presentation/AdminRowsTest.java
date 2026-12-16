package admin.presentation;

import admin.network.AdminClientException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import shared.dto.FriendStatsDTO;
import shared.dto.SpamReportDTO;
import shared.dto.UserDTO;

class AdminRowsTest {
    private static UserDTO user(String status, String gender, String createdIso) {
        return new UserDTO(7, "lan", "Nguyễn Thị Lan", "HCM", "2000-05-20", gender, "lan@x.vn",
                status, "USER", true, null, createdIso);
    }

    @Test
    void userRowMapsAllFields() {
        UserRow row = UserRow.from(user("ACTIVE", "FEMALE", "2026-10-31T17:00:00Z"));
        assertEquals(7, row.id());
        assertEquals("lan", row.username());
        assertEquals(UserRow.Gender.FEMALE, row.gender());
        assertEquals(UserRow.Status.ACTIVE, row.status());
        assertEquals(UserRow.Role.USER, row.role());
        assertEquals(true, row.online());
        assertEquals("2000-05-20", row.dob().toString());
        assertEquals(OffsetDateTime.parse("2026-11-01T00:00+07:00"), row.createdAt());
        assertEquals("+07:00", row.createdAt().getOffset().toString());
    }

    @Test
    void userRowToleratesNulls() {
        UserDTO dto = new UserDTO(1, "u", null, null, null, null, null, "LOCKED", "ADMIN", false, null, null);
        UserRow row = UserRow.from(dto);
        assertEquals("", row.fullName());
        assertEquals("", row.email());
        assertNull(row.address());
        assertNull(row.dob());
        assertNull(row.gender());
        assertNull(row.createdAt());
    }

    @Test
    void unknownGenderBecomesNull() {
        assertNull(UserRow.from(user("ACTIVE", "X", null)).gender());
    }

    @Test
    void unknownStatusIsInvalidResponse() {
        AdminClientException ex = assertThrows(AdminClientException.class,
                () -> UserRow.from(user("BANNED", null, null)));
        assertEquals("Phản hồi từ máy chủ không hợp lệ.", ex.getMessage());
    }

    @Test
    void spamRowMapsReportedStatus() {
        SpamReportDTO dto = new SpamReportDTO(3, 1, "a", 2, "b", "LOCKED", "spam", "2026-11-02T01:00:00Z", "b@example.com");
        AdminRows.SpamRow row = AdminRows.SpamRow.from(dto);
        assertEquals(UserRow.Status.LOCKED, row.reportedStatus());
        assertEquals("b", row.reportedUsername());
        assertEquals("b@example.com", row.reportedEmail());
    }

    @Test
    void friendStatsWithoutUserIsInvalid() {
        assertThrows(AdminClientException.class,
                () -> AdminRows.FriendStatsRow.from(new FriendStatsDTO(null, 1, 2)));
    }

    @Test
    void mapReturnsImmutableList() {
        List<Integer> source = new ArrayList<>(List.of(1, 2));
        List<String> out = AdminRows.map(source, String::valueOf);
        assertEquals(List.of("1", "2"), out);
        assertThrows(UnsupportedOperationException.class, () -> out.add("3"));
    }
}
