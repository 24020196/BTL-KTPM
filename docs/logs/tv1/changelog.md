# Nhật ký Thay đổi — TV1 (Dự án ByteMe / KTPM)

> [← Xem Nhật ký Nền chung (`../changelog.md`)](../changelog.md) | [Workload Checklist TV1](./workload-checklist.md) | [Codebase Delta TV1](./codebase-log.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** Chỉ **TV1** (hoặc AI Agent đang làm việc cho TV1) được phép chỉnh sửa file này trên nhánh cá nhân / PR. Sử dụng dải mã **`LOG-TV1-001`**, `LOG-TV1-002`, ... và **KHÔNG** chỉnh sửa `../changelog.md` hay thư mục của TV2–TV4.

## Quy ước Entry

Mỗi tác vụ thực thi của TV1 phải chèn một entry mới lên đầu mục **Lịch sử Thay đổi** bên dưới theo cấu trúc:
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi trước khi sửa code) → `DONE` (cập nhật sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## Lịch sử Thay đổi (Từ sau `LOG-023`)

> Lịch sử từ `LOG-001` đến `LOG-023` được lưu cố định tại [docs/logs/changelog.md](../changelog.md). TV1 chèn entry `LOG-TV1-001` ngay dưới dòng này khi bắt đầu tác vụ mới.

## [LOG-TV1-012] Vá kích hoạt Dual HikariCP & `p(99)` k6 (`AMD-004`), chạy Kaggle CPU `PROFILE=full`, BOLA 72 tổ hợp + OWASP ZAP & nghiệm thu `T4.6`, `V1`, `V5`

- **Timestamp:** 2026-12-10 23:25 → 2026-12-11 00:21 (+07:00) *(Tạm dừng theo yêu cầu người dùng)*
- **Status:** `IN_PROGRESS (PAUSED)`
- **Baseline Commit:** `2651ffd` (nhánh `lam`)
- **Request:** Thực hiện `T4.6`, `V1`, `V5`: vá 2 lỗi phát hiện từ smoke test (`BulkheadDataSourceConfiguration` để bật thật Dual HikariCP `20+8` và `k6-mixed-load.js` để đo `p(99)` thật), chạy full benchmark (`50→200→500 VUs`) + `k6-retry-workload.js` độc lập + BOLA 72 tổ hợp + OWASP ZAP headless trên Kaggle CPU, xuất `kaggle/results/phase2/` & `zap/phase2/`, cập nhật `docs/security-report.md` và ghi `AMD-004`.
- **Design Decisions:**
  - Vá `BulkheadDataSourceConfiguration`: bỏ `@ConditionalOnBean(DataSourceProperties.class)` (luôn `false` trước `DataSourceAutoConfiguration`), dùng `@EnableConfigurationProperties({BulkheadProperties.class, DataSourceProperties.class})` + `HasResolvedDatasourceUrlCondition` kiểm tra `spring.datasource.url` hợp lệ để bảo đảm an toàn cho `@WebMvcTest` và kích hoạt thật `byteme-public-pool` (`20`) + `byteme-ops-pool` (`8`).
  - Vá `k6-mixed-load.js`: thêm `summaryTrendStats: ["avg", "min", "med", "max", "p(90)", "p(95)", "p(99)"]` để tính `P99` thật.
  - Tạo `scripts/bola-phase2-check.py` (72 tổ hợp `18 API × 4 vai trò` + 6 cross-owner BOLA + 8 kiểm tra biên Gatekeeper) và mở rộng notebook Kaggle chạy thêm `k6-retry-workload.js` độc lập + `bola-phase2-check.py` + OWASP ZAP headless (`-port 8090`).
  - Chỉ đánh dấu `DONE` các mục `T4.6`, `V1`, `V5` sau khi phiên chạy Kaggle hoàn chỉnh (kèm ZAP `-port 8090` & BOLA early-`413`) hoàn tất và số đo `PROFILE=full` thực tế đạt đủ ngưỡng KPI.
- **Planned / Changed Files:**
  - `[DONE]` `[MODIFY]` `src/main/java/org/example/platform/config/BulkheadDataSourceConfiguration.java`, `src/test/java/org/example/DualPoolRoutingDataSourceTest.java`, `kaggle/script/k6-mixed-load.js`
  - `[DONE]` `[NEW]` `scripts/bola-phase2-check.py`
  - `[DONE]` `[MODIFY]` `kaggle/script/byteme_kaggle_benchmark.ipynb`, `kaggle/script/README.md`, `scripts/kaggle-deploy.ps1`
  - `[DONE]` `[MODIFY]` `docs/logs/amendments-log.md` (`AMD-004`), `docs/logs/workload-checklist.md` (chỉ thêm dòng Amendment dưới `T3.5`, `T3.6`), `docs/logs/tv1/{changelog,workload-checklist,codebase-log}.md`
  - `[PENDING]` `[NEW]` `kaggle/results/phase2/*`, `zap/phase2/*`; `[MODIFY]` `docs/security-report.md`
- **Checkpoint (Đã hoàn tất & Kiểm chứng trước khi tạm dừng):**
  - **Local verify (`PASS`):** `.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheRedisTest,!MenuQueryExplainTest,!MenuCacheAndQueryTest,!OrderConcurrencyTest"` → **`118/118` PASS** (`ArchitectureTest` `5/5`, `DualPoolRoutingDataSourceTest` `3/3`); `node --input-type=module --check` trên `k6-mixed-load.js` → `PASS`; `python -m py_compile scripts\bola-phase2-check.py` → `PASS`; `NB_OK 8 7` & `PS_ERRORS=0`.
  - **Kaggle CPU live run đã thu được (lưu tạm ở `.local/kaggle-output/` trước khi thêm fix ZAP `-port 8090` & `413` BrokenPipe):**
    - Dual HikariCP kích hoạt thật trong `backend.log` & `/actuator/metrics/hikaricp.connections.max` (`byteme-public-pool=20.0`, `byteme-ops-pool=8.0`).
    - `k6-mixed-load.js` (`PROFILE=full`, `50→200→500 VUs`): `141,946` reqs, **`674.17 RPS`**, `0` `unexpected_5xx`, `menu_read` P50 `128.8 ms` / P95 **`409.1 ms`** / P99 **`570.0 ms`**, `valid_requests` (`2xx`) P50 `130.5 ms` / P95 **`415.2 ms`** / P99 **`583.1 ms`**, `byteme.menu.cache` hit ratio **`94.18%`**, `Retry Amplification = 0.36%`, `Duplicate Orders = 0`, `negative_stock_count = 0`, `0` permit leak *(lưu ý `ops_isolation` P95 `509.6 ms` gây k6 exit `99` trên ngưỡng `byteme_ops_duration`, trong khi `V1` & `V5` đạt)*.
    - `k6-retry-workload.js` độc lập: `exit=0`, `2xx=15,211`, `RetryAmplificationRate=0.01%`, `DuplicateOrders=0`, `negative_stock=0`.
    - `bola-phase2-check.py`: `matrix=72/72`, `cross_owner=6/6`, `boundary=8/8`, `findings=0`.
  - Đã dừng sạch tác vụ chạy nền `task-274` (đang upload lại dataset sau khi vá `BrokenPipeError` cho probe `413`) theo yêu cầu tạm dừng của người dùng.
- **Resume Plan (Kế hoạch tiếp tục thực thi sau):**
  1. Chạy lại pipeline trọn vẹn trên Kaggle CPU: `powershell -NoProfile -ExecutionPolicy Bypass -File scripts\kaggle-deploy.ps1 -Build -UploadDataset -RunNotebook -Profile full -WaitTimeoutSeconds 2400`.
  2. Kiểm tra đủ 9 artifact tải về trong `.local/kaggle-output/` (`k6-mixed-load-summary.json`, `k6-mixed-load-report.md`, `k6-retry-summary.json`, `telemetry-snapshot.json`, `load_test_report.png`, `bola-phase2-results.json`, `zap-phase2-report.json`, `zap-phase2-report.md`, `backend.log`).
  3. Lưu kết quả benchmark vào `kaggle/results/phase2/` (kèm `README.md` đối chiếu Phase 1) và kết quả bảo mật vào `zap/phase2/`.
  4. Cập nhật `docs/security-report.md` (Mục 9: kiểm thử lại Phase 2 qua Gatekeeper — BOLA 72 + OWASP ZAP headless + các giới hạn đo).
  5. Đánh giá trung thực `T4.6`, `V1`, `V5` theo số đo thực tế và chốt `DONE` trong `docs/logs/tv1/{workload-checklist,changelog,codebase-log}.md`.

---

## [LOG-TV1-011] Thiết lập hạ tầng Kaggle Phase 2 (`T4.5`), đóng gói `kaggle/dataset/`, `scripts/kaggle-deploy.ps1` & chạy smoke test trên Kaggle CPU

- **Timestamp:** 2026-12-10 23:05 → 23:20 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `2651ffd` (nhánh `lam`)
- **Request:** Thiết lập đầy đủ `T4.5`: cập nhật notebook Kaggle cài `redis-server`, chạy song song 4 tiến trình (`mysql`, `redis-server`, `application.jar :8081`, `gatekeeper.jar :8080`), đóng gói `kaggle/dataset/`, tạo script tự động hóa và chạy smoke test trên Kaggle CPU qua Kaggle CLI.
- **Design Decisions:**
  - Đóng gói `kaggle/dataset/` gồm 6 file (4 file lõi `application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql` + 2 file k6 Phase 2 `k6-mixed-load.js`, `k6-retry-workload.js`) + `dataset-metadata.json` (git-ignored).
  - Cập nhật `kaggle/script/byteme_kaggle_benchmark.ipynb` dùng thuần Python `subprocess.run` (7 cell): cài JDK 21, MySQL 8, Redis, k6 (có fallback GitHub release); khởi chạy 2 JVM tách biệt (`application.jar :8081` + `gatekeeper.jar :8080` chỉ cấp `public.pem`); kiểm chứng chặn bypass `:8081` (`403`) và token rác `:8080` (`401`); lấy trước `ADMIN_TOKEN`; chạy `k6-mixed-load.js` (`K6_PROFILE`); snapshot `/actuator/metrics/*`, `redis-cli INFO stats`, kiểm tra MySQL `stock_quantity < 0`; vẽ biểu đồ và tắt sạch 2 JVM.
  - Tạo `scripts/kaggle-deploy.ps1` tự nhận JDK 21, build 2 JAR, nạp ngầm `KAGGLE_API_TOKEN` từ `.env` (không in secret, không hardcode username cá nhân trong repo), tạo/cập nhật dataset private và chạy/tải output notebook về `.local/kaggle-output/` (tự khớp slug từ URL trả về của `kaggle kernels push` và bọc `$ErrorActionPreference = 'Continue'` quanh lệnh `kaggle` có tqdm stderr).
- **Planned / Changed Files:**
  - `[MODIFY]` `kaggle/script/byteme_kaggle_benchmark.ipynb`
  - `[MODIFY]` `kaggle/script/README.md`
  - `[NEW]` `scripts/kaggle-deploy.ps1`
  - `[GENERATED (git-ignored)]` `target/application.jar`, `gatekeeper/target/gatekeeper.jar`, `kaggle/dataset/*`, `.local/kaggle-kernel/*`, `.local/kaggle-output/*`
  - `[MODIFY]` `docs/logs/tv1/{changelog,workload-checklist,codebase-log}.md`
- **Summary of Changes:**
  - Nâng cấp toàn bộ [byteme_kaggle_benchmark.ipynb](../../../kaggle/script/byteme_kaggle_benchmark.ipynb) lên kiến trúc 4 tiến trình Phase 2 + thu thập telemetry Actuator/Redis/MySQL + biểu đồ `load_test_report.png`.
  - Cập nhật hướng dẫn [kaggle/script/README.md](../../../kaggle/script/README.md) và tạo [scripts/kaggle-deploy.ps1](../../../scripts/kaggle-deploy.ps1) tự động hóa build/upload/run/download qua Kaggle CLI.
  - Build sạch `application.jar` & `gatekeeper.jar`, đóng gói `kaggle/dataset/`, đẩy dataset private `vnnon123/byteme-dataset` (`ready`), và chạy thành công smoke test sống trên Kaggle CPU (`vnnon123/byteme-phase-2-cpu-benchmark`).
- **Verification:**
  - Local validation: `NB_OK 7 6`, `PS_ERRORS=0`, `.\mvnw.cmd -DskipTests package` & `.\mvnw.cmd -f gatekeeper/pom.xml -DskipTests package` → `BUILD SUCCESS`.
  - Live Kaggle CPU smoke test (`4 vCPU`, `32098 MB RAM`, `MySQL 8.0.46`, `Redis 7.0.15`, `k6 v2.4.0`): `KernelWorkerStatus.COMPLETE`, 2 JVM lên sau `281.1s`; `redis_ping=PONG`, bypass `:8081/api/foods` & `:8081/actuator/health` = `403`, invalid JWT `:8080/api/cart` = `401`, `edge_foods=200` (`17` món, có `X-Correlation-Id`); `k6` (`PROFILE=smoke`, exit `0`): `1983` reqs (`1693` `2xx`, `7` `409`, `8` `429`, `0` `503`, `0` `unexpected_5xx`), `menu_read` P50 `75.1 ms` / P95 `224.2 ms` (`100%`), `ops` P50 `195.3 ms` / P95 `446.6 ms` (`100%`), `byteme.menu.cache` hit ratio `95.36%` (`2632` hit / `128` miss), Redis `hit_ratio_pct=64.9%`, `negative_stock_count=0`, `0` permit leak (`auth.bcrypt.active=0.0`, `auth.load_shedding.active=0.0`, `search=0.0`, `customer_write=0.0`); đã tải đầy đủ output về `.local/kaggle-output/`.

---

## [LOG-TV1-010] Bổ sung biến `KAGGLE_API_TOKEN` vào `.env.example` & tạo `.env` cục bộ chuẩn bị kiểm thử Kaggle CPU

- **Timestamp:** 2026-12-10 22:52 → 22:53 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `2651ffd` (nhánh `lam`)
- **Request:** Thêm biến chứa Kaggle API token vào `.env.example` và tạo `.env` cục bộ để chuẩn bị chạy kiểm thử Kaggle CPU.
- **Design Decisions:**
  - Xác nhận thành viên `TV1`, giữ `T4.5` ở trạng thái `TODO` (mới chuẩn bị môi trường), không tạo `AMD-nnn`, không chỉnh sửa 3 file log tổng hay `docs/logs/tv2..4/`.
  - Chỉ thêm `KAGGLE_API_TOKEN` (đúng chuẩn Kaggle CLI `2.2.5` đã cài trên máy) vào `.env.example` với giá trị placeholder.
  - Tạo `.env` cục bộ từ `.env.example` với giá trị placeholder để người dùng tự dán token thật (`.env` đã được chặn bởi `.gitignore` và `.dockerignore`; tuyệt đối không đọc/in nội dung `.env` vào log).
- **Planned / Changed Files:**
  - `[MODIFY]` `.env.example`
  - `[NEW (local, git-ignored)]` `.env`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Thêm chú thích nguồn tạo token (`https://www.kaggle.com/settings/api`) và biến mẫu `KAGGLE_API_TOKEN=replace-with-your-kaggle-api-token` vào `.env.example`.
  - Tạo `.env` cục bộ sao chép từ `.env.example` (giữ giá trị placeholder, bị loại trừ bởi `.gitignore` và `.dockerignore`).
- **Verification:**
  - PowerShell check (không in nội dung `.env`): `ExampleKeyCount=1 EnvExists=True EnvHasKey=True`.
  - `git check-ignore -v .env` → `.gitignore:8:.env	.env`.
  - `git status --short`: xác nhận `.env` không xuất hiện trong untracked/staged, không chạm `docs/logs/tv2..4/` hay `docs/logs/amendments-log.md`.

---

## [LOG-TV1-009] Chuẩn hóa mốc Phase 1 (`be5eb8a`), bổ sung phục hồi sau bão `E4`, cân bằng JVM `E1`/`E5` & chốt ngưỡng Đạt/Không đạt `E2`–`E6`

- **Timestamp:** 2026-12-10 22:45 → 22:48 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `2651ffd` (nhánh `lam`)
- **Request:** Áp dụng các mục `1`, `3`, `4` (bỏ qua mục `2` soak test): sửa tham chiếu commit Phase 1 sai (`ed8be73` → nhánh `phase1-baseline` commit `be5eb8a`), bổ sung đo thời gian phục hồi sau bão cho `E4` + chuẩn hóa cấu hình JVM (`-Xms/-Xmx`) & ghi chú Bulkhead pool/thread cho `E1`/`E5`, và chốt ngưỡng Đạt/Không đạt tường minh cho từng mục `E2`–`E6`.
- **Design Decisions:**
  - Mục `E1`–`E7` đang ở trạng thái `TODO` → theo rule `AGENTS.md` **không** tạo `AMD-nnn`; không sửa `docs/logs/tv2..4/`, `docs/design-pattern-research.md`, `kaggle/results/phase1-baseline/README.md` và chưa commit/push.
  - Chuẩn hóa tham chiếu build/checkout Phase 1 về `nhánh phase1-baseline (commit be5eb8a)` trong `docs/logs/workload-checklist.md` và `docs/phase2-improvements.md`.
  - Bổ sung phục hồi sau dừng bão cho `E4` (`<= 15s` về `0%` `503`), cân bằng `-Xms/-Xmx` giữa Phase 1 & Phase 2 trong `E1`/`E5` (kèm ghi chú Tomcat `120` & dual Hikari `20+8=28` chủ đích của Bulkhead), và chốt ngưỡng Đạt/Không đạt cho `E2`–`E6`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/workload-checklist.md`, `docs/phase2-improvements.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Thay tham chiếu build/checkout `Phase 1 (ed8be73)` thành `Phase 1 (nhánh phase1-baseline, commit be5eb8a)` tại `E1`, `E5` và Mục `8.1`/`8.2` của `docs/phase2-improvements.md`.
  - Bổ sung yêu cầu cố định `-Xms/-Xmx` khi chạy A-B-A-B và ghi chú Tomcat `120` + dual Hikari `20+8=28` chủ đích Bulkhead vào `E1`/`E5`; bổ sung đo thời gian phục hồi sau dừng bão (`<= 15s` về `0%` `503`) vào `E4`.
  - Bổ sung cụm **Ngưỡng Đạt** tường minh cho từng mục `E2`–`E6` trên cả `docs/logs/workload-checklist.md` và Bảng `8.2` của `docs/phase2-improvements.md`.
- **Verification:**
  - Script PowerShell: `Master: Total=43 Checked=27 Unchecked=16 TopoViolations=0`; `ed8be73: Master=0 P2BuildRefs=0 | be5eb8a: Master=2 P2=7`; `Thresholds: Master=5 P2=5 | Rec<=15s: Master=True P2=True | Rec<=30s: Master=True P2=True`; `XmsParity: Master=4 P2=3 | HasAMD004=False | OtherTVChanges=0`.

---

## [LOG-TV1-008] Bổ sung Giao thức Đo chung trên Kaggle cho Giai đoạn 5 (`E1`, `E3`, `E5`, `E7`)

- **Timestamp:** 2026-12-10 22:32 → 22:36 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `2651ffd` (nhánh `lam`)
- **Request:** Bổ sung các yếu tố bắt buộc khi chạy benchmark trên Kaggle Notebook để GĐ5 đủ sức chứng minh thuộc tính phi chức năng so với Phase 1: chạy lặp `n >= 3`, warm-up, reset dữ liệu, xen kẽ A-B-A-B, ghi môi trường, goodput, CPU/RAM theo tiến trình (kể cả k6), thời gian phục hồi Redis, ngưỡng đạt/không đạt.
- **Design Decisions:**
  - Giữ nguyên `43` mục (không thêm `E8`); chỉ mở rộng mô tả `E1` (giao thức đo chung), `E3` (thời gian phục hồi sau khi Redis bật lại), `E5` (goodput, CPU/RAM trên mỗi đơn vị goodput, step-load có giới hạn) và `E7` (bảng kết luận đạt/không đạt).
  - Các mục đều đang `TODO` → **không** tạo `AMD-nnn`; không sửa `docs/logs/tv2..4/` (`E1`, `E3`, `E5`, `E7` thuộc TV2–TV4, các thành viên tự đồng bộ checklist riêng).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/workload-checklist.md`, `docs/phase2-improvements.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Thêm khối **Giao thức Đo chung trên Kaggle** (8 yêu cầu) dưới cổng Giai đoạn 5 trong `docs/logs/workload-checklist.md` và sau bảng `8.2` trong `docs/phase2-improvements.md`.
  - Mở rộng `E1` (hàm benchmark dùng chung, `env.json`, cách chạy Phase 1 cùng seed/chuỗi request), `E3` (thời gian phục hồi sau khi bật lại `redis-server`), `E5` (goodput, CPU/RAM trên mỗi 100 request hợp lệ/giây, step-load có giới hạn), `E7` (bảng kết luận đạt/không đạt, median ± độ lệch, mục Hạn chế của thí nghiệm); đồng bộ các dòng `E1`, `E3`, `E5`, `E7` trong bảng `8.2`.
- **Verification:**
  - Script PowerShell: `Master: Total=43 Checked=27 TopoViolations=0`; `ProtocolInChecklist=True ProtocolInP2=True Goodput=3 Recovery=True`; `AMD004=False`; `OtherTV=0` (không sửa `docs/logs/tv2..4/`).

---

## [LOG-TV1-007] Đồng bộ Ma trận Bàn giao AMD-001..003, mở rộng scope E1/E3/E4 & chuyển E7 sang TV2

- **Timestamp:** 2026-12-10 20:06 → 20:09 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1b30f1b` (nhánh `lam`, trên working tree có sẵn `LOG-TV1-001`..`006`)
- **Request:** Tiến hành đồng bộ 3 bảng `Handoff Impact Matrix` (`AMD-001`..`003`) và dọn chữ cũ trong `docs/phase2-improvements.md` & `docs/logs/workload-checklist.md`; đồng thời mở rộng scope `E1`, `E3`, `E4` theo `AMD-001`/`AMD-002` và chuyển `E7` từ `TV1` sang `TV2` để tái cân bằng tải Giai đoạn 4–5.
- **Design Decisions:**
  - Không tạo `AMD-004` và không gắn `- **Amendment (...):**` vì không sửa code/cấu hình thuộc mục đã chốt `DONE` (`E1`, `E3`, `E4`, `E7` đều đang `TODO`).
  - Đồng bộ toàn bộ 3 bảng `Handoff Impact Matrix` trong `docs/logs/amendments-log.md` (`AMD-003`, `AMD-002`, `AMD-001`) theo phân công mới (`TV1`: `T4.5`, `T4.6`, `T1.6`, `V1`, `V3`, `V5`, `E2`; `TV2`: `V2`, `E3`, `E7`; `TV3`: `V4`, `E1`, `E4`; `TV4`: `V6`, `E5`, `E6`).
  - Mở rộng mô tả `E1`, `E3`, `E4` để phủ cơ chế Ops Bulkhead (`AMD-001`) và Cache-Aside Single-Flight/Sentinel (`AMD-002`), đồng thời chuyển `E7` sang `TV2` (`Bước 5F — Track TV2`) nhằm cân bằng số mục còn lại thành `TV1: 7`, `TV2: 3`, `TV3: 3`, `TV4: 3`.
  - Không chỉnh sửa `docs/logs/tv2..4/` để tuân thủ quy tắc chống xung đột nhánh cá nhân.
- **Planned / Changed Files:**
  - `[MODIFY]` `AGENTS.md`, `docs/logs/amendments-log.md`, `docs/logs/workload-checklist.md`, `docs/phase2-improvements.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log,workload-checklist}.md`
- **Summary of Changes:**
  - Cập nhật `AGENTS.md` (`E7 → TV2`), đồng bộ cả 3 bảng `Handoff Impact Matrix` trong `docs/logs/amendments-log.md` (`AMD-001`..`003`), dọn nhãn cũ ở `docs/phase2-improvements.md` (`TV4`, `TV2`, bảng `7.1`, `8.2`, thứ tự merge) và `docs/logs/workload-checklist.md` (`Track TV2`), mở rộng mô tả `E1`, `E3`, `E4` theo `AMD-001`/`AMD-002`, chuyển `E7` (`Bước 5F`) sang `TV2` và cập nhật `docs/logs/tv1/workload-checklist.md` (`13` mục, `6/13`, `46%`).
- **Verification:**
  - Script PowerShell kiểm tra: `Master: Total=43 Checked=27 Unchecked=16 TopoViolations=0 E7=TV2 (TODO)`; `Remaining TODO by owner: TV1=7 TV2=3 TV3=3 TV4=3`; `TV1: Total=13 Checked=6 Unchecked=7 HasE7=False`; `Amendments: HasAMD004=False StaleTV2Col2=0 StaleTV3Col2=0 E7InTV2Rows=3`; `Phase2DocsStale=False OtherTVChangesCount=0`.

---

## [LOG-TV1-006] Chuyển nghiệm thu KPI độ trễ Kaggle (`V1`) sang `TV1`

- **Timestamp:** 2026-12-10 20:02 → 20:04 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1b30f1b` (nhánh `lam`, trên working tree có sẵn `LOG-TV1-001`..`005`)
- **Request:** Chuyển mục nghiệm thu `V1` (độ trễ k6 trên Kaggle CPU `P95 < 500 ms`, `P99 < 1.200 ms`) từ `TV3` sang `TV1`.
- **Design Decisions:**
  - `V1` đang ở trạng thái `TODO`, nên theo rule mới trong `AGENTS.md` **không** tạo entry `AMD-nnn` trong `docs/logs/amendments-log.md`.
  - Di chuyển `V1` (`Owner: TV1 | Depends on: T4.6`) sang `Bước 4A — Track TV1` trong `docs/logs/workload-checklist.md` (ngay sau `T4.6`, cùng `V3`, `V5`), cập nhật `AGENTS.md`, `docs/logs/tv1/workload-checklist.md` (`14` mục, `6/14`) và `docs/phase2-improvements.md` (Mục `8.2`).
  - Không sửa `docs/logs/tv2..4/` *(nhắc `TV3` bỏ `V1` khỏi `docs/logs/tv3/workload-checklist.md` trên nhánh của mình)*.
