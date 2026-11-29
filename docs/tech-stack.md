# TECH STACK — JAVA CHAT SYSTEM (TÀI LIỆU DÙNG CHUNG)

> **Phiên bản tài liệu:** 2.1 — Hải và Minh đồng ý chuyển Swing + FlatLaf sang JavaFX, 29/10/2026. Các thành phần ngoài UI giữ nguyên.
> **Phạm vi:** Đồ án cuối kỳ môn Lập trình ứng dụng Java, nhóm 2 người  
> **Trạng thái:** **Tech stack đã thống nhất.** Các lựa chọn kiến trúc/bảo mật còn mở được đánh dấu riêng bên dưới.  
> **Nguồn quyết định:** Thảo luận và xác nhận giữa thành viên A và B; yêu cầu chính thức `docs/final-project.pdf`; bản thiết kế/feedback `Feedback 2 ben`. Việc nhóm dùng các trợ lý AI khác nhau **không ảnh hưởng các quyết định kỹ thuật**.

## 1. Công nghệ chính thức

| Lớp | Công nghệ ĐÃ CHỐT | Mục đích và ghi chú |
|---|---|---|
| Ngôn ngữ | **Java 21 LTS** | Viết ứng dụng desktop, Server và nghiệp vụ. |
| Build/dependencies | **Apache Maven** | Quản lý dependency, biên dịch, kiểm thử và đóng gói JAR. |
| Desktop GUI | **JavaFX 21** | Dựng giao diện Admin và User; `pom.xml` hiện cấu hình OpenJFX **21.0.5**, chưa có kết quả chạy UI. |
| Giao diện / theme | **JavaFX CSS** | Dự kiến bố cục viết bằng Java, CSS cho sáng/tối. POM đã có `javafx-fxml`, nhưng chưa có FXML hoặc mã giao diện; sử dụng FXML là tùy chọn. |
| Database | **PostgreSQL local** | DB quan hệ chính, tái tạo bằng SQL script trên máy khác. |
| Kết nối DB | **JDBC với pgJDBC** | Server truy vấn PostgreSQL; tránh phát credential DB đặc quyền trong client. |
| Client–Server / realtime | **Java Socket (TCP)** | Kết nối Client ↔ Server, truyền tin và trạng thái online. |
| Dữ liệu qua Socket | **Gson (JSON)** | Serialize/deserialize các message/DTO theo giao thức chung. |
| Biểu đồ | **JavaFX Charts (`BarChart`)** | Hai biểu đồ Admin: người đăng ký mới và người hoạt động theo tháng; dùng control JavaFX thay cho JFreeChart/Swing. |
| Email | **Jakarta Mail** | Chức năng gửi email khi khởi tạo lại mật khẩu. Có thể dùng runtime implementation như Angus Mail. |
| Mật khẩu | **BCrypt** | Chỉ lưu `password_hash`, không lưu mật khẩu thô. |
| Mã hóa nhóm | **Java Cryptography API (`javax.crypto`) / AES-GCM** | Cơ chế mã hóa dự kiến; **E2EE hay mã hóa phía Server chưa được thầy xác nhận**. |
| Gọi LLM | **`java.net.http.HttpClient` (JDK 21)** | Gọi REST API để chỉnh/gợi ý tin nhắn; chưa chọn nhà cung cấp/model/API cụ thể. |
| Version control | **Git + GitHub** | Một repository chung, làm việc theo branch và có commit của cả hai thành viên. |

### Công cụ hỗ trợ (không phải quyết định bắt buộc)

- **VS Code hoặc IDE phù hợp**: mỗi thành viên tự chọn môi trường lập trình. A sử dụng Codex CLI trong VS Code; B có thể sử dụng một trợ lý AI khác. **Công cụ AI không phải một thành phần của tech stack sản phẩm.**
- **DBeaver hoặc pgAdmin**: quản lý PostgreSQL, kiểm tra schema và xuất ERD.
- **JUnit**: có thể bổ sung khi viết unit tests ở phiên bản 80%; chưa được hai bên chốt làm thư viện bắt buộc.

### Những lựa chọn KHÔNG nằm trong stack chính

