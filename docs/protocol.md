# ĐẶC TẢ GIAO THỨC TCP SOCKET & DTO — JAVA CHAT SYSTEM

> **Trạng thái:** Contract đã khóa cho Mốc 80% ([ADR-002](adr/ADR-002-tcp-socket-ndjson-virtual-threads.md)).  
> **Phạm vi:** Giao tiếp hai chiều giữa `Admin.jar` / `User.jar` và `Server.jar`. Mọi DTO đặt trong `src/shared/dto/` (Java 21 `record`, cấm import `javafx.*`).

---

## 1. Cơ chế Truyền tải & Phong bì 5 Trường

- **Framing:** NDJSON UTF-8 trên TCP Socket thuần (`BufferedReader.readLine()` / `PrintWriter.println()`). Mỗi gói tin là 1 chuỗi JSON đơn dòng kết thúc bằng `\n`.
- **Request (Client → Server):**
  ```json
  {
    "action": "AUTH_LOGIN",
    "session_id": "550e8400-e29b-41d4-a716-446655440000",
    "payload": { }
  }
  ```
- **Response / Server Push (Server → Client):**
  ```json
  {
    "action": "AUTH_LOGIN",
    "status": "SUCCESS",
    "error": null,
    "payload": { }
  }
  ```
  - Khi thất bại: `status` là `"ERROR"`, `error` chứa thông báo thân thiện bằng tiếng Việt (tuyệt đối không trả stack trace hay chi tiết SQL nội bộ).

---

## 2. Danh mục `SocketAction`

### 2.1 Auth & Hồ sơ (Dùng chung)
| Action | Chiều | Yêu cầu Auth | Mô tả |
| :--- | :---: | :---: | :--- |
| `AUTH_REGISTER` | C → S | Không | Đăng ký tài khoản mới (`role = 'USER'`) |
| `AUTH_LOGIN` | C → S | Không | Đăng nhập (`clientType`: `"USER"` hoặc `"ADMIN"`), ghi `login_history`; ghi `OPEN_APP` theo `session_id` chỉ khi `clientType = "USER"` |
| `AUTH_LOGOUT` | C → S | Có | Đăng xuất, giải phóng session online & broadcast offline |
| `AUTH_FORGOT_PASSWORD` | C → S | Không | Tạo mật khẩu ngẫu nhiên cho tài khoản `ACTIVE` và gửi qua Jakarta Mail |
| `AUTH_CHANGE_PASSWORD` | C → S | Có | Đổi mật khẩu (kiểm tra mật khẩu cũ) |
| `USER_GET_PROFILE` | C → S | Có | Lấy thông tin hồ sơ người dùng hiện tại |
| `USER_UPDATE_PROFILE` | C → S | Có | Cập nhật `full_name`, `address`, `dob`, `gender` |

### 2.2 Bạn bè, Chặn & Tìm kiếm (User)
| Action | Chiều | Mô tả |
| :--- | :---: | :--- |
| `FRIEND_LIST` | C → S | Danh sách bạn bè kèm trạng thái online/offline và bộ lọc tên |
| `FRIEND_ONLINE_LIST` | C → S | Danh sách bạn bè đang online |
| `FRIEND_REQUEST_LIST` | C → S | Danh sách lời mời kết bạn `PENDING` gửi tới mình |
| `FRIEND_SEARCH_USERS` | C → S | Tìm người dùng theo `username` / `full_name` (ẩn người đã block mình) |
| `FRIEND_SEND_REQUEST` | C → S | Gửi lời mời kết bạn (kiểm tra không block 2 chiều, không trùng `PENDING`) |
| `FRIEND_RESPOND_REQUEST` | C → S | Đồng ý (`ACCEPTED`) hoặc Từ chối (`REJECTED`) lời mời |
| `FRIEND_UNFRIEND` | C → S | Hủy kết bạn |
| `FRIEND_BLOCK` | C → S | Chặn người dùng + xóa quan hệ bạn bè + hủy lời mời `PENDING` |

