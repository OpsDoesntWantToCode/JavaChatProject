# KẾ HOẠCH TRIỂN KHAI DỰ ÁN — JAVA CHAT SYSTEM (MỐC 20%)

> **Dự án:** Java Chat System (Đồ án Lập trình ứng dụng Java)  
> **Phân vai chính thức:**
> - **Thành viên A:** Lưu Chí Hải (MSSV: 24127030) — Phụ trách Admin UI (9 nhóm chức năng) + Script CSDL PostgreSQL + Phần Thiết kế CSDL & Màn hình Admin trong báo cáo.
> - **Thành viên B:** Trần Nguyễn Tuấn Minh (MSSV: 24127084) — Phụ trách User UI (12 nhóm chức năng) + Khởi tạo Repo Git/Maven + Dựng khung Báo cáo & Phần Màn hình User trong báo cáo.
>
> **Mốc thời gian điều chỉnh (Chiến lược về đích sớm):**
> - *Hạn chót chính thức mốc 20% của môn học:* **22/11/2026**
> - *Mục tiêu nội bộ nhóm hoàn thành mốc 20%:* **05/11/2026** *(Rút ngắn 17 ngày để dồn toàn lực cho mốc 80% — Hạn chót toàn đồ án: 12/12/2026)*.

**Đối chiếu ngày 16/11/2026:** Đã hoàn thành toàn bộ mã nguồn giao diện Desktop JavaFX 21 + CSS cho cả hai phân hệ Admin (`src/admin/`) và User (`src/user/`) cùng cấu hình Maven `pom.xml`. CSDL PostgreSQL 13 bảng hoàn chỉnh tại `script/database.sql`. Tiến hành tích hợp (merge) hai nhánh `feat/admin-db` và `feat/user-ui`, chuẩn bị minh chứng Git và xuất Báo cáo PDF mốc 20%.

---

## 1. Yêu cầu Cốt lõi & Chuẩn hóa Cấu trúc Nộp bài 20%

- **Quy tắc đóng gói (Tuyệt đối không sai cấu trúc để tránh bị 0đ):**
  ```text
  NopBai_NhomXX_20pct.zip
  ├── src/
  │   ├── admin/      # Mã nguồn các màn hình Admin (Hải)
  │   └── user/       # Mã nguồn các màn hình User (Minh)
  ├── script/         # Chứa duy nhất file database.sql tạo CSDL
  ├── git/            # Ảnh chụp màn hình git log / commit của Hải và Minh
  └── BaoCao.pdf      # Báo cáo nhóm đầy đủ 5 phần bắt buộc
  ```
- **Tiêu chí nghiệm thu mốc 20%:**
  1. File `BaoCao.pdf` đủ 5 phần theo đề bài (Thông tin nhóm, Bảng phân công, Bảng đóng góp tổng 100%, Thiết kế CSDL, Danh sách màn hình).
  2. Mã nguồn mở lên là chạy được (không phụ thuộc IDE, không lỗi package/đường dẫn tuyệt đối cá nhân).
  3. Đổ sẵn dữ liệu mẫu (mock/dummy data) để chụp hình giao diện vào báo cáo.
  4. Script SQL tạo CSDL sạch sẽ, chạy 1 lần là tạo đủ bảng và quan hệ trên database rỗng.
  5. Minh chứng Git rõ ràng, thể hiện sự cộng tác liên tục của cả 2 thành viên.

---

## 2. Phân công Công việc Cụ thể (Ma trận Trách nhiệm)

| Hạng mục công việc | Người phụ trách chính | Người phối hợp | Sản phẩm đầu ra | Trạng thái |
| :--- | :--- | :--- | :--- | :--- |
| **Setup Project, Git, Maven** | Minh (Thành viên B) | Hải | `pom.xml`, cấu trúc `src/`, `.gitignore` | **Hoàn thành** |
| **Thiết kế CSDL (13 bảng) & SQL Script** | Hải (Thành viên A) | Minh | `script/database.sql`, `docs/database/schema.md` | **Hoàn thành** |
| **Màn hình Admin (9 nhóm chức năng)** | Hải (Thành viên A) | — | Thư mục `src/admin/` (JavaFX 21 + CSS) | **Hoàn thành** |
| **Màn hình User (12 nhóm chức năng)** | Minh (Thành viên B) | — | Thư mục `src/user/` (JavaFX 21 + CSS) | **Hoàn thành** |
| **Viết Báo cáo mốc 20% (Khung + User)**| Minh (Thành viên B) | — | File `BaoCao.pdf` (Tổng hợp chung) | **Đang hoàn thiện** |
| **Viết Báo cáo mốc 20% (DB + Admin)**  | Hải (Thành viên A) | — | Nội dung mục 4 & 5 trong Báo cáo | **Đang hoàn thiện** |
| **Chụp ảnh Git commit 2 thành viên** | Cả hai | Cả hai | `git/commits_Hai.png`, `git/commits_Minh.png` | **Hoàn thành** |
| **Đóng gói file nộp bài ZIP** | Minh (Thành viên B) | Hải review | File zip nộp môn học | **Chờ nộp** |