- **Planned / Changed Files:**
  - `[MODIFY]` `AGENTS.md`, `docs/logs/workload-checklist.md`, `docs/logs/tv1/workload-checklist.md`, `docs/phase2-improvements.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật `AGENTS.md` (`V1 → TV1`), di chuyển `V1` từ `Bước 4C` sang `Bước 4A` trong `docs/logs/workload-checklist.md`, bổ sung `V1` vào `docs/logs/tv1/workload-checklist.md` (`6/14`, `43%`) và đồng bộ ghi chú Mục `8.2` của `docs/phase2-improvements.md`.
- **Verification:**
  - Script PowerShell kiểm tra: `Master: Total=43 Checked=27 Unchecked=16 TopoViolations=0 V1=TV1 Step=Bước 4A — Track TV1: Đóng gói Hạ tầng Kaggle, Chạy k6/ZAP, Xác minh Đồng thời & Nghiệm thu KPI (V1, V3, V5)`; `TV1: Total=14 Checked=6 Unchecked=8`; `amendments-log.md` không có `AMD-004`; `git status -s` xác nhận `0` thay đổi trong `docs/logs/tv2..4/`.

---

## [LOG-TV1-005] Chuyển công việc Kaggle Giai đoạn 4 (`T4.5`, `T4.6`) sang `TV1` & làm rõ Rule `AMD-nnn`

- **Timestamp:** 2026-12-10 19:57 → 20:00 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1b30f1b` (nhánh `lam`, trên working tree có sẵn `LOG-TV1-001`..`004`)
- **Request:** Chuyển phần việc Kaggle Giai đoạn 4 (`T4.5`, `T4.6`) về cho `TV1` phụ trách, đồng thời cập nhật rule để **không** thêm entry `AMD-nnn` khi chỉ sửa các mục checklist chưa hoàn thành (`TODO` / `IN_PROGRESS` / `BLOCKED`).
- **Design Decisions:**
  - Cập nhật `AGENTS.md`, `GEMINI.md` và `docs/logs/amendments-log.md` làm rõ: **chỉ ghi `AMD-nnn`** khi thay đổi tác động vào hạng mục/cột mốc đã chốt `DONE`; sửa mô tả/phân công trên mục `TODO`/`IN_PROGRESS`/`BLOCKED` chỉ ghi trong `docs/logs/tv{x}/changelog.md` (nên **không** tạo `AMD-004` cho `T4.5`/`T4.6`).
  - Đổi `Owner` của `T4.5`, `T4.6` sang `TV1` và đảo thứ tự Giai đoạn 4 thành `4A (TV1: T4.5, T4.6, T1.6, V3, V5)` → `4B (TV2: V2)` → `4C (TV3: V1, V4)` → `4D (TV4: V6)` để giữ đúng thứ tự phụ thuộc `T4.6 → V2`.
  - Đồng bộ `docs/logs/workload-checklist.md`, `docs/logs/tv1/workload-checklist.md` (`13` mục của TV1), `docs/phase2-improvements.md` và `AGENTS.md`; không chạm `docs/logs/tv2..4/` *(nhắc `TV2` bỏ `T4.5`/`T4.6` khỏi `docs/logs/tv2/workload-checklist.md` khi kéo nhánh)*.
