# AGENTS.md — NGUYÊN TẮC VẬN HÀNH & CHỈ DẪN DỰ ÁN CHO AI ASSISTANTS

> Bản hướng dẫn chỉ đạo hệ thống cho toàn bộ Trợ lý AI (Codex, Antigravity, Claude, ChatGPT) khi làm việc trên dự án Java Chat System.
> Mọi AI BẮT BUỘC tuân thủ nghiêm ngặt các từ khóa chỉ thị: BẮT BUỘC, PHẢI, NGHIÊM CẤM, TUYỆT ĐỐI KHÔNG, LUÔN LUÔN.

---

## 1. Tổng quan & Tech Stack

- **Mục đích dự án:** Hệ thống chat Client-Server trên nền tảng Desktop (Java Chat System) phục vụ đồ án Java, hỗ trợ nhắn tin 1-1 realtime/offline, chat nhóm mã hóa Server-side AES-GCM, quản lý bạn bè, tích hợp LLM hỗ trợ soạn tin và phân hệ Quản trị (Admin) thống kê số liệu.
- **Môi trường & Công nghệ cốt lõi:**
  - **Ngôn ngữ:** Java 21 LTS (OpenJDK / Oracle JDK 21).
  - **Desktop GUI:** JavaFX 21 (OpenJFX 21.0.5) + CSS (Window Desktop trên Windows, không làm Web/HTML).
  - **Build & Quản lý gói:** Apache Maven (`pom.xml`), cấu trúc mã nguồn `src/`.
  - **Cơ sở dữ liệu:** PostgreSQL 16+ cục bộ (port 5432), kết nối qua `pgJDBC 42.7.4`.
  - **Giao tiếp Mạng & Realtime:** Java TCP Socket thuần (`java.net.Socket`, `ServerSocket`), đóng gói JSON bằng Google Gson 2.11.0 (không dùng WebSocket).
  - **Bảo mật & Dịch vụ ngoài:** Băm mật khẩu BCrypt (`jBCrypt 0.4`), gửi mail khôi phục mật khẩu qua Jakarta Mail 2.1.3 (Angus Mail), gọi LLM API qua `java.net.http.HttpClient` (JDK 21), mã hóa nhóm AES-GCM qua `javax.crypto`.

---

## 2. Bản đồ Thư mục (Repo Map)

- `src/admin/`: Phân hệ Giao diện Quản trị JavaFX 21 + CSS (Thành viên A - Hải quản lý). Chia tầng: `admin/presentation/` (View, Dialog, Application), `admin/network/` (socket client, không chứa giao diện); `AdminLauncher` ở gốc. Tầng dữ liệu (`dao`) và nghiệp vụ (`service`) nằm ở `src/server/`.
- `src/user/`: Phân hệ Giao diện Người dùng JavaFX 21 + CSS (Thành viên B - Minh quản lý). Chia tầng: `user/presentation/` (View, Dialog, codec, UserLoginApp), `user/network/` (socket client, không chứa giao diện); `UserLauncher` và `theme.css` ở gốc.
- `src/server/`: Máy chủ Backend TCP Socket (Network, Dispatcher, Service, DAO) (Sở hữu chung, bắt buộc review chéo).
- `src/shared/`: Giao thức Socket JSON, DTOs (Records), Enums dùng chung giữa Client và Server (Sở hữu chung, cấm nhập JavaFX).
- `script/`: `database.sql` (DDL PostgreSQL tạo CSDL từ database rỗng) và các tệp kiểm thử SQL tại `script/tests/`.
- `docs/`: Toàn bộ tài liệu đặc tả nghiệp vụ, tiến độ, CSDL, chuẩn UI và báo cáo.
- `git/`: Ảnh chụp minh chứng Git commit của hai thành viên phục vụ nộp bài.
- `server.properties.example`: Tệp cấu hình mẫu môi trường Server (cổng mạng, CSDL, SMTP, LLM, KEK).

---

## 3. Các Lệnh Thực thi (Commands)

- **Biên dịch toàn bộ dự án:**
  ```powershell
  mvn clean compile
  ```
- **Đóng gói file JAR:**
  ```powershell
  mvn clean package
  ```
- **Chạy ứng dụng User (Giao diện người dùng):**
  ```powershell
  mvn javafx:run
  ```
- **Chạy ứng dụng Admin (Giao diện quản trị):**
  ```powershell
  mvn compile exec:java -Dexec.mainClass="admin.AdminLauncher"
  ```
- **Chạy Máy chủ Backend (Server):**
  ```powershell
  mvn compile exec:java -Dexec.mainClass="server.ServerApplication"
  ```
