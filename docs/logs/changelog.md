# Nhật ký Thay đổi (Changelog) — Dự án ByteMe (KTPM)

> [← Quay lại README chính](../../README.md) | [Xem Bản đồ Mã nguồn (`codebase-log.md`)](./codebase-log.md) | [Xem Workload Checklist (`workload-checklist.md`)](./workload-checklist.md)
> **Log riêng theo thành viên:** [TV1](./tv1/changelog.md) | [TV2](./tv2/changelog.md) | [TV3](./tv3/changelog.md) | [TV4](./tv4/changelog.md)

> [!IMPORTANT]
> **Đóng băng trên nhánh cá nhân / PR từ sau `LOG-023`:** Để tránh xung đột merge GitHub, các thành viên **KHÔNG** chỉnh sửa file tổng này trên nhánh feature/PR. Hãy ghi entry mới (`LOG-TV{x}-001`, ...) vào `docs/logs/tv{x}/changelog.md` của riêng mình. File tổng chỉ được tổng hợp lại khi chốt giai đoạn trên nhánh chính theo lệnh tường minh.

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

## [LOG-026] Phân vùng Log theo Thành viên (`docs/logs/tv1..4/`) & Cập nhật Rule Chống Xung đột Merge GitHub

- **Timestamp:** 2026-12-08 15:05 → 15:10 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `f0264f0` (nhánh `lam`, trên working tree có sẵn cập nhật `LOG-021`, `LOG-022`)
- **Request:** Sửa quy tắc vận hành để mỗi thành viên (`TV1`–`TV4`) chỉ ghi vào bộ log riêng của mình (`docs/logs/tv{x}/`) nhằm triệt tiêu xung đột merge trên GitHub.
- **Design Decisions:**
  - Tách cả 3 loại log vào 4 thư mục riêng (`docs/logs/tv1/`, `docs/logs/tv2/`, `docs/logs/tv3/`, `docs/logs/tv4/`), mỗi thư mục gồm `changelog.md`, `workload-checklist.md`, `codebase-log.md` (dạng delta).
  - Quy ước mã log chống trùng ID: `LOG-TV1-001`, `LOG-TV2-001`, `LOG-TV3-001`, `LOG-TV4-001`.
  - Đóng băng 3 file log tổng tại `docs/logs/` làm mốc nền lịch sử từ sau `LOG-023` trên mọi nhánh cá nhân/PR; chỉ tổng hợp lại khi chốt giai đoạn trên nhánh chính theo lệnh tường minh.
  - Nhận diện `TVx` tự động qua tên nhánh git (`tv1`..`tv4`) hoặc `Owner` mã việc; nếu chưa rõ (ví dụ nhánh tên cá nhân) bắt buộc hỏi xác nhận ở Bước 2 (`Grill-Me`); **CẤM** ghi ngoài `docs/logs/tv{x}/` trên nhánh PR.
- **Planned / Changed Files:**
  - `[MODIFY]` `AGENTS.md`
  - `[MODIFY]` `GEMINI.md`
  - `[MODIFY]` `docs/phase2-improvements.md`
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[NEW]` `docs/logs/tv1/{changelog.md,workload-checklist.md,codebase-log.md}`
  - `[NEW]` `docs/logs/tv2/{changelog.md,workload-checklist.md,codebase-log.md}`
  - `[NEW]` `docs/logs/tv3/{changelog.md,workload-checklist.md,codebase-log.md}`
  - `[NEW]` `docs/logs/tv4/{changelog.md,workload-checklist.md,codebase-log.md}`
- **Summary of Changes:**
  - Cập nhật `AGENTS.md`, `GEMINI.md` và `docs/phase2-improvements.md` (Mục `7.3`) với quy tắc phân vùng log `docs/logs/tv{x}/` (`LOG-TV{x}-nnn`), cơ chế nhận diện `TVx` tại Bước 2 và lệnh cấm sửa 3 file log tổng hay thư mục `tv{y}` khác trên nhánh PR.
  - Gắn banner đóng băng và liên kết điều hướng nhanh trên `docs/logs/{changelog,workload-checklist,codebase-log}.md` (và bổ sung 12 file mới vào Quick File Index Mục `10`/`11`/`11.5` của `codebase-log.md`).
  - Khởi tạo đủ 12 file trong `docs/logs/tv1..4/`, trích nguyên trạng 38 mã việc đơn chủ sở hữu vào 4 file `workload-checklist.md` riêng.
- **Verification:**
  - Script PowerShell kiểm chứng: `MemberFilesCount: 12/12`; `Master: Checkboxes=43 | Checked=25 | Unchecked=18 | TopoViolations=0`; `TotalMemberItems: 38 | Checked: 20 | Unchecked: 18 | MissingFromMaster: 0 | ExtraNotInMaster: 0 | Duplicates: 0 | CrossOwnerViolations: 0`; `PerMemberCounts: TV1=11(6), TV2=10(5), TV3=10(5), TV4=7(4)`.
  - `Select-String` xác nhận `docs/logs/tv` / `LOG-TV` hiện diện đồng bộ trong `AGENTS.md`, `GEMINI.md` và `docs/phase2-improvements.md`.
  - `git status -u -s` & `git diff --stat`: chỉ gồm 6 file sửa + 12 file mới dưới `docs/logs/tv1..4/` (`HELP.md` untracked có sẵn giữ nguyên).

---

## [LOG-025] Chuẩn hóa phân công đơn chủ sở hữu (`1 Bước = 1 TV`, `1 Việc = 1 TV`) cho Giai đoạn 4 (`Bước 4A`–`4D`) & Giai đoạn 5 (`Bước 5A`–`5F`)

- **Timestamp:** 2026-12-08 14:55 → 14:57 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `f0264f0` (nhánh `lam`, trên working tree có sẵn cập nhật `LOG-021`)
- **Request:** Cập nhật phân công để mỗi bước và mỗi phần việc từ Giai đoạn 4–5 chỉ do đúng 1 thành viên phụ trách (`Bước 4A` → `TV2`, `Bước 5F` → `TV1`), giữ nguyên lịch sử 5 mục Shared Contracts `C1`–`C5` đã `DONE`.
- **Design Decisions:**
  - Tổ chức Giai đoạn 4 thành 4 bước tuần tự `Bước 4A`–`4D` (`TV2 → TV1 → TV3 → TV4`) và Giai đoạn 5 thành 6 bước tuần tự `Bước 5A`–`5F` (`TV3 → TV1 → TV2 → TV3 → TV4 → TV1`).
  - Giữ nguyên mã việc gốc `T4.5`, `T4.6` (chuyển `Owner` sang `TV2` tại `Bước 4A` cùng `V2`); chuyển `T1.6`, `V5`, `E7` về `TV1`; chuyển `V1`, `E1` về `TV3`; giữ `V6`, `E5`, `E6` cho `TV4`. Tổng việc còn lại (`18` việc từ GD3–GD5): `TV1: 5`, `TV2: 5`, `TV3: 5`, `TV4: 3`.
  - Giữ nguyên tuyệt đối trạng thái, `LOG`, ngày cập nhật, `Evidence` và số đếm tổng (`25 / 43`, `58%`); không sửa `AGENTS.md` hay `docs/logs/codebase-log.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/phase2-improvements.md`
- **Summary of Changes:**
  - Cập nhật `docs/logs/workload-checklist.md`: tổ chức Giai đoạn 4 thành `Bước 4A`–`4D` (`TV2 → TV1 → TV3 → TV4`) và Giai đoạn 5 thành `Bước 5A`–`5F` (`TV3 → TV1 → TV2 → TV3 → TV4 → TV1`), bổ sung ghi chú phân công đơn chủ sở hữu dưới bảng *Theo Nhóm / Thành viên*.
  - Đồng bộ `docs/phase2-improvements.md`: cập nhật đoạn mở đầu và bảng Mục `8.2` khớp `5A`–`5F` và `Owner` đơn (`E1`=`TV3`, `E2`=`TV1`, `E3`=`TV2`, `E4`=`TV3`, `E5`=`TV4`, `E6`=`TV4`, `E7`=`TV1`).
- **Verification:**
  - Script PowerShell kiểm tra `docs/logs/workload-checklist.md` (bỏ khối ví dụ Markdown): `Checkboxes: 43 | Checked: 25 | Unchecked: 18 | Missing: 0 | Duplicates: 0 | Step4Headers: 4 | Step5Headers: 6 | TopoViolations: 0 | SingleOwnerChecked: 38 | MultiOwnerViolations: 0 | StepOwnerMismatches: 0 | UnfinishedByOwner: TV1=5, TV2=5, TV3=5, TV4=3`.
  - `Select-String` trên `docs/phase2-improvements.md` Mục `8.2`: 7/7 dòng `E1`–`E7` khớp chính xác `Bước tuần tự` (`5A`–`5F`) và `Owner`.
  - `git status -u -s` & `git diff --stat`: chỉ gồm 4 file tài liệu đã sửa từ `LOG-021` + `LOG-022` (`AGENTS.md`, `docs/logs/changelog.md`, `docs/logs/workload-checklist.md`, `docs/phase2-improvements.md`; `HELP.md` untracked có sẵn giữ nguyên).

---

## [LOG-024] Triển khai Phương án B: Chia bước tuần tự Giai đoạn 4 (`Bước 4A`–`4C`) & Bổ sung Giai đoạn 5 Thí nghiệm So sánh Trước/Sau & Ablation (`E1`–`E7`)

- **Timestamp:** 2026-12-08 14:44 → 14:47 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `f0264f0` (nhánh `lam`)
- **Request:** Thực hiện Phương án B: giữ nguyên 36 hạng mục gốc (`C1`–`C5`, `T1.1`–`T4.6`, `V1`–`V6`), tái cấu trúc Giai đoạn 4 thành các bước tuần tự (`Bước 4A`–`4C`), bổ sung Giai đoạn 5 gồm 7 hạng mục thí nghiệm so sánh Trước/Sau & Ablation (`E1`–`E7`, chia thành `Bước 5A`–`5E`), đồng bộ `docs/phase2-improvements.md` và `AGENTS.md`.
- **Design Decisions:**
  - Chỉ cập nhật 4 file tài liệu quy trình/kế hoạch (`docs/logs/changelog.md`, `docs/logs/workload-checklist.md`, `docs/phase2-improvements.md`, `AGENTS.md`); không sửa mã nguồn Java hay cấu hình nên không cần sửa `docs/logs/codebase-log.md`.
  - Chia tuần tự theo thứ tự phụ thuộc cho cả Giai đoạn 4 (`Bước 4A`: `T1.6` → `Bước 4B`: `T4.5`, `T4.6` → `Bước 4C`: `V1`–`V6`) và Giai đoạn 5 (`Bước 5A`: `E1` → `Bước 5B`: `E2` → `Bước 5C`: `E3`, `E4` → `Bước 5D`: `E5`, `E6` → `Bước 5E`: `E7`), giữ nguyên 100% trạng thái, `LOG`, ngày cập nhật và `Evidence` của 36 hạng mục gốc.
  - Bộ 7 mã việc `E1`–`E7` nâng tổng số hạng mục toàn Phase 2 từ `36` lên `43` (`25 / 43 = 58%`).
  - Trong bảng *Theo Nhóm / Thành viên* của `workload-checklist.md`, tách 1 dòng riêng `Thí nghiệm So sánh & Báo cáo (Giai đoạn 5)` (`E1`–`E7`, tương tự `V1`–`V6`), vẫn ghi rõ `Owner` từng thành viên (`TV1`–`TV4`) trên mỗi mục.
  - Đầu ra của Giai đoạn 5 chuẩn hóa tại `kaggle/results/comparison/` (dữ liệu thô/biểu đồ) và `docs/phase2-comparison-report.md` (báo cáo so sánh tổng hợp).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/phase2-improvements.md`
  - `[MODIFY]` `AGENTS.md`
