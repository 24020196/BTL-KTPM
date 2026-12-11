# Nhật ký Điều chỉnh Phần việc Đã Chốt (Amendments & Handoff Log)

> [← Quay lại README chính](../../README.md) | [Xem Nhật ký Thay đổi (`changelog.md`)](./changelog.md) | [Xem Workload Checklist (`workload-checklist.md`)](./workload-checklist.md) | [Xem Bản đồ Mã nguồn (`codebase-log.md`)](./codebase-log.md)
> **Log riêng theo thành viên:** [TV1](./tv1/changelog.md) | [TV2](./tv2/changelog.md) | [TV3](./tv3/changelog.md) | [TV4](./tv4/changelog.md)

Tài liệu này theo dõi **mọi chỉnh sửa, mở rộng hoặc vá lỗi kỹ thuật** tác động vào các hạng mục hoặc cột mốc **đã chốt `DONE`** (đặc biệt các thay đổi hậu Giai đoạn 1–3 hoặc liên thành viên) để toàn bộ thành viên (`TV1`–`TV4`) nắm bắt ngay thay đổi mà không phải dò lại từng commit hay bộ log cá nhân.

## Quy ước Ghi nhận (`AMD-nnn`)

Khi AI Agent hoặc thành viên sửa đổi mã nguồn/cấu hình thuộc phần việc đã chốt `DONE` trong [workload-checklist.md](./workload-checklist.md), bắt buộc bổ sung một entry mới lên đầu danh sách bên dưới với đầy đủ các trường:
- *(Lưu ý: Chỉ ghi `AMD-nnn` cho phần việc đã chốt `DONE`. Khi chỉ sửa mô tả, phạm vi hoặc phân công mục checklist chưa hoàn thành `TODO`/`IN_PROGRESS`/`BLOCKED`, không tạo `AMD-nnn` tại đây mà chỉ ghi trong `docs/logs/tv{x}/changelog.md`.)*
- **Timestamp**: Thời gian thực hiện (`YYYY-MM-DD HH:mm (+07:00)`)
- **Author / Branch**: Thành viên thực hiện & nhánh git
- **Related LOG**: Mã log chi tiết trong `docs/logs/tv{x}/changelog.md`
- **Affected Finalized Items**: Danh sách mã việc đã `DONE` chịu tác động trực tiếp
- **Verification Status**: Trạng thái kiểm chứng trung thực (`VERIFIED_FULL` | `VERIFIED_NON_DOCKER` | `ROLLED_BACK`)
- **Summary of Technical Changes**: Tóm tắt 5W/1H những gì đã thay đổi và lý do
- **Changed Files & Configs**: Danh sách file/cấu hình/env var mới hoặc thay đổi
- **Handoff Impact Matrix (`TV1`–`TV4`)**: Tác động và việc cần làm tiếp cho từng thành viên ở giai đoạn sau
- **Verification Evidence**: Lệnh kiểm thử đã chạy và kết quả thực tế (ghi rõ phạm vi nếu thiếu Docker)

---

## [AMD-005] Sửa assertion luôn fail trong `OpsBulkheadIsolationIntegrationTest`

- **Timestamp:** 2026-12-11 11:27 (+07:00)
- **Author / Branch:** `TV2` (làm thay `TV1`, nhánh `fix/tv2-ops-bulkhead-test`)
- **Related LOG:** `LOG-TV2-002` ([docs/logs/tv2/changelog.md](./tv2/changelog.md))
- **Affected Finalized Items:** `T3.5` *(test của điều chỉnh `AMD-001`)*
- **Verification Status:** `VERIFIED_FULL`

### 1. Summary of Technical Changes
Test đọc gauge `byteme.bulkhead.lane.active{lane=ops}` qua `/actuator/metrics` bằng token `ADMIN`. `TrafficLaneBulkheadFilter` đếm mọi request `ADMIN` vào làn `ops`, nên lúc đọc gauge luôn là `1` và assertion `0.0` luôn fail. Test nay đọc thẳng từ `MeterRegistry`. Filter và cấu hình không đổi. `AMD-001` được kiểm chứng khi chưa chạy bộ test cần Docker nên lỗi chưa lộ ra.

### 2. Changed Files & Configs
- `src/test/java/org/example/OpsBulkheadIsolationIntegrationTest.java`

### 3. Handoff Impact Matrix (`TV1`–`TV4`)

| Thành viên | Điểm cần nắm |
| :--- | :--- |
| **TV1, TV3** | Gauge làn `ops` đọc qua Actuator luôn gồm chính request đang đọc; giá trị `1` trong `telemetry-snapshot.json` không phải rò rỉ permit. |
| **TV2** | Không cần làm thêm. |
| **TV4** | Điều kiện "full `./mvnw test` pass" của `V6` đã thỏa tại nhánh này. |