- **Chạy toàn bộ kiểm thử:**
  ```powershell
  mvn test
  ```
- **Chạy một file kiểm thử hoặc test case đơn lẻ:**
  ```powershell
  mvn test -Dtest=AuthServiceTest
  mvn test -Dtest=AuthServiceTest#testLoginSuccess
  ```
- **Khởi tạo và kiểm thử CSDL PostgreSQL từ dòng lệnh:**
  ```powershell
  psql -X -w -v ON_ERROR_STOP=1 -U postgres -d <test_db> -f script/database.sql
  psql -X -w -v ON_ERROR_STOP=1 -U postgres -d <test_db> -f script/tests/email-uniqueness.sql
  ```

---

## 4. Kiến trúc & Quy ước Code (Architecture & Conventions)

- **Kiến trúc Phân tầng Máy chủ (Server Layering):**
  - Luồng dữ liệu một chiều bắt buộc: `Network/Socket (ClientHandler) -> Dispatcher (Router/Validation) -> Service (Business Logic) -> DAO (pgJDBC/SQL)`.
  - TUYỆT ĐỐI KHÔNG mở `Connection` hoặc gọi truy vấn SQL tại tầng Socket/Handler.
  - Tầng DAO chỉ chịu trách nhiệm truy xuất CSDL; không chứa logic điều phối mạng Socket.
- **An toàn Đa luồng & Quản lý Kết nối:**
  - Mỗi client kết nối được quản lý độc lập trên một luồng riêng biệt (khuyến khích Java 21 Virtual Threads: `Executors.newVirtualThreadPerTaskExecutor()`).
  - Quản lý danh sách phiên online bằng cấu trúc thread-safe (`ConcurrentHashMap<Long, ClientHandler>`).
  - BẮT BUỘC xử lý ngắt kết nối an toàn (Graceful Disconnect): giải phóng tài nguyên luồng, đóng socket, xóa session và broadcast trạng thái offline cho bạn bè liên quan.
- **Giao thức Socket JSON & DTOs:**
  - Dùng Gson đóng gói theo chuẩn 5 trường:
    - Gói tin yêu cầu (Request): `{"action": "...", "session_id": "...", "payload": { ... }}`
    - Gói tin phản hồi (Response): `{"action": "...", "status": "SUCCESS" | "ERROR", "error": "...", "payload": { ... }}`
  - DTOs trong `src/shared/` BẮT BUỘC là Java 21 `record` hoặc POJO thuần túy, serialize 2 chiều qua Gson; NGHIÊM CẤM phụ thuộc hoặc nhập thư viện UI `javafx.*`.
- **Thao tác CSDL & Transaction:**
  - Sử dụng `try-with-resources` cho mọi `Connection`, `PreparedStatement`, `ResultSet`.
  - Tham số hóa 100% bằng dấu `?` để ngăn ngừa SQL Injection (tuyệt đối không nối chuỗi SQL).
  - Quản lý giao dịch: `conn.setAutoCommit(false)`, `commit()` khi thành công, `rollback()` khi gặp lỗi.
  - Áp dụng `pg_advisory_xact_lock(-1::bigint)` khi thay đổi trạng thái tài khoản Admin theo chuẩn `docs/database/schema.md`.
- **Xử lý Ngoại lệ & Logging:**
  - Cô lập ngoại lệ tại từng phiên client; không để lỗi một client làm sập luồng Server chính.
  - Trả về mã lỗi hoặc thông điệp rõ ràng qua JSON `status="ERROR"`; TUYỆT ĐỐI KHÔNG gửi raw stack trace hoặc SQL internal ra client.
  - Sử dụng `java.util.logging.Logger` từ thư viện chuẩn Java hoặc console log có timestamp, class name và level (`INFO`, `WARNING`, `SEVERE`).
- **Quy ước Đặt tên (Naming Conventions):**
  - **Packages:** `lowercase` phân cách bằng dấu chấm (`server.service`, `server.dao`, `shared.dto`).
  - **Classes / Records:** `PascalCase` kèm hậu tố chức năng (`ClientHandler`, `ChatService`, `UserDAO`, `LoginRequestDTO`).
  - **Socket Actions:** `UPPER_SNAKE_CASE` (`AUTH_LOGIN`, `CHAT_SEND_DM`, `ACCOUNT_LOCKED`).
  - **CSDL (Bảng / Cột / Ràng buộc):** `snake_case` cho bảng/cột; tiền tố `pk_*`, `fk_*`, `uq_*`, `idx_*` cho ràng buộc và index.