- **Summary of Changes:**
  - Cập nhật `docs/logs/workload-checklist.md`: giữ nguyên 36 mã việc gốc, chia Giai đoạn 4 thành `Bước 4A`–`4C`, bổ sung Giai đoạn 5 (`Bước 5A`–`5E`, `E1`–`E7`), cập nhật 2 bảng `Progress Summary` (`25 / 43`, `58%`) và thêm dòng `Thí nghiệm So sánh & Báo cáo (Giai đoạn 5)`.
  - Đồng bộ `docs/phase2-improvements.md`: cập nhật Mục lục, Phần 7 & Mục `7.3` sang lộ trình 5 Tuần (5 Giai đoạn) kèm node `W5` trong sơ đồ Mermaid; bổ sung Mục `8.2. Ma trận Thí nghiệm So sánh Trước/Sau & Ablation (Giai đoạn 5 — E1–E7)` và đổi `8.2. Quản trị Rủi ro Kỹ thuật` thành `8.3`.
  - Đồng bộ `AGENTS.md`: thêm `E1–E7` vào danh sách mã việc bắt buộc cập nhật ở Bước 4 (`Pre-Execution Log`).
- **Verification:**
  - Script PowerShell kiểm tra `docs/logs/workload-checklist.md` (bỏ khối ví dụ Markdown): `Checkboxes: 43 | Checked: 25 | Unchecked: 18 | Missing: 0 | Duplicates: 0 | Step4Headers: 3 | Step5Headers: 5 | TopoViolations: 0`.
  - Kiểm tra đồng bộ `Select-String` (`E1–E7`, `kaggle/results/comparison/`, `docs/phase2-comparison-report.md`, `25 / 43`): khớp trên cả 3 file `workload-checklist.md`, `phase2-improvements.md`, `AGENTS.md`.
  - `git status -u -s` & `git diff --stat`: chỉ thay đổi đúng 4 file tài liệu (`AGENTS.md`, `docs/logs/changelog.md`, `docs/logs/workload-checklist.md`, `docs/phase2-improvements.md`; `HELP.md` untracked có sẵn không bị đụng vào).

## [LOG-023] Bước 3C — Track TV3: Kiểm thử `AuthResilienceTest`, kịch bản `k6-mixed-load.js` & khung báo cáo tách `2xx`/`429`/`503`/retry (`T3.6`)

