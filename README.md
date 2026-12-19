# JavaChatProject — Hệ thống Chat Desktop Client-Server

Dự án **Java Chat System** phục vụ đồ án cuối kỳ môn *Lập trình ứng dụng Java* (Java 21 LTS, JavaFX 21 + CSS, PostgreSQL 16+, TCP Socket thuần + Gson).

- **Trạng thái hiện tại:** Đã hoàn thành mốc 80%: đủ chức năng 2 phân hệ (quản trị và người dùng), 3 file JAR chạy được, 170 kiểm thử JUnit và video demo.
- **Báo cáo sử dụng AI:** nhóm có sử dụng AI, chi tiết ở [mục 5](#5-báo-cáo-sử-dụng-ai).

---

## 1. Thành viên Nhóm & Phân công

| STT | Họ và Tên | MSSV | Vai trò & Phân công chính | Nhánh làm việc |
| :---: | :--- | :---: | :--- | :--- |
| 1 | **Lưu Chí Hải** | **24127030** | **Thành viên A (50%):** CSDL PostgreSQL (`script/database.sql`), Admin UI (`src/admin/`), Admin Backend (`DAO`/`Service`) & Thống kê/FOF | `feat/admin-db` |
| 2 | **Trần Nguyễn Tuấn Minh** | **24127084** | **Thành viên B (50%):** User UI (`src/user/`), Lõi TCP Server (`ServerApplication`/`SessionManager`/`Dispatcher`), User Backend (Realtime, Mail, LLM, AES-GCM), Maven Packaging | `feat/user-ui` |

- **Nhánh tích hợp chính:** `main`
- **Sở hữu chung (Review chéo bắt buộc):** `src/server/`, `src/shared/`, `pom.xml`, `docs/plan.md`, `docs/protocol.md`, `docs/adr/`.

---

## 2. Tài liệu Dự án & Kiến trúc

- **Nguyên tắc vận hành AI & Ranh giới code:** [AGENTS.md](AGENTS.md)
- **Kế hoạch triển khai Mốc 20% & 80%:** [docs/plan.md](docs/plan.md)
- **Tech Stack đã chốt:** [docs/tech-stack.md](docs/tech-stack.md)
- **Quyết định Kiến trúc (ADR):** [docs/adr/README.md](docs/adr/README.md) (8 ADR: JavaFX Fat JAR, TCP NDJSON + Virtual Threads, PostgreSQL/pgJDBC, Tách 3 JAR & Config, Admin Auth + Advisory Lock, Watermark xóa 1 phía, AES-GCM DEK/KEK, LLM HttpClient + JUnit 5)
- **Hợp đồng Giao thức Socket & DTO:** [docs/protocol.md](docs/protocol.md)
- **Cơ sở dữ liệu & Sơ đồ ERD (13 bảng):** [docs/database/schema.md](docs/database/schema.md) và [script/database.sql](script/database.sql)
- **Ma trận Kiểm thử Nghiệm thu 80%:** [docs/test-checklist.md](docs/test-checklist.md)

---

## 3. Cấu trúc Thư mục

```text
JavaChatProject/
├── pom.xml                       # Cấu hình Maven (Java 21, JavaFX 21.0.5, Gson, pgJDBC, BCrypt, Jakarta Mail)
├── server.properties.example     # Mẫu cấu hình Server (TCP port, PostgreSQL, SMTP, LLM API, KEK)
├── client.properties.example     # Mẫu cấu hình Client (server.host, server.port)
├── src/
│   ├── admin/                    # Phân hệ Quản trị JavaFX 21 (Hải)
│   ├── user/                     # Phân hệ Người dùng JavaFX 21 (Minh)
│   ├── server/                   # Máy chủ Backend TCP Socket (Sở hữu chung)
│   └── shared/                   # Giao thức JSON & DTO records dùng chung (Sở hữu chung — cấm javafx.*)
├── test/                         # Kiểm thử tự động JUnit 5 & E2E
├── release/                      # Thư mục xuất Server.jar, Admin.jar, User.jar & cấu hình chạy
├── script/
│   ├── database.sql              # DDL PostgreSQL tạo 13 bảng sạch từ DB rỗng
│   └── tests/                    # Kiểm thử ràng buộc SQL
├── git/                          # Ảnh chụp minh chứng Git commit của hai thành viên
└── docs/                         # Tài liệu đặc tả, ADR, kế hoạch, protocol, ERD & kiểm thử
```

---

## 4. Hướng dẫn Cấu hình & Chạy Dự án

### 4.1 Chuẩn bị file cấu hình (Không commit lên Git)
1. Sao chép [server.properties.example](server.properties.example) thành `server.properties` và điền thông số PostgreSQL, SMTP, LLM API, KEK.
2. Sao chép [client.properties.example](client.properties.example) thành `client.properties` (mặc định `127.0.0.1:8888`).

### 4.2 Các lệnh Maven chính
```powershell
# Biên dịch toàn bộ dự án
mvn clean compile

# Chạy toàn bộ kiểm thử
mvn test

# Đóng gói 3 file JAR chạy được (target/Server.jar, target/Admin.jar, target/User.jar)
mvn -q package -DskipTests

# Chạy Server (mở terminal riêng; cần server.properties và PostgreSQL đang chạy)
java -jar target/Server.jar

# Chạy ứng dụng Admin (cần client.properties; đăng nhập bằng tài khoản ADMIN)
java -jar target/Admin.jar

# Chạy ứng dụng User
java -jar target/User.jar
```

> `pom.xml` không khai báo `exec-maven-plugin`, nên không dùng `mvn exec:java`. Luôn chạy Server trước, rồi mới mở Admin/User.

---

## 5. Báo cáo sử dụng AI

Mục này khai báo việc dùng AI trong quá trình làm đồ án, theo yêu cầu của thầy (thông báo "Sử dụng AI trong môn học", 13/10/2026) và tài liệu *Quy định về việc sử dụng AI* (Khoa CNTT, cập nhật 09/10/2025).

> **Phân biệt:** tính năng *Gợi ý AI* trong ứng dụng User (gọi LLM qua API theo định dạng OpenAI, ADR-008) là **chức năng của sản phẩm** theo đề bài (mục 11.8), không phải AI dùng để làm đồ án. Mục này chỉ nói về AI dùng để làm đồ án.

### 5.1 Công cụ đã dùng

| Thành viên | Công cụ, phiên bản, nền tảng | Thời gian dùng | Minh chứng |
| :--- | :--- | :--- | :--- |
| Lưu Chí Hải | Claude Code (Anthropic), model Claude Opus 5.5 và Claude Sonnet 5.5, chạy trên terminal và VS Code | 30/11/2026 – 18/12/2026 (laptop) | [`docs/ai-usage/claude-code-hai-laptop.txt`](docs/ai-usage/claude-code-hai-laptop.txt): prompt nguyên văn kèm ngày giờ của từng phiên; các commit có dòng `Co-Authored-By: Claude …` trong lịch sử git |
| Lưu Chí Hải | Claude Code (Anthropic), model Claude Opus 5.5, Claude Sonnet 5.5 và Claude Haiku 5.5, chạy trên terminal và VS Code | 29/11/2026 – 17/12/2026 (PC) | [`docs/ai-usage/claude-code-hai-pc.txt`](docs/ai-usage/claude-code-hai-pc.txt): 24 phiên, 136 prompt. Các phiên ngày 09/12 nói về `btlt_w09` là của bài tập tuần 9, không thuộc đồ án; vẫn giữ nguyên trong file để minh chứng đầy đủ |
| Trần Nguyễn Tuấn Minh | Antigravity IDE trên Windows — dùng **Gemini 4 Neon** để brainstorm, phân tích và lập kế hoạch; dùng **Gemini 4 Hydrogen** để triển khai theo kế hoạch (kèm một số phiên phụ dùng Gemini 3.8 Flash / Gemini 4 Carbon). Tích hợp thêm **Figma MCP** (dựng/đồng bộ prototype UI) và **Playwright MCP** (kiểm chứng trực quan bằng ảnh chụp) | 16/10/2026 – 18/12/2026 | [`docs/ai-usage/antigravity-minh.txt`](docs/ai-usage/antigravity-minh.txt): prompt nguyên văn kèm ngày giờ của 41 phiên (368 prompt); 4 ảnh chụp quy trình tại [`docs/ai-usage/minh-screenshots/`](docs/ai-usage/minh-screenshots/) |

Các file quy tắc cho AI nằm trong repo: [`AGENTS.md`](AGENTS.md) và [`CLAUDE.md`](CLAUDE.md). Chúng giới hạn phạm vi file được sửa, kiến trúc phân tầng, quy ước đặt tên và yêu cầu chạy test trước khi commit.

### 5.2 AI được dùng cho việc gì (phần của Lưu Chí Hải, trên laptop và PC)

Cách làm chung: AI soạn **đặc tả** trước, nhưng mọi điểm còn mở đều được hỏi lại kèm lựa chọn, và Hải là người chọn. Sau đó AI cài đặt đúng theo đặc tả và chạy test. Tiếp theo, một phiên khác dùng lệnh `/code-review` để soát lỗi trên diff. Cuối cùng, Hải chạy thử và duyệt trước khi commit hay mở PR.

| Hạng mục | AI làm gì | Thành viên tự làm và kiểm chứng thế nào |
| :--- | :--- | :--- |
| Phân hệ quản trị (đặc tả và cài đặt Service/DAO/Handler cho quản lý người dùng, lịch sử đăng nhập, thống kê) | Soạn đặc tả từ `docs/admin-spec/specs/00-context.md`, viết code và test JUnit theo đặc tả | Chọn phương án cho từng điểm mở trong đặc tả; đọc diff; chạy `mvn test` trên CSDL thật, báo lỗi để AI sửa (xem prompt ngày 01/12 trong file minh chứng); review chéo với Minh qua PR |
| Soát lỗi code | Chạy `/code-review` trên diff, đối chiếu với đặc tả | Quyết định lỗi nào cần sửa |
| Phân hệ quản trị, phần tiếp theo (thống kê bạn bè và hoạt động, client socket của Admin, nối các màn hình quản trị với Server) | Soạn đặc tả từng phần, cài đặt theo đặc tả, viết test | Chọn phương án cho các điểm mở; chạy thử app Admin với Server thật; review chéo qua PR |
| Chia tầng cho phân hệ User (`presentation/`, `dao/`) theo mẫu của Admin | Di chuyển và tách lớp theo quy tắc trong `AGENTS.md` | Minh (người phụ trách `src/user/`) đồng ý trước; chạy lại toàn bộ test và kiểm tra app User |
| Kiểm tra tiến độ và sửa lỗi giao diện | Đối chiếu đề bài `docs/final-project.pdf` với `docs/plan.md` và các nhánh; đọc log và ảnh lỗi để tìm nguyên nhân | Gửi ảnh lỗi và log; quyết định việc cần làm tiếp |
| Sửa lỗi bộ lọc *Tìm kiếm toàn cục* (PR #19) | Tìm nguyên nhân, đề xuất kế hoạch sửa, viết code | Phát hiện lỗi khi chạy thử; chọn tên nhãn "Tên hội thoại" và cách khớp theo tên; Minh đồng ý sửa; chạy lại 170 test và thử trên bản release |
| Git, build, đóng gói | Đưa ra lệnh đồng bộ nhánh; build và kiểm tra 3 file JAR; chạy thử bản release với CSDL demo | Tự điền `server.properties` (AI không đọc file này); merge PR trên GitHub |
| Ảnh giao diện cho báo cáo | Chạy script tự động có sẵn trong `test/` để chụp màn hình; sửa script để phóng to cửa sổ trước khi chụp | Chỉnh scale màn hình; duyệt ảnh |
| Báo cáo mốc 80% (`docs/report/`) | **Soạn bản nháp** các chương mới (công việc, điểm nổi bật, thiết kế hệ thống, hướng dẫn sử dụng), vẽ sơ đồ kiến trúc, chỉnh định dạng Word | Duyệt và sửa trực tiếp trong Word (xóa các ký hiệu công việc nội bộ), yêu cầu chỉnh sơ đồ kiến trúc khi thấy không phù hợp, cỡ chữ và trang bìa; chốt tỷ lệ đóng góp và nội dung cuối cùng. Không viết lại toàn bộ các chương do AI soạn nháp; phần tự viết là mục 5.4 của README. |
| Video demo | Soạn bảng dựng cảnh (`docs/video-storyboard.md`) và gợi ý công cụ dựng | Tự quay, tự dựng video và chọn nhạc |
| Điền bảng tự đánh giá | Điền thông tin nhóm, người thực hiện từng chức năng, tỷ lệ hoàn thành | Kiểm tra lại từng mục, điền thông tin liên lạc |

### 5.3 Phần của Trần Nguyễn Tuấn Minh

Cách làm chung: Minh tách rõ hai bước bằng hai dòng model trên Antigravity — dùng **Gemini 4 Neon** để trao đổi yêu cầu, phân tích phương án và viết kế hoạch/đặc tả chi tiết trước; sau khi Minh duyệt kế hoạch và chốt các điểm mở mới chuyển sang **Gemini 4 Hydrogen** để viết code và chạy test đúng theo kế hoạch đó. Toàn bộ quá trình tuân thủ ranh giới thư mục và quy tắc kiến trúc trong [`AGENTS.md`](AGENTS.md). Với phần giao diện, Minh kết hợp **Figma** (làm prototype & đồng bộ design token Light/Dark qua Figma MCP) cùng **Playwright** và bộ runner chụp ảnh màn hình để kiểm chứng trực quan trước khi tự kiểm thử tay và mở PR cho Hải review chéo.

| Hạng mục | AI làm gì | Thành viên tự làm và kiểm chứng thế nào |
| :--- | :--- | :--- |
| Khởi tạo repo, cấu hình Maven & kiến trúc (`pom.xml`, `docs/adr/`, `docs/protocol.md`, `docs/plan.md`) | Neon hỗ trợ brainstorm kiến trúc, soạn 8 ADR, đặc tả giao thức JSON và kế hoạch mốc 20%/80%; Hydrogen hỗ trợ cấu hình Maven Shade đóng gói 3 Fat JAR | Chốt tech stack và phân công 50–50 với Hải; kiểm tra ranh giới không phụ thuộc chéo; tự chạy `mvn clean compile` và `mvn package` xác nhận xuất đúng `Server.jar`, `Admin.jar`, `User.jar` |
| Prototype Figma & Giao diện User (`src/user/presentation/`, `src/user/theme.css`) | Kết hợp Figma MCP để chuẩn hóa Variables (Light/Dark), Components và Key Screens trên Figma; Hydrogen chuyển hóa sang 12 nhóm màn hình JavaFX 21 + CSS, `RichTextComposer` (`Ctrl+B/I/E`, emoji đa sắc, dán/nén ảnh) | Trực tiếp duyệt và chỉnh prototype trên Figma; cắt bỏ tính năng thừa ngoài đề bài (như gửi file); đối chiếu ảnh chụp giao diện và tự chạy app kiểm tra gõ tiếng Việt IME, lỗi lệch con trỏ emoji, phím `F11` phóng to/thu nhỏ; chốt 19 ảnh `docs/user-spec/evidence/` |
| Lõi TCP Server & giao thức dùng chung (`src/shared/`, `src/server/network/`, `dispatcher/`, `config/`, `script/seed_demo.sql`) | Neon chốt hợp đồng DTO và luồng 4 lớp; Hydrogen triển khai `SocketAction`, 49 DTO `record`, `ServerApplication`, `SessionManager` (Virtual Threads + `ConcurrentHashMap`), `Dispatcher`, `ServerConfig`, `DbConnectionFactory`, `PasswordUtil` và `seed_demo.sql` | Kiểm tra nghiêm ranh giới cấm `javafx.*` trong `server`/`shared`; nạp và kiểm thử `seed_demo.sql` trên PostgreSQL thật; chạy unit test lõi và mở PR #7 cho Hải review chéo |
| Backend nghiệp vụ User (`Auth`, `Friend`, `DirectChat`, `Group + AES-GCM`, `MailService`, `LlmService`) | Neon rà soát các edge case và transaction; Hydrogen cài đặt DAO/Service/Handler cho BCrypt, gửi mail SMTP, kết bạn/block theo transaction, chat 1-1 realtime/offline + watermark xóa 1 phía, tìm kiếm, mã hóa nhóm AES-GCM và gọi LLM chuẩn OpenAI | Tự cấu hình `server.properties` thật ngoài Git (DB, Gmail App Password, Gemini API key); rà soát ràng buộc bảo mật (chặn URL LLM mặc định `api.example.com`, không lộ stack trace); chạy kiểm thử tích hợp trên PostgreSQL thật |
| Nối User Client ↔ TCP Server (`src/user/network/`) & sửa lỗi đồng bộ | Hydrogen viết `UserSocketClient`/`UserServiceClient` (nhận push realtime, giữ `session_id` khi reconnect), thay thế `ChatMockRepository`; Neon + Hydrogen phân tích và sửa lỗi race condition khi đăng xuất/khóa tài khoản | Chạy đồng thời 3 tiến trình (`Server` + `Admin` + 2 `User`) để kiểm tra trực tiếp: Admin sửa hồ sơ/khóa tài khoản đẩy user văng ra màn hình đăng nhập, nhận email khôi phục mật khẩu tiếng Việt trên hộp thư Gmail thật, gọi `/ai` với Gemini thật |
| Kiểm thử E2E, kiểm chứng trực quan & đóng gói (`test/e2e/`, `script/tests/`, `release/`, `docs/verification-report.md`) | Neon lập kế hoạch kiểm thử nghiệm thu GĐ4; Hydrogen viết bộ test E2E clean-room, kịch bản chụp ảnh UI (kết hợp Playwright / JavaFX UI walkthrough runner), script `verify-release.ps1`, `pack-submission.ps1` và bảng truy vết | Trực tiếp chạy `mvn clean package`, `verify-release.ps1`, `RealProvidersE2ETest`; đối chiếu từng ảnh chụp màn hình và tự kiểm thử tay các mục `MANUAL_CHECK_REQUIRED` (Gmail thật, IME tiếng Việt, 3 kịch bản cross-UI); kiểm tra file ZIP nộp bài sạch bí mật |

### 5.4 Nâng cấp được gì khi dùng AI

Phần này mỗi thành viên tự viết bằng lời của mình.

- **Lưu Chí Hải:**

- Biết chia việc và viết đặc tả:
 Giai đoạn đầu, em giao việc cho AI bằng câu ngắn, kiểu "push the CLAUDE.md file". Nhưng sau đó, em đã có quy trình riêng: một file bối cảnh chung (00-context.md), mỗi task một spec, các điểm mở được liệt kê kèm lựa chọn để tự quyết, và giới hạn rõ phạm vi được sửa.


- Biết dùng AI có kiểm soát:
 Em đi từ việc nhờ AI làm sang việc tự kiểm lại kết quả: chạy review đối chiếu với spec, chọn lỗi nào cần sửa, và chỉ commit sau khi chính mình xác nhận. Em cũng biết bật chế độ chỉ đọc ("tôi bật plan mode để bạn không sửa được file") khi chỉ muốn AI góp ý. Nói chung là quyết định tech stack, dự án đi theo hướng nào chứ không phải kêu AI làm hết.


- Thành thạo Git làm việc nhóm:
 Ngày 1/12 em còn hơi dở phần git. Đến giữa tháng 12, em đã có thể tự xử lý xung đột khi merge, đồng bộ main, mở và merge pull request, và phối hợp thứ tự merge với Minh.


- Biết tự kiểm thử trên hệ thống thật:
 Em tự dựng PostgreSQL, chạy test, chạy 3 file JAR, đọc log, và mô tả lỗi giao diện đủ rõ để tái hiện được. Ví dụ là lỗi bấm đúp tiêu đề cột lại mở chi tiết người dùng, hay con trỏ ô chat bị placeholder che.


- Hiểu kiến trúc nhiều tầng:
 Em đi từ câu hỏi "project có bao nhiêu tầng GUI/BUS/DTO/DAO" đến việc tách code thật thành presentation/ và network/, rồi liên hệ với bài JDBC 3 lớp trên lớp.

- **Trần Nguyễn Tuấn Minh:** Việc tách vai rõ giữa hai model trên Antigravity — dùng **Gemini 4 Neon** để phản biện ý tưởng và khóa kế hoạch trước, rồi mới giao **Gemini 4 Hydrogen** triển khai — giúp tôi tránh được tình trạng AI viết code lan man hoặc sửa hỏng cấu trúc cũ. Kết hợp thêm **Figma** làm prototype chuẩn và **Playwright** cùng ảnh chụp màn hình để đối chiếu trực quan giúp phần giao diện JavaFX gọn gàng, nhất quán hơn và rút ngắn thời gian dựng boilerplate. Qua quá trình làm, tôi cũng thấy rõ AI không thể thay thế việc tự chạy thử thực tế: các lỗi như lệch con trỏ khi gõ tiếng Việt kèm emoji, race condition lúc đăng xuất hay kiểm tra Gmail SMTP và LLM thật đều phải tự kiểm chứng, đọc hiểu và chốt cách sửa.

### 5.5 Cam kết

Nhóm đã đọc hiểu phần code và tài liệu do AI hỗ trợ tạo ra, chạy kiểm thử (170 test JUnit và kịch bản E2E) và chịu trách nhiệm về toàn bộ nội dung đã nộp. Hai thành viên sẵn sàng giải thích bất kỳ phần nào khi vấn đáp.
