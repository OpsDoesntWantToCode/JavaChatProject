# H3 — DỊCH VỤ QUẢN LÝ NGƯỜI DÙNG PHÍA SERVER (ADMIN)

> **Trạng thái:** Spec đã duyệt với Hải ngày 30/11/2026; Minh đã đồng ý phần vùng chung (§8) ngày 01/12/2026. Mục 8.1–8.4 đã làm xong.
> **Ngữ cảnh chung:** [00-context.md](00-context.md). Spec này chỉ ghi phần riêng của H3; nếu mâu thuẫn với `schema.md` hoặc `protocol.md` thì tài liệu gốc thắng và phải sửa lại spec.
> **Nhánh:** `feat/admin-db`.
> **Ghi chú 04/12/2026:** trong H4, `AdminHandlers` được đổi tên thành `AdminRequestHandler` (theo `plan.md`, Minh đồng ý). Spec này giữ tên cũ như lúc triển khai H3; tên hiện hành xem [h4-admin-stats-service.md](h4-admin-stats-service.md) quyết định 16.

## 1. Quyết định đã chốt trong buổi viết spec

| # | Điểm | Quyết định |
| :---: | :--- | :--- |
| 4 | Khóa/xóa và phiên | Sau khi `COMMIT` chuyển sang `LOCKED` hoặc `DELETED`, gọi ngay hàm dùng chung `AccountSessionRevoker.revoke(...)` để ngắt phiên và gửi `PUSH_ACCOUNT_LOCKED`. H4 (`ADMIN_SPAM_LOCK_USER`) gọi lại đúng hàm này. |
| 5 | Dữ liệu test | Mỗi test tự tạo dữ liệu riêng (username tiền tố `h3t_`), Service `COMMIT` thật, `@AfterEach` dọn và khôi phục seed đã đụng. Tự bỏ qua test nếu không kết nối được DB. |
| 6 | `ADMIN_GLOBAL_LOGIN_HISTORY` | Thuộc H3. H3 phụ trách **8 action**. |
| 7 | Admin tự thao tác | Cấm tự khóa hoặc tự xóa mềm chính mình. Vẫn được tự sửa hồ sơ và tự đổi mật khẩu. |
| 8 | Vai trò | H3 không đổi role. `ADMIN_USER_CREATE` luôn tạo `role = 'USER'`; `ADMIN_USER_UPDATE` không nhận role. Advisory lock chỉ bảo vệ thao tác khóa/xóa Admin. |
| 9 | Handler socket | H3 viết luôn handler cho 8 action và `AdminHandlers.registerAll(...)`. H4 chỉ bổ sung handler của mình vào cùng `registerAll`. |
| 10 | Mật khẩu | Bắt buộc khi tạo user và khi reset: tối thiểu 6 ký tự, tối đa 72 byte UTF-8, không được toàn khoảng trắng. Không trim mật khẩu. |
| 11 | Giới hạn kết quả | `ADMIN_USER_LIST` và `ADMIN_USER_FRIENDS` trả toàn bộ kết quả khớp bộ lọc. Hai action lịch sử đăng nhập trả tối đa `limit` dòng mới nhất: mặc định 200, trần 1000. |

## 2. Phạm vi

**Trong phạm vi:** 8 action `ADMIN_USER_LIST`, `ADMIN_USER_CREATE`, `ADMIN_USER_UPDATE`, `ADMIN_USER_CHANGE_STATUS`, `ADMIN_USER_RESET_PASSWORD`, `ADMIN_USER_LOGIN_HISTORY`, `ADMIN_USER_FRIENDS`, `ADMIN_GLOBAL_LOGIN_HISTORY`; DAO, Service, kiểm tra dữ liệu, handler, cơ chế ngắt phiên dùng chung và test.

**Ngoài phạm vi:** đổi role; nối UI Admin sang socket (H6); `AdminSocketClient` và đăng nhập Admin (H5); thống kê, nhóm, spam (H4); connection pool; gửi email.

## 3. Tệp cần tạo

