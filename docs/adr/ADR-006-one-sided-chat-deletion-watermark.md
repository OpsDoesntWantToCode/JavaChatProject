# ADR-006: Xóa Lịch sử Chat 1-1 một phía bằng Watermark & `message_hidden`

- **Trạng thái:** Accepted
- **Ngày chốt:** 23/10/2026
- **Người chốt:** Lưu Chí Hải, Trần Nguyễn Tuấn Minh

## 1. Bối cảnh (Context)

Đề bài yêu cầu người dùng có thể **"Xoá toàn bộ lịch sử chat"** (11.d) và **"Xóa 1 hoặc vài dòng trong lịch sử chat"** (11.e) trong cuộc trò chuyện 1-1 mà không làm mất lịch sử hiển thị của đối phương, đồng thời giữ dữ liệu nhất quán khi đăng nhập lại hoặc kiểm tra chéo.

## 2. Các phương án đã cân nhắc (Considered Options)

| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **Watermark `conversation_clears` + Ẩn lẻ `message_hidden`** | Chỉ lưu 1 bản ghi tin nhắn duy nhất trong `direct_messages`; xóa toàn bộ chỉ tốn 1 dòng `UPSERT` lưu `last_cleared_message_id` (tốc độ O(1)); xóa lẻ chỉ thêm dòng vào `message_hidden`; hoàn toàn không ảnh hưởng phía đối thoại. | Truy vấn tải lịch sử cần `LEFT JOIN conversation_clears` và `NOT EXISTS message_hidden` (đã tối ưu bằng index `idx_dm_pair_id`). |
| **Xóa cứng (`DELETE FROM direct_messages`)** | Truy vấn đơn giản. | **Sai nghiệp vụ:** Làm mất luôn lịch sử tin nhắn của đối phương và làm sai lệch số liệu thống kê tin nhắn của Admin. |
| **Nhân bản 2 dòng tin nhắn (1 dòng cho người gửi, 1 dòng cho người nhận)** | Dễ xóa riêng từng phía. | Tốn gấp đôi dung lượng lưu trữ, phức tạp khi đồng bộ trạng thái `is_read` và thống kê `DISTINCT receiver_id`. |

## 3. Quyết định & Lý do lựa chọn (Decision & Rationale)

- Chọn cơ chế **Watermark + Bảng ẩn 1 phía** đã thiết kế sẵn trong [schema.md](../database/schema.md#L367-L393):
  - Xóa toàn bộ lịch sử: ghi mốc `MAX(id)` vào `conversation_clears(user_id, partner_id, last_cleared_message_id)`.
  - Xóa 1 hoặc vài dòng: ghi `(message_id, user_id)` vào `message_hidden`.
  - Đồng bộ gửi/xóa bằng `pg_advisory_xact_lock` theo cặp `(minId, maxId)` để tránh race condition đúng thời điểm chuyển giao mốc `MAX(id)`.

## 4. Hệ quả & Ràng buộc (Consequences)

- Chỉ thành viên thuộc cuộc hội thoại (`sender_id` hoặc `receiver_id`) mới có quyền ẩn tin hoặc xóa lịch sử phía mình — Server phải kiểm tra quyền này trước khi ghi DB.
- Không cho phép xóa vĩnh viễn bản ghi `direct_messages` từ phía User.
