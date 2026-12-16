# BÁO CÁO TRUY VẾT KIỂM THỬ MỐC 80% — JAVA CHAT SYSTEM

> **Mục đích:** Tài liệu đối chiếu 1:1 phục vụ `BaoCao.pdf` (cả phần yêu cầu bắt buộc `A1a–A9`, `U1–U12g` và mục 4 *"Chức năng & kỹ thuật nổi bật / làm thêm"* `X1–X15`).  
> **Quy tắc trạng thái:** Chỉ đánh dấu **`PASS`** khi đã chạy trực tiếp và thành công trên bản build cuối cùng; mọi mục cần xác nhận thủ công (hộp thư Gmail thật, gõ tiếng Việt IME, hoặc modal rơi vào ngắt mạch chống flaky) được ghi rõ **`NEEDS_MANUAL`**.

---

## 1. Thông tin Bản Build & Kết quả Thực thi Cuối cùng

### 1.0 Lượt kiểm chứng bổ sung 16/12/2026 — Task H7 (Admin 1.5, 4.2, 5.2) trên `feat/admin-db`

- Nền: `origin/main` tại `4b52399` + commit H7 (khởi tạo lại mật khẩu ngẫu nhiên qua email, lọc spam theo email, lọc người đăng ký mới theo email).
- `mvn clean package` trên `java_chat_test`: **170/170 PASS**, 0 skipped (thêm 6 test: `AdminUserServiceTest=19`, `AdminStatsServiceTest=14`, `PasswordUtilTest=5`).
- `script/tests/verify-release.ps1 -SkipBuild -IncludeAdmin -RunFullE2E`: **PASS** (`CLEAN-ROOM VERIFICATION PASSED (Port 18888)`); `SystemCriticalJourneysE2ETest` **34/34 PASS** (Admin 8, Auth 5, ExtraFeatures 10, FriendsAndDm 7, GroupsAndCrypto 3, JarLaunch 1).
- `AdminLiveUiWalkthroughRunner`: **EXIT 0**, `ADMIN_UI_UNCAUGHT=0`, thêm `02b`, `02c`, `05b`, `06b`. `CleanRoomUserUiLauncher`: **EXIT 0**, 0 uncaught. `DualStageCrossUiRunner`: **EXIT 0**, `UNCAUGHT=0`, kết quả từng kịch bản giống lượt trước.
- `release/` (SHA-256): `Server.jar` `578BF3E69D52A99F42D6E385276D9A8A35B722CB94813FB71BAD39436C840FF0`, `Admin.jar` `B69C0B2EA546865C17CE7BFB8A6FBB8B9B70130FFB2F713F56097BA8D0EA086B`, `User.jar` `74FFE7CCF71AD4251E57E7BC9F32F3664D69649261F9D83839446A9DDA40DB14`.
- `script/tests/pack-submission.ps1 -AllowMissingReport`: **PASS** (179 entries, `release/server.properties` trong ZIP chỉ chứa placeholder).

### 1.1 Lượt kiểm chứng trước (bản build `53721d6`)

