# AGENTS.md — Quy tắc Vận hành Bắt buộc cho AI Agent (Dự án ByteMe / KTPM)

## 1. Phạm vi áp dụng
- **Bắt buộc tuyệt đối** cho mọi yêu cầu có chỉnh sửa file, viết/sửa mã nguồn, thay đổi cấu hình, migration, test hoặc chạy lệnh gây thay đổi trạng thái.
- **Miễn trừ** cho các câu hỏi hỏi-đáp, giải thích, tra cứu chỉ đọc (read-only) không chỉnh sửa workspace (vẫn khuyến khích đọc `docs/logs/codebase-log.md` để trả lời chính xác).

## 2. Quy trình 5 bước bắt buộc (Mandatory Workflow)

Mọi tác vụ có chỉnh sửa/thực thi **PHẢI** đi qua đúng 5 bước theo thứ tự sau:

### Bước 1: Đọc Log hiện trạng (`Read Log`)
- Đọc `docs/logs/codebase-log.md` để nắm kiến trúc, file, class, endpoint, schema và cơ chế concurrency hiện có.
- Đọc các entry gần nhất trong `docs/logs/changelog.md` để nắm bối cảnh thay đổi mới nhất và kiểm tra xem có tác vụ nào đang `IN_PROGRESS` hay không.
- Đọc `docs/logs/workload-checklist.md` để nắm tiến độ các hạng mục (`TODO`/`IN_PROGRESS`/`DONE`/`BLOCKED`), xác định mã việc liên quan và tránh làm trùng lặp.

### Bước 2: Phản biện & Làm rõ yêu cầu (`Grill-Me`)
- Tuyệt đối **không đoán mò** rồi sửa code ngay khi yêu cầu còn điểm mơ hồ.
- Đặt câu hỏi ngắn gọn, trúng trọng tâm (có phương án lựa chọn kèm khuyến nghị `(Recommended)`) để chốt:
  - Phạm vi (làm gì / không làm gì)
  - Thiết kế kỹ thuật & edge cases
  - Tiêu chí kiểm thử & nghiệm thu (Definition of Done)
- Nếu yêu cầu đã hoàn toàn rõ ràng và không còn quyết định mở, có thể tóm tắt ngắn gọn các giả định và chuyển sang Bước 3.

### Bước 3: Lập Kế hoạch & Chờ phê duyệt (`Plan & Approval`)
- Tạo kế hoạch triển khai chi tiết (mục tiêu, quyết định thiết kế, danh sách file tạo/sửa/xóa, lệnh kiểm thử, rủi ro & rollback plan).
- Trình bày kế hoạch (ưu tiên Plan Artifact với `RequestFeedback: true`) và **chỉ bắt đầu thực thi sau khi người dùng xác nhận đồng ý**.

### Bước 4: Ghi Log trước khi thực thi (`Pre-Execution Log`)
- Ngay sau khi kế hoạch được duyệt và **TRƯỚC KHI** chỉnh sửa mã nguồn hoặc chạy lệnh thay đổi:
  - Thêm một entry mới vào đầu mục lịch sử trong `docs/logs/changelog.md` với trạng thái `IN_PROGRESS`, ghi rõ ID (`LOG-xxx`), thời gian, tóm tắt yêu cầu, quyết định thiết kế và danh sách file dự kiến thay đổi.
  - Nếu tác vụ thuộc một hoặc nhiều mã việc trong `docs/logs/workload-checklist.md` (`C1–C5`, `T1.1–T4.6`, `V1–V6`), cập nhật trạng thái các mục đó sang `IN_PROGRESS` kèm `LOG-xxx` và ngày hiện tại.

### Bước 5: Thực thi, Kiểm chứng & Cập nhật Log cuối (`Execute, Verify & Post-Execution Log`)
- Thực hiện đúng theo kế hoạch đã duyệt.
- Chạy kiểm thử / xác minh phù hợp (ví dụ `./mvnw test` khi thay đổi mã Java/config).
- Sau khi verify thành công:
  1. Cập nhật entry tương ứng trong `docs/logs/changelog.md` từ `IN_PROGRESS` sang `DONE` (hoặc `ROLLED_BACK` nếu phải hoàn tác), ghi rõ các file thực tế đã sửa và kết quả kiểm thử.
  2. Cập nhật `docs/logs/codebase-log.md` đồng bộ cho mọi file, class, method, endpoint, migration, test hoặc cấu hình được thêm, sửa hoặc xóa.
  3. Cập nhật `docs/logs/workload-checklist.md` cho mọi mã việc đã hoàn thành (hoặc bị chặn/hoàn tác): tick `- [x]`, đổi trạng thái sang `DONE` (hoặc `BLOCKED` / hoàn tác về `TODO` nếu `ROLLED_BACK`), điền `LOG-xxx`, ngày hoàn thành (`YYYY-MM-DD`), ghi rõ bằng chứng kiểm chứng (`Evidence`: tên test pass, kết quả lệnh verify, `EXPLAIN ANALYZE` hoặc số liệu k6) và cập nhật bảng tổng quan tiến độ (`Progress Summary`). **Tuyệt đối không tick `[x]` / `DONE` khi chưa chạy kiểm chứng thực tế.**

## 3. Quy tắc Kỹ thuật & Bảo mật đặc thù dự án ByteMe (`org.example`)
- **Bảo mật bí mật & Khóa RSA**: Tuyệt đối không đọc, in ra hoặc ghi nội dung `.env`, `.local/private.pem`, `.local/public.pem`, `.local/docker-keys/` vào tài liệu/log. Chỉ tham chiếu tên biến/đường dẫn từ `.env.example`, `compose.yaml`, `application.yml` và `scripts/`.
- **Kiến trúc phân tầng & ArchUnit (`ArchitectureTest`)**: Tầng nghiệp vụ (`org.example.service`) tuyệt đối không import web/HTTP (`org.springframework.web`, `org.springframework.http`, `jakarta.servlet`) hay thư viện DB/ORM (`org.springframework.data`, `org.springframework.jdbc`, `org.springframework.orm`, `jakarta.persistence`, `org.hibernate`, `java.sql`) và không gọi trực tiếp method của `JpaRepository` (`flush`, `saveAndFlush`). Controller không gọi thẳng Repository.
- **Database Schema & Múi giờ**: Hiện tại Hibernate dùng `ddl-auto: none` và khởi tạo qua `src/main/resources/db/schema.sql` (`CREATE TABLE IF NOT EXISTS`). Giữ nguyên múi giờ UTC (`+00:00`) và kiểu `DECIMAL(15,2)` cho tiền tệ; mọi thay đổi bảng/cột/index ở Phase 2 phải cập nhật đồng bộ `schema.sql` kèm script migration rõ ràng.
- **Tính toàn vẹn giao dịch & Kiểm thử bắt buộc**: Bảo toàn `@Transactional` ranh giới ngoài cùng cho checkout/hủy đơn (tuyệt đối không chuyển trừ kho sang `REQUIRES_NEW` làm vỡ tính nguyên tử). Khi thay đổi mã Java/cấu hình, bắt buộc chạy `./mvnw test` (hoặc `./mvnw test -Dtest="!*IntegrationTest,!DatabaseDesignTests"` khi không có Docker, và full `./mvnw test` với Testcontainers khi có Docker) — bắt buộc pass `ArchitectureTest` và các bài test đồng thời/bảo mật liên quan trước khi đánh dấu `DONE`.
