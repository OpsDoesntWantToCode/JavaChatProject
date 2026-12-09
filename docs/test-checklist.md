# MA TRẬN KIỂM THỬ & NGHIỆM THU MỐC 80% — JAVA CHAT SYSTEM

> Ánh xạ 1:1 toàn bộ yêu cầu nghiệp vụ trong [final-project.pdf](final-project.pdf) và tiêu chí đóng gói nộp bài Phiên bản 2 (80%).

---

## 1. Kiểm thử Tự động (Tầng 1 — `mvn test` & SQL)

- [x] `script/database.sql` chạy sạch 1 lần trên database rỗng tạo đủ 13 bảng.
- [ ] `script/tests/email-uniqueness.sql` và `script/tests/schema-smoke.sql` PASS 100%. *(email-uniqueness PASS 25/25; schema-smoke chờ tên DB chuẩn)*
- [x] `PasswordUtilTest`: BCrypt hash và verify đúng/sai mật khẩu.
- [x] `GroupCryptoServiceTest`: AES-GCM round-trip thành công; mỗi tin sinh IV 12-byte khác nhau; sai KEK/DEK giải mã lỗi.
- [x] `AdminUserServiceTest`: `pg_advisory_xact_lock(-1)` chặn khóa/xóa Admin `ACTIVE` cuối cùng.
- [x] `DirectChatServiceTest`: Watermark `conversation_clears` và `message_hidden` chỉ ẩn phía người xóa; bên đối thoại vẫn còn nguyên.
- [x] `FriendServiceTest`: Block xóa quan hệ bạn bè, hủy lời mời `PENDING`, ẩn kết quả tìm kiếm và chặn gửi kết bạn lại.
- [ ] `AdminStatsServiceTest`: FOF loại trừ bản thân và bạn trực tiếp; biểu đồ 12 tháng trả đủ 12 tháng (có tháng `0`); `OPEN_APP` không bị đếm trùng khi cùng `session_id`.

---

## 2. Kiểm thử Tích hợp Phân hệ Người dùng (Tầng 2 — 12 Nhóm Chức năng)

| Mã đề | Chức năng kiểm tra | Kịch bản kiểm thử thực tế | Kết quả |
| :---: | :--- | :--- | :---: |
| **U1** | Đăng ký tài khoản | Đăng ký 7 trường hợp lệ -> vào DB; thử trùng username/email `ACTIVE` -> báo lỗi rõ ràng | [x] |
| **U2** | Cập nhật thông tin | Đổi họ tên, địa chỉ, ngày sinh, giới tính -> đăng nhập lại vẫn giữ giá trị mới | [x] |
| **U3** | Khởi tạo lại mật khẩu | Nhập email tài khoản `ACTIVE` -> nhận mật khẩu ngẫu nhiên qua email -> đăng nhập thành công *(E2E LocalSmtpStubServer)* | [x] |
| **U4** | Cập nhật mật khẩu | Nhập sai mật khẩu cũ -> bị từ chối; nhập đúng -> đăng nhập bằng mật khẩu mới thành công | [x] |
| **U5** | Đăng nhập | Đăng nhập đúng -> vào Workspace; sai mật khẩu hoặc tài khoản `LOCKED`/`DELETED` -> bị chặn | [x] |
| **U6** | Bạn bè & Block | Lọc theo tên, xem Online/Offline, gửi lời mời, hủy kết bạn, Block -> người bị Block không tìm thấy & không gửi lại được | [x] |
| **U7** | Yêu cầu kết bạn | Lọc theo tên, Đồng ý -> xuất hiện ở danh sách bạn bè; Từ chối -> biến mất | [x] |
| **U8** | Bạn bè đang Online | Lọc theo tên, bấm Chat ngay -> mở khung chat; bấm Tạo nhóm -> mở dialog tạo nhóm | [x] |
| **U9** | Tìm người hệ thống | Tìm theo username/tên (không thấy người đã block mình), bấm Chat hoặc Tạo group | [x] |
| **U10** | Báo cáo Spam | Gửi báo cáo spam kèm lý do -> xuất hiện ngay trong bảng Báo cáo Spam phía Admin | [x] |
| **U11** | Chat 1-1 & LLM | Realtime khi 2 bên online; Offline vẫn nhận khi online lại; xóa toàn bộ/lẻ dòng 1 phía; tìm kiếm 1 người & toàn cục nhảy đúng đoạn chat; gọi LLM gợi ý và áp dụng vào ô chat *(E2E LocalLlmStubServer)* | [x] |
| **U12** | Nhóm chat & Mã hóa | Tạo nhóm (≥ 1 username); đổi tên; thêm thành viên; gán Admin; xóa thành viên (chỉ Admin xóa được); chat nhóm mã hóa AES-GCM (kiểm tra DB thấy ciphertext + IV) | [x] |

---

## 3. Kiểm thử Tích hợp Phân hệ Quản trị (Tầng 2 — 9 Nhóm Chức năng)

| Mã đề | Chức năng kiểm tra | Kịch bản kiểm thử thực tế | Kết quả |
| :---: | :--- | :--- | :---: |
| **A1** | Quản lý người dùng | Lọc tên/username/trạng thái; sắp xếp tên/ngày tạo; Thêm/Sửa/Xóa mềm; Khóa/Mở khóa; Cập nhật mật khẩu; Xem lịch sử đăng nhập; Xem danh sách bạn bè | [x] |
| **A2** | Lịch sử đăng nhập | Xem danh sách đăng nhập toàn hệ thống mới nhất trước | [x] |
| **A3** | Quản lý nhóm chat | Sắp xếp tên/ngày tạo; lọc tên; xem thành viên 1 nhóm & danh sách admin 1 nhóm | [x] |
| **A4** | Báo cáo Spam | Sắp xếp thời gian/username; lọc thời gian/username; bấm Khóa tài khoản -> User đang online bị văng phiên ngay | [x] |
| **A5** | Người đăng ký mới | Chọn khoảng thời gian -> lọc tên, sắp xếp tên/ngày tạo | [x] |
| **A6** | Biểu đồ đăng ký | Chọn năm -> vẽ `BarChart` đủ 12 tháng khớp DB | [x] |
| **A7** | Bạn bè & FOF | Sắp xếp tên/ngày tạo; lọc tên; lọc số bạn trực tiếp (`=`, `<`, `>`); kiểm tra số liệu bạn trực tiếp và bạn của bạn (FOF) | [x] |
| **A8** | Người dùng hoạt động | Chọn khoảng thời gian -> hiển thị đúng lượt mở app, số người chat, số nhóm chat; lọc `=`, `<`, `>` | [x] |
| **A9** | Biểu đồ hoạt động | Chọn năm -> vẽ `BarChart` 12 tháng đếm `DISTINCT user_id` mở ứng dụng | [x] |

---

## 4. Kiểm thử Đóng gói Độc lập (Tầng 3 — Clean-Room `release/`)

- [ ] Copy thư mục `release/` ra vị trí riêng ngoài repository (không có `src/`).
- [ ] Sửa thử `server.port` trong `server.properties` và `client.properties` (không build lại JAR).
- [ ] Chạy `Server.jar`, `Admin.jar`, `User.jar` bằng `.bat` hoặc `java -jar` -> kết nối và hoạt động bình thường.
- [ ] Kiểm tra cấu trúc nén nộp bài: `src/`, `release/`, `script/database.sql`, `git/`, `BaoCao.pdf`, Báo cáo tự đánh giá.
