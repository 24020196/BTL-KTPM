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
