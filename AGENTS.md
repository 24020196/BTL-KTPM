# AGENTS.md — Quy tắc Vận hành Bắt buộc cho AI Agent (Dự án ByteMe / KTPM)

## 1. Phạm vi áp dụng
- **Bắt buộc tuyệt đối** cho mọi yêu cầu có chỉnh sửa file, viết/sửa mã nguồn, thay đổi cấu hình, migration, test hoặc chạy lệnh gây thay đổi trạng thái.
- **Miễn trừ** cho các câu hỏi hỏi-đáp, giải thích, tra cứu chỉ đọc (read-only) không chỉnh sửa workspace (vẫn khuyến khích đọc `docs/logs/codebase-log.md` để trả lời chính xác).

## 2. Quy trình 5 bước bắt buộc (Mandatory Workflow)

Mọi tác vụ có chỉnh sửa/thực thi **PHẢI** đi qua đúng 5 bước theo thứ tự sau:

### Bước 1: Đọc Log hiện trạng (`Read Log`)
- Đọc 2 file mốc nền lịch sử (`docs/logs/codebase-log.md`, `docs/logs/changelog.md`) để nắm kiến trúc, file, class, endpoint, schema, cơ chế concurrency và lịch sử tới mốc đóng băng (`LOG-023` nghiệp vụ / `LOG-024` chốt mốc quản trị).
- Đọc file checklist chung (`docs/logs/workload-checklist.md`) để nắm tiến độ các hạng mục (`TODO`/`IN_PROGRESS`/`DONE`/`BLOCKED`), xác định mã việc liên quan và tránh làm trùng lặp.
- Đọc các file log phân vùng trong `docs/logs/tv1..4/` (tối thiểu `docs/logs/tv{x}/changelog.md` và `docs/logs/tv{x}/codebase-log.md` của thành viên hiện tại; kiểm tra thêm `tv` khác nếu tác vụ có phụ thuộc chéo hoặc kiểm tra `IN_PROGRESS` đang mở).

### Bước 2: Phản biện & Làm rõ yêu cầu (`Grill-Me`)
- **Xác định thành viên (`TVx`) bắt buộc trước khi lập kế hoạch:**
  1. Tự động nhận diện qua tên nhánh git hiện tại nếu chứa `tv1`, `tv2`, `tv3` hoặc `tv4` (không phân biệt hoa/thường).
  2. Nếu tên nhánh không chứa `tv1..tv4`, lấy theo `Owner` duy nhất của mã việc trong `docs/logs/workload-checklist.md`.
  3. Nếu vẫn chưa rõ (ví dụ: nhánh tên cá nhân như `lam`, `cuong`, `hung`, `luc102T`; mã việc đồng sở hữu như `TV1 & TV2`, `All`; hoặc tác vụ ngoài checklist) → **BẮT BUỘC hỏi xác nhận rõ `TV1` / `TV2` / `TV3` / `TV4` ngay tại Bước 2**, tuyệt đối không tự đoán.
- Tuyệt đối **không đoán mò** rồi sửa code ngay khi yêu cầu còn điểm mơ hồ.
- Đặt câu hỏi ngắn gọn, trúng trọng tâm (có phương án lựa chọn kèm khuyến nghị `(Recommended)`) để chốt:
  - Thành viên thực hiện (`TVx`) nếu chưa xác định được tự động
  - Phạm vi (làm gì / không làm gì)
  - Thiết kế kỹ thuật & edge cases
  - Tiêu chí kiểm thử & nghiệm thu (Definition of Done)
- Nếu yêu cầu đã hoàn toàn rõ ràng, đã xác định chắc chắn `TVx` và không còn quyết định mở, có thể tóm tắt ngắn gọn các giả định và chuyển sang Bước 3.

### Bước 3: Lập Kế hoạch & Chờ phê duyệt (`Plan & Approval`)
- Tạo kế hoạch triển khai chi tiết (mục tiêu, quyết định thiết kế, **chỉ rõ `TVx` và đường dẫn log mục tiêu `docs/logs/tv{x}/`**, danh sách file tạo/sửa/xóa, lệnh kiểm thử, rủi ro & rollback plan).
- Trình bày kế hoạch (ưu tiên Plan Artifact với `RequestFeedback: true`) và **chỉ bắt đầu thực thi sau khi người dùng xác nhận đồng ý**.