### 4. Verification Evidence
- `./mvnw test` → `180/180` PASS; `./mvnw -f gatekeeper/pom.xml test` → `8/8` PASS.

---

## [AMD-004] Kích hoạt thật Dual HikariCP (`BulkheadDataSourceConfiguration`) & Bổ sung `p(99)` cho `k6-mixed-load.js`

- **Timestamp:** 2026-12-10 23:25 → 2026-12-11 00:21 (+07:00)
- **Author / Branch:** `TV1` (nhánh `lam`)
- **Related LOG:** `LOG-TV1-012` ([docs/logs/tv1/changelog.md](./tv1/changelog.md))
- **Affected Finalized Items:** `T3.5`, `T3.6` *(sửa 2 lỗi kỹ thuật phát hiện từ smoke test `T4.5` đối với điều chỉnh `AMD-001` & kịch bản `k6-mixed-load.js`)*
- **Verification Status:** `VERIFIED_NON_DOCKER` *(đã pass `118/118` non-Docker gồm `ArchitectureTest` `5/5` & `DualPoolRoutingDataSourceTest` `3/3`; đã pass `node --check` trên `k6-mixed-load.js`; đã xác minh sống trên Kaggle CPU: `backend.log` & `/actuator/metrics/hikaricp.connections.max` ghi nhận cả 2 pool `byteme-public-pool=20.0` và `byteme-ops-pool=8.0`, và `p(99)` trong `k6-mixed-load-summary.json` trả giá trị thực > 0 ms; `OpsBulkheadIsolationIntegrationTest` chờ Docker Desktop)*

### 1. Summary of Technical Changes
1. **Sửa điều kiện kích hoạt Dual HikariCP trong `BulkheadDataSourceConfiguration.java` (`T3.5` / `AMD-001`):**
   - Trước đây, `@ConditionalOnBean(DataSourceProperties.class)` trên `@Bean dualPoolRegistry(...)` luôn đánh giá `false` vì `BulkheadDataSourceConfiguration` được nạp trước `DataSourceAutoConfiguration`, khiến backend rơi âm thầm về 1 pool mặc định `HikariPool-1` (`max=10`) thay vì 2 pool cô lập `20 + 8`.
   - Sửa lại bằng `@EnableConfigurationProperties({BulkheadProperties.class, DataSourceProperties.class})`, `@ConditionalOnProperty(name = "byteme.bulkhead.datasource.dual-pool-enabled", havingValue = "true", matchIfMissing = true)` và `@Conditional(BulkheadDataSourceConfiguration.HasResolvedDatasourceUrlCondition.class)` (chỉ kích hoạt khi `spring.datasource.url` resolve thành JDBC URL hợp lệ, giữ an toàn cho `@WebMvcTest`).
   - Bổ sung 2 test mới (`configurationBacksOffWithoutResolvedUrlOrWhenDisabled`, `datasourceUrlConditionMatchesOnlyResolvedJdbcUrls`) trong `DualPoolRoutingDataSourceTest.java`.
2. **Bổ sung `p(99)` vào `summaryTrendStats` trong `kaggle/script/k6-mixed-load.js` (`T3.6`):**
   - Bổ sung `summaryTrendStats: ["avg", "min", "med", "max", "p(90)", "p(95)", "p(99)"]` vào `export const options` để `handleSummary`/`buildMixedLoadReport` xuất đúng giá trị `P99` thực tế thay vì `0.0 ms`.

### 2. Changed Files & Configs
- **Logs:** `docs/logs/amendments-log.md`, `docs/logs/workload-checklist.md` (chỉ gắn Amendment dưới `T3.5` và `T3.6`), `docs/logs/tv1/{changelog,codebase-log,workload-checklist}.md`
- **Backend & Tests:** `src/main/java/org/example/platform/config/BulkheadDataSourceConfiguration.java`, `src/test/java/org/example/DualPoolRoutingDataSourceTest.java`
- **k6 Script:** `kaggle/script/k6-mixed-load.js`

### 3. Handoff Impact Matrix (`TV1`–`TV4`)

