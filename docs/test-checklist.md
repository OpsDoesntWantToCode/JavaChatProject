# MA TRẬN KIỂM THỬ & NGHIỆM THU MỐC 80% — JAVA CHAT SYSTEM

> Ánh xạ 1:1 toàn bộ yêu cầu nghiệp vụ trong [final-project.pdf](final-project.pdf), tính năng làm thêm `X1–X15` và tiêu chí đóng gói nộp bài Phiên bản 2 (80%).  
> Chi tiết bằng chứng từng test case & ảnh PNG xem tại [verification-report.md](verification-report.md).

---

## 1. Kiểm thử Tự động (Tầng 1 — `mvn test` & SQL)

- [x] `script/database.sql` chạy sạch 1 lần trên database rỗng tạo đủ 13 bảng.
- [x] `script/tests/email-uniqueness.sql` và `script/tests/schema-smoke.sql` PASS 100% trên DB tạm `java_chat_email_test_<12 hex>`.
- [x] `PasswordUtilTest` (5/5): BCrypt hash và verify đúng/sai mật khẩu; sinh mật khẩu ngẫu nhiên `SecureRandom` dùng chung cho khởi tạo lại mật khẩu (User U3, Admin 1.5).
- [x] `GroupCryptoServiceTest` (1/1): AES-GCM round-trip thành công; mỗi tin sinh IV 12-byte khác nhau; sai KEK/DEK giải mã lỗi.
- [x] `AdminUserServiceTest` (19/19 trên `java_chat_test`): `pg_advisory_xact_lock(-1)` chặn khóa/xóa Admin `ACTIVE` cuối cùng; Admin khởi tạo lại mật khẩu ngẫu nhiên gửi đúng email, gửi lỗi thì rollback giữ mật khẩu cũ, chặn tài khoản đã xóa, báo lỗi khi chưa cấu hình SMTP.
- [x] `DirectChatServiceTest` (2/2 trên `java_chat_test`): Watermark `conversation_clears` và `message_hidden` chỉ ẩn phía người xóa; bên đối thoại vẫn còn nguyên.
- [x] `FriendServiceTest` (2/2 trên `java_chat_test`): Block xóa quan hệ bạn bè, hủy lời mời `PENDING` (`REJECTED`), ẩn kết quả tìm kiếm và chặn gửi kết bạn lại.
- [x] `AdminStatsServiceTest` (14/14) & `AdminStatsHandlersDbTest` (4/4) trên `java_chat_test`: báo cáo spam trả email người bị báo cáo cho Admin; FOF loại trừ bản thân và bạn trực tiếp; biểu đồ 12 tháng trả đủ 12 tháng (có tháng `0`); `OPEN_APP` không bị đếm trùng khi cùng `session_id`.
- [x] `AuthServiceTest` (4/4) & `GroupServiceTest` (2/2) trên `java_chat_test` + toàn bộ unit/UI test khác (tổng **170/170 PASS** ngày 16/12/2026).

---

## 2. Kiểm thử Tích hợp Phân hệ Người dùng (Tầng 2 — 12 Nhóm Chức năng)

| Mã đề | Chức năng kiểm tra | Kịch bản kiểm thử thực tế | Kết quả |
| :---: | :--- | :--- | :---: |
| **U1** | Đăng ký tài khoản | Đăng ký 7 trường hợp lệ -> vào DB; thử trùng username/email `ACTIVE` -> báo lỗi rõ ràng | [x] |
| **U2** | Cập nhật thông tin | Đổi họ tên, địa chỉ, ngày sinh, giới tính -> đăng nhập lại vẫn giữ giá trị mới | [x] |
| **U3** | Khởi tạo lại mật khẩu | Vòng khép kín SMTP loopback (`LocalSmtpLoopback`) PASS; gửi 1 email thật qua Gmail SMTP (`RealProvidersE2ETest`) PASS — **đã xác nhận ảnh chụp hộp thư Gmail nhận email tiếng Việt UTF-8 ngày 16/12/2026** | [x] |
| **U4** | Cập nhật mật khẩu | Nhập sai mật khẩu cũ -> bị từ chối; nhập đúng -> đăng nhập bằng mật khẩu mới thành công | [x] |
| **U5** | Đăng nhập | Đăng nhập đúng -> vào Workspace; sai mật khẩu hoặc tài khoản `LOCKED`/`DELETED` -> bị chặn | [x] |
| **U6** | Bạn bè & Block | Lọc theo tên, xem Online/Offline, gửi lời mời, hủy kết bạn, Block -> người bị Block không tìm thấy & không gửi lại được | [x] |
| **U7** | Yêu cầu kết bạn | Lọc theo tên, Đồng ý -> xuất hiện ở danh sách bạn bè; Từ chối -> biến mất | [x] |
| **U8** | Bạn bè đang Online | Lọc theo tên, bấm Chat ngay -> mở khung chat; bấm Tạo nhóm -> mở dialog tạo nhóm | [x] |
| **U9** | Tìm người hệ thống | Tìm theo username/tên (không thấy người đã block mình), bấm Chat hoặc Tạo group | [x] |
| **U10** | Báo cáo Spam | Gửi báo cáo spam kèm lý do (chặn chưa chat/tự báo cáo/trùng) -> xuất hiện ngay trong bảng Báo cáo Spam phía Admin | [x] |
| **U11** | Chat 1-1 & LLM | Realtime khi 2 bên online; Offline vẫn nhận khi online lại; xóa toàn bộ/lẻ dòng 1 phía; tìm kiếm 1 người & toàn cục nhảy đúng đoạn chat; gọi LLM thật `gemini-3.5-flash-lite` (`RealProvidersE2ETest`) | [x] |
| **U12** | Nhóm chat & Mã hóa | Tạo nhóm (≥ 1 username); đổi tên; thêm thành viên; gán Admin; xóa thành viên (chỉ Admin xóa được); chat nhóm mã hóa AES-GCM (DB lưu ciphertext + IV 16 ký tự khác nhau mỗi tin) | [x] |

