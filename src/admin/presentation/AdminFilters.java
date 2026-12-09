package admin.presentation;

import java.util.Locale;

/** Lọc chuỗi và số chạy ở client cho các bảng Admin. */
final class AdminFilters {
    private AdminFilters() {
    }

    static String blankToNull(String text) {
        if (text == null) {
            return null;
        }
        String stripped = text.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    static boolean contains(String value, String query) {
        String needle = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) {
            return true;
        }
        return (value == null ? "" : value).toLowerCase(Locale.ROOT).contains(needle);
    }

    static Long threshold(String text, String invalidMessage) {
        String stripped = text == null ? "" : text.strip();
        if (stripped.isEmpty()) {
            return null;
        }
        if (!stripped.matches("[0-9]+")) {
            throw new IllegalArgumentException(invalidMessage);
        }
        try {
            return Long.parseLong(stripped);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Số lượng quá lớn. Hãy nhập số nguyên không âm nhỏ hơn.");
        }
    }

    static boolean compare(long value, String op, Long threshold) {
        if (threshold == null) {
            return true;
        }
        if (op == null) {
            throw new IllegalArgumentException("Chọn toán tử =, < hoặc >.");
        }
        return switch (op) {
            case "=" -> value == threshold;
            case "<" -> value < threshold;
            case ">" -> value > threshold;
            default -> throw new IllegalArgumentException("Chọn toán tử =, < hoặc >.");
        };
    }
}
