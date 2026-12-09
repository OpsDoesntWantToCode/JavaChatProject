# H6 — NỐI 9 MÀN ADMIN TỪ DỮ LIỆU MẪU SANG SOCKET

> **Trạng thái:** Spec viết ngày 08/12/2026; 7 điểm mở (quyết định 25–31) đã chốt với Hải. Quy ước kỹ thuật ở §1.2 là đề xuất trong spec, sửa được khi duyệt. Chờ duyệt bản viết trước khi sang bước 2.
> **Ngữ cảnh chung:** [00-context.md](00-context.md). Hợp đồng `ADMIN_*` ở `docs/protocol.md` §2.7 (H3) và §2.8 (H4); API client ở [h5-admin-socket-client.md](h5-admin-socket-client.md) §5. Nếu mâu thuẫn với `protocol.md` hoặc mã H3–H5 thì tài liệu gốc thắng và phải sửa lại spec.
> **Nhánh:** `feat/admin-db`.

## 1. Quyết định

### 1.1 Đã chốt với Hải (08/12/2026)

| # | Điểm | Quyết định |
| :---: | :--- | :--- |
| 25 | Lọc A2 | **Server lọc** họ tên, username, trạng thái qua `AdminUserFilterDTO` (`sortBy = CREATED_AT`, `sortDir = DESC` cố định). Sắp xếp theo tiêu đề cột **ở client** (Collator `vi-VN` cho Họ tên) trên toàn bộ kết quả, vì Server không phân trang. Khác H4 (lọc chuỗi ở client) có chủ đích: dùng đúng phần lọc H3 đã làm. |
| 26 | Làm mới | Mỗi trang tải lại **mỗi lần được chọn** ở sidebar (giữ nguyên bộ lọc), có một nút **Làm mới** chung ở đầu trang (phím F5), và tự tải lại sau thao tác sửa của chính trang. Không tự tải định kỳ. |
| 27 | Dữ liệu mẫu | **Xóa** `AdminDemoData`, `AdminUserStore`, `AdminStatistics` và 3 script `check-users.ps1`, `check-statistics.ps1`, `check-demo-data.ps1`. Logic thuần (map DTO → dòng bảng, đọc khoảng ngày, lọc chuỗi/số, thông điệp lỗi) tách ra lớp không import `javafx.*` và có JUnit. UI kiểm bằng checklist thủ công với Server thật (§9.3). |
| 28 | Giới hạn lịch sử đăng nhập | ComboBox **Số dòng tối đa** `200 / 500 / 1000` (mặc định 200) ở A4 và hộp thoại lịch sử của một user (A3). Khi số dòng trả về bằng giới hạn, hiện ghi chú đang xem N lượt mới nhất. |
| 29 | Chi tiết nhóm (A5) | Bỏ cột "Tài khoản" (trạng thái thành viên) vì `GroupMemberDTO` không có `status`; thay bằng **Trực tuyến** và **Ngày tham gia**. Không sửa `src/shared/`. |
| 30 | Cột bổ sung | A2 thêm cột **Trực tuyến** (`UserDTO.online`); A5 thêm cột **Số thành viên** (`GroupDTO.memberCount`). Không thêm cột "Hoạt động gần nhất". |
| 31 | Kích hoạt request | **Tự động, debounce 300 ms** cho ô chữ gửi lên Server (A2, A4), khoảng ngày (A4, A6, A7, A9) và năm (A10, A11). Chỉ gửi khi giá trị hợp lệ và đã đổi; sai định dạng thì báo lỗi tại chỗ, không gửi. ComboBox (trạng thái, giới hạn, năm chọn từ danh sách) gửi ngay. Lọc chuỗi/số chạy ở client (A5–A9) vẫn áp dụng tức thì. |

### 1.2 Quy ước kỹ thuật (đề xuất trong spec)

| Điểm | Quy ước |
| :--- | :--- |
| Lỗi mạng | `AdminClientException.networkError() == true` → View **im lặng** bỏ qua (H5 đã đưa về màn đăng nhập và đóng mọi hộp thoại con). Không `Alert`, không ghi đè thông báo. |
| Lỗi nghiệp vụ | Thông điệp tiếng Việt của Server hiện **tại chỗ**: nhãn lỗi của trang (tải dữ liệu), nhãn lỗi trong hộp thoại (thêm/sửa/mật khẩu), `AdminDialogs.information` cho Khóa/Mở khóa/Xóa ở A2 (giữ cách cũ), nhãn phản hồi ở A6 (giữ cách cũ). |
| Phản hồi cũ | Mỗi "khe" request giữ số thế hệ; chỉ kết quả của lần gọi mới nhất được giao. Kết quả tới khi View đã rời Scene (đổi trang, đăng xuất) bị bỏ. |
| Sau thao tác sửa | Tải lại danh sách từ Server rồi chọn lại dòng theo `id`; không vá dòng cục bộ (dòng có thể không còn khớp bộ lọc Server). |
| Tự bảo vệ | UI tắt Khóa/Xóa trên dòng của chính Admin đang đăng nhập (H3 quyết định 7). Không tự đếm "Admin hoạt động cuối cùng" ở client: người thao tác luôn là Admin `ACTIVE`, nên khóa Admin khác không bao giờ làm số Admin `ACTIVE` về 0; Server vẫn chặn nếu có đua. |
| Kiểm tra phía client | Chỉ kiểm tra thuộc về giao diện: ngày `dd/MM/yyyy`, Từ ngày ≤ Đến ngày, năm 4 chữ số, ô số là số nguyên không âm, mật khẩu không trống và hai ô giống nhau. Mọi quy tắc nghiệp vụ (username, email, độ dài mật khẩu, năm 1900–2100) do Server kiểm. |
| Dòng bảng | Bảng dùng record view-model (không phải DTO): giữ `UserRow` (thêm `online`), thêm `AdminRows` cho các bảng khác. Thời điểm parse thành `OffsetDateTime` một lần để sắp xếp theo thời gian, không theo chuỗi. |
| Văn bản | Bỏ mọi chữ "mẫu", "Dữ liệu mẫu", "bản demo", "Chưa có thay đổi trên Server/Database", "(mẫu)", "chưa mã hóa thật" trên 9 màn và các hộp thoại. |