- **Timestamp:** 2026-12-07 00:37 → 00:48 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `b6d9de0` (nhánh `feat/tv3-auth-bulkhead-k6`)
- **Request:** Thực hiện Bước 3C — Track TV3 (`T3.6`) trong `docs/logs/workload-checklist.md`, chia làm 2 commit.
- **Design Decisions:**
  - Chia 2 commit: Commit 1 (`65b1b7c`) cho `AuthResilienceTest.java` (verified trên Testcontainers MySQL 8.4 + Tomcat thật `RANDOM_PORT`); Commit 2 cho `kaggle/script/k6-mixed-load.js`, `kaggle/script/k6-report-template.md`, `kaggle/script/README.md` và đồng bộ 3 file log (`LOG-023`).
  - `AuthResilienceTest` dùng `@SpringBootTest(webEnvironment = RANDOM_PORT)` + `HttpClient` thật + MySQL `8.4` Testcontainers, cấu hình ngưỡng bulkhead nhỏ (`max-concurrent=2`, `auth-max-in-flight=4`) và ký HMAC `X-Real-Client-Ip` để tách rạch ròi kịch bản bão hòa `503 AUTH_BUSY` với kịch bản quota `429` mà không flaky.
  - `kaggle/script/k6-mixed-load.js` import trực tiếp helper Azure Retry từ `kaggle/script/k6-retry-workload.js` của TV1 (`T1.7`), hỗ trợ `PROFILE=smoke|full` (50→200→500 VUs), xuất báo cáo phân tách `2xx` / `409` / `429` / `503 AUTH_BUSY` / `5xx`, độ trễ `menu_read` / `valid_requests` (`P50`/`P95`/`P99`) và tỷ lệ retry (`V1`, `V4`, `V5`).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[NEW]` `src/test/java/org/example/AuthResilienceTest.java`
  - `[NEW]` `kaggle/script/k6-mixed-load.js`
  - `[NEW]` `kaggle/script/k6-report-template.md`
  - `[MODIFY]` `kaggle/script/README.md`
- **Summary of Changes:**
  - **Commit 1 (`65b1b7c`):** Tạo `src/test/java/org/example/AuthResilienceTest.java` (3 bài test E2E trên Tomcat thật + Testcontainers MySQL `8.4`: flood `POST /api/auth/token` & `POST /api/auth/register` song song với `GET /api/foods` chứng minh `GET /api/foods` `100% 200 OK`, auth cắt tải `503 AUTH_BUSY` có `Retry-After` + `no-store`, `0` rò rỉ permit qua `/actuator/metrics/auth.bcrypt.active` & `auth.load_shedding.active`, phục hồi `200 OK` sau flood, và tách biệt `429 LOGIN_RATE_LIMITED`/`REGISTER_RATE_LIMITED` + `auth.rate_limit.429`).
  - **Commit 2:** Tạo `kaggle/script/k6-mixed-load.js` tích hợp `kaggle/script/k6-retry-workload.js` với 6 scenarios (`menu_read`, `menu_search`, `checkout_contention`, `idempotent_replay`, `auth_flood`, `non_retryable_4xx`) hỗ trợ `PROFILE=smoke|full` và `buildMixedLoadReport`/`handleSummary` xuất bảng Markdown + JSON tách `2xx`/`409`/`429`/`503`/`5xx` & tỷ lệ retry; tạo `kaggle/script/k6-report-template.md` và cập nhật `kaggle/script/README.md`; chốt `T3.6` (`DONE`) và đóng **Gate 3 → 4 (`5 / 5`)**.
- **Verification:**
  - ES module syntax check (`Get-Content -Raw -Encoding UTF8 kaggle/script/k6-mixed-load.js | node --input-type=module --check` trên Node `v24.13.0`): `SYNTAX_OK` (exit code `0`).
  - Dry-run import `k6-mixed-load.js` + `handleSummary` trên Node `v24.13.0`: `REPORT_DRY_RUN_OK` (6 scenarios đầy đủ, tách rõ `2xx`/`409`/`429`/`503`/`5xx` và kiểm tra cờ KPI `V1`/`V4`/`V5`).
  - Full backend suite (`.\mvnw.cmd test` trên Docker `29.8.0`, Testcontainers MySQL `8.4` & Redis `7-alpine`): **`Tests run: 168, Failures: 0, Errors: 0, Skipped: 0`** — gồm `AuthResilienceTest` (`3/3`), `ArchitectureTest` (`5/5`), `DatabaseDesignTests` (`12/12`), `OrderConcurrencyTest` (`10/10`), `RetryPolicyTest` (`8/8`), `AuthIntegrationTest` (`9/9`), `MenuCacheAndQueryTest` (`5/5`), `GatewayBypassIntegrationTest` (`1/1`), `RedisRateLimitIntegrationTest` (`1/1`).
  - Full gatekeeper suite (`.\mvnw.cmd -f gatekeeper/pom.xml test`): **`Tests run: 7, Failures: 0, Errors: 0, Skipped: 0`**.

---

## [LOG-022] Đếm hit/miss cache thực đơn bằng Micrometer (phục vụ `V2`)

- **Timestamp:** 2026-12-06
- **Status:** `DONE`
- **Baseline Commit:** `6fe7d61` (nhánh `feat/tv2-cache-hit-metrics`)
- **Request:** TV2 duyệt kế hoạch đếm hit/miss để đo hit ratio `>= 80%` của `V2` trên Kaggle.
- **Design Decisions:** Counter `byteme.menu.cache` với tag `kind` (`meta_list`, `meta_detail`, `stock_all`, `stock_one`) và `result` (`hit`, `miss`, `error`), đếm trong `RedisMenuCacheAdapter`. `MeterRegistry` tùy chọn, giữ constructor cũ. Không đếm khi cache tắt (`NoOp`). Không sửa `MenuQueryService`, `MenuCachePort`, hợp đồng `C2`.
- **Planned / Changed Files:** `[MODIFY]` `RedisMenuCacheAdapter.java`, `RedisCacheConfiguration.java`, `MenuCacheAndQueryTest.java`, `RedisCacheConfigurationTest.java`, `docs/logs/changelog.md`, `docs/phase2-comparison-plan.md`.
- **Summary of Changes:** `RedisMenuCacheAdapter` đếm `byteme.menu.cache{kind,result}`; chỉ tính `hit` sau khi đọc và giải mã thành công, lỗi Redis hoặc không đọc được version tính `error`. `RedisCacheConfiguration` truyền `MeterRegistry` (tùy chọn). Thêm phụ lục cách đo hit ratio vào `docs/phase2-comparison-plan.md`. Không đổi hành vi đọc cache.
- **Verification:** `./mvnw test` pass `165/165` (163 cũ + 2 test mới ở `RedisCacheConfigurationTest`), gồm `ArchitectureTest` `5/5`; `MenuCacheAndQueryTest` kiểm tra lần đọc đầu có 3 `miss`, lần hai có 3 `hit` và 0 `miss`. Chưa đo trên Kaggle nên chưa có hit ratio thật.

---

## [LOG-021] Kế hoạch thí nghiệm đối chiếu khóa — phần chuẩn bị của TV2 (`T2.6`)

- **Timestamp:** 2026-12-06
- **Status:** `DONE`
- **Baseline Commit:** `73803ad` (nhánh `feat/tv2-comparison-baseline-plan`)
- **Request:** TV2 chọn phương án A cho phần còn lại của `T2.6`: chỉ chuẩn bị ở phạm vi của mình, không sửa code của TV1.
- **Design Decisions:** Chỉ viết kế hoạch thí nghiệm (`docs/phase2-comparison-plan.md`) và chạy lại test toàn bộ để có mốc. Không sửa `FoodService`, `OrderService`, entity `Food`/`Order` (thuộc TV1); việc sửa code để dành cho `T1.6` ở Tuần 4 sau khi chốt với TV1.
- **Planned / Changed Files:** `[NEW]` `docs/phase2-comparison-plan.md`; `[MODIFY]` `docs/logs/changelog.md`, `docs/logs/workload-checklist.md`.
- **Summary of Changes:** Viết `docs/phase2-comparison-plan.md`: ba chiến lược (khóa bi quan làm mốc, Optimistic `@Version`, Atomic Conditional Update), điều kiện so sánh công bằng, hai tầng kiểm chứng (Testcontainers rồi Kaggle), chỉ số, rủi ro và các việc cần chốt với TV1. Đánh dấu `T2.6` DONE; `T1.6` giữ nguyên TODO.
- **Verification:** `./mvnw test` (Docker bật) trên `73803ad`: `Tests run: 163, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` (gồm `ArchitectureTest`). Một lượt chạy trước đó lỗi vì Docker đang tắt (9 lỗi môi trường), không tính. Không sửa code `src/`; chưa đo tải.

---

## [LOG-020] Bước 3A — Track TV1: Triển khai `TransientRetryExecutor`, `OrderConcurrencyTest` (10 kịch bản) & `k6 Retry Workload` (`T1.5`, `T1.7`)

- **Timestamp:** 2026-12-06 17:31 → 17:50 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `3223568` (nhánh `lam`, trên working tree có sẵn cập nhật `LOG-018`, `LOG-019`)
- **Request:** Tiến hành Bước 3A (Track TV1): cài đặt `TransientRetryExecutor` chuẩn Azure ngoài `@Transactional` + nối các endpoint ghi có khóa DB, viết `RetryPolicyTest.java`, viết đủ 10 kịch bản đồng thời `OrderConcurrencyTest.java` trên Testcontainers MySQL 8.4 và viết kịch bản `k6 Retry Workload` (`kaggle/script/k6-retry-workload.js`).
- **Design Decisions:**
  - `TransientRetryExecutor` đặt tại `org.example.platform.resilience`, tiêm qua `ObjectProvider` vào `OrderController`, `CartController` và `FoodController` (ngoài `@Transactional`) để giữ sạch `ArchitectureTest` và toàn bộ `@WebMvcTest`.
  - Anti-Nested-Retry Guard bằng `TransactionSynchronizationManager.isActualTransactionActive()` + `ThreadLocal<Boolean>`; Retry Budget dùng cửa sổ trượt (`retryBudgetRatio = 0.20` kết hợp sàn `minRetriesPerWindow = 10` trên cửa sổ `10000ms`), Cancel ngay `4xx` nghiệp vụ, Exponential Backoff + Full Jitter (`50ms..500ms`), Micrometer metrics `byteme.retry.*` (`attempts`, `succeeded`, `exhausted`, `budget_rejected`).
  - `GlobalErrors` mở rộng handler `409 CONCURRENT_UPDATE` sang `ConcurrencyFailureException` (bao gồm cả Pessimistic lẫn Optimistic khi cạn retry).
  - `CartService.addToCart` khóa `User → Cart` ngay đầu method (`userRepository.findByIdForUpdate(userId)` trước `cartRepository.findByUserIdForUpdate(userId)`, không đọc non-locking `findByUserId` trước đó) để vừa tránh gap-lock deadlock khi tạo giỏ mới, vừa không cố định snapshot `REPEATABLE READ` cũ cho lần lazy-load `cart.getItems()`.
  - Viết `OrderConcurrencyTest.java` (10 kịch bản Testcontainers MySQL 8.4), `RetryPolicyTest.java` (8 bài test) và `kaggle/script/k6-retry-workload.js` (ES module export helper tái sử dụng cho TV3 ở `T3.6`).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[MODIFY]` `src/main/java/org/example/platform/resilience/RetryPolicyProperties.java`
  - `[NEW]` `src/main/java/org/example/platform/resilience/TransientRetryExecutor.java`
  - `[MODIFY]` `src/main/resources/application.yml`
  - `[MODIFY]` `src/main/java/org/example/common/GlobalErrors.java`
  - `[MODIFY]` `src/main/java/org/example/controller/OrderController.java`
  - `[MODIFY]` `src/main/java/org/example/controller/CartController.java`
  - `[MODIFY]` `src/main/java/org/example/controller/FoodController.java`
  - `[MODIFY]` `src/main/java/org/example/service/CartService.java`
  - `[NEW]` `src/test/java/org/example/RetryPolicyTest.java`
  - `[NEW]` `src/test/java/org/example/OrderConcurrencyTest.java`
  - `[NEW]` `kaggle/script/k6-retry-workload.js`
- **Summary of Changes:**
  - Cài `TransientRetryExecutor` + mở rộng `RetryPolicyProperties`/`application.yml` (`budget-window-ms: 10000`, `min-retries-per-window: 10`) và gắn vào `OrderController`, `CartController`, `FoodController` ngoài `@Transactional`.
  - Mở rộng `GlobalErrors` sang `ConcurrencyFailureException` → `409 CONCURRENT_UPDATE` và sửa `CartService.addToCart` giữ lock ordering `User → Cart` không stale snapshot trên `REPEATABLE READ`.
  - Hoàn thiện `OrderConcurrencyTest.java` (10/10 kịch bản Mục 8.1), `RetryPolicyTest.java` (8/8 bài test unit + MockMvc + Gatekeeper contract `6.5`) và `kaggle/script/k6-retry-workload.js` (export helper + 4 scenario + KPI `V5`).
- **Verification:**
  - ES module syntax check (`Get-Content -Raw -Encoding UTF8 kaggle/script/k6-retry-workload.js | node --input-type=module --check` trên Node `v24.21.0`): exit code `0`.
  - Full backend suite (`.\mvnw.cmd test` trên Docker Engine `29.8.1` Testcontainers): **`Tests run: 163, Failures: 0, Errors: 0, Skipped: 0`** — gồm `OrderConcurrencyTest` (`10/10`), `RetryPolicyTest` (`8/8`), `ArchitectureTest` (`5/5`), `DatabaseDesignTests` (`12/12`), `OrderIntegrationTest` (`17/17`), `OrderWebTest` (`11/11`), `FoodCartSecurityTest` (`10/10`), `AuthIntegrationTest` (`9/9`), `MenuCacheAndQueryTest` (`5/5`), `GatewayBypassIntegrationTest` (`1/1`).
  - Full gatekeeper suite (`.\mvnw.cmd -f gatekeeper/pom.xml test`): **`Tests run: 7, Failures: 0, Errors: 0, Skipped: 0`**.

---

## [LOG-019] Tái cấu trúc Giai đoạn 3 (`workload-checklist.md`) thành `Bước 3A` → `Bước 3D` theo Track

