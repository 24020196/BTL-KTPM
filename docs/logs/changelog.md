# Nhật ký Thay đổi (Changelog) — Dự án ByteMe (KTPM)

> [← Quay lại README chính](../../README.md) | [Xem Bản đồ Mã nguồn (`codebase-log.md`)](./codebase-log.md)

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
