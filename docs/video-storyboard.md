# Bảng dựng video demo — Java Chat System (chữ + nhạc)

Bản nháp báo cáo mốc 80% nằm ở `docs/report/BaoCao-80-draft.docx` (sơ đồ mục 5.1: `docs/report/diagram/`).

## 0. Cài đặt trên PC dùng để quay

1. Cài **Java 21**, **Maven**, **PostgreSQL 16+** (nhớ mật khẩu user `postgres`).
2. Lấy mã nguồn: `git clone https://github.com/OpsDoesntWantToCode/JavaChatProject.git` (hoặc `git fetch` nếu đã có), rồi `git switch docs/c3-bao-cao-video`.
3. **Chép `server.properties` từ máy cũ qua USB** (không có trên git vì chứa mật khẩu) vào thư mục gốc project, sửa:
   - `db.password` = mật khẩu PostgreSQL trên PC
   - `db.name=java_chat_demo`
4. Tạo database sạch cho video (chạy ở thư mục gốc project):
   ```powershell
   psql -U postgres -c "CREATE DATABASE java_chat_demo ENCODING 'UTF8' TEMPLATE template0"
   psql -U postgres -d java_chat_demo -v ON_ERROR_STOP=1 -f script/database.sql
   psql -U postgres -d java_chat_demo -v ON_ERROR_STOP=1 -f script/seed_demo.sql
   ```
5. Build và chuẩn bị `release/`:
   ```powershell
   mvn clean package -DskipTests
   Copy-Item target/Server.jar, target/Admin.jar, target/User.jar release/
   Copy-Item client.properties.example release/client.properties
   Copy-Item server.properties release/server.properties
   ```
6. Chạy thử 1 lượt: `release/run-server.bat`, `run-admin.bat`, `run-user.bat` (2 lần). Thử luôn Quên mật khẩu để chắc Gmail gửi được.
7. Nếu quay hỏng giữa chừng, muốn làm lại từ dữ liệu sạch: xóa và tạo lại database ở bước 4 (`DROP DATABASE java_chat_demo;` khi Server đã tắt).

## A. Trước khi quay

- **Dùng trình quay màn hình của Clipchamp** (Ghi lại & tạo → Màn hình → chọn **Toàn bộ màn hình**).
  `Win + Alt + R` chỉ quay **một cửa sổ**, không quay được cảnh 2 cửa sổ cạnh nhau (các cảnh realtime).
- Quay **từng phần thành clip riêng**: Mở đầu, User, Admin. Quay hỏng thì chỉ quay lại phần đó.
- Xếp 2 cửa sổ User cạnh nhau (trái: **User 1 = tài khoản bạn đăng ký**, phải: **User 2 = lan.nguyen**).
- Thao tác **chậm, dừng 1–2 giây** sau mỗi kết quả để có chỗ đặt chữ.
- Không mở `server.properties` trên màn hình.

## B. Quy ước dựng trong Clipchamp

| Thành phần | Cách làm |
|---|---|
| Chữ chú thích | Tab **Văn bản** → kiểu có **nền hộp**; đặt **dưới màn hình**; cỡ đủ đọc trên điện thoại; mỗi dòng ≥ 3–4 giây |
| Mã chức năng | Chữ nhỏ **góc trên trái**, ví dụ `User 11.h` — để thầy dò theo đề |
| Thẻ tiêu đề phần | Nền tối, chữ lớn giữa màn hình, 3 giây |
| Mũi tên | Tab **Nhãn dán (Stickers)** → tìm `arrow`; hoặc **Hình dạng** → mũi tên. Thêm hiệu ứng xuất hiện "Fade in" |
| Khoanh vùng | **Hình dạng** → hình chữ nhật/elip viền, không nền |
| Che email, mật khẩu tạm | **Hình dạng** → hình chữ nhật **tô kín** đè lên |
| Đoạn nhập liệu dài | Chọn clip → **Tốc độ** 2x |
| Nhạc | **Thư viện nội dung → Âm nhạc** (miễn phí bản quyền), nhạc không lời, âm lượng 20–30%, fade in/out đầu–cuối |
| Xuất | **1080p**, rồi tải lên YouTube chế độ **Không công khai** |

Cột "Mũi tên / hiệu ứng" bên dưới ghi chỗ đặt. Thời lượng là gợi ý cho đoạn **sau khi đã tua nhanh**.

## C. Bảng dựng

### Mở đầu (~30 giây)

