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
  Đăng nhập từ `Admin.jar` (`clientType = "ADMIN"`) chỉ ghi `login_history`, không ghi `OPEN_APP` (07/12/2026).
- **Khóa giao dịch `pg_advisory_xact_lock(-1::bigint)`:** Khi cập nhật trạng thái/vai trò Admin, Server lấy advisory lock toàn cục để tránh 2 Admin đồng thời khóa lẫn nhau khiến hệ thống không còn Admin `ACTIVE`.

### C. Thuật toán băm mật khẩu (`BCrypt` vs `Argon2id` / `PBKDF2`)
| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **`BCrypt` (`org.mindrot:jbcrypt 0.4`)** | Thư viện Java thuần gọn nhẹ, không kéo thêm dependency phụ hay thư viện native/JNA nên đóng gói 3 Fat JAR ([ADR-004](ADR-004-three-jar-packaging-and-config-split.md)) chạy ổn định trên mọi HĐH; tự nhúng salt + cost vào 1 chuỗi 60 ký tự vừa cột `password_hash VARCHAR(255)`; đủ an toàn cho quy mô đồ án desktop. | Tốn ít RAM hơn Argon2 (kháng GPU/ASIC kém hơn ở quy mô hệ thống lớn) và chỉ xét 72 byte đầu của mật khẩu UTF-8. |
| **`Argon2id` (`argon2-jvm` / `bouncycastle` / Spring Security Crypto)** | Chuẩn băm mật khẩu mạnh nhất hiện nay (memory-hard, chống cả GPU lẫn ASIC). | Java 21 chuẩn chưa tích hợp sẵn; `argon2-jvm` phụ thuộc C native/JNA theo từng HĐH, `bouncycastle` nặng và có chữ ký JAR dễ vướng `maven-shade-plugin`, còn Spring Crypto vi phạm ràng buộc không dùng hệ sinh thái Spring. |
| **`PBKDF2WithHmacSHA256` (JDK chuẩn)** | Có sẵn trong `javax.crypto`, không cần thêm thư viện ngoài. | Không tối ưu chống GPU/ASIC bằng Argon2id và ít phổ biến hơn BCrypt trong bài toán xác thực hiện đại; phải tự chuẩn hóa định dạng lưu salt + số vòng lặp. |

## 3. Quyết định & Lý do lựa chọn (Decision & Rationale)

- Băm toàn bộ mật khẩu bằng **BCrypt (`jBCrypt 0.4`)** vì thuần Java, không phụ thuộc thư viện native/JNA khi đóng gói Fat JAR và không kéo thêm framework ngoài; tuyệt đối không lưu hoặc trả `password_hash` ra Client.
- Bổ sung **`AdminLoginDialog`** yêu cầu đăng nhập tài khoản `role = 'ADMIN'` và `status = 'ACTIVE'`.
- Áp dụng **UUID `session_id` idempotency** cho `OPEN_APP` và **`pg_advisory_xact_lock(-1::bigint)`** cho mọi thao tác khóa/xóa/hạ quyền Admin.

## 4. Hệ quả & Ràng buộc (Consequences)

- Mọi request `ADMIN_*` tới `Dispatcher` phải kiểm tra session đang đăng nhập có `role == ADMIN`, nếu không trả `ERROR`.
- Quên mật khẩu và đăng nhập chỉ chấp nhận tài khoản `status = 'ACTIVE'`; tài khoản `DELETED` là trạng thái kết thúc, chỉ giữ để bảo toàn lịch sử.
- Cô lập logic băm và kiểm tra mật khẩu vào lớp `PasswordUtil` dùng chung, giữ `users.password_hash VARCHAR(255)` để có thể chuyển sang `Argon2id` về sau mà không phải sửa schema CSDL hay các tầng Service.