---

## 3. Kiểm thử Tích hợp Phân hệ Quản trị (Tầng 2 — 9 Nhóm Chức năng)

| Mã đề | Chức năng kiểm tra | Kịch bản kiểm thử thực tế | Kết quả |
| :---: | :--- | :--- | :---: |
| **A1** | Quản lý người dùng | Lọc tên/username/trạng thái; sắp xếp tên/ngày tạo; Thêm/Sửa/Xóa mềm; Khóa/Mở khóa; Cập nhật mật khẩu; **Khởi tạo lại mật khẩu ngẫu nhiên gửi email** (User online bị đăng xuất, mật khẩu trong email đăng nhập được); Xem lịch sử đăng nhập; Xem danh sách bạn bè | [x] |
| **A2** | Lịch sử đăng nhập | Xem danh sách đăng nhập toàn hệ thống mới nhất trước | [x] |
| **A3** | Quản lý nhóm chat | Sắp xếp tên/ngày tạo; lọc tên; xem thành viên 1 nhóm & danh sách admin 1 nhóm | [x] |
| **A4** | Báo cáo Spam | Sắp xếp thời gian/username; lọc thời gian/username/**email**; bấm Khóa tài khoản -> User đang online bị văng phiên ngay | [x] |
| **A5** | Người đăng ký mới | Chọn khoảng thời gian -> lọc tên/**email**, sắp xếp tên/ngày tạo | [x] |
| **A6** | Biểu đồ đăng ký | Chọn năm -> vẽ `BarChart` đủ 12 tháng khớp DB | [x] |
| **A7** | Bạn bè & FOF | Sắp xếp tên/ngày tạo; lọc tên; lọc số bạn trực tiếp (`=`, `<`, `>`); kiểm tra số liệu bạn trực tiếp và bạn của bạn (FOF) | [x] |
| **A8** | Người dùng hoạt động | Chọn khoảng thời gian -> hiển thị đúng lượt mở app, số người chat, số nhóm chat; lọc `=`, `<`, `>` | [x] |
| **A9** | Biểu đồ hoạt động | Chọn năm -> vẽ `BarChart` 12 tháng đếm `DISTINCT user_id` mở ứng dụng | [x] |

---

## 4. Kiểm thử Đóng gói Độc lập & Nghiệm thu Cuối (Tầng 3 — Clean-Room `release/`)

- [x] Chạy `mvn clean package` và sao chép `Server.jar`, `Admin.jar`, `User.jar` sang `release/` (SHA-256 trùng khớp).
- [x] Chạy `script/tests/verify-release.ps1 -SkipBuild -IncludeAdmin -RunFullE2E` ngoài repo (không build lại JAR, kiểm chứng 3 Fat JAR + 34 kịch bản E2E).
- [x] Chạy `LiveUiWalkthroughRunner` (User) và `AdminLiveUiWalkthroughRunner` (Admin) không có uncaught exception.
- [x] Kiểm tra tay 5–10 phút theo mục 5 của [verification-report.md](verification-report.md) (Gmail inbox, gõ tiếng Việt IME trong `RichTextComposer`, 3 kịch bản `MANUAL_CHECK_REQUIRED` từ `DualStageCrossUiRunner`) — *đã xác nhận ngày 16/12/2026*.
- [ ] Hoàn thiện `BaoCao.pdf`, Báo cáo tự đánh giá, ảnh `git/` mới và đóng gói ZIP nộp bài bằng `script/tests/pack-submission.ps1` (không truyền `-AllowMissingReport`).
