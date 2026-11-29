# ADR-001: Giao diện Desktop JavaFX 21 + CSS & Đóng gói Fat JAR

- **Trạng thái:** Accepted
- **Ngày chốt:** 29/10/2026 (chốt JavaFX 21) — Cập nhật 29/11/2026 (chốt Fat JAR cho Mốc 80%)
- **Người chốt:** Trần Nguyễn Tuấn Minh, Lưu Chí Hải

## 1. Bối cảnh (Context)

Đề bài yêu cầu xây dựng ứng dụng chat Desktop chạy trên Windows cho 2 phân hệ (Admin và User), có biểu đồ thống kê (2 biểu đồ cột 12 tháng ở Admin), hỗ trợ đóng gói thành các tệp `.jar` trong `release/` sao cho có thể chạy trực tiếp bằng file cấu hình ngoài.

## 2. Các phương án đã cân nhắc (Considered Options)

### A. Bộ công cụ giao diện (GUI Toolkit)
| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **JavaFX 21 + CSS** | Giao diện hiện đại, hỗ trợ CSS styling tách biệt, tích hợp sẵn `BarChart` (`javafx.scene.chart`), `ListView` ảo hóa, không cần thêm thư viện biểu đồ ngoài. | Cần cấu hình module/launcher khi đóng gói JAR. |
| **Java Swing + FlatLaf** | Quen thuộc, chạy thẳng trên JDK không cần module JavaFX. | Khó tùy biến hiệu ứng hiện đại, phải thêm JFreeChart cho biểu đồ, code layout dài dòng. |
| **Ứng dụng Web / HTML** | Dễ làm responsive UI. | **Vi phạm yêu cầu đề bài** (bắt buộc ứng dụng Java Desktop đóng gói `.jar`). |

### B. Cách đóng gói JAR chạy JavaFX 21
| Phương án | Ưu điểm | Nhược điểm |
| :--- | :--- | :--- |
| **Fat JAR (`maven-shade-plugin`) + Launcher không kế thừa `Application`** | Chỉ 1 file `.jar` duy nhất cho mỗi phân hệ, chạy thẳng `java -jar User.jar` trên máy chấm mà không cần cài sẵn JavaFX SDK; [UserLauncher.java](../../src/user/UserLauncher.java) đã chứng minh hoạt động tốt. | Dung lượng JAR lớn hơn (~15–25 MB) do gộp JavaFX natives theo hệ điều hành build (Windows). |
| **Thin JAR + thư mục `lib/`** | JAR nhẹ, tách biệt thư viện. | Người chạy phải truyền `--module-path` và `--add-modules` phức tạp, dễ lỗi nếu chạy trực tiếp `java -jar`. |

## 3. Quyết định & Lý do lựa chọn (Decision & Rationale)

- Chọn **JavaFX 21 (OpenJFX 21.0.5) + CSS** trên nền **Java 21 LTS** và **Apache Maven**.
- Chọn **`maven-shade-plugin` tạo Fat JAR** đi qua các lớp Launcher (`UserLauncher`, `AdminLauncher`) không kế thừa `javafx.application.Application` để tránh lỗi thiếu JavaFX runtime components khi khởi chạy bằng `java -jar`.

## 4. Hệ quả & Ràng buộc (Consequences)

- Thư viện `javafx.*` **chỉ được phép** tồn tại trong `src/admin/` và `src/user/`; nghiêm cấm import `javafx.*` trong `src/server/` và `src/shared/`.
- Khi cấu hình `maven-shade-plugin` ở Mốc 80%, phải giữ `ServicesResourceTransformer` để JavaFX và pgJDBC nạp đúng service provider.