### 2.3 Chat 1-1, Tìm kiếm, Báo cáo Spam & LLM (User)
| Action | Chiều | Mô tả |
| :--- | :---: | :--- |
| `DM_CONVERSATION_LIST` | C → S | Danh sách hội thoại DM có tin nhắn hiển thị (gồm cả người lạ), kèm tin cuối & số tin chưa đọc |
| `DM_SEND` | C → S | Gửi tin nhắn 1-1 (lưu DB + đẩy `PUSH_DM_NEW` nếu đối phương online) |
| `DM_HISTORY` | C → S | Lấy lịch sử chat 1-1 (lọc theo `conversation_clears` và `message_hidden`) |
| `DM_MARK_READ` | C → S | Đánh dấu đã đọc tin nhắn từ đối phương |
| `DM_CLEAR_ALL` | C → S | Xóa toàn bộ lịch sử chat 1 phía (`conversation_clears` watermark) |
| `DM_HIDE_MESSAGES` | C → S | Xóa lẻ 1 hoặc nhiều tin nhắn phía mình (`message_hidden`) |
| `DM_SEARCH_LOCAL` | C → S | Tìm kiếm chuỗi trong cuộc trò chuyện với 1 người |
| `SEARCH_GLOBAL` | C → S | Tìm kiếm chuỗi xuyên suốt các cuộc trò chuyện |
| `SPAM_REPORT_SUBMIT` | C → S | Gửi báo cáo spam đối với người đã nhắn tin với mình |
| `LLM_SUGGEST` | C → S | Gọi `LlmService` (`HttpClient`) chỉnh sửa / gợi ý câu trả lời |

### 2.4 Nhóm chat & Mã hóa AES-GCM (User)
| Action | Chiều | Mô tả |
| :--- | :---: | :--- |
| `GROUP_LIST` | C → S | Danh sách nhóm người dùng đang tham gia |
| `GROUP_CREATE` | C → S | Tạo nhóm (tối thiểu 1 thành viên thêm vào, tùy chọn `is_encrypted`) |
| `GROUP_RENAME` | C → S | Đổi tên nhóm chat |
| `GROUP_DETAIL` | C → S | Xem thông tin nhóm, danh sách thành viên & admin nhóm |
| `GROUP_ADD_MEMBER` | C → S | Thêm thành viên vào nhóm |
| `GROUP_ASSIGN_ADMIN` | C → S | Gán quyền admin nhóm cho thành viên |
| `GROUP_REMOVE_MEMBER` | C → S | Xóa thành viên khỏi nhóm (chỉ Admin nhóm được phép) |
| `GROUP_LEAVE` | C → S | Thành viên tự rời nhóm (tự chuyển quyền Admin nếu là Admin cuối) |
| `GROUP_SEND_MESSAGE` | C → S | Gửi tin nhóm (mã hóa AES-GCM nếu nhóm bật mã hóa, đẩy `PUSH_GROUP_MSG_NEW`) |
| `GROUP_HISTORY` | C → S | Tải lịch sử tin nhắn nhóm (Server giải mã nếu nhóm mã hóa) |

### 2.5 Server Push Realtime (Server → Client)
| Action | Mô tả |
| :--- | :--- |
| `PUSH_DM_NEW` | Đẩy tin nhắn 1-1 mới tới người nhận đang online |
| `PUSH_GROUP_MSG_NEW` | Đẩy tin nhắn nhóm mới tới các thành viên đang online |
| `PUSH_FRIEND_REQUEST` | Thông báo có lời mời kết bạn mới |
| `PUSH_FRIEND_STATUS` | Cập nhật trạng thái Online/Offline của bạn bè |
| `PUSH_GROUP_UPDATED` | Thông báo nhóm đổi tên hoặc thay đổi thành viên/admin |
| `PUSH_ACCOUNT_LOCKED` | Thông báo tài khoản vừa bị Admin khóa và ngắt phiên ngay lập tức |

