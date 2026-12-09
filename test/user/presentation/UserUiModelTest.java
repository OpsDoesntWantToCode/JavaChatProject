package user.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import user.presentation.UserUiModel.ConversationKey;

class UserUiModelTest {

    @Test
    void conversationKeyEqualityDistinguishesDirectAndGroup() {
        ConversationKey dm = ConversationKey.direct(10L);
        ConversationKey grp = ConversationKey.group(10L);
        assertNotEquals(dm, grp);
        assertEquals(dm, ConversationKey.direct(10L));
    }

    @Test
    void genderConversionMapsBidirectionally() {
        assertEquals("MALE", UserUiModel.toGenderCode("Nam"));
        assertEquals("FEMALE", UserUiModel.toGenderCode("Nữ"));
        assertEquals("OTHER", UserUiModel.toGenderCode("Khác"));
        assertNull(UserUiModel.toGenderCode("unknown"));
        assertNull(UserUiModel.toGenderCode(null));

        assertEquals("Nam", UserUiModel.toGenderLabel("MALE"));
        assertEquals("Nữ", UserUiModel.toGenderLabel("FEMALE"));
        assertEquals("Khác", UserUiModel.toGenderLabel("OTHER"));
        assertEquals("Khác", UserUiModel.toGenderLabel(null));
    }

    @Test
    void formatTimeShortHandlesTodaySameYearAndOlderYear() {
        LocalDate today = LocalDate.of(2026, 12, 3);
        assertEquals("09:30", UserUiModel.formatTimeShort("2026-12-03T09:30:00+07:00", today));
        assertEquals("28/11", UserUiModel.formatTimeShort("2026-11-28T21:15:00+07:00", today));
        assertEquals("05/01/2025", UserUiModel.formatTimeShort("2025-01-05T08:00:00+07:00", today));
        assertEquals("", UserUiModel.formatTimeShort(null, today));
        assertEquals("", UserUiModel.formatTimeShort("invalid", today));
    }

    @Test
    void initialsAndAvatarColorAreDeterministic() {
        assertEquals("TM", UserUiModel.initials("Trần Nguyễn Tuấn Minh"));
        assertEquals("AN", UserUiModel.initials("an"));
        assertEquals("?", UserUiModel.initials("  "));

        String c1 = UserUiModel.avatarColor("Lưu Chí Hải");
        String c2 = UserUiModel.avatarColor("Lưu Chí Hải");
        assertEquals(c1, c2);
        assertTrue(c1.startsWith("#"));
    }
}