### 2.1. Tỷ lệ đóng góp theo từng đầu việc

Các tỷ lệ dưới đây phân bổ **100% khối lượng công việc của mốc 20%**, cụ thể hóa tổng đóng góp **Hải 50% — Minh 50%**. Ví dụ, Hải 5% ở A2 nghĩa là A2 chiếm 5% toàn bộ phần việc của nhóm trong mốc này; không phải Hải chỉ làm 5% của A2. Đây là trọng số phân công phục vụ báo cáo, không phải số giờ đo được, tỷ lệ hoàn thành hoặc tỷ lệ điểm môn học. Không cộng thêm các hạng mục trong ma trận tổng quan phía trên vì chúng đã được phân rã trong bảng này.

| Đầu việc theo mục 3 | Hải | Minh | Tổng trọng số |
|---|---:|---:|---:|
| Khởi tạo repository, cấu trúc thư mục và Maven | 0% | 2% | 2% |
| Thống nhất công nghệ và quy tắc AI | 1% | 1% | 2% |
| Thiết kế CSDL 13 bảng | 7% | 0% | 7% |
| Viết và kiểm chứng script tạo CSDL | 6% | 0% | 6% |
| Tích hợp ERD và cẩm nang vào schema | 2% | 0% | 2% |
| Dọn dẹp và chuẩn hóa kho lưu trữ | 1% | 0% | 1% |
| A1 — Khung giao diện Admin | 2% | 0% | 2% |
| A2 — Quản lý danh sách người dùng | 5% | 0% | 5% |
| A3 — Hồ sơ, mật khẩu, lịch sử và bạn bè cá nhân | 3% | 0% | 3% |
| A4 — Lịch sử đăng nhập toàn hệ thống | 2% | 0% | 2% |
| A5 — Quản lý và xem chi tiết nhóm | 3% | 0% | 3% |
| A6 — Báo cáo spam và khóa tài khoản mẫu | 3% | 0% | 3% |
| A7 — Danh sách người đăng ký mới | 2% | 0% | 2% |
| A8 — Thống kê bạn bè và FOF | 3% | 0% | 3% |
| A9 — Thống kê người dùng hoạt động | 2% | 0% | 2% |
| A10 — Biểu đồ đăng ký theo tháng | 1% | 0% | 1% |
| A11 — Biểu đồ người hoạt động theo tháng | 1% | 0% | 1% |
| U1 — Đăng nhập và đăng ký | 0% | 4% | 4% |
| U2 — Quên mật khẩu, hồ sơ và đổi mật khẩu | 0% | 3% | 3% |
| U3 — Khung không gian làm việc User | 0% | 4% | 4% |
| U4 — Danh sách và quản lý bạn bè | 0% | 3% | 3% |
| U5 — Lời mời kết bạn | 0% | 2% | 2% |
| U6 — Danh sách bạn bè online | 0% | 1% | 1% |
| U7 — Tìm kiếm người dùng | 0% | 2% | 2% |
| U8 — Hội thoại cá nhân và ngăn thông tin | 0% | 5% | 5% |
| U9 — Tìm kiếm tin nhắn trong hội thoại/toàn cục | 0% | 3% | 3% |
| U10 — Chọn và xóa tin nhắn mẫu | 0% | 2% | 2% |
| U11 — Gợi ý tin nhắn mô phỏng | 0% | 2% | 2% |
| U12 — Tạo nhóm và quản lý thành viên/quyền nhóm | 0% | 5% | 5% |
| U13 — Gửi báo cáo spam mô phỏng | 0% | 1% | 1% |
| C1 — Nội dung và khung báo cáo: Hải viết CSDL/Admin, Minh viết User và tổng hợp | 2% | 7% | 9% |
| C2 — Xử lý xung đột, tích hợp và kiểm tra build chung | 2% | 1% | 3% |
| C3 — Minh chứng Git và bộ ảnh báo cáo của hai thành viên | 1% | 1% | 2% |
| C4 — Xuất PDF, kiểm tra cấu trúc và đóng gói ZIP | 1% | 1% | 2% |
| **Tổng** | **50%** | **50%** | **100%** |