### 2.6 Quản trị Hệ thống (Admin — Bắt buộc `role = 'ADMIN'`)
| Action | Mô tả |
| :--- | :--- |
| `ADMIN_USER_LIST` | Danh sách user (lọc tên/username/trạng thái, sắp xếp tên/ngày tạo) |
| `ADMIN_USER_CREATE` | Tạo mới user |
| `ADMIN_USER_UPDATE` | Cập nhật hồ sơ user (trừ `DELETED`) |
| `ADMIN_USER_CHANGE_STATUS` | Khóa / Mở khóa / Xóa mềm (kèm `pg_advisory_xact_lock(-1)` bảo vệ Admin cuối) |
| `ADMIN_USER_RESET_PASSWORD` | Đặt lại mật khẩu cho user: Admin tự nhập, hoặc khởi tạo lại ngẫu nhiên và gửi tới email user |
| `ADMIN_USER_LOGIN_HISTORY` | Lịch sử đăng nhập của 1 user |
| `ADMIN_USER_FRIENDS` | Danh sách bạn bè của 1 user |
| `ADMIN_GLOBAL_LOGIN_HISTORY` | Lịch sử đăng nhập toàn hệ thống theo thời gian |
| `ADMIN_GROUP_LIST` | Danh sách nhóm chat (lọc tên, sắp xếp tên/ngày tạo) |
| `ADMIN_GROUP_DETAIL` | Danh sách thành viên & danh sách admin của 1 nhóm |
| `ADMIN_SPAM_LIST` | Danh sách báo cáo spam (lọc thời gian ở Server; lọc username/email ở client, sắp xếp) |
| `ADMIN_SPAM_LOCK_USER` | Khóa tài khoản người bị báo cáo spam |
| `ADMIN_NEW_USERS_STATS` | Danh sách người dùng đăng ký mới theo khoảng ngày (lọc họ tên/email ở client) |
| `ADMIN_FRIEND_STATS` | Thống kê bạn trực tiếp & bạn của bạn (FOF), lọc `=`, `<`, `>` |
| `ADMIN_ACTIVE_USERS_STATS` | Thống kê người dùng hoạt động (`OPEN_APP`, số người chat, số nhóm chat) |
| `ADMIN_CHART_REGISTRATIONS` | Số người đăng ký mới theo 12 tháng của năm chọn |
| `ADMIN_CHART_ACTIVITY` | Số người mở ứng dụng (`DISTINCT user_id`) theo 12 tháng của năm chọn |

### 2.7 Payload Admin H3 (Quản lý người dùng)

Mọi payload request là JSON object; thiếu payload hoặc sai kiểu → `ERROR` "Dữ liệu yêu cầu không hợp lệ.". Tên trường JSON là tên trường của record (camelCase).

| Action | Payload request | Payload `SUCCESS` |
| :--- | :--- | :--- |
| `ADMIN_USER_LIST` | `AdminUserFilterDTO` (cho phép `{}` hoặc `null` = không lọc) | `{"users": [UserDTO...]}` |
| `ADMIN_USER_CREATE` | `AdminUserCreateDTO` | `{"user": UserDTO}` |
| `ADMIN_USER_UPDATE` | `AdminUserUpdateDTO` | `{"user": UserDTO}` |
| `ADMIN_USER_CHANGE_STATUS` | `AdminUserStatusDTO` | `{"user": UserDTO, "sessionRevoked": true/false}` |
| `ADMIN_USER_RESET_PASSWORD` | `AdminPasswordResetDTO`; `newPassword` = `null`/vắng → Server sinh mật khẩu ngẫu nhiên 12 ký tự và gửi email (gửi lỗi → rollback, giữ mật khẩu cũ) | `{"userId": 5, "emailed": true/false}` |
| `ADMIN_USER_LOGIN_HISTORY` | `AdminUserRefDTO` | `{"history": [LoginHistoryDTO...]}` |
| `ADMIN_USER_FRIENDS` | `AdminUserRefDTO` (bỏ qua `limit`) | `{"friends": [UserDTO...]}` |
| `ADMIN_GLOBAL_LOGIN_HISTORY` | `AdminLoginHistoryFilterDTO` (cho phép `{}`) | `{"history": [LoginHistoryDTO...]}` |

Quy ước giá trị:
- `status` ∈ `ACTIVE|LOCKED|DELETED`; `sortBy` ∈ `FULL_NAME|CREATED_AT` (mặc định `CREATED_AT`); `sortDir` ∈ `ASC|DESC` (mặc định `DESC`); `limit` từ 1 đến 1000 (mặc định 200).
- Ngày lọc (`fromDate`, `toDate`) và `dobIso`: `yyyy-MM-dd`, năm từ 1900 đến 2100; `fromDate`/`toDate` là khoảng đóng theo múi giờ `Asia/Ho_Chi_Minh`.
- Thời điểm (`createdAtIso`, `lastSeenAtIso`, `loginTimeIso`): ISO-8601 có offset `Asia/Ho_Chi_Minh`, ví dụ `2026-11-28T09:30:00+07:00`; `NULL` → `null`.
- Không bao giờ có `password_hash` trong phản hồi.

