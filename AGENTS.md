# AGENTS.md — Quy tắc Vận hành Bắt buộc cho AI Agent (Dự án KTPM)

## 1. Phạm vi áp dụng
- **Bắt buộc tuyệt đối** cho mọi yêu cầu có chỉnh sửa file, viết/sửa mã nguồn, thay đổi cấu hình, migration, test hoặc chạy lệnh gây thay đổi trạng thái.
- **Miễn trừ** cho các câu hỏi hỏi-đáp, giải thích, tra cứu chỉ đọc (read-only) không chỉnh sửa workspace (vẫn khuyến khích đọc `docs/logs/codebase-log.md` để trả lời chính xác).

## 2. Quy trình 5 bước bắt buộc (Mandatory Workflow)

Mọi tác vụ có chỉnh sửa/thực thi **PHẢI** đi qua đúng 5 bước theo thứ tự sau:

### Bước 1: Đọc Log hiện trạng (`Read Log`)
- Đọc `docs/logs/codebase-log.md` để nắm kiến trúc, file, class, endpoint, schema và cơ chế concurrency hiện có.
- Đọc các entry gần nhất trong `docs/logs/changelog.md` để nắm bối cảnh thay đổi mới nhất và kiểm tra xem có tác vụ nào đang `IN_PROGRESS` hay không.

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

### Bước 5: Thực thi, Kiểm chứng & Cập nhật Log cuối (`Execute, Verify & Post-Execution Log`)
- Thực hiện đúng theo kế hoạch đã duyệt.
- Chạy kiểm thử / xác minh phù hợp (ví dụ `./mvnw test` khi thay đổi mã Java/config).
- Sau khi verify thành công:
  1. Cập nhật entry tương ứng trong `docs/logs/changelog.md` từ `IN_PROGRESS` sang `DONE` (hoặc `ROLLED_BACK` nếu phải hoàn tác), ghi rõ các file thực tế đã sửa và kết quả kiểm thử.
  2. Cập nhật `docs/logs/codebase-log.md` đồng bộ cho mọi file, class, method, endpoint, migration, test hoặc cấu hình được thêm, sửa hoặc xóa.

## 3. Quy tắc Kỹ thuật & Bảo mật đặc thù dự án KTPM
- **Bảo mật bí mật**: Tuyệt đối không đọc, in ra hoặc ghi nội dung file `.env` vào tài liệu/log. Chỉ tham chiếu tên biến từ `.env.example`, `application.yaml`, `docker-compose.yml`.
- **Database & Flyway**: Hibernate dùng `ddl-auto: validate`. Không chỉnh sửa các file migration Flyway đã chạy (`V1__...`, `V2__...`); mọi thay đổi schema phải tạo file migration mới `V{n}__mo_ta.sql`.
- **Tính toàn vẹn giao dịch & Concurrency**: Bảo toàn `@Transactional`, khóa bi quan `PESSIMISTIC_WRITE` kèm sắp xếp `productCode` tăng dần (chống deadlock/overselling), và khóa lạc quan `@Version` (trả `409 Conflict`).
- **Kiểm thử bắt buộc**: Khi thay đổi logic Controller/Service/Repository/Entity/Security, bắt buộc chạy test tương ứng (bao gồm các bài test trong `src/test/java/com/test/ktpm/Concurrency/`) trước khi đánh dấu `DONE`.
