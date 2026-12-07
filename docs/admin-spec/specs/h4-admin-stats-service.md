# H4 — DỊCH VỤ NHÓM, SPAM VÀ THỐNG KÊ PHÍA SERVER (ADMIN)

> **Trạng thái:** Spec đã duyệt với Hải ngày 04/12/2026 (bản nháp 01/12/2026). Minh đã đồng ý toàn bộ phần vùng chung (§8: 4 DTO, `protocol.md` §2.8, đổi tên `AdminRequestHandler` và sửa `ServerApplication`) ngày 04/12/2026.
> **Ngữ cảnh chung:** [00-context.md](00-context.md). Tái sử dụng hạ tầng của [h3-admin-user-service.md](h3-admin-user-service.md). Nếu mâu thuẫn với `schema.md`, `protocol.md` hoặc `admin-screens.md` thì tài liệu gốc thắng và phải sửa lại spec.
> **Nhánh:** `feat/admin-db`.

## 1. Quyết định đã chốt trong buổi viết spec

| # | Điểm | Quyết định |
| :---: | :--- | :--- |
| 12 | Lọc/sắp xếp ở đâu | **Server** chỉ nhận tham số làm thay đổi phép tính hoặc tập dữ liệu: khoảng ngày (A6, A7, A9), năm (A10, A11), `groupId`, `reportId`. Server trả thứ tự mặc định ổn định. **Client** lọc chuỗi (họ tên, tên nhóm, username), lọc số `=`/`<`/`>` (A8, A9) và sắp xếp bằng tiêu đề cột, dùng lại logic sẵn có trong các View. Khác H3 có chủ đích: lọc tức thì khi gõ, dữ liệu nhỏ, không phân trang. |
| 13 | `ADMIN_SPAM_LOCK_USER` | Payload `{reportId}`. Server tự lấy `reported_id` từ `spam_reports` (không thể khóa nhầm người báo cáo) rồi gọi lại `AdminUserService.changeStatus(actorId, (reportedId, "LOCKED"))` của H3. Advisory lock, chặn Admin cuối cùng, cấm tự khóa, ngắt phiên + `PUSH_ACCOUNT_LOCKED` đều dùng lại, không viết lại. |
| 14 | Danh sách năm của biểu đồ | Kèm trong phản hồi: `{year, months: [12 MonthCountDTO], years: [...]}`. `years` = năm hiện tại ∪ các năm có dữ liệu của biểu đồ đó, giảm dần. `year = null` → năm hiện tại (theo `Clock`, giờ VN). Không thêm `SocketAction`. |
| 15 | Thành viên nhóm `DELETED` | Loại khỏi chi tiết nhóm và không tính vào `memberCount`. Thành viên `LOCKED` vẫn hiển thị và được tính. Không đổi `GroupMemberDTO`. |
| 16 | Tên lớp handler (04/12/2026, Minh đã đồng ý) | Thống nhất theo `plan.md`: `AdminRequestHandler` là **cổng vào duy nhất** của phân hệ Admin (đổi tên từ `AdminHandlers` của H3), đối xứng với `UserRequestHandler` của Minh. Handler theo nhóm chức năng: `AdminUserHandlers` (H3), `AdminStatsHandlers` (H4), cùng tiền tố với Service/DAO tương ứng. |

Các quy tắc trạng thái của thống kê đã chốt từ trước ở `admin-screens.md` §2 (mục 9–11) và được áp dụng nguyên văn:
- A7/A10 tính mọi tài khoản theo ngày đăng ký, kể cả hiện đã `LOCKED`/`DELETED`.
- A9/A11 giữ sự kiện của tài khoản hiện đã khóa/xóa; A9 chỉ trả user có ít nhất một chỉ số > 0 trong khoảng chọn.
- A8 loại `DELETED` ở **cả** chủ thể, nút trung gian và đích; giữ `LOCKED`.

## 2. Phạm vi

**Trong phạm vi:** 9 action `ADMIN_GROUP_LIST`, `ADMIN_GROUP_DETAIL`, `ADMIN_SPAM_LIST`, `ADMIN_SPAM_LOCK_USER`, `ADMIN_NEW_USERS_STATS`, `ADMIN_FRIEND_STATS`, `ADMIN_ACTIVE_USERS_STATS`, `ADMIN_CHART_REGISTRATIONS`, `ADMIN_CHART_ACTIVITY`; DAO, Service, handler, đổi tên `AdminHandlers` thành `AdminRequestHandler` và đăng ký vào đó, test.