**`PUSH_ACCOUNT_LOCKED`** (Server → Client): payload là `AccountLockedPushDTO(status, message)` với `status` ∈ `LOCKED|DELETED`. Server gửi gói này rồi đóng kết nối của user bị khóa/xóa.

Ví dụ:

```json
{"action":"ADMIN_USER_CHANGE_STATUS","session_id":"…","payload":{"userId":7,"status":"LOCKED"}}
{"action":"ADMIN_USER_CHANGE_STATUS","status":"SUCCESS","error":null,"payload":{"user":{"id":7,"username":"ngoc.vo","status":"LOCKED","online":false},"sessionRevoked":true}}
```

### 2.8 Payload Admin H4 (Nhóm, Spam, Thống kê)

Payload request sai kiểu → `ERROR` "Dữ liệu yêu cầu không hợp lệ."; "tùy chọn" nghĩa là chấp nhận `null` hoặc `{}`. Server chỉ nhận tham số làm đổi phép tính hoặc tập dữ liệu (khoảng ngày, năm, `groupId`, `reportId`); **lọc chuỗi, lọc số `=`/`<`/`>` và sắp xếp theo cột do Client thực hiện**.

| Action | Payload request | Payload `SUCCESS` | Thứ tự mặc định |
| :--- | :--- | :--- | :--- |
| `ADMIN_GROUP_LIST` | không dùng | `{"groups": [GroupDTO...]}` | `created_at DESC, id DESC` |
| `ADMIN_GROUP_DETAIL` | `AdminGroupRefDTO` | `{"group": GroupDTO, "members": [GroupMemberDTO...]}` | Admin nhóm trước, rồi `lower(full_name), user_id` |
| `ADMIN_SPAM_LIST` | `AdminDateRangeDTO` (tùy chọn) | `{"reports": [SpamReportDTO...]}` | `created_at DESC, id DESC` |
| `ADMIN_SPAM_LOCK_USER` | `AdminSpamLockDTO` | `{"reportId": 3, "user": UserDTO, "sessionRevoked": true/false}` | — |
| `ADMIN_NEW_USERS_STATS` | `AdminDateRangeDTO` (tùy chọn) | `{"users": [UserDTO...]}` | `created_at DESC, id DESC` |
| `ADMIN_FRIEND_STATS` | không dùng | `{"stats": [FriendStatsDTO...]}` | `lower(full_name), id` |
| `ADMIN_ACTIVE_USERS_STATS` | `AdminDateRangeDTO` (tùy chọn) | `{"stats": [ActiveUserStatsDTO...]}` | `lower(full_name), id` |
| `ADMIN_CHART_REGISTRATIONS` | `AdminYearDTO` (tùy chọn) | `{"year": 2026, "months": [MonthCountDTO x 12], "years": [2026, 2025]}` | tháng 1 → 12 |
| `ADMIN_CHART_ACTIVITY` | `AdminYearDTO` (tùy chọn) | như trên | tháng 1 → 12 |

Quy ước: `year = null` → năm hiện tại (giờ VN), hợp lệ 1900–2100; `years` giảm dần; thành viên nhóm `DELETED` bị loại khỏi `members` và `memberCount`; thời điểm và khoảng ngày như §2.7.

### 2.9 Payload User/Auth (M2 – M5)

Mọi payload request là JSON object; thiếu payload bắt buộc hoặc sai kiểu → `ERROR` `"Dữ liệu yêu cầu không hợp lệ."`. Thời điểm quy đổi về `Asia/Ho_Chi_Minh` (`+07:00`).