- **Không dùng WebSocket**: BẮT BUỘC dùng **Java TCP Socket thuần** (`java.net.Socket`, `java.net.ServerSocket`). Không dùng WebSocket (`ws://`, `wss://`), Socket.io hoặc giao thức Web làm nền tảng chat. `HttpClient` chỉ phục vụ tích hợp LLM theo thiết kế.
- **Không làm ứng dụng Web/HTML**: Giao diện BẮT BUỘC là **Window Java Desktop** (JavaFX 21 + CSS) đóng gói thành các file `.jar`.
- **Không dùng Supabase**: PostgreSQL chạy local là phương án của nhóm. Việc nộp SQL script vốn cũng có thể thực hiện trên Supabase, nhưng nhóm chủ động loại dịch vụ Cloud để giảm phụ thuộc.
- **Không tiếp tục Swing + FlatLaf** sau quyết định A–B ngày 29/10/2026; **không chọn Jackson** (giữ Gson).
- **Không chọn Spring Boot** hay ORM làm stack chính. Nếu muốn thêm framework về sau, hai thành viên phải thống nhất trước; không để bất kỳ trợ lý AI nào tự áp dụng.

## 2. Kiến trúc triển khai dự kiến

```text
    Admin.jar (JavaFX + CSS)          User.jar (JavaFX + CSS)
                 \                          /
                  \--- TCP Socket + JSON ---/
                              |
                         Java Server
                    [xác thực + phân quyền]
                    [chat + business logic]
                    [quản lý online sessions]
                       /       |        \
                      /        |         \
           pgJDBC / JDBC   Jakarta Mail   HttpClient
                 |              |             |
        PostgreSQL local    Email SMTP      LLM API
```

- **Server là nơi giữ các bí mật**: mật khẩu kết nối database có đặc quyền, khóa API LLM, thông tin email và khóa mã hóa bảo vệ ở phía Server/cấu hình môi trường, **không hardcode trong `User.jar` hay `Admin.jar`**.
- **Hai ứng dụng dùng cùng một hệ thống**. Khi dev, mỗi người có thể tái tạo PostgreSQL local từ cùng script; khi chạy kiểm thử tích hợp, các client phải kết nối **cùng một Server và cùng một nguồn dữ liệu**, không phải hai DB độc lập.
- **TCP không tự cung cấp mã hóa truyền tải**: nếu cần bảo mật đường truyền, phải bổ sung cơ chế phù hợp; không nhầm với AES-GCM mã hóa nội dung nhóm.
- **Trạng thái online/offline** do Java Server quản lý theo session/kết nối, không dùng cột `users.is_online` cố định. Có thể lưu `last_seen_at`.

## 3. Cấu trúc mã nguồn và người phụ trách

**Đã có `pom.xml` ở gốc:** Java 21, JavaFX 21.0.5, `sourceDirectory=src`; tài nguyên CSS/FXML/ảnh/properties cũng lấy từ `src`. Cách đóng gói nhiều JAR vẫn cần cấu hình/kiểm thử thực tế. Cây dưới là hướng triển khai trong nguồn `src`, không phải mã Java đã tồn tại.

```text
JavaChatProject/
├── pom.xml                         # Maven JavaFX 21 + Shade + JUnit 5 (thay đổi cần A–B review)
├── server.properties.example       # Mẫu cấu hình Server (DB, SMTP, LLM, KEK)
├── client.properties.example       # Mẫu cấu hình Client (server.host, server.port)
├── src/
│   ├── admin/                      # A (Hải) sở hữu: Admin UI + AdminSocketClient
│   ├── user/                       # B (Minh) sở hữu: User UI + UserSocketClient
│   ├── server/                     # Chung (A–B review): TCP Server, Dispatcher, Service, DAO
│   └── shared/                     # Chung (A–B review): SocketAction, Envelope, DTOs (cấm javafx.*)
├── test/                           # Bộ kiểm thử JUnit 5 (<scope>test</scope>)
├── release/                        # Đầu ra đóng gói: Server.jar, Admin.jar, User.jar, .properties, .bat
├── script/
│   ├── database.sql                # A phụ trách (DDL sạch)
│   └── tests/                      # SQL tests & verify scripts
├── git/                            # Ảnh minh chứng commit từng người
└── docs/
    ├── adr/                        # Architecture Decision Records (ADR-001..ADR-008)
    ├── protocol.md                 # Đặc tả hợp đồng TCP Socket JSON & DTOs
    ├── test-checklist.md           # Ma trận kiểm thử nghiệm thu Mốc 80%
    └── ...                         # plan.md, tech-stack.md, database/, admin-spec/, user-spec/
```

**Quy ước branch đã thống nhất:**