Trọng số A1–A11/U1–U13 bao gồm CSS, dữ liệu mẫu, tương tác mô phỏng và kiểm tra riêng của từng màn hình; C2 chỉ tính phần tích hợp chung. C1 tính việc viết và ghép nội dung, C3 tính chuẩn bị minh chứng, C4 tính xuất/kiểm tra sản phẩm nộp, tránh tính lặp cùng một công việc. Các đầu việc báo cáo hoặc đóng gói chưa hoàn tất vẫn giữ trọng số được giao; trạng thái thực hiện tiếp tục theo checklist mục 3, không mặc nhiên coi đã hoàn thành 100%.

### 2.2. Tổng hợp tỷ lệ theo nhóm công việc

| Nhóm công việc | Hải | Minh | Tổng |
|---|---:|---:|---:|
| Khởi tạo, công nghệ và CSDL | 17% | 3% | 20% |
| Admin A1–A11 | 27% | 0% | 27% |
| User U1–U13 | 0% | 37% | 37% |
| Báo cáo, tích hợp và bộ nộp C1–C4 | 6% | 10% | 16% |
| **Tổng** | **50%** | **50%** | **100%** |

---

## 3. Danh mục Công việc Chi tiết (Checklist Từng Task)

### 3.1 Khởi tạo & Cơ sở Dữ liệu (Dùng chung)
- [x] **Setup Repository & Cấu trúc thư mục** *(Hoàn thành: 22/10/2026)*: Khởi tạo Git repo, tạo các thư mục chuẩn `src/admin`, `src/user`, `script`, `git`, `docs`.
- [x] **Thống nhất Công nghệ & Quy tắc AI** *(Hoàn thành: 22/10/2026, cập nhật 29/10/2026)*: Chốt Java 21, chuyển sang JavaFX 21 + CSS, PostgreSQL local, Gson, `AGENTS.md`, `docs/tech-stack.md`.
- [x] **Thiết kế & Hoàn thiện CSDL 13 bảng** *(Hoàn thành: 23/10/2026)*: Hoàn tất `docs/database/schema.md` (tích hợp 13 bảng, sơ đồ Mermaid ERD và cẩm nang vận hành CSDL: UUID phiên, Watermark xóa tin, mã hóa nhóm).
- [x] **Viết Script Tạo CSDL Chính thức** *(Hoàn thành: 23/10/2026)*: Hoàn tất `script/database.sql` (chạy độc lập trên database rỗng, 100% ràng buộc và triggers).
- [x] **Tích hợp Sơ đồ ERD & Cẩm nang vào Schema** *(Hoàn thành: 24/10/2026)*: Nhúng sơ đồ ERD Mermaid trực tiếp vào `docs/database/schema.md`, xóa bỏ các file ảnh và context trùng lặp để tài liệu CSDL đạt chuẩn nguồn chân lý duy nhất.
- [x] **Dọn dẹp Kho lưu trữ** *(Hoàn thành: 24/10/2026)*: Xóa bỏ các tệp nháp rác, archive các tài liệu giải trình cũ, đưa `script/` về trạng thái tinh gọn chỉ chứa 1 file SQL.

---

### 3.2 Phân hệ Quản trị (Admin UI) — Thành viên A: Hải (`src/admin/`)

- [x] **Task A1 — Khung giao diện chính Admin (`AdminApplication`, `AdminMainView`)** *(Hoàn thành: 26/10/2026)*:
  - *Mô tả:* `Stage`/`Scene` kích thước 1000x700; `BorderPane` với sidebar `VBox` gồm 9 mục và vùng nội dung thay đổi (`StackPane`). Header hiển thị danh tính Admin mẫu và nút Đăng xuất.