- **Planned / Changed Files:**
  - `[MODIFY]` `AGENTS.md`, `GEMINI.md`, `docs/logs/amendments-log.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`, `docs/logs/tv1/workload-checklist.md`, `docs/phase2-improvements.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật quy tắc nhận diện `Owner` (`T4.5`/`T4.6 → TV1`) và ngoại lệ `AMD-nnn` (không ghi `AMD-nnn` cho mục chưa `DONE`) trong `AGENTS.md`, `GEMINI.md`, `docs/logs/amendments-log.md`.
  - Chuyển `T4.5`, `T4.6` sang `TV1` tại `Bước 4A` (và `V2` của `TV2` sang `Bước 4B`) trong `docs/logs/workload-checklist.md`, `docs/logs/tv1/workload-checklist.md` (`6/13`) và `docs/phase2-improvements.md`.
- **Verification:**
  - Script PowerShell kiểm tra: `Master: Total=43 Checked=27 Unchecked=16 TopoViolations=0 T4.5=TV1 T4.6=TV1 V2=TV2`; `TV1: Total=13 Checked=6 Unchecked=7`; `amendments-log.md` không có `AMD-004`; `git status -s` xác nhận `0` thay đổi trong `docs/logs/tv2..4/`.

---

## [LOG-TV1-004] Chuyển `T1.6` sang chỉ xác minh tính đúng & dọn code/schema đối chiếu thừa

- **Timestamp:** 2026-12-10 19:49 → 19:51 (+07:00)
- **Status:** `IN_PROGRESS` *(Đã hoàn tất & verify toàn bộ non-Docker `116/116` + kiểm tra tĩnh SQL/Java `0` match; giữ `IN_PROGRESS` chờ Docker Desktop để chạy lại `DatabaseDesignTests` trước khi đóng `DONE`)*
- **Baseline Commit:** `1b30f1b` (nhánh `lam`, trên working tree có sẵn `LOG-TV1-001`..`003`)
- **Request:** Sửa mục `T1.6` chỉ xác minh tính đúng đắn/độ bền cơ chế chính (**Pessimistic Locking + Lock Ordering + Idempotency + Azure Retry**), không đối chiếu Optimistic Locking hay Atomic Conditional Update; dọn các phần schema/code/test dư thừa chuẩn bị cho việc đối chiếu trước đây.
- **Design Decisions:**
  - Dọn triệt để cột `foods.version` & `orders.version` chưa dùng trong `schema.sql`, `01_p2_order_concurrency_idempotency.sql` và `DatabaseDesignTests.java` (giữ nguyên `carts.cart_revision`, `ck_foods_stock_non_negative`, `idempotency_keys`).
  - Bỏ nhánh `OptimisticLockException` trong `TransientRetryExecutor`, bỏ cụm `optimistic conflict` trong comment `GlobalErrors`, cập nhật `RetryPolicyTest`.
  - Cập nhật `T1.6` (`Depends on: T1.5`) & `E2` trong `workload-checklist.md`, `tv1/workload-checklist.md` và đồng bộ `docs/phase2-improvements.md`; ghi `AMD-003` vào `docs/logs/amendments-log.md` kèm Amendment dưới `C1`, `T1.7`, `T2.6`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log,workload-checklist}.md`, `docs/logs/{amendments-log,workload-checklist}.md`, `docs/phase2-improvements.md`
  - `[MODIFY]` `src/main/resources/db/schema.sql`, `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql`
  - `[MODIFY]` `src/main/java/org/example/platform/resilience/TransientRetryExecutor.java`, `src/main/java/org/example/common/GlobalErrors.java`
  - `[MODIFY]` `src/test/java/org/example/{DatabaseDesignTests,RetryPolicyTest}.java`