| Action | Payload Request | Payload `SUCCESS` |
| :--- | :--- | :--- |
| `AUTH_REGISTER` | `RegisterRequestDTO` | `{"user": UserDTO}` |
| `AUTH_LOGIN` | `LoginRequestDTO` (kèm `session_id` UUID) | `{"user": UserDTO}` |
| `AUTH_LOGOUT` | `{}` hoặc `null` | `{"loggedOut": true}` |
| `AUTH_FORGOT_PASSWORD` | `ForgotPasswordRequestDTO` | `{"message": "..."}` |
| `AUTH_CHANGE_PASSWORD` | `ChangePasswordRequestDTO` | `{"changed": true}` |
| `USER_GET_PROFILE` | `{}` hoặc `null` | `{"user": UserDTO}` |
| `USER_UPDATE_PROFILE` | `UpdateProfileRequestDTO` | `{"user": UserDTO}` |
| `FRIEND_LIST` | `KeywordFilterDTO` (tùy chọn) | `{"friends": [UserDTO...]}` |
| `FRIEND_ONLINE_LIST` | `KeywordFilterDTO` (tùy chọn) | `{"friends": [UserDTO...]}` |
| `FRIEND_REQUEST_LIST` | `KeywordFilterDTO` (tùy chọn) | `{"requests": [FriendRequestDTO...]}` |
| `FRIEND_SEARCH_USERS` | `KeywordFilterDTO` | `{"users": [UserDTO...]}` |
| `FRIEND_SEND_REQUEST` | `UserTargetDTO` | `{"request": FriendRequestDTO}` |
| `FRIEND_RESPOND_REQUEST` | `FriendRespondRequestDTO` | `{"request": FriendRequestDTO, "friendshipCreated": true/false}` |
| `FRIEND_UNFRIEND` | `UserTargetDTO` | `{"removed": true/false}` |
| `FRIEND_BLOCK` | `UserTargetDTO` | `{"blockedUserId": long}` |
| `DM_CONVERSATION_LIST` | `{}` hoặc `null` | `{"conversations": [DirectConversationSummaryDTO...]}` |
| `DM_SEND` | `SendDirectMessageRequestDTO` | `{"message": DirectMessageDTO}` |
| `DM_HISTORY` | `DmHistoryRequestDTO` | `{"messages": [DirectMessageDTO...]}` |
| `DM_MARK_READ` | `UserTargetDTO` | `{"updatedCount": int}` |
| `DM_CLEAR_ALL` | `UserTargetDTO` | `{"partnerId": long, "lastClearedMessageId": long}` |
| `DM_HIDE_MESSAGES` | `HideMessagesRequestDTO` | `{"hiddenCount": int}` |
| `DM_SEARCH_LOCAL` | `DmSearchLocalRequestDTO` | `{"messages": [DirectMessageDTO...]}` |
| `SEARCH_GLOBAL` | `GlobalSearchRequestDTO` | `{"hits": [GlobalSearchHitDTO...]}` |
| `SPAM_REPORT_SUBMIT` | `SpamReportRequestDTO` | `{"report": SpamReportDTO}` |
| `LLM_SUGGEST` | `LlmSuggestRequestDTO` | `LlmSuggestResponseDTO` |
| `GROUP_LIST` | `{}` hoặc `null` | `{"groups": [GroupDTO...]}` |
| `GROUP_CREATE` | `GroupCreateRequestDTO` | `{"group": GroupDTO, "members": [GroupMemberDTO...]}` |
| `GROUP_RENAME` | `GroupRenameRequestDTO` | `{"group": GroupDTO}` |
| `GROUP_DETAIL` | `GroupRefDTO` | `{"group": GroupDTO, "members": [GroupMemberDTO...]}` |
| `GROUP_ADD_MEMBER` | `GroupAddMemberRequestDTO` | `{"member": GroupMemberDTO}` |
| `GROUP_ASSIGN_ADMIN` | `GroupMemberActionDTO` | `{"member": GroupMemberDTO}` |
| `GROUP_REMOVE_MEMBER` | `GroupMemberActionDTO` | `{"groupId": long, "removedUserId": long}` |
| `GROUP_LEAVE` | `GroupRefDTO` | `{"groupId": long, "left": true, "promotedAdminUserId": Long}` |
| `GROUP_SEND_MESSAGE` | `GroupSendMessageRequestDTO` | `{"message": GroupMessageDTO}` |
| `GROUP_HISTORY` | `GroupRefDTO` | `{"messages": [GroupMessageDTO...]}` |

Push realtime tới User:
- `PUSH_DM_NEW`: `{"message": DirectMessageDTO}`
- `PUSH_GROUP_MSG_NEW`: `{"message": GroupMessageDTO}`
- `PUSH_FRIEND_REQUEST`: `{"request": FriendRequestDTO}`
- `PUSH_FRIEND_STATUS`: `FriendStatusPushDTO`
- `PUSH_GROUP_UPDATED`: `GroupUpdatedPushDTO`