- `main`: branch tích hợp chung.
- `feat/admin-db`: thành viên A, phụ trách Admin UI, ERD, PostgreSQL và `script/database.sql`.
- `feat/user-ui`: thành viên B, phụ trách User UI, Maven/repository và báo cáo.

POM hiện chọn `user.UserLoginApp` làm entrypoint, nhưng class này chưa tồn tại. Đề xuất Admin đặt `src/admin/AdminApplication.java` với package `admin`, CSS tại `src/admin/admin.css` (resource classpath `/admin/admin.css`). Đây là cấu trúc Admin dự kiến, chưa triển khai; cách chạy entrypoint Admin cần phối hợp với B, không ghi đè launcher User. `groupId=com.chatapp` không tự quy định package Java. Không tạo thêm cây `src/main/java` song song với nguồn đang cấu hình.

### Sản phẩm cuối kỳ (phiên bản 80%)

- `release/` chứa **ít nhất** `Admin.jar`, `User.jar` và **file cấu hình kết nối** theo yêu cầu đề bài.
- Với Server độc lập, cần cung cấp cách chạy Server (ví dụ đóng gói thêm `Server.jar`), nhưng đề chỉ nêu tối thiểu hai JAR Admin/User; phương án build/deployment cuối cùng phải được xác nhận và kiểm thử.
- File cấu hình cho phép thay đổi thông số môi trường phù hợp mà không cần sửa source/build lại JAR.
- Phải nộp SQL script, mã nguồn, minh chứng commit, báo cáo và các mục demo/hướng dẫn theo PDF đề bài.

## 4. Công nghệ theo mốc thực hiện

| Phiên bản 1 — 20% | Phiên bản 2 — 80% |
|---|---|
| JavaFX + CSS: toàn bộ giao diện Admin/User, chưa bắt buộc gắn sự kiện | Gắn sự kiện, triển khai nghiệp vụ thực tế |
| PostgreSQL: ERD + `script/database.sql` chạy từ DB rỗng | JDBC/pgJDBC, transaction, dữ liệu thật |
| Maven + cấu trúc package, repo và commit minh chứng | Java Socket TCP + JSON/Gson, chat realtime/offline |
| Dữ liệu giao diện mẫu phục vụ chụp hình | Email, LLM, mã hóa, thống kê, kiểm thử, phát hành JAR |
| Báo cáo thiết kế DB + ảnh các màn hình | Báo cáo thiết kế đầy đủ, hướng dẫn, demo video, tự đánh giá |

## 5. Quy tắc kỹ thuật và bảo mật đã thống nhất

1. **Database:** PostgreSQL thuần; dùng `BIGINT GENERATED ALWAYS AS IDENTITY` cho ID tự tăng khi phù hợp, `TIMESTAMPTZ` cho thời gian, `BOOLEAN` cho cờ; SQL script có khóa ngoại và ràng buộc.
2. **User:** mật khẩu băm; `status` thuộc `ACTIVE` / `LOCKED` / `DELETED`; xóa người dùng theo cơ chế soft delete nhằm bảo toàn lịch sử.
3. **Friendships:** lưu một cặp theo thứ tự `user_id_1 < user_id_2`, khóa chính `(user_id_1, user_id_2)`.
4. **Xóa tin nhắn cá nhân:** `message_hidden` ẩn riêng từng tin; `conversation_clears` đánh dấu mốc xóa toàn bộ lịch sử theo từng người, không xóa bên đối thoại.
5. **OPEN_APP:** một bản ghi mỗi phiên sử dụng thực sự, **không** ghi lại vì Socket reconnect.
6. **Thống kê Admin:** đếm số người mà user **chủ động gửi** tin (`DISTINCT receiver_id`), số nhóm mà user **chủ động gửi** tin (`DISTINCT group_id`); biểu đồ hoạt động theo tháng đếm `DISTINCT user_id` mở app.
7. **ON DELETE:** RESTRICT/CASCADE theo từng FK, không cascade đại trà; thao tác đa bảng cần transaction.
8. **Mã hóa nhóm:** AES-GCM cần IV/nonce và metadata giải mã; không lưu khóa AES plaintext; wrapped key chỉ an toàn nếu khóa bảo vệ được giữ tách biệt.
9. **Cần kiểm tra quyền ở Server:** chỉ người thuộc hội thoại được ẩn tin; người ngoài nhóm không được gửi tin; chỉ Admin nhóm được xóa thành viên; quy tắc báo cáo spam gắn với lịch sử chat.

## 6. Các quyết định Đã chốt cho Mốc 80% (Chi tiết tại `docs/adr/`)