## 2. Phạm vi

**Trong phạm vi:** nối 9 trang và 5 hộp thoại Admin sang `AdminServiceClient`; nút Làm mới; tạo user có mật khẩu; cập nhật mật khẩu thật; xóa dữ liệu mẫu và script kiểm tra cũ; lớp thuần + JUnit; checklist thủ công với Server thật, gồm phần `PUSH_ACCOUNT_LOCKED` tới Admin mà H5 để lại.

**Ngoài phạm vi:** sửa `src/shared/`, `src/server/`, `pom.xml`; thay đổi hợp đồng `ADMIN_*`; phân trang; tự tải định kỳ hoặc push dữ liệu Admin; đổi role; cập nhật header sau khi Admin tự sửa hồ sơ (chỉ đổi ở lần đăng nhập sau); dọn lớp CSS không còn dùng (`preview-*`) và `AdminNavigation.Page.features()`; chụp lại ảnh minh chứng trong `docs/admin-spec/evidence/` (làm ở C3).

### 2.1 Đối chiếu tên màn

`admin-screens.md` đánh số A2–A11, `test-checklist.md` đánh số A1–A9. Spec này dùng số của `admin-screens.md`.

| `admin-screens.md` | `test-checklist.md` | Lớp | Hàm `AdminServiceClient` |
| :--- | :--- | :--- | :--- |
| A2 Quản lý người dùng | A1 | `UserManagementView` | `listUsers`, `changeUserStatus` |
| A3 Hồ sơ, mật khẩu, lịch sử, bạn bè | A1 | `UserEditDialog`, dialog mật khẩu, `UserLoginHistoryDialog`, `UserFriendsDialog` | `createUser`, `updateUser`, `resetPassword`, `userLoginHistory`, `userFriends` |
| A4 Lịch sử đăng nhập | A2 | `GlobalLoginHistoryView` | `globalLoginHistory` |
| A5 Nhóm chat | A3 | `GroupManagementView`, `GroupDetailDialog` | `listGroups`, `groupDetail` |
| A6 Báo cáo spam | A4 | `SpamReportView` | `listSpamReports`, `lockReportedUser` |
| A7 Đăng ký mới | A5 | `NewUsersView` | `newUsers` |
| A8 Thống kê bạn bè | A7 | `FriendStatisticsView` | `friendStats` |
| A9 Người dùng hoạt động | A8 | `ActiveUsersView` | `activeUsers` |
| A10 Biểu đồ đăng ký | A6 | `MonthlyStatisticsView(…, true)` | `registrationChart` |
| A11 Biểu đồ hoạt động | A9 | `MonthlyStatisticsView(…, false)` | `activityChart` |

## 3. Tệp cần tạo, sửa, xóa

Tất cả trong `src/admin/` và `test/admin/` (package `admin`), trừ tài liệu ở §8.

### 3.1 Mới

| Tệp | Vai trò | `javafx.*` |
| :--- | :--- | :---: |
| `AdminPage.java` | `interface AdminPage { void reload(); }` — mọi trang trong sidebar cài đặt. | Không |
| `AdminAsync.java` | Khe request "mới nhất thắng" và bộ debounce (§4). | Có |
| `AdminRows.java` | `final class` chứa các record dòng bảng và hàm `from(DTO)` (§5.2). | Không |
| `AdminFormat.java` | Parse thời điểm ISO, ngày sinh; định dạng `dd/MM/yyyy HH:mm` giờ VN (§5.3). | Không |
| `AdminFilters.java` | Lọc chuỗi, đọc ngưỡng số, so sánh `=`/`<`/`>`, chuẩn hóa ô trống → `null` (§5.4). | Không |

### 3.2 Sửa

| Tệp | Thay đổi |
| :--- | :--- |
| `AdminApplication.java` | `new AdminMainView(admin, service, this::logout)`. Không đổi gì khác. |
| `AdminMainView.java` | Constructor mới, bỏ constructor mẫu, nút Làm mới, gọi `reload()` khi chọn trang (§6.1). |
| `AdminClientException.java` | Thêm 2 hàm tĩnh `messageOf(Throwable)`, `isNetwork(Throwable)` (§4.3). |
| `UserRow.java` | Thêm trường `online`; thêm `static UserRow from(UserDTO)` (§5.1). |
| `AdminDateRange.java` | Bỏ phụ thuộc JavaFX: `parse(String, String)`, `parseDate(String)`, `fromIso()`, `toIso()`; bỏ `contains`, `read(DatePicker…)`, `picker` (§5.5). |
| `AdminTableSupport.java` | Nhận `picker(String id)` chuyển từ `AdminDateRange`; thêm `limitBox(String id)` (§6.3). |
| `UserManagementView.java`, `UserEditDialog.java`, `UserLoginHistoryDialog.java`, `UserFriendsDialog.java` | §6.2. |
| `GlobalLoginHistoryView.java` | §6.3. |
| `GroupManagementView.java`, `GroupDetailDialog.java` | §6.4. |
| `SpamReportView.java` | §6.5. |
| `NewUsersView.java`, `FriendStatisticsView.java`, `ActiveUsersView.java` | §6.6. |
| `MonthlyStatisticsView.java` | §6.7. |

### 3.3 Xóa

`AdminDemoData.java`, `AdminUserStore.java`, `AdminStatistics.java`, `check-users.ps1`, `check-statistics.ps1`, `check-demo-data.ps1`. Sau khi xóa, `grep -rn "AdminDemoData\|AdminUserStore\|AdminStatistics" src test` không còn kết quả.

### 3.4 Test mới (`test/admin/`)

| Tệp | Cần DB | Cần JavaFX |
| :--- | :---: | :---: |
| `AdminRowsTest.java` | Không | Không |
| `AdminDateRangeTest.java` | Không | Không |
| `AdminFiltersTest.java` | Không | Không |
| `AdminClientExceptionTest.java` | Không | Không |