- **Timestamp:** 2026-12-06 17:23 → 17:24 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `3223568` (nhánh `lam`, trên working tree có sẵn cập nhật `LOG-018`)
- **Request:** Tách Giai đoạn 3 — Tuần 3 trong `docs/logs/workload-checklist.md` thành các bước phụ (`Bước 3A`–`3D`) đồng bộ cấu trúc với Giai đoạn 2 (`Bước 2A`–`2D`) và cập nhật tiêu đề/nhãn bảng `Progress Summary` tương ứng.
- **Design Decisions:**
  - Chia Giai đoạn 3 thành 4 bước theo Track thành viên & thứ tự phụ thuộc `TV1 → TV2 → TV3 → TV4`: `Bước 3A` (TV1: `T1.5`, `T1.7`), `Bước 3B` (TV2: `T2.6`), `Bước 3C` (TV3: `T3.6`), `Bước 3D` (TV4: `T4.4`), giữ nguyên quy ước tên nhánh của Tuần 2.
  - Đồng bộ tiêu đề mục Giai đoạn 3, khung Gate 3 → 4 và nhãn dòng trong bảng `Progress Summary`.
  - Giữ nguyên tuyệt đối toàn bộ 36 mã việc, trạng thái (`DONE`/`IN_PROGRESS`/`TODO`), `LOG-xxx`, ngày cập nhật và `Evidence`; không thay đổi mã nguồn/cấu hình và không cần cập nhật `docs/logs/codebase-log.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
- **Summary of Changes:**
  - Cập nhật nhãn dòng Giai đoạn 3 trong bảng `Progress Summary` của `docs/logs/workload-checklist.md` thành `Giai đoạn 3 — Tuần 3: Tích hợp, Retry & Kiểm thử (TV1 → TV2 → TV3 → TV4)`, giữ nguyên phạm vi (`T1.5`, `T1.7`, `T2.6`, `T3.6`, `T4.4`) và tiến độ `1 / 5` (`20%`).
  - Cập nhật tiêu đề mục Giai đoạn 3, khung **Cổng chuyển pha (Gate 3 → 4)** và tổ chức lại 5 mục Tuần 3 thành 4 tiểu mục: `Bước 3A` (TV1: `T1.5`, `T1.7`), `Bước 3B` (TV2: `T2.6`), `Bước 3C` (TV3: `T3.6`), `Bước 3D` (TV4: `T4.4`), giữ nguyên toàn bộ trạng thái và `Evidence`.
- **Verification:**
  - Script PowerShell kiểm tra `docs/logs/workload-checklist.md` (bỏ qua khối ví dụ Markdown): `Checkboxes: 36 | Checked: 23 | Unchecked: 13 | Missing: 0 | Duplicates: 0 | Step3Headers: 4 | TopoViolations: 0`.
  - `git status -u -s`: chỉ có `docs/logs/changelog.md`, `docs/logs/codebase-log.md` (từ `LOG-018`), `docs/logs/workload-checklist.md` và `HELP.md` untracked có sẵn.

---

## [LOG-018] Nghiệm thu `Gate 2 → 3` trên Docker — Full Testcontainers Suite (Backend + Gatekeeper) & Smoke Test Docker Compose 4 Container

- **Timestamp:** 2026-12-06 16:50 → 17:19 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `3223568` (nhánh `lam`)
- **Request:** Nghiệm thu `Gate 2 → 3` với Docker Engine `29.8.1`: chạy full `.\mvnw.cmd test`, full `.\mvnw.cmd -f gatekeeper/pom.xml test` và smoke test `docker compose up --build` (4 container cô lập `internal-net`) để xác minh nốt 2 bài test Testcontainers của TV4 (`GatewayBypassIntegrationTest`, `GatekeeperRedisRateLimitIntegrationTest`).
- **Design Decisions:**
  - Không chỉnh sửa mã nguồn nghiệp vụ; chỉ chạy kiểm chứng toàn phần trên Docker thật và đồng bộ bằng chứng vào log.
  - Chuẩn bị khóa RSA local trong `.local/` + `.local/docker-keys/` (tạo bằng OpenSSL + `scripts/prepare-docker-keys.py` do Python hệ thống chưa cài `cryptography`; `.local/` được gitignore, tuyệt đối không đọc/in nội dung khóa).
  - Sau khi `docker compose up -d --build --wait` pass smoke test, dọn sạch stack bằng `docker compose down -v --remove-orphans`.
  - Đồng bộ mô tả dòng `compose.yaml` trong bảng Quick File Index mục `11.1` của `docs/logs/codebase-log.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
- **Summary of Changes:**
  - Xác minh toàn bộ test Testcontainers còn chờ ở `LOG-017` trên Docker Engine `29.8.1` (`GatewayBypassIntegrationTest`, `GatekeeperRedisRateLimitIntegrationTest`) cùng toàn bộ suite backend & gatekeeper.
  - Smoke test thành công stack 4 container `compose.yaml` (`mysql`, `redis`, `byteme-backend`, `byteme-gatekeeper`).
  - Cập nhật bằng chứng `LOG-018` cho `T4.2`, `T4.3`, `T4.4` trong `docs/logs/workload-checklist.md` và đồng bộ dòng `compose.yaml` trong `docs/logs/codebase-log.md`.
- **Verification:**
  - Full backend suite (`.\mvnw.cmd test` trên Docker Testcontainers): **`Tests run: 145, Failures: 0, Errors: 0, Skipped: 0`** (`AdaptersTest` 2, `ArchitectureTest` 5, `AuthIntegrationTest` 9, `AuthWebAndServiceTest` 10, `BulkheadPasswordHasherTest` 3, `DatabaseDesignTests` 12, `FoodCartSecurityTest` 10, `FoodServiceTest` 11, `GatewayBypassIntegrationTest` 1, `GatewayBypassWebTest` 1, `InternalGatewayFilterTest` 4, `LoadSheddingFilterTest` 3, `LoginIpFilterTest` 3, `MenuCacheAndQueryTest` 5, `MenuCacheInvalidationTest` 2, `MenuCacheRedisTest` 1, `MenuQueryExplainTest` 1, `MenuQueryServiceTest` 7, `OrderIntegrationTest` 17, `OrderServiceTest` 10, `OrderWebTest` 11, `Phase2ContractsTest` 6, `RateLimiterTest` 4, `RedisCacheConfigurationTest` 4, `RedisRateLimitIntegrationTest` 1, `RedisRateLimitStoreTest` 2).
  - Full gatekeeper suite (`.\mvnw.cmd -f gatekeeper/pom.xml test` trên Docker Testcontainers): **`Tests run: 7, Failures: 0, Errors: 0, Skipped: 0`** (`GatekeeperApplicationTest` 1, `GatekeeperE2eTest` 5, `GatekeeperRedisRateLimitIntegrationTest` 1).
  - Smoke test 4 container (`docker compose up -d --build --wait`):
    - Chỉ `byteme-gatekeeper` mở port `127.0.0.1:8080`; `byteme-backend`, `mysql`, `redis` cô lập nội bộ (`internal-net`).
    - `/run/auth` trong `byteme-gatekeeper` chỉ chứa `public.pem`; danh sách tên biến môi trường không có `DB_*` hay `AUTH_JWT_PRIVATE_KEY_FILE`.
    - Qua Gatekeeper (`127.0.0.1:8080`): `GET /actuator/health` → `200`, `GET /api/foods` → `200` (có `X-Correlation-Id`), `GET /api/cart` không token / token rác → `401`.
    - Gọi thẳng `byteme-backend:8080/api/foods` không chữ ký Gatekeeper → `403 FORBIDDEN` (`InternalGatewayFilter`).
    - Dọn sạch với `docker compose down -v --remove-orphans` (`docker compose ps -a`: `0` container).

---

## [LOG-017] Triển khai Bước 2D & `T4.4` (Track TV4) — Gatekeeper Edge Filters, `InternalGatewayFilter`, Compose 4 Container & E2E Tests (`T4.2`–`T4.4`)