| Thành viên | Phần việc liên quan | Điểm thay đổi cần nắm & hành động tiếp theo |
| :--- | :--- | :--- |
| **TV1** | `T4.6`, `T1.6`, `V1`, `V3`, `V5`, `E2` | Đã xác minh trên Kaggle CPU cả 2 pool `byteme-public-pool` (`20`) & `byteme-ops-pool` (`8`) và `P99` thực trên `k6-mixed-load.js`; tiếp tục chạy nốt lượt Kaggle hoàn chỉnh (kèm ZAP `-port 8090` + BOLA early-`413`) để đóng `T4.6`, `V1`, `V5`. |
| **TV2** | `V2`, `E3`, `E7` | Không cần sửa code; số liệu đối chiếu `E7` từ `k6-mixed-load.js` đã có đủ `P50`/`P95`/`P99` thực tế. |
| **TV3** | `V4`, `E1`, `E4` | Trong các thí nghiệm `E1`/`E4`, cờ `BYTEME_BULKHEAD_DUAL_POOL_ENABLED=true` nay kích hoạt đúng 2 pool `byteme-public-pool` (`20`) & `byteme-ops-pool` (`8`) thay vì `HikariPool-1` (`10`), và `k6-mixed-load.js` đã xuất đủ `P99`. |
| **TV4** | `V6`, `E5`, `E6` | Khi chạy cổng `V6` trên Docker, `OpsBulkheadIsolationIntegrationTest` và full `./mvnw test` kiểm chứng luôn cấu hình `BulkheadDataSourceConfiguration` đã sửa. |

### 4. Verification Evidence
- **Backend (non-Docker):** `.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheRedisTest,!MenuQueryExplainTest,!MenuCacheAndQueryTest,!OrderConcurrencyTest"` → **PASS `118/118`** (`ArchitectureTest` `5/5`, `DualPoolRoutingDataSourceTest` `3/3`).
- **k6 ES Module Check:** `Get-Content kaggle\script\k6-mixed-load.js -Raw | node --input-type=module --check` → **PASS** (exit `0`).
- **Kaggle CPU Live Verification (`PROFILE=full`):** `backend.log` xác nhận khởi tạo cả `byteme-public-pool` và `byteme-ops-pool` (`LazyConnectionDataSourceProxy`); `/actuator/metrics/hikaricp.connections.max` trả `20.0` và `8.0`; `k6-mixed-load-summary.json` xuất `P99` thật (`menu_read` P99 `570.0 ms`, `valid_requests` P99 `583.1 ms`, `ops_isolation` P99 `682.5 ms`).

---

## [AMD-003] Chuyển `T1.6` sang chỉ xác minh tính đúng & dọn code/schema đối chiếu thừa

- **Timestamp:** 2026-12-10 19:49 → 19:51 (+07:00)
- **Author / Branch:** `TV1` (nhánh `lam`)
- **Related LOG:** `LOG-TV1-004` ([docs/logs/tv1/changelog.md](./tv1/changelog.md))
- **Affected Finalized Items:** `C1`, `T1.7`, `T2.6` *(và cập nhật phạm vi `T1.6`, `E2` ở trạng thái `TODO` cùng `docs/phase2-improvements.md`)*
- **Verification Status:** `VERIFIED_NON_DOCKER` *(đã pass `116/116` non-Docker gồm `RetryPolicyTest` `9/9`, `ArchitectureTest` `5/5`, `Phase2ContractsTest` `6/6`; `DatabaseDesignTests` đã compile sạch và chờ Docker Desktop để chạy verify schema/upgrade SQL)*

### 1. Summary of Technical Changes
Theo chỉ đạo chốt phạm vi `T1.6` chỉ xác minh tính đúng đắn & độ bền của cơ chế khóa chính (**Pessimistic Locking + Lock Ordering + Idempotency + Azure Retry**), không đối chiếu Optimistic Locking hay Atomic Conditional Update:
1. **Dọn Schema & Upgrade SQL (`C1`):** Bỏ 2 cột chưa hề được Entity ánh xạ là `foods.version` và `orders.version` khỏi `src/main/resources/db/schema.sql`, `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` và `DatabaseDesignTests.java` (giữ nguyên `carts.cart_revision`, `ck_foods_stock_non_negative`, `idempotency_keys`).
2. **Dọn mã Retry & Test (`T1.7`):** Gỡ bỏ `OptimisticLockException` khỏi `TransientRetryExecutor.isTransient`, làm sạch comment trong `GlobalErrors`, và thay 3 mock optimistic trong `RetryPolicyTest` sang `PessimisticLockingFailureException`/`PessimisticLockException`.
3. **Đồng bộ Kế hoạch & Checklist (`T1.6`, `T2.6`, `E2`):** Sửa `T1.6` (`Depends on: T1.5`, bỏ phụ thuộc `T2.6`) và `E2` trong `docs/logs/workload-checklist.md`, `docs/logs/tv1/workload-checklist.md` và `docs/phase2-improvements.md` (ghi nhận việc loại bỏ nhánh đối chiếu & xóa `docs/phase2-comparison-plan.md`).

### 2. Changed Files & Configs
- **Logs & Docs:** `docs/logs/amendments-log.md`, `docs/logs/workload-checklist.md`, `docs/logs/tv1/{changelog,codebase-log,workload-checklist}.md`, `docs/phase2-improvements.md`
- **Database & Tests:** `src/main/resources/db/schema.sql`, `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql`, `src/test/java/org/example/DatabaseDesignTests.java`
- **Java & Retry Tests:** `src/main/java/org/example/platform/resilience/TransientRetryExecutor.java`, `src/main/java/org/example/common/GlobalErrors.java`, `src/test/java/org/example/RetryPolicyTest.java`