### Bước 4: Ghi Log trước khi thực thi (`Pre-Execution Log`)
- Ngay sau khi kế hoạch được duyệt và **TRƯỚC KHI** chỉnh sửa mã nguồn hoặc chạy lệnh thay đổi:
  - Thêm một entry mới vào đầu mục lịch sử trong **`docs/logs/tv{x}/changelog.md`** với trạng thái `IN_PROGRESS`, ghi rõ ID theo định dạng chống trùng **`LOG-TV{x}-xxx`** (ví dụ `LOG-TV1-001`), thời gian, baseline commit, tóm tắt yêu cầu, quyết định thiết kế và danh sách file dự kiến thay đổi.
  - Nếu tác vụ thuộc một hoặc nhiều mã việc thuộc sở hữu (`Owner`) của mình trong `docs/logs/workload-checklist.md` (`C1–C5`, `T1.1–T4.6`, `V1–V6`), **chỉ cập nhật đúng dòng mã việc đó** sang `IN_PROGRESS` kèm `LOG-TV{x}-xxx` và ngày hiện tại (**CẤM sửa 2 bảng `Progress Summary`**).

### Bước 5: Thực thi, Kiểm chứng & Cập nhật Log cuối (`Execute, Verify & Post-Execution Log`)
- Thực hiện đúng theo kế hoạch đã duyệt.
- Chạy kiểm thử / xác minh phù hợp (ví dụ `./mvnw test` khi thay đổi mã Java/config).
- Sau khi verify thành công:
  1. Cập nhật entry `LOG-TV{x}-xxx` tương ứng trong **`docs/logs/tv{x}/changelog.md`** từ `IN_PROGRESS` sang `DONE` (hoặc `ROLLED_BACK` nếu phải hoàn tác), ghi rõ các file thực tế đã sửa và kết quả kiểm thử.
  2. Cập nhật **`docs/logs/tv{x}/codebase-log.md`** (dạng delta `[NEW]`/`[MODIFY]`/`[DELETE]`) cho mọi file, class, method, endpoint, migration, test hoặc cấu hình được thêm, sửa hoặc xóa.
  3. Cập nhật **chỉ đúng dòng mã việc thuộc sở hữu (`Owner`) của mình** trong `docs/logs/workload-checklist.md`: tick `- [x]`, đổi trạng thái sang `DONE` (hoặc `BLOCKED` / hoàn tác về `TODO` nếu `ROLLED_BACK`), điền `LOG-TV{x}-xxx`, ngày hoàn thành (`YYYY-MM-DD`) và ghi rõ bằng chứng kiểm chứng (`Evidence`: tên test pass, kết quả lệnh verify, `EXPLAIN ANALYZE` hoặc số liệu k6). **CẤM sửa 2 bảng `Progress Summary` và dòng của thành viên khác trên nhánh cá nhân/PR.** **Tuyệt đối không tick `[x]` / `DONE` khi chưa chạy kiểm chứng thực tế.**

## 2.1. Quy tắc Phân vùng Log & Chống Xung đột Merge GitHub

- **Cấu trúc phân vùng:**
  - `docs/logs/tv1/`, `docs/logs/tv2/`, `docs/logs/tv3/`, `docs/logs/tv4/`: mỗi thư mục chứa đúng 2 file `changelog.md` và `codebase-log.md` (dạng delta).
  - `docs/logs/workload-checklist.md`: giữ chung một bản duy nhất tại `docs/logs/` (không tách vào `tv1..4/`).
- **Quy ước mã log chống trùng ID:** Mỗi thành viên dùng chuỗi ID tăng dần độc lập: `LOG-TV1-001`, `LOG-TV2-001`, `LOG-TV3-001`, `LOG-TV4-001`.
- **Mốc đóng băng (`FROZEN`):** 2 file log tổng `docs/logs/changelog.md` và `docs/logs/codebase-log.md` được đóng băng làm mốc nền lịch sử từ sau `LOG-023` (nghiệp vụ) / `LOG-024` (chốt mốc quản trị phân vùng log).
- **Phân quyền ghi trên mọi nhánh cá nhân / PR:**