Hải chỉ **thêm file mới** trong `src/server/admin/` và `test/server/admin/`. Các file trong `src/shared/` (mục 3.2) và tài liệu chung (mục 8) cần Minh review trước khi merge.

### 3.1 Server (`src/server/admin/`)

| Tệp | Vai trò |
| :--- | :--- |
| `AdminHandlers.java` | `public static void registerAll(Dispatcher dispatcher, DbConnectionFactory db, SessionManager sessions)`: dựng DAO, Service, revoker, handler rồi `dispatcher.register(...)` cho 8 action. Dùng `dispatcher.gson()`. |
| `dao/AdminUserDAO.java` | Toàn bộ SQL của H3. Mỗi phương thức nhận `Connection` từ Service, không tự mở hay commit kết nối. |
| `dao/AdminUserRow.java` | `record` nội bộ một dòng `users` (không có `password_hash`), chỉ dùng trong server. |
| `service/AdminUserService.java` | Nghiệp vụ, transaction, advisory lock, ánh xạ sang DTO. |
| `service/AdminUserValidator.java` | Kiểm tra và chuẩn hóa dữ liệu đầu vào; lớp thuần, không đụng DB, test đơn vị được. |
| `service/AdminServiceException.java` | `RuntimeException` mang thông điệp tiếng Việt an toàn để trả thẳng cho client. |
| `service/AccountSessionRevoker.java` | `@FunctionalInterface`: `boolean revoke(long userId, String newStatus)`, trả `true` nếu user đang online và đã bị ngắt phiên. |
| `service/SessionManagerRevoker.java` | Bản cài đặt thật: gọi `sessions.forceDisconnect(userId, push)` với gói `PUSH_ACCOUNT_LOCKED` (mục 5.4). |
| `handler/AdminUserHandlers.java` | Mỗi action một phương thức `SocketResponse handleX(SocketRequest, ClientSession)`: parse payload → gọi Service → đóng gói phản hồi. |

### 3.2 DTO dùng chung (`src/shared/dto/`, cần Minh review)

Tất cả là Java 21 `record`, không import `javafx.*`. Trường JSON dùng tên trường record (camelCase), giống các DTO đã có.

| DTO | Trường | Dùng cho |
| :--- | :--- | :--- |
| `AdminUserFilterDTO` | `String fullName, String username, String status, String sortBy, String sortDir` | `ADMIN_USER_LIST` |
| `AdminUserCreateDTO` | `String username, String fullName, String address, String dobIso, String gender, String email, String password` | `ADMIN_USER_CREATE` |
| `AdminUserUpdateDTO` | `long userId, String username, String fullName, String address, String dobIso, String gender, String email` | `ADMIN_USER_UPDATE` |
| `AdminUserStatusDTO` | `long userId, String status` | `ADMIN_USER_CHANGE_STATUS` |
| `AdminPasswordResetDTO` | `long userId, String newPassword` | `ADMIN_USER_RESET_PASSWORD` |
| `AdminUserRefDTO` | `long userId, Integer limit` | `ADMIN_USER_LOGIN_HISTORY` (có `limit`), `ADMIN_USER_FRIENDS` (bỏ qua `limit`) |
| `AdminLoginHistoryFilterDTO` | `String username, String fromDate, String toDate, Integer limit` | `ADMIN_GLOBAL_LOGIN_HISTORY` |
| `AccountLockedPushDTO` | `String status, String message` | Payload của `PUSH_ACCOUNT_LOCKED` |

Phản hồi dùng lại `UserDTO` và `LoginHistoryDTO` đã có, không tạo DTO phản hồi mới.

### 3.3 Test (`test/server/admin/`)

| Tệp | Loại | Cần DB |
| :--- | :--- | :---: |
| `service/AdminUserValidatorTest.java` | Đơn vị | Không |
| `service/AdminUserServiceTest.java` | Tích hợp (tiêu chí bắt buộc trong `test-checklist.md`) | Có |
| `handler/AdminUserHandlersTest.java` | Đơn vị qua `Dispatcher` (payload sai, thiếu trường) | Không |

## 4. Hợp đồng socket