- **Quy ước Git:**
  - **Branches:** `kebab-case` có tiền tố (`feat/admin-db`, `feat/user-ui`, `feat/server-backend`, `fix/socket-reconnect`).
  - **Commits:** Conventional Commits (`type(scope): message`, ví dụ: `feat(server): implement virtual thread socket listener`).

---

## 5. Ranh giới & Điều cấm (Boundaries / Guardrails)

- **TUYỆT ĐỐI KHÔNG tự ý thực thi `git commit` hoặc `git push`** trừ khi nhận được chỉ thị rõ ràng trong prompt của người dùng.
- **NGHIÊM CẤM đưa thư viện JavaFX (`javafx.*`) vào `src/server/` và `src/shared/`**: Server và Shared phải độc lập hoàn toàn với GUI Desktop.
- **NGHIÊM CẤM thêm framework hoặc dependency mới** ngoài stack đã thống nhất (TUYỆT ĐỐI KHÔNG thêm Spring Boot, Hibernate/JPA, Jackson, Lombok, Supabase, hoặc WebSocket).
- **NGHIÊM CẤM sửa chéo vùng trách nhiệm khi chưa thống nhất:**
  - Khi làm việc cho Hải: chỉ sửa `src/admin/`, `script/` và tài liệu Admin.
  - Khi làm việc cho Minh: chỉ sửa `src/user/`, `pom.xml` và tài liệu User.
  - Mã nguồn chung (`src/server/`, `src/shared/`, `pom.xml`, `docs/plan.md`) BẮT BUỘC review chéo trước khi thay đổi.
- **NGHIÊM CẤM hardcode hoặc commit thông tin nhạy cảm:**
  - Mật khẩu CSDL, khóa AES-GCM (KEK), tài khoản SMTP, khóa LLM API BẮT BUỘC nạp từ `server.properties` hoặc biến môi trường.
  - TUYỆT ĐỐI KHÔNG commit `server.properties`, `.env`, keystore hay database dump lên Git; luôn kiểm tra qua `server.properties.example`.
- **NGHIÊM CẤM nối chuỗi SQL hoặc gọi SQL ngoài tầng DAO:** Toàn bộ truy vấn CSDL phải dùng `PreparedStatement` và nằm gọn trong DAO.
- **TUYỆT ĐỐI KHÔNG sử dụng đường dẫn tuyệt đối của máy cá nhân:** Luôn dùng đường dẫn tương đối từ gốc repository (ví dụ: `script/database.sql`, `docs/plan.md`).
- **NGHIÊM CẤM tham chiếu các tệp trong `docs/archive/` hoặc `docs/database/archive/`** (bản nháp cũ đã lỗi thời).

---

## 6. Bảng Điều hướng Tài liệu (Progressive Disclosure)

Chỉ tra cứu và đọc tài liệu chuyên sâu khi làm việc đúng ngữ cảnh tương ứng:

| Ngữ cảnh / Loại công việc | Tài liệu cần kích hoạt | Nội dung trọng tâm |
| :--- | :--- | :--- |
| **Yêu cầu nghiệp vụ & Tiêu chuẩn nộp bài** | `docs/final-project.pdf` | Nguồn chân lý cao nhất về đề bài, phân công và thang điểm. |
| **Tiến độ, phân công & Checklist task** | `docs/plan.md` | Lịch trình mốc 20%/80%, phân vai A–B và trạng thái hoàn thành. |
| **Tech stack & Quyết định công nghệ** | `docs/tech-stack.md` | Danh mục thư viện đã chốt, phiên bản JDK, các quyết định còn mở. |
| **CSDL, Schema & Sơ đồ ERD** | `docs/database/schema.md` | 13 bảng, 65 cột, sơ đồ Mermaid ERD, cẩm nang transaction & advisory lock. |
| **Script tạo CSDL (DDL)** | `script/database.sql` | Mã SQL tạo CSDL sạch từ database rỗng (chạy độc lập). |
| **Giao diện Admin (JavaFX 21 + CSS)** | `docs/admin-spec/admin-design-system.md`<br>`src/admin/admin.css` | Hệ thống token, kích thước cửa sổ 1000x700, layout và CSS Admin. |
| **Giao diện User (JavaFX 21 + CSS)** | `docs/ui-spec/base-ui-spec.md`<br>`src/user/theme.css` | 8-point grid, token, bảng màu chat desktop, layout và CSS User. |
| **Cấu hình môi trường Server** | `server.properties.example` | Mẫu tham số môi trường chuẩn (cổng TCP, CSDL, SMTP, LLM, KEK). |