### 3. Handoff Impact Matrix (`TV1`–`TV4`)

| Thành viên | Phần việc liên quan | Điểm thay đổi cần nắm & hành động tiếp theo |
| :--- | :--- | :--- |
| **TV1** | `T4.5`, `T4.6`, `T1.6`, `V1`, `V3`, `V5`, `E2` | Chỉ cần thực hiện kiểm chứng tính đúng & độ bền Pessimistic Locking + Lock Ordering + Idempotency + Azure Retry cho `T1.6` (không cần dựng nhánh Optimistic/Atomic Conditional); khi đóng gói `kaggle/dataset/` (`T4.5`), copy bản `src/main/resources/db/schema.sql` mới nhất (đã bỏ `foods.version` & `orders.version`); khi bật Docker chạy full `.\mvnw.cmd test` sẽ verify luôn `DatabaseDesignTests` sau khi bỏ 2 cột `version`. |
| **TV2** | `V2`, `E3`, `E7` | Không còn phần việc phối hợp dựng nhánh đối chiếu khóa ở `T2.6`/`T1.6`; nhận thêm `E7` (tổng hợp báo cáo so sánh cuối GĐ5). **Lưu ý đồng bộ trên nhánh TV2:** tự gỡ `T4.5`/`T4.6`, thêm `E7`, và cập nhật `T2.6` → `DONE` trong `docs/logs/tv2/workload-checklist.md`. |
| **TV3** | `V4`, `E1`, `E4` | Không bị ảnh hưởng cấu trúc k6; `T1.6` không còn thay đổi cấu hình khóa ở runtime. **Lưu ý đồng bộ trên nhánh TV3:** tự gỡ `V1` (đã chuyển sang `TV1`) và cập nhật `T3.6` → `DONE` trong `docs/logs/tv3/workload-checklist.md`. |
| **TV4** | `V6`, `E5`, `E6` | Khi chạy cổng `V6` với Docker, `DatabaseDesignTests` sẽ kiểm chứng luôn schema mới không còn `foods.version` & `orders.version`. |

### 4. Verification Evidence
- **Backend (non-Docker):** `.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheRedisTest,!MenuQueryExplainTest,!MenuCacheAndQueryTest,!OrderConcurrencyTest"` → **PASS `116/116`** (`RetryPolicyTest` `9/9`, `ArchitectureTest` `5/5`, `Phase2ContractsTest` `6/6`, ...).
- **Static Check:** `Select-String` xác nhận `0` kết quả `` `version` `` trong `schema.sql` & `01_p2_order_concurrency_idempotency.sql`, và `0` kết quả `OptimisticLock` trong `src/main/java/`.
- **Pending Docker Desktop:** `DatabaseDesignTests` đã compile sạch; chờ Docker Desktop để chạy lại runtime assertion trên MySQL `8.4`.

---

## [AMD-002] Gia cố Cache-Aside thực đơn (`Single-Flight`, `NOT_FOUND` Sentinel & giữ `stock:all`)

- **Timestamp:** 2026-12-10 19:38 → 19:42 (+07:00)
- **Author / Branch:** `TV1` (nhánh `lam`)
- **Related LOG:** `LOG-TV1-003` ([docs/logs/tv1/changelog.md](./tv1/changelog.md))
- **Affected Finalized Items:** `T2.3`, `T2.4`, `T2.6`
- **Verification Status:** `VERIFIED_NON_DOCKER` *(đã pass `116/116` unit/ArchUnit/MockMvc non-Docker; `MenuCacheRedisTest` & `MenuCacheAndQueryTest` đã compile sạch và chờ bật Docker Desktop để verify trên Redis/MySQL thật)*

### 1. Summary of Technical Changes
Bổ sung 3 cơ chế phòng vệ Cache-Aside thực đơn để tránh nghẽn MySQL khi lưu lượng đọc/ghi tăng đột biến:
1. **Chống Cache Stampede (in-JVM Single-Flight trong `MenuQueryService`):**
   - Dùng `ConcurrentHashMap<String, CompletableFuture<?>>` thuần Java (giữ nguyên luật ArchUnit `5/5`) bọc bước nạp MySQL cho `stock:all` (`findActiveStock()`), `stock:{id}` và các key `meta:list`/`meta:detail` (kể cả chế độ bypass version `-1`). Các luồng đến cùng lúc dùng chung kết quả và tự dọn `inFlight.remove(key, created)` trong `finally`, unwrap `CompletionException` giữ nguyên `BusinessException` (`404`).
