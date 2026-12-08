# JavaChatProject — Hệ thống Chat Desktop Client-Server

Dự án **Java Chat System** phục vụ đồ án cuối kỳ môn *Lập trình ứng dụng Java* (Java 21 LTS, JavaFX 21 + CSS, PostgreSQL 16+, TCP Socket thuần + Gson).

- **Trạng thái hiện tại:** Hoàn thành Mốc 20% (Giao diện JavaFX 21 cho Admin/User + CSDL PostgreSQL 13 bảng) và **đã setup cấu trúc chuẩn bị cho Mốc 80%**.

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
│   ├── server/                   # Máy chủ Backend TCP Socket (Sở hữu chung — đang chuẩn bị Mốc 80%)
│   └── shared/                   # Giao thức JSON & DTO records dùng chung (Sở hữu chung — cấm javafx.*)
├── test/                         # Kiểm thử tự động JUnit 5 (Chuẩn bị Mốc 80%)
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
