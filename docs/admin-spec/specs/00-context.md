# 00 — NGỮ CẢNH CHUNG CHO CÁC SPEC MỐC 80% CỦA HẢI (H3–H6)

> Tóm tắt một lần để các session sau không phải đọc lại tài liệu gốc. Nguồn: `docs/plan.md` §4, `docs/protocol.md`, `docs/test-checklist.md`, ADR-005, `docs/database/schema.md`, mã trên `main` (PR #7). Nếu mã hoặc tài liệu gốc đổi, tài liệu gốc thắng.

## 1. Sự kiện đã khóa (không thảo luận lại)

- Java 21, Maven, `sourceDirectory=src`, `testSourceDirectory=test`, JUnit 5 + surefire. Package gốc là `server`, `shared`, `admin`, `user` (không phải `com.chatapp.*`).
- TCP thuần, NDJSON 1 dòng/gói, phong bì Gson: request `{action, session_id, payload}`, response `{action, status, error, payload}`. Lỗi trả tiếng Việt, tuyệt đối không lộ stack trace hoặc chi tiết SQL.
- `Dispatcher` đã tự chặn: chưa đăng nhập, `ADMIN_*` mà `!session.isAdmin()`, client gửi `PUSH_*`. **Handler Admin không cần kiểm tra lại quyền ở mức action**; chỉ nhận `BiFunction<SocketRequest, ClientSession, SocketResponse>` qua `dispatcher.register(action, handler)`.
- `ClientSession` có `userId()`, `username()`, `role()`, `sessionId()`. `SessionManager` có `isOnline(id)`, `onlineUserIds()`, `sendToUser(id, resp)`, `forceDisconnect(id, reasonPush)`.
- `DbConnectionFactory.getConnection()` mở kết nối mới; người gọi phải `try-with-resources`. Chưa có connection pool.
- DB: 13 bảng theo `schema.md`. SQL luôn tham số hóa `?`, `setAutoCommit(false)` cho thao tác đa bảng.
- Mật khẩu: `server.util.PasswordUtil` (BCrypt), không bao giờ trả `password_hash` ra client.

## 2. Bảng và quy tắc liên quan H3 (chi tiết xem `schema.md` §2, §4.6, §4.7)

- `users(id, username UNIQUE, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)`. `status ∈ ACTIVE|LOCKED|DELETED`, `role ∈ USER|ADMIN`.
- Email: chuẩn hóa chữ thường + trim; duy nhất **chỉ giữa** các tài khoản chưa `DELETED` (index `uq_users_email_not_deleted`). Phải bắt SQLSTATE `23505` từ DB, không dùng SELECT-rồi-INSERT thay ràng buộc. Username duy nhất toàn bảng kể cả `DELETED`.
- `DELETED` là trạng thái kết thúc: không sửa, không khôi phục, không mở khóa. Xóa mềm chỉ đổi `status`, không xóa bản ghi.
- Khóa/xóa/hạ quyền Admin: trong một transaction, `SELECT pg_advisory_xact_lock(-1::bigint)`, cập nhật, đếm Admin `ACTIVE`; nếu < 1 thì ROLLBACK và báo "Không thể khóa/hạ quyền Admin hoạt động cuối cùng của hệ thống!".
- `login_history(id, user_id, login_time)`; `friendships(user_id_1 < user_id_2, created_at)`; ON DELETE RESTRICT với lịch sử đăng nhập/hoạt động.
- Seed demo (`script/seed_demo.sql`): `hai.admin` / `Admin@123` (ADMIN), các user mẫu / `User@123`, `ngoc.vo` (LOCKED), `dung.do` (DELETED).

## 3. Hợp đồng Admin hiện có

- 16 action `ADMIN_*` trong `SocketAction` (danh mục ở `protocol.md` §2.6). H3 phụ trách 7 action đầu: `ADMIN_USER_LIST`, `_CREATE`, `_UPDATE`, `_CHANGE_STATUS`, `_RESET_PASSWORD`, `_LOGIN_HISTORY`, `_FRIENDS`. `ADMIN_GLOBAL_LOGIN_HISTORY` tuy thuộc H3/H4 nhưng chưa được gán rõ trong `plan.md`.
- DTO dùng chung đã có: `UserDTO`, `LoginHistoryDTO`. **Chưa có** DTO payload cho request của Admin (bộ lọc/sắp xếp danh sách, tạo/sửa user, đổi trạng thái, reset mật khẩu). `protocol.md` cũng chưa định nghĩa JSON payload của các action này.
- Màn hình Admin hiện chạy bằng `AdminUserStore` trong bộ nhớ (dữ liệu từ `AdminDemoData`); các quy tắc kiểm tra ở đó là nguồn tham chiếu cho validate phía Server: username 3–50 ký tự `a–z 0–9 . _ -`, họ tên bắt buộc ≤ 100 ký tự, email ASCII dạng `tên@miền` ≤ 100 ký tự, ngày sinh không trong tương lai, `DELETED` chỉ xem.

## 4. Ràng buộc tiêu chí kiểm thử liên quan (từ `test-checklist.md`)

- `AdminUserServiceTest`: advisory lock chặn khóa/xóa Admin `ACTIVE` cuối cùng.
- A1: lọc tên/username/trạng thái; sắp xếp tên/ngày tạo; thêm/sửa/xóa mềm; khóa/mở khóa; cập nhật mật khẩu; xem lịch sử đăng nhập; xem danh sách bạn bè.
- A2: lịch sử đăng nhập toàn hệ thống, mới nhất trước.
- A4 (liên quan H4): khóa tài khoản thì user đang online bị ngắt phiên ngay, nhận `PUSH_ACCOUNT_LOCKED`.

## 5. Quy ước làm việc

- Hải chỉ **thêm file mới** trong `src/server/admin/` (đề xuất: `dao/`, `service/` hoặc phẳng) và `test/server/admin/`; không sửa `Dispatcher`, `SessionManager`, `shared/`, `pom.xml`. Việc cần sửa các file đó phải qua review của Minh (`AGENTS.md` §1, §6). Chờ Minh xác nhận quy ước này.
- Test tích hợp dùng PostgreSQL local, DB `java_chat_test` đã tạo từ `database.sql` + `seed_demo.sql`. Cấu hình DB lấy từ `server.properties` (đã nằm trong `.gitignore`, nạp bằng `ServerConfig.load()` hoặc `-Dserver.config`); tuyệt đối không hardcode mật khẩu.
- Chạy một lớp test: `mvn -q test -Dtest=AdminUserServiceTest`.

## 6. Quyết định đã chốt (Hải, buổi Bước 0) và điểm còn mở

**Đã chốt:**
1. **Payload:** tạo DTO `record` mới trong `src/shared/dto/` cho request Admin (bộ lọc/sắp xếp, tạo/sửa user, đổi trạng thái, reset mật khẩu) và ghi vào `protocol.md`; Minh review vì đây là vùng chung.
2. **Reset mật khẩu:** Admin nhập mật khẩu mới; Server kiểm tra độ hợp lệ, băm BCrypt, cập nhật; không sinh ngẫu nhiên, không gửi email.
3. **Nối handler:** Hải viết `AdminHandlers.registerAll(Dispatcher, ...)` (file mới); Minh thêm một dòng gọi trong `ServerApplication.main`. Hải không tự sửa `ServerApplication`.

**Đã chốt khi viết spec H3 (30/11/2026, chi tiết ở [h3-admin-user-service.md](h3-admin-user-service.md) §1):**
4. **Khóa tài khoản và phiên:** khóa/xóa xong thì ngắt phiên ngay qua hàm dùng chung `AccountSessionRevoker` (gửi `PUSH_ACCOUNT_LOCKED`); H4 dùng lại.
5. **Dữ liệu test:** dữ liệu riêng tiền tố `h3t_`, Service commit thật, dọn ở `@AfterEach`; tự bỏ qua nếu không có DB.
6. **`ADMIN_GLOBAL_LOGIN_HISTORY`:** thuộc H3 (H3 có 8 action).
7. **Admin tự thao tác:** cấm tự khóa/tự xóa; vẫn được tự sửa hồ sơ và đổi mật khẩu.
8. **Role:** H3 không đổi role; tạo mới luôn là `USER`.
9. **Handler:** H3 viết handler cho 8 action và `AdminHandlers.registerAll`; H4 bổ sung vào đó. *(H4 đổi tên `AdminHandlers` → `AdminRequestHandler`, xem quyết định 16.)*
10. **Mật khẩu:** 6 ký tự đến 72 byte UTF-8, bắt buộc khi tạo user.
11. **Giới hạn kết quả:** không phân trang; lịch sử đăng nhập mặc định 200 dòng, trần 1000.

**Đã chốt khi viết spec H4 (01/12/2026, chi tiết ở [h4-admin-stats-service.md](h4-admin-stats-service.md) §1):**
12. **Lọc/sắp xếp A5–A11:** Server chỉ nhận khoảng ngày, năm, `groupId`, `reportId`; client lọc chuỗi, lọc số `=`/`<`/`>` và sắp xếp.
13. **`ADMIN_SPAM_LOCK_USER`:** payload `{reportId}`; Server lấy `reported_id` rồi gọi lại `AdminUserService.changeStatus(LOCKED)`.
14. **Biểu đồ:** phản hồi `{year, months[12], years}`; `year = null` → năm hiện tại.
15. **Thành viên nhóm `DELETED`:** loại khỏi chi tiết nhóm và `memberCount`; giữ `LOCKED`.
16. **Tên handler (04/12/2026, Minh đồng ý):** theo `plan.md`, `AdminRequestHandler` là cổng vào duy nhất của phân hệ Admin (đổi tên từ `AdminHandlers`), đối xứng `UserRequestHandler`; handler theo nhóm: `AdminUserHandlers` (H3), `AdminStatsHandlers` (H4).

**Đã chốt khi viết spec H5 (07/12/2026, chi tiết ở [h5-admin-socket-client.md](h5-admin-socket-client.md) §1):**
17. **Lớp kết nối:** `admin.AdminSocketClient` riêng theo khuôn `UserSocketClient` nhưng gọn hơn; không import `user.*`, `javafx.*`.
18. **API:** `admin.AdminServiceClient` có 17 hàm `ADMIN_*` + `login`/`logout`, trả `CompletableFuture`; H6 chỉ nối UI.
19. **Mất kết nối:** không tự kết nối lại, không giữ mật khẩu; quay về màn đăng nhập với thông báo, giữ username.
20. **Màn đăng nhập:** một Stage 1000×700, đổi root giữa `AdminLoginDialog` và `AdminMainView`.
21. **Kiểm thử:** Server giả trong `test/admin/` + checklist thủ công với Server thật ngay trong H5.
22. **`OPEN_APP`:** `AuthService.login` chỉ ghi `OPEN_APP` khi `clientType = "USER"`; Admin vẫn ghi `login_history` (Hải sửa, Minh review).
23. **Chạy Admin:** không sửa `pom.xml`; `java -jar target/Admin.jar` hoặc Run `AdminLauncher`.
24. **UI H5:** header danh tính thật, Đăng xuất thật; bỏ chữ "mẫu"/"xem trước"; 9 màn giữ `AdminDemoData` tới H6.

**Đã chốt khi viết spec H6 (08/12/2026, chi tiết ở [h6-admin-screens-wiring.md](h6-admin-screens-wiring.md) §1):**
25. **Lọc A2:** Server lọc họ tên/username/trạng thái qua `AdminUserFilterDTO`; sắp xếp theo tiêu đề cột ở client.
26. **Làm mới:** tải lại mỗi lần chọn trang, nút Làm mới chung (F5), tải lại sau thao tác sửa; không tự tải định kỳ.
27. **Dữ liệu mẫu:** xóa `AdminDemoData`, `AdminUserStore`, `AdminStatistics` và 3 script `check-*.ps1`; logic thuần có JUnit, UI kiểm bằng checklist với Server thật.
28. **Lịch sử đăng nhập:** ComboBox giới hạn 200/500/1000 (A4 và hộp thoại A3), ghi chú khi chạm trần.
29. **Chi tiết nhóm:** bỏ cột trạng thái thành viên, thay bằng Trực tuyến + Ngày tham gia; không sửa `GroupMemberDTO`.
30. **Cột bổ sung:** A2 Trực tuyến, A5 Số thành viên.
31. **Kích hoạt request:** tự động, debounce 300 ms, chỉ khi hợp lệ và đã đổi.