**Ngoài phạm vi:** sửa nhóm từ phía Admin hệ thống; xử lý/đóng báo cáo spam (không có cột trạng thái báo cáo); ghi `activity_logs` (`OPEN_APP` là việc của Minh, M2); nối UI (H6); `AdminSocketClient` (H5); refactor lại mã H3.

## 3. Tệp cần tạo

### 3.1 Server (`src/server/admin/`)

| Tệp | Vai trò |
| :--- | :--- |
| `dao/AdminStatsDAO.java` | Toàn bộ SQL của H4 (mục 5). Nhận `Connection` từ Service, không tự mở/commit. Không bao giờ `SELECT wrapped_encryption_key` hay nội dung tin nhắn. |
| `dao/AdminStatsRows.java` | Các `record` nội bộ: `GroupRow`, `GroupMemberRow`, `SpamRow`, `FriendStatsRow(AdminUserRow user, int direct, int fof)`, `ActivityRow(AdminUserRow user, int opens, int partners, int groups)`. Dòng user dùng lại `AdminUserRow` của H3. |
| `service/AdminStatsService.java` | Validate tham số, mở kết nối auto-commit (chỉ đọc), ánh xạ DTO, ghép 12 tháng; `lockReportedUser` ủy quyền cho `AdminUserService`. |
| `service/AdminMapping.java` | `static String iso(OffsetDateTime)` và `static UserDTO userDto(AdminUserRow, boolean online)` — cùng định dạng H3 (ISO có offset `+07:00`, cắt giây). H3 không bắt buộc chuyển sang dùng lớp này. |
| `handler/AdminStatsHandlers.java` | Mỗi action một phương thức `SocketResponse handleX(SocketRequest, ClientSession)`, cùng khuôn `respond`/`parse` của `AdminUserHandlers`. |

**Đổi tên điểm nối (quyết định 16):**

| Việc | Chi tiết |
| :--- | :--- |
| `AdminHandlers.java` → `AdminRequestHandler.java` | Dùng `git mv` để giữ lịch sử. Đổi tên lớp, giữ nguyên chữ ký `public static void registerAll(Dispatcher, DbConnectionFactory, SessionManager)`, cập nhật Javadoc: "Cổng vào duy nhất của phân hệ Admin: đăng ký mọi action `ADMIN_*` vào `Dispatcher`." |
| Bổ sung trong `registerAll` | Dựng `AdminStatsService(db, new AdminStatsDAO(), sessions::isOnline, userService, clock)` (dùng chung `userService` và `clock` đã có) và `AdminStatsHandlers`, rồi đăng ký 9 action H4 sau 8 action H3. |
| `ServerApplication.java` | Đổi import và lời gọi (mục 8.5). |
| `test/server/admin/handler/AdminUserHandlersTest.java` | Đổi import và lời gọi `AdminHandlers.registerAll` → `AdminRequestHandler.registerAll`; không đổi gì khác. |

Sau khi đổi, phải không còn chuỗi `AdminHandlers` nào trong `src/` và `test/` (kiểm bằng grep; `AdminUserHandlers` và `AdminStatsHandlers` là tên khác, không tính).

Kiến trúc kết quả, đối xứng với `UserRequestHandler` của Minh (M5):

```
Dispatcher
 └─ AdminRequestHandler.registerAll(...)          ← cổng vào phân hệ Admin (tên trong plan.md)
      ├─ AdminUserHandlers  → AdminUserService  → AdminUserDAO    (H3, 8 action)
      └─ AdminStatsHandlers → AdminStatsService → AdminStatsDAO   (H4, 9 action)
```

### 3.2 DTO request dùng chung (`src/shared/dto/`, Minh đã đồng ý 04/12/2026)

| DTO | Trường | Dùng cho |
| :--- | :--- | :--- |
| `AdminDateRangeDTO` | `String fromDate, String toDate` | `ADMIN_SPAM_LIST`, `ADMIN_NEW_USERS_STATS`, `ADMIN_ACTIVE_USERS_STATS` |
| `AdminGroupRefDTO` | `long groupId` | `ADMIN_GROUP_DETAIL` |
| `AdminSpamLockDTO` | `long reportId` | `ADMIN_SPAM_LOCK_USER` |
| `AdminYearDTO` | `Integer year` | `ADMIN_CHART_REGISTRATIONS`, `ADMIN_CHART_ACTIVITY` |