2. **Chống Cache Penetration (`__NOT_FOUND__` Sentinel theo `meta:version`):**
   - Lưu sentinel `"__NOT_FOUND__"` ngay trong `byteme:menu:meta:v{ver}:detail:{id}` và `byteme:menu:meta:v{ver}:cat:{id}` với TTL ngắn `15s` (`byteme.cache.not-found-ttl-seconds`, `BYTEME_CACHE_NOT_FOUND_TTL_SECONDS`).
   - Khi Admin thêm/sửa món hoặc danh mục (`MenuChangedEvent` → `INCR meta:version`), mọi sentinel cũ tự động vô hiệu. Lượt truy cập lặp vào ID/danh mục không tồn tại trả `404` tức thì từ Redis (tính `hit` vào `byteme.menu.cache`) với `0` SQL query.
3. **Giảm bão xóa `stock:all` khi checkout liên tục:**
   - Thêm cờ `byteme.cache.evict-stock-all-on-change` (`BYTEME_CACHE_EVICT_STOCK_ALL_ON_CHANGE`, mặc định `false`): `RedisMenuCacheAdapter.evictStock` chỉ `DEL stock:{foodId}` cho chi tiết món (`GET /api/foods/{id}` thấy tồn kho mới ngay lập tức), còn `byteme:menu:stock:all` được giữ ấm và tự làm mới theo TTL `2–3s` + Single-Flight để giữ hit ratio `>= 90%` dưới bão checkout.

### 2. Changed Files & Configs
- **Logs:** `docs/logs/amendments-log.md`, `docs/logs/workload-checklist.md`, `docs/logs/tv1/{changelog,codebase-log}.md`
- **Service & Ports (`org.example.service` — thuần Java):** `MenuCachePort.java` (`CacheLookup<T>`, default negative-cache methods), `MenuQueryService.java` (`singleFlight`, `inFlightCount()`, constructor 7 tham số giữ tương thích 6 tham số)
- **Cache Adapter & Config:** `RedisMenuCacheAdapter.java`, `RedisCacheConfiguration.java`, `src/main/resources/application.yml` (`byteme.cache.not-found-ttl-seconds: 15`, `byteme.cache.evict-stock-all-on-change: false`)
- **Tests:** `MenuQueryServiceTest.java`, `RedisCacheConfigurationTest.java`, `MenuCacheRedisTest.java`, `MenuCacheAndQueryTest.java`

### 3. Handoff Impact Matrix (`TV1`–`TV4`)

| Thành viên | Phần việc liên quan | Điểm thay đổi cần nắm & hành động tiếp theo |
| :--- | :--- | :--- |
| **TV1** | `T4.5`, `T4.6`, `T1.6`, `V1`, `V3`, `V5`, `E2` | Khi làm `T4.6`/`V1`, trong `k6-mixed-load.js` luồng `menu_read` (`GET /api/foods` + `/api/foods/{id}`) đã được chống stampede & bão `DEL stock:all` từ `checkout_contention`; mọi request `404` lặp lại vào ID không tồn tại cũng tính vào cache hit (`byteme.menu.cache{result="hit"}`). Khi bật Docker Desktop chạy full `.\mvnw.cmd test`, verify luôn cả `MenuCacheRedisTest`, `MenuCacheAndQueryTest` và `OpsBulkheadIsolationIntegrationTest` để đóng `LOG-TV1-002` & `LOG-TV1-003` sang `DONE`. |
| **TV2** | `V2`, `E3`, `E7` | Lưu ý hành vi mới khi nghiệm thu `V2` và chạy `E3` (Ablation Cache-Aside) + tổng hợp `E7`: mặc định `BYTEME_CACHE_EVICT_STOCK_ALL_ON_CHANGE=false` giữ `stock:all` sống theo TTL `3s` (tránh tụt hit ratio khi checkout dày); chi tiết `/api/foods/{id}` vẫn thấy tồn kho mới ngay; kiểm chứng thêm Single-Flight & `NOT_FOUND` sentinel (`TTL 15s`, `404` lặp lại tính vào `byteme.menu.cache{result="hit"}`). **Lưu ý đồng bộ trên nhánh TV2:** tự gỡ `T4.5`/`T4.6`, thêm `E7`, và cập nhật `T2.6` → `DONE` trong `docs/logs/tv2/workload-checklist.md`. |
| **TV3** | `V4`, `E1`, `E4` | Không cần điều chỉnh thêm trong harness `E1`/`E4` ngoài việc ghi nhận chỉ số `byteme.menu.cache` đã bao gồm sentinel `NOT_FOUND`. **Lưu ý đồng bộ trên nhánh TV3:** tự gỡ `V1` (đã chuyển sang `TV1`) và cập nhật `T3.6` → `DONE` trong `docs/logs/tv3/workload-checklist.md`. |
| **TV4** | `V6`, `E5`, `E6` | Khi chạy cổng `V6` trên Docker, full `./mvnw test` bao gồm bộ `MenuCacheRedisTest` & `MenuCacheAndQueryTest` đã cập nhật theo `evict-stock-all-on-change=false`. |