## 4. `AdminAsync`

### 4.1 API

```java
final class AdminAsync {
    /** Một khe request: chỉ kết quả của lần gọi mới nhất được giao, trên FX thread. */
    static final class Latest {
        Latest(Node owner);
        <T> void run(Supplier<CompletableFuture<T>> call, Consumer<T> onSuccess, Consumer<String> onError);
        void cancel();                       // tăng thế hệ: bỏ kết quả đang chờ
    }
    /** Hoãn action tới khi ngừng kích hoạt 300 ms; chạy trên FX thread. */
    static final class Debouncer {
        Debouncer(Runnable action);          // trễ 300 ms (PauseTransition)
        void trigger();                      // đặt lại đồng hồ
        void now();                          // hủy chờ và chạy ngay
    }
}
```

### 4.2 Hành vi `Latest.run`

1. Tăng số thế hệ `g`, gọi `call.get()` (gọi trên FX thread; `AdminServiceClient` không chặn).
2. Khi future hoàn tất → `Platform.runLater`:
   - `g` không còn là thế hệ mới nhất → bỏ.
   - `owner.getScene() == null` → bỏ (trang đã rời màn hình hoặc đã đăng xuất; lần hiện lại sẽ tự tải).
   - Thành công → `onSuccess(value)`.
   - Lỗi và `AdminClientException.isNetwork(error)` → bỏ, log `FINE`.
   - Lỗi khác → `onError(AdminClientException.messageOf(error))`.
3. Mỗi View có **khe tải** (`load`) và, nếu có thao tác sửa, **khe thao tác** (`action`) riêng để lần tải lại không làm mất kết quả của thao tác.
4. Không có callback "luôn chạy": khi lỗi mạng, View bị bỏ cùng `AdminMainView` cũ (H5 tạo `AdminMainView` mới mỗi lần đăng nhập), nên trạng thái "đang bận" không cần mở lại.
5. Map DTO → dòng bảng làm **trong chuỗi future** (`thenApply`) để lỗi map thành lỗi của future, không ném trên FX thread.

### 4.3 `AdminClientException` bổ sung

```java
static String messageOf(Throwable error);   // gỡ CompletionException/ExecutionException;
                                            // AdminClientException → getMessage(); khác → "Thao tác thất bại."
static boolean isNetwork(Throwable error);  // gỡ như trên; true chỉ khi là AdminClientException có networkError()
```

## 5. Lớp thuần (không `javafx.*`)

### 5.1 `UserRow`

```java
public record UserRow(long id, String username, String fullName, String address, LocalDate dob,
        Gender gender, String email, Status status, Role role, boolean online,
        OffsetDateTime createdAt) {
    static UserRow from(UserDTO dto);
}
```

- `status`/`role` không thuộc enum hoặc `null` → `AdminClientException("Phản hồi từ máy chủ không hợp lệ.", false)` (dùng `AdminSocketClient.MSG_INVALID`).
- `gender` `null` hoặc giá trị lạ → `null`. `fullName`, `email` `null` → `""` (bảng và bộ lọc không phải kiểm `null`).
- `dobIso` qua `AdminFormat.parseDate`, `createdAtIso` qua `AdminFormat.parseTime`.
- Giữ `withStatus` nếu còn dùng; xóa nếu không.

### 5.2 `AdminRows`

| Record | Trường | Nguồn |
| :--- | :--- | :--- |
| `LoginRow` | `long id, long userId, String username, String fullName, OffsetDateTime loginTime` | `LoginHistoryDTO` |
| `GroupRow` | `long id, String name, String creatorUsername, int memberCount, boolean encrypted, OffsetDateTime createdAt` | `GroupDTO` |
| `MemberRow` | `long userId, String username, String fullName, boolean admin, boolean online, OffsetDateTime joinedAt` | `GroupMemberDTO` |
| `SpamRow` | `long id, String reporterUsername, long reportedId, String reportedUsername, UserRow.Status reportedStatus, String reason, OffsetDateTime createdAt` | `SpamReportDTO` |
| `FriendStatsRow` | `UserRow user, int directFriends, int friendsOfFriends` | `FriendStatsDTO` |
| `ActivityRow` | `UserRow user, int openAppCount, int chatPartners, int chatGroups` | `ActiveUserStatsDTO` |

Mỗi record có `static X from(DTO)`; `user` lồng `null` hoặc trạng thái lạ → lỗi phản hồi không hợp lệ như §5.1. Kèm hàm tiện ích `static <D, R> List<R> map(List<D>, Function<D, R>)` trả `List.copyOf`.

### 5.3 `AdminFormat`

- `ZONE = Asia/Ho_Chi_Minh`.
- `OffsetDateTime parseTime(String iso)`: `null` → `null`; parse `OffsetDateTime.parse` rồi đổi sang offset giờ VN; sai định dạng → lỗi phản hồi không hợp lệ.
- `LocalDate parseDate(String iso)`: `yyyy-MM-dd`, `null` → `null`; sai → lỗi phản hồi không hợp lệ.
- `String dateTime(OffsetDateTime)`: `dd/MM/yyyy HH:mm` giờ VN; `null` → `""`. Thay `UserManagementView.formatDate` ở mọi chỗ gọi.

### 5.4 `AdminFilters`

- `String blankToNull(String text)`: `strip()`, rỗng → `null`.
- `boolean contains(String value, String query)`: so khớp "chứa", không phân biệt hoa thường (`Locale.ROOT`), `query` rỗng → `true`, `value` `null` → coi như `""`.
- `Long threshold(String text, String invalidMessage)`: rỗng → `null`; không khớp `[0-9]+` → `IllegalArgumentException(invalidMessage)`; tràn `long` → `IllegalArgumentException("Số lượng quá lớn. Hãy nhập số nguyên không âm nhỏ hơn.")`.
- `boolean compare(long value, String op, Long threshold)`: `threshold == null` → `true`; `op ∈ {"=", "<", ">"}`, khác → `IllegalArgumentException("Chọn toán tử =, < hoặc >.")`.