Envelope theo `protocol.md` §1. Mọi payload request là JSON object; thiếu payload hoặc sai kiểu → `ERROR` "Dữ liệu yêu cầu không hợp lệ.". Dispatcher đã chặn chưa đăng nhập và không phải Admin.

| Action | Payload request | Payload `SUCCESS` |
| :--- | :--- | :--- |
| `ADMIN_USER_LIST` | `AdminUserFilterDTO` (cho phép `{}` hoặc `null` = không lọc) | `{"users": [UserDTO...]}` |
| `ADMIN_USER_CREATE` | `AdminUserCreateDTO` | `{"user": UserDTO}` |
| `ADMIN_USER_UPDATE` | `AdminUserUpdateDTO` | `{"user": UserDTO}` |
| `ADMIN_USER_CHANGE_STATUS` | `AdminUserStatusDTO` | `{"user": UserDTO, "sessionRevoked": true/false}` |
| `ADMIN_USER_RESET_PASSWORD` | `AdminPasswordResetDTO` | `{"userId": 5}` |
| `ADMIN_USER_LOGIN_HISTORY` | `AdminUserRefDTO` | `{"history": [LoginHistoryDTO...]}` |
| `ADMIN_USER_FRIENDS` | `AdminUserRefDTO` | `{"friends": [UserDTO...]}` |
| `ADMIN_GLOBAL_LOGIN_HISTORY` | `AdminLoginHistoryFilterDTO` (cho phép `{}`) | `{"history": [LoginHistoryDTO...]}` |

Ví dụ:

```json
{"action":"ADMIN_USER_CHANGE_STATUS","session_id":"…","payload":{"userId":7,"status":"LOCKED"}}
{"action":"ADMIN_USER_CHANGE_STATUS","status":"SUCCESS","error":null,"payload":{"user":{"id":7,"username":"ngoc.vo","status":"LOCKED","online":false},"sessionRevoked":true}}
```

**Định dạng giá trị trong `UserDTO` / `LoginHistoryDTO`:**
- Thời điểm (`createdAtIso`, `lastSeenAtIso`, `loginTimeIso`): ISO-8601 có offset, quy đổi về `Asia/Ho_Chi_Minh`, ví dụ `2026-11-28T09:30:00+07:00`. Giá trị `NULL` → `null`.
- `dobIso`: `yyyy-MM-dd` hoặc `null`. `gender`: `MALE|FEMALE|OTHER` hoặc `null`.
- `online`: `sessions.isOnline(id)` tại thời điểm truy vấn.
- Không bao giờ có `password_hash`.

## 5. Nghiệp vụ từng action

Mọi chuỗi văn bản đầu vào được `strip()`; chuỗi rỗng sau `strip()` coi như `null` (trừ mật khẩu). `ZoneId` nghiệp vụ là `Asia/Ho_Chi_Minh`; Service nhận `Clock` để test được ngày "hôm nay".

### 5.1 `ADMIN_USER_LIST`

- Lọc kết hợp AND, không phân biệt hoa thường, dạng "chứa chuỗi":
  - `fullName` → `full_name ILIKE ?`; `username` → `username ILIKE ?`. Escape `\`, `%`, `_` trong chuỗi người dùng trước khi bọc `%…%`, SQL dùng `ESCAPE '\'`.
  - `status` ∈ `ACTIVE|LOCKED|DELETED` hoặc `null` (tất cả, **gồm cả DELETED**). Giá trị khác → lỗi.
- Sắp xếp: `sortBy` ∈ `FULL_NAME|CREATED_AT` (mặc định `CREATED_AT`), `sortDir` ∈ `ASC|DESC` (mặc định `DESC`). Khóa phụ luôn là `id` cùng chiều để thứ tự ổn định. `FULL_NAME` sắp theo `lower(full_name)`; UI có thể sắp lại bằng `Collator vi-VN` ở phía client.
- **Không nối chuỗi từ input vào SQL.** `ORDER BY` không tham số hóa được nên DAO giữ 4 hằng chuỗi SQL dựng sẵn và chọn bằng `switch` trên giá trị đã kiểm tra.

