# ADR-007: Mã hóa Nhóm Chat bằng Server-side AES-GCM (DEK/KEK)

- **Trạng thái:** Accepted *(Provisional — cần ghi chú minh bạch cơ chế Server-side trong báo cáo và xác nhận với giảng viên)*
- **Ngày chốt:** 23/10/2026 — Chốt triển khai Mốc 80% ngày 29/11/2026
- **Người chốt:** Trần Nguyễn Tuấn Minh, Lưu Chí Hải

## 1. Bối cảnh (Context)

Mục 12.g của đề bài yêu cầu tính năng **"Mã hóa nhóm (tham khảo tính năng nhóm chat được mã hóa của facebook)"**. Hệ thống cần bảo vệ nội dung tin nhắn nhóm trong CSDL và đảm bảo chế độ mã hóa của nhóm không thể bị thay đổi tùy tiện sau khi tạo.

## 2. Các phương án đã cân nhắc (Considered Options)

| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **Server-side AES-GCM (DEK riêng từng nhóm bọc bởi KEK `AESWrap`)** | Khớp **100%** với 13 bảng đã chốt tại [database.sql](../../script/database.sql) (`chat_groups.wrapped_encryption_key`, `group_messages.iv` + 2 triggers bảo vệ); nội dung lưu DB luôn là ciphertext kèm IV 12-byte duy nhất; hỗ trợ đa thiết bị và thành viên mới đọc lịch sử mượt; phù hợp tiến độ 2 tuần cuối. | Server tham gia mã hóa/giải mã khi chuyển tiếp tin nhắn, nên về học thuật là **Server-side Encryption**, không phải End-to-End Encryption (E2EE) thuần túy. |
| **True E2EE phía Client (Trao đổi khóa bất đối xứng giữa các thành viên)** | Server không đọc được nội dung tin nhắn. | Phá vỡ schema 13 bảng hiện hành (phải thêm bảng public key, key envelope theo từng thành viên và xử lý key rotation khi thêm/xóa thành viên); độ phức tạp cao, rủi ro trễ hạn Mốc 80%. |
| **Dùng 1 khóa AES cố định chung cho toàn hệ thống** | Code đơn giản nhất. | Kém an toàn (lộ 1 khóa lộ toàn bộ nhóm), không tận dụng cột `wrapped_encryption_key` đã thiết kế. |

## 3. Quyết định & Lý do lựa chọn (Decision & Rationale)

- Triển khai **Server-side AES-GCM** bằng `javax.crypto` tiêu chuẩn của JDK 21:
  - Khi tạo nhóm có `is_encrypted = TRUE`, Server sinh **DEK (AES 256-bit)** ngẫu nhiên, bọc bằng **KEK (Master Key từ `server.properties`)** qua thuật toán `AESWrap` và lưu vào `chat_groups.wrapped_encryption_key`.
  - Khi gửi tin nhắn nhóm, Server sinh **IV 12-byte ngẫu nhiên** (`SecureRandom`, mã hóa Base64 16 ký tự), mã hóa bằng `AES/GCM/NoPadding` và lưu ciphertext cùng `iv` vào `group_messages`.

## 4. Hệ quả & Ràng buộc (Consequences)

- Cờ `is_encrypted` là **bất biến** sau khi tạo nhóm (được bảo vệ bởi trigger `trg_group_mode_immutable` trong PostgreSQL).
- Ràng buộc `UNIQUE (group_id, iv) WHERE iv IS NOT NULL` ngăn tuyệt đối việc tái sử dụng Nonce/IV trên cùng một nhóm.
- Nhóm mã hóa không đưa nội dung plaintext vào chỉ mục tìm kiếm DB; trong báo cáo cuối kỳ phải trình bày trung thực là **mã hóa nhóm phía Server bằng AES-GCM (DEK/KEK)**, không gọi quá là E2EE.
