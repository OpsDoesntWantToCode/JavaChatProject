# ADR-003: Cơ sở dữ liệu PostgreSQL Local & pgJDBC PreparedStatement

- **Trạng thái:** Accepted
- **Ngày chốt:** 22/10/2026
- **Người chốt:** Lưu Chí Hải, Trần Nguyễn Tuấn Minh

## 1. Bối cảnh (Context)

Hệ thống cần lưu trữ bền vững 13 thực thể (người dùng, lịch sử đăng nhập, nhật ký mở app, bạn bè, block, tin nhắn 1-1, xóa lịch sử, nhóm chat, tin nhắn nhóm, báo cáo spam), có thể tái tạo sạch từ 1 file `script/database.sql` khi nộp bài và chấm điểm trên máy khác.

## 2. Các phương án đã cân nhắc (Considered Options)

| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **PostgreSQL 16+ Local + pgJDBC (`PreparedStatement` thuần)** | Kiểm soát chặt chẽ SQL, hỗ trợ mạnh CTE đệ quy/2 bậc (Friend-of-Friends), `generate_series` (biểu đồ 12 tháng), Partial Unique Index (`uq_users_email_not_deleted`), `pg_advisory_xact_lock`, và Trigger; không phụ thuộc Internet hay dịch vụ cloud bên ngoài. | Phải viết tay SQL và ánh xạ `ResultSet` trong tầng DAO; cần cài PostgreSQL cục bộ. |
| **Supabase / PostgreSQL Cloud** | Không cần cài DB trên máy. | Phụ thuộc mạng Internet, dễ gặp rủi ro hết hạn/gián đoạn lúc chấm bài, lộ URL/key nếu cấu hình thiếu cẩn thận. |
| **Hibernate / JPA / Spring Data** | Giảm code ánh xạ CRUD cơ bản. | Quá nặng so với đồ án Java thuần; khó tối ưu các truy vấn thống kê phức tạp (FOF, watermark, advisory lock) và bị cấm trong stack dự án. |

## 3. Quyết định & Lý do lựa chọn (Decision & Rationale)

- Chọn **PostgreSQL 16+ chạy cục bộ** và kết nối từ Server qua **pgJDBC 42.7.4** với **100% `PreparedStatement` tham số hóa (`?`)**.
- Toàn bộ truy vấn SQL nằm gọn trong tầng **DAO** (`src/server/dao/`), tuân thủ luồng một chiều: `ClientHandler -> Dispatcher -> Service -> DAO`.

## 4. Hệ quả & Ràng buộc (Consequences)

- Tuyệt đối không nối chuỗi SQL; mọi `Connection`, `PreparedStatement`, `ResultSet` phải dùng `try-with-resources`.
- Các thao tác đa bảng (`ACCEPT` bạn bè, `BLOCK` người dùng, bảo vệ Admin cuối) phải chạy trong Transaction tường minh (`setAutoCommit(false)` / `commit()` / `rollback()`).
- Tệp `script/database.sql` chỉ chứa DDL sạch để khởi tạo từ database rỗng; dữ liệu mẫu phát triển phải tách sang file riêng (`script/seed_demo.sql`).
