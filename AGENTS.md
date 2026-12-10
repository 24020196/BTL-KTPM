# AGENTS.md — Quy tắc Vận hành Bắt buộc cho AI Agent (Dự án ByteMe / KTPM)

## 1. Phạm vi áp dụng
- **Bắt buộc tuyệt đối** cho mọi yêu cầu có chỉnh sửa file, viết/sửa mã nguồn, thay đổi cấu hình, migration, test hoặc chạy lệnh gây thay đổi trạng thái.
- **Miễn trừ** cho các câu hỏi hỏi-đáp, giải thích, tra cứu chỉ đọc (read-only) không chỉnh sửa workspace (vẫn khuyến khích đọc `docs/logs/codebase-log.md` để trả lời chính xác).

## 2. Quy trình 5 bước bắt buộc (Mandatory Workflow)

Mọi tác vụ có chỉnh sửa/thực thi **PHẢI** đi qua đúng 5 bước theo thứ tự sau và tuân thủ **Quy tắc Phân vùng Log theo Thành viên** để triệt tiêu xung đột khi merge qua GitHub:

### Quy tắc Phân vùng Log theo Thành viên (Chống Xung đột Merge GitHub — Bắt buộc)
- **Thư mục log riêng của từng thành viên (`TV1`–`TV4`):** Mỗi thành viên `TVx` (`x ∈ {1, 2, 3, 4}`) sở hữu duy nhất một thư mục `docs/logs/tv{x}/` gồm 3 file riêng:
  - `docs/logs/tv{x}/changelog.md` — dùng dải mã **`LOG-TV{x}-001`**, `LOG-TV{x}-002`, ... (không bao giờ trùng ID giữa các nhánh).
  - `docs/logs/tv{x}/workload-checklist.md` — theo dõi riêng các mã việc có `Owner: TV{x}`.
  - `docs/logs/tv{x}/codebase-log.md` — ghi phần bổ sung/thay đổi (**delta**) về file, class, endpoint, schema, cấu hình và test do `TVx` thực hiện sau mốc nền tổng.
- **Quy tắc nhận diện `TVx`:**
  1. Tự động suy ra từ tên nhánh git hiện tại (`tv1`..`tv4`, ví dụ `feat/tv2-menu-cache-cqrs`) hoặc từ `Owner` của mã việc đang làm (`T1.*`/`T1.6`/`T4.5`/`T4.6`/`V1`/`V3`/`V5`/`E2` → `TV1`; `T2.*`/`V2`/`E3`/`E7` → `TV2`; `T3.*`/`V4`/`E1`/`E4` → `TV3`; `T4.1–T4.4`/`V6`/`E5`/`E6` → `TV4`).
  2. Nếu không xác định được chắc chắn duy nhất một thành viên (ví dụ đang đứng trên nhánh tên cá nhân hoặc tác vụ không gắn mã việc) → **BẮT BUỘC hỏi xác nhận `TV1`–`TV4` ngay ở Bước 2 (`Grill-Me`) trước khi ghi bất kỳ file log nào**.
- **Cấm ghi ngoài vùng (Anti-Conflict Guardrail):**
  - Trên mọi nhánh feature/PR cá nhân, AI Agent **CHỈ được phép chỉnh sửa các file trong `docs/logs/tv{x}/`**.
  - **TUYỆT ĐỐI CẤM** chỉnh sửa `docs/logs/tv{y}/` của thành viên khác (`y ≠ x`).
  - **TUYỆT ĐỐI CẤM** chỉnh sửa 3 file log tổng đã đóng băng (`docs/logs/changelog.md`, `docs/logs/workload-checklist.md`, `docs/logs/codebase-log.md`) trên nhánh feature/PR. Việc tổng hợp ngược từ `docs/logs/tv1..4/` về 3 file tổng chỉ thực hiện khi chốt giai đoạn/milestone trên nhánh chính theo yêu cầu tường minh của người dùng.

