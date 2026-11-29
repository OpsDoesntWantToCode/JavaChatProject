# ADR-004: Tách 3 JAR (`Server`, `Admin`, `User`) & Tách Cấu hình Bí mật

- **Trạng thái:** Accepted
- **Ngày chốt:** 29/11/2026
- **Người chốt:** Lưu Chí Hải, Trần Nguyễn Tuấn Minh

## 1. Bối cảnh (Context)

Đề bài yêu cầu thư mục `release/` chứa *"ít nhất 2 tập tin jar (quản lý, người dùng) và 1 tập tin cấu hình (lưu thông tin kết nối cơ sở dữ liệu, chỉ cần sửa thông tin trong file là chạy được jar)"*. Đồng thời hệ thống dùng kiến trúc Client–Server qua TCP Socket.

## 2. Các phương án đã cân nhắc (Considered Options)

| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **3 JAR (`Server.jar`, `Admin.jar`, `User.jar`) + `server.properties` + `client.properties`** | Đúng kiến trúc Client–Server TCP Socket; bảo mật tuyệt đối (mật khẩu PostgreSQL, SMTP, LLM key, KEK chỉ nằm ở `server.properties` trên Server, không lộ vào `Admin.jar`/`User.jar`); thỏa mãn yêu cầu *"ít nhất 2 tập tin jar"* và cho phép đổi thông số môi trường qua file `.properties` không cần build lại. | Khi chạy hệ thống cần khởi chạy `Server.jar` trước rồi mới mở `Admin.jar`/`User.jar` (khắc phục bằng script `.bat` chạy nhanh). |
| **Chỉ 2 JAR (`Admin.jar`, `User.jar`) nối thẳng PostgreSQL** | Đúng sát 2 file JAR. | Phá vỡ kiến trúc TCP Socket (không thể chat realtime và push trạng thái giữa các client), làm lộ mật khẩu DB trong file cấu hình phía User. |
| **Nhúng TCP Server vào bên trong `Admin.jar`** | Chỉ cần 2 file JAR mà vẫn có TCP Socket. | Nếu Admin đóng cửa sổ thì toàn bộ người dùng mất kết nối Server; vi phạm ranh giới tách `javafx.*` khỏi `server/`. |

## 3. Quyết định & Lý do lựa chọn (Decision & Rationale)

- Chọn phát hành **3 JAR độc lập** trong `release/`: `Server.jar`, `Admin.jar`, `User.jar`.
- Tách làm **2 tệp cấu hình**:
  - `server.properties` (tạo từ [server.properties.example](../../server.properties.example)): cấu hình cổng TCP, PostgreSQL, SMTP, LLM API, KEK — chỉ Server đọc.
  - `client.properties` (tạo từ `client.properties.example`): cấu hình `server.host`, `server.port`, `connect.timeout.ms` — chỉ `Admin.jar` và `User.jar` đọc.
- Cung cấp thêm `run-server.bat`, `run-admin.bat`, `run-user.bat` trong `release/` để thuận tiện khi demo và chấm bài trên Windows.

## 4. Hệ quả & Ràng buộc (Consequences)

- Tuyệt đối không commit `server.properties`, `client.properties` thật hoặc file `.jar` lên Git (kiểm soát qua `.gitignore`).
- Mọi thay đổi IP/Port Server hoặc thông số PostgreSQL khi chấm bài đều thực hiện ngoài JAR thông qua hai file `.properties`, không cần biên dịch lại mã nguồn.
