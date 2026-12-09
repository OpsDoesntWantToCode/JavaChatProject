package admin.presentation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import shared.dto.UserDTO;

/** Dòng bảng người dùng của Admin (view-model, không phải DTO); không chứa mật khẩu. */
public record UserRow(long id, String username, String fullName, String address,
        LocalDate dob, Gender gender, String email, Status status, Role role, boolean online,
        OffsetDateTime createdAt) {
    public enum Status {
        ACTIVE("Hoạt động"), LOCKED("Đã khóa"), DELETED("Đã xóa");
        private final String label;
        Status(String label) { this.label = label; }
        public String label() { return label; }
        @Override public String toString() { return label; }
    }

    public enum Role { USER, ADMIN }

    public enum Gender {
        MALE("Nam"), FEMALE("Nữ"), OTHER("Khác");
        private final String label;
        Gender(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    static UserRow from(UserDTO dto) {
        if (dto == null) {
            throw AdminFormat.invalid();
        }
        return new UserRow(dto.id(), dto.username(),
                dto.fullName() == null ? "" : dto.fullName(), dto.address(),
                AdminFormat.parseDate(dto.dobIso()), gender(dto.gender()),
                dto.email() == null ? "" : dto.email(),
                parse(Status.class, dto.status()), parse(Role.class, dto.role()), dto.online(),
                AdminFormat.parseTime(dto.createdAtIso()));
    }

    private static Gender gender(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Gender.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static <E extends Enum<E>> E parse(Class<E> type, String value) {
        if (value == null) {
            throw AdminFormat.invalid();
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException ex) {
            throw AdminFormat.invalid();
        }
    }
}