- **Nhánh & Commit bản build cuối:** `feat/user-ui` tại `53721d6` (*fix(user): render inline color emoji and map offsets in RichTextComposer*, bao gồm toàn bộ thay đổi của `origin/main` / PR #15, `feat/admin-db` `36b7d4c` và 5 commit Đợt 1 `9bd2061..53721d6`).
- **3 Fat JAR cuối cùng trong `release/` (SHA-256 trùng khớp 100% với `target/` sau `53721d6`):**
  - `Server.jar`: `DF5EE4222A1CFF255072FF7DDB220F6C9BF6406128F9B5F818B877D559D33F3F`
  - `Admin.jar`: `F347DBF3FEB819901D89C8F8C2E8C0E7BDD0C4693263DCF1EC481159421B0B70`
  - `User.jar`: `7F0F335936B48135CA7A82BCA34E8A6ACD799E56AA9D68035F0C8EC202C318E9`
- **Tổng hợp lệnh kiểm chứng đã chạy trên bản cuối:**
  1. `script/database.sql` + `script/tests/email-uniqueness.sql` + `script/tests/schema-smoke.sql` trên DB tạm `java_chat_email_test_<12 hex>` (đã xóa sau khi chạy): **PASS**.
  2. `mvn clean package` trên `java_chat_test` (đã nạp `database.sql` + `seed_demo.sql`): **164/164 PASS** (gồm thêm test emoji/variation selector trong `RichComposerDocumentTest=4`; toàn bộ 7 class DB đều chạy `> 0` test: `AdminStatsHandlersDbTest=4`, `AdminStatsServiceTest=13`, `AdminUserServiceTest=15`, `AuthServiceTest=4`, `DirectChatServiceTest=2`, `FriendServiceTest=2`, `GroupServiceTest=2`).
  3. `script/tests/verify-release.ps1 -SkipBuild -IncludeAdmin -RunFullE2E -ServerConfigPath <temp-config>` (cấu hình tạm trỏ `java_chat_test`, không chạm `java_chat_db`): **PASS** (`CLEAN-ROOM VERIFICATION PASSED (Port 18888)`, chạy lại toàn bộ `SystemCriticalJourneysE2ETest` sau `53721d6`).
  4. `mvn test -Dtest=RealProvidersE2ETest -De2e.excludedGroups= -De2e.realProviders=true`: **2/2 PASS** (Gemini LLM thật `gemini-3.5-flash-lite` + 1 email Gmail SMTP thật).
  5. `e2e.CleanRoomUserUiLauncher` (`LiveUiWalkthroughRunner`): **EXIT 0**, `Uncaught exceptions: 0`, PNG tại `target/ui-verification/user/`.
  6. `admin.presentation.AdminLiveUiWalkthroughRunner`: **EXIT 0**, `ADMIN_UI_UNCAUGHT=0`, PNG tại `target/ui-verification/admin/`.
  7. `e2e.DualStageCrossUiRunner`: **EXIT 0**, `UNCAUGHT=0` (`SCENARIO_4_ADMIN_DETAIL_DIALOGS` PASS; 3 kịch bản modal/focus còn lại chuyển `MANUAL_CHECK_REQUIRED` theo cơ chế ngắt mạch).
  8. `script/tests/pack-submission.ps1 -AllowMissingReport`: **PASS** (179 entries, có `release/server.properties` placeholder trong ZIP, không tồn tại `release/server.properties` trên đĩa, giải nén sạch ngoài repo thành công).

---

## 2. Ma trận Truy vết Yêu cầu Đề bài — Phân hệ Admin (`A1a–A9`, Cổng P0)

| Mã | Phân loại | Các trường hợp kiểm thử (Happy / Edge / Error / Cross-sync) | Lớp kiểm chứng | Tên test & Ảnh PNG bằng chứng | Trạng thái thực tế |
| :--- | :--- | :--- | :--- | :--- | :---: |
| **A1a** | Đề bài | Xem danh sách user; lọc theo họ tên, username, trạng thái (`ACTIVE`/`LOCKED`/`DELETED`); sắp xếp theo tên/ngày tạo | DB, E2E-JAR, UI-Auto | `AdminUserServiceTest`, `SystemCriticalJourneysE2ETest$AdminAndCrossSync.a1aefAdminUserFilterSortHistoryAndFriends`, `02_admin_users_light.png`, `12_admin_users_dark.png` | **PASS** |
| **A1b** | Đề bài | Thêm user mới & cập nhật hồ sơ (họ tên, địa chỉ, ngày sinh, giới tính); đồng bộ User gọi `USER_GET_PROFILE` | DB, E2E-JAR, UI-Auto | `AdminUserServiceTest`, `a1bcdAdminCrudSyncResetPasswordLockUnlockDelete`, `02_admin_users_light.png` *(đồng bộ UI đã xác nhận ở X14)* | **PASS** |
| **A1c** | Đề bài | Khóa/mở khóa & xóa mềm user; khóa lúc User đang online đá văng phiên qua `PUSH_ACCOUNT_LOCKED`; chặn khóa/xóa Admin `ACTIVE` cuối | DB, E2E-JAR | `AdminUserServiceTest`, `a1AdminRbacAndLastActiveAdminGuard`, `a1bcdAdminCrudSyncResetPasswordLockUnlockDelete` | **PASS** |
| **A1d** | Đề bài | Cập nhật mật khẩu cho user; mật khẩu cũ bị chặn, mật khẩu mới đăng nhập được | DB, E2E-JAR | `AdminUserServiceTest`, `a1bcdAdminCrudSyncResetPasswordLockUnlockDelete` | **PASS** |
| **A1d'** | Phiếu tự đánh giá (Admin 1.5) | Khởi tạo lại mật khẩu: Server sinh mật khẩu ngẫu nhiên 12 ký tự và gửi tới email user (`ADMIN_USER_RESET_PASSWORD` không kèm `newPassword`); gửi mail lỗi → rollback, giữ mật khẩu cũ; chặn tài khoản đã xóa; User đang online nhận `PUSH_ACCOUNT_LOCKED` (`PASSWORD_RESET`) và bị đăng xuất; mật khẩu cũ bị chặn, mật khẩu trong email đăng nhập được | DB, E2E-JAR (SMTP loopback), UI-Auto | `AdminUserServiceTest.randomReset*` (4 test), `AdminServiceClientTest`, `a1bcdAdminCrudSyncResetPasswordLockUnlockDelete`, `AdminLiveUiWalkthroughRunner` (`02b_admin_random_reset_confirm.png`, `02c_admin_random_reset_done.png`) | **PASS** |
| **A1e** | Đề bài | Xem lịch sử đăng nhập của đúng user được chọn | DB, E2E-JAR, UI-Auto | `AdminUserServiceTest`, `a1aefAdminUserFilterSortHistoryAndFriends`, `DualStageCrossUiRunner` (`04a_admin_user_login_history.png`) | **PASS** |
| **A1f** | Đề bài | Xem danh sách bạn bè của đúng user được chọn | DB, E2E-JAR, UI-Auto | `AdminUserServiceTest`, `a1aefAdminUserFilterSortHistoryAndFriends`, `AdminLiveUiWalkthroughRunner` | **PASS** |
| **A2** | Đề bài | Danh sách đăng nhập toàn hệ thống theo thứ tự mới nhất trước; lọc username/khoảng ngày | DB, E2E-JAR, UI-Auto | `AdminStatsServiceTest`, `a2a3AdminGlobalLoginHistoryAndGroupsDetail`, `03_admin_login_history_light.png` | **PASS** |
| **A3a–b** | Đề bài | Danh sách nhóm chat; lọc theo tên nhóm, sắp xếp tên/ngày tạo (client `TableView`) | DB, E2E-JAR, UI-Auto | `AdminStatsServiceTest`, `AdminFiltersTest`, `a2a3AdminGlobalLoginHistoryAndGroupsDetail`, `AdminLiveUiWalkthroughRunner` (`04_admin_groups_light.png`, `13_admin_groups_dark.png`) | **PASS** |
| **A3c–d** | Đề bài | Xem danh sách thành viên và danh sách Admin của 1 nhóm | DB, E2E-JAR, UI-Auto | `AdminStatsServiceTest`, `a2a3AdminGlobalLoginHistoryAndGroupsDetail`, `DualStageCrossUiRunner` (`04b_admin_group_detail.png`) | **PASS** |
| **A4a–d** | Đề bài + Phiếu tự đánh giá (Admin 4.2) | Danh sách báo cáo spam (lọc thời gian/username/**email** người bị báo cáo, sắp xếp) và khóa tài khoản người bị báo cáo đá văng phiên online; người báo cáo không nhận email người bị báo cáo | DB, E2E-JAR, UI-Auto | `AdminStatsServiceTest.spamListCarriesReportedEmailForAdminFilter`, `AdminRowsTest`, `a4AdminSpamListDateRangeAndLiveLockKick`, `AdminLiveUiWalkthroughRunner` (`05_admin_spam_light.png`, `05b_admin_spam_email_filter.png`) | **PASS** |
| **A5a–b** | Đề bài + Phiếu tự đánh giá (Admin 5.2) | Người dùng đăng ký mới trong khoảng thời gian; lọc họ tên/**email**, sắp xếp tên/ngày tạo | DB, E2E-JAR, UI-Auto | `AdminStatsServiceTest`, `a5a6AdminNewUsersAndRegistrationChart12Months`, `AdminLiveUiWalkthroughRunner` (`06_admin_new_users_light.png`, `06b_admin_new_users_email_filter.png`) | **PASS** |
| **A6** | Đề bài | Biểu đồ số lượng đăng ký mới theo năm (đủ 12 tháng, có tháng `0`) | DB, E2E-JAR, UI-Auto | `AdminStatsHandlersDbTest`, `a5a6AdminNewUsersAndRegistrationChart12Months`, `AdminLiveUiWalkthroughRunner` (`07_admin_reg_chart_light.png`) | **PASS** |
| **A7a–c** | Đề bài | Thống kê bạn bè trực tiếp & bạn của bạn (FOF, loại trừ bản thân & bạn trực tiếp); lọc `=`, `<`, `>`, tên, sắp xếp | DB, E2E-JAR, UI-Auto | `AdminStatsServiceTest`, `AdminFiltersTest`, `a7AdminFriendStatsFofTriad`, `AdminLiveUiWalkthroughRunner` (`08_admin_friend_stats_light.png`) | **PASS** |
| **A8a–c** | Đề bài | Thống kê người dùng hoạt động (lượt mở app, số người chat, số nhóm chat); lọc `=`, `<`, `>`, tên, sắp xếp | DB, E2E-JAR, UI-Auto | `AdminStatsServiceTest`, `a8a9AdminActiveUsersAndActivityChart12Months`, `AdminLiveUiWalkthroughRunner` (`09_admin_active_users_light.png`) | **PASS** |
| **A9** | Đề bài | Biểu đồ người dùng hoạt động theo năm (12 tháng, đếm `DISTINCT user_id`) | DB, E2E-JAR, UI-Auto | `AdminStatsHandlersDbTest`, `a8a9AdminActiveUsersAndActivityChart12Months`, `AdminLiveUiWalkthroughRunner` (`10_admin_activity_chart_light.png`, `11_admin_activity_chart_dark.png`) | **PASS** |

---

## 3. Ma trận Truy vết Yêu cầu Đề bài — Phân hệ User (`U1–U12g`, Cổng P0)

| Mã | Phân loại | Các trường hợp kiểm thử (Happy / Edge / Error / Persistence) | Lớp kiểm chứng | Tên test & Ảnh PNG bằng chứng | Trạng thái thực tế |
| :--- | :--- | :--- | :--- | :--- | :---: |
| **U1** | Đề bài | Đăng ký tài khoản đủ 7 trường; từ chối trùng username hoặc email `ACTIVE` | SQL, DB, E2E-JAR, UI-Auto | `email-uniqueness.sql`, `AuthServiceTest`, `u1RegisterAndDuplicateGuards`, `03_register_light.png` | **PASS** |
| **U2** | Đề bài | Cập nhật thông tin hồ sơ; giữ nguyên sau đăng xuất/đăng nhập lại | DB, E2E-JAR | `AuthServiceTest`, `u2UpdateProfilePersistsAcrossRelogin` | **PASS** |
| **U3** | Đề bài | Khởi tạo lại mật khẩu: SMTP loopback trích mật khẩu random → đăng nhập lại; **và** gửi 1 email thật qua Gmail SMTP | DB, E2E-JAR, E2E-Real, UI-Auto | `MailServiceTest`, `u3ForgotPasswordLoopbackRoundTrip`, `RealProvidersE2ETest.realGmailSmtpSendsPasswordResetEmail`, `02_forgot_light.png` | **PASS** *(đã xác nhận ảnh chụp hộp thư Gmail nhận email tiếng Việt UTF-8 ngày 16/12/2026)* |
| **U4** | Đề bài | Cập nhật mật khẩu: sai mật khẩu cũ bị từ chối; đúng mật khẩu mới đăng nhập được | DB, E2E-JAR | `AuthServiceTest`, `u4ChangePasswordWrongAndRightOld` | **PASS** |
| **U5** | Đề bài | Đăng nhập đúng vào Workspace; sai mật khẩu / `LOCKED` / `DELETED` bị chặn và không ghi `login_history` | DB, E2E-JAR, UI-Auto | `AuthServiceTest`, `u5LoginErrorsAndActivityIdempotency`, `01_login_light.png`, `01b_login_error_inline.png` | **PASS** |
| **U6a–c** | Đề bài | Danh sách bạn bè (lọc tên, Online/Offline), gửi lời mời kết bạn, hủy kết bạn | DB, E2E-JAR, UI-Auto | `FriendServiceTest`, `u6u7FriendRequestRejectAcceptFilterAndUnfriend`, `05_friends_light.png` | **PASS** |
| **U6d** | Đề bài | Block tài khoản: xóa quan hệ bạn bè, chuyển lời mời `PENDING` thành `REJECTED`, chặn gửi kết bạn lại & DM | DB, E2E-JAR | `FriendServiceTest`, `u6dBlockRemovesFriendshipCancelsPendingAndBlocksDm` | **PASS** |
| **U7a–b** | Đề bài | Danh sách yêu cầu kết bạn (lọc theo tên) & Đồng ý / Từ chối | DB, E2E-JAR, UI-Auto | `FriendServiceTest`, `u6u7FriendRequestRejectAcceptFilterAndUnfriend`, `05_friends_light.png` | **PASS** |
| **U8** | Đề bài | Danh sách bạn bè đang Online: lọc tên, ẩn khi logout | DB, E2E-JAR | `FriendServiceTest`, `u8u9OnlineListAndSearchExcludesBlocker` | **PASS** |
| **U9** | Đề bài | Tìm người hệ thống theo username/tên (ẩn người đã block mình) | DB, E2E-JAR | `FriendServiceTest`, `u8u9OnlineListAndSearchExcludesBlocker` | **PASS** |
| **U10** | Đề bài | Báo cáo spam (chặn khi chưa từng chat / tự báo cáo / báo cáo trùng) | DB, E2E-JAR, UI-Auto | `u10SpamReportSubmissionPersists`, `14_spam_report_light.png` | **PASS** |
| **U11a–c** | Đề bài | Chat 1-1 realtime khi online, gửi khi đối phương offline & nhận khi online lại, xem lịch sử | DB, E2E-JAR, UI-Auto | `DirectChatServiceTest`, `u11abcDmRealtimeAndOfflineDeliveryPersistence`, `07_dm_chat_light.png` | **PASS** |
| **U11d–e** | Đề bài | Xóa toàn bộ lịch sử & xóa 1/nhiều dòng phía tôi (bên đối thoại vẫn còn nguyên) | DB, E2E-JAR | `DirectChatServiceTest`, `u11deDmHideMessagesAndClearAllAreOneSided` | **PASS** |
| **U11f–g** | Đề bài | Tìm kiếm chuỗi trong hội thoại 1 người & toàn cục (loại trừ tin đã ẩn/xóa) | DB, E2E-JAR, UI-Auto | `DirectChatServiceTest`, `u11fgDmLocalAndGlobalSearchExcludeHidden`, `08b_dm_internal_search.png`, `10_global_search_light.png` | **PASS** |
| **U11h** | Đề bài | Gọi LLM gợi ý trả lời (loopback + **Gemini `gemini-3.5-flash-lite` thật**) | Unit, E2E-JAR, E2E-Real | `LlmServiceTest`, `RealProvidersE2ETest.realLlmSuggestsVietnameseRepliesWithConfiguredModel`, `x10LlmFourStylesAndErrorPaths` | **PASS** *(đã xác nhận nút Áp dụng trên UI ngày 16/12/2026)* |
| **U12a** | Đề bài | Tạo nhóm chat (chặn 0 thành viên; hỗ trợ có/không mã hóa) | DB, E2E-JAR, UI-Auto | `GroupServiceTest`, `u12afgCreateGroupAndEncryptedAesGcmRoundTrip`, `11_group_create_light.png` | **PASS** |
| **U12b–e** | Đề bài | Đổi tên nhóm, thêm thành viên, gán quyền Admin, xóa thành viên (chỉ Admin xóa được) | DB, E2E-JAR, UI-Auto | `GroupServiceTest`, `u12bcdeRenameAddAssignAdminAndRemoveRbac`, `12_group_chat_and_drawer_light.png`, `13_member_add_light.png` | **PASS** |
| **U12f–g** | Đề bài | Chat nhóm realtime & Mã hóa AES-GCM Server-side (DB lưu ciphertext + IV 12-byte khác nhau mỗi tin; chặn người ngoài) | Unit, DB, E2E-JAR | `GroupCryptoServiceTest`, `u12afgCreateGroupAndEncryptedAesGcmRoundTrip`, `nonMemberBlockedAndLastAdminLeaveSuccession` | **PASS** |

---

## 4. Ma trận Truy vết Tính năng Làm thêm (`X1–X15`, Cổng P1 — Nguồn Mục 4 `BaoCao.pdf`)

| Mã | Phân loại | Các trường hợp kiểm thử | Lớp kiểm chứng | Tên test & Ảnh PNG bằng chứng | Trạng thái thực tế |
| :--- | :--- | :--- | :--- | :--- | :---: |
| **X1** | Làm thêm | Soạn thảo Rich-text WYSIWYG (`Ctrl+B`, `Ctrl+I`, `Ctrl+E`), round-trip DM & nhóm AES-GCM | Unit, E2E-JAR, UI-Auto | `RichComposerDocumentTest`, `RichMessageCodecTest`, `x1x2RichTextAndEmojiRoundTrip`, `07a_dm_composer_reply_image_preview.png` | **PASS** *(đã xác nhận kiểm tra tay tiếng Việt IME ngày 16/12/2026)* |
| **X2** | Làm thêm | Emoji đa sắc, Emoji Picker (tìm tiếng Việt), Jumbo Emoji & di chuyển con trỏ surrogate pair | Unit, E2E-JAR, UI-Auto | `ColorEmojiFactoryTest`, `x1x2RichTextAndEmojiRoundTrip`, `06_emoji_picker.png` | **PASS** |
| **X3** | Làm thêm | Đính kèm/dán ảnh nén tự động, Lightbox, lưu ảnh, kho ảnh chung & chặn tin vượt 64 KB | Unit, E2E-JAR, UI-Auto | `ImageAttachmentCodecTest`, `x3ImageAttachmentAndOversizedGuard`, `08_lightbox_light.png`, `09_direct_drawer_light.png` | **PASS** |
| **X4** | Làm thêm | Trả lời/trích dẫn tin nhắn & xử lý an toàn khi tin gốc đã bị ẩn | Unit, E2E-JAR, UI-Auto | `RichMessageCodecTest`, `x4ReplyPayloadAndHiddenParentGraceful`, `07a_dm_composer_reply_image_preview.png` | **PASS** |
| **X5** | Làm thêm | Bộ đếm chưa đọc, `DM_MARK_READ`, thứ tự hội thoại; trạng thái `Sent`/`Delivered`/`Seen` | E2E-JAR | `x5UnreadCounterMarkReadAndOrder` *(lưu ý: `unreadCount`/`DM_MARK_READ`/thứ tự hội thoại **PASS**; server hiện chưa đẩy push realtime cho tick `Delivered`/`Seen`)* | **NEEDS_MANUAL** *(hoặc ghi rõ giới hạn tick `Delivered`/`Seen` nếu đưa vào báo cáo)* |
| **X6** | Làm thêm | Phân trang lịch sử tin nhắn theo cursor `beforeId` (DM & Group, không trùng/sót tin) | E2E-JAR | `x6DmAndGroupCursorPagination` | **PASS** |
| **X7** | Làm thêm | Push Online/Offline realtime (`PUSH_FRIEND_STATUS`) & Graceful Disconnect khi rớt socket đột ngột | E2E-JAR | `SessionManagerTest`, `x7PresencePushAndAbruptDisconnect` | **PASS** |
| **X8** | Làm thêm | Push cập nhật nhóm (`PUSH_GROUP_UPDATED`) & Rời nhóm kế thừa Admin / thành viên cuối rời nhóm | E2E-JAR | `x8GroupUpdatedPushAndLastMemberLeave`, `nonMemberBlockedAndLastAdminLeaveSuccession` | **PASS** |
| **X9** | Làm thêm | Push khóa tài khoản realtime (`PUSH_ACCOUNT_LOCKED`), không auto-reconnect & logout sạch | Unit, E2E-JAR | `UserSocketClientTest`, `x9AccountLockedNoAutoReconnectAndLogoutClean` | **PASS** |
| **X10** | Làm thêm | AI `/ai`, 4 phong cách, ngữ cảnh, chặn nháp trống / URL mặc định `api.example.com` / HTTP 500 / JSON lỗi | Unit, E2E-JAR, E2E-Real | `LlmServiceTest`, `x10LlmFourStylesAndErrorPaths`, `RealProvidersE2ETest` | **PASS** *(đã xác nhận nút Áp dụng trên UI ngày 16/12/2026)* |
| **X11** | Làm thêm | Chuyển giao diện Sáng / Tối (`"Chạng Vạng"` / `#theme-toggle`) cho cả User & Admin | Unit, UI-Auto | `UiThemeComplianceTest`, `15_settings_appearance_dark.png`, `16_workspace_dark_after_settings.png`, `11_admin_activity_chart_dark.png`, `12_admin_users_dark.png` | **PASS** |
| **X12** | Làm thêm | Thanh tiêu đề không viền (`CustomTitleBar`), nút Khóa/Đăng xuất, Carousel chào mừng | UI-Auto | `04_workspace_initial.png`, `18_after_logout_login.png` | **PASS** |
| **X13** | Làm thêm | Phím tắt (`Ctrl+K`, `Ctrl+\`, `Ctrl+B/I/E`, `Esc`) & xóa nhiều tin nhắn cùng lúc (`DM_HIDE_MESSAGES`) | E2E-JAR, UI-Auto | `x13x14MultiHideAndAdminDateRangeGuards`, `10_global_search_light.png` | **PASS** *(nút đa chọn trên toolbar bấm tay 1 lần)* |
| **X14** | Làm thêm | Advisory lock (`pg_advisory_xact_lock(-1)`), giới hạn 200/500/1000, lỗi `Từ ngày > Đến ngày`, đồng bộ hồ sơ Admin→User | DB, E2E-JAR, UI-Auto | `AdminUserServiceTest`, `x13x14MultiHideAndAdminDateRangeGuards`, `AdminLiveUiWalkthroughRunner` | **PASS** *(logic server & E2E PASS; luồng UI `SCENARIO_1_PROFILE_SYNC` đã xác nhận kiểm tra tay ngày 16/12/2026)* |
| **X15** | Làm thêm | Cấu hình ngoài không cần build lại JAR (`server.properties`/`client.properties` cạnh JAR) & che bí mật | Unit, E2E-JAR, Clean-Room | `ServerConfigTest`, `ClientConfigTest`, `JarLaunchJourneys`, `verify-release.ps1` | **PASS** |

---

## 5. Checklist Kiểm tra Thủ công Ngắn (5–10 phút trước khi quay Video)

1. **[x] Mở hộp thư Gmail** của tài khoản đã cấu hình trong `server.properties` → xác nhận có **1 email khôi phục mật khẩu** từ `RealProvidersE2ETest` (đã gửi tới `op***@gmail.com`). *(Đã xác nhận ngày 16/12/2026 qua ảnh chụp Gmail: hiển thị tiếng Việt có dấu UTF-8 chính xác cho tài khoản thử nghiệm "Kiểm Thử Email Thật".)*
2. **[x] Test gõ tiếng Việt IME + Emoji + phím `←` / `→`** trong ô soạn tin [RichTextComposer.java](../src/user/presentation/RichTextComposer.java) sau khi merge PR #15 (kiểm tra con trỏ không lệch khi ô trống và đi qua emoji mượt). *(Người dùng xác nhận kiểm tra tay OK ngày 16/12/2026.)*
3. **[x] Bấm nhanh 3 kịch bản `MANUAL_CHECK_REQUIRED` từ `DualStageCrossUiRunner`** *(Người dùng xác nhận kiểm tra tay OK ngày 16/12/2026)*:
   - Mở User + Admin cùng lúc → Admin sửa họ tên User → User mở Cài đặt xác nhận cả hộp thoại lẫn avatar góc trên bên trái cập nhật tên mới (`SCENARIO_1_PROFILE_SYNC`).
   - Trên khung chat User, gõ `/ai toi gui bao cao tre` → bấm `Lịch sự hơn` → bấm `Áp dụng` xác nhận điền vào ô chat mà không tự gửi (`SCENARIO_5_USER_AI_AND_SHORTCUTS`).
   - User gửi báo cáo spam → Admin vào `Báo cáo spam` bấm `Khóa tài khoản` → cửa sổ User tự văng về màn hình đăng nhập (`SCENARIO_3_SPAM_LOCK_KICK`).
4. **[ ] Duyệt nhanh ảnh PNG** trong `target/ui-verification/{user,admin,cross}/` để chọn ảnh đẹp đưa vào `BaoCao.pdf`.

---

## 6. Danh sách Tệp Dùng chung / Vùng Hải Cần Review Chéo trước khi Merge `main`

- **6 commit GĐ4 có sẵn trên `feat/user-ui` (`09/12`):** `44f84a2`..`62b2fc5` (chạm `src/server/`, `src/admin/`, `pom.xml`, `script/`).
- **Chỉnh sửa mới ở Đợt 1 chạm vùng chung / vùng Hải:**
  - [LlmService.java](../src/server/service/LlmService.java): chặn thêm `DEFAULT_API_URL` (`https://api.example.com/v1/chat/completions`).
  - [pack-submission.ps1](../script/tests/pack-submission.ps1): thêm kiểm tra Báo cáo tự đánh giá và tự ghi bản placeholder `release/server.properties` vào bên trong file ZIP.
  - [plan.md](plan.md), [test-checklist.md](test-checklist.md), [verification-report.md](verification-report.md).
- **`src/admin/`:** Giữ nguyên **100% không sửa** trong Đợt 1.