- **Timestamp:** 2026-12-05 17:05 → 17:14 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `574d52a` (nhánh `feat/tv4-gatekeeper-infra`, ngang `origin/main`)
- **Request:** Triển khai Bước 2D (`T4.2`, `T4.3`) cùng `T4.4` (E2E Gatekeeper ↔ Backend) trên nhánh cá nhân `feat/tv4-gatekeeper-infra`, chia 3 commit tuần tự theo từng đầu việc.
- **Design Decisions:**
  - **Nhánh & Commit:** Tách nhánh `feat/tv4-gatekeeper-infra` từ `main` (`574d52a`), chia 3 commit tuần tự: Commit 1 (`717192e`, `T4.2`), Commit 2 (`7e2b97d`, `T4.3`), Commit 3 (`T4.4` + sửa `series: []` trên Retry + đồng bộ log `DONE`).
  - **Thuật toán ký Gateway (`T4.2` & `T4.3`):** Giữ đúng hợp đồng HMAC-SHA256 `ClientIpResolver.sign` (`timestamp:method:path:clientIp` lowercase hex) với headers `X-Real-Client-Ip`, `X-Forwarded-For`, `X-Gateway-Timestamp`, `X-Gateway-Signature`, `X-Correlation-Id`.
  - **Edge Rate Limit & Fallback (`T4.2`):** Redis Lua script theo khóa `byteme:rl:ip:{route}:{ip}` với timeout ngắn `200ms`, fail-fast fallback sang bộ đếm in-memory + log `WARN` (không retry loop); `management.health.redis.enabled: false`.
  - **Chống Nested Retries (`T4.2`):** Đặt rõ `series: []` trong Spring Cloud Gateway `Retry` args (tránh mặc định `Series.SERVER_ERROR` retry nhầm `503 AUTH_BUSY`) và cấu hình 3 route tách biệt (`GET`, `POST /api/orders` có `Idempotency-Key`, và non-retryable).
  - **Chống Bypass tại Backend (`T4.3`):** `InternalGatewayFilter` mặc định `byteme.gateway.enforce-internal-auth=false` ở local/test; khi bật `true` trong `compose.yaml` sẽ kiểm tra chữ ký gateway trên **mọi đường dẫn kể cả `/actuator/health/**`** và trả `403 FORBIDDEN` (`Cache-Control: no-store`) nếu thiếu/sai/hết hạn chữ ký; `byteme-backend` trong `compose.yaml` dùng TCP healthcheck nội bộ.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[MODIFY]` `gatekeeper/pom.xml`
  - `[MODIFY]` `gatekeeper/src/main/java/org/example/gatekeeper/config/GatekeeperProperties.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/config/GatekeeperConfiguration.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/security/PublicKeyJwtVerifier.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/security/GatewayHmacSigner.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/ratelimit/EdgeRateLimitStore.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/ratelimit/InMemoryEdgeRateLimitStore.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/ratelimit/RedisEdgeRateLimitStore.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/GatekeeperHeaders.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/GatekeeperErrorWriter.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/HeaderSanitizationFilter.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/RequestBodySizeLimitFilter.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeRateLimitFilter.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeJwtVerificationFilter.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/TrustedForwardingFilter.java`
  - `[MODIFY]` `gatekeeper/src/main/resources/application.yml`
  - `[MODIFY]` `gatekeeper/src/test/resources/application-test.yml`
  - `[NEW]` `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperE2eTest.java`
  - `[NEW]` `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperRedisRateLimitIntegrationTest.java`
  - `[MODIFY]` `src/main/java/org/example/platform/security/ClientIpResolver.java`
  - `[NEW]` `src/main/java/org/example/platform/security/InternalGatewayFilter.java`
  - `[MODIFY]` `src/main/java/org/example/config/SecurityConfiguration.java`
  - `[MODIFY]` `src/main/resources/application.yml`
  - `[MODIFY]` `src/main/resources/application-test.yml`
  - `[NEW]` `src/test/java/org/example/InternalGatewayFilterTest.java`
  - `[NEW]` `src/test/java/org/example/GatewayBypassWebTest.java`
  - `[NEW]` `src/test/java/org/example/GatewayBypassIntegrationTest.java`
  - `[MODIFY]` `compose.yaml`
  - `[MODIFY]` `.env.example`
- **Summary of Changes:**
  - **`T4.2` (Commit 1 — `717192e`):** Cài đặt chuỗi `GlobalFilter` có thứ tự trên `gatekeeper/`: `HeaderSanitizationFilter` (`-500`), `RequestBodySizeLimitFilter` (`-400`, chặn `413` cho cả `Content-Length` & chunked stream + bounded cache để replay body khi retry), `EdgeRateLimitFilter` (`-300`, `RedisEdgeRateLimitStore` Lua theo `byteme:rl:ip:{route}:{ip}` với fail-fast fallback `InMemoryEdgeRateLimitStore`), `EdgeJwtVerificationFilter` (`-200`, `PublicKeyJwtVerifier` RS256 chỉ đọc `public.pem`), `TrustedForwardingFilter` (`-100`, `GatewayHmacSigner`), cùng 3 route non-nested Retry (`502`/`504` chỉ cho `GET` & `POST /api/orders` có `Idempotency-Key`).
  - **`T4.3` (Commit 2 — `7e2b97d`):** Bổ sung `ClientIpResolver.hasValidGatewaySignature(...)` và `InternalGatewayFilter` tại backend gắn đầu cả 2 `SecurityFilterChain` (kiểm tra chữ ký trên toàn bộ đường dẫn kể cả `/actuator/health/**` khi `byteme.gateway.enforce-internal-auth=true`); nâng cấp `compose.yaml` lên 4 container cô lập `internal-net` (`mysql`, `redis`, `byteme-backend`, `byteme-gatekeeper` chỉ mount `public.pem` read-only) và cập nhật `.env.example`.
  - **`T4.4` (Commit 3):** Thêm `GatekeeperE2eTest` (chặn JWT rác `401`, body quá lớn `413`, strip & chống giả mạo header, `429 EDGE_RATE_LIMITED` fallback khi Redis tắt, non-nested Retry với `series: []` sửa ở `gatekeeper/src/main/resources/application.yml`), `GatekeeperRedisRateLimitIntegrationTest`, và `GatewayBypassIntegrationTest`.
- **Verification:**
  - Gatekeeper non-Docker suite & packaging (`.\mvnw.cmd -f gatekeeper/pom.xml package "-Dtest=!*IntegrationTest"`): **`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`** (`GatekeeperApplicationTest` 1/1, `GatekeeperE2eTest` 5/5); đóng gói thành công `gatekeeper/target/gatekeeper.jar` (`46,455,899` bytes).
  - Backend non-Docker suite (`.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests,!MenuCacheAndQueryTest,!MenuCacheRedisTest,!MenuQueryExplainTest"`): **`Tests run: 98, Failures: 0, Errors: 0, Skipped: 0`** (biên dịch toàn bộ 28 file test gồm `GatewayBypassIntegrationTest`; pass `ArchitectureTest` 5/5, `InternalGatewayFilterTest` 4/4, `GatewayBypassWebTest` 1/1, `Phase2ContractsTest` 6/6, `AuthWebAndServiceTest` 10/10, `FoodCartSecurityTest` 10/10, `OrderWebTest` 11/11...).
  - `docker compose config`: exit `0` (xác minh 4 container, `internal-net: internal: true`, `byteme-gatekeeper` chỉ mount `public.pem` và không có `private.pem` hay `DB_*`).
  - **Lưu ý môi trường Docker:** Docker Desktop đang tắt trên máy (`DOCKER_UNAVAILABLE`), nên các bài test Testcontainers (`GatewayBypassIntegrationTest`, `GatekeeperRedisRateLimitIntegrationTest`, và các `*IntegrationTest`/`DatabaseDesignTests` hiện có) đã biên dịch sạch và chờ chạy lại full suite khi bật Docker.

---

## [LOG-016] Triển khai Bước 2C (Track TV3) — Bulkhead, `503 AUTH_BUSY`, Rate Limiting `/register` + Redis + Trusted IP, Micrometer Metrics & `LoadSheddingFilter` (`T3.1`–`T3.5`)

- **Timestamp:** 2026-12-05 14:35 → 14:47 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `4bc0c0a` (nhánh `feat/tv3-auth-bulkhead-k6`)
- **Request:** Thực hiện Bước 2C — Track TV3 (`T3.1`, `T3.2`, `T3.3`, `T3.4`, `T3.5`) trong `docs/logs/workload-checklist.md`, chia thành 5 commit tuần tự theo từng đầu việc.
- **Design Decisions:**
  - **Nhánh & Commit:** Nhánh `feat/tv3-auth-bulkhead-k6` tách từ `main` (`4bc0c0a`), chia 5 commit tương ứng `T3.1` → `T3.5`, gom log trong `LOG-016`.
  - **Redis Rate Limiting & Fallback (`T3.3`):** Cờ riêng `byteme.rate-limit.redis-enabled` (mặc định `false`), chạy Lua script nguyên tử với key chuẩn `RedisKeys`; khi Redis lỗi thì fail-fast fallback sang in-memory + log `WARN` (không retry loop).
  - **Trusted `X-Forwarded-For` (`T3.3`):** Mặc định dùng `remoteAddr`; chỉ tin `X-Real-Client-Ip`/`X-Forwarded-For` khi `byteme.gateway.trust-forwarded-headers=true` và xác thực khớp chữ ký HMAC-SHA256 `X-Gateway-Signature` + `X-Gateway-Timestamp`.
  - **Actuator Metrics (`T3.4`):** Expose `health,metrics` trong `application.yml`, giới hạn `/actuator/metrics/**` cho role `ADMIN` để giữ sạch quét OWASP ZAP ẩn danh.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[NEW]` `src/main/java/org/example/platform/security/AuthenticationCapacityExceeded.java`
  - `[NEW]` `src/main/java/org/example/platform/security/BulkheadPasswordHasher.java`
  - `[NEW]` `src/main/java/org/example/platform/security/RateLimitStore.java`
  - `[NEW]` `src/main/java/org/example/platform/security/InMemoryRateLimitStore.java`
  - `[NEW]` `src/main/java/org/example/platform/security/RedisRateLimitStore.java`
  - `[NEW]` `src/main/java/org/example/platform/security/ClientIpResolver.java`
  - `[NEW]` `src/main/java/org/example/platform/web/LoadSheddingFilter.java`
  - `[MODIFY]` `src/main/java/org/example/platform/security/LoginRateLimiter.java`
  - `[MODIFY]` `src/main/java/org/example/platform/security/LoginIpFilter.java`
  - `[MODIFY]` `src/main/java/org/example/platform/config/AdapterConfiguration.java`
  - `[MODIFY]` `src/main/java/org/example/platform/config/RedisCacheConfiguration.java`
  - `[MODIFY]` `src/main/java/org/example/config/SecurityConfiguration.java`
  - `[MODIFY]` `src/main/java/org/example/controller/AuthErrors.java`
  - `[MODIFY]` `src/main/resources/application.yml`
  - `[NEW]` `src/test/java/org/example/BulkheadPasswordHasherTest.java`
  - `[NEW]` `src/test/java/org/example/RedisRateLimitStoreTest.java`
  - `[NEW]` `src/test/java/org/example/RedisRateLimitIntegrationTest.java`
  - `[NEW]` `src/test/java/org/example/LoadSheddingFilterTest.java`
  - `[MODIFY]` `src/test/java/org/example/LoginIpFilterTest.java`
  - `[MODIFY]` `src/test/java/org/example/RateLimiterTest.java`
  - `[MODIFY]` `src/test/java/org/example/AuthWebAndServiceTest.java`
  - `[MODIFY]` `src/test/java/org/example/AuthIntegrationTest.java`
  - `[MODIFY]` `src/test/java/org/example/FoodCartSecurityTest.java`
- **Summary of Changes:**
  - **`T3.1` (Commit 1 — `f734e2e`):** Tạo `AuthenticationCapacityExceeded` (kế thừa `ServiceUnavailableException` với `ErrorCodes.AUTH_BUSY`) và GoF Decorator `BulkheadPasswordHasher` dùng `Semaphore` (`tryAcquire()` non-blocking, `finally release()`), nối vào `AdapterConfiguration.passwordHasher(...)` với `${AUTH_BCRYPT_MAX_CONCURRENT:8}` mà không sửa `org.example.service`.
  - **`T3.2` (Commit 2 — `c868c4d`):** Ánh xạ `AuthenticationCapacityExceeded` sang HTTP `503 Service Unavailable` (`AUTH_BUSY`, `Retry-After`, `Cache-Control: no-store`) trong `AuthErrors` (và bổ sung bắt lỗi tại tầng filter ở `LoadSheddingFilter`).
  - **`T3.3` (Commit 3 — `a87b2ac`):** Tách `RateLimitStore` (`InMemoryRateLimitStore`, `RedisRateLimitStore` chạy Lua script nguyên tử với khóa `RedisKeys` + fail-fast fallback in-memory), mở rộng `LoginRateLimiter` + `LoginIpFilter` bảo vệ thêm `POST /api/auth/register` (`REGISTER_RATE_LIMITED`, `${AUTH_REGISTER_IP_LIMIT:30}`), thêm `ClientIpResolver` xác thực chữ ký HMAC-SHA256 `X-Gateway-Signature` + `X-Gateway-Timestamp` cho `X-Real-Client-Ip`/`X-Forwarded-For`, và mở rộng `failFastLettuceOptions()` khi `byteme.rate-limit.redis-enabled=true`.
  - **`T3.4` (Commit 4 — `ce24de5`):** Đăng ký Micrometer metrics `auth.bcrypt.active` (Gauge), `auth.bcrypt.rejected.503` (Counter), `auth.rate_limit.429` (Counter theo `route`/`dimension`); mở `management.endpoints.web.exposure.include: health,metrics` và giới hạn `/actuator/metrics/**` cho role `ADMIN`.
  - **`T3.5` (Commit 5):** Tạo `LoadSheddingFilter` (`org.example.platform.web`, Semaphore `${AUTH_MAX_IN_FLIGHT:16}`, metrics `auth.load_shedding.active` & `auth.load_shedding.rejected.503`) gắn trước `LoginIpFilter` trên `publicAuth` để cắt bão `/api/auth/*` ở `503 AUTH_BUSY` mà không ảnh hưởng `GET /api/foods` hay `POST /api/orders`.
- **Verification:**
  - Full backend suite với Docker `29.8.0` Testcontainers MySQL `8.4` & Redis `7-alpine` (`.\mvnw.cmd test`): **`Tests run: 139, Failures: 0, Errors: 0, Skipped: 0`** (`AdaptersTest` 2, `ArchitectureTest` 5, `AuthIntegrationTest` 9, `AuthWebAndServiceTest` 10, `BulkheadPasswordHasherTest` 3, `DatabaseDesignTests` 12, `FoodCartSecurityTest` 10, `FoodServiceTest` 11, `LoadSheddingFilterTest` 3, `LoginIpFilterTest` 3, `MenuCacheAndQueryTest` 5, `MenuCacheInvalidationTest` 2, `MenuCacheRedisTest` 1, `MenuQueryExplainTest` 1, `MenuQueryServiceTest` 7, `OrderIntegrationTest` 17, `OrderServiceTest` 10, `OrderWebTest` 11, `Phase2ContractsTest` 6, `RateLimiterTest` 4, `RedisCacheConfigurationTest` 4, `RedisRateLimitIntegrationTest` 1, `RedisRateLimitStoreTest` 2).
  - Gatekeeper suite (`.\mvnw.cmd -f gatekeeper/pom.xml test`): **`Tests run: 1, Failures: 0, Errors: 0, Skipped: 0`** (`GatekeeperApplicationTest`).

---

## [LOG-015] Health check không còn phụ thuộc Redis

- **Timestamp:** 2026-12-04 11:44 → 11:47 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `6c353f9` (nhánh `fix/tv2-redis-health`)
- **Request:** TV2 duyệt sửa lỗi phát hiện ở `LOG-014` trước khi bàn giao.
- **Design Decisions:** `management.health.redis.enabled: false` trong `application.yml` (Redis chỉ là cache, hỏng thì ứng dụng vẫn phục vụ). Bỏ dòng trùng trong `application-test.yml` để test kiểm tra đúng cấu hình thật.
- **Planned / Changed Files:** `application.yml`, `application-test.yml`, `MenuCacheAndQueryTest`, `docs/logs/changelog.md`, `docs/logs/codebase-log.md`.
- **Verification:** Test mới fail trước khi sửa (`expected 200 but was 503`); sau khi sửa `./mvnw package`: `Tests run: 122, Failures: 0`; `scripts/test-endpoints.py` (cache tắt, không Redis): `196 passed, 0 failed`. Health không còn báo trạng thái Redis; theo dõi qua log `WARN` của `RedisMenuCacheAdapter`.

---

## [LOG-014] Chạy `scripts/test-endpoints.py` trên ứng dụng thật trước bàn giao (TV2)

- **Timestamp:** 2026-12-04 11:37 → 11:40 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `6c353f9`
- **Request:** TV2 duyệt chạy script API hai lượt: cache tắt (mặc định) và cache bật.
- **Design Decisions:** Backend chạy bằng JVM trên máy (cổng `18080`), MySQL Compose (cổng `13306`), Redis tạm cho lượt 2; xong thì dọn container và volume do lần chạy tạo ra. Không sửa code.
- **Planned / Changed Files:** `docs/logs/changelog.md`; `.venv/`, `.local/` (gitignore).
- **Verification:** `scripts/test-endpoints.py`:
  - Cache tắt, không có Redis: `195 passed, 1 failed` (cleanup đạt). Lỗi duy nhất: `Backend health` nhận `503` thay vì `200` (`Redis health check failed`).
  - Cache bật, Redis 7: `196 passed, 0 failed` (cleanup đạt).
- **Còn mở:** `spring-boot-starter-data-redis` (thêm ở `T2.1`) làm `/actuator/health` phụ thuộc Redis ngay cả khi cache tắt. Hướng đề xuất: `management.health.redis.enabled: false` trong `application.yml`; chưa sửa vì file dùng chung với TV3/TV4.

---

## [LOG-013] Test toàn luồng cache thực đơn với MySQL và Redis (`T2.6`)

- **Timestamp:** 2026-12-04 11:16 → 11:20 (+07:00)
- **Status:** `DONE` (phần test; `T2.6` còn mở)
- **Baseline Commit:** `fbf9d81` (nhánh `feat/tv2-menu-e2e-test`)
- **Request:** TV2 duyệt kế hoạch `T2.6` (phần test).
- **Design Decisions:** Chạy cả ứng dụng, bật cache, MySQL 8.4 + Redis 7 Testcontainers; TTL dài để evict không đạt giả; đếm câu SQL bằng Hibernate statistics. Không dựng cấu hình đối chiếu khóa (đụng code TV1, chờ `T1.5`) nên `T2.6` chưa đóng.
- **Planned / Changed Files:** `MenuCacheAndQueryTest` `[NEW]`, 3 file log.
- **Verification:** `./mvnw test`: `Tests run: 122, Failures: 0, Errors: 0, Skipped: 0`. Phát hiện cho TV4: `/actuator/health` trả `200` khi Redis sống và `503` khi Redis tắt, dù thực đơn và đặt đơn vẫn chạy.

---

## [LOG-012] Tách query thực đơn và đo `EXPLAIN ANALYZE` (`T2.5`)

- **Timestamp:** 2026-12-04 02:35 → 02:47 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `a4008cd` (nhánh `feat/tv2-menu-query-index`)
- **Request:** TV2 duyệt kế hoạch `T2.5`.
- **Design Decisions:** `findActive(categoryId)` → `findAllActive()` + `findActiveByCategory(categoryId)`. Đo cũ/mới và có/không index ở hai cỡ dữ liệu, ghi đúng số kể cả khi không cải thiện. Không thêm/bớt index, không sửa query đơn hàng (TV1) và tìm kiếm.
- **Planned / Changed Files:** `FoodRepository`, `MenuQueryService`, `MenuQueryServiceTest`, `MenuCacheRedisTest`, `MenuQueryExplainTest` `[NEW]`, `docs/phase2-explain.md` `[NEW]`, 3 file log.
- **Verification:** `./mvnw test`: `Tests run: 117, Failures: 0, Errors: 0, Skipped: 0`. Số đo: `docs/phase2-explain.md` (tách query không đổi kế hoạch thực thi; `idx_foods_status_id` không được dùng).

---

## [LOG-011] Làm mới cache thực đơn sau commit (`T2.4`)

- **Timestamp:** 2026-12-04 01:59 → 02:06 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `4fcb66b` (nhánh `feat/tv2-menu-cache-aside`)
- **Request:** TV2 duyệt kế hoạch `T2.4`.
- **Design Decisions:** Listener `@TransactionalEventListener(AFTER_COMMIT)` ở `platform/cache`: `MenuChangedEvent` → tăng version; `StockChangedEvent` → xóa key tồn kho. Chạy đồng bộ, lỗi Redis chỉ cảnh báo. Không sửa nơi phát event.
- **Planned / Changed Files:** `MenuCacheInvalidationListener` `[NEW]`, `MenuCacheInvalidationTest` `[NEW]`, `MenuCacheRedisTest`, 3 file log.
- **Verification:** `./mvnw test`: `Tests run: 116, Failures: 0, Errors: 0, Skipped: 0`. Chưa kiểm thử end-to-end toàn ứng dụng với MySQL và Redis thật cùng lúc (`T2.6`), chưa đo tải.

---

## [LOG-010] Cache-Aside cho đọc thực đơn (`T2.3`)

- **Timestamp:** %Y-%m-%d %H:%M → 01:54 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `42e6aea` (nhánh `feat/tv2-menu-cache-aside`)
- **Request:** TV2 duyệt kế hoạch `T2.3`, gồm tải image `redis:7-alpine` cho test.
- **Design Decisions:**
  - Đọc `ver` trước DB; `-1` thì request đó không dùng cache.
  - `stock:all` luôn chứa toàn bộ món đang bán; map thiếu id thì đọc lại DB, vẫn thiếu thì bỏ món.
  - Kiểm tra danh mục chỉ khi miss; không cache 404.
  - Lettuce từ chối lệnh khi mất kết nối và giới hạn thời gian kết nối (khi bật cache).
  - Không khóa chống stampede, không cache tìm kiếm.
- **Planned / Changed Files:** `MenuQueryService`, `FoodRepository`, `RedisCacheConfiguration`, `MenuQueryServiceTest`, `MenuCacheRedisTest` `[NEW]`, `docs/phase2-improvements.md`, 3 file log.
- **Verification:** `./mvnw test`: `Tests run: 114, Failures: 0, Errors: 0, Skipped: 0` (MySQL & `redis:7-alpine` Testcontainers). Lần chạy đầu lỗi 2 lớp khi máy đang tải nặng (container khác chạy lặp): MySQL không khởi động kịp, và `MenuCacheRedisTest` đo trước khi Redis kết nối xong (đã sửa test). Chưa chạy `scripts/test-endpoints.py`, chưa đo tải.

---

## [LOG-009] Sửa khung Redis (`T2.1`), version cho key chi tiết món (`C2`), tách `MenuQueryService` (`T2.2`)

- **Timestamp:** 2026-12-04 00:31 → 00:40 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `2c01bf0` (nhánh `feat/tv2-menu-cache-cqrs`)
- **Request:** TV2 duyệt kế hoạch sau khi đối chiếu kế hoạch Mục 3 với code.
- **Design Decisions:**
  - Bean cache chọn theo `byteme.cache.enabled`, bỏ `@ConditionalOnBean` (bật cache vẫn ra NoOp).
  - Đọc số thập phân từ Redis thành `BigDecimal` để giữ đúng giá.
  - Key chi tiết món thành `byteme:menu:meta:v{ver}:detail:{foodId}`; đọc version lỗi trả `-1` (bỏ qua cache); bỏ `evictMenuMetaDetail` vì `INCR` version đã vô hiệu key cũ.
  - `MenuQueryService` nhận 2 `GET` (chưa cache, không `@Transactional`); tìm kiếm giữ ở `FoodService`.
- **Planned / Changed Files:** `RedisCacheConfiguration`, `RedisKeys`, `MenuCachePort`, `RedisMenuCacheAdapter`, `NoOpMenuCacheAdapter`, `MenuQueryService` `[NEW]`, `FoodService`, `FoodController`, `RedisCacheConfigurationTest` `[NEW]`, `MenuQueryServiceTest` `[NEW]`, `FoodServiceTest`, `FoodCartSecurityTest`, `Phase2ContractsTest`, `docs/phase2-improvements.md`, 3 file log.
- **Verification:** `./mvnw test` (Testcontainers MySQL): `Tests run: 108, Failures: 0, Errors: 0, Skipped: 0`. Chưa chạy với Redis server thật, chưa chạy `scripts/test-endpoints.py` và gatekeeper (không đổi).

---

## [LOG-008] Triển khai Bước 2A (Track TV1) — Pessimistic Locking, Lock Ordering, Idempotency-Key & Domain Events (`T1.1`–`T1.4`)

- **Timestamp:** 2026-12-03 22:59 → 23:17 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `72dad70` (+ uncommitted `LOG-006`, `LOG-007`)
- **Request:** Thực hiện Bước 2A — Track TV1 (`T1.1`, `T1.2`, `T1.3`, `T1.4`) trong `docs/logs/workload-checklist.md`.
- **Design Decisions:**
  - **`cart_revision` & `request_hash` (`T1.3`):** Tăng `cart_revision` khi `addToCart`/`updateCartItem`/`removeCartItem`; giữ nguyên `cart_revision` khi `clearCart` sau checkout; `request_hash = SHA-256(normalized CreateOrderRequest + cart_revision)`.
  - **`Idempotency-Key` (`T1.3`):** Tùy chọn mặc định (`byteme.idempotency.required=false`, TTL `24h`) giữ tương thích 100% test/script Phase 1; chống gap-lock deadlock bằng native `INSERT IGNORE` trước `SELECT ... FOR UPDATE`.
  - **Lock Ordering (`T1.2`):** Chuẩn hóa thứ tự `Idempotency → User → Cart → Order → Food (id tăng dần)` và lấy X-lock `Food` trước khi insert `order_items`; cập nhật assertion thứ tự trong `OrderServiceTest.java` sang thứ tự tăng dần (`1 → 5` và `1 → 3 → 7`).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[MODIFY]` `src/main/java/org/example/entity/Cart.java`
  - `[NEW]` `src/main/java/org/example/entity/IdempotencyStatus.java`
  - `[NEW]` `src/main/java/org/example/entity/IdempotencyKey.java`
  - `[MODIFY]` `src/main/java/org/example/repository/FoodRepository.java`
  - `[MODIFY]` `src/main/java/org/example/repository/CartRepository.java`
  - `[MODIFY]` `src/main/java/org/example/repository/OrderRepository.java`
  - `[MODIFY]` `src/main/java/org/example/repository/UserRepository.java`
  - `[NEW]` `src/main/java/org/example/repository/IdempotencyKeyRepository.java`
  - `[NEW]` `src/main/java/org/example/service/OrderResponseCodec.java`
  - `[NEW]` `src/main/java/org/example/platform/config/JacksonOrderResponseCodec.java`
  - `[NEW]` `src/main/java/org/example/service/IdempotencyService.java`
  - `[MODIFY]` `src/main/java/org/example/service/FoodService.java`
  - `[MODIFY]` `src/main/java/org/example/service/CartService.java`
  - `[MODIFY]` `src/main/java/org/example/service/OrderService.java`
  - `[MODIFY]` `src/main/java/org/example/controller/OrderController.java`
  - `[MODIFY]` `src/main/resources/application.yml`
  - `[MODIFY]` `src/test/java/org/example/FoodServiceTest.java`
  - `[MODIFY]` `src/test/java/org/example/OrderServiceTest.java`
  - `[MODIFY]` `src/test/java/org/example/OrderWebTest.java`
  - `[MODIFY]` `src/test/java/org/example/OrderIntegrationTest.java`
- **Summary of Changes:**
  - **`T1.1` (Pessimistic Locking):** Thêm `findByIdForUpdate`, `findAllByIdInForUpdateOrderByIdAsc` (`FoodRepository`), `findByUserIdForUpdate` (`CartRepository`), `findByIdForUpdate` (`OrderRepository`, `UserRepository`), và ánh xạ `Cart.cartRevision` + `incrementRevision()`.
  - **`T1.2` (Lock Ordering):** `CartService` khóa `User → Cart` khi tạo giỏ mới và khóa `Cart` trong `addToCart`/`updateCartItem`/`removeCartItem`/`getItemsForCheckout`/`clearCart`; `FoodService` khóa `Food` ở `updateFood`/`deleteFood`/`reserveStock`/`releaseStock`; `OrderService` khóa theo thứ tự `Idempotency → Cart → Food (id ASC)` trước `orders.save(order)` và hoàn kho theo `foodId` tăng dần khi hủy đơn.
  - **`T1.3` (`Idempotency-Key`):** Tạo `IdempotencyStatus`, `IdempotencyKey`, `IdempotencyKeyRepository` (`insertIgnore` + `findForUpdate` + `saveChanges`), `OrderResponseCodec`, `JacksonOrderResponseCodec`, `IdempotencyService` (`SHA-256` gồm payload chuẩn hóa & `cart_revision`, replay `OrderDto` sau khi giỏ rỗng, trả `409 IDEMPOTENCY_CONFLICT` khi lệch payload/giỏ, trả `409 CONCURRENT_UPDATE` khi `PROCESSING`), và nhận `@RequestHeader("Idempotency-Key")` tại `OrderController.create`.
  - **`T1.4` (Domain Events):** Phát `MenuChangedEvent` và `StockChangedEvent` tại điểm kết thúc nghiệp vụ ghi trong `FoodService` (`createFood`, `updateFood`, `deleteFood`) và `OrderService` (`create`, `cancel`, `updateStatus` sang `CANCELLED`).
- **Verification:**
  - Full backend suite (`.\mvnw.cmd test` trên Testcontainers MySQL `8.4.13`): **`Tests run: 102, Failures: 0, Errors: 0, Skipped: 0`** (`AdaptersTest` 2, `ArchitectureTest` 5, `AuthIntegrationTest` 8, `AuthWebAndServiceTest` 8, `DatabaseDesignTests` 12, `FoodCartSecurityTest` 9, `FoodServiceTest` 11, `LoginIpFilterTest` 1, `OrderIntegrationTest` 17, `OrderServiceTest` 10, `OrderWebTest` 11, `Phase2ContractsTest` 6, `RateLimiterTest` 2).
  - Gatekeeper suite (`.\mvnw.cmd -f gatekeeper/pom.xml test`): **`Tests run: 1, Failures: 0, Errors: 0, Skipped: 0`** (`GatekeeperApplicationTest`).
  - `git status -u -s`: chỉ thay đổi/tạo các file dự kiến (không đụng `.env` hay `.local/*.pem`).

---

## [LOG-007] Kiểm chứng Schema Phase 2 & Upgrade Scripts trên Testcontainers MySQL 8.4 — Hoàn tất `C1` & `Gate 1 → 2`

- **Timestamp:** 2026-12-03 22:40 → 22:49 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `72dad70` (+ uncommitted `LOG-006`)
- **Request:** Tiếp tục công việc Tuần 1: bật Docker chạy Testcontainers MySQL 8.4 để kiểm chứng hợp đồng schema (`C1`: `schema.sql`, `seed.sql`, 2 upgrade scripts) và đóng Cổng chuyển pha `Gate 1 → 2` (`7 / 7`).
- **Design Decisions:**
  - Mở rộng `DatabaseDesignTests.java` thêm 2 `@Test`: kiểm tra ràng buộc/index Phase 2 (`ck_foods_stock_non_negative`, cột `version`/`cart_revision`, `idempotency_keys`, 4 composite indexes + `idx_idempotency_expires_at`) và kiểm tra áp dụng sạch `01_p2_order_concurrency_idempotency.sql` + `02_p2_menu_query_indexes.sql` lên một schema Phase 1 tạm trên MySQL 8.4.
  - Chạy tuần tự full `.\mvnw.cmd test` và `.\mvnw.cmd -f gatekeeper/pom.xml test` để xác minh toàn bộ hệ thống trước khi đánh dấu `C1` là `DONE`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `src/test/java/org/example/DatabaseDesignTests.java`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
- **Summary of Changes:**
  - Bổ sung `phase2SchemaConstraintsAndIndexesAreEnforced()` và `phase2UpgradeScriptsApplyCleanlyToPhase1Schema()` vào `src/test/java/org/example/DatabaseDesignTests.java`.
  - Xác minh toàn bộ `schema.sql`, `seed.sql` và 2 upgrade scripts (`01_p2_order_concurrency_idempotency.sql`, `02_p2_menu_query_indexes.sql`) chạy sạch trên Testcontainers MySQL `8.4.13`, đóng `C1` và hoàn tất `7 / 7` hạng mục Giai đoạn 1 (`Gate 1 → 2`).
- **Verification:**
  - Full backend suite (`.\mvnw.cmd test`): **`Tests run: 98, Failures: 0, Errors: 0, Skipped: 0`** (`AdaptersTest` 2, `ArchitectureTest` 5, `AuthIntegrationTest` 8, `AuthWebAndServiceTest` 8, `DatabaseDesignTests` 12, `FoodCartSecurityTest` 9, `FoodServiceTest` 11, `LoginIpFilterTest` 1, `OrderIntegrationTest` 14, `OrderServiceTest` 10, `OrderWebTest` 10, `Phase2ContractsTest` 6, `RateLimiterTest` 2).
  - Gatekeeper suite (`.\mvnw.cmd -f gatekeeper/pom.xml test`): **`Tests run: 1, Failures: 0, Errors: 0, Skipped: 0`** (`GatekeeperApplicationTest`).
  - `git status -u -s`: chỉ thay đổi/tạo các file dự kiến, không rò rỉ `.env` hay `.local/*.pem`.

---

## [LOG-006] Triển khai Giai đoạn 1 Phase 2 — Shared Contracts (`C1`–`C5`) & Hạ tầng Nền tảng (`T2.1`, `T4.1`)

- **Timestamp:** 2026-12-03 17:48 → 17:58 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `72dad70`
- **Request:** Thực hiện Giai đoạn 1 (Tuần 1) trong `docs/logs/workload-checklist.md`: chốt 5 Shared Contracts (`C1`–`C5`), dựng khung Redis & cache port (`T2.1`) và khởi tạo module `gatekeeper/` (`T4.1`).
- **Design Decisions:**
  - **Module `gatekeeper/` (`T4.1`):** Tổ chức thành Maven project độc lập (`gatekeeper/pom.xml`, `gatekeeper/Dockerfile`, đóng gói `gatekeeper/target/gatekeeper.jar`), giữ nguyên `pom.xml` và `Dockerfile` gốc của backend.
  - **Hiện thực hóa `C1`–`C5`:** Triển khai đầy đủ mã nguồn & cấu hình nền tảng cho cả 7 hạng mục (`schema.sql` + 2 upgrade scripts; `RedisKeys`, `MenuChangedEvent`, `StockChangedEvent`, `ErrorCodes`, `ServiceUnavailableException`, `RetryPolicyProperties`; siết `ArchitectureTest`; Redis starter + `MenuCachePort` + adapter; skeleton `gatekeeper/`).
  - **Kiểm chứng khi Docker tắt:** Chạy `.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests"` và `.\mvnw.cmd -f gatekeeper/pom.xml test package`; giữ `C1` ở trạng thái `IN_PROGRESS` cho tới khi bật Docker Desktop chạy pass `DatabaseDesignTests`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/changelog.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/codebase-log.md`
  - `[MODIFY]` `src/main/resources/db/schema.sql`
  - `[NEW]` `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql`
  - `[NEW]` `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql`
  - `[NEW]` `src/main/java/org/example/shared/api/RedisKeys.java`
  - `[NEW]` `src/main/java/org/example/shared/api/MenuChangedEvent.java`
  - `[NEW]` `src/main/java/org/example/shared/api/StockChangedEvent.java`
  - `[NEW]` `src/main/java/org/example/shared/api/ErrorCodes.java`
  - `[NEW]` `src/main/java/org/example/shared/api/ServiceUnavailableException.java`
  - `[MODIFY]` `src/main/java/org/example/common/GlobalErrors.java`
  - `[NEW]` `src/main/java/org/example/platform/resilience/RetryPolicyProperties.java`
  - `[MODIFY]` `src/test/java/org/example/ArchitectureTest.java`
  - `[MODIFY]` `pom.xml`
  - `[NEW]` `src/main/java/org/example/dto/MenuItemView.java`
  - `[NEW]` `src/main/java/org/example/service/MenuCachePort.java`
  - `[NEW]` `src/main/java/org/example/platform/config/RedisCacheConfiguration.java`
  - `[NEW]` `src/main/java/org/example/platform/cache/RedisMenuCacheAdapter.java`
  - `[NEW]` `src/main/java/org/example/platform/cache/NoOpMenuCacheAdapter.java`
  - `[MODIFY]` `src/main/resources/application.yml`
  - `[MODIFY]` `src/main/resources/application-test.yml`
  - `[NEW]` `gatekeeper/pom.xml`
  - `[NEW]` `gatekeeper/Dockerfile`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/GatekeeperApplication.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/config/GatekeeperProperties.java`
  - `[NEW]` `gatekeeper/src/main/resources/application.yml`
  - `[NEW]` `gatekeeper/src/test/resources/application-test.yml`
  - `[NEW]` `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperApplicationTest.java`
  - `[NEW]` `src/test/java/org/example/Phase2ContractsTest.java`
- **Summary of Changes:**
  - **`C1` (Schema Contract):** Cập nhật `src/main/resources/db/schema.sql` giữ `ddl-auto: none` & UTC, bổ sung `foods.version`, `ck_foods_stock_non_negative`, `carts.cart_revision`, `orders.version`, 4 composite index nội tuyến trong `CREATE TABLE IF NOT EXISTS` (bảo đảm rerun idempotent), và bảng `idempotency_keys`; tạo 2 script nâng cấp `01_p2_order_concurrency_idempotency.sql` và `02_p2_menu_query_indexes.sql`.
  - **`C2`, `C3`, `C5` (Shared Contracts):** Tạo `RedisKeys`, `MenuChangedEvent`, `StockChangedEvent`, `ErrorCodes`, `ServiceUnavailableException`, bổ sung ánh xạ HTTP `503` (`Retry-After` + `Cache-Control: no-store`) trong `GlobalErrors`, và tạo `RetryPolicyProperties` (`byteme.retry.*`: `maxAttempts=3`, `baseDelayMs=50`, `maxDelayMs=500`, `retryBudgetRatio=0.20`, `jitterEnabled=true`).
  - **`C4` (ArchUnit):** Cập nhật `ArchitectureTest.java` chặn thêm `io.lettuce..` và `redis.clients..` trong `org.example.service`.
  - **`T2.1` (Redis Starter & Cache Port):** Thêm `spring-boot-starter-data-redis` vào `pom.xml`, tạo `MenuItemView`, `MenuCachePort` thuần Java trong `org.example.service`, `RedisCacheConfiguration` (Jackson + StringRedisSerializer), `RedisMenuCacheAdapter` (fail-fast fallback, không retry loop) và `NoOpMenuCacheAdapter` (khi `byteme.cache.enabled=false`).
  - **`T4.1` (Gatekeeper Skeleton):** Khởi tạo Maven project độc lập `gatekeeper/` (`Spring Boot 3.5.16`, `Spring Cloud 2025.0.0`, `spring-cloud-starter-gateway-server-webflux`), `Dockerfile` riêng, `GatekeeperProperties` chỉ dùng `public.pem` (không `private.pem`, không `DB_*`), cấu hình route forward và đóng gói `gatekeeper.jar`.
- **Verification:**
  - Backend tests (`.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests"`): `Tests run: 64, Failures: 0, Errors: 0, Skipped: 0` (`AdaptersTest` 2, `ArchitectureTest` 5, `AuthWebAndServiceTest` 8, `FoodCartSecurityTest` 9, `FoodServiceTest` 11, `LoginIpFilterTest` 1, `OrderServiceTest` 10, `OrderWebTest` 10, `Phase2ContractsTest` 6, `RateLimiterTest` 2).
  - Gatekeeper build & test (`.\mvnw.cmd -f gatekeeper/pom.xml test package`): `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` (`GatekeeperApplicationTest`), đóng gói thành công `gatekeeper/target/gatekeeper.jar` (`45,781,751` bytes).
  - Docker đang tắt trên máy (`DOCKER_UNAVAILABLE`) nên `DatabaseDesignTests` chưa chạy; `C1` được giữ ở trạng thái `IN_PROGRESS` trong `docs/logs/workload-checklist.md` cho tới khi xác minh trên Testcontainers MySQL 8.4.
  - `git status -u -s`: chỉ thay đổi/tạo các file dự kiến (không đụng `.env` hay `.local/*.pem`).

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