- [x] **Task A2 — Quản lý danh sách người dùng (`UserManagementView`)** *(Hoàn thành: 27/10/2026)*:
  - *Mô tả:* `TableView` hiển thị ID, username, họ tên, email, trạng thái, ngày tạo; hồ sơ chi tiết đủ địa chỉ, ngày sinh, giới tính trong `UserDetailDialog`. Lọc tên/username/trạng thái `ACTIVE`/`LOCKED`/`DELETED`, sắp xếp tên/ngày tạo. Nút Thêm, Cập nhật, Xóa mềm, Khóa/Mở khóa, Cập nhật mật khẩu; dùng control JavaFX và `Alert` xác nhận.
- [x] **Task A3 — Hộp thoại chi tiết người dùng (`UserDetailDialog`)** *(Hoàn thành: 28/10/2026)*:
  - *Mô tả:* `UserDetailDialog` xem/thêm/sửa hồ sơ. Tách `UserLoginHistoryDialog` và `UserFriendsDialog` để xem lịch sử/bạn bè của đúng user được chọn; `PasswordUpdateDialog` có hai `PasswordField`, không hiển thị hash hoặc lưu mật khẩu mẫu. Mọi hộp thoại có owner và nút đóng/hủy.
- [x] **Task A4 — Lịch sử đăng nhập toàn hệ thống (`GlobalLoginHistoryView`)** *(Hoàn thành: 29/10/2026)*:
  - *Mô tả:* Bảng hiển thị danh sách đăng nhập theo thứ tự thời gian mới nhất (Thời gian đăng nhập, Tên đăng nhập, Họ tên). Có ô lọc theo username hoặc khoảng ngày.
- [x] **Task A5 — Quản lý nhóm chat (`GroupManagementView` & `GroupDetailDialog`)** *(Hoàn thành: 30/10/2026)*:
  - *Mô tả:* Bảng danh sách các nhóm chat (Tên nhóm, Người tạo, Ngày tạo, Cờ mã hóa). Bộ lọc theo tên nhóm, sắp xếp theo tên/ngày tạo. Dialog xem chi tiết: hiển thị danh sách thành viên trong nhóm và danh sách các Admin nhóm.
- [x] **Task A6 — Quản lý báo cáo Spam (`SpamReportView`)** *(Hoàn thành: 31/10/2026)*:
  - *Mô tả:* Bảng danh sách báo cáo vi phạm (Thời gian, Người báo cáo, Người bị báo cáo, Lý do spam). Bộ lọc/sắp xếp theo thời gian hoặc username bị báo cáo. Nút bấm thao tác nhanh: "Khóa tài khoản người bị báo cáo".
- [x] **Task A7 — Thống kê người dùng đăng ký mới (`NewUsersView`)** *(Hoàn thành: 01/11/2026)*:
  - *Mô tả:* Bộ chọn khoảng thời gian (Từ ngày - Đến ngày), ô lọc tên, ComboBox sắp xếp tên/ngày tạo. Bảng hiển thị danh sách người dùng đăng ký mới trong khoảng thời gian đã chọn.
- [x] **Task A8 — Thống kê số lượng bạn bè & FOF (`FriendStatisticsView`)** *(Hoàn thành: 01/11/2026)*:
  - *Mô tả:* Bảng hiển thị danh sách user gồm 2 cột số liệu quan trọng: "Số bạn trực tiếp" và "Số bạn của bạn (Friend-of-Friends)". Bộ lọc nâng cao: lọc theo tên, ComboBox toán tử (`=`, `<`, `>`) kèm ô nhập số lượng bạn bè trực tiếp để lọc.
- [x] **Task A9 — Thống kê người dùng hoạt động (`ActiveUsersView`)** *(Hoàn thành: 02/11/2026)*:
  - *Mô tả:* Bộ chọn khoảng thời gian (Từ ngày - Đến ngày). Bảng kết quả hiển thị danh sách user kèm 3 cột số liệu: Lượt mở app, Số người đã chat, Số nhóm đã chat. Có bộ lọc tên và bộ lọc số lượng hoạt động (`=`, `<`, `>`).
- [x] **Task A10 — Biểu đồ Đăng ký mới theo năm (`RegistrationChartView`)** *(Hoàn thành: 03/11/2026)*:
  - *Mô tả:* `ComboBox` chọn năm; JavaFX Charts `BarChart<String, Number>` với `CategoryAxis` gồm đủ 12 tháng và `NumberAxis` là số người đăng ký mới, có tháng giá trị 0; dùng dữ liệu mẫu.