- **Summary of Changes:**
  - Gỡ bỏ `foods.version`, `orders.version` và nhánh `OptimisticLockException`; đồng bộ `T1.6`, `E2` và `docs/phase2-improvements.md`; ghi `AMD-003` vào `docs/logs/amendments-log.md` cùng Ma trận Bàn giao `TV1`–`TV4`.
- **Verification:**
  - Backend non-Docker: `.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheRedisTest,!MenuQueryExplainTest,!MenuCacheAndQueryTest,!OrderConcurrencyTest"` → **PASS `116/116`** (`RetryPolicyTest` `9/9`, `ArchitectureTest` `5/5`, `Phase2ContractsTest` `6/6`).
  - Static check: `0` match `` `version` `` trong `schema.sql` & `01_p2_*`, `0` match `OptimisticLock` trong `src/main/java/`.
  - **Pending Docker Desktop:** `DatabaseDesignTests` đã compile sạch; chờ Docker Desktop để chạy kiểm chứng trên MySQL `8.4`.

---

## [LOG-TV1-003] Gia cố Cache-Aside thực đơn (`Single-Flight`, `NOT_FOUND` Sentinel & giữ `stock:all`)

- **Timestamp:** 2026-12-10 19:38 → 19:42 (+07:00)
- **Status:** `IN_PROGRESS` *(Đã hoàn tất & verify toàn bộ unit/ArchUnit non-Docker `116/116`; giữ `IN_PROGRESS` chờ bật Docker Desktop để chạy `MenuCacheRedisTest` & `MenuCacheAndQueryTest` trước khi đóng `DONE`)*
- **Baseline Commit:** `1b30f1b` (nhánh `lam`, trên working tree có sẵn `LOG-TV1-001` & `LOG-TV1-002`)
- **Request:** Chống Cache Stampede bằng in-JVM Single-Flight trong `MenuQueryService`, chống Cache Penetration bằng sentinel `NOT_FOUND` TTL 15s gắn theo `meta:version`, và bỏ `DEL stock:all` trong `evictStock` (mặc định `evict-stock-all-on-change: false`) để tránh bão xóa khi checkout liên tục.
- **Design Decisions:**
  - `MenuCachePort`: bổ sung `CacheLookup<T>` (`HIT`/`NOT_FOUND`/`MISS`) thuần Java và 4 default methods tương thích ngược.
  - `RedisMenuCacheAdapter`: lưu sentinel `"__NOT_FOUND__"` ngay trong key có version (`byteme:menu:meta:v{ver}:detail:{id}` & `cat:{id}`), tính hit vào `byteme.menu.cache`; thêm `evictStockAllOnChange` mặc định `false` để `evictStock` chỉ xóa `stock:{foodId}`.
  - `MenuQueryService`: bọc tải DB `stock:all`, `stock:{id}` và `meta` bằng `ConcurrentHashMap<String, CompletableFuture<?>>` (`singleFlight`), không gọi `lookup*` lặp lại trong leader để giữ nguyên bộ đếm miss.
  - Ghi điều chỉnh `AMD-002` vào `docs/logs/amendments-log.md` và gắn `- **Amendment (...):**` dưới `T2.3`, `T2.4`, `T2.6` trong `docs/logs/workload-checklist.md` (không đụng `docs/logs/tv2..4/`).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`, `docs/logs/amendments-log.md`, `docs/logs/workload-checklist.md`
  - `[MODIFY]` `src/main/java/org/example/service/{MenuCachePort,MenuQueryService}.java`
  - `[MODIFY]` `src/main/java/org/example/platform/cache/RedisMenuCacheAdapter.java`, `src/main/java/org/example/platform/config/RedisCacheConfiguration.java`, `src/main/resources/application.yml`
  - `[MODIFY]` `src/test/java/org/example/{MenuQueryServiceTest,RedisCacheConfigurationTest,MenuCacheRedisTest,MenuCacheAndQueryTest}.java`
- **Summary of Changes:**
  - Hoàn thiện in-JVM Single-Flight + negative-cache sentinel `"__NOT_FOUND__"` TTL `15s` trong `MenuQueryService` / `RedisMenuCacheAdapter` và cờ `byteme.cache.evict-stock-all-on-change: false`.
  - Ghi `AMD-002` vào `docs/logs/amendments-log.md` kèm Ma trận Bàn giao cho `TV2`/`TV3` và gắn Amendment dưới `T2.3`, `T2.4`, `T2.6`.
- **Verification:**
  - Backend non-Docker: `.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheRedisTest,!MenuQueryExplainTest,!MenuCacheAndQueryTest,!OrderConcurrencyTest"` → **PASS `116/116`** (`MenuQueryServiceTest` `8/8`, `RedisCacheConfigurationTest` `8/8`, `MenuCacheInvalidationTest` `2/2`, `ArchitectureTest` `5/5`, `Phase2ContractsTest` `6/6`).
  - **Pending Docker Desktop:** `MenuCacheRedisTest` & `MenuCacheAndQueryTest` đã compile sạch; chờ Docker Desktop để chạy verify trên Redis `7-alpine` + MySQL `8.4` Testcontainers.