```sql
SELECT id, username, full_name, address, dob, gender, email, status, role, last_seen_at, created_at
FROM users
WHERE (CAST(? AS TEXT) IS NULL OR full_name ILIKE ? ESCAPE '\')
  AND (CAST(? AS TEXT) IS NULL OR username  ILIKE ? ESCAPE '\')
  AND (CAST(? AS TEXT) IS NULL OR status = ?)
ORDER BY created_at DESC, id DESC   -- một trong 4 biến thể cố định
```

### 5.2 `ADMIN_USER_CREATE`

1. Kiểm tra bằng `AdminUserValidator` (mục 6). Username và email chuyển chữ thường.
2. `hash = PasswordUtil.hashPassword(password)` **trước** khi mở transaction (BCrypt chậm, không giữ kết nối).
3. `INSERT INTO users (username, password_hash, full_name, address, dob, gender, email) VALUES (?,?,?,?,?,?,?) RETURNING …`. `status`, `role`, `created_at` lấy mặc định của DB (`ACTIVE`, `USER`, `NOW()`).
4. Bắt SQLSTATE `23505`, phân biệt theo tên ràng buộc (`PSQLException.getServerErrorMessage().getConstraint()`):
   - `uq_users_username` → "Username đã được sử dụng, kể cả ở tài khoản đã xóa."
   - `uq_users_email_not_deleted` → "Email đang được sử dụng bởi tài khoản hoạt động hoặc bị khóa."
   - Không dùng SELECT-rồi-INSERT để thay ràng buộc. Email trùng với tài khoản `DELETED` là hợp lệ.
5. SQLSTATE `23514` (vi phạm CHECK, lẽ ra validator đã chặn) → "Dữ liệu người dùng không hợp lệ." và log `WARNING`.

### 5.3 `ADMIN_USER_UPDATE`

1. Validate như tạo mới, trừ mật khẩu. `userId > 0`.
2. Transaction: `SELECT … FROM users WHERE id = ? FOR UPDATE`.
   - Không có → "Không tìm thấy người dùng đã chọn."
   - `status = 'DELETED'` → "Tài khoản đã xóa chỉ được xem, không thể sửa hoặc khôi phục."
3. `UPDATE users SET username=?, full_name=?, address=?, dob=?, gender=?, email=? WHERE id=?`. Không đụng `status`, `role`, `password_hash`, `created_at`.
4. Xử lý `23505`/`23514` như 5.2; lỗi thì `ROLLBACK`.

### 5.4 `ADMIN_USER_CHANGE_STATUS`

Chuyển trạng thái hợp lệ:

| Từ \ Sang | `ACTIVE` | `LOCKED` | `DELETED` |
| :--- | :---: | :---: | :---: |
| `ACTIVE` | lỗi "đã ở trạng thái này" | ✔ | ✔ |
| `LOCKED` | ✔ (mở khóa) | lỗi "đã ở trạng thái này" | ✔ |
| `DELETED` | lỗi kết thúc | lỗi kết thúc | lỗi kết thúc |

Các bước (một transaction, `setAutoCommit(false)`):

1. Kiểm tra trước khi mở kết nối: `status` hợp lệ; nếu `userId == actor.userId()` và trạng thái mới khác `ACTIVE` → "Không thể tự khóa hoặc xóa tài khoản của chính mình."
2. `SELECT pg_advisory_xact_lock(-1::bigint)` — **luôn lấy** cho mọi lần đổi trạng thái (rẻ, tránh phải đọc role trước khi khóa).
3. `SELECT status, role FROM users WHERE id = ? FOR UPDATE`; không có → lỗi không tìm thấy; kiểm tra bảng chuyển trạng thái.
4. `UPDATE users SET status = ? WHERE id = ?`.
5. Nếu `role = 'ADMIN'` và trạng thái mới khác `ACTIVE`: `SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'`; nếu `< 1` → `ROLLBACK`, lỗi "Không thể khóa/hạ quyền Admin hoạt động cuối cùng của hệ thống!" (giữ nguyên câu của `schema.md` §4.6).
6. `COMMIT`.
7. **Sau khi COMMIT**, nếu trạng thái mới là `LOCKED` hoặc `DELETED`: gọi `revoker.revoke(userId, newStatus)`. Lỗi khi ngắt phiên chỉ log `WARNING`, không đảo ngược thao tác đã commit. `sessionRevoked` trong phản hồi = `forceDisconnect` trả `true`.
8. Log `INFO`: `Admin <actorId> đổi trạng thái user <id>: <cũ> -> <mới>`.