Phản hồi dùng lại DTO đã có: `GroupDTO`, `GroupMemberDTO`, `SpamReportDTO`, `UserDTO`, `FriendStatsDTO`, `ActiveUserStatsDTO`, `MonthCountDTO`. Phần bọc ngoài (`{"groups": …}`, `{year, months, years}`) do handler dựng bằng `JsonObject`, không tạo DTO phản hồi mới.

### 3.3 Test (`test/server/admin/`)

| Tệp | Loại | Cần DB |
| :--- | :--- | :---: |
| `service/AdminStatsServiceTest.java` | Tích hợp (tiêu chí bắt buộc trong `test-checklist.md` §1) | Có |
| `handler/AdminStatsHandlersTest.java` | Đơn vị qua `Dispatcher` (payload sai, tham số sai, lỗi DB) | Không |

## 4. Hợp đồng socket

Envelope theo `protocol.md` §1. Payload sai kiểu → `ERROR` "Dữ liệu yêu cầu không hợp lệ.". "Tùy chọn" nghĩa là chấp nhận `null` hoặc `{}`.

| Action | Payload request | Payload `SUCCESS` | Thứ tự mặc định |
| :--- | :--- | :--- | :--- |
| `ADMIN_GROUP_LIST` | không dùng (bỏ qua) | `{"groups": [GroupDTO...]}` | `created_at DESC, id DESC` |
| `ADMIN_GROUP_DETAIL` | `AdminGroupRefDTO` | `{"group": GroupDTO, "members": [GroupMemberDTO...]}` | Admin nhóm trước, rồi `lower(full_name), user_id` |
| `ADMIN_SPAM_LIST` | `AdminDateRangeDTO` (tùy chọn) | `{"reports": [SpamReportDTO...]}` | `created_at DESC, id DESC` |
| `ADMIN_SPAM_LOCK_USER` | `AdminSpamLockDTO` | `{"reportId": 3, "user": UserDTO, "sessionRevoked": true/false}` | — |
| `ADMIN_NEW_USERS_STATS` | `AdminDateRangeDTO` (tùy chọn) | `{"users": [UserDTO...]}` | `created_at DESC, id DESC` |
| `ADMIN_FRIEND_STATS` | không dùng (bỏ qua) | `{"stats": [FriendStatsDTO...]}` | `lower(full_name), id` |
| `ADMIN_ACTIVE_USERS_STATS` | `AdminDateRangeDTO` (tùy chọn) | `{"stats": [ActiveUserStatsDTO...]}` | `lower(full_name), id` |
| `ADMIN_CHART_REGISTRATIONS` | `AdminYearDTO` (tùy chọn) | `{"year": 2026, "months": [MonthCountDTO × 12], "years": [2026, 2025]}` | tháng 1 → 12 |
| `ADMIN_CHART_ACTIVITY` | `AdminYearDTO` (tùy chọn) | như trên | tháng 1 → 12 |

- Danh sách "Admin nhóm" của A5 = các phần tử `members` có `admin = true`; không trả danh sách thứ hai.
- `members` của chi tiết nhóm có `online` từ `SessionManager`; `UserDTO` trong các thống kê cũng vậy.
- Định dạng thời điểm, `dobIso`, không trả `password_hash`: như H3 §4.

Ví dụ:

```json
{"action":"ADMIN_SPAM_LOCK_USER","session_id":"…","payload":{"reportId":1}}
{"action":"ADMIN_SPAM_LOCK_USER","status":"SUCCESS","error":null,"payload":{"reportId":1,"user":{"id":9,"username":"nam.le","status":"LOCKED","online":false},"sessionRevoked":true}}
{"action":"ADMIN_CHART_ACTIVITY","session_id":"…","payload":{"year":2026}}
{"action":"ADMIN_CHART_ACTIVITY","status":"SUCCESS","error":null,"payload":{"year":2026,"months":[{"month":1,"count":3},…,{"month":12,"count":0}],"years":[2026,2025]}}
```

## 5. Nghiệp vụ từng action

