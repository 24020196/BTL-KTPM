# Nhật ký Thay đổi (Changelog) — Dự án ByteMe (KTPM)

> [← Quay lại README chính](../../README.md) | [Xem Bản đồ Mã nguồn (`codebase-log.md`)](./codebase-log.md) | [Xem Workload Checklist (`workload-checklist.md`)](./workload-checklist.md)

Tài liệu này ghi nhận mọi thay đổi quan trọng về mã nguồn, cấu hình, schema CSDL, kiểm thử và tài liệu của dự án **ByteMe** (`org.example`) theo quy trình 5 bước bắt buộc trong [`AGENTS.md`](../../AGENTS.md).

## Quy ước Entry

Mỗi tác vụ thực thi phải có một entry theo cấu trúc:
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi trước khi sửa code) → `DONE` (cập nhật sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## [LOG-006] Sửa các lỗi thiết kế trong Kế hoạch Phase 2 trước khi triển khai

- **Timestamp:** 2026-12-03 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `cf92bec`
- **Request:** Sửa những lỗi mà nếu để sau sẽ tốn công; chỉ sửa tài liệu, giữ nguyên phạm vi và phân công.
- **Changed Files:** `[MODIFY]` `docs/phase2-improvements.md`, `docs/logs/workload-checklist.md`, `docs/logs/changelog.md`
- **Summary of Changes:**
  - Idempotency: `request_hash` chỉ tính từ body (bỏ `cart_revision`); bỏ trạng thái `PROCESSING`.
  - Checkout dùng `READ_COMMITTED`; ghi rõ giới hạn khóa dòng với Admin gửi tồn kho cũ.
  - Cache chi tiết món cũng mang version (`v{ver}:detail`).
  - Bulkhead: mặc định 2 permit, chờ ngắn; k6 tách `429`/`503` và nới quota theo IP khi đo.
  - Bỏ thứ tự merge bắt buộc: PR dùng chung trước, sau đó xong trước merge trước vào `main`.
  - Ghi chú test cũ phải sửa theo và việc đo lại baseline trong cùng phiên Kaggle.
- **Verification:** Chỉ sửa tài liệu; rà bằng đọc và tìm từ khóa. Chưa chạy code/test, các thiết kế trên cần test xác nhận khi triển khai.

---

## [LOG-005] Sắp xếp lại `docs/logs/workload-checklist.md` theo Lịch trình Tuần tự 4 Giai đoạn

- **Timestamp:** 2026-12-03 17:12 → 17:13 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `cb9f451` (`docs: add workload-checklist and sync agent rules and logs`)
- **Request:** Sắp xếp lại `docs/logs/workload-checklist.md` theo lịch trình tuần tự 4 Giai đoạn / 4 Tuần khớp Mục `7.3` của `docs/phase2-improvements.md`, giữ nguyên 36 mã việc gốc (`C1`–`C5`, `T1.1`–`T4.6`, `V1`–`V6`) và bổ sung trường `Depends on`.
- **Design Decisions:**
  - Tổ chức 36 hạng mục theo 4 Giai đoạn / 4 Tuần tuần tự (Tuần 1: 7 mục; Tuần 2: 15 mục theo thứ tự merge `TV1 → TV2 → TV3 → TV4`; Tuần 3: 5 mục; Tuần 4: 9 mục).
  - Giữ nguyên 100% 36 mã việc gốc, bổ sung trường `Depends on` theo đúng thứ tự phụ thuộc topological, và duy trì cả 2 bảng `Progress Summary` (theo **Giai đoạn** và theo **Thành viên**).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
- **Summary of Changes:**
  - Tái cấu trúc `docs/logs/workload-checklist.md` thành 4 giai đoạn tuần tự kèm cổng chuyển pha (`Gate 1 → 2`, `Gate 2 → 3 / Merge Order`, `Gate 3 → 4`, `Cổng hoàn tất Phase 2`) và trường `Depends on` cho từng hạng mục.
  - Bổ sung bảng `Progress Summary` theo 4 Giai đoạn bên cạnh bảng theo Nhóm / Thành viên.
- **Verification:**
  - Kiểm tra mã việc trong `docs/logs/workload-checklist.md`: `Expected IDs: 36 Found: 36 Missing: 0 Duplicates: 0`.
  - Số dòng checkbox & bằng chứng: `Checkboxes: 36 Evidence lines: 36`.
  - Kiểm tra thứ tự phụ thuộc (`Depends on`): `Topological violations: 0`.
  - Kiểm tra `git status -u -s`: chỉ thay đổi 2 file dự kiến (` M docs/logs/changelog.md`, ` M docs/logs/workload-checklist.md`).

---

## [LOG-004] Tạo docs/logs/workload-checklist.md & Bổ sung Rule Agent Đọc/Ghi Checklist

- **Timestamp:** 2026-12-03 16:58 → 17:00 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `5830aef` (`docs: add Azure Retry Pattern and k6 Retry Workload owned by TV1`)
- **Request:** Tạo `docs/logs/workload-checklist.md` đồng bộ toàn bộ hạng mục Phase 2 và bổ sung quy tắc bắt buộc AI Agent phải đọc và ghi cập nhật checklist vào `AGENTS.md` và `GEMINI.md`.
- **Design Decisions:**
  - Tên file chuẩn `docs/logs/workload-checklist.md`, bao phủ 36 hạng mục Phase 2 từ `docs/phase2-improvements.md` (`C1–C5`, `T1.1–T1.7`, `T2.1–T2.6`, `T3.1–T3.6`, `T4.1–T4.6`, `V1–V6`).
  - Định dạng checkbox `- [ ]` / `- [x]` kèm metadata (`Owner`, `Status`: `TODO`/`IN_PROGRESS`/`DONE`/`BLOCKED`, `LOG-xxx`, `Updated`, dòng con `Evidence`) và bảng `Progress Summary`.
  - Tích hợp quy tắc vào `AGENTS.md` & `GEMINI.md` tại Bước 1 (đọc checklist), Bước 4 (đánh dấu `IN_PROGRESS` nếu thuộc mã việc checklist) và Bước 5 (tick `[x]`/`DONE` + ghi `Evidence` + cập nhật `Progress Summary` sau khi verify).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[NEW]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `AGENTS.md`
  - `[MODIFY]` `GEMINI.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[MODIFY]` `docs/phase2-improvements.md`
- **Summary of Changes:**
  - Tạo `docs/logs/workload-checklist.md` với bảng tổng quan tiến độ (`0 / 36`), quy ước cập nhật bắt buộc cho AI Agent, và 36 hạng mục chi tiết gồm `C1–C5` (Shared Contracts), `T1.1–T1.7` (TV1), `T2.1–T2.6` (TV2), `T3.1–T3.6` (TV3), `T4.1–T4.6` (TV4), `V1–V6` (KPI nghiệm thu Phase 2).
  - Cập nhật `AGENTS.md` (Bước 1, Bước 4, Bước 5) và `GEMINI.md` (Bước 1, Bước 4, Bước 5) bắt buộc đọc `docs/logs/workload-checklist.md` trước khi làm, đánh dấu `IN_PROGRESS` khi bắt đầu và chỉ tick `[x]` / `DONE` kèm `LOG-xxx`, ngày và `Evidence` sau khi chạy verify.
  - Đồng bộ liên kết điều hướng và chỉ mục file (`118` → `119` file, `docs/` `9` → `10` file) trong `docs/logs/codebase-log.md`, `docs/logs/changelog.md` và `docs/phase2-improvements.md`.
- **Verification:**
  - Kiểm tra 36 mã hạng mục trong `docs/logs/workload-checklist.md`: `Checklist IDs -> Checked: 36 Missing: 0`.
  - Kiểm tra quy tắc trong rule files: `AGENTS.md refs: 3 bytes: 6201`; `GEMINI.md refs: 3 bytes: 1187` (`< 24,000` bytes).
  - Kiểm tra đồng bộ tài liệu: `codebase-log has 119 & checklist: True`; `phase2-improvements has checklist: True`.
  - Kiểm tra `git status -u -s`: chỉ thay đổi/tạo 6 file dự kiến (`AGENTS.md`, `GEMINI.md`, `docs/logs/changelog.md`, `docs/logs/codebase-log.md`, `docs/phase2-improvements.md`, `docs/logs/workload-checklist.md`).

---

## [LOG-003] Bổ sung Azure Retry Pattern & k6 Retry Workload vào Kế hoạch Phase 2

- **Timestamp:** 2026-12-03 16:46 → 16:48 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `ce63e5a` (`docs: refine Phase 2 plan for ByteMe infra and rebalance 4-member tasks`)
- **Request:** Bổ sung thiết kế **Retry Pattern** và **k6 Retry Workload** chuẩn [Microsoft Azure Architecture — Retry Pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/retry) vào [docs/phase2-improvements.md](../phase2-improvements.md), giao **TV1** làm chủ sở hữu chính.
- **Design Decisions:**
  - **Phạm vi thực hiện:** Cập nhật tài liệu kế hoạch `docs/phase2-improvements.md` và `docs/logs/changelog.md` (chưa viết code Java).
  - **Kiến trúc Retry 3 tầng chống Nested Retries:** (1) Backend DB Transient Retry (`TransientRetryExecutor` ngoài `@Transactional` cho InnoDB deadlock/lock timeout/Optimistic conflict, `maxAttempts = 3`, `Exponential Backoff + Full Jitter`, `Retry Budget`, JPA/JDBC fail-fast bên dưới); (2) Gatekeeper chỉ retry lỗi kết nối `502`/`504` tối đa `1–2` lần cho `GET` và `POST /api/orders` có `Idempotency-Key`, `Cancel` ngay với `4xx` và không retry `429`/`503`; (3) Client / k6 Retry Workload tôn trọng `Retry-After` + `Exponential Backoff + Full Jitter` + `Retry Budget <= 20%` chống `Retry Storm`. Redis Cache giữ fail-fast fallback về MySQL.
  - **Phân công chủ sở hữu:** Giao **TV1** sở hữu toàn bộ Retry Policy chống Nested Retries, `TransientRetryExecutor` + metrics `byteme.retry.*`, unit/integration tests Retry và kịch bản **k6 Retry Workload** (`T1.2`, `T1.6`, `T1.7`); **TV3** tích hợp vào suite k6 mixed-load; **TV4** áp dụng cấu hình non-nested retry trong `gatekeeper/application.yml`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/phase2-improvements.md`
- **Summary of Changes:**
  - Cập nhật Mục `2.3` và bổ sung Mục `2.6` (Azure Retry Pattern, sơ đồ `flowchart TD`, 3 chiến lược `Cancel`/`Retry immediately`/`Retry after delay`, `TransientRetryExecutor`, logging `WARN`/`ERROR`, metrics `byteme.retry.*`).
  - Cập nhật Mục `5.2` (bước 5: Upstream Retry có điều kiện cho Gatekeeper) và bổ sung Hợp đồng `6.5` (Single-Layer Retry Ownership chống Nested Retries).
  - Cập nhật Phần 7 (`7.1`, `7.2` TV1/TV3/TV4) giao **TV1** sở hữu Retry Policy & k6 Retry Workload (`T1.7`).
  - Bổ sung KPI Retry Workload (`8.1`) và rủi ro Nested Retries & Retry Storm (`8.2`).
- **Verification:**
  - Kiểm tra 15 từ khóa Azure Retry Pattern trong `docs/phase2-improvements.md`: `Checked: 15 Missing: 0`.
  - Kiểm tra tham chiếu Flyway cũ (`V2_1__`, `V2_2__`, `db/migration/`): `0` kết quả.
  - Kiểm tra Mermaid: 4 biểu đồ (`flowchart LR`, `flowchart TD`, `flowchart TD`, `flowchart LR`) hợp lệ.
  - Kiểm tra `git status -u -s`: chỉ thay đổi ` M docs/logs/changelog.md` và ` M docs/phase2-improvements.md`.

---

## [LOG-002] Tinh chỉnh Kế hoạch Phase 2 khớp hạ tầng ByteMe & tái cân bằng 4 thành viên

- **Timestamp:** 2026-12-03 16:29 → 16:32 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `15b4a30` (`docs: sync codebase log, agent rules, and Phase 2 plan for ByteMe`)
- **Request:** Tinh chỉnh [docs/phase2-improvements.md](../phase2-improvements.md) theo phân tích đối chiếu với mã nguồn thực tế ByteMe (`org.example`) qua 4 quyết định đã chốt ở phiên `/grill-me`.
- **Design Decisions:**
  - **Chiến lược Schema (Không thêm Flyway):** Cập nhật trực tiếp `src/main/resources/db/schema.sql` (giữ tương thích 100% với `DatabaseDesignTests`, `compose.yaml`, `kaggle/dataset/schema.sql`) kèm 2 file nâng cấp độc lập `db/upgrades/01_p2_order_concurrency_idempotency.sql` (TV1) và `db/upgrades/02_p2_menu_query_indexes.sql` (TV2).
  - **Hợp đồng `stockQuantity` (Phương án 1):** Giữ nguyên API contract `FoodDto` (không phá `openapi.yaml` hay test Phase 1); tách nội bộ `MenuQueryService` gồm lớp `MenuItemView` (metadata TTL `60s` + jitter, evict `AFTER_COMMIT` theo `MenuChangedEvent`) và lớp `stock` (TTL `2–5s`, evict `AFTER_COMMIT` theo `StockChangedEvent`); `FoodService.reserveStock` luôn khóa và đọc DB thật.
  - **Hạ tầng đồng bộ Docker Compose & Kaggle CPU:** Dùng `Redis 7 + Spring Cloud Gateway (gatekeeper.jar)`; trên Kaggle CPU cài `redis-server` và đóng gói `kaggle/dataset/` gồm 4 file (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`) chạy song song để k6 đo đúng kiến trúc thật.
  - **Tái cân bằng 4 thành viên:** TV1 tập trung lõi Mục 2 (`Pessimistic` + `Lock Ordering` + `Transaction/Retry` + `Idempotency` + 10 test Testcontainers); TV2 làm Mục 3 + hỗ trợ TV1 nhánh đối chiếu Optimistic/Conditional ở Tuần 4; TV3 làm Mục 4 + viết kịch bản k6 mixed-load & báo cáo phân tách `2xx`/`429`/`503`; TV4 làm Mục 5 (`gatekeeper/` + `gatekeeper.jar` + `compose.yaml` + `InternalGatewayFilter`) + đóng gói & vận hành Kaggle k6 + ZAP/BOLA.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/phase2-improvements.md`
- **Summary of Changes:**
  - Cập nhật Phần 2 (`2.5`), Phần 3 (`3.1`, `3.2` + sơ đồ Mermaid), Phần 5 (`5.3` đồng bộ Docker Compose & Kaggle CPU), Phần 6 (`6.1` `schema.sql` + `db/upgrades/`, `6.2` Redis keys tách `meta` & `stock`), và Phần 7 (tái cân bằng checklist `T1.1`–`T4.6`, lộ trình 4 tuần & thứ tự merge) trong `docs/phase2-improvements.md`.
- **Verification:**
  - Kiểm tra 18 từ khóa mới bắt buộc trong `docs/phase2-improvements.md`: `Checked: 18 Missing: 0`.
  - Kiểm tra tham chiếu Flyway cũ (`V2_1__`, `V2_2__`, `db/migration/`): `0` kết quả.
  - Kiểm tra Mermaid: 3 biểu đồ (`flowchart LR`, `flowchart TD`, `flowchart LR`) hợp lệ.
  - Kiểm tra `git status -u -s`: chỉ thay đổi ` M docs/logs/changelog.md` và ` M docs/phase2-improvements.md`.

---

## [LOG-001] Đồng bộ Codebase Log, Agent Rules & Kế hoạch Phase 2 cho ByteMe (`org.example`)

- **Timestamp:** 2026-12-03 15:53 → 15:57 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `be5eb8a` (`phase 2 initial`)
- **Request:** Đồng bộ toàn bộ hệ thống log (`codebase-log.md`, `changelog.md`), quy tắc vận hành Agent (`AGENTS.md`) và viết lại kế hoạch triển khai Phase 2 (`docs/phase2-improvements.md`) cho nhóm 4 thành viên theo đúng codebase mới **ByteMe (`org.example`)** trên `be5eb8a`.
- **Design Decisions:**
  - **Phạm vi cập nhật (A1):** Cập nhật đồng bộ 4 file (`docs/logs/changelog.md`, `docs/logs/codebase-log.md`, `AGENTS.md` Phần 3, và `docs/phase2-improvements.md`).
  - **Phạm vi log (A2):** Bao phủ toàn bộ `src/main` (74 file), `src/test` (14 file), 6 file cấu hình build/deploy gốc (`pom.xml`, `Dockerfile`, `compose.yaml`, `.env.example`, `.gitignore`, `.dockerignore`), kèm tổng hợp `scripts/` (4), `kaggle/` (5), `zap/` (6) và `docs/` (9). Tuyệt đối không đọc/lưu `.env`, `.local/private.pem`, `.local/docker-keys/`.
  - **Lịch sử Changelog (A3):** Reset sạch từ đầu, lấy baseline `be5eb8a` (`ByteMe / org.example`) làm `LOG-001`.
  - **Phân công 4 thành viên Phase 2:** Ánh xạ 1-1 với Mục 2–5 trong `docs/design-pattern-research.md`: TV1 (Mục 2 — Đặt hàng đúng khi đông người), TV2 (Mục 3 — Thực đơn tải nhanh hơn: Cache-Aside & Logical CQRS), TV3 (Mục 4 — Bảo vệ đăng nhập: Bulkhead Decorator, Rate Limiting & Load Shedding `503 AUTH_BUSY`), TV4 (Mục 5 + k6 Kaggle — Gatekeeper container riêng & benchmark đối chiếu Phase 1).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[MODIFY]` `AGENTS.md`
  - `[MODIFY]` `docs/phase2-improvements.md`