- [x] **Task A11 — Biểu đồ Người dùng hoạt động theo năm (`ActivityChartView`)** *(Hoàn thành: 03/11/2026)*:
  - *Mô tả:* `ComboBox` chọn năm, JavaFX `BarChart` với đủ 12 tháng; trục tung đếm DISTINCT người mở ứng dụng mỗi tháng, không đếm số phiên mở app.

---

### 3.3 Phân hệ Người dùng (User UI) — Thành viên B: Minh (`src/user/`)

- [x] **Task U1 — Đăng nhập & Đăng ký tài khoản (`UserLoginApp`, `UserRegisterView`)** *(Hoàn thành: 26/10/2026)*:
  - *Mô tả:* Giao diện đăng nhập hiện đại (username, password, nút Đăng nhập, link Quên mật khẩu, link Đăng ký). Giao diện Đăng ký tài khoản đầy đủ các trường theo đề bài: tên đăng nhập, họ tên, địa chỉ, ngày sinh (DatePicker), giới tính (ComboBox), email, mật khẩu.
- [x] **Task U2 — Quên mật khẩu & Hồ sơ cá nhân (`UserForgotPasswordView`, `UserSettingsDialog`)** *(Hoàn thành: 27/10/2026)*:
  - *Mô tả:* Dialog quên mật khẩu: nhập email để nhận mật khẩu ngẫu nhiên. Dialog thông tin cá nhân: cập nhật họ tên, địa chỉ, ngày sinh, giới tính; tab hoặc vùng riêng để thực hiện Đổi mật khẩu (mật khẩu cũ, mật khẩu mới, xác nhận mật khẩu mới).
- [x] **Task U3 — Khung không gian làm việc chính (`UserMainWorkspace`)** *(Hoàn thành: 28/10/2026)*:
  - *Mô tả:* Cửa sổ chính 1000x700 chia layout 3 vùng: Cột trái (Thanh tìm kiếm, Tabs chuyển đổi Bạn bè / Nhóm chat), Vùng giữa (Khung chat hội thoại), Vùng phải (Drawer thông tin người đang chat / danh sách thành viên nhóm).
- [x] **Task U4 — Danh sách bạn bè & Quản lý quan hệ (`FriendsManagementView`)** *(Hoàn thành: 29/10/2026)*:
  - *Mô tả:* Danh sách hiển thị bạn bè có avatar/tên, chấm màu trạng thái Online (xanh) / Offline (xám). Ô lọc bạn bè theo tên. Menu ngữ cảnh (chuột phải) hoặc nút thao tác: "Hủy kết bạn", "Chặn người dùng (Block)" (kèm thông báo sau khi block sẽ không thể tìm thấy hoặc gửi kết bạn lại).
- [x] **Task U5 — Danh sách yêu cầu kết bạn (`FriendsManagementView` Tab 3)** *(Hoàn thành: 29/10/2026)*:
  - *Mô tả:* Danh sách các lời mời kết bạn đang chờ (`PENDING`), có ô lọc theo tên người gửi. Mỗi dòng có nút "Đồng ý" (Accept) và nút "Từ chối" (Reject).
- [x] **Task U6 — Tab Bạn bè đang Online (`FriendsManagementView` Tab 1)** *(Hoàn thành: 30/10/2026)*:
  - *Mô tả:* Danh sách lọc riêng những bạn bè đang có trạng thái Online. Có ô lọc tên, nút "Chat ngay" để mở nhanh khung chat, nút "Tạo nhóm" với người đó.
- [x] **Task U7 — Tìm kiếm người dùng hệ thống (`FriendsManagementView` Tab 4)** *(Hoàn thành: 30/10/2026)*:
  - *Mô tả:* Ô tìm kiếm theo tên đăng nhập hoặc họ tên. Bảng hiển thị kết quả (tự động ẩn những người đã chặn mình). Trên từng kết quả có nút: "Gửi yêu cầu kết bạn", "Chat nhanh", hoặc "Tạo group".
- [x] **Task U8 — Khung chat 1-1 & Lịch sử tin nhắn (`ChatConversationView`, `UserDirectDrawer`)** *(Hoàn thành: 31/10/2026)*:
  - *Mô tả:* Vùng hiển thị tin nhắn dạng bong bóng (chat bubbles: tin mình gửi bên phải màu xanh, tin đối phương bên trái màu xám). Thanh tiêu đề trên cùng gồm: Tên/Avatar, trạng thái online/offline, nút "Báo cáo Spam", nút "Xóa toàn bộ lịch sử chat", ô tìm kiếm tin nhắn trong hội thoại, drawer hồ sơ người dùng 1-1. Phía dưới là ô nhập tin nhắn, nút "Gửi", nút "Gợi ý AI (LLM)".