Xem đầy đủ bối cảnh, các phương án đã cân nhắc và lý do lựa chọn tại [Architecture Decision Records](adr/README.md):

- **Test & Đóng gói JAR ([ADR-001](adr/ADR-001-desktop-ui-javafx-fat-jar.md), [ADR-008](adr/ADR-008-llm-httpclient-openai-format-and-junit5.md)):** Chốt bổ sung **JUnit 5 (`<scope>test</scope>`)** tại `test/` và **`maven-shade-plugin`** xuất 3 Fat JAR (`Server.jar`, `Admin.jar`, `User.jar`) qua lớp Launcher.
- **Đóng gói `release/` & Cấu hình ([ADR-004](adr/ADR-004-three-jar-packaging-and-config-split.md)):** Phát hành 3 JAR + `server.properties` (chỉ Server đọc) + `client.properties` (Client đọc `server.host`, `server.port`) + script `.bat`.
- **Đăng nhập Admin ([ADR-005](adr/ADR-005-auth-rbac-and-session-idempotency.md)):** Bổ sung `AdminLoginDialog` xác thực `role = 'ADMIN'` qua Server trước khi mở không gian quản trị.
- **Mã hóa nhóm ([ADR-007](adr/ADR-007-group-encryption-server-side-aes-gcm.md)):** Chốt triển khai **Server-side AES-GCM** (DEK riêng từng nhóm bọc bởi KEK `AESWrap`, IV 12-byte bất biến) khớp 13 bảng hiện hành; ghi chú minh bạch trong báo cáo là mã hóa phía Server (không gọi là E2EE), tiếp tục xác nhận với giảng viên.
- **LLM API ([ADR-008](adr/ADR-008-llm-httpclient-openai-format-and-junit5.md)):** Chốt gọi endpoint chuẩn **OpenAI Chat Completions** (`/v1/chat/completions`) qua `java.net.http.HttpClient` (dùng key miễn phí Groq/OpenRouter qua `server.properties`, có fallback khi thiếu key/lỗi mạng).
- **Tích hợp Database/Server ([ADR-003](adr/ADR-003-postgresql-local-pgjdbc.md)):** Schema 13 bảng/65 cột đã kiểm thử SQL tại [schema.md](database/schema.md) và [database.sql](../script/database.sql); kiểm thử tích hợp Java/JDBC được thực hiện trong GĐ2–GĐ4 Mốc 80%.

## 7. Quy tắc sử dụng tài liệu đối với CẢ HAI thành viên và mọi AI assistant

- Đây là **tài liệu quyết định kỹ thuật dùng chung**, không phải prompt dành riêng cho Codex, ChatGPT, Gemini hay công cụ nào khác.
- Thành viên A và B đều dùng cùng một baseline ở Mục 1. Chỉ thay đổi stack sau khi **cả hai thành viên đồng ý** và cập nhật tài liệu này; các gợi ý của AI không tự có hiệu lực.
- **Giữ JavaFX theo quyết định A–B ngày 29/10/2026; không tự đổi GUI toolkit, Gson bằng Jackson, PostgreSQL bằng Supabase, hay tự thêm Spring Boot/ORM**.
- Các mục trong **Mục 6 là quyết định còn mở**. AI chỉ được đưa ra đề xuất và nêu tác động, không trình bày chúng thành yêu cầu đã chốt.
- Đối chiếu `AGENTS.md` và `docs/final-project.pdf` khi thiết kế database/chức năng. Dùng bộ Database chính thức đã kiểm thử SQL; không suy rộng thành đã hoàn thành nghiệp vụ Server.
- Mọi thay đổi ảnh hưởng `server/`, `shared/`, giao thức JSON/Socket hoặc `pom.xml` cần được hai thành viên review, dù AI nào đề xuất thay đổi.

## 8. Phân biệt công nghệ sản phẩm với công cụ hỗ trợ lập trình

**Công nghệ sản phẩm (bắt buộc theo quyết định nhóm)**: Java/Maven/JavaFX/PostgreSQL/Socket/Gson/... ở Mục 1. **Công cụ cá nhân (không bắt buộc đồng nhất)**: IDE, AI coding assistant, cách viết prompt, extension. A có thể dùng Codex CLI; B dùng AI khác mà vẫn tuân thủ cùng source of truth. Không đưa quy định "chỉ người A được sửa code" vào tài liệu tech stack; việc chia trách nhiệm nằm trong `AGENTS.md` và phân quyền Git của nhóm.