### 5.5 `AdminDateRange`

```java
record AdminDateRange(LocalDate start, LocalDate end) {
    static AdminDateRange parse(String fromText, String toText);  // dd/MM/uuuu STRICT; ô trống = null
    static LocalDate parseDate(String text);                      // dùng cho converter của DatePicker
    String fromIso();                                             // yyyy-MM-dd hoặc null
    String toIso();
}
```

Ném `DateTimeException` khi sai định dạng (View báo "Ngày không hợp lệ. Nhập đúng dd/MM/yyyy hoặc chọn bằng lịch.") và `IllegalArgumentException("Từ ngày phải nhỏ hơn hoặc bằng Đến ngày.")` khi đảo ngược. `AdminServiceClient` nhận `LocalDate`, nên View truyền `range.start()`/`range.end()`; `fromIso`/`toIso` dùng cho `AdminLoginHistoryFilterDTO`.

## 6. Hành vi từng màn

Khuôn chung cho mọi trang: bố cục, id control, nhãn và cột giữ như bản demo trừ chỗ ghi rõ. Mỗi trang có nhãn đếm (`*-count`) và nhãn lỗi (`*-error`, `validation-message`) sẵn có.

- **Đang tải:** nhãn đếm hiện `Đang tải…`; giữ dữ liệu cũ trên bảng tới khi có kết quả mới (tránh nháy).
- **Tải lỗi nghiệp vụ:** nhãn lỗi hiện thông điệp Server, bảng xóa trắng, nhãn đếm `Không tải được dữ liệu`.
- **Bộ lọc gửi Server không hợp lệ:** nhãn lỗi hiện lỗi định dạng, `load.cancel()`, bảng xóa trắng, nhãn đếm `Bộ lọc chưa hợp lệ` (như bản demo).
- **Ghi chú cuối trang:** giữ câu giải thích nghiệp vụ, bỏ phần "Dữ liệu mẫu ·", đổi lớp `demo-note` → `muted`.

### 6.1 `AdminMainView`

- Constructor duy nhất `public AdminMainView(UserDTO admin, AdminServiceClient service, Runnable onLogout)`. Xóa `PREVIEW_ADMIN`, các constructor mẫu, `createPreview` và nhánh `default` của `switch`.
- Tạo trang lười trong `EnumMap` như cũ, truyền `service` (và `admin` cho A2, A6). Mỗi lần `showPage(page)`: đặt nội dung rồi gọi `((AdminPage) node).reload()`.
- Thêm nút `Làm mới` (id `page-refresh`, `secondary-button`) cạnh nút giao diện tối; bấm hoặc F5 (bắt bằng `addEventFilter(KeyEvent.KEY_PRESSED)` trên `AdminMainView`) → `reload()` của trang đang hiện. Tooltip `Tải lại dữ liệu từ máy chủ (F5)`.
- Comment lớp: bỏ "mẫu"/"bản xem trước".

### 6.2 A2/A3 — Người dùng

**`UserManagementView(AdminServiceClient service, UserDTO currentAdmin)`**

| Điểm | Quy định |
| :--- | :--- |
| Dữ liệu | `ObservableList<UserRow> rows` → `SortedList` gắn `table.comparatorProperty()`; bỏ `FilteredList`. Thứ tự mặc định cột Ngày tạo giảm dần như cũ. |
| `reload()` | `service.listUsers(new AdminUserFilterDTO(blankToNull(name), blankToNull(username), status, "CREATED_AT", "DESC"))`, `status` = `null` khi "Tất cả trạng thái", ngược lại `UserRow.Status.name()`. |
| Kích hoạt | Ô Họ tên, Tên đăng nhập → `Debouncer.trigger()`; ComboBox trạng thái và nút Xóa bộ lọc → `Debouncer.now()`. |
| Cột | ID, Tên đăng nhập, Họ tên, Email, Trạng thái (badge), **Trực tuyến** (`Online` / `—`, id cột không cần), Ngày tạo. Giảm `minWidth` Họ tên/Email để vừa 1000 px không có thanh cuộn ngang (kiểm ở §9.3). |
| Nhãn | Bỏ badge `DỮ LIỆU MẪU`. `user-summary`: `%d kết quả · %d hoạt động · %d đã khóa · %d đã xóa` (đếm trên kết quả hiện có). `user-result-count`: `%d người dùng khớp bộ lọc`. `user-feedback` ban đầu rỗng, lớp `muted`. |
| Nút | Giữ 8 nút và id. Tắt khi: chưa chọn; `DELETED` (Cập nhật, Mật khẩu, Khóa, Xóa); **đang chạy thao tác** (mọi nút sửa); **dòng của chính Admin** (Khóa, Xóa). Gợi ý chọn: `x · Không thể tự khóa hoặc tự xóa tài khoản đang đăng nhập.`; dòng thường: `x · Họ tên`. Bỏ `isLastActiveAdmin`. |
| Khóa/Mở/Xóa | Xác nhận: `Khóa tài khoản “x”? Người dùng đang trực tuyến sẽ bị đăng xuất ngay.` / `Mở khóa tài khoản “x”?` / `Xóa mềm “x”? Tài khoản đã xóa không thể sửa hoặc khôi phục; người dùng đang trực tuyến sẽ bị đăng xuất ngay.` → `changeUserStatus(id, next)` qua khe `action`. Thành công: `user-feedback` = `Đã khóa tài khoản x.` (`Đã mở khóa…`, `Đã xóa mềm…`) + ` Phiên đang mở của người dùng đã bị ngắt.` khi `sessionRevoked`; rồi `reload()` và chọn lại theo `id`. Lỗi nghiệp vụ: `AdminDialogs.information(this, "Không thể thực hiện", msg)`. |
| Thêm/Sửa | Mở `UserEditDialog`; trả `UserDTO` khi lưu thành công → feedback `Đã thêm người dùng x.` / `Đã cập nhật hồ sơ x.`, `reload()`, chọn lại theo `id` (nếu dòng không khớp bộ lọc hiện tại thì không chọn, feedback thêm ` Người dùng này không khớp bộ lọc hiện tại.`). |
| Cập nhật mật khẩu | Hộp thoại giữ bố cục cũ, tiêu đề `Cập nhật mật khẩu`, nút `Cập nhật`, ghi chú `Mật khẩu từ 6 ký tự, tối đa 72 byte. Phiên đang mở của người dùng không bị ngắt.` Bấm Cập nhật: kiểm tra client (không trống, hai ô giống nhau) → `resetPassword` qua khe `action`; trong lúc chờ tắt hai ô và hai nút, nút đổi `Đang cập nhật…`; thành công → đóng, feedback `Đã cập nhật mật khẩu cho x.`; lỗi nghiệp vụ → nhãn lỗi trong hộp thoại, mở lại control. `finally` xóa hai ô. |
| Lịch sử / Bạn bè | Mở hộp thoại với `UserRow` đang chọn. |