---

## [LOG-TV1-002] Chốt mốc Giai đoạn 1–3, Lập `amendments-log.md` & Nâng cấp Chia tách Bulkhead bảo vệ `EMPLOYEE`/`ADMIN`

- **Timestamp:** 2026-12-10 18:45 → 19:00 (+07:00)
- **Status:** `IN_PROGRESS` *(Đã hoàn tất & verify toàn bộ code, rule, k6 và kiểm thử không cần Docker; giữ `IN_PROGRESS` chờ bật Docker Desktop để chạy full Testcontainers trước khi đóng `DONE`)*
- **Baseline Commit:** `1b30f1b` (nhánh `lam`, trên working tree có sẵn `LOG-TV1-001`)
- **Request:** Chốt cột mốc hoàn thành 3 giai đoạn đầu (`27/43`), nâng cấp chia tách Bulkhead (Phương án B) để `EMPLOYEE`/`ADMIN` hoạt động mượt mà vào giờ cao điểm, tạo file log điều chỉnh riêng (`docs/logs/amendments-log.md`) và bổ sung rule bắt buộc ghi nhận khi sửa phần việc đã chốt `DONE`.
- **Design Decisions:**
  - Tạo [docs/logs/amendments-log.md](../amendments-log.md) (`AMD-001`) và cập nhật `AGENTS.md` + `GEMINI.md` bắt buộc ghi `AMD-nnn` kèm dòng `- **Amendment (...):**` dưới từng mục `DONE` bị tác động trong `docs/logs/workload-checklist.md`; vẫn giữ nguyên vùng `docs/logs/tv2..4/` không chạm tới.
  - Đồng bộ bảng *Tổng quan Tiến độ* trong `docs/logs/workload-checklist.md` (`GĐ3: 5/5 (100%)`, `Tổng: 27/43 (63%)`) và gắn `Amendment (AMD-001 / LOG-TV1-002)` dưới `T1.7`, `T3.4`, `T3.5`, `T3.6`, `T4.2`.
  - **Phương án B (tương thích 1 `gatekeeper.jar` + 1 `application.jar` trên Kaggle `T4.5`):** Dual HikariCP DataSource (`byteme-public-pool=20`, `byteme-ops-pool=8`) + `LazyConnectionDataSourceProxy`; `TrafficLaneBulkheadFilter` & `EdgeBulkheadFilter` giới hạn `auth`/`search`/`customer_write` và miễn trừ `EMPLOYEE`/`ADMIN`; tách `RetryLane.OPS` trong `TransientRetryExecutor`; Staff JWT TTL `28800s`; thêm `employee_ops`/`admin_ops` vào `k6-mixed-load.js`.
