package shared.dto;

/**
 * Số liệu thống kê theo từng tháng (1..12) cho biểu đồ cột 12 tháng của Admin.
 */
public record MonthCountDTO(
        int month,
        int count
) {
}