**`UserEditDialog(Node owner, AdminServiceClient service, UserRow current, boolean readOnly)`** — `Dialog<UserDTO>`

- Tiêu đề: `Chi tiết người dùng` / `Thêm người dùng` / `Cập nhật hồ sơ`. Header khi thêm: `Hồ sơ mới · Trạng thái Hoạt động · Vai trò USER`.
- Khi thêm có thêm 2 dòng `Mật khẩu *` (`profile-password`) và `Xác nhận mật khẩu *` (`profile-password-confirm`), `PasswordField`. Khi xem/sửa không có.
- Chế độ xem thêm dòng `Trực tuyến` (`Online`/`Offline`) dưới `Trạng thái / Quyền`.
- Ghi chú: xem → `Chế độ chỉ xem.`; thêm → `* Bắt buộc. Mật khẩu từ 6 ký tự, tối đa 72 byte.`; sửa → `* Bắt buộc. Không đổi được trạng thái, vai trò và mật khẩu ở đây.`
- Nút lưu `Lưu`. Event filter **luôn** `consume()`; đọc ngày sinh như cũ (lỗi parse → thông báo cũ); khi thêm, kiểm tra mật khẩu như dialog mật khẩu; dựng DTO:
  - `AdminUserCreateDTO(username, fullName, address, dobIso, gender, email, password)` / `AdminUserUpdateDTO(current.id(), …)`; chuỗi gửi nguyên văn (Server `strip`, chữ thường hóa); `address` rỗng → `null`; `gender` = `Gender.name()` hoặc `null`; `dobIso` = `LocalDate.toString()` hoặc `null`.
  - Gọi qua `Latest` riêng của hộp thoại; trong lúc chờ tắt form và hai nút, nút lưu đổi `Đang lưu…`.
  - Thành công → `setResult(user); close()`. Lỗi nghiệp vụ → `profile-error`, mở lại form, xóa hai ô mật khẩu.
- Đóng hộp thoại khi đang chờ: `Latest.cancel()` (kết quả vẫn được Server ghi; trang tải lại khi được mở lại hoặc bấm Làm mới).

**`UserLoginHistoryDialog(Node owner, AdminServiceClient service, UserRow user)`**: header `username · Lịch sử đăng nhập`; nội dung `GlobalLoginHistoryView(service, user.id())` (§6.3, chế độ một user); gọi `view.reload()` khi mở.

**`UserFriendsDialog(Node owner, AdminServiceClient service, UserRow user)`**

- Tải `userFriends(id)` khi mở; cột Tên đăng nhập, Họ tên, Trực tuyến (`dto.online`), Tài khoản (nhãn trạng thái).
- Chủ hồ sơ `DELETED` → không gọi Server, hiện `Tài khoản đã xóa không còn danh sách bạn bè hiện tại.` (Server cũng trả rỗng).
- Ghi chú: `Không tính bạn đã xóa; bạn bị khóa vẫn được giữ.` Đếm `N bạn bè`; lỗi → nhãn lỗi trong hộp thoại.

### 6.3 A4 — Lịch sử đăng nhập

**`GlobalLoginHistoryView(AdminServiceClient service)`** và **`GlobalLoginHistoryView(AdminServiceClient service, long userId)`** (chế độ một user, package-private).

- Dòng bảng `AdminRows.LoginRow`; cột Thời gian đăng nhập (giảm dần mặc định), Tên đăng nhập, Họ tên.
- Bộ lọc (chế độ toàn hệ thống): Tên đăng nhập, Từ ngày, Đến ngày, **Số dòng tối đa** (`AdminTableSupport.limitBox("login-limit")`: `ComboBox<Integer>` 200/500/1000, mặc định 200), Xóa bộ lọc. Chế độ một user chỉ hiện Số dòng tối đa (id `user-login-limit`).
- `reload()`: đọc `AdminDateRange.parse(...)`; hợp lệ → toàn hệ thống: `globalLoginHistory(new AdminLoginHistoryFilterDTO(blankToNull(username), range.fromIso(), range.toIso(), limit))`; một user: `userLoginHistory(userId, limit)`.
- Kích hoạt: ô username và text của hai ô ngày → `trigger()`; chọn ngày bằng lịch, đổi giới hạn, Xóa bộ lọc → `now()`.
- Đếm: `N lượt đăng nhập`; khi `N == limit` nối thêm ` · Đang hiển thị N lượt mới nhất; thu hẹp bộ lọc hoặc tăng số dòng để xem cũ hơn.`
- Ghi chú: `Giữ cả lịch sử của tài khoản đã khóa/xóa. Mới nhất trước.`
- Bỏ `implements AutoCloseable`, `userListener`; `UserLoginHistoryDialog` không còn gọi `close()`.

### 6.4 A5 — Nhóm chat

**`GroupManagementView(AdminServiceClient service)`**