Khoảng ngày dùng chung quy tắc của H3 §5.8: `fromDate`/`toDate` là `yyyy-MM-dd` (năm 1900–2100) hoặc `null`; khoảng đóng theo giờ VN → `ts >= from 00:00+07` và `ts < (to + 1 ngày) 00:00+07`; một đầu `null` = không giới hạn đầu đó. Lỗi định dạng và `fromDate > toDate` dùng đúng thông điệp của H3 (gọi lại `AdminUserValidator.parseFilterDate`). Mọi truy vấn đều chỉ đọc, auto-commit.

### 5.1 `ADMIN_GROUP_LIST`

```sql
SELECT g.id, g.group_name, g.created_by, cu.username AS creator_username, g.is_encrypted,
       COUNT(mu.id) AS member_count, g.created_at
FROM chat_groups g
JOIN users cu ON cu.id = g.created_by
LEFT JOIN group_members m ON m.group_id = g.id
LEFT JOIN users mu ON mu.id = m.user_id AND mu.status <> 'DELETED'
GROUP BY g.id, cu.username
ORDER BY g.created_at DESC, g.id DESC
```

- Người tạo đã `DELETED` vẫn hiện `creatorUsername` (dữ liệu lịch sử).
- Không đọc `wrapped_encryption_key`; `encrypted` chỉ là cờ.

### 5.2 `ADMIN_GROUP_DETAIL`

- `groupId > 0`, sai → "Không tìm thấy nhóm đã chọn."; không có nhóm → cùng thông điệp.
- `group` lấy bằng truy vấn 5.1 thêm `WHERE g.id = ?`.

```sql
SELECT m.group_id, m.user_id, u.username, u.full_name, m.is_admin, m.joined_at
FROM group_members m JOIN users u ON u.id = m.user_id
WHERE m.group_id = ? AND u.status <> 'DELETED'
ORDER BY m.is_admin DESC, lower(u.full_name), u.id
```

### 5.3 `ADMIN_SPAM_LIST`

```sql
SELECT s.id, s.reporter_id, r.username, s.reported_id, d.username, d.status, s.reason, s.created_at
FROM spam_reports s
JOIN users r ON r.id = s.reporter_id
JOIN users d ON d.id = s.reported_id
WHERE (CAST(? AS TIMESTAMPTZ) IS NULL OR s.created_at >= ?)
  AND (CAST(? AS TIMESTAMPTZ) IS NULL OR s.created_at <  ?)
ORDER BY s.created_at DESC, s.id DESC
```

- Giữ mọi báo cáo làm minh chứng, kể cả khi người bị báo cáo đã `LOCKED`/`DELETED`; `reportedStatus` cho UI giải thích vì sao không khóa tiếp được.
- Lọc username bị báo cáo và sắp xếp theo username: ở client (quyết định 12).

### 5.4 `ADMIN_SPAM_LOCK_USER`

1. `reportId > 0`, sai → "Không tìm thấy báo cáo đã chọn.".
2. `SELECT reported_id FROM spam_reports WHERE id = ?`; không có → cùng thông điệp.
3. Gọi `userService.changeStatus(session.userId(), new AdminUserStatusDTO(reportedId, "LOCKED"))`. Mọi lỗi nghiệp vụ trả nguyên thông điệp của H3:
   - đã `LOCKED` → "Tài khoản đã ở trạng thái này."
   - `DELETED` → "Tài khoản đã xóa chỉ được xem, không thể sửa hoặc khôi phục." (câu hiện có của H3)
   - Admin `ACTIVE` cuối cùng → "Không thể khóa/hạ quyền Admin hoạt động cuối cùng của hệ thống!"
   - người bị báo cáo chính là Admin đang thao tác → "Không thể tự khóa hoặc xóa tài khoản của chính mình."
4. Bước 2 và 3 không cùng transaction: chấp nhận được vì `reported_id` của báo cáo không bao giờ đổi và báo cáo không bị xóa (FK `RESTRICT`, không có luồng xóa).
5. Không sửa hay xóa bản ghi `spam_reports`.
6. Log `INFO`: `Admin <actorId> khóa user <reportedId> từ báo cáo spam <reportId>`.

### 5.5 `ADMIN_NEW_USERS_STATS`

