# H5 — KẾT NỐI SOCKET VÀ ĐĂNG NHẬP CHO ADMIN CLIENT

> **Trạng thái:** Đã hoàn thành và kiểm thử ngày 08/12/2026 (Minh đã review phần vùng chung). Quyết định 17–20 chốt trước khi tạm dừng; 21–24 chốt sau khi `main` (PR #11, `1ee1fb5`) được merge vào `feat/admin-db` ở `9bbe245`. Phần vùng chung (§8) cần Minh review.
> **Ngữ cảnh chung:** [00-context.md](00-context.md). Hợp đồng `ADMIN_*` ở `docs/protocol.md` §2.7 (H3) và §2.8 (H4); `AUTH_LOGIN`/`AUTH_LOGOUT` ở §2.1 và §2.9. Nếu mâu thuẫn với `protocol.md`, ADR-005 hoặc mã của Minh thì tài liệu gốc thắng và phải sửa lại spec.
> **Nhánh:** `feat/admin-db`.

## 1. Quyết định đã chốt

| # | Điểm | Quyết định |
| :---: | :--- | :--- |
| 17 | Lớp kết nối | Viết lớp riêng `admin.AdminSocketClient` trong `src/admin/`, theo khuôn `user.UserSocketClient` của Minh (một socket dài hạn, hàng đợi phản hồi FIFO, timeout, tách `PUSH_*`, `session_id` UUID sinh một lần) nhưng gọn hơn. Không đụng `src/shared/`, không import `user.*`. Phần vận chuyển không dùng `javafx.*` để test được khi không có màn hình. |
| 18 | Phạm vi API | H5 làm cả `admin.AdminServiceClient`: 17 hàm định kiểu cho `ADMIN_*` (8 của H3, 9 của H4), trả `CompletableFuture<…>` theo đúng `protocol.md` §2.7–§2.8, kèm `login`/`logout`. Đối xứng với `UserServiceClient`. H6 chỉ còn nối UI. |
| 19 | Mất kết nối | Không tự kết nối lại và không giữ mật khẩu trong RAM. Khi socket đóng (Server tắt, rớt mạng, cùng tài khoản đăng nhập ở nơi khác khiến `SessionManager.register` đóng phiên cũ) hoặc nhận `PUSH_ACCOUNT_LOCKED`: hiện thông báo tiếng Việt, đóng phiên rồi quay về màn đăng nhập, giữ sẵn username. |
| 20 | Màn đăng nhập | Dùng một Stage 1000×700. Root ban đầu là `AdminLoginDialog` (một `Pane`, giữ tên theo `plan.md`/ADR-005), thẻ căn giữa, dùng token của `admin.css`. Đăng nhập thành công thì đổi root sang `AdminMainView`; đăng xuất hoặc mất kết nối thì đổi lại. |
| 21 | Kiểm thử | Test tự động dùng `ServerSocket` giả trong `test/admin/` (không DB, không JavaFX). Kiểm thử thủ công với Server thật và `hai.admin` trên `java_chat_test` làm **ngay trong H5** (§9.3), vì `main` đã có `AuthService`. Không viết test khởi động `ServerApplication` thật. |
| 22 | `OPEN_APP` của Admin | Bỏ ghi `OPEN_APP` khi `clientType = "ADMIN"`; vẫn ghi `login_history` (A2/A4 vẫn thấy lượt đăng nhập Admin). Hải sửa một điều kiện trong `AuthService.login` và thêm một test vào `AuthServiceTest`, Minh review (§8). Đăng nhập bằng `User.jar` (kể cả tài khoản `ADMIN`) vẫn ghi `OPEN_APP` như cũ. |
| 23 | Chạy Admin khi phát triển | Không sửa `pom.xml`. Chạy `mvn -q package -DskipTests` rồi `java -jar target/Admin.jar`, hoặc Run `admin.AdminLauncher` trong IDE. |
| 24 | UI trong H5 | Header hiện họ tên và username thật của Admin đang đăng nhập; nút Đăng xuất gọi `AUTH_LOGOUT` rồi về màn đăng nhập; bỏ chữ "Tài khoản mẫu", "bản xem trước" ở header, hộp thoại đăng xuất và chân sidebar. 9 màn vẫn chạy `AdminDemoData` tới H6. |

## 2. Phạm vi

**Trong phạm vi:** `AdminSocketClient`, `AdminServiceClient` (17 action `ADMIN_*` + `AUTH_LOGIN`/`AUTH_LOGOUT`), `AdminLoginDialog`, `AdminLauncher`; sửa `AdminApplication`, `AdminMainView`, `AdminNavigation` (một nhãn), `admin.css`; sửa `AuthService.login` theo quyết định 22; test client bằng Server giả; kiểm thử thủ công với Server thật.

**Ngoài phạm vi:** nối 9 màn sang socket (H6); tự kết nối lại; quên mật khẩu, đổi mật khẩu, sửa hồ sơ của chính Admin từ `Admin.jar`; ô nhập host/port trên màn đăng nhập (dùng `client.properties`); sửa `pom.xml`, `Dispatcher`, `SessionManager`, `src/shared/`.

## 3. Tệp cần tạo và sửa

### 3.1 Client Admin (`src/admin/`)

| Tệp | Mới/Sửa | Vai trò |
| :--- | :---: | :--- |
| `AdminSocketClient.java` | Mới | Vận chuyển NDJSON (§4). Không import `javafx.*`, `user.*`. |
| `AdminConnectionListener.java` | Mới | Interface 2 sự kiện: `onAccountLocked(AccountLockedPushDTO)`, `onConnectionLost(String message)`. Gọi từ luồng nền; UI tự bọc `Platform.runLater`. |
| `AdminClientException.java` | Mới | `RuntimeException` có `boolean networkError()`: `true` cho lỗi kết nối/timeout/phản hồi hỏng, `false` cho lỗi nghiệp vụ Server trả về. Thông điệp luôn là tiếng Việt hiển thị được. |
| `AdminServiceClient.java` | Mới | Facade định kiểu (§5). Không import `javafx.*`. |
| `AdminResults.java` | Mới | `final class` chứa các `record` kết quả ghép (§5.3). Chỉ dùng phía client, không đặt trong `shared.dto`. |
| `AdminLoginDialog.java` | Mới | Màn đăng nhập (§6). |
| `AdminLauncher.java` | Mới | `public static void main(String[] args) { Application.launch(AdminApplication.class, args); }`. Không kế thừa `Application` (tránh lỗi "JavaFX runtime components are missing"); `pom.xml` đã trỏ Main-Class tới lớp này. |
| `AdminApplication.java` | Sửa | Điều phối Stage, đổi root, xử lý mất kết nối, đóng cửa sổ (§7). |
| `AdminMainView.java` | Sửa | Header danh tính thật, Đăng xuất thật (§7.4). |
| `AdminNavigation.java` | Sửa | Chân sidebar `"Java Chat System\nBản xem trước giao diện"` → `"Java Chat System\nPhân hệ quản trị"`. Không sửa gì khác. |
| `admin.css` | Sửa | Thêm lớp cho màn đăng nhập (§6.3). Không đổi token sẵn có. |

### 3.2 Vùng chung (cần Minh review, §8)

| Tệp | Thay đổi |
| :--- | :--- |
| `src/server/service/AuthService.java` | Chỉ ghi `OPEN_APP` khi `clientType = "USER"` (quyết định 22). |
| `test/server/service/AuthServiceTest.java` | Thêm 1 test cho quyết định 22. |
| `docs/protocol.md` | §2.1 sửa mô tả `AUTH_LOGIN`. |
| `docs/adr/ADR-005-*.md` | Thêm một dòng ghi chú ở mục B. |

### 3.3 Test (`test/admin/`, package `admin`)

| Tệp | Loại | Cần DB | Cần JavaFX |
| :--- | :--- | :---: | :---: |
| `FakeAdminServer.java` | Tiện ích test: `ServerSocket(0)` nhận một hoặc nhiều kết nối, chạy kịch bản `Function<SocketRequest, List<String>>` (mỗi request trả về 0..n dòng JSON), ghi lại request đã nhận và số lần `accept`. | Không | Không |
| `AdminSocketClientTest.java` | Đơn vị (§9.1) | Không | Không |
| `AdminServiceClientTest.java` | Đơn vị (§9.2) | Không | Không |

## 4. `AdminSocketClient`

### 4.1 API

```java
public final class AdminSocketClient implements AutoCloseable {
    public AdminSocketClient(ClientConfig config);                       // timeout yêu cầu 30 s
    AdminSocketClient(ClientConfig config, Duration requestTimeout);     // package-private, cho test
    public String sessionId();                                           // UUID, sinh 1 lần cho cả vòng đời đối tượng
    public boolean isConnected();
    public void setListener(AdminConnectionListener listener);
    public CompletableFuture<SocketResponse> send(SocketAction action, Object payload);
    public void disconnect();                                            // chủ động đóng socket, KHÔNG gọi listener
    @Override public void close();                                       // disconnect + dừng executor; sau đó mọi send thất bại
}
```

### 4.2 Hành vi

| Điểm | Quy định |
| :--- | :--- |
| **Kết nối lười** | Chỉ `send(AUTH_LOGIN, …)` được mở socket mới khi chưa kết nối (`connectTimeoutMs` từ `ClientConfig`). Action khác khi chưa kết nối → thất bại ngay `AdminClientException("Mất kết nối tới máy chủ.", true)`, không mở socket (tránh phiên rỗng ngoài ý muốn sau khi mất kết nối). |
| **Lỗi kết nối** | `AdminClientException("Không thể kết nối tới máy chủ (<host>:<port>).", true)`. Không gọi listener (đang ở màn đăng nhập). |
| **`session_id`** | `UUID.randomUUID().toString()` một lần trong constructor, dùng cho mọi request và mọi lần kết nối lại bằng tay của cùng đối tượng. `AdminApplication` giữ một đối tượng cho cả lần chạy. |
| **Gửi** | Tuần tự hóa `new SocketRequest(action, sessionId, payload == null ? null : gson.toJsonTree(payload))` bằng `new Gson()`. Thêm vào hàng đợi chờ và ghi dòng (`\n`, UTF-8, `flush`) **trong cùng một khóa** để thứ tự hàng đợi khớp thứ tự gửi. Việc gửi chạy trên executor virtual thread; không bao giờ chặn luồng gọi. |
| **Luồng đọc** | Một virtual thread cho mỗi socket. Mỗi dòng không rỗng → `SocketResponse`. Dòng không phân tích được (`JsonSyntaxException`, `action` không thuộc enum) → coi là hỏng giao thức: đóng socket như mục *Mất kết nối*. |
| **Ghép phản hồi** | Phản hồi không phải `PUSH_*` lấy phần tử đầu hàng đợi (FIFO). Nếu `resp.action()` khác `null` và khác action đang chờ → hỏng giao thức (lệch FIFO): request đó thất bại `"Phản hồi từ máy chủ không hợp lệ."`, rồi đóng socket như mục *Mất kết nối*. `action = null` (Dispatcher trả cho gói hỏng) vẫn giao cho request đầu hàng. Phản hồi tới khi hàng đợi rỗng → log `WARNING`, bỏ qua. |
| **`PUSH_*`** | Nhận diện bằng `action.name().startsWith("PUSH_")`, không đụng hàng đợi. Chỉ xử lý `PUSH_ACCOUNT_LOCKED`: parse `AccountLockedPushDTO` (thiếu thì dùng `("LOCKED", "Tài khoản của bạn đã bị khóa.")`), đánh dấu socket hiện tại là "đã báo khóa", gọi `listener.onAccountLocked(dto)` đúng một lần. Push khác (Admin cũng có thể nhận `PUSH_FRIEND_STATUS`… nếu tài khoản Admin có bạn bè) → log `FINE`, bỏ qua. |
| **Timeout** | 30 s/request (một giá trị cho mọi action; Admin không có `LLM_SUGGEST`, còn truy vấn FOF/thống kê có thể chậm hơn RPC của User). Hết giờ → request thất bại `AdminClientException("Hết thời gian chờ phản hồi từ máy chủ.", true)` và **đóng socket** như mục *Mất kết nối* (không thể căn lại FIFO khi phản hồi đến muộn). |
| **Mất kết nối** | Khi luồng đọc kết thúc (EOF, `IOException`, hỏng giao thức, timeout) mà không do `disconnect()`/`close()`: đóng socket, mọi request đang chờ thất bại `AdminClientException("Mất kết nối tới máy chủ.", true)`, rồi gọi `listener.onConnectionLost("Mất kết nối tới máy chủ. Máy chủ có thể đã tắt hoặc tài khoản vừa đăng nhập ở nơi khác.")` **một lần cho mỗi socket** — trừ khi socket đó đã báo khóa (khi ấy chỉ có `onAccountLocked`). Dùng số thế hệ socket để luồng đọc cũ không ảnh hưởng socket mới. |
| **`disconnect()`** | Đóng socket hiện tại, request đang chờ thất bại `"Mất kết nối tới máy chủ."`, không gọi listener. Gọi nhiều lần an toàn. |
| **Không lưu mật khẩu** | Lớp này không biết `LoginRequestDTO`; không có trường username/password nào. |
| **Logging** | `java.util.logging`, không bao giờ log payload (có mật khẩu khi `AUTH_LOGIN`/`ADMIN_USER_CREATE`/`ADMIN_USER_RESET_PASSWORD`); chỉ log action và loại lỗi. |

## 5. `AdminServiceClient`

### 5.1 Quy tắc chung

- Constructor `AdminServiceClient(AdminSocketClient socket)`.
- Mỗi hàm gọi `socket.send(action, payload)` rồi:
  - `status = ERROR` → `AdminClientException(error, false)`; `error` rỗng → `"Thao tác thất bại."`.
  - `SUCCESS` nhưng thiếu khóa bắt buộc trong payload (hoặc payload không phải object) → `AdminClientException("Phản hồi từ máy chủ không hợp lệ.", false)`. Khác `UserServiceClient` (trả `null`/rỗng) có chủ đích: phát hiện lệch hợp đồng sớm ở H6.
  - Danh sách trả về là `List.copyOf(...)` (bất biến).
- Tham số đơn giản dùng kiểu Java (`long`, `Integer`, `LocalDate`); tham số nhiều trường dùng thẳng DTO dùng chung. `LocalDate` `null` → trường `null` (không lọc); khác `null` → `toString()` (`yyyy-MM-dd`). Client **không** tự validate nghiệp vụ; Server là nguồn sự thật.

### 5.2 Bảng hàm

| Hàm | Action | Payload gửi | Trả về (khóa đọc) |
| :--- | :--- | :--- | :--- |
| `login(String username, String password)` | `AUTH_LOGIN` | `LoginRequestDTO(username, password, "ADMIN")` | `UserDTO` (`user`) |
| `logout()` | `AUTH_LOGOUT` | `null` | `Void` — xem 5.4 |
| `listUsers(AdminUserFilterDTO filter)` | `ADMIN_USER_LIST` | `filter` (`null` được) | `List<UserDTO>` (`users`) |
| `createUser(AdminUserCreateDTO dto)` | `ADMIN_USER_CREATE` | `dto` | `UserDTO` (`user`) |
| `updateUser(AdminUserUpdateDTO dto)` | `ADMIN_USER_UPDATE` | `dto` | `UserDTO` (`user`) |
| `changeUserStatus(long userId, String status)` | `ADMIN_USER_CHANGE_STATUS` | `AdminUserStatusDTO` | `StatusChangeResult` (`user`, `sessionRevoked`) |
| `resetPassword(long userId, String newPassword)` | `ADMIN_USER_RESET_PASSWORD` | `AdminPasswordResetDTO` | `Void` (kiểm khóa `userId`) |
| `userLoginHistory(long userId, Integer limit)` | `ADMIN_USER_LOGIN_HISTORY` | `AdminUserRefDTO(userId, limit)` | `List<LoginHistoryDTO>` (`history`) |
| `userFriends(long userId)` | `ADMIN_USER_FRIENDS` | `AdminUserRefDTO(userId, null)` | `List<UserDTO>` (`friends`) |
| `globalLoginHistory(AdminLoginHistoryFilterDTO filter)` | `ADMIN_GLOBAL_LOGIN_HISTORY` | `filter` (`null` được) | `List<LoginHistoryDTO>` (`history`) |
| `listGroups()` | `ADMIN_GROUP_LIST` | `null` | `List<GroupDTO>` (`groups`) |
| `groupDetail(long groupId)` | `ADMIN_GROUP_DETAIL` | `AdminGroupRefDTO` | `GroupDetailResult` (`group`, `members`) |
| `listSpamReports(LocalDate from, LocalDate to)` | `ADMIN_SPAM_LIST` | `AdminDateRangeDTO` | `List<SpamReportDTO>` (`reports`) |
| `lockReportedUser(long reportId)` | `ADMIN_SPAM_LOCK_USER` | `AdminSpamLockDTO` | `SpamLockResult` (`reportId`, `user`, `sessionRevoked`) |
| `newUsers(LocalDate from, LocalDate to)` | `ADMIN_NEW_USERS_STATS` | `AdminDateRangeDTO` | `List<UserDTO>` (`users`) |
| `friendStats()` | `ADMIN_FRIEND_STATS` | `null` | `List<FriendStatsDTO>` (`stats`) |
| `activeUsers(LocalDate from, LocalDate to)` | `ADMIN_ACTIVE_USERS_STATS` | `AdminDateRangeDTO` | `List<ActiveUserStatsDTO>` (`stats`) |
| `registrationChart(Integer year)` | `ADMIN_CHART_REGISTRATIONS` | `AdminYearDTO(year)` | `ChartResult` (`year`, `months`, `years`) |
| `activityChart(Integer year)` | `ADMIN_CHART_ACTIVITY` | `AdminYearDTO(year)` | `ChartResult` |

Tổng: 17 hàm `ADMIN_*` + `login` + `logout`.

### 5.3 `AdminResults`

```java
public final class AdminResults {
    public record StatusChangeResult(UserDTO user, boolean sessionRevoked) { }
    public record SpamLockResult(long reportId, UserDTO user, boolean sessionRevoked) { }
    public record GroupDetailResult(GroupDTO group, List<GroupMemberDTO> members) { }
    public record ChartResult(int year, List<MonthCountDTO> months, List<Integer> years) { }
}
```

`ChartResult` không kiểm đủ 12 tháng (Server đã bảo đảm ở H4); chỉ yêu cầu đủ 3 khóa.

### 5.4 `login` và `logout`

- **`login`:** sau `SUCCESS`, nếu `user.role()` khác `"ADMIN"` (Server đã chặn, đây là chốt phòng thủ) → gửi `AUTH_LOGOUT` rồi thất bại `AdminClientException("Tài khoản này không có quyền quản trị.", false)`. `ERROR` từ Server (sai mật khẩu, bị khóa, không có quyền) giữ socket mở để nhập lại; lỗi mạng thì socket đã đóng theo §4.
- **`logout`:** nếu chưa kết nối → hoàn tất ngay. Ngược lại gửi `AUTH_LOGOUT` và **luôn** `socket.disconnect()` khi xong, kể cả khi lỗi/timeout; future luôn hoàn tất bình thường (đăng xuất là best-effort, Server tự dọn phiên khi socket đóng).

## 6. `AdminLoginDialog`

### 6.1 Cấu trúc

- `public final class AdminLoginDialog extends StackPane`; lớp CSS `admin-root`, `login-root`; id `admin-login`.
- Constructor `AdminLoginDialog(AdminServiceClient service, String serverLabel, Consumer<UserDTO> onSuccess)`; hàm `void reset(String username, String message)` để `AdminApplication` dùng lại cùng một đối tượng khi quay về.
- Thẻ căn giữa (`login-card`, rộng tối đa 400), từ trên xuống:

| Thành phần | Nội dung | id |
| :--- | :--- | :--- |
| Nhãn thương hiệu | `JAVA CHAT SYSTEM` (`breadcrumb`) | — |
| Tiêu đề | `Đăng nhập quản trị` (`login-title`) | — |
| Mô tả | `Chỉ tài khoản có quyền quản trị mới truy cập được phân hệ này.` (`page-description`) | — |
| Nhãn + ô | `Tên đăng nhập` / `TextField` | `login-username` |
| Nhãn + ô | `Mật khẩu` / `PasswordField` | `login-password` |
| Thông báo | Lỗi hoặc thông báo khi quay về; ẩn khi rỗng (`validation-message`, `managed` theo `visible`) | `login-message` |
| Nút | `Đăng nhập` (`primary-button`, `defaultButton`, giãn hết bề ngang) | `login-button` |
| Chân thẻ | `Máy chủ: <host>:<port>` (`muted`) | `login-server` |

### 6.2 Hành vi

1. Enter ở bất kỳ ô nào hoặc bấm nút → gửi. Username được `strip()`; mật khẩu giữ nguyên.
2. Kiểm tra phía client, theo thứ tự: username rỗng → `Vui lòng nhập tên đăng nhập.`, focus ô username; mật khẩu rỗng → `Vui lòng nhập mật khẩu.`, focus ô mật khẩu. Không kiểm tra gì thêm.
3. Đang gửi: khóa hai ô và nút, nút đổi thành `Đang đăng nhập…`, xóa thông báo cũ.
4. Kết quả về (`Platform.runLater`):
   - Thành công: xóa ô mật khẩu, mở khóa, gọi `onSuccess(user)`.
   - Thất bại: hiện `getMessage()` của `AdminClientException` (lỗi khác → `Không thể đăng nhập lúc này.`), xóa ô mật khẩu, mở khóa, focus ô mật khẩu.
5. `reset(username, message)`: điền username (giữ nguyên nếu `null`), xóa mật khẩu, hiện `message` (ẩn nếu `null`), focus ô mật khẩu khi có username, ngược lại focus ô username.
6. Không có "Quên mật khẩu", "Đăng ký", nút chuyển giao diện tối.

### 6.3 CSS bổ sung (`admin.css`)

`.login-root` (nền `-admin-bg`, căn giữa), `.login-card` (nền `-admin-surface`, viền `-admin-border`, bo 12, padding 32, khoảng cách dọc 14), `.login-title` (25px, đậm, giống `.page-title`). Dùng lại `.primary-button`, `.validation-message`, `.muted`, `.breadcrumb`. Chỉ dùng token sẵn có; không hardcode màu.

## 7. Luồng ứng dụng

### 7.1 `AdminApplication.start`

1. `ClientConfig.load()`; lỗi cấu hình (`IllegalArgumentException`/`UncheckedIOException`) → `Alert` lỗi `Cấu hình máy chủ không hợp lệ: <thông điệp>` rồi `Platform.exit()`.
2. Tạo **một** `AdminSocketClient` và **một** `AdminServiceClient` cho cả lần chạy; `setListener` (7.3).
3. Tạo một `AdminLoginDialog` (`serverLabel = host + ":" + port`), `Scene(login, 1000, 700)`, nạp `/admin/admin.css`, tiêu đề `Java Chat System — Admin`, min 1000×700, `show()`.

### 7.2 Đổi root

- **Vào:** `onSuccess(user)` → `currentAdmin = user`; `scene.setRoot(new AdminMainView(user, this::logout))`. Mỗi lần đăng nhập tạo `AdminMainView` mới (không giữ trang cũ của phiên trước).
- **Về (`showLogin(String message)`):** chạy trên FX thread; đóng mọi cửa sổ con có `owner` là Stage chính (hộp thoại sửa user, chi tiết nhóm… đang mở); `socket.disconnect()`; `scene.setRoot(login)`; `login.reset(lastUsername, message)`; `currentAdmin = null`. Gọi khi đang ở màn đăng nhập thì chỉ `reset`.

### 7.3 Sự kiện từ listener (luồng nền → `Platform.runLater`)

| Sự kiện | Thông báo trên màn đăng nhập |
| :--- | :--- |
| `onAccountLocked(dto)` | `dto.message()`; rỗng → `Tài khoản của bạn đã bị khóa.` |
| `onConnectionLost(msg)` | `msg` (mặc định ở §4.2) |
| Đăng xuất chủ động | `Bạn đã đăng xuất.` |

Thông báo hiện trong thẻ đăng nhập, không mở `Alert` (tránh chồng hộp thoại khi nhiều sự kiện đến liền nhau).

### 7.4 `AdminMainView`

- Constructor mới `public AdminMainView(UserDTO admin, Runnable onLogout)`.
- Giữ `public AdminMainView(Runnable onExit)` cho các script `check-*.ps1`: ủy quyền với hằng `PREVIEW_ADMIN = new UserDTO(1L, "hai.admin", "Lưu Chí Hải", …, "ACTIVE", "ADMIN", true, null, null)` (khớp seed). Giữ constructor package-private nhận `AdminDemoData`, thêm tham số `UserDTO`.
- Header: avatar = chữ cái đầu của từ cuối trong `fullName` viết hoa (`Lưu Chí Hải` → `H`), `fullName` rỗng thì dùng ký tự đầu của username; dòng tên = `fullName` (rỗng → username); dòng phụ = `Quản trị viên · @<username>`.
- Nút Đăng xuất: `AdminDialogs.confirm(this, "Đăng xuất", "Phiên quản trị trên máy này sẽ kết thúc. Bạn có thể đăng nhập lại bất cứ lúc nào.")`, đồng ý thì `onLogout.run()`. Xóa phương thức `confirmExit` cũ.
- `AdminApplication.logout()`: khóa nút để tránh bấm lặp không cần thiết (đã có hộp thoại xác nhận), gọi `service.logout()`, khi xong `Platform.runLater(() -> showLogin("Bạn đã đăng xuất."))`.

### 7.5 Đóng cửa sổ

`AdminApplication.stop()`: nếu đang kết nối thì `service.logout()` chờ tối đa 2 s (bỏ qua lỗi), rồi `socket.close()`. Không hỏi xác nhận khi bấm X.

## 8. Thay đổi vùng chung và tài liệu (cần Minh review)

1. **`AuthService.login`** (quyết định 22), chỉ sửa đoạn này:
   ```java
   dao.insertLoginHistory(conn, user.id());
   if ("USER".equals(clientType)) {
       // Admin.jar không tính là lượt mở ứng dụng chat (A9/A11)
       dao.insertOpenAppActivity(conn, user.id(), sessionUuid);
   }
   ```
2. **`AuthServiceTest`:** thêm `adminLoginRecordsHistoryButNotOpenApp`: tạo `m2t_` user, `UPDATE users SET role = 'ADMIN'`, đăng nhập với `clientType = "ADMIN"` → `login_history` +1, `activity_logs` không có dòng nào với `session_id` đó; đăng nhập cùng tài khoản với `clientType = "USER"` và `session_id` khác → có đúng 1 dòng `OPEN_APP`. Dọn dẹp dùng `@AfterEach` sẵn có (tiền tố `m2t_`).
3. **`docs/protocol.md` §2.1**, dòng `AUTH_LOGIN`: `… ghi login_history; ghi OPEN_APP theo session_id chỉ khi clientType = "USER"`.
4. **ADR-005 mục B:** thêm câu `Đăng nhập từ Admin.jar (clientType = "ADMIN") chỉ ghi login_history, không ghi OPEN_APP (07/12/2026).`
5. **`docs/plan.md`:** tick Task H5 khi xong (bước 5 của `workflow.md`).

Không sửa `pom.xml`, `src/shared/`, `Dispatcher`, `SessionManager`, `ServerApplication`.

## 9. Kế hoạch test

### 9.1 `AdminSocketClientTest` (Server giả, timeout ngắn ~300 ms qua constructor package-private)

| # | Kịch bản | Kỳ vọng |
| :---: | :--- | :--- |
| 1 | Gửi 2 request liên tiếp, `disconnect()`, gửi `AUTH_LOGIN` lần nữa | Mọi request cùng `session_id`, là UUID hợp lệ; lần cuối mở kết nối mới (`accept` = 2) |
| 2 | Hai request gửi đồng thời; Server trả `PUSH_FRIEND_STATUS` xen giữa rồi 2 phản hồi đúng thứ tự | Mỗi future nhận đúng phản hồi của mình; push không làm lệch FIFO, không gọi listener |
| 3 | Server gửi `PUSH_ACCOUNT_LOCKED` rồi đóng socket, một request đang chờ | `onAccountLocked` 1 lần với đúng `message`; `onConnectionLost` 0 lần; request chờ thất bại `networkError = true` |
| 4 | Server đóng socket khi có request đang chờ | Request thất bại "Mất kết nối tới máy chủ."; `onConnectionLost` đúng 1 lần |
| 5 | Server không trả lời | Thất bại "Hết thời gian chờ phản hồi từ máy chủ."; socket đóng; `onConnectionLost` 1 lần |
| 6 | Cổng không có ai nghe | `AUTH_LOGIN` thất bại "Không thể kết nối tới máy chủ (127.0.0.1:<port>)."; listener không được gọi |
| 7 | `ADMIN_USER_LIST` khi chưa kết nối | Thất bại ngay "Mất kết nối tới máy chủ."; Server giả `accept` = 0 |
| 8 | `disconnect()` khi có request đang chờ | Request thất bại; `onConnectionLost` 0 lần |
| 9 | Server trả dòng không phải JSON | Request chờ thất bại; `onConnectionLost` 1 lần |
| 10 | Server trả phản hồi `action` khác action đang chờ | Request đó thất bại "Phản hồi từ máy chủ không hợp lệ."; socket đóng |
| 11 | `close()` rồi `send` | Thất bại ngay, không mở socket |

### 9.2 `AdminServiceClientTest` (Server giả)

- **Bảng tham số cho 19 hàm:** với mỗi hàm, Server giả kiểm `action` và các trường payload JSON (ví dụ `login` có `clientType = "ADMIN"`; `userFriends` không có hoặc `null` `limit`; `listSpamReports(null, 2026-12-31)` gửi `toDate = "2026-12-31"` và không có/`null` `fromDate`; `listGroups`/`friendStats` gửi payload `null`), trả payload mẫu theo `protocol.md` §2.7–§2.9, rồi kiểm kết quả đã parse (số phần tử, một trường đại diện, các record ở §5.3).
- `ERROR` với `error = "Tài khoản đã ở trạng thái này."` → `AdminClientException` đúng thông điệp, `networkError = false`; `error = null` → "Thao tác thất bại.".
- `SUCCESS` thiếu khóa (`{}` cho `listUsers`, thiếu `years` cho `registrationChart`) → "Phản hồi từ máy chủ không hợp lệ.".
- `login` nhận `user.role = "USER"` → thất bại "Tài khoản này không có quyền quản trị." và Server giả nhận thêm `AUTH_LOGOUT`.
- `logout` khi Server trả `ERROR` → future hoàn tất bình thường, `isConnected() == false`.
- Danh sách trả về không sửa được (`UnsupportedOperationException`).

### 9.3 Kiểm thử thủ công với Server thật

Chuẩn bị: `java_chat_test` mới nạp `database.sql` + `seed_demo.sql`; `server.properties` trỏ DB này; chạy Server; `mvn -q package -DskipTests`; `java -jar target/Admin.jar`.

| # | Thao tác | Kỳ vọng |
| :---: | :--- | :--- |
| 1 | Mở `Admin.jar` khi Server **tắt**, đăng nhập `hai.admin` | Không lỗi "JavaFX runtime components are missing"; thông báo "Không thể kết nối tới máy chủ (127.0.0.1:8888)." |
| 2 | Bật Server; để trống ô / sai mật khẩu | Thông báo kiểm tra phía client / "Tên đăng nhập hoặc mật khẩu không đúng." |
| 3 | Đăng nhập một user `USER` của seed (`User@123`) | "Tài khoản này không có quyền quản trị." |
| 4 | `ngoc.vo` (`LOCKED`) / `dung.do` (`DELETED`) | Thông điệp khóa / "Tài khoản không còn hoạt động." |
| 5 | `hai.admin` / `Admin@123` | Vào `AdminMainView`; header `Lưu Chí Hải`, `Quản trị viên · @hai.admin`, không còn chữ "mẫu"/"xem trước" ở header và sidebar |
| 6 | Sau bước 5, chạy SQL đếm `login_history` và `activity_logs` của `hai.admin` | `login_history` +1; `activity_logs` không tăng |
| 7 | Đăng xuất → Xác nhận | Về màn đăng nhập, username giữ sẵn, thông báo "Bạn đã đăng xuất."; log Server ghi user offline |
| 8 | Đăng nhập lại, mở hộp thoại Sửa user, rồi tắt Server | Hộp thoại đóng, về màn đăng nhập với thông báo mất kết nối |
| 9 | Bật lại Server, đăng nhập Admin, rồi đăng nhập `hai.admin` trên `User.jar` | `Admin.jar` về màn đăng nhập với thông báo mất kết nối (phiên cũ bị đóng) |
| 10 | Đăng nhập, bấm X | Cửa sổ đóng ngay; log Server có logout/offline, không có stack trace |

`PUSH_ACCOUNT_LOCKED` tới Admin đang mở chưa kiểm thủ công được trong H5 (UI chưa có nút khóa thật); đã có test 9.1 #3 và test H3, kiểm lại ở H6.

### 9.4 Lệnh chạy

```powershell
mvn -q test -Dtest=AdminSocketClientTest
mvn -q test -Dtest=AdminServiceClientTest
mvn -q test -Dtest=AuthServiceTest        # cần java_chat_test
mvn -q test
powershell -File src/admin/check-demo-data.ps1   # bảo đảm constructor cũ của AdminMainView vẫn chạy
```

## 10. Tiêu chí hoàn thành

- [x] `AdminSocketClient`, `AdminServiceClient`, `AdminResults`, `AdminClientException`, `AdminConnectionListener` không import `javafx.*` hay `user.*`; không lưu mật khẩu; không tự kết nối lại.
- [x] 17 hàm `ADMIN_*` + `login`/`logout` khớp `protocol.md` §2.7–§2.9 về action, payload và khóa phản hồi.
- [x] `java -jar target/Admin.jar` mở màn đăng nhập; chỉ tài khoản `ADMIN` `ACTIVE` vào được `AdminMainView`.
- [x] Đăng xuất, mất kết nối, đăng nhập nơi khác, `PUSH_ACCOUNT_LOCKED` đều đưa về màn đăng nhập với thông báo tiếng Việt và username giữ sẵn.
- [x] Header hiện danh tính thật; không còn "Tài khoản mẫu"/"bản xem trước" ở header, hộp thoại đăng xuất, chân sidebar.
- [x] Đăng nhập từ `Admin.jar` ghi `login_history`, không ghi `OPEN_APP` (§8, Minh đã review).
- [x] Test §9.1, §9.2 xanh; `AuthServiceTest` xanh trên `java_chat_test`; `mvn -q test` không đỏ; `check-demo-data.ps1` chạy được; checklist §9.3 đạt.

## 11. Rủi ro và giới hạn đã biết

- **Không tự kết nối lại:** rớt mạng thì Admin mất dữ liệu đang nhập trong hộp thoại; chấp nhận vì thao tác Admin ngắn và an toàn hơn giữ mật khẩu trong RAM.
- **Một tài khoản một phiên:** `SessionManager` khóa theo `userId`, nên `hai.admin` đăng nhập `User.jar` sẽ đẩy `Admin.jar` ra (và ngược lại). Client không phân biệt được với Server tắt, nên thông báo nêu cả hai khả năng.
- **Timeout đóng kết nối:** một truy vấn > 30 s sẽ đưa Admin về màn đăng nhập. Nếu FOF/thống kê chậm trên dữ liệu lớn thì tăng hằng số, không đổi thiết kế FIFO.
- **Phản hồi muộn sau khi đổi root (cho H6):** future của màn cũ sẽ thất bại "Mất kết nối…" sau khi đã về màn đăng nhập. H6 phải bỏ qua kết quả nếu View không còn gắn vào Scene, và không hiện `Alert` cho lỗi `networkError = true` (đã có thông báo ở màn đăng nhập).
- **`OPEN_APP` cũ:** các dòng `OPEN_APP` do Admin tạo trước khi sửa §8.1 (nếu có trong DB dev) vẫn được tính ở A9/A11; DB test nạp lại từ seed nên không ảnh hưởng.
- **Push không dùng tới:** tài khoản Admin có bạn bè vẫn nhận `PUSH_FRIEND_STATUS`… trên kết nối Admin; client bỏ qua.
