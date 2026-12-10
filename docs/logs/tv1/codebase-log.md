# Codebase Log (Delta) — TV1 (Dự án ByteMe / KTPM)

> [← Xem Bản đồ Nền chung (`../codebase-log.md`)](../codebase-log.md) | [Nhật ký TV1](./changelog.md) | [Workload Checklist TV1](./workload-checklist.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** File này chỉ ghi **phần bổ sung / thay đổi (delta)** do **TV1** thực hiện sau mốc nền [docs/logs/codebase-log.md](../codebase-log.md) (`LOG-023`, baseline `f0264f0`). **KHÔNG** chỉnh sửa file tổng `../codebase-log.md` trên nhánh cá nhân / PR.

---

## 1. File / Class / Endpoint thêm, sửa hoặc xóa

| Mã LOG | Thao tác | Đường dẫn | Class / Endpoint / Mô tả thay đổi |
| :--- | :---: | :--- | :--- |
| LOG-TV1-001 | [MODIFY] | docs/phase2-comparison-plan.md | Xác thực và cập nhật kế hoạch đối chiếu khóa (mốc `3d54d2b`, sửa cột `stock_quantity`, phân công `T4.5`/`T4.6` sang `TV2`, bổ sung 4 cạm bẫy kỹ thuật & bảng 6 quyết định phương án A/B cho `T1.6`, lưu ý Actuator `404` cho `V2`) |
| LOG-TV1-002 | [NEW] | docs/logs/amendments-log.md | Tạo nhật ký điều chỉnh phần việc đã chốt (`AMD-001`) kèm Ma trận Bàn giao `TV1`–`TV4` |
| LOG-TV1-002 | [MODIFY] | AGENTS.md, GEMINI.md | Bổ sung quy tắc bắt buộc ghi `AMD-nnn` vào `docs/logs/amendments-log.md` và dòng `- **Amendment (...):**` dưới mục đã `DONE` trong `workload-checklist.md` khi chỉnh sửa phần việc đã chốt |
| LOG-TV1-002 | [MODIFY] | docs/logs/workload-checklist.md | Chốt bảng tổng tiến độ GĐ1–3 (`5/5` GĐ3, `27/43` `63%`), thêm link `amendments-log.md` và ghi `- **Amendment (AMD-001 / LOG-TV1-002):**` dưới `T1.7`, `T3.4`, `T3.5`, `T3.6`, `T4.2` |
| LOG-TV1-002 | [NEW] | src/main/java/org/example/platform/config/{BulkheadProperties,DualPoolRoutingDataSource,BulkheadDataSourceConfiguration}.java | Dual HikariCP DataSource trong 1 JVM (`byteme-public-pool`, `byteme-ops-pool`) bọc `LazyConnectionDataSourceProxy`, định tuyến theo `ROLE_EMPLOYEE`/`ROLE_ADMIN`, đóng pool qua `DisposableBean` |
| LOG-TV1-002 | [NEW] | src/main/java/org/example/platform/web/TrafficLaneBulkheadFilter.java | Bulkhead làn `search` & `customer_write` (`503 SERVICE_OVERLOADED`), miễn trừ `EMPLOYEE`/`ADMIN`, Micrometer `byteme.bulkhead.lane.*` |
| LOG-TV1-002 | [MODIFY] | src/main/java/org/example/config/SecurityConfiguration.java | Gắn `TrafficLaneBulkheadFilter` sau `BearerTokenAuthenticationFilter` trên `protectedApi` (fallback `BulkheadProperties::new` an toàn cho `@WebMvcTest`) |
| LOG-TV1-002 | [MODIFY] | src/main/java/org/example/platform/resilience/{RetryPolicyProperties,TransientRetryExecutor}.java | Tách `RetryLane.OPS` (`opsBudget`, `executeOps`) khỏi `customerBudget`, thêm tag `lane` trên `byteme.retry.*` |
| LOG-TV1-002 | [MODIFY] | src/main/java/org/example/controller/{OrderController,FoodController}.java | Chuyển `confirm`, `updateStatus`, `updateFood`, `deleteFood` sang `executeOps` |
| LOG-TV1-002 | [MODIFY] | src/main/java/org/example/platform/security/LocalRsaTokenIssuer.java, platform/config/AdapterConfiguration.java | Cấp JWT TTL `staffTtl` (`28800s`) cho `EMPLOYEE`/`ADMIN`, giữ `5400s` cho `CUSTOMER` |
| LOG-TV1-002 | [NEW] | gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeBulkheadFilter.java | Edge WebFlux Bulkhead (`ORDER = -150`) cắt `auth`/`search`/`customer_write` bằng CAS + `.doFinally(...)`, miễn trừ `EMPLOYEE`/`ADMIN`, Micrometer `gatekeeper.bulkhead.*` |
| LOG-TV1-002 | [MODIFY] | gatekeeper/.../PublicKeyJwtVerifier.java, GatekeeperHeaders.java, EdgeJwtVerificationFilter.java, GatekeeperProperties.java, GatekeeperConfiguration.java | Trích `ATTR_USER_ROLE` sau khi verify JWT RS256 và wire `EdgeBulkheadFilter` |
| LOG-TV1-003 | [MODIFY] | docs/logs/amendments-log.md, docs/logs/workload-checklist.md | Bổ sung `AMD-002` và gắn `- **Amendment (AMD-002 / LOG-TV1-003):**` dưới `T2.3`, `T2.4`, `T2.6` |
| LOG-TV1-003 | [MODIFY] | src/main/java/org/example/service/MenuCachePort.java | Thêm `CacheLookup<T>` (`HIT`/`NOT_FOUND`/`MISS`) thuần Java và 4 default methods negative-cache |
| LOG-TV1-003 | [MODIFY] | src/main/java/org/example/service/MenuQueryService.java | Bọc tải DB bằng `ConcurrentHashMap<String, CompletableFuture<?>>` (`singleFlight`) chống stampede và negative-cache `NOT_FOUND` chống penetration |
| LOG-TV1-003 | [MODIFY] | src/main/java/org/example/platform/cache/RedisMenuCacheAdapter.java, platform/config/RedisCacheConfiguration.java | Lưu/đọc `"__NOT_FOUND__"` theo `meta:version` và thêm `evictStockAllOnChange` mặc định `false` (chỉ `DEL stock:{foodId}`) |
| LOG-TV1-004 | [MODIFY] | docs/logs/{amendments-log,workload-checklist}.md, docs/logs/tv1/workload-checklist.md, docs/phase2-improvements.md | Chuyển `T1.6` sang chỉ xác minh tính đúng Pessimistic/Idempotency/Retry (bỏ đối chiếu Optimistic/Atomic), đồng bộ `E2`, thêm `AMD-003` và Amendment dưới `C1`, `T1.7`, `T2.6` |
| LOG-TV1-004 | [MODIFY] | src/main/java/org/example/platform/resilience/TransientRetryExecutor.java, common/GlobalErrors.java | Bỏ nhánh `OptimisticLockException` thừa & làm sạch comment `GlobalErrors` |
| LOG-TV1-005 | [MODIFY] | AGENTS.md, GEMINI.md, docs/logs/amendments-log.md | Cập nhật `Owner` `T4.5`/`T4.6 → TV1` và bổ sung ngoại lệ: không tạo `AMD-nnn` khi sửa mục checklist chưa hoàn thành (`TODO`/`IN_PROGRESS`/`BLOCKED`) |
| LOG-TV1-005 | [MODIFY] | docs/logs/workload-checklist.md, docs/logs/tv1/workload-checklist.md, docs/phase2-improvements.md | Chuyển `T4.5`, `T4.6` về `TV1` (`Bước 4A`), chuyển `V2` của `TV2` sang `Bước 4B`, nâng tổng TV1 lên `13` mục (`6/13`) |
| LOG-TV1-006 | [MODIFY] | AGENTS.md, docs/logs/workload-checklist.md, docs/logs/tv1/workload-checklist.md, docs/phase2-improvements.md | Chuyển `V1` từ `TV3` (`Bước 4C`) sang `TV1` (`Bước 4A`), nâng tổng TV1 lên `14` mục (`6/14`, `43%`); không tạo `AMD-nnn` do `V1` đang `TODO` |
| LOG-TV1-007 | [MODIFY] | AGENTS.md, docs/logs/{amendments-log,workload-checklist}.md, docs/logs/tv1/workload-checklist.md, docs/phase2-improvements.md | Đồng bộ 3 Ma trận Bàn giao `AMD-001`..`003`, dọn chữ cũ `TV4`/`TV2`, mở rộng scope `E1`/`E3`/`E4` theo `AMD-001`/`AMD-002`, chuyển `E7` (`Bước 5F`) sang `TV2` (TV1 còn `13` mục, `6/13`, `46%`; còn lại `7/3/3/3`) |

## 2. Database Schema / Upgrades

| Mã LOG | File SQL / Entity | Mô tả thay đổi |
| :--- | :--- | :--- |
| LOG-TV1-004 | src/main/resources/db/schema.sql, upgrades/01_p2_order_concurrency_idempotency.sql | Dọn bỏ 2 cột dư `foods.version` & `orders.version` (giữ `carts.cart_revision`, `ck_foods_stock_non_negative`, `idempotency_keys`) |

## 3. Cấu hình & Biến môi trường *(Không ghi giá trị bí mật)*

| Mã LOG | File cấu hình | Key / Biến môi trường & Giá trị mặc định |
| :--- | :--- | :--- |
| LOG-TV1-002 | src/main/resources/application.yml | `server.tomcat.threads.max` (`SERVER_TOMCAT_MAX_THREADS=120`), `server.tomcat.accept-count` (`SERVER_TOMCAT_ACCEPT_COUNT=100`) |
| LOG-TV1-002 | src/main/resources/application.yml | `byteme.bulkhead.lanes.*` (`BYTEME_BULKHEAD_LANES_ENABLED=true`, `search-max-in-flight=20`, `customer-write-max-in-flight=50`, `retry-after-seconds=2`) |
| LOG-TV1-002 | src/main/resources/application.yml, application-test.yml | `byteme.bulkhead.datasource.*` (`BYTEME_BULKHEAD_DUAL_POOL_ENABLED=true`, `public-max-pool-size=20` [test `10`], `ops-max-pool-size=8` [test `4`], `connection-timeout-ms=2500`) |
| LOG-TV1-002 | src/main/resources/application.yml | `byteme.retry.ops-min-retries-per-window=10`; `auth.staff-ttl-seconds` (`AUTH_STAFF_ACCESS_TOKEN_TTL_SECONDS=28800`) |
| LOG-TV1-002 | gatekeeper/src/main/resources/application.yml | `gatekeeper.bulkhead.*` (`GATEKEEPER_BULKHEAD_ENABLED=true`, `auth-max-in-flight=24`, `search-max-in-flight=20`, `customer-write-max-in-flight=50`, `retry-after-seconds=2`) |
| LOG-TV1-003 | src/main/resources/application.yml | `byteme.cache.not-found-ttl-seconds` (`BYTEME_CACHE_NOT_FOUND_TTL_SECONDS=15`), `byteme.cache.evict-stock-all-on-change` (`BYTEME_CACHE_EVICT_STOCK_ALL_ON_CHANGE=false`) |

## 4. Kiểm thử, Benchmark & Scripts mới

| Mã LOG | Đường dẫn | Phạm vi & Ghi chú |
| :--- | :--- | :--- |
| LOG-TV1-002 | src/test/java/org/example/TrafficLaneBulkheadFilterTest.java | `2/2` pass: cắt `search`/`customer_write` `503 SERVICE_OVERLOADED`, miễn trừ `EMPLOYEE`/`ADMIN`, 0 rò rỉ permit khi exception |
| LOG-TV1-002 | src/test/java/org/example/DualPoolRoutingDataSourceTest.java | `1/1` pass: định tuyến `ROLE_EMPLOYEE`/`ROLE_ADMIN -> OPS`, `ROLE_CUSTOMER`/anonymous `-> PUBLIC`, `destroy()` đóng cả 2 pool |
| LOG-TV1-002 | src/test/java/org/example/OpsBulkheadIsolationIntegrationTest.java | Testcontainers MySQL `8.4` + Tomcat thật: kiểm chứng dual pool, staff TTL `28800s`, bão khách `503` không ảnh hưởng `EMPLOYEE`/`ADMIN` *(chờ Docker Desktop)* |
| LOG-TV1-002 | gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperBulkheadE2eTest.java | `1/1` pass: `EdgeBulkheadFilter` cắt `503 SERVICE_OVERLOADED` tại biên, `EMPLOYEE`/`ADMIN` qua `200 OK`, 0 rò rỉ permit |
| LOG-TV1-002 | src/test/java/org/example/{AdaptersTest,RetryPolicyTest}.java | Bổ sung test Staff TTL (`3/3` pass) & tách `opsBudget` không bị `customerBudget` chặn (`9/9` pass) |
| LOG-TV1-002 | kaggle/script/{k6-mixed-load.js,k6-report-template.md,README.md} | Bổ sung `employee_ops`, `admin_ops`, `byteme_ops_duration`, `byteme_ops_ok`, `byteme_bulkhead_503_overloaded`, khóa JSON `ops_isolation` |
| LOG-TV1-003 | src/test/java/org/example/MenuQueryServiceTest.java | `8/8` pass: kiểm chứng `NOT_FOUND` sentinel (0 SQL lặp & vô hiệu theo version) và Single-Flight đồng thời 12 luồng (1 lần gọi DB) |
| LOG-TV1-003 | src/test/java/org/example/RedisCacheConfigurationTest.java | `8/8` pass: kiểm chứng `"__NOT_FOUND__"` sentinel tính hit & `evictStock` giữ `stock:all` khi `evictStockAllOnChange=false` |
| LOG-TV1-003 | src/test/java/org/example/{MenuCacheRedisTest,MenuCacheAndQueryTest}.java | Cập nhật assertion khớp `evict-stock-all-on-change=false`, TTL sentinel `15s` và 0 SQL khi lặp `404` *(compile sạch, chờ Docker Desktop)* |
| LOG-TV1-004 | src/test/java/org/example/{DatabaseDesignTests,RetryPolicyTest}.java | Bỏ kiểm tra `foods.version`/`orders.version` trong `DatabaseDesignTests` (khẳng định không tồn tại sau upgrade) và thay mock optimistic trong `RetryPolicyTest` (`9/9` pass) |