```sql
SELECT id, username, full_name, address, dob, gender, email, status, role, last_seen_at, created_at
FROM users
WHERE (CAST(? AS TIMESTAMPTZ) IS NULL OR created_at >= ?)
  AND (CAST(? AS TIMESTAMPTZ) IS NULL OR created_at <  ?)
ORDER BY created_at DESC, id DESC
```

Mọi trạng thái, mọi role (quyết định 9 của `admin-screens.md`). Cả hai đầu `null` → toàn bộ user.

### 5.6 `ADMIN_FRIEND_STATS`

Khác truy vấn minh họa ở `schema.md` §4.5: loại `DELETED` ở mọi nút của đồ thị (quyết định 11 của `admin-screens.md`), không chỉ ở chủ thể. FOF = tập bậc hai không trùng, loại chính mình và bạn trực tiếp.

```sql
WITH alive AS (SELECT id FROM users WHERE status <> 'DELETED'),
edges AS (
    SELECT f.user_id_1 AS a, f.user_id_2 AS b FROM friendships f
    JOIN alive x ON x.id = f.user_id_1 JOIN alive y ON y.id = f.user_id_2
    UNION ALL
    SELECT f.user_id_2, f.user_id_1 FROM friendships f
    JOIN alive x ON x.id = f.user_id_1 JOIN alive y ON y.id = f.user_id_2
),
direct AS (SELECT a, COUNT(*) AS cnt FROM edges GROUP BY a),
fof AS (
    SELECT e1.a, COUNT(DISTINCT e2.b) AS cnt
    FROM edges e1 JOIN edges e2 ON e2.a = e1.b
    WHERE e2.b <> e1.a
      AND NOT EXISTS (SELECT 1 FROM edges e3 WHERE e3.a = e1.a AND e3.b = e2.b)
    GROUP BY e1.a
)
SELECT u.id, u.username, u.full_name, u.address, u.dob, u.gender, u.email, u.status, u.role,
       u.last_seen_at, u.created_at,
       COALESCE(d.cnt, 0) AS direct_count, COALESCE(f.cnt, 0) AS fof_count
FROM users u
LEFT JOIN direct d ON d.a = u.id
LEFT JOIN fof f ON f.a = u.id
WHERE u.status <> 'DELETED'
ORDER BY lower(u.full_name), u.id
```

`UNION ALL` không sinh trùng vì khóa chính `(user_id_1, user_id_2)` và `CHECK (user_id_1 < user_id_2)`. Có cả user 0 bạn và Admin. Số bạn trực tiếp phải khớp độ dài danh sách `ADMIN_USER_FRIENDS` (H3) của cùng user.

### 5.7 `ADMIN_ACTIVE_USERS_STATS`

Dựa trên truy vấn `schema.md` §4.5, đổi sang khoảng tùy chọn và trả đủ cột user:

```sql
SELECT u.id, u.username, u.full_name, u.address, u.dob, u.gender, u.email, u.status, u.role,
       u.last_seen_at, u.created_at,
       COALESCE(act.cnt, 0) AS open_app_count,
       COALESCE(dm.cnt, 0)  AS chat_partners_count,
       COALESCE(gm.cnt, 0)  AS chat_groups_count
FROM users u
LEFT JOIN (SELECT user_id, COUNT(*) AS cnt FROM activity_logs
           WHERE action_type = 'OPEN_APP'
             AND (CAST(? AS TIMESTAMPTZ) IS NULL OR created_at >= ?)
             AND (CAST(? AS TIMESTAMPTZ) IS NULL OR created_at <  ?)
           GROUP BY user_id) act ON act.user_id = u.id
LEFT JOIN (SELECT sender_id, COUNT(DISTINCT receiver_id) AS cnt FROM direct_messages
           WHERE (…cùng điều kiện khoảng trên created_at…)
           GROUP BY sender_id) dm ON dm.sender_id = u.id
LEFT JOIN (SELECT sender_id, COUNT(DISTINCT group_id) AS cnt FROM group_messages
           WHERE (…cùng điều kiện khoảng trên created_at…)
           GROUP BY sender_id) gm ON gm.sender_id = u.id
WHERE COALESCE(act.cnt, 0) > 0 OR COALESCE(dm.cnt, 0) > 0 OR COALESCE(gm.cnt, 0) > 0
ORDER BY lower(u.full_name), u.id
```