- `reload()` → `listGroups()`; lọc tên nhóm ở client (`AdminFilters.contains`), tức thì.
- Cột: Tên nhóm (Collator `vi-VN`), Người tạo (`creatorUsername`), **Số thành viên**, Ngày tạo (giảm dần mặc định), Mã hóa nhóm (`Bật`/`Tắt`).
- Đếm `N / M nhóm`. Ghi chú `Số thành viên không tính tài khoản đã xóa.`
- Chi tiết (nút, nhấp đúp, Enter) → `GroupDetailDialog`.

**`GroupDetailDialog(Node owner, AdminServiceClient service, AdminRows.GroupRow group)`**

- Header `group.name()`; tải `groupDetail(id)` khi mở, trong lúc chờ `group-metadata` = `Đang tải…`.
- Metadata từ `group` trong phản hồi: `Người tạo: x · Ngày tạo: … \nMã hóa nhóm: Bật/Tắt`.
- Bảng thành viên (`MemberRow`): Tên đăng nhập, Họ tên, Vai trò nhóm (`Admin nhóm`/`Thành viên`), **Trực tuyến**, **Ngày tham gia**; giữ thứ tự Server (Admin nhóm trước). Bảng Admin nhóm: Tên đăng nhập, Họ tên, Trực tuyến.
- `THÀNH VIÊN (n)`, `ADMIN NHÓM (m)`. Ghi chú `Vai trò Admin chỉ áp dụng trong nhóm này. Không hiển thị tài khoản đã xóa.`
- Lỗi (nhóm không còn) → nhãn lỗi trong hộp thoại, hai bảng rỗng.

### 6.5 A6 — Báo cáo spam

**`SpamReportView(AdminServiceClient service, UserDTO currentAdmin)`**

- `reload()` → `listSpamReports(range.start(), range.end())`; lọc "Username bị báo cáo" ở client, tức thì; ngày → debounce.
- Dòng `AdminRows.SpamRow`; cột như cũ, "Tài khoản" = nhãn `reportedStatus`. Cột Thời gian giảm dần mặc định; Người bị báo cáo sắp xếp được.
- Nút Khóa bật khi chọn báo cáo có `reportedStatus == ACTIVE` và `reportedId != currentAdmin.id()` và không có thao tác đang chạy. Gợi ý: `Tài khoản x đang ở trạng thái “Đã khóa”, không thể khóa tiếp.` / `Không thể tự khóa tài khoản đang đăng nhập.` / `Có thể khóa tài khoản này.` + `\nLý do: …`.
- Xác nhận: `Khóa “x” — người bị báo cáo trong báo cáo #id? Người dùng đang trực tuyến sẽ bị đăng xuất ngay; báo cáo được giữ nguyên.` → `lockReportedUser(reportId)` qua khe `action`.
- Thành công: `spam-feedback` = `Đã khóa tài khoản x. Báo cáo được giữ nguyên.` + ` Phiên đang mở đã bị ngắt.` khi `sessionRevoked`; `reload()`, chọn lại theo `reportId` (mọi báo cáo cùng người bị báo cáo đều hiện "Đã khóa"). Lỗi nghiệp vụ → `spam-feedback` (giữ cách cũ).
- Bỏ đọc lại trạng thái sau xác nhận (Server là nguồn sự thật).

### 6.6 A7, A8, A9 — Bảng thống kê

| Màn | `reload()` | Lọc ở client | Đếm |
| :--- | :--- | :--- | :--- |
| A7 `NewUsersView(service)` | `newUsers(range.start(), range.end())` → `UserRow` | Họ tên | `N / M người đăng ký` (M = số dòng Server trả) |
| A8 `FriendStatisticsView(service)` | `friendStats()` → `FriendStatsRow` | Họ tên, toán tử, số bạn trực tiếp | `N / M người dùng chưa xóa` |
| A9 `ActiveUsersView(service)` | `activeUsers(range.start(), range.end())` → `ActivityRow` | Họ tên, chỉ số, toán tử, số lượng | `N / M người hoạt động trong khoảng ngày` |

- Giữ nguyên cột, id control và thông điệp lỗi bộ lọc; logic lọc gọi `AdminFilters`.
- Lọc client chạy lại trên danh sách đã tải (giữ `List` gốc trong View), không gọi Server. Chỉ thay đổi khoảng ngày (A7, A9) mới gọi lại Server qua debounce.
- Bộ lọc số sai → báo lỗi, bảng rỗng (như cũ), không gọi Server.
- Bỏ `implements AutoCloseable` và listener.

### 6.7 A10, A11 — Biểu đồ

**`MonthlyStatisticsView(AdminServiceClient service, boolean registrations)`**

- `reload()`: chữ trong ô năm khớp `[0-9]{4}` → gửi năm đó; rỗng hoặc lần tải đầu → gửi `null` (Server chọn năm hiện tại). Không khớp định dạng → lỗi `Năm phải gồm 4 chữ số. Chọn hoặc nhập lại năm.`, xóa biểu đồ, không gửi.
- Gọi `registrationChart(year)` / `activityChart(year)`.
- Thành công: đặt danh sách ComboBox = `years` (chuỗi), đặt giá trị và chữ của ô = `result.year()` **trong cờ `updatingYears`** để không kích hoạt request lặp; vẽ 12 cột và 12 nhãn giá trị như cũ; câu tóm tắt như cũ.
- Lỗi nghiệp vụ (năm ngoài 1900–2100) → nhãn lỗi hiện thông điệp Server, xóa biểu đồ và nhãn giá trị.
- Kích hoạt: gõ chữ → `trigger()`; chọn từ danh sách → `now()`.
- Ghi chú: bỏ "Dữ liệu mẫu ·", giữ phần giải thích. Bỏ `Clock`, `AutoCloseable`, listener.

## 7. Luồng phiên

- Không đổi luồng H5. `AdminApplication.showLogin` đóng mọi hộp thoại con có owner là Stage chính, nên hộp thoại đang chờ Server cũng đóng theo; kết quả tới sau bị `Latest` bỏ vì Scene của View đã `null`.
- `AdminDialogs.confirm`/`information` đang mở khi mất kết nối cũng bị đóng; `showAndWait` trả rỗng → View không làm gì.
- Nhiều request đồng thời từ nhiều trang đi chung một socket FIFO của H5; không cần khóa thêm ở UI.