### 4. Verification Evidence
- **Backend (non-Docker):** `.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheRedisTest,!MenuQueryExplainTest,!MenuCacheAndQueryTest,!OrderConcurrencyTest"` → **PASS `116/116`** (`MenuQueryServiceTest` `8/8`, `RedisCacheConfigurationTest` `8/8`, `MenuCacheInvalidationTest` `2/2`, `ArchitectureTest` `5/5`, `Phase2ContractsTest` `6/6`, ...).
- **Pending Docker Desktop:** `MenuCacheRedisTest` & `MenuCacheAndQueryTest` đã compile sạch trong `test-compile`; chờ bật Docker Desktop để chạy verify trên Redis `7-alpine` + MySQL `8.4` Testcontainers.

---

## [AMD-001] Nâng cấp Chia tách Bulkhead bảo vệ `EMPLOYEE`/`ADMIN` (Phương án B) & Chốt mốc Giai đoạn 1–3

- **Timestamp:** 2026-12-10 18:45 → 19:00 (+07:00)
- **Author / Branch:** `TV1` (nhánh `lam`)
- **Related LOG:** `LOG-TV1-002` ([docs/logs/tv1/changelog.md](./tv1/changelog.md))
- **Affected Finalized Items:** `T1.7`, `T3.4`, `T3.5`, `T3.6`, `T4.2` *(đồng thời chốt đồng bộ bảng tổng tiến độ Giai đoạn 3 `5/5` (`100%`), tổng Phase 2 `27/43` (`63%`) trong [workload-checklist.md](./workload-checklist.md))*
- **Verification Status:** `VERIFIED_NON_DOCKER` *(tất cả test đơn vị, ArchUnit và Gatekeeper E2E không dùng Docker đã pass; bộ Testcontainers chờ chạy full khi bật Docker Desktop)*

### 1. Summary of Technical Changes
Ở mốc chốt 3 giai đoạn đầu, Bulkhead mới chỉ cô lập luồng Auth (`LoadSheddingFilter` `16` + `BulkheadPasswordHasher` `8`). Vào giờ cao điểm đặt món, lưu lượng `CUSTOMER`/Public (`GET /api/foods/search`, `/api/cart/**`, `POST /api/orders`) vẫn có thể chiếm cạn Tomcat threads, HikariCP pool (mặc định 10 kết nối) và Retry Budget dùng chung. Bản điều chỉnh này triển khai **Phương án B (tương thích chạy 1 `gatekeeper.jar` + 1 `application.jar` trên Kaggle `T4.5`)**:

1. **Dual HikariCP DataSource trong 1 JVM (`BulkheadProperties`, `DualPoolRoutingDataSource`, `BulkheadDataSourceConfiguration`):**
   - Tách 2 pool độc lập bọc qua `LazyConnectionDataSourceProxy` (cache hit không mượn JDBC connection): `byteme-public-pool` (`max=20`, test=`10`) cho `CUSTOMER`/Public và `byteme-ops-pool` (`max=8`, test=`4`) cho `ROLE_EMPLOYEE`/`ROLE_ADMIN`, `connection-timeout-ms=2500`.
2. **Backend Lane-based Bulkhead (`TrafficLaneBulkheadFilter`):**
   - Gắn sau `BearerTokenAuthenticationFilter` trong `SecurityConfiguration`: giới hạn non-blocking `search` (`20`) và `customer_write` (`50`) trả `503 SERVICE_OVERLOADED` + `Retry-After` + `Cache-Control: no-store`; **miễn trừ hoàn toàn `EMPLOYEE`/`ADMIN`**. Cấu hình `server.tomcat.threads.max=120` chừa ~28% headroom cho vận hành.
3. **Gatekeeper Edge Bulkhead (`EdgeBulkheadFilter` order `-150` + `PublicKeyJwtVerifier.verifyAndExtractRole`):**
   - Lưu `ATTR_USER_ROLE` từ JWT đã verify ở biên, giới hạn `auth` (`24` → `503 AUTH_BUSY`), `search` (`20` → `503 SERVICE_OVERLOADED`), `customer_write` (`50` → `503 SERVICE_OVERLOADED`), miễn trừ `EMPLOYEE`/`ADMIN`, giải phóng an toàn qua `.doFinally(...)`.
4. **Tách Ops Retry Budget (`TransientRetryExecutor`) & Staff JWT TTL (`8h`):**
   - Tách `RetryLane.OPS` (`opsBudget`, `executeOps`) khỏi `customerBudget` cho 4 thao tác `order.confirm`, `order.updateStatus`, `food.update`, `food.delete` kèm tag `lane` trên `byteme.retry.*`.
   - `LocalRsaTokenIssuer`: cấp TTL `28800s` (`8h`, `auth.staff-ttl-seconds`) cho `EMPLOYEE`/`ADMIN`, giữ `5400s` (`90m`) cho `CUSTOMER`.