**`SessionManagerRevoker`:** dựng `SocketResponse.success(PUSH_ACCOUNT_LOCKED, gson.toJsonTree(new AccountLockedPushDTO(status, message)))` với:
- `LOCKED` → "Tài khoản của bạn đã bị quản trị viên khóa."
- `DELETED` → "Tài khoản của bạn đã bị quản trị viên xóa."

Dùng một action `PUSH_ACCOUNT_LOCKED` cho cả hai trường hợp, phân biệt bằng `payload.status`, để không phải thêm `SocketAction` mới. `revoke` trả về kết quả của `forceDisconnect`.

### 5.5 `ADMIN_USER_RESET_PASSWORD`

1. Validate mật khẩu (mục 6), `userId > 0`. Băm BCrypt **trước** transaction.
2. Transaction: `SELECT status … FOR UPDATE`; không có → lỗi không tìm thấy; `DELETED` → lỗi kết thúc. `LOCKED` vẫn được đổi mật khẩu.
3. `UPDATE users SET password_hash = ? WHERE id = ?`; `COMMIT`.
4. Không ngắt phiên đang mở, không gửi email. Không log mật khẩu hay hash.

### 5.6 `ADMIN_USER_LOGIN_HISTORY`

- `userId > 0`; user không tồn tại → lỗi không tìm thấy. User `LOCKED`/`DELETED` vẫn xem được.
- `limit`: `null` → 200; ngoài `[1, 1000]` → "Giới hạn số dòng phải từ 1 đến 1000.".

```sql
SELECT lh.id, lh.user_id, u.username, u.full_name, lh.login_time
FROM login_history lh JOIN users u ON u.id = lh.user_id
WHERE lh.user_id = ?
ORDER BY lh.login_time DESC, lh.id DESC
LIMIT ?
```

### 5.7 `ADMIN_USER_FRIENDS`

- `userId > 0`; không tồn tại → lỗi không tìm thấy.
- Chủ hồ sơ `DELETED` → `SUCCESS` với `friends: []` (UI tự hiển thị giải thích vì đã biết trạng thái của dòng đang chọn).
- Loại bạn `DELETED`, giữ bạn `LOCKED` (`admin-screens.md` §2 mục 11). Sắp `lower(full_name), id`. `online` lấy từ `SessionManager`.

```sql
SELECT u.id, u.username, u.full_name, u.address, u.dob, u.gender, u.email, u.status, u.role, u.last_seen_at, u.created_at
FROM friendships f
JOIN users u ON u.id = CASE WHEN f.user_id_1 = ? THEN f.user_id_2 ELSE f.user_id_1 END
WHERE (f.user_id_1 = ? OR f.user_id_2 = ?) AND u.status <> 'DELETED'
ORDER BY lower(u.full_name), u.id
```

### 5.8 `ADMIN_GLOBAL_LOGIN_HISTORY`

- `username`: lọc "chứa chuỗi", không phân biệt hoa thường, escape như 5.1.
- `fromDate`, `toDate`: `yyyy-MM-dd` hoặc `null`; tính **cả hai ngày biên** theo giờ Việt Nam: `login_time >= from 00:00+07` và `login_time < (to + 1 ngày) 00:00+07`. Sai định dạng → "Ngày không hợp lệ, cần định dạng yyyy-MM-dd."; `fromDate > toDate` → "Ngày bắt đầu không được sau ngày kết thúc."
- `limit` như 5.6. Mới nhất trước.