## 8. Tài liệu cần cập nhật

| Tệp | Thay đổi | Ai |
| :--- | :--- | :--- |
| `docs/admin-spec/specs/00-context.md` §6 | Thêm khối "Đã chốt khi viết spec H6" (quyết định 25–31). Làm ngay ở bước 1. | Hải |
| `CLAUDE.md` | Bỏ dòng `powershell -File src/admin/check-users.ps1 …` trong "Commands not in AGENTS.md"; sửa câu "`admin.AdminLauncher` … not written yet (Task H5)". | Hải, báo Minh |
| `docs/plan.md` §4 | Tick Task H6 (bước 5). | Hải, Minh review |
| `docs/test-checklist.md` | Tick A1–A9 sau khi §9.3 đạt. | Hải |

Không sửa `pom.xml`, `src/shared/`, `src/server/`, `docs/protocol.md`.

## 9. Kế hoạch test

### 9.1 JUnit (không DB, không JavaFX)

| Lớp | Kịch bản |
| :--- | :--- |
| `AdminRowsTest` | `UserRow.from` đủ trường; `address`/`dob`/`gender`/`createdAtIso` `null`; `createdAtIso = "2026-10-31T17:00:00Z"` → `2026-11-01T00:00+07:00`; `status = "BANNED"` → lỗi "Phản hồi từ máy chủ không hợp lệ."; `gender = "X"` → `null`; `SpamRow.from` map `reportedStatus`; `FriendStatsRow.from` với `user = null` → lỗi; `map` trả danh sách bất biến. |
| `AdminDateRangeTest` | Hai ô trống → `(null, null)`, `fromIso() == null`; `01/11/2026`–`30/11/2026` → `2026-11-01`/`2026-11-30`; `31/02/2026` → `DateTimeException`; `2026-11-01` (sai mẫu) → `DateTimeException`; từ > đến → đúng thông điệp. |
| `AdminFiltersTest` | `contains("Nguyễn Thị Lan", "thị")` đúng; query rỗng đúng; `value = null`; `threshold("")` → `null`; `"-1"`, `"1,5"` → thông điệp truyền vào; `"99999999999999999999"` → "Số lượng quá lớn…"; `compare` với 3 toán tử và biên bằng nhau; toán tử lạ → lỗi; `blankToNull("  ")` → `null`. |
| `AdminClientExceptionTest` | `messageOf` gỡ `CompletionException(AdminClientException("x", false))` → `x`; `RuntimeException` → "Thao tác thất bại."; `isNetwork` đúng/sai theo cờ, kể cả khi bọc 2 lớp. |

### 9.2 Kiểm tra tĩnh

- `grep -rn "mẫu\|bản demo\|xem trước" src/admin/*.java` không còn chuỗi hiển thị nào.
- `grep -rn "AdminDemoData\|AdminUserStore\|AdminStatistics" src test` rỗng.
- `AdminRows`, `AdminFormat`, `AdminFilters`, `AdminDateRange`, `UserRow`, `AdminPage` không import `javafx.*`.

### 9.3 Kiểm thử thủ công với Server thật

Chuẩn bị: `java_chat_test` nạp lại `database.sql` + `seed_demo.sql`; chạy Server; `mvn -q package -DskipTests`; `java -jar target/Admin.jar`, đăng nhập `hai.admin` / `Admin@123`. Cần thêm `User.jar` cho các mục có user online.

| # | Màn (checklist) | Thao tác | Kỳ vọng |
| :---: | :--- | :--- | :--- |
| 1 | Chung | Mở lần lượt 9 trang | Không còn chữ "mẫu"/"xem trước"; mỗi trang hiện dữ liệu seed; không thanh cuộn ngang ở 1000×700 |
| 2 | A2 (A1) | Gõ `Trần` ở Họ tên (Server `ILIKE` phân biệt dấu); chọn trạng thái Đã khóa; Xóa bộ lọc | Sau ~300 ms còn `minh.dev`, `an.tran`, `mai.tran`; chỉ `ngoc.vo` khi lọc Đã khóa; Xóa bộ lọc hiện lại 15 user gồm `dung.do` |
| 3 | A2 (A1) | Bấm tiêu đề Họ tên, rồi Ngày tạo | Sắp tên theo tiếng Việt; ngày tạo theo thời gian |
| 4 | A2 (A1) | Thêm user `h6.test` (mật khẩu `Test@123`); thêm lại cùng username | Lần 1 thành công, dòng mới được chọn; lần 2 lỗi "Username đã được sử dụng…" trong hộp thoại, hộp thoại vẫn mở |
| 5 | A2 (A1) | Sửa họ tên `h6.test`; nhập email trùng `lan.nguyen@…` | Cập nhật thành công; email trùng báo lỗi của Server |
| 6 | A2 (A1) | Cập nhật mật khẩu `h6.test` thành `abc` rồi `Moi@1234`; đăng nhập `User.jar` bằng mật khẩu mới | `abc` bị Server từ chối; mật khẩu mới đăng nhập được |
| 7 | A2 (A1) | Đăng nhập `User.jar` bằng `lan.nguyen`; ở A2 thấy cột Trực tuyến `Online`; Khóa `lan.nguyen` | `User.jar` bị văng ngay với thông báo khóa; feedback có câu "Phiên đang mở … đã bị ngắt."; Mở khóa lại thành công |
| 8 | A2 (A1) | Chọn dòng `hai.admin`; chọn `dung.do` | Khóa/Xóa tắt với gợi ý tự khóa; `dung.do` chỉ bật Chi tiết, Lịch sử, Bạn bè |
| 9 | A3 (A1) | Lịch sử đăng nhập của `hai.admin`; đổi Số dòng tối đa | Mới nhất trước, có lượt vừa đăng nhập; đổi giới hạn tải lại |
| 10 | A3 (A1) | Bạn bè của `minh.dev`; của `dung.do` | Danh sách khớp seed, có cột Trực tuyến; `dung.do` hiện câu giải thích |
| 11 | A4 (A2) | Mở A4; lọc username `minh`; nhập Từ ngày `31/02/2026` | Mới nhất trước; lọc qua Server; ngày sai báo lỗi, không gửi request (log Server không có `ADMIN_GLOBAL_LOGIN_HISTORY` mới) |
| 12 | A5 (A3) | Lọc `Java`; sắp Tên nhóm/Ngày tạo; mở chi tiết "Nhóm Đồ Án Java 21" | Cột Số thành viên = 4; chi tiết có 4 thành viên, 2 Admin nhóm, cột Trực tuyến và Ngày tham gia |
| 13 | A6 (A4) | Đăng nhập `User.jar` bằng `nam.nguyen`; ở A6 lọc username `nam`, chọn báo cáo, Khóa | `User.jar` văng ngay; báo cáo vẫn còn, cột Tài khoản "Đã khóa", nút Khóa tắt |
| 14 | A7 (A5) | Chọn khoảng `01/11/2026`–`30/11/2026`; lọc họ tên; sắp xếp | Chỉ user tạo trong tháng 11 (giờ VN); lọc tên tức thì |
| 15 | A8 (A7) | Lọc `>` `1`; so số bạn trực tiếp của `minh.dev` với hộp thoại Bạn bè ở A3 | Hai số bằng nhau |
| 16 | A9 (A8) | Khoảng tháng 11/2026; lọc Lượt mở app `>` `0` | Số liệu khớp SQL đếm trên `activity_logs` |
| 17 | A10, A11 (A6, A9) | Mở biểu đồ; chọn năm khác trong danh sách; gõ `1800` | Mặc định năm hiện tại, đủ 12 cột; `1800` hiện lỗi "Năm không hợp lệ, cần từ 1900 đến 2100." của Server |
| 18 | Làm mới | Mở A2; sang A6 khóa `vy.le`; quay về A2; bấm F5 | Về A2 thấy `vy.le` "Đã khóa" ngay khi mở trang; F5 tải lại không lỗi |
| 19 | Push tới Admin (H5 để lại) | `UPDATE users SET role = 'ADMIN' WHERE username = 'h6.test'`; mở `Admin.jar` thứ hai đăng nhập `h6.test`; từ `hai.admin` khóa `h6.test` | `Admin.jar` thứ hai về màn đăng nhập với "Tài khoản của bạn đã bị quản trị viên khóa." |
| 20 | Mất kết nối | Mở hộp thoại Thêm người dùng, tắt Server | Hộp thoại đóng, về màn đăng nhập, không có `Alert` chồng |