- **Summary of Changes:**
  - Viết lại `docs/logs/codebase-log.md` mô tả đầy đủ kiến trúc **ByteMe (`org.example`)**, tech stack (`Spring Boot 3.5.16`, `MySQL 8.4`, JWT `RS256`, `ArchUnit`, `Testcontainers`), 7 bảng `schema.sql`, 11 entity/enum, 7 repository, 20 DTO records, 11 service, 18 Use Cases (UC01–UC18), 14 test files, `scripts/`, `kaggle/`, `zap/`, và chỉ mục 118 file.
  - Reset `docs/logs/changelog.md` lấy `be5eb8a` làm `LOG-001`.
  - Đồng bộ Phần 3 của `AGENTS.md` theo đúng các ràng buộc của ByteMe (khóa RSA `.local/`, 5 luật `ArchitectureTest`, `ddl-auto: none` + `schema.sql`, `@Transactional` nguyên tử, `./mvnw test`).
  - Viết lại `docs/phase2-improvements.md` bám sát `docs/design-pattern-research.md` và mốc k6 Phase 1 (`P95 = 8,56s`, `P99 = 10,02s`, `~99 RPS`), phân công chi tiết cho 4 thành viên theo Mục 2, 3, 4, 5.
- **Verification:**
  - Độ phủ file trong `docs/logs/codebase-log.md`: `Expected: 118 Missing: 0`.
  - Từ khóa/hạng mục bắt buộc trong `docs/phase2-improvements.md`: `Checked: 24 Missing: 0`.
  - Kiểm tra tham chiếu cũ `com.test.ktpm` trên 4 file: `0` kết quả.
  - Dung lượng rule files: `AGENTS.md` = `5,179` bytes; `GEMINI.md` = `949` bytes (< 24,000 bytes).
  - `git status -u -s`: chỉ thay đổi 4 file dự kiến (` M AGENTS.md`, ` M docs/logs/changelog.md`, ` M docs/logs/codebase-log.md`, ` M docs/phase2-improvements.md`). Không đọc/lưu `.env` hay `.local/*.pem`.