- 12 tham số (3 khoảng × 4); DAO gán bằng một vòng lặp, không nối chuỗi.
- Không lọc theo trạng thái chủ thể hay người nhận/nhóm (quyết định 10 của `admin-screens.md`).
- Chỉ đếm tin user **gửi**; nhiều tin tới cùng người/nhóm chỉ tính một.

### 5.8 `ADMIN_CHART_REGISTRATIONS` và `ADMIN_CHART_ACTIVITY`

1. `year`: `null` → `LocalDate.now(clock.withZone(ZONE)).getYear()`; ngoài `[1900, 2100]` → "Năm không hợp lệ, cần từ 1900 đến 2100.".
2. Khoảng năm: `start = 1/1/year 00:00+07`, `end = 1/1/(year+1) 00:00+07` (Java tính, truyền làm tham số).
3. Đếm theo tháng giờ VN — không dựa vào timezone của phiên DB (khác `generate_series` trong `schema.md` §4.5):

```sql
-- Đăng ký (mọi trạng thái)
SELECT EXTRACT(MONTH FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::int AS m, COUNT(*) AS cnt
FROM users WHERE created_at >= ? AND created_at < ?
GROUP BY m

-- Hoạt động: số user khác nhau có OPEN_APP trong tháng
SELECT EXTRACT(MONTH FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::int AS m, COUNT(DISTINCT user_id) AS cnt
FROM activity_logs WHERE action_type = 'OPEN_APP' AND created_at >= ? AND created_at < ?
GROUP BY m
```

4. Service lấp đủ 12 phần tử `MonthCountDTO(month, count)`, tháng thiếu = 0.
5. `years`:

```sql
SELECT DISTINCT EXTRACT(YEAR FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::int FROM users
SELECT DISTINCT EXTRACT(YEAR FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::int FROM activity_logs WHERE action_type = 'OPEN_APP'
```

Hợp với năm hiện tại (và năm được chọn), sắp giảm dần, bỏ năm ngoài `[1900, 2100]`.

## 6. Kiểm tra đầu vào

| Trường | Quy tắc | Thông điệp lỗi |
| :--- | :--- | :--- |
| `fromDate`, `toDate` | như H3 (`parseFilterDate`) | như H3 |
| `groupId` | `> 0` | "Không tìm thấy nhóm đã chọn." |
| `reportId` | `> 0` | "Không tìm thấy báo cáo đã chọn." |
| `year` | `null` hoặc `1900–2100` | "Năm không hợp lệ, cần từ 1900 đến 2100." |

Thiếu payload bắt buộc (`ADMIN_GROUP_DETAIL`, `ADMIN_SPAM_LOCK_USER`) → "Dữ liệu yêu cầu không hợp lệ.".

## 7. Lỗi, transaction, logging

- Cùng luồng lỗi H3 §7: `AdminServiceException` → `SocketResponse.error`; `SQLException` → log `SEVERE` (action + SQLSTATE + thông điệp chính, không Detail) rồi "Lỗi cơ sở dữ liệu, vui lòng thử lại sau.".
- Mọi action của H4 chỉ đọc, trừ `ADMIN_SPAM_LOCK_USER` mà phần ghi nằm trọn trong transaction của `AdminUserService`.
- **Hàm khởi tạo Service:** `AdminStatsService(DbConnectionFactory db, AdminStatsDAO dao, LongPredicate isOnline, AdminUserService userService, Clock clock)`.

## 8. Thay đổi vùng chung và tài liệu (Minh đã đồng ý 04/12/2026)

1. 4 DTO mới trong `src/shared/dto/` (mục 3.2).
2. `docs/protocol.md`: thêm **§2.8 Payload Admin H4** (bảng mục 4), ghi rõ lọc chuỗi/lọc số/sắp xếp do client thực hiện (quyết định 12); thêm 4 DTO vào §3.
3. `docs/database/schema.md` §4.5 (tài liệu DB của Hải): thay truy vấn FOF bằng bản 5.6 (loại `DELETED` mọi nút) và ghi chú truy vấn biểu đồ đếm theo `AT TIME ZONE 'Asia/Ho_Chi_Minh'`; đóng điểm đã nêu ở `admin-screens.md` §6.1. **Đã xong** (commit `26de86d`).
4. `docs/plan.md`: tick Task H4 khi xong (bước 5 của `workflow.md`). Không cần sửa nội dung `plan.md`: tên `AdminRequestHandler` đã khớp.
5. `src/server/ServerApplication.java` (quyết định 16, Minh đã đồng ý 04/12/2026): đổi import `server.admin.AdminHandlers` → `server.admin.AdminRequestHandler` và lời gọi thành:
   ```java
   AdminRequestHandler.registerAll(dispatcher, new DbConnectionFactory(config), sessionManager);
   ```
   Chỉ sửa 2 dòng này, không đụng phần khác của file.