| # | Cảnh quay | Chữ hiển thị | Mũi tên / hiệu ứng | Giây |
|---|---|---|---|---|
| 0.1 | Thẻ tiêu đề | **JAVA CHAT SYSTEM**<br>Đồ án cuối kỳ – Lập trình ứng dụng Java | Nhạc fade in | 4 |
| 0.2 | Thẻ tiêu đề | Nhóm 7<br>Lưu Chí Hải – 24127030<br>Trần Nguyễn Tuấn Minh – 24127084 | — | 4 |
| 0.3 | Thẻ tiêu đề | Server.jar (TCP + PostgreSQL) · Admin.jar · User.jar<br>Hai ứng dụng chỉ kết nối với Server qua Socket | — | 5 |
| 0.4 | Thư mục `release/` | Chỉ cần sửa file cấu hình là chạy, không cần build lại | Mũi tên vào `server.properties.example` và `client.properties` | 5 |
| 0.5 | Chạy `run-server.bat` | Server đã chạy, đang lắng nghe cổng 8888 | Khoanh dòng log | 4 |

### Phần 1 — Phân hệ người dùng (~6–7 phút)

| # | Mã | Cảnh quay | Chữ hiển thị | Mũi tên / hiệu ứng | Giây |
|---|---|---|---|---|---|
| 1.0 | — | Thẻ tiêu đề | **PHẦN 1 — PHÂN HỆ NGƯỜI DÙNG** | — | 3 |
| 1.1 | User 1 | Đăng ký, cố ý nhập sai | Đăng ký tài khoản — nhập sai được báo lỗi ngay | Mũi tên vào dòng báo lỗi | 5 |
| 1.2 | User 1 | Đăng ký đúng (email thật) | Đăng ký thành công | Che email; khoanh thanh độ mạnh mật khẩu | 5 |
| 1.3 | User 5 | Đăng nhập | Đăng nhập | — | 3 |
| 1.4 | User 2 | Cài đặt → Hồ sơ cá nhân, sửa, lưu | Cập nhật thông tin tài khoản | Mũi tên vào nút lưu | 5 |
| 1.5 | User 4 | Bảo mật & Mật khẩu, đổi mật khẩu | Đổi mật khẩu — phải nhập đúng mật khẩu hiện tại | Mũi tên vào ô mật khẩu hiện tại | 5 |
| 1.6 | User 3 | Đăng xuất → Quên mật khẩu?, nhập email | Quên mật khẩu → hệ thống gửi mật khẩu ngẫu nhiên qua email | Mũi tên vào nút gửi | 5 |
| 1.7 | User 3 | Mở Gmail | Email chứa mật khẩu mới | **Che email và mật khẩu**; khoanh dòng mật khẩu | 4 |
| 1.8 | User 3 | Đăng nhập bằng mật khẩu đó | Đăng nhập bằng mật khẩu vừa nhận | — | 3 |
| 1.9 | User 9, 6b | Tìm `lan` → + Thêm | Tìm người theo tên hoặc tên đăng nhập, gửi lời mời kết bạn | Mũi tên vào ô tìm và nút + Thêm | 5 |
| 1.10 | User 7 | 2 cửa sổ: User 2 nhận lời mời | Lời mời hiện ngay bên người nhận | **2 mũi tên**: nút vừa bấm (trái) → lời mời mới (phải) | 5 |
| 1.11 | User 7a–b | User 2 lọc lời mời, bấm Đồng ý | Lọc lời mời theo tên · Đồng ý / Từ chối | Mũi tên vào ô lọc, rồi nút Đồng ý | 5 |
| 1.12 | User 6a | Danh sách bạn bè, gõ lọc | Danh sách bạn bè — lọc theo tên, chấm xanh = đang online | Khoanh chấm trạng thái | 5 |
| 1.13 | User 6a | User 2 thoát rồi vào lại | Trạng thái online/offline đổi ngay khi bạn thoát hoặc vào lại | Khoanh chấm trạng thái bên trái lúc đổi màu | 6 |
| 1.14 | User 8 | Tab Đang Online | Bạn bè đang online — lọc tên, chat hoặc tạo nhóm ngay | Mũi tên vào nút Nhắn tin / Tạo nhóm | 4 |
| 1.15 | User 11a | 2 cửa sổ chat qua lại | Chat 1-1 — tin nhắn hiện ngay bên kia | **2 mũi tên**: tin vừa gửi → tin vừa nhận | 6 |
| 1.16 | User 11b | User 2 thoát, User 1 gửi, User 2 vào lại | Người nhận offline vẫn thấy tin khi đăng nhập lại | Khoanh tin nhắn mới bên phải | 6 |
| 1.17 | Làm thêm | Ctrl+B/I/E, emoji, gửi ảnh, Trả lời | Làm thêm: định dạng chữ, emoji, gửi ảnh, trả lời tin | Mũi tên lần lượt vào từng nút | 8 |
| 1.18 | User 11c | Cuộn lên / Tải tin nhắn cũ hơn | Xem lịch sử chat | Mũi tên vào nút tải thêm | 4 |
| 1.19 | User 11f | Tìm trong cuộc chat → Di chuyển đến đoạn chat | Tìm trong một cuộc chat và nhảy đến đoạn chat đó | Khoanh tin được tô sáng | 6 |
| 1.20 | User 11g | Tìm kiếm toàn cục, bấm qua 3 nút lọc, bấm 1 kết quả | Tìm trong tất cả cuộc chat · lọc Tin nhắn / Tên hội thoại · bấm để nhảy tới tin | Mũi tên vào 3 nút lọc, rồi vào "Di chuyển đến đoạn chat →" | 7 |
| 1.21 | User 11e | Chọn nhiều tin nhắn → Xóa tin nhắn phía tôi | Xóa 1 hoặc vài dòng — chỉ xóa phía mình | Mũi tên vào nút xóa; khoanh tin vẫn còn bên phải | 6 |
| 1.22 | User 11d | Xóa toàn bộ lịch sử | Xóa toàn bộ lịch sử — người kia vẫn còn đầy đủ tin | Chia đôi: trái trống, phải còn tin | 6 |
| 1.23 | User 11h | Gõ `/ai` → chọn phong cách → Áp dụng vào ô chat | Gõ /ai để AI gợi ý hoặc chỉnh câu chat | Mũi tên vào gợi ý và nút Áp dụng | 7 |
| 1.24 | User 10 | Báo cáo vi phạm / Spam, chọn lý do, gửi | Báo cáo spam người đang chat với mình | Mũi tên vào nút gửi báo cáo | 5 |
| 1.25 | User 12a | Tạo nhóm, đặt tên, chọn thành viên | Tạo nhóm — chọn ít nhất 1 thành viên | Khoanh danh sách thành viên đã chọn | 5 |
| 1.26 | User 12b–c | Chi tiết nhóm: đổi tên, thêm thành viên | Đổi tên nhóm · thêm thành viên | Mũi tên vào tên mới, nút thêm | 5 |
| 1.27 | User 12d | Gán quyền Admin nhóm | Gán quyền admin nhóm cho thành viên | Khoanh huy hiệu Admin | 4 |
| 1.28 | User 12e | Thành viên thường không thấy nút xóa; admin xóa được | Chỉ admin nhóm mới xóa được thành viên | So sánh 2 cửa sổ, mũi tên vào nút Xóa khỏi nhóm | 6 |
| 1.29 | User 12f–g | Chat nhóm 2 bên | Chat nhóm — tin nhắn được mã hóa AES-GCM trước khi lưu vào CSDL | Mũi tên vào biểu tượng ổ khóa | 6 |
| 1.30 | User 6c | Hủy kết bạn | Hủy kết bạn | Mũi tên vào nút | 3 |
| 1.31 | User 6d | Chặn người dùng; bên bị chặn tìm lại không thấy | Chặn tài khoản — người bị chặn không tìm thấy, không kết bạn lại được | Khoanh kết quả tìm kiếm rỗng | 7 |
| 1.32 | Làm thêm | Cài đặt → Giao diện, chuyển Tối/Sáng | Làm thêm: giao diện Sáng / Tối | Hiệu ứng chuyển cảnh nhẹ | 4 |

