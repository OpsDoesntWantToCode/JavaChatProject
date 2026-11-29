# ADR-002: Giao tiếp Mạng TCP Socket thuần, NDJSON Gson & Virtual Threads

- **Trạng thái:** Accepted
- **Ngày chốt:** 22/10/2026 — Cập nhật chi tiết framing 29/11/2026
- **Người chốt:** Trần Nguyễn Tuấn Minh, Lưu Chí Hải

## 1. Bối cảnh (Context)

Hệ thống cần truyền tin nhắn 1-1 và nhóm theo thời gian thực (realtime) khi người dùng online, đồng thời thông báo trạng thái Online/Offline và đẩy sự kiện khóa tài khoản tức thì từ Server xuống Client.

## 2. Các phương án đã cân nhắc (Considered Options)

### A. Giao thức truyền tải
| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **Java TCP Socket thuần (`Socket` / `ServerSocket`)** | Đáp ứng đúng chuẩn môn Lập trình ứng dụng Java; không phụ thuộc framework web; kiểm soát hoàn toàn kết nối dài hạn hai chiều (push realtime). | Phải tự định nghĩa quy tắc tách gói tin (framing) và quản lý phiên online bằng tay. |
| **WebSocket (`ws://` / `wss://`)** | Có sẵn framing thông điệp. | Không nằm trong stack cho phép của nhóm; cần thêm thư viện WebSocket server/client. |
| **HTTP Polling / REST** | Dễ debug từng request. | Không đáp ứng realtime tức thì, tốn tài nguyên polling liên tục. |

### B. Định dạng dữ liệu & Mô hình đa luồng
| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **NDJSON UTF-8 (Gson 2.11.0, 5 trường) + Java 21 Virtual Threads** | Gói tin 1 dòng JSON kết thúc bằng `\n` dễ đọc/log; DTO là Java 21 `record` tách biệt Client–Server; Virtual Threads (`Executors.newVirtualThreadPerTaskExecutor()`) cho phép giữ nhiều kết nối đồng thời nhẹ nhàng với code blocking `readLine()` đơn giản. | Cần đảm bảo JSON payload không chứa ký tự xuống dòng thô (Gson mặc định escape `\n` thành `\\n`). |
| **Java Object Serialization (`ObjectInputStream`)** | Không cần thư viện JSON. | Dễ lỗi `serialVersionUID` khi 2 người sửa code song song, khó kiểm tra log gói tin và kém an toàn. |
| **Jackson** | Nhiều tính năng mở rộng. | Nặng hơn và trùng chức năng với Gson đã chốt trong `pom.xml`. |

## 3. Quyết định & Lý do lựa chọn (Decision & Rationale)

- Dùng **TCP Socket thuần** với **NDJSON UTF-8** đóng gói bằng **Google Gson 2.11.0** theo phong bì 5 trường (`action`, `session_id`, `status`, `error`, `payload`).
- Server xử lý mỗi client bằng **Java 21 Virtual Threads** và lưu phiên đang online trong `ConcurrentHashMap<Long, ClientHandler>`.

## 4. Hệ quả & Ràng buộc (Consequences)

- Mọi DTO trong `src/shared/` phải là Java 21 `record` (hoặc POJO thuần), serialize 2 chiều qua Gson.
- Luồng ghi `Socket` cho mỗi client phải đồng bộ (`synchronized` trên output writer của client đó) để tránh trộn dữ liệu khi luồng phản hồi và luồng push (`PUSH_*`) ghi cùng lúc.
- Khi ngắt kết nối (Graceful Disconnect), Server phải đóng socket, xóa session khỏi `ConcurrentHashMap` và broadcast trạng thái offline cho bạn bè.
