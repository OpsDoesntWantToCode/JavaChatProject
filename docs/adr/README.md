# Architecture Decision Records (ADR) — Java Chat System

Thư mục này lưu trữ các **Quyết định Kiến trúc (ADR)** đã được thống nhất giữa hai thành viên (**Lưu Chí Hải** và **Trần Nguyễn Tuấn Minh**) làm cơ sở kỹ thuật xuyên suốt cho Mốc 20% và Mốc 80%.

## Danh mục Quyết định

| Mã | Tiêu đề | Trạng thái | Phụ trách |
| :--- | :--- | :--- | :--- |
| [ADR-001](ADR-001-desktop-ui-javafx-fat-jar.md) | Giao diện Desktop JavaFX 21 + CSS & Đóng gói Fat JAR | Accepted | Minh |
| [ADR-002](ADR-002-tcp-socket-ndjson-virtual-threads.md) | Giao tiếp Mạng TCP Socket thuần, NDJSON Gson & Virtual Threads | Accepted | Minh |
| [ADR-003](ADR-003-postgresql-local-pgjdbc.md) | Cơ sở dữ liệu PostgreSQL Local & pgJDBC PreparedStatement | Accepted | Hải |
| [ADR-004](ADR-004-three-jar-packaging-and-config-split.md) | Tách 3 JAR (`Server`, `Admin`, `User`) & Tách Cấu hình Bí mật | Accepted | Hải |
| [ADR-005](ADR-005-auth-rbac-and-session-idempotency.md) | Xác thực BCrypt, Admin Login, `OPEN_APP` UUID & Advisory Lock | Accepted | Hải |
| [ADR-006](ADR-006-one-sided-chat-deletion-watermark.md) | Xóa Lịch sử Chat 1-1 một phía bằng Watermark & `message_hidden` | Accepted | Hải |
| [ADR-007](ADR-007-group-encryption-server-side-aes-gcm.md) | Mã hóa Nhóm Chat bằng Server-side AES-GCM (DEK/KEK) | Accepted *(Provisional)* | Minh |
| [ADR-008](ADR-008-llm-httpclient-openai-format-and-junit5.md) | Tích hợp LLM qua `HttpClient` (OpenAI Format) & Kiểm thử JUnit 5 | Accepted | Minh |

## Mẫu Chuẩn Mỗi ADR

1. **Trạng thái & Người chốt:** Trạng thái (`Accepted` / `Superseded`), ngày chốt, người tham gia.
2. **Bối cảnh (Context):** Yêu cầu nghiệp vụ hoặc bài toán kỹ thuật đặt ra.
3. **Các phương án đã cân nhắc (Considered Options):** So sánh ưu và nhược điểm của từng phương án.
4. **Quyết định & Lý do lựa chọn (Decision & Rationale):** Phương án được chọn và lý do phù hợp quy mô đồ án.
5. **Hệ quả & Ràng buộc (Consequences):** Tác động tới kiến trúc, CSDL, bảo mật và các quy tắc bắt buộc tuân thủ.
