package user.presentation;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import shared.dto.DirectConversationSummaryDTO;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.FriendRequestDTO;
import shared.dto.UserDTO;

/**
 * Các mô hình dữ liệu và hàm chuyển đổi thuần Java cho phân hệ User Client.
 * Tuyệt đối không nhập thư viện JavaFX để có thể kiểm thử đơn vị độc lập.
 */
public final class UserUiModel {
    public static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final DateTimeFormatter TIME_HM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_DM = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter DATE_DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    public record AvatarTone(String bgHex, String fgHex) {
    }

    private static final AvatarTone[] PASTEL_AVATAR_TONES = {
            new AvatarTone("#D9EAE1", "#22573D"),
            new AvatarTone("#F3E1E6", "#7F3349"),
            new AvatarTone("#E3E7F7", "#344485"),
            new AvatarTone("#F2E8D8", "#785328"),
            new AvatarTone("#E6E1F4", "#4B3A82"),
            new AvatarTone("#DCEEF2", "#235D6B")
    };

    private static final AvatarTone[] DARK_AVATAR_TONES = {
            new AvatarTone("#153E32", "#6EE7B7"),
            new AvatarTone("#4C1D2E", "#FDA4AF"),
            new AvatarTone("#1E3A5F", "#93C5FD"),
            new AvatarTone("#423215", "#FCD34D"),
            new AvatarTone("#2E1F54", "#C4B5FD"),
            new AvatarTone("#153A45", "#67E8F9")
    };

    private UserUiModel() {
    }

    public record ConversationKey(boolean group, long id) {
        public static ConversationKey direct(long partnerId) {
            return new ConversationKey(false, partnerId);
        }

        public static ConversationKey group(long groupId) {
            return new ConversationKey(true, groupId);
        }
    }

    public record ConversationSummary(
            ConversationKey key,
            String title,
            String snippet,
            String lastTimeIso,
            boolean encrypted,
            int unreadCount,
            boolean online,
            UserDTO partner,
            GroupDTO group
    ) {
        public static ConversationSummary fromDirect(DirectConversationSummaryDTO dm) {
            UserDTO p = dm.partner();
            String snippet = dm.lastMessage() != null ? RichMessageCodec.toPreviewText(dm.lastMessage().content()) : "";
            String timeIso = dm.lastMessage() != null ? dm.lastMessage().createdAtIso() : p.lastSeenAtIso();
            return new ConversationSummary(
                    ConversationKey.direct(p.id()),
                    p.fullName() != null && !p.fullName().isBlank() ? p.fullName() : "@" + p.username(),
                    snippet,
                    timeIso,
                    false,
                    dm.unreadCount(),
                    p.online(),
                    p,
                    null
            );
        }

        public static ConversationSummary fromGroup(GroupDTO g, String snippet, String lastTimeIso, int unreadCount) {
            String preview = snippet != null ? RichMessageCodec.toPreviewText(snippet) : null;
            return new ConversationSummary(
                    ConversationKey.group(g.id()),
                    g.groupName(),
                    preview != null ? preview : (g.encrypted() ? "Mã hóa AES-GCM · " + g.memberCount() + " thành viên"
                            : g.memberCount() + " thành viên"),
                    lastTimeIso != null ? lastTimeIso : g.createdAtIso(),
                    g.encrypted(),
                    unreadCount,
                    true,
                    null,
                    g
            );
        }

        public String avatarColor() {
            return UserUiModel.avatarColor(title);
        }

        public String initials() {
            return UserUiModel.initials(title);
        }
    }

    public record GroupDetailResult(GroupDTO group, List<GroupMemberDTO> members) {
    }

    public record FriendRespondResult(FriendRequestDTO request, boolean friendshipCreated) {
    }

    public record GroupLeaveResult(long groupId, boolean left, Long promotedAdminUserId) {
    }

    public static String toGenderCode(String uiLabel) {
        if (uiLabel == null) {
            return null;
        }
        return switch (uiLabel.trim().toLowerCase(Locale.ROOT)) {
            case "nam", "male" -> "MALE";
            case "nữ", "nu", "female" -> "FEMALE";
            case "khác", "khac", "other" -> "OTHER";
            default -> null;
        };
    }

    public static String toGenderLabel(String code) {
        if (code == null) {
            return "Khác";
        }
        return switch (code.trim().toUpperCase(Locale.ROOT)) {
            case "MALE" -> "Nam";
            case "FEMALE" -> "Nữ";
            default -> "Khác";
        };
    }

    public static String formatTimeShort(String iso) {
        return formatTimeShort(iso, LocalDate.now(VIETNAM_ZONE));
    }

    static String formatTimeShort(String iso, LocalDate today) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        try {
            OffsetDateTime odt = OffsetDateTime.parse(iso).atZoneSameInstant(VIETNAM_ZONE).toOffsetDateTime();
            LocalDate date = odt.toLocalDate();
            if (date.equals(today)) {
                return TIME_HM.format(odt);
            }
            if (date.getYear() == today.getYear()) {
                return DATE_DM.format(odt);
            }
            return DATE_DMY.format(odt);
        } catch (Exception ex) {
            return "";
        }
    }

    public static String formatMessageTime(String iso) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        try {
            OffsetDateTime odt = OffsetDateTime.parse(iso).atZoneSameInstant(VIETNAM_ZONE).toOffsetDateTime();
            return TIME_HM.format(odt);
        } catch (Exception ex) {
            return "";
        }
    }

    public static String formatDateSeparator(String iso) {
        return formatDateSeparator(iso, LocalDate.now(VIETNAM_ZONE));
    }

    static String formatDateSeparator(String iso, LocalDate today) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        try {
            OffsetDateTime odt = OffsetDateTime.parse(iso).atZoneSameInstant(VIETNAM_ZONE).toOffsetDateTime();
            LocalDate date = odt.toLocalDate();
            String formatted = DATE_DMY.format(odt);
            if (date.equals(today)) {
                return "Hôm nay, " + formatted;
            }
            if (date.equals(today.minusDays(1))) {
                return "Hôm qua, " + formatted;
            }
            return formatted;
        } catch (Exception ex) {
            return "";
        }
    }

    public static Instant parseInstantOrEpoch(String iso) {
        if (iso == null || iso.isBlank()) {
            return Instant.EPOCH;
        }
        try {
            return OffsetDateTime.parse(iso).toInstant();
        } catch (Exception ex) {
            return Instant.EPOCH;
        }
    }

    public static AvatarTone avatarTone(String nameOrUsername) {
        return avatarTone(nameOrUsername, false);
    }

    public static AvatarTone avatarTone(String nameOrUsername, boolean darkMode) {
        AvatarTone[] palette = darkMode ? DARK_AVATAR_TONES : PASTEL_AVATAR_TONES;
        if (nameOrUsername == null || nameOrUsername.isBlank()) {
            return palette[0];
        }
        int idx = Math.floorMod(nameOrUsername.trim().toLowerCase(Locale.ROOT).hashCode(), palette.length);
        return palette[idx];
    }

    public static String avatarColor(String nameOrUsername) {
        return avatarTone(nameOrUsername).bgHex();
    }

    public static String initials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "?";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            String p = parts[0];
            return p.substring(0, Math.min(2, p.length())).toUpperCase(Locale.ROOT);
        }
        String first = parts[parts.length - 2];
        String last = parts[parts.length - 1];
        return (first.substring(0, 1) + last.substring(0, 1)).toUpperCase(Locale.ROOT);
    }
}