5. **Mở rộng k6 Mixed-Load & Report Template:**
   - Thêm 2 scenario `employee_ops` (`GET /api/orders?status=PENDING`) & `admin_ops` (`GET /actuator/metrics/...`), metrics `byteme_ops_duration`, `byteme_ops_ok`, `byteme_bulkhead_503_overloaded`, và mục `ops_isolation` trong `buildMixedLoadReport(...)`.

### 2. Changed Files & Configs
- **Rule & Logs:** `AGENTS.md`, `GEMINI.md`, `docs/logs/amendments-log.md`, `docs/logs/workload-checklist.md`, `docs/logs/tv1/{changelog,codebase-log}.md`
- **Backend Java:**
  - `[NEW]` `src/main/java/org/example/platform/config/{BulkheadProperties,DualPoolRoutingDataSource,BulkheadDataSourceConfiguration}.java`
  - `[NEW]` `src/main/java/org/example/platform/web/TrafficLaneBulkheadFilter.java`
  - `[MODIFY]` `src/main/java/org/example/config/SecurityConfiguration.java`
  - `[MODIFY]` `src/main/java/org/example/platform/resilience/{RetryPolicyProperties,TransientRetryExecutor}.java`
  - `[MODIFY]` `src/main/java/org/example/platform/security/LocalRsaTokenIssuer.java`, `src/main/java/org/example/platform/config/AdapterConfiguration.java`
  - `[MODIFY]` `src/main/java/org/example/controller/{OrderController,FoodController}.java`
- **Gatekeeper Java:**
  - `[NEW]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeBulkheadFilter.java`
  - `[MODIFY]` `gatekeeper/src/main/java/org/example/gatekeeper/security/PublicKeyJwtVerifier.java`
  - `[MODIFY]` `gatekeeper/src/main/java/org/example/gatekeeper/filter/{GatekeeperHeaders,EdgeJwtVerificationFilter}.java`
  - `[MODIFY]` `gatekeeper/src/main/java/org/example/gatekeeper/config/{GatekeeperProperties,GatekeeperConfiguration}.java`
- **Configs & Env Vars mới (đều có giá trị mặc định an toàn):**
  - `src/main/resources/application.yml` & `application-test.yml`: `SERVER_TOMCAT_MAX_THREADS` (`120`), `BYTEME_BULKHEAD_LANES_ENABLED` (`true`), `BYTEME_BULKHEAD_SEARCH_MAX_IN_FLIGHT` (`20`), `BYTEME_BULKHEAD_CUSTOMER_WRITE_MAX_IN_FLIGHT` (`50`), `BYTEME_BULKHEAD_RETRY_AFTER_SECONDS` (`2`), `BYTEME_BULKHEAD_DUAL_POOL_ENABLED` (`true`), `BYTEME_DB_PUBLIC_MAX_POOL_SIZE` (`20`, test `10`), `BYTEME_DB_OPS_MAX_POOL_SIZE` (`8`, test `4`), `BYTEME_DB_CONNECTION_TIMEOUT_MS` (`2500`), `byteme.retry.ops-min-retries-per-window` (`10`), `AUTH_STAFF_ACCESS_TOKEN_TTL_SECONDS` (`28800`).
  - `gatekeeper/src/main/resources/application.yml`: `GATEKEEPER_BULKHEAD_ENABLED` (`true`), `GATEKEEPER_BULKHEAD_AUTH_MAX_IN_FLIGHT` (`24`), `GATEKEEPER_BULKHEAD_SEARCH_MAX_IN_FLIGHT` (`20`), `GATEKEEPER_BULKHEAD_CUSTOMER_WRITE_MAX_IN_FLIGHT` (`50`), `GATEKEEPER_BULKHEAD_RETRY_AFTER_SECONDS` (`2`). *(Không chứa `SERVICE_UNAVAILABLE`, giữ `exposure.include: health`.)*
- **Tests & k6:**
  - `[NEW]` `src/test/java/org/example/{TrafficLaneBulkheadFilterTest,DualPoolRoutingDataSourceTest,OpsBulkheadIsolationIntegrationTest}.java`
  - `[NEW]` `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperBulkheadE2eTest.java`
  - `[MODIFY]` `src/test/java/org/example/{AdaptersTest,RetryPolicyTest}.java`
  - `[MODIFY]` `kaggle/script/{k6-mixed-load.js,k6-report-template.md,README.md}`

### 3. Handoff Impact Matrix (`TV1`–`TV4`)