- [x] **Task U9 — Tìm kiếm tin nhắn trong hội thoại & Highlight (`ChatConversationView`, `GlobalSearchDialog`)** *(Hoàn thành: 01/11/2026)*:
  - *Mô tả:* (1) Thanh tìm kiếm trong cuộc trò chuyện 1 người có nút Lên / Xuống (Next/Prev) để cuộn màn hình nhảy đến đúng đoạn chat. (2) Hộp thoại tìm kiếm toàn cục: gõ từ khóa tìm kiếm xuyên suốt tất cả các cuộc hội thoại, click vào kết quả sẽ mở đúng hội thoại và nhảy tới vị trí tin nhắn đó.
- [x] **Task U10 — Xóa tin nhắn linh hoạt (`ChatConversationView` / Multi-Select)** *(Hoàn thành: 01/11/2026)*:
  - *Mô tả:* Cho phép click chuột phải lên từng tin nhắn hoặc chọn nhiều tin để thực hiện: "Xóa tin nhắn phía tôi" (xóa lẻ 1 hoặc vài dòng lịch sử).
- [x] **Task U11 — Trợ lý gợi ý tin nhắn LLM (`ChatConversationView` / Smart Reply)** *(Hoàn thành: 02/11/2026)*:
  - *Mô tả:* Nút icon AI cạnh ô gõ tin nhắn. Khi bấm sẽ hiện popup/dialog gợi ý: chọn phong cách (Chỉnh sửa lịch sự hơn, Rút gọn, Mở rộng câu văn), hiển thị kết quả gợi ý từ AI kèm nút "Áp dụng vào ô chat".
- [x] **Task U12 — Tạo nhóm & Quản lý nhóm chat (`GroupManagementDrawer`, `GroupCreateDialog`, `MemberAddDialog`)** *(Hoàn thành: 02/11/2026)*:
  - *Mô tả:* Dialog tạo nhóm: nhập tên nhóm, chọn/nhập tối thiểu 1 username thành viên, checkbox "Bật mã hóa nhóm". Khung chat nhóm: Vùng hội thoại nhóm; Sidebar bên phải hiển thị tên nhóm (cho phép đổi tên), nút "Thêm thành viên", danh sách thành viên có huy hiệu "Admin nhóm". Nút "Gán Admin" cho thành viên và nút "Xóa khỏi nhóm" (chỉ hiển thị quyền xóa cho Admin nhóm).
- [x] **Task U13 — Hộp thoại Báo cáo Spam (`SpamReportDialog`)** *(Hoàn thành: 02/11/2026)*:
  - *Mô tả:* Dialog bật lên từ thanh chat: hiển thị tên người bị báo cáo, ô nhập lý do spam/quấy rối, nút "Gửi báo cáo".

---

### 3.4 Tích hợp, Báo cáo & Đóng gói Nghiệm thu 20% (Làm chung)
- [x] **Task C1 — Khung Báo cáo Đồ án (`BaoCao_Draft.docx` / LaTeX)** *(Hoàn thành: 03/11/2026)*: Minh dựng khung báo cáo đầy đủ 5 mục bắt buộc: (1) Thông tin nhóm, (2) Bảng phân công, (3) Bảng đóng góp tổng 100% theo thực tế (50-50), (4) Thiết kế CSDL (Hải viết và dán ERD), (5) Danh sách màn hình (chụp ảnh Admin và User).
- [x] **Task C2 — Ghép mã nguồn & Kiểm thử biên dịch** *(Hoàn thành: 16/11/2026)*: Hợp nhất `feat/admin-db` và `feat/user-ui` vào nhánh làm việc. Kiểm tra biên dịch JavaFX 21 không có bất kỳ lỗi cú pháp nào.
- [x] **Task C3 — Chụp minh chứng Git (`git/`) & Ảnh giao diện User** *(Hoàn thành: 18/11/2026)*: Lưu `git/commits_Hai.png`, xuất `git/commits_Minh.png` (1920x1080), và chụp đủ 19 ảnh màn hình User (chuẩn hóa tiền tố u1..u12 ánh xạ chuẩn 1:1 theo 12 chức năng trong `final-project.pdf`, có đủ xem/sửa hồ sơ và action menu block bạn bè) lưu vào `docs/user-spec/evidence/` kèm `manifest.json`.
- [x] **Task C4 — Xuất Báo cáo PDF & Đóng gói ZIP Mốc 20%** *(Hoàn thành trước chuyển giao Mốc 80%)*: Hoàn tất ghép giao diện 2 phân hệ, ảnh minh chứng Git và báo cáo Mốc 20%.

