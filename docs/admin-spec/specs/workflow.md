# QUY TRÌNH SESSION CHO H3–H6 (MODEL / EFFORT / MODE TỪNG BƯỚC)

> Dùng để mở session mới mà không phải hỏi lại. Mỗi task H3, H4, H5, H6 đi qua đúng 5 bước dưới đây, mỗi bước **một session riêng**. Ngữ cảnh chung nằm ở [00-context.md](00-context.md). Spec của từng task đặt cạnh file này.

## 1. Bảng cài đặt theo bước

| Bước | Việc | Model | Effort | Mode | Session |
| :---: | :--- | :--- | :---: | :--- | :--- |
| **1** | Viết và duyệt spec (`hN-*.md`), chốt các điểm mở | Opus 5.5 | high | Plan | Mới |
| **2** | Implement DAO/Service/handler/UI theo spec đã duyệt, viết test | Sonnet 5.5 | medium | Accept edits | Mới |
| **3** | Chạy test, sửa lỗi nhỏ, format | Sonnet 5.5 | low | Accept edits | Giữ session bước 2 |
| **4** | Review (`/code-review high`) rồi sửa phát hiện thật | Sonnet 5.5 | high | Manual | Mới |
| **5** | Commit/push, cập nhật tick `docs/plan.md` | Sonnet 5.5 | low | Manual | Giữ session bước 4 |

Ngoại lệ:
- Lỗi khó (race condition, deadlock, advisory lock không như mong đợi): chuyển Opus 5.5, high, Plan mode, cho một session riêng.
- Sửa vài dòng hoặc đổi tên: Haiku 5.5, low cũng đủ.
- Đụng `pom.xml`, `src/server/` có sẵn, `src/shared/` hoặc `script/`: luôn dùng mode **Manual**.

## 2. Câu mở đầu từng bước (dán vào session mới)

- **Bước 1:** `Viết spec <task> theo docs/admin-spec/specs/00-context.md. Hỏi tôi các điểm mở, mỗi câu kèm lựa chọn và đề xuất.`
- **Bước 2:** `Implement <task> đúng theo docs/admin-spec/specs/<file-spec>.md. Đọc 00-context.md trước. Không sửa file ngoài phạm vi spec.`
- **Bước 4:** `/code-review high` trên diff hiện tại, đối chiếu với `<file-spec>.md`.
- **Bước 5:** `Đề xuất file cần commit, message và nhánh; chờ tôi xác nhận rồi mới commit/push.`

## 3. Danh sách task

| Task | Spec | Đầu ra chính | Phụ thuộc |
| :--- | :--- | :--- | :--- |
| **H3** | `h3-admin-user-service.md` | `AdminUserDAO`, `AdminUserService`, `AdminUserHandlers`, `AdminHandlers.registerAll` (H4 đổi tên thành `AdminRequestHandler`), `AccountSessionRevoker`, test | `00-context.md` |
| **H4** | `h4-admin-stats-service.md` | `AdminStatsDAO`, `AdminStatsService`, `AdminStatsHandlers`, đổi tên `AdminHandlers` → `AdminRequestHandler` (cổng vào Admin), test | H3 xong |
| **H5** | `h5-admin-socket-client.md` | `AdminSocketClient`, `AdminLoginDialog`, `AdminLauncher` | `protocol.md`, H3/H4 đã có hợp đồng |
| **H6** | `h6-admin-screens-wiring.md` | Nối 9 màn Admin từ `AdminDemoData` sang socket | H3, H4, H5 chạy được |

Thứ tự đã chốt: H3 → H4 → H5 → H6.

## 4. Quy tắc cố định

- **Hỏi người dùng:** mỗi câu hỏi phải có 2–4 lựa chọn, một đề xuất ghi rõ lý do; trả lời bằng tiếng Việt.
- **Commit/push:** Claude đề xuất file, message (Conventional Commits) và nhánh, chờ xác nhận của người dùng rồi mới chạy. Nhánh làm việc của Hải: `feat/admin-db`. Chỉ `git add` đúng file của task; không thêm `JavaReport.docx`, `Team07/`, `server.properties`.
- **Vùng chung** (`src/server/` có sẵn, `src/shared/`, `pom.xml`, `docs/plan.md`): chỉ thêm file mới trong `src/server/admin/` và `test/server/admin/`; thay đổi vùng chung cần Minh review (xem mục 5 của `00-context.md`).
- **Test DB:** PostgreSQL local, DB `java_chat_test`; cấu hình qua `server.properties` (đã `.gitignore`), không hardcode mật khẩu.
- **Chạy một lớp test:** `mvn -q test -Dtest=<TênLớp>`.
- **Subagent:** chỉ dùng khi cần, ưu tiên `Explore` (rẻ, chỉ đọc) để tìm trong mã; tránh `general-purpose` cho việc nhỏ.
- **Kết thúc mỗi session:** ghi quyết định mới hoặc điểm còn dang dở vào spec của task đó; tick checkbox trong `docs/plan.md` khi xong cả task.

## 5. Trạng thái skill (`/skills`)

Mô tả của mọi skill đang bật được nạp vào mọi session (khoảng 4.300 token với cấu hình mặc định). Chỉnh một lần trước khi mở session H3 (phím Space để bật/tắt); thay đổi thường có hiệu lực rõ ràng ở session mới.

| Giai đoạn | Trạng thái |
| :--- | :--- |
| **Mặc định (H3–H6)** | **Tắt** các skill claude.ai sync: `artifact-emulator`, `built-in-browser`, `chrome-browser`, `computer-use`, `deep-research`, `docs`, `google-workspace`, `import-memory`, `morning`, `pptx`, `skill-creator`, `xlsx`. **Tắt** các skill user: `banner-design`, `brand`, `design`, `design-system`, `slides`, `ui-styling` (dành cho web/Tailwind, không dùng cho JavaFX). **Tắt** `docx`, `pdf`. |
| **H3, H4** (server, DAO, Service, test) | Không cần skill nào. |
| **H5, H6** (nối UI Admin) | Giữ tắt. Chỉ bật `ui-ux-pro-max` khi sửa bố cục/giao diện, và đối chiếu gợi ý với JavaFX 21 và ứng dụng desktop. |
| **Báo cáo cuối (C3)** | Bật `docx`, `pdf` khi viết `BaoCao.pdf` và báo cáo tự đánh giá; xong thì tắt lại. |

- `/code-review` (bước 4) không nằm trong menu `/skills`; không cần bật hay tắt.