### Quy tắc Ghi nhận Điều chỉnh Phần việc Đã Chốt (`docs/logs/amendments-log.md` — `AMD-nnn`)
- Khi thực hiện bất kỳ chỉnh sửa, mở rộng, tối ưu hoặc vá lỗi nào tác động vào **một hoặc nhiều hạng mục/cột mốc đã đánh dấu `DONE`** trong `docs/logs/workload-checklist.md` (đặc biệt các thay đổi hậu chốt giai đoạn hoặc ảnh hưởng liên thành viên), AI Agent **BẮT BUỘC** thực hiện đủ 3 việc sau ở Bước 1 & Bước 5:
  1. **Đọc ở Bước 1 (`Read Log`):** Đọc `docs/logs/amendments-log.md` cùng bản đồ nền và log riêng `docs/logs/tv{x}/` để nắm mọi điều chỉnh hậu chốt mới nhất.
  2. **Ghi entry `AMD-nnn` vào `docs/logs/amendments-log.md`:** Bổ sung entry mới lên đầu danh sách ghi rõ mã việc `DONE` bị tác động, tóm tắt kỹ thuật, danh sách file/biến môi trường mới hoặc sửa, **Ma trận Bàn giao (`TV1`–`TV4`)**, và trạng thái kiểm chứng trung thực (`VERIFIED_FULL` / `VERIFIED_NON_DOCKER` / `ROLLED_BACK`).
  3. **Gắn chú thích `- **Amendment (...)` vào phần đã chốt trong `docs/logs/workload-checklist.md`:** Dưới mỗi mã việc đã `DONE` chịu ảnh hưởng trong `docs/logs/workload-checklist.md`, giữ nguyên dòng `- **Evidence:**` gốc lịch sử và thêm ngay bên dưới dòng `- **Amendment (`AMD-nnn` / `LOG-TV{x}-nnn`, `YYYY-MM-DD`):** <mô tả thay đổi & bằng chứng verify>`. **Tuyệt đối không xóa `Evidence` cũ và không che giấu phạm vi test chưa chạy** (ví dụ thiếu Docker).
- **Ngoại lệ cho mục chưa hoàn thành (`TODO` / `IN_PROGRESS` / `BLOCKED`):** **KHÔNG** tạo entry `AMD-nnn` và không gắn `- **Amendment (...):**` khi chỉ sửa mô tả, phạm vi hoặc phân công các hạng mục checklist chưa hoàn thành `DONE`; các thay đổi này chỉ ghi nhận trong `docs/logs/tv{x}/changelog.md`.

### Bước 1: Đọc Log hiện trạng (`Read Log`)
- Đọc `docs/logs/codebase-log.md` (bản đồ nền), `docs/logs/amendments-log.md` (các điều chỉnh phần việc đã chốt) kết hợp `docs/logs/tv{x}/codebase-log.md` (và quét nhanh `docs/logs/tv*/codebase-log.md` ở chế độ chỉ đọc để nắm thay đổi mới nhất của các thành viên khác).
- Đọc các entry gần nhất trong `docs/logs/tv{x}/changelog.md` (và `docs/logs/changelog.md` nếu cần bối cảnh nền) để kiểm tra xem có tác vụ nào đang `IN_PROGRESS` hay không.
- Đọc `docs/logs/tv{x}/workload-checklist.md` (và `docs/logs/workload-checklist.md` để đối chiếu `Depends on` liên thành viên) nhằm nắm tiến độ (`TODO`/`IN_PROGRESS`/`DONE`/`BLOCKED`), xác định mã việc liên quan và tránh làm trùng lặp.

### Bước 2: Phản biện & Làm rõ yêu cầu (`Grill-Me`)
- Tuyệt đối **không đoán mò** rồi sửa code ngay khi yêu cầu còn điểm mơ hồ hoặc chưa xác định chắc chắn thành viên `TV1`–`TV4`.
- Nếu chưa nhận diện chắc chắn `TVx` từ nhánh git / mã việc, đặt câu hỏi xác nhận `TV1`–`TV4` ngay tại bước này trước khi đi tiếp.
- Đặt câu hỏi ngắn gọn, trúng trọng tâm (có phương án lựa chọn kèm khuyến nghị `(Recommended)`) để chốt:
  - Phạm vi (làm gì / không làm gì)
  - Thiết kế kỹ thuật & edge cases
  - Tiêu chí kiểm thử & nghiệm thu (Definition of Done)
- Nếu yêu cầu đã hoàn toàn rõ ràng (kể cả định danh `TVx`) và không còn quyết định mở, có thể tóm tắt ngắn gọn các giả định và chuyển sang Bước 3.

### Bước 3: Lập Kế hoạch & Chờ phê duyệt (`Plan & Approval`)
- Tạo kế hoạch triển khai chi tiết (mục tiêu, quyết định thiết kế, danh sách file tạo/sửa/xóa chỉ rõ thư mục log `docs/logs/tv{x}/`, lệnh kiểm thử, rủi ro & rollback plan).
- Trình bày kế hoạch (ưu tiên Plan Artifact với `RequestFeedback: true`) và **chỉ bắt đầu thực thi sau khi người dùng xác nhận đồng ý**.

### Bước 4: Ghi Log trước khi thực thi (`Pre-Execution Log`)
- Ngay sau khi kế hoạch được duyệt và **TRƯỚC KHI** chỉnh sửa mã nguồn hoặc chạy lệnh thay đổi:
  - Thêm một entry mới vào đầu mục lịch sử trong **`docs/logs/tv{x}/changelog.md`** với trạng thái `IN_PROGRESS`, ghi rõ ID **`LOG-TV{x}-nnn`**, thời gian, tóm tắt yêu cầu, quyết định thiết kế và danh sách file dự kiến thay đổi.
  - Nếu tác vụ thuộc một hoặc nhiều mã việc trong **`docs/logs/tv{x}/workload-checklist.md`** (`C1–C5`, `T1.1–T4.6`, `V1–V6`, `E1–E7` thuộc `TVx`), cập nhật trạng thái các mục đó sang `IN_PROGRESS` kèm `LOG-TV{x}-nnn` và ngày hiện tại. (**Không** sửa file tổng hay file của `TVy` khác.)