---

## 4. Kế hoạch Triển khai Chi tiết Mốc 80% (29/11 – 12/12/2026, gia hạn đến 19/12/2026)

> **Tài liệu hợp đồng đi kèm:** [protocol.md](protocol.md) · [test-checklist.md](test-checklist.md) · [Architecture Decision Records](adr/README.md)  
> **Nguyên tắc chia việc 50/50:** Toàn bộ GĐ1 do **Minh** triển khai (Hải review chéo phần dùng chung) để khóa xong hạ tầng lõi → Chia theo chiều dọc (Hải: DB/Admin Backend + Admin Client; Minh: User Backend + User Client) ở GĐ2–GĐ3 (cân bằng khối lượng bù phần GĐ1 nếu cần) → Kiểm thử E2E, đóng gói `release/` & Báo cáo ở GĐ4.

### 4.1 Giai đoạn 0 — Setup Repository (Không viết code)
- [x] Tạo thư mục `src/server/`, `src/shared/`, `test/`, `release/` (`.gitkeep`), `client.properties.example` và cập nhật `.gitignore`.
- [x] Khởi tạo bộ 8 Architecture Decision Records tại `docs/adr/` (`ADR-001`..`ADR-008`).
- [x] Tạo đặc tả hợp đồng giao thức [protocol.md](protocol.md) và ma trận kiểm thử [test-checklist.md](test-checklist.md).
- [x] Cập nhật [tech-stack.md](tech-stack.md), [plan.md](plan.md) và [README.md](../README.md) đồng bộ Mốc 80%.

### 4.2 Giai đoạn 1 — Khớp nối Hợp đồng & Hạ tầng Lõi (Ngày 1–3 — Minh phụ trách, Hải review chéo)
- [x] **Task S1 (Minh thực hiện, Hải review):** Triển khai `src/shared/` (`SocketAction`, `SocketRequest`, `SocketResponse`, DTO `record`s — cấm `javafx.*`). *(Đã xong trên `feat/server-backend` `f32ac91`)*
- [x] **Task S2 (Minh thực hiện, Hải review):** Cập nhật `pom.xml` bổ sung `junit-jupiter` (`scope=test`), `<testSourceDirectory>test</testSourceDirectory>`, `maven-surefire-plugin` và `maven-shade-plugin` xuất `Server.jar`, `Admin.jar`, `User.jar`. *(Đã xong trên `feat/server-backend` `aab245d`)*
- [x] **Task M1 (Minh):** `ServerApplication`, `ServerLauncher`, `SessionManager` (`ConcurrentHashMap`, Graceful Disconnect), `ClientHandler` (Virtual Threads), `Dispatcher`, `ClientConfig` + `DispatcherTest`. *(Đã xong trên `feat/server-backend` `7c7c88a`)*
- [x] **Task M1b (Minh — chuyển từ H1, Hải review):** `ServerConfig`, `DbConnectionFactory` (pgJDBC), `PasswordUtil` (BCrypt) + `PasswordUtilTest` (và nối `ServerConfig` vào `ServerApplication`).
- [x] **Task M1c (Minh — chuyển từ H2, Hải review):** Tạo `script/seed_demo.sql` (tài khoản `hai.admin`, users mẫu BCrypt thật, quan hệ bạn/FOF, tin nhắn, log 12 tháng). *(Đã kiểm thử sạch trên PostgreSQL 18.4 & xác thực Java BCrypt)*