| Phạm vi file | Quyền trên nhánh cá nhân / PR | Ghi chú bắt buộc |
| :--- | :---: | :--- |
| `docs/logs/tv{x}/changelog.md` | **ĐƯỢC GHI** | Chỉ ghi vào thư mục `tv{x}` của mình với mã `LOG-TV{x}-xxx`. |
| `docs/logs/tv{x}/codebase-log.md` | **ĐƯỢC GHI** | Chỉ ghi delta cho các thay đổi thuộc tác vụ của mình. |
| `docs/logs/workload-checklist.md` (dòng mã việc của mình) | **ĐƯỢC GHI** | Chỉ sửa đúng dòng có `Owner` của mình (checkbox, `Status`, `LOG`, `Updated`, `Evidence`). |
| `docs/logs/changelog.md` (file tổng) | **CẤM GHI** | Đóng băng (`FROZEN`) trên mọi nhánh cá nhân / PR. |
| `docs/logs/codebase-log.md` (file tổng) | **CẤM GHI** | Đóng băng (`FROZEN`) trên mọi nhánh cá nhân / PR. |
| `docs/logs/workload-checklist.md` (2 bảng `Progress Summary` & dòng TV khác) | **CẤM GHI** | Cấm tuyệt đối sửa `Progress Summary` hoặc dòng của TV khác trên PR. |
| `docs/logs/tv{y}/` (`y ≠ x`) | **CẤM GHI** | Không được sửa hoặc thêm log vào thư mục của thành viên khác. |

- **Quy trình Tổng hợp Cuối Giai đoạn (`Consolidation`):**
  - **Chỉ thực hiện trên nhánh chính (`main`) khi có lệnh tường minh từ người dùng** (tuyệt đối không tự ý tổng hợp trong PR tính năng).
  - Các bước tổng hợp khi chốt giai đoạn:
    1. Gom toàn bộ entry `DONE` từ `docs/logs/tv1..4/changelog.md` theo trình tự thời gian (giữ nguyên mã `LOG-TV{x}-xxx`) vào `docs/logs/changelog.md` và cập nhật mốc đóng băng mới.
    2. Hợp nhất toàn bộ mục delta từ `docs/logs/tv1..4/codebase-log.md` vào `docs/logs/codebase-log.md` (gồm cả `Quick File Index`) rồi đặt lại 4 file delta về trạng thái rỗng cho chu kỳ tiếp theo.
    3. Tính toán và cập nhật lại số đếm hoàn thành trong cả 2 bảng `Progress Summary` của `docs/logs/workload-checklist.md`.

## 3. Quy tắc Kỹ thuật & Bảo mật đặc thù dự án ByteMe (`org.example`)
- **Bảo mật bí mật & Khóa RSA**: Tuyệt đối không đọc, in ra hoặc ghi nội dung `.env`, `.local/private.pem`, `.local/public.pem`, `.local/docker-keys/` vào tài liệu/log. Chỉ tham chiếu tên biến/đường dẫn từ `.env.example`, `compose.yaml`, `application.yml` và `scripts/`.
- **Kiến trúc phân tầng & ArchUnit (`ArchitectureTest`)**: Tầng nghiệp vụ (`org.example.service`) tuyệt đối không import web/HTTP (`org.springframework.web`, `org.springframework.http`, `jakarta.servlet`) hay thư viện DB/ORM (`org.springframework.data`, `org.springframework.jdbc`, `org.springframework.orm`, `jakarta.persistence`, `org.hibernate`, `java.sql`) và không gọi trực tiếp method của `JpaRepository` (`flush`, `saveAndFlush`). Controller không gọi thẳng Repository.
- **Database Schema & Múi giờ**: Hiện tại Hibernate dùng `ddl-auto: none` và khởi tạo qua `src/main/resources/db/schema.sql` (`CREATE TABLE IF NOT EXISTS`). Giữ nguyên múi giờ UTC (`+00:00`) và kiểu `DECIMAL(15,2)` cho tiền tệ; mọi thay đổi bảng/cột/index ở Phase 2 phải cập nhật đồng bộ `schema.sql` kèm script migration rõ ràng.
- **Tính toàn vẹn giao dịch & Kiểm thử bắt buộc**: Bảo toàn `@Transactional` ranh giới ngoài cùng cho checkout/hủy đơn (tuyệt đối không chuyển trừ kho sang `REQUIRES_NEW` làm vỡ tính nguyên tử). Khi thay đổi mã Java/cấu hình, bắt buộc chạy `./mvnw test` (hoặc `./mvnw test -Dtest="!*IntegrationTest,!DatabaseDesignTests"` khi không có Docker, và full `./mvnw test` với Testcontainers khi có Docker) — bắt buộc pass `ArchitectureTest` và các bài test đồng thời/bảo mật liên quan trước khi đánh dấu `DONE`.