### Bước 5: Thực thi, Kiểm chứng & Cập nhật Log cuối (`Execute, Verify & Post-Execution Log`)
- Thực hiện đúng theo kế hoạch đã duyệt.
- Chạy kiểm thử / xác minh phù hợp (ví dụ `./mvnw test` khi thay đổi mã Java/config).
- Sau khi verify thành công (chỉ ghi trong `docs/logs/tv{x}/`):
  1. Cập nhật entry tương ứng trong **`docs/logs/tv{x}/changelog.md`** từ `IN_PROGRESS` sang `DONE` (hoặc `ROLLED_BACK` nếu phải hoàn tác), ghi rõ các file thực tế đã sửa và kết quả kiểm thử.
  2. Cập nhật **`docs/logs/tv{x}/codebase-log.md`** (delta) đồng bộ cho mọi file, class, method, endpoint, migration, test hoặc cấu hình được thêm, sửa hoặc xóa.
  3. Cập nhật **`docs/logs/tv{x}/workload-checklist.md`** cho mọi mã việc của `TVx` đã hoàn thành (hoặc bị chặn/hoàn tác): tick `- [x]`, đổi trạng thái sang `DONE` (hoặc `BLOCKED` / hoàn tác về `TODO` nếu `ROLLED_BACK`), điền `LOG-TV{x}-nnn`, ngày hoàn thành (`YYYY-MM-DD`), ghi rõ bằng chứng kiểm chứng (`Evidence`: tên test pass, kết quả lệnh verify, `EXPLAIN ANALYZE` hoặc số liệu k6) và cập nhật bảng tổng quan tiến độ cá nhân (`Progress Summary`). **Tuyệt đối không tick `[x]` / `DONE` khi chưa chạy kiểm chứng thực tế.**
  4. Nếu tác vụ có sửa đổi phần việc đã chốt `DONE`, bổ sung đồng bộ entry **`AMD-nnn`** vào **`docs/logs/amendments-log.md`** và dòng **`- **Amendment (`AMD-nnn` / `LOG-TV{x}-nnn`, `YYYY-MM-DD`):**`** dưới các mục liên quan trong **`docs/logs/workload-checklist.md`** theo quy tắc ở trên.

## 3. Quy tắc Kỹ thuật & Bảo mật đặc thù dự án ByteMe (`org.example`)
- **Bảo mật bí mật & Khóa RSA**: Tuyệt đối không đọc, in ra hoặc ghi nội dung `.env`, `.local/private.pem`, `.local/public.pem`, `.local/docker-keys/` vào tài liệu/log. Chỉ tham chiếu tên biến/đường dẫn từ `.env.example`, `compose.yaml`, `application.yml` và `scripts/`.
- **Kiến trúc phân tầng & ArchUnit (`ArchitectureTest`)**: Tầng nghiệp vụ (`org.example.service`) tuyệt đối không import web/HTTP (`org.springframework.web`, `org.springframework.http`, `jakarta.servlet`) hay thư viện DB/ORM (`org.springframework.data`, `org.springframework.jdbc`, `org.springframework.orm`, `jakarta.persistence`, `org.hibernate`, `java.sql`) và không gọi trực tiếp method của `JpaRepository` (`flush`, `saveAndFlush`). Controller không gọi thẳng Repository.
- **Database Schema & Múi giờ**: Hiện tại Hibernate dùng `ddl-auto: none` và khởi tạo qua `src/main/resources/db/schema.sql` (`CREATE TABLE IF NOT EXISTS`). Giữ nguyên múi giờ UTC (`+00:00`) và kiểu `DECIMAL(15,2)` cho tiền tệ; mọi thay đổi bảng/cột/index ở Phase 2 phải cập nhật đồng bộ `schema.sql` kèm script migration rõ ràng.
- **Tính toàn vẹn giao dịch & Kiểm thử bắt buộc**: Bảo toàn `@Transactional` ranh giới ngoài cùng cho checkout/hủy đơn (tuyệt đối không chuyển trừ kho sang `REQUIRES_NEW` làm vỡ tính nguyên tử). Khi thay đổi mã Java/cấu hình, bắt buộc chạy `./mvnw test` (hoặc `./mvnw test -Dtest="!*IntegrationTest,!DatabaseDesignTests"` khi không có Docker, và full `./mvnw test` với Testcontainers khi có Docker) — bắt buộc pass `ArchitectureTest` và các bài test đồng thời/bảo mật liên quan trước khi đánh dấu `DONE`.