### 4.3 Giai đoạn 2 — Nghiệp vụ Backend DAO & Service (Ngày 4–7)
- [x] **Task H3 (Hải):** `AdminUserDAO`, `AdminUserService` (lọc/sắp xếp, CRUD, soft delete, khóa/mở khóa + `pg_advisory_xact_lock(-1)`, reset password, lịch sử đăng nhập & bạn bè) + `AdminUserServiceTest`.
- [x] **Task H4 (Hải):** `AdminStatsDAO`, `AdminStatsService`, `AdminRequestHandler` (nhóm chat/thành viên/admin, spam + khóa nhanh ngắt phiên, thống kê đăng ký mới, FOF, người dùng hoạt động, 2 biểu đồ 12 tháng) + `AdminStatsServiceTest`.
- [x] **Task M2 (Minh):** `UserDAO`, `MailService` (Jakarta Mail SMTP), `AuthService` (đăng ký, đăng nhập phân quyền `USER`/`ADMIN`, `OPEN_APP` UUID idempotent, đổi mật khẩu, quên mật khẩu, cập nhật hồ sơ) + `AuthServiceTest`.
- [x] **Task M3 (Minh):** `FriendDAO`, `FriendService` (bạn bè/online, kết bạn, đồng ý/từ chối transaction, hủy kết bạn, block transaction + chặn tìm/kết bạn lại, push lời mời) + `FriendServiceTest`.
- [x] **Task M4 (Minh):** `DirectChatDAO`, `SpamReportDAO`, `LlmService` (`HttpClient` chuẩn OpenAI), `DirectChatService` (1-1 realtime/offline, watermark xóa 1 phía, tìm kiếm cục bộ & toàn cục, spam) + `DirectChatServiceTest`.
- [x] **Task M5 (Minh):** `GroupCryptoService` (AES-GCM DEK/KEK + IV 12-byte), `GroupDAO`, `GroupService`, `UserRequestHandler` (tạo nhóm ≥1 thành viên, đổi tên, thêm/xóa thành viên chỉ Admin nhóm, gán Admin, rời nhóm, chat nhóm realtime/lịch sử giải mã) + `GroupCryptoServiceTest`.

### 4.4 Giai đoạn 3 — Nối Giao diện Client ↔ TCP Server (Ngày 8–10)
- [x] **Task H5 (Hải):** `AdminSocketClient`, `AdminLoginDialog` (`role = 'ADMIN'`), `AdminLauncher`, cập nhật `AdminApplication` & `AdminMainView`.
- [x] **Task H6 (Hải):** Nối toàn bộ 9 màn hình Admin (`src/admin/`) từ `AdminDemoData` sang `AdminSocketClient`.
- [x] **Task M6 (Minh):** `UserSocketClient` (background push listener + giữ `session_id` UUID khi reconnect), nối Auth/Hồ sơ/Quên mật khẩu (`src/user/`).
- [x] **Task M7 (Minh):** Nối toàn bộ Bạn bè, Chat 1-1, Xóa lịch sử, Tìm kiếm, LLM, Báo cáo Spam và Nhóm chat (`src/user/`), thay thế hoàn toàn `ChatMockRepository`.

### 4.5 Giai đoạn 4 — Kiểm thử Tích hợp, Đóng gói JAR & Nộp bài (Ngày 11–13)
- [x] **Task C1 (Chung):** Kiểm thử E2E 3 tiến trình (`Server` + `Admin` + 2 `User`) theo [test-checklist.md](test-checklist.md) và `script/tests/verify-release.ps1`.
- [x] **Task C2 (Minh build, Hải test clean-room):** Đóng gói `release/` (`Server.jar`, `Admin.jar`, `User.jar`, `server.properties.example`, `client.properties`, `run-*.bat`) và kiểm thử sửa file cấu hình chạy ngoài repo.
- [x] **Task H7 (Hải):** Bổ sung 3 ý theo phiếu tự đánh giá: Admin 1.5 khởi tạo lại mật khẩu ngẫu nhiên gửi email (`ADMIN_USER_RESET_PASSWORD` không kèm `newPassword`, dùng chung `MailService` và `PasswordUtil.generateRandomPassword` với User U3), Admin 4.2 lọc báo cáo spam theo email người bị báo cáo (`SpamReportDTO.reportedEmail`, chỉ trả cho Admin), Admin 5.2 lọc người đăng ký mới theo email. Test DB/E2E/UI: [verification-report.md](verification-report.md) mục A1d', A4, A5.
- [ ] **Task C3 (Chung):** Chụp `git/commits_Hai.png`, `git/commits_Minh.png`, quay video demo YouTube, hoàn thiện `BaoCao.pdf` + Báo cáo tự đánh giá và đóng gói ZIP nộp môn học.