| Thành viên | Phần việc liên quan | Điểm thay đổi cần nắm & hành động tiếp theo |
| :--- | :--- | :--- |
| **TV1** | `T4.5`, `T4.6`, `T1.6`, `V1`, `V3`, `V5`, `E2` | Triển khai Kaggle (`T4.5`) vẫn chạy đúng 1 `gatekeeper.jar` + 1 `application.jar` (không cần tách container). Nhớ build lại cả `application.jar` và `gatekeeper.jar` vào `kaggle/dataset/`, và khi chạy `T4.6`/`V1` snapshot thêm `byteme.bulkhead.lane.*`, `gatekeeper.bulkhead.*`, `hikaricp.connections.active` (`byteme-public-pool` & `byteme-ops-pool`) cùng khóa `ops_isolation` trong `k6-mixed-load.js`. Khi làm `T1.6`, giữ nguyên ranh giới `executeOps` (`order.confirm`, `order.updateStatus`, `food.update`, `food.delete`) và tag `lane` trên `byteme.retry.*`. Khi có Docker Desktop, chạy full `.\mvnw.cmd test` để verify `OpsBulkheadIsolationIntegrationTest` và đóng `LOG-TV1-002` sang `DONE`. |
| **TV2** | `V2`, `E3`, `E7` | Không cần sửa thêm code cho `V2`/`E3`; khi tổng hợp báo cáo `E7` nhớ đưa thêm kết quả cô lập Ops Bulkhead (`ops_isolation` từ `E1`/`E4`). **Lưu ý đồng bộ trên nhánh TV2:** file riêng `docs/logs/tv2/workload-checklist.md` tự gỡ `T4.5`/`T4.6`, thêm `E7`, và cập nhật `T2.6` → `DONE` trên nhánh của mình. |
| **TV3** | `V4`, `E1`, `E4` | Dùng 3 cờ ablation mới (`BYTEME_BULKHEAD_LANES_ENABLED`, `BYTEME_BULKHEAD_DUAL_POOL_ENABLED`, `GATEKEEPER_BULKHEAD_ENABLED`) cho thí nghiệm `E1`/`E4` để đo đầy đủ cô lập Ops Bulkhead bên cạnh Auth Bulkhead. `k6-mixed-load.js` đã có sẵn `employee_ops` / `admin_ops` và khóa `ops_isolation` (giữ nguyên toàn bộ khóa JSON cũ). **Lưu ý đồng bộ trên nhánh TV3:** file riêng `docs/logs/tv3/workload-checklist.md` hiện vẫn còn `T3.6` và `V1` ở `[ ] TODO` (trong khi checklist tổng đã chốt `T3.6` `DONE` và chuyển `V1` sang `TV1`), TV3 tự cập nhật trên nhánh của mình để tránh xung đột. |
| **TV4** | `V6`, `E5`, `E6` | Module `gatekeeper/` có thêm `EdgeBulkheadFilter` (`ORDER = -150`) và `PublicKeyJwtVerifier.verifyAndExtractRole`; khi chạy cổng `V6` trên máy có Docker, chạy full `.\mvnw.cmd -f gatekeeper/pom.xml test package` để pass cả `GatekeeperRedisRateLimitIntegrationTest` + `GatekeeperBulkheadE2eTest` và cập nhật ảnh hưởng vào `E5`/`E6`. |

### 4. Verification Evidence
- **Backend (non-Docker):** `.\mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheRedisTest,!MenuCacheInvalidationTest,!MenuQueryExplainTest,!MenuCacheAndQueryTest,!OrderConcurrencyTest"` → **PASS `111/111`** (`ArchitectureTest` 5/5, `AdaptersTest` 3/3, `RetryPolicyTest` 9/9, `TrafficLaneBulkheadFilterTest` 2/2, `DualPoolRoutingDataSourceTest` 1/1, ...).
- **Gatekeeper (non-Docker) & Package:** `.\mvnw.cmd -f gatekeeper/pom.xml test package "-Dtest=!GatekeeperRedisRateLimitIntegrationTest"` → **PASS `7/7`** (`GatekeeperApplicationTest` 1/1, `GatekeeperE2eTest` 5/5, `GatekeeperBulkheadE2eTest` 1/1) và đóng gói thành công `gatekeeper/target/gatekeeper.jar`.
- **k6 Script:** `node --input-type=module --check` trên `kaggle/script/k6-mixed-load.js` → **PASS**; dry-run `buildMixedLoadReport({ metrics: {} }, 'smoke')` với hook stub module `k6*` → **PASS** (`ops_isolation` hợp lệ).
- **Pending Docker Desktop:** Chưa chạy được `OpsBulkheadIsolationIntegrationTest`, `GatekeeperRedisRateLimitIntegrationTest`, `DatabaseDesignTests`, `OrderIntegrationTest`, `OrderConcurrencyTest`, `AuthResilienceTest`, `MenuCache*` do `docker info` báo daemon Docker Desktop chưa bật trong phiên hiện tại.