```sql
SELECT lh.id, lh.user_id, u.username, u.full_name, lh.login_time
FROM login_history lh JOIN users u ON u.id = lh.user_id
WHERE (CAST(? AS TEXT) IS NULL OR u.username ILIKE ? ESCAPE '\')
  AND (CAST(? AS TIMESTAMPTZ) IS NULL OR lh.login_time >= ?)
  AND (CAST(? AS TIMESTAMPTZ) IS NULL OR lh.login_time <  ?)
ORDER BY lh.login_time DESC, lh.id DESC
LIMIT ?
```

## 6. Quy tắc kiểm tra (`AdminUserValidator`)

Khớp `AdminUserStore` hiện có và ràng buộc CHECK trong `script/database.sql`.

| Trường | Quy tắc | Thông điệp lỗi |
| :--- | :--- | :--- |
| `username` | strip, chữ thường, khớp `[a-z0-9_.-]{3,50}` | "Username cần 3–50 ký tự: a–z, 0–9, dấu chấm, gạch dưới hoặc gạch ngang." |
| `fullName` | strip, bắt buộc, ≤ 100 code point | "Họ tên bắt buộc nhập, tối đa 100 ký tự." |
| `email` | strip, chữ thường, ≤ 100 ký tự, chỉ ASCII in được `[!-~]+`, dạng `[^@\s]+@[^@\s]+\.[^@\s]+` | "Email cần đúng dạng tên@miền, dùng ký tự ASCII và tối đa 100 ký tự." |
| `address` | strip, rỗng → `null`, ≤ 255 ký tự | "Địa chỉ tối đa 255 ký tự." |
| `dobIso` | `null` hoặc `yyyy-MM-dd` hợp lệ, không sau hôm nay (giờ VN) | "Ngày sinh không hợp lệ hoặc nằm trong tương lai." |
| `gender` | `null` hoặc `MALE|FEMALE|OTHER` | "Giới tính không hợp lệ." |
| `password` / `newPassword` | không `null`, không toàn khoảng trắng, ≥ 6 code point, ≤ 72 byte UTF-8; **không** strip | "Mật khẩu cần tối thiểu 6 ký tự và tối đa 72 byte." |
| `status` | `ACTIVE|LOCKED|DELETED` (chữ hoa chính xác) | "Trạng thái không hợp lệ." |
| `userId` | `> 0` | "Không tìm thấy người dùng đã chọn." |

## 7. Xử lý lỗi, transaction, logging

- **Luồng lỗi:** Validator/Service ném `AdminServiceException(message)` → handler trả `SocketResponse.error(action, message)`. `SQLException` không lường trước → Service log `SEVERE` (kèm action, không kèm dữ liệu nhạy cảm) rồi ném `AdminServiceException("Lỗi cơ sở dữ liệu, vui lòng thử lại sau.")`. `JsonParseException` hoặc payload `null` khi bắt buộc → "Dữ liệu yêu cầu không hợp lệ.". Không có stack trace hay chi tiết SQL trong `error`.
- **Transaction:** Service mở `Connection` bằng `try-with-resources`, `setAutoCommit(false)` cho thao tác ghi, `commit()` khi thành công, `rollback()` trong `catch` rồi ném lại. Thao tác chỉ đọc dùng auto-commit.
- **Ngắt phiên ngoài transaction:** chỉ gọi `revoker` sau `commit()` thành công; không giữ advisory lock trong lúc ghi socket.
- **Không log** mật khẩu, hash, email đầy đủ trong `WARNING/SEVERE`.
- **Hàm khởi tạo Service:** `AdminUserService(DbConnectionFactory db, AdminUserDAO dao, LongPredicate isOnline, AccountSessionRevoker revoker, Clock clock)` để test truyền `id -> false`, revoker ghi lại lời gọi và `Clock` cố định.

## 8. Thay đổi vùng chung (Minh đã đồng ý 01/12/2026)