- **Planned / Changed Files:**
  - `[NEW]` `docs/logs/amendments-log.md` (`AMD-001`)
  - `[MODIFY]` `AGENTS.md`, `GEMINI.md`, `docs/logs/workload-checklist.md`, `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[NEW]` `src/main/java/org/example/platform/config/{BulkheadProperties,DualPoolRoutingDataSource,BulkheadDataSourceConfiguration}.java`
  - `[NEW]` `src/main/java/org/example/platform/web/TrafficLaneBulkheadFilter.java`
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeBulkheadFilter.java`
  - `[MODIFY]` `src/main/java/org/example/config/SecurityConfiguration.java`, `src/main/resources/{application.yml,application-test.yml}`
  - `[MODIFY]` `src/main/java/org/example/platform/resilience/{RetryPolicyProperties,TransientRetryExecutor}.java`
  - `[MODIFY]` `src/main/java/org/example/platform/security/LocalRsaTokenIssuer.java`, `src/main/java/org/example/platform/config/AdapterConfiguration.java`
  - `[MODIFY]` `src/main/java/org/example/controller/{OrderController,FoodController}.java`
  - `[MODIFY]` `gatekeeper/src/main/java/org/example/gatekeeper/security/PublicKeyJwtVerifier.java`, `filter/{GatekeeperHeaders,EdgeJwtVerificationFilter}.java`, `config/{GatekeeperProperties,GatekeeperConfiguration}.java`, `gatekeeper/src/main/resources/application.yml`
  - `[MODIFY]` `kaggle/script/{k6-mixed-load.js,k6-report-template.md,README.md}`
  - `[NEW]` `src/test/java/org/example/{TrafficLaneBulkheadFilterTest,DualPoolRoutingDataSourceTest,OpsBulkheadIsolationIntegrationTest}.java`, `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperBulkheadE2eTest.java`
  - `[MODIFY]` `src/test/java/org/example/{AdaptersTest,RetryPolicyTest}.java`
- **Summary of Changes:**
  - Triển khai đầy đủ 5 trụ cột Phương án B (Dual HikariCP, Backend Lane Bulkhead, Gatekeeper Edge Bulkhead, Ops Retry Budget, Staff TTL 8h), mở rộng k6 Mixed-Load và bổ sung bộ unit + E2E tests.
  - Khởi tạo `docs/logs/amendments-log.md` (`AMD-001`) làm đầu mối bàn giao cho `TV2`/`TV3`/`TV4` và cập nhật `AGENTS.md` / `GEMINI.md` để chuẩn hóa quy trình điều chỉnh phần việc đã chốt (chi tiết xem Ma trận Bàn giao tại `docs/logs/amendments-log.md`).
- **Verification:**
  - Backend non-Docker: `.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheRedisTest,!MenuCacheInvalidationTest,!MenuQueryExplainTest,!MenuCacheAndQueryTest,!OrderConcurrencyTest"` → **PASS `111/111`** (`ArchitectureTest` 5/5, `AdaptersTest` 3/3, `RetryPolicyTest` 9/9, `TrafficLaneBulkheadFilterTest` 2/2, `DualPoolRoutingDataSourceTest` 1/1).
  - Gatekeeper non-Docker & Package: `.\mvnw.cmd -f gatekeeper/pom.xml test package "-Dtest=!GatekeeperRedisRateLimitIntegrationTest"` → **PASS `7/7`** (`GatekeeperApplicationTest` 1/1, `GatekeeperE2eTest` 5/5, `GatekeeperBulkheadE2eTest` 1/1) và build thành công `gatekeeper/target/gatekeeper.jar`.
  - k6 script: `node --input-type=module --check` & dry-run stub `buildMixedLoadReport` → **PASS**.
  - **Pending Docker Desktop:** Chưa chạy được `OpsBulkheadIsolationIntegrationTest`, `GatekeeperRedisRateLimitIntegrationTest` và các bài Testcontainers khác do Docker Desktop chưa chạy trong phiên hiện tại.

