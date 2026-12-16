# Kịch bản quay video demo — Java Chat System (Mốc 80%)

Dùng để quay video YouTube cho `BaoCao.pdf` (mục "Link youtube demo chức năng"). Thứ tự bám theo [final-project.pdf](final-project.pdf); mã trong ngoặc khớp [verification-report.md](verification-report.md). Thời lượng gợi ý 12–15 phút.

## 0. Chuẩn bị trước khi quay

- Nạp DB sạch: `script/database.sql` rồi `script/seed_demo.sql` vào database dùng để quay (không dùng `java_chat_test` đang chạy test).
- Copy `server.properties.example` → `server.properties`, điền mật khẩu DB, KEK, **SMTP thật** (để quay U3 và Admin 1.5 nhận email thật) và khóa LLM (để quay `/ai`).
- Đóng gói: `mvn clean package`, chép `target/Server.jar`, `Admin.jar`, `User.jar` vào `release/`.
- Tài khoản seed: Admin `hai.admin / Admin@123`; User `minh.dev`, `lan.nguyen`, `an.tran`… `/ User@123`; `ngoc.vo` đang khóa; `dung.do` đã xóa mềm.
- Để quay email thật: sửa email của 1 user seed thành hộp thư bạn mở được (Admin → Cập nhật) **trước khi quay**. Che email/mật khẩu tạm khi đăng video.
- Mở sẵn 1 cửa sổ Server, 1 Admin, 2 User (đặt cạnh nhau để thấy realtime).

## 1. Mở đầu (≈30 giây)

- Giới thiệu nhóm, kiến trúc: `Server.jar` (TCP + PostgreSQL) và 2 client JavaFX chỉ nói chuyện qua socket.
- Chạy `release/run-server.bat`, chỉ log "đang lắng nghe trên cổng 8888". Mở `release/` cho thấy chỉ cần sửa `server.properties`/`client.properties` (X15).

## 2. Phân hệ Người dùng (≈7 phút)

| Bước | Thao tác | Mã |
| :--- | :--- | :--- |
| 1 | Đăng ký tài khoản mới (lỗi validate rồi đăng ký thành công) | U1 |
| 2 | Đăng nhập; mở Cài đặt cập nhật hồ sơ; đổi mật khẩu | U5, U2, U4 |
| 3 | Quên mật khẩu → mở hộp thư thấy mật khẩu ngẫu nhiên → đăng nhập bằng mật khẩu đó | U3 |
| 4 | Tìm người theo tên/username, gửi kết bạn; User 2 thấy lời mời realtime, lọc theo tên, đồng ý/từ chối | U9, U6b, U7 |
| 5 | Danh sách bạn bè lọc tên, trạng thái online/offline đổi realtime khi User 2 thoát/vào lại | U6a, U8, X7 |
| 6 | Chat 1-1 realtime; User 2 offline → gửi tin → User 2 đăng nhập thấy tin | U11a–b |
| 7 | Rich-text (`Ctrl+B/I/E`), emoji, gửi ảnh, trả lời tin | X1–X4 |
| 8 | Xem lịch sử, tìm chuỗi trong 1 cuộc chat và trong tất cả → nhảy tới đoạn chat | U11c, U11f–g |
| 9 | Xóa 1/vài dòng, xóa toàn bộ lịch sử (bên kia vẫn còn) | U11d–e |
| 10 | Gõ `/ai` → gợi ý tin nhắn từ LLM | U11h, X10 |
| 11 | Báo cáo spam người đang chat | U10 |
| 12 | Tạo nhóm (≥1 thành viên), đổi tên, thêm thành viên, gán admin nhóm, xóa thành viên (chỉ admin), chat nhóm mã hóa | U12a–g |
| 13 | Hủy kết bạn; Block → người bị block không tìm/kết bạn lại được | U6c–d |
| 14 | Chuyển giao diện Sáng/Tối | X11 |

## 3. Phân hệ Quản trị (≈5 phút)

| Bước | Thao tác | Mã |
| :--- | :--- | :--- |
| 1 | Đăng nhập Admin bằng `hai.admin` (thử user thường bị từ chối) | A1 |
| 2 | Quản lý người dùng: lọc họ tên/username/trạng thái, sắp xếp tên/ngày tạo | A1a |
| 3 | Thêm, cập nhật, xóa mềm; khóa user đang online → User bị đăng xuất ngay; mở khóa | A1b–c |
| 4 | **Cập nhật mật khẩu** (Admin tự nhập) | A1d (1.4) |
| 5 | **Khởi tạo lại mật khẩu** → xác nhận → mở hộp thư user thấy mật khẩu ngẫu nhiên → User đăng nhập bằng mật khẩu đó | A1d' (1.5) |
| 6 | Lịch sử đăng nhập của 1 user; danh sách bạn bè của 1 user | A1e–f |
| 7 | Lịch sử đăng nhập toàn hệ thống (mới nhất trước) | A2 |
| 8 | Nhóm chat: sắp xếp, lọc tên, xem thành viên và admin của 1 nhóm | A3 |
| 9 | Báo cáo spam: sắp xếp, lọc thời gian, **username và email**; khóa người bị báo cáo | A4 (4.2) |
| 10 | Người đăng ký mới: chọn khoảng thời gian, lọc **họ tên và email**, sắp xếp | A5 (5.2) |
| 11 | Biểu đồ đăng ký theo năm (12 tháng) | A6 |
| 12 | Thống kê bạn bè: bạn trực tiếp + bạn của bạn, lọc `=`, `<`, `>` | A7 |
| 13 | Người dùng hoạt động: chọn khoảng, lọc số lượng `=`, `<`, `>` | A8 |
| 14 | Biểu đồ hoạt động theo năm | A9 |

## 4. Kết (≈30 giây)

- Nhắc các điểm nổi bật: mã hóa nhóm AES-GCM phía Server, realtime push, LLM, rich-text/emoji/ảnh, Sáng/Tối, cấu hình ngoài JAR.
- Hiện link GitHub.

## Lưu ý khi đăng

- Không để lộ `server.properties` (mật khẩu DB, KEK, SMTP, khóa LLM) trên màn hình.
- Che email thật và mật khẩu tạm trong cảnh hộp thư (U3, Admin 1.5).
- Để video ở chế độ "Không công khai" (Unlisted) nếu không muốn ai cũng tìm thấy.