---

## 3. Danh mục DTO (`src/shared/dto/`)

- `UserDTO(id, username, fullName, address, dobIso, gender, email, status, role, online, lastSeenAtIso, createdAtIso)`
- `LoginRequestDTO(username, password, clientType)`
- `RegisterRequestDTO(username, fullName, address, dobIso, gender, email, password)`
- `FriendRequestDTO(requestId, senderId, senderUsername, senderFullName, status, createdAtIso)`
- `DirectMessageDTO(id, senderId, senderUsername, senderFullName, receiverId, content, read, createdAtIso)`
- `GlobalSearchHitDTO(chatType, targetId, targetTitle, messageId, senderName, content, createdAtIso)`
- `LlmSuggestRequestDTO(draftText, style, conversationContext)`
- `LlmSuggestResponseDTO(suggestionText, modelUsed)`
- `GroupDTO(id, groupName, createdBy, creatorUsername, encrypted, memberCount, createdAtIso)`
- `GroupMemberDTO(groupId, userId, username, fullName, admin, online, joinedAtIso)`
- `GroupMessageDTO(id, groupId, senderId, senderUsername, senderFullName, content, encrypted, createdAtIso)`
- `SpamReportDTO(id, reporterId, reporterUsername, reportedId, reportedUsername, reportedStatus, reason, createdAtIso, reportedEmail)` — `reportedEmail` chỉ có ở `ADMIN_SPAM_LIST`; `SPAM_REPORT_SUBMIT` trả `null`
- `LoginHistoryDTO(id, userId, username, fullName, loginTimeIso)`
- `FriendStatsDTO(user, directFriendsCount, friendsOfFriendsCount)`
- `ActiveUserStatsDTO(user, openAppCount, chatPartnersCount, chatGroupsCount)`
- `MonthCountDTO(month, count)`
- `AdminUserFilterDTO(fullName, username, status, sortBy, sortDir)`
- `AdminUserCreateDTO(username, fullName, address, dobIso, gender, email, password)`
- `AdminUserUpdateDTO(userId, username, fullName, address, dobIso, gender, email)`
- `AdminUserStatusDTO(userId, status)`
- `AdminPasswordResetDTO(userId, newPassword)` — `newPassword` `null` = khởi tạo lại ngẫu nhiên qua email
- `AdminUserRefDTO(userId, limit)`
- `AdminLoginHistoryFilterDTO(username, fromDate, toDate, limit)`
- `AdminDateRangeDTO(fromDate, toDate)`
- `AdminGroupRefDTO(groupId)`
- `AdminSpamLockDTO(reportId)`
- `AdminYearDTO(year)`
- `AccountLockedPushDTO(status, message)`
- `ForgotPasswordRequestDTO(identity)`
- `ChangePasswordRequestDTO(currentPassword, newPassword)`
- `UpdateProfileRequestDTO(fullName, address, dobIso, gender)`
- `KeywordFilterDTO(keyword)`
- `UserTargetDTO(targetUserId)`
- `FriendRespondRequestDTO(requestId, accept)`
- `FriendStatusPushDTO(userId, username, online, lastSeenAtIso)`
- `DirectConversationSummaryDTO(partner, lastMessage, unreadCount)`
- `SendDirectMessageRequestDTO(receiverId, content)`
- `DmHistoryRequestDTO(partnerId, limit, beforeMessageId)`
- `HideMessagesRequestDTO(partnerId, messageIds)`
- `DmSearchLocalRequestDTO(partnerId, keyword, limit)`
- `GlobalSearchRequestDTO(keyword, limit)`
- `SpamReportRequestDTO(reportedUserId, reason)`
- `GroupCreateRequestDTO(groupName, encrypted, memberUsernames)`
- `GroupRefDTO(groupId, limit, beforeMessageId)`
- `GroupRenameRequestDTO(groupId, newName)`
- `GroupAddMemberRequestDTO(groupId, username)`
- `GroupMemberActionDTO(groupId, targetUserId)`
- `GroupSendMessageRequestDTO(groupId, content)`
- `GroupUpdatedPushDTO(eventType, group, affectedUserId, message)`