Dọn sau kiểm thử: nạp lại seed (hoặc xóa `h6.test`).

### 9.4 Lệnh chạy

```powershell
mvn -q test -Dtest="AdminRowsTest,AdminDateRangeTest,AdminFiltersTest,AdminClientExceptionTest"
mvn -q test -Dtest="AdminSocketClientTest,AdminServiceClientTest"   # H5 vẫn xanh
mvn -q test
mvn -q package -DskipTests; java -jar target/Admin.jar
```

## 10. Tiêu chí hoàn thành

- [ ] 9 trang và 5 hộp thoại lấy dữ liệu và thao tác qua `AdminServiceClient`; không còn `AdminDemoData`, `AdminUserStore`, `AdminStatistics`, `check-*.ps1`.
- [ ] Quyết định 25–31 được thực hiện đúng (lọc A2 ở Server, tải lại khi mở trang + Làm mới/F5, giới hạn 200/500/1000, cột mới, debounce 300 ms).
- [ ] Lỗi mạng không mở `Alert`; lỗi nghiệp vụ hiện đúng thông điệp Server tại chỗ; phản hồi cũ không ghi đè dữ liệu mới.
- [ ] Không còn chữ "mẫu"/"bản demo"/"xem trước" trên giao diện.
- [ ] Lớp thuần không import `javafx.*`; test §9.1 xanh; `mvn -q test` không đỏ.
- [ ] Checklist §9.3 đạt; tick A1–A9 trong `test-checklist.md` và Task H6 trong `plan.md`.
- [ ] `CLAUDE.md` và `00-context.md` cập nhật theo §8.

## 11. Rủi ro và giới hạn đã biết

- **Không push dữ liệu Admin:** hai Admin cùng mở thấy dữ liệu lệch nhau tới khi chuyển trang hoặc bấm Làm mới. Chấp nhận theo quyết định 26.
- **Timeout 30 s của H5:** A8 (FOF) hoặc A4 với 1000 dòng trên dữ liệu lớn có thể chạm timeout và đưa Admin về màn đăng nhập. Dữ liệu đồ án nhỏ; nếu gặp thì tăng hằng số timeout ở H5.
- **Debounce và FIFO:** gõ nhanh vẫn có thể gửi vài request; chỉ kết quả mới nhất được hiển thị, các request cũ vẫn chiếm hàng đợi FIFO. Chấp nhận với 300 ms.
- **Admin cuối cùng:** UI chỉ tắt nút với chính mình. Nếu hai Admin khóa nhau cùng lúc, advisory lock của H3 để một bên thắng, bên kia nhận lỗi "Không thể khóa/hạ quyền Admin hoạt động cuối cùng…" qua `AdminDialogs.information`.
- **Header không đổi sau khi tự sửa hồ sơ:** họ tên ở header là của lúc đăng nhập.
- **Mất kiểm thử UI tự động:** bỏ 3 script headless; bù bằng JUnit cho logic thuần và checklist §9.3. Nếu cần kiểm thử UI tự động sau này, dựng `AdminMainView` trên `FakeAdminServer` của H5.
- **Ảnh minh chứng cũ:** `docs/admin-spec/evidence/*.jpg` chụp bản demo; chụp lại khi viết báo cáo (C3).
- **Độ rộng bảng A2:** thêm cột Trực tuyến làm bảng chật ở 1000 px; nếu vẫn tràn thì bỏ cột ID khỏi hiển thị mặc định thay vì bỏ cột Trực tuyến.