### Phần 2 — Phân hệ quản trị (~4–5 phút)

| # | Mã | Cảnh quay | Chữ hiển thị | Mũi tên / hiệu ứng | Giây |
|---|---|---|---|---|---|
| 2.0 | — | Thẻ tiêu đề | **PHẦN 2 — PHÂN HỆ QUẢN TRỊ** | — | 3 |
| 2.1 | — | Đăng nhập Admin bằng `minh.dev` bị từ chối, rồi `hai.admin` | Chỉ tài khoản quản trị mới đăng nhập được | Khoanh thông báo từ chối | 5 |
| 2.2 | Admin 1a | Lọc họ tên, tên đăng nhập, trạng thái; bấm tiêu đề cột | Danh sách người dùng — lọc và sắp xếp theo tên, ngày tạo | Mũi tên vào ô lọc và tiêu đề cột | 6 |
| 2.3 | Admin 1b | Thêm, cập nhật, xóa một người | Thêm / cập nhật / xóa người dùng | Mũi tên vào từng nút | 7 |
| 2.4 | Admin 1c | Khóa người đang online (cửa sổ User bên cạnh) | Khóa tài khoản đang online → người dùng bị đăng xuất ngay | **2 mũi tên**: nút Khóa → cửa sổ User bị đăng xuất | 6 |
| 2.5 | Admin 1c | Mở khóa | Mở khóa tài khoản | — | 3 |
| 2.6 | Admin 1d | Cập nhật mật khẩu (Admin tự nhập) | Cập nhật mật khẩu | Mũi tên vào nút | 4 |
| 2.7 | Admin 1d | Khởi tạo lại mật khẩu cho tài khoản bạn tạo → Gmail → đăng nhập User | Khởi tạo lại mật khẩu → mật khẩu ngẫu nhiên gửi qua email | **Che email và mật khẩu**; khoanh dòng mật khẩu | 8 |
| 2.8 | Admin 1e–f | Lịch sử đăng nhập, danh sách bạn bè của 1 người | Lịch sử đăng nhập và danh sách bạn bè của một người | — | 5 |
| 2.9 | Admin 2 | Lịch sử đăng nhập toàn hệ thống | Lịch sử đăng nhập toàn hệ thống, mới nhất trước | Khoanh cột thời gian | 4 |
| 2.10 | Admin 3a–d | Nhóm chat: sắp xếp, lọc, mở chi tiết | Nhóm chat — sắp xếp, lọc theo tên, xem thành viên và admin nhóm | Khoanh danh sách admin nhóm | 6 |
| 2.11 | Admin 4a–d | Báo cáo spam: sắp xếp, lọc, Khóa người bị báo cáo | Báo cáo spam — lọc theo thời gian, tên đăng nhập, email; khóa ngay | Mũi tên vào ô lọc email, nút Khóa | 7 |
| 2.12 | Admin 5a–b | Người đăng ký mới: chọn khoảng ngày, lọc, sắp xếp | Người đăng ký mới — chọn khoảng thời gian, lọc theo tên và email | Mũi tên vào ô chọn ngày | 6 |
| 2.13 | Admin 6 | Biểu đồ đăng ký, đổi năm | Số người đăng ký mới theo từng tháng trong năm | Mũi tên vào ô chọn năm | 4 |
| 2.14 | Admin 7a–c | Thống kê bạn bè, lọc `>` một số | Số bạn trực tiếp và tính cả bạn của bạn — lọc bằng / nhỏ hơn / lớn hơn | Khoanh 2 cột số bạn | 6 |
| 2.15 | Admin 8a–c | Người dùng hoạt động: chọn khoảng, lọc số lượng | Người dùng hoạt động — số lần mở app, số người và số nhóm đã chat | Khoanh 3 cột số liệu | 6 |
| 2.16 | Admin 9 | Biểu đồ hoạt động, đổi năm | Số người mở ứng dụng theo từng tháng trong năm | Mũi tên vào ô chọn năm | 4 |

### Kết (~20 giây)

| # | Cảnh quay | Chữ hiển thị | Mũi tên / hiệu ứng | Giây |
|---|---|---|---|---|
| 3.1 | Thẻ tiêu đề | **Điểm nổi bật**<br>Mã hóa nhóm AES-GCM · Thời gian thực · AI gợi ý chat<br>Định dạng chữ, emoji, ảnh · Sáng/Tối · Cấu hình ngoài JAR | Chữ hiện lần lượt từng dòng | 6 |
| 3.2 | Thẻ tiêu đề | GitHub: github.com/OpsDoesntWantToCode/JavaChatProject | — | 4 |
| 3.3 | Thẻ tiêu đề | Cảm ơn thầy đã xem! | Nhạc fade out | 3 |

## D. Kiểm tra trước khi xuất

- [ ] Không lộ email thật, mật khẩu tạm, hay nội dung `server.properties`
- [ ] Mỗi chức năng trong đề có ít nhất một cảnh (đối chiếu cột Mã)
- [ ] Chữ đọc kịp, không che mất chỗ mũi tên chỉ
- [ ] Nhạc không át, có fade in/out
- [ ] Xuất 1080p, tải YouTube "Không công khai", gửi link để điền vào báo cáo mục 8