1. 8 DTO mới trong `src/shared/dto/` (mục 3.2). **Đã xong.**
2. `docs/protocol.md`: thêm mục **§2.7 Payload Admin H3** (bảng mục 4 của spec này) và 8 DTO mới vào §3; ghi payload `PUSH_ACCOUNT_LOCKED` = `AccountLockedPushDTO`. **Đã xong.**
3. `ServerApplication.main`: **đã xong 01/12/2026**, Minh xác nhận cho Hải và Claude tự sửa. Mục đích: không có dòng này thì 8 action Admin H3 không được đăng ký, Dispatcher trả "not supported". Thay đổi gồm 2 import (`server.admin.AdminHandlers`, `server.dao.DbConnectionFactory`) và một lời gọi, đặt sau khi tạo `dispatcher`: sau khi tạo `dispatcher`:
   ```java
   AdminHandlers.registerAll(dispatcher, new DbConnectionFactory(config), sessionManager);
   ```
4. `docs/plan.md`: tick Task H3 khi xong (bước 5 của `workflow.md`).

## 9. Kế hoạch test

### 9.1 Chuẩn bị DB cho test tích hợp

- DB `java_chat_test` đã tạo từ `script/database.sql` + `script/seed_demo.sql`.
- Test đọc `ServerConfig.load()` lấy host/port/user/password, rồi **ép tên DB** thành `java_chat_test` bằng `new ServerConfig.DbConfig(host, port, "java_chat_test", username, password)`. Không bao giờ chạy trên `java_chat_db`.
- `@BeforeAll`: `Assumptions.assumeTrue(verifyConnection thành công)`; không kết nối được thì test bị bỏ qua, không đỏ build.
- Dữ liệu test: username `h3t_` + 6 ký tự hex ngẫu nhiên, email `<username>@h3.test`. Admin thứ hai cho test được chèn bằng SQL trực tiếp trong test (vì Service không tạo được ADMIN).
- `@AfterEach`, theo thứ tự: xóa `login_history`, `friendships` của user `h3t_%`, rồi `DELETE FROM users WHERE username LIKE 'h3t\_%'`; `UPDATE users SET status = 'ACTIVE' WHERE username = 'hai.admin'`.

### 9.2 `AdminUserValidatorTest` (không DB)

- Username: biên 3/50 ký tự, chữ hoa → chuyển thường, ký tự lạ bị từ chối.
- Email: trim + chữ thường; ký tự không ASCII; thiếu `@`/miền; 101 ký tự.
- Ngày sinh: hôm nay hợp lệ, ngày mai bị từ chối (dùng `Clock` cố định); sai định dạng.
- Mật khẩu: 5 ký tự bị từ chối, 6 ký tự hợp lệ; 24 ký tự `ệ` (72 byte) hợp lệ, 25 ký tự (75 byte) bị từ chối; toàn khoảng trắng bị từ chối; không bị strip.
- Escape LIKE: `a%b_c\d` → `a\%b\_c\\d`.

### 9.3 `AdminUserServiceTest` (DB)

| # | Kịch bản | Kỳ vọng |
| :---: | :--- | :--- |
| 1 | Lọc `fullName` + `username` + `status` | Kết hợp AND, không phân biệt hoa thường; `%`, `_` được hiểu là ký tự thường |
| 2 | Sắp `FULL_NAME ASC`, `CREATED_AT DESC` | Thứ tự đúng, khóa phụ `id` ổn định |
| 3 | Tạo user hợp lệ | `ACTIVE`, `USER`, email chữ thường, `PasswordUtil.verifyPassword` đúng với hash trong DB |
| 4 | Tạo trùng username `dung.do` (DELETED) | Lỗi username |
| 5 | Tạo trùng email user `ACTIVE`; tạo trùng email `dung.do@example.test` (DELETED) | Lỗi email; trường hợp sau thành công |
| 6 | Sửa user `DELETED`; sửa sang email đang dùng | Hai lỗi tương ứng, dữ liệu không đổi |
| 7 | Khóa → mở khóa → xóa mềm user test | Revoker được gọi với `LOCKED` rồi `DELETED`, không gọi khi mở khóa |
| 8 | Đổi `DELETED` → `ACTIVE`; đổi sang trạng thái hiện tại | Lỗi |
| 9 | Actor tự khóa chính mình | Lỗi tự thao tác |
| 10 | Khóa `hai.admin` khi là Admin `ACTIVE` duy nhất (actor là user thường) | Lỗi Admin cuối cùng, `status` vẫn `ACTIVE` |
| 11 | **Đồng thời:** có Admin test `T`; hai luồng cùng lúc (`CountDownLatch`) khóa `hai.admin` và khóa `T` | Đúng một luồng thành công, luồng kia nhận lỗi Admin cuối cùng; sau cùng còn đúng 1 Admin `ACTIVE` |
| 12 | Reset mật khẩu user test; reset user `DELETED`; mật khẩu 5 ký tự | Hash mới verify đúng; hai trường hợp sau lỗi |
| 13 | Lịch sử đăng nhập theo user, `limit = 2` | Đúng 2 dòng mới nhất, giảm dần |
| 14 | Lịch sử toàn cục lọc username + khoảng ngày có bản ghi `23:59+07` ở ngày cuối và `00:00+07` ở ngày đầu | Cả hai bản ghi biên được tính; `fromDate > toDate` lỗi |
| 15 | Bạn bè: user test có bạn `ACTIVE`, `LOCKED`, `DELETED`; chủ hồ sơ `DELETED` | Trả bạn `ACTIVE` + `LOCKED`; chủ đã xóa trả rỗng |

