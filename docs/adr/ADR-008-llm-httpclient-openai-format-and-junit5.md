# ADR-008: Tích hợp LLM qua `HttpClient` (OpenAI Format) & Kiểm thử JUnit 5

- **Trạng thái:** Accepted
- **Ngày chốt:** 29/11/2026
- **Người chốt:** Trần Nguyễn Tuấn Minh, Lưu Chí Hải

## 1. Bối cảnh (Context)

Mục 11.h yêu cầu **"Gọi LLM để chỉnh hoặc gợi ý chat cho người dùng"**, đồng thời nhóm cần bộ kiểm thử tự động đáng tin cậy cho các logic cốt lõi (BCrypt, AES-GCM, DAO/Transaction, Socket Dispatcher) trong giai đoạn Mốc 80% mà vẫn giữ `pom.xml` tinh gọn.

## 2. Các phương án đã cân nhắc (Considered Options)

### A. Tích hợp LLM API
| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **`java.net.http.HttpClient` (JDK 21) + chuẩn OpenAI Chat Completions (`/v1/chat/completions`)** | Dùng API chuẩn có sẵn của JDK 21, không thêm dependency mới; khớp sẵn [server.properties.example](../../server.properties.example#L26-L28); dễ dùng key miễn phí (Groq / OpenRouter) khi dev và đổi nhà cung cấp chỉ bằng file cấu hình. | Cần tự dựng payload JSON bằng Gson và xử lý timeout/fallback khi không có Internet hoặc thiếu API key. |
| **Thêm SDK chính thức (OpenAI/LangChain4j)** | Có wrapper sẵn. | Kéo theo nhiều transitive dependency, trái quy tắc tối giản thư viện của đồ án. |
| **Bắt buộc chạy Ollama Local** | Không cần Internet. | Tốn RAM/VRAM lớn, máy chấm bài không có sẵn Ollama sẽ không chạy được tính năng này. |

### B. Thư viện Kiểm thử (Testing)
| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **JUnit 5 (`junit-jupiter`, `<scope>test</scope>`) đặt tại `test/`** | Chuẩn công nghiệp, chạy qua `mvn test`, không đóng gói vào JAR sản phẩm vì ở `<scope>test</scope>`; tách khỏi `src/` nhờ `<testSourceDirectory>test</testSourceDirectory>`. | Cần cập nhật `pom.xml` (được cả Hải và Minh đồng thuận). |
| **Tự viết class `main()` kiểm tra thủ công** | Không thêm dòng nào vào `pom.xml`. | Thiếu assertion tự động và báo cáo pass/fail chuẩn khi chạy CI/Maven. |

## 3. Quyết định & Lý do lựa chọn (Decision & Rationale)

- Chọn **`java.net.http.HttpClient` + Gson** gọi endpoint chuẩn **OpenAI Chat Completions** (khuyến nghị Groq hoặc OpenRouter free tier khi demo), đặt toàn bộ khóa API trên Server (`server.properties`), kèm thông báo fallback thân thiện nếu chưa cấu hình key hoặc lỗi mạng.
- Chọn bổ sung **JUnit 5 (`<scope>test</scope>`)** tại thư mục `test/` để kiểm chứng các tầng Backend và bảo mật.

## 4. Hệ quả & Ràng buộc (Consequences)

- Client (`User.jar`) **tuyệt đối không** gọi trực tiếp LLM API và không giữ `llm.api.key`; mọi yêu cầu gợi ý đi qua `UserSocketClient -> Server (LLM_SUGGEST) -> LlmService`.
- Thư mục `src/` giữ nguyên 100% mã nguồn sản phẩm (`admin`, `user`, `server`, `shared`), mã test chỉ nằm trong `test/`.