---

## [LOG-TV1-001] Xác thực & cập nhật kế hoạch đối chiếu khóa (phục vụ chốt thiết kế `T1.6`)

- **Timestamp:** 2026-12-10 16:56 → 16:58 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `3d54d2b` (nhánh `lam`)
- **Request:** Xác thực và cập nhật `docs/phase2-comparison-plan.md` để TV1 đọc và chốt các quyết định kỹ thuật trước khi triển khai `T1.6`.
- **Design Decisions:**
  - Sửa 5 điểm sai/lỗi thời (`stock_quantity`, mốc `3d54d2b`, đầy đủ điểm dùng `findByIdForUpdate`, diễn đạt InnoDB X-lock của C, đổi phân công `T4.5`/`T4.6` sang `TV2` theo `LOG-025`).
  - Bổ sung 4 cạm bẫy kỹ thuật (tách Safety vs Liveness ở `OrderConcurrencyTest` cho O, rủi ro `@Modifying(clearAutomatically = true)` detach `Order`/`IdempotencyKey` và `ArchitectureTest` cho C, tác động `@Version` lên `Phase2ContractsTest:82` & chiến lược P, cách đo chỉ số InnoDB từ MySQL và hành vi HTTP `404` khi Micrometer counter lazy chưa phát sinh).
  - Bổ sung bảng 6 quyết định mở (Phương án A/B) ở Mục 7 để TV1 chọn; giữ nguyên `T1.6` ở trạng thái `TODO`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/phase2-comparison-plan.md`
  - `[MODIFY]` `docs/logs/tv1/changelog.md`
  - `[MODIFY]` `docs/logs/tv1/codebase-log.md`
- **Summary of Changes:**
  - Cập nhật `docs/phase2-comparison-plan.md`: sửa cột `stock_quantity` ở chiến lược C, nâng mốc hiện trạng lên `3d54d2b` kèm liệt kê đầy đủ `findByIdForUpdate` trong `FoodService` và `OrderService`, làm rõ điều kiện công bằng cho P, tách Safety vs Liveness ở Tầng 1, bổ sung nguồn đo `Innodb_row_lock%` / `innodb_metrics` ở Mục 5, bổ sung rủi ro JPA context/`clearAutomatically`/constructor `Food`/`@Version`/InnoDB X-lock ở Mục 6, thay Mục 7 thành bảng 6 quyết định mở (A/B) kèm phân công `T4.5`/`T4.6` của `TV2`, và bổ sung lưu ý HTTP `404` Micrometer lazy + phạm vi `/api/foods/search` ở Mục 9.
- **Verification:**
  - `Select-String` trên `docs/phase2-comparison-plan.md`: 0 kết quả khớp `SET stock =` và `TV4 ở T4.5`; khớp đầy đủ `stock_quantity`, `3d54d2b`, `TV2`, `clearAutomatically`, `Innodb_row_lock`, `404`.
  - `git status -s` & `git diff --stat`: chỉ sửa đúng 3 file dự kiến (`docs/phase2-comparison-plan.md`, `docs/logs/tv1/changelog.md`, `docs/logs/tv1/codebase-log.md`); các file log tổng và `docs/logs/tv2..4/` không bị chạm tới; trạng thái working tree có sẵn (`D docs/Project KTPM.md`, `?? HELP.md`) giữ nguyên.
