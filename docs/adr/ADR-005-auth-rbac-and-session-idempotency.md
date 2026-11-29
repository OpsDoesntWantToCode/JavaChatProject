# ADR-005: Xác thực BCrypt, Admin Login, `OPEN_APP` UUID & Advisory Lock

- **Trạng thái:** Accepted
- **Ngày chốt:** 23/10/2026 (CSDL & Advisory Lock) — Cập nhật 29/11/2026 (bổ sung `AdminLoginDialog`)
- **Người chốt:** Lưu Chí Hải, Trần Nguyễn Tuấn Minh

## 1. Bối cảnh (Context)

Hệ thống cần: (1) lưu mật khẩu an toàn; (2) phân tách quyền truy cập giữa User thường và Admin; (3) thống kê chính xác lượt mở ứng dụng (`OPEN_APP`) và biểu đồ người dùng hoạt động theo tháng mà không bị đếm trùng khi Socket reconnect; (4) ngăn chặn tình huống khóa hoặc xóa mất tài khoản Admin hoạt động cuối cùng.

## 2. Các phương án đã cân nhắc (Considered Options)

### A. Đăng nhập phân hệ Admin
| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **Thêm `AdminLoginDialog` xác thực `role = 'ADMIN'` qua Server** | Chặn truy cập trái phép mọi gói tin `ADMIN_*` ở Server; tận dụng bảng `users` (`role='ADMIN'`) và `login_history`; đồng bộ luồng `AUTH_LOGIN` với User. | Thêm một hộp thoại đăng nhập nhỏ trước khi vào [AdminMainView.java](../../src/admin/AdminMainView.java). |
| **Mở thẳng `AdminMainView` không đăng nhập (như bản xem trước Mốc 20%)** | Demo nhanh hơn 1 bước. | Lỗ hổng bảo mật nghiêm trọng: bất kỳ ai kết nối được cổng TCP đều có thể khóa/xóa tài khoản và xem toàn bộ dữ liệu. |
| **Khóa tĩnh `admin.secret` trong file cấu hình** | Không cần tài khoản DB. | Không phân biệt được Admin nào thao tác; không tận dụng cột `users.role`. |

### B. Chống trùng `OPEN_APP` & Bảo vệ Admin cuối cùng
- **Khóa phiên `session_id` (UUID v4):** Client sinh 1 `UUID` duy nhất khi mở ứng dụng và giữ nguyên khi reconnect; Server chèn `activity_logs` với `ON CONFLICT (session_id) DO NOTHING` thay vì đếm mỗi lần Socket kết nối lại.
- **Khóa giao dịch `pg_advisory_xact_lock(-1::bigint)`:** Khi cập nhật trạng thái/vai trò Admin, Server lấy advisory lock toàn cục để tránh 2 Admin đồng thời khóa lẫn nhau khiến hệ thống không còn Admin `ACTIVE`.

## 3. Quyết định & Lý do lựa chọn (Decision & Rationale)

- Băm toàn bộ mật khẩu bằng **BCrypt (`jBCrypt 0.4`)**, tuyệt đối không lưu hoặc trả `password_hash` ra Client.
- Bổ sung **`AdminLoginDialog`** yêu cầu đăng nhập tài khoản `role = 'ADMIN'` và `status = 'ACTIVE'`.
- Áp dụng **UUID `session_id` idempotency** cho `OPEN_APP` và **`pg_advisory_xact_lock(-1::bigint)`** cho mọi thao tác khóa/xóa/hạ quyền Admin.

## 4. Hệ quả & Ràng buộc (Consequences)

- Mọi request `ADMIN_*` tới `Dispatcher` phải kiểm tra session đang đăng nhập có `role == ADMIN`, nếu không trả `ERROR`.
- Quên mật khẩu và đăng nhập chỉ chấp nhận tài khoản `status = 'ACTIVE'`; tài khoản `DELETED` là trạng thái kết thúc, chỉ giữ để bảo toàn lịch sử.