### 9.4 `AdminUserHandlersTest` (không DB)

- Đăng ký handler vào `Dispatcher` mới với Service trỏ tới cổng PostgreSQL không tồn tại.
- Payload `null`, payload sai kiểu (`"userId": "abc"`), `status` lạ → `ERROR` với thông điệp tiếng Việt, không chứa `Exception`, `SQL`, `org.postgresql`.
- Lỗi DB (không kết nối được) → `ERROR` "Lỗi cơ sở dữ liệu, vui lòng thử lại sau.".

### 9.5 Lệnh chạy

```powershell
mvn -q test -Dtest=AdminUserValidatorTest
mvn -q test -Dtest=AdminUserServiceTest
mvn -q test -Dtest=AdminUserHandlersTest
mvn -q test
```

## 10. Tiêu chí hoàn thành

- [ ] 8 action đăng ký qua `AdminHandlers.registerAll`, gọi thử qua `Dispatcher` trả đúng payload mục 4.
- [ ] Toàn bộ SQL nằm trong `AdminUserDAO`, dùng `PreparedStatement` và `?`; không nối chuỗi input vào SQL.
- [ ] Khóa/xóa Admin `ACTIVE` cuối cùng bị chặn bằng `pg_advisory_xact_lock(-1::bigint)`, kể cả khi hai yêu cầu đến đồng thời (test #11).
- [ ] Khóa/xóa user đang online thì user bị ngắt phiên và nhận `PUSH_ACCOUNT_LOCKED` (hàm dùng chung cho H4).
- [ ] Không trả hoặc log `password_hash`, mật khẩu, stack trace, chi tiết SQL.
- [ ] Ba lớp test ở mục 9 xanh trên `java_chat_test`; `mvn -q test` toàn dự án không đỏ.
- [ ] Đã gửi Minh review phần vùng chung ở mục 8.

## 11. Rủi ro và giới hạn đã biết

- **Đua giữa đăng nhập và khóa:** nếu `AuthService` (của Minh) đọc `ACTIVE` ngay trước khi Admin commit `LOCKED` và đăng ký phiên ngay sau khi revoker chạy, user bị khóa vẫn có thể online. Đề nghị Minh kiểm tra lại `status` sau khi `sessionManager.register(...)`; H3 không xử lý ở phía mình.
- **Sắp xếp tên tiếng Việt:** `lower(full_name)` phụ thuộc collation của DB, có thể không đúng thứ tự từ điển tiếng Việt; UI có thể sắp lại bằng `Collator`.
- **Không có connection pool:** mỗi request mở một kết nối mới; chấp nhận được với quy mô đồ án.
- **Advisory lock toàn cục:** mọi lần đổi trạng thái đi tuần tự qua một khóa; với lưu lượng Admin rất nhỏ thì không đáng kể.