## 9. Kế hoạch test

### 9.1 Chuẩn bị DB

- Giống H3 §9.1: DB `java_chat_test`, ép tên DB, `Assumptions` bỏ qua khi không kết nối được.
- Dữ liệu riêng: username `h4t_` + 6 hex, email `<username>@h4.test`, chèn trực tiếp bằng SQL với `created_at` chỉ định.
- **Dùng năm 2001** cho mọi mốc thời gian của dữ liệu test (seed không có dữ liệu năm này), để biểu đồ và khoảng ngày có số liệu chính xác tuyệt đối. Kiểm tra bảng thống kê bằng cách lọc các dòng có tiền tố `h4t_`.
- `@AfterEach` theo thứ tự FK: `group_messages`, `group_members`, `chat_groups` (do `h4t_` tạo), `direct_messages`, `spam_reports`, `activity_logs`, `login_history`, `friendships` của user `h4t_%`, rồi `DELETE FROM users WHERE username LIKE 'h4t\_%'`; `UPDATE users SET status = 'ACTIVE' WHERE username = 'hai.admin'`.

### 9.2 `AdminStatsServiceTest` (DB)

| # | Kịch bản | Kỳ vọng |
| :---: | :--- | :--- |
| 1 | Nhóm có 3 thành viên (1 `ACTIVE` admin, 1 `LOCKED`, 1 `DELETED`) | `memberCount = 2`; chi tiết có 2 người, admin đứng đầu, không có người `DELETED` |
| 2 | Chi tiết nhóm không tồn tại / `groupId = 0` | Lỗi "Không tìm thấy nhóm đã chọn." |
| 3 | Báo cáo spam ở `2001-03-01 00:00+07` và `2001-03-31 23:59+07`, lọc `2001-03-01..2001-03-31` | Cả hai được tính; `fromDate > toDate` lỗi |
| 4 | Khóa từ báo cáo: reporter `A`, reported `B` | `B` thành `LOCKED`, `A` giữ nguyên; revoker được gọi với `B`; báo cáo vẫn còn |
| 5 | Khóa lại báo cáo của `B` đã `LOCKED`; báo cáo không tồn tại | Hai lỗi tương ứng |
| 6 | `B` là Admin `ACTIVE` duy nhất ngoài actor thường (dựng như H3 test #10) | Lỗi Admin cuối cùng, trạng thái không đổi |
| 7 | Người đăng ký mới: user `ACTIVE`, `LOCKED`, `DELETED` cùng tạo trong khoảng; một user tạo ngày sau `toDate` | Trả 3 user đầu, mới nhất trước |
| 8 | **FOF** đồ thị `A–B`, `B–C`, `A–C` (vòng), `C–D`, `B–D` (hai đường tới D), `D–E` với `E` `DELETED`, `F` không bạn | `A`: direct 2, FOF 1 (`D`, không trùng); `D`: direct 2 (không tính `E`), FOF 1 (`A`); `F`: 0/0; `E` không có dòng; `C` `LOCKED` vẫn được tính |
| 9 | Số bạn trực tiếp FOF khớp `ADMIN_USER_FRIENDS` cho `A` và `D` | Bằng nhau |
| 10 | **Hoạt động:** `A` 3 `OPEN_APP`, 5 tin tới `B`, 2 tin tới `C`, 4 tin vào cùng 1 nhóm; `B` chỉ nhận tin | `A`: 3/2/1; `B` không có dòng; thu hẹp khoảng loại bớt sự kiện làm số liệu đổi |
| 11 | `OPEN_APP` chèn 2 lần cùng `session_id` bằng `ON CONFLICT (session_id) DO NOTHING` | Chỉ đếm 1 (tiêu chí `test-checklist.md`) |
| 12 | Biểu đồ đăng ký năm 2001, user tạo lúc `2001-01-01 00:30+07` (= `2000-12-31 17:30Z`), `2001-12-31 23:30+07` và `2002-01-01 00:30+07` (= `2001-12-31 17:30Z`) | Đủ 12 tháng; tháng 1 = 1, tháng 12 = 1, các tháng khác = 0; user thứ ba **không** thuộc 2001 (biên tính theo giờ VN, không theo UTC) |
| 13 | Biểu đồ hoạt động 2001: một user mở app 3 lần tháng 2 và 1 lần tháng 3 | Tháng 2 = 1, tháng 3 = 1, còn lại 0 |
| 14 | `year = null` với `Clock` cố định năm 2026; `year = 1899` | `year = 2026`, `years` chứa 2026 và 2001 giảm dần; 1899 lỗi |

### 9.3 `AdminStatsHandlersTest` (không DB)

- Service trỏ tới cổng PostgreSQL không tồn tại, đăng ký vào `Dispatcher` mới qua session Admin.
- `ADMIN_GROUP_DETAIL`/`ADMIN_SPAM_LOCK_USER` với payload `null`, `"groupId":"abc"`, `[1,2]` → "Dữ liệu yêu cầu không hợp lệ.".
- `groupId = 0`, `reportId = 0`, `year = 3000`, `fromDate = "2026-13-01"` → thông điệp mục 6 (kiểm tra trước khi đụng DB).
- `ADMIN_GROUP_LIST` với payload `null` → lỗi DB "Lỗi cơ sở dữ liệu, vui lòng thử lại sau.".
- Session `USER` gọi `ADMIN_FRIEND_STATS` → bị Dispatcher chặn.
- Mọi `error` không chứa `Exception`, `SQL`, `org.postgresql`.

### 9.4 Lệnh chạy

```powershell
mvn -q test -Dtest=AdminStatsServiceTest
mvn -q test -Dtest=AdminStatsHandlersTest
mvn -q test -Dtest=AdminUserHandlersTest   # bảo đảm H3 vẫn xanh sau khi đổi tên
mvn -q test
```

## 10. Tiêu chí hoàn thành

- [ ] `AdminHandlers` đã đổi tên thành `AdminRequestHandler`; 17 action Admin (8 H3 + 9 H4) đăng ký qua `AdminRequestHandler.registerAll`, H4 trả đúng payload mục 4; test H3 vẫn xanh.
- [ ] Toàn bộ SQL trong `AdminStatsDAO`, chỉ `PreparedStatement` với `?`; không đọc khóa mã hóa hay nội dung tin nhắn.
- [ ] Khóa từ báo cáo spam đi qua `AdminUserService.changeStatus`: không khóa nhầm người báo cáo, giữ bảo vệ Admin cuối cùng, user đang online bị ngắt phiên và nhận `PUSH_ACCOUNT_LOCKED`.
- [ ] FOF loại bản thân, bạn trực tiếp và `DELETED` ở mọi nút; biểu đồ luôn đủ 12 tháng; `OPEN_APP` không đếm trùng cùng `session_id`.
- [ ] Hai lớp test ở mục 9 xanh trên `java_chat_test`; `mvn -q test` toàn dự án không đỏ.
- [ ] Đã làm 8.1, 8.2 và 8.5 (Minh đã đồng ý 04/12/2026). `schema.md` §4.5 đã cập nhật ở `26de86d`.

## 11. Rủi ro và giới hạn đã biết

- **Không có dữ liệu thật cho A9/A11 tới khi M2 xong:** `activity_logs` chỉ có seed cho tới khi `AuthService` của Minh ghi `OPEN_APP`. Test H4 tự chèn dữ liệu nên không phụ thuộc M2.
- **FOF trên toàn bảng:** self-join `edges` là O(Σ bậc²); đủ nhanh với quy mô đồ án, không cache.
- **Lọc ở client:** dữ liệu trả về không phân trang; nếu số user tăng lớn thì cần chuyển lọc/sắp về Server (thêm trường vào DTO, không đổi action).
- **Thông điệp khi khóa từ spam:** dùng nguyên câu của H3 ("…không thể sửa hoặc khôi phục", "Tài khoản đã ở trạng thái này."), chưa nói rõ ngữ cảnh khóa. UI A6 (H6) nên tự chặn trước bằng `reportedStatus` để giải thích rõ hơn; Server vẫn kiểm tra lại.
