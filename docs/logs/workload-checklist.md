# Workload Checklist — Dự án ByteMe Phase 2 (`org.example`)

> [← Quay lại README chính](../../README.md) | [Xem Bản đồ Mã nguồn (`codebase-log.md`)](./codebase-log.md) | [Xem Nhật ký Thay đổi (`changelog.md`)](./changelog.md) | [Nhật ký Điều chỉnh Phần việc Đã Chốt (`amendments-log.md`)](./amendments-log.md) | [Kế hoạch Phase 2 (`phase2-improvements.md`)](../phase2-improvements.md)
> **Checklist riêng theo thành viên:** [TV1](./tv1/workload-checklist.md) | [TV2](./tv2/workload-checklist.md) | [TV3](./tv3/workload-checklist.md) | [TV4](./tv4/workload-checklist.md)

> [!IMPORTANT]
> **Đóng băng trên nhánh cá nhân / PR từ sau `LOG-023`:** Để tránh xung đột merge GitHub, từng thành viên **KHÔNG** chỉnh sửa file tổng này trên nhánh feature/PR. Hãy cập nhật tiến độ và `Evidence` tại `docs/logs/tv{x}/workload-checklist.md` của riêng mình. File tổng chỉ được tổng hợp lại khi chốt giai đoạn trên nhánh chính theo lệnh tường minh.

Tài liệu này theo dõi tiến độ triển khai và nghiệm thu toàn bộ **43 hạng mục Phase 2** (36 hạng mục triển khai/nghiệm thu Giai đoạn 1–4 + 7 hạng mục Thí nghiệm So sánh Trước/Sau & Ablation Giai đoạn 5) của dự án **ByteMe (`org.example`)** được sắp xếp theo **lịch trình tuần tự 5 Giai đoạn / 5 Tuần** (thứ tự phụ thuộc từ trên xuống dưới), đồng bộ với Mục `7.3` & `8.2` của [docs/phase2-improvements.md](../phase2-improvements.md).

---

## Quy ước Cập nhật Bắt buộc cho AI Agent

Mọi AI Agent làm việc trên dự án **phải** tuân thủ quy trình cập nhật checklist gắn với quy trình 5 bước trong [`AGENTS.md`](../../AGENTS.md):

1. **Bước 1 (`Read Log`):** Đọc file này cùng `codebase-log.md` và `changelog.md` trước khi lập kế hoạch để nắm trạng thái hiện tại, kiểm tra các mục tiên quyết trong `Depends on`, tránh xung đột hoặc làm trùng đầu việc.
2. **Bước 4 (`Pre-Execution Log`):** Nếu tác vụ gắn với một hoặc nhiều mã việc trong checklist (`C1`–`C5`, `T1.1`–`T4.6`, `V1`–`V6`, `E1`–`E7`), cập nhật trạng thái các mục đó sang `IN_PROGRESS`, điền `LOG-xxx` và ngày `YYYY-MM-DD` trước khi sửa code/chạy lệnh.
3. **Bước 5 (`Execute, Verify & Post-Execution Log`):** **Chỉ tick `- [x]` và đổi `Status` sang `DONE` sau khi đã chạy kiểm chứng thực tế thành công**, đồng thời:
   - Điền mã `LOG-xxx` và ngày hoàn thành (`YYYY-MM-DD`).
   - Ghi rõ bằng chứng kiểm chứng ở dòng con `- **Evidence:**` (ví dụ: tên test class pass, kết quả `./mvnw test`, output `EXPLAIN ANALYZE`, số liệu k6/metric).
   - Cập nhật lại số đếm hoàn thành trong cả 2 bảng **Tổng quan Tiến độ (`Progress Summary`)**.
   - Nếu tác vụ bị chặn, đặt `Status: BLOCKED` và nêu rõ nguyên nhân ở `Evidence`; nếu phải hoàn tác (`ROLLED_BACK`), trả về `- [ ]` và `Status: TODO`.

**Cấu trúc chuẩn mỗi mục:**
```markdown
- [ ] **`T1.1`** *(Owner: TV1 | Depends on: `C1`, `C4` | Status: `TODO` | LOG: `—` | Updated: `—`)*: <Mô tả đầu việc>
  - **Evidence:** —
```

**4 trạng thái chuẩn:** `TODO` | `IN_PROGRESS` | `DONE` | `BLOCKED`

---

## Tổng quan Tiến độ (Progress Summary)

### Theo Giai đoạn / Tuần (Lịch trình tuần tự)

| Giai đoạn | Phạm vi mã việc | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Giai đoạn 1 — Tuần 1: Shared Contracts & Hạ tầng** | `C1`–`C5`, `T2.1`, `T4.1` | `7 / 7` | `100%` |
| **Giai đoạn 2 — Tuần 2: Triển khai Lõi (`TV1 → TV2 → TV3 → TV4`)** | `T1.1`–`T1.4`, `T2.2`–`T2.5`, `T3.1`–`T3.5`, `T4.2`–`T4.3` | `15 / 15` | `100%` |
| **Giai đoạn 3 — Tuần 3: Tích hợp, Retry & Kiểm thử (`TV1 → TV2 → TV3 → TV4`)** | `T1.5`, `T1.7`, `T2.6`, `T3.6`, `T4.4` | `5 / 5` | `100%` |
| **Giai đoạn 4 — Tuần 4: Kaggle k6, ZAP, Xác minh Đồng thời & KPI (`TV1 → TV2 → TV3 → TV4`)** | `T4.5`, `T4.6`, `T1.6`, `V1`–`V6` | `0 / 9` | `0%` |
| **Giai đoạn 5 — Tuần 5: Thí nghiệm So sánh Trước/Sau, Ablation & Báo cáo (`TV3 → TV1 → TV2 → TV3 → TV4 → TV2`)** | `E1`–`E7` | `0 / 7` | `0%` |
| **Tổng cộng toàn Phase 2** | **43 hạng mục** | **`27 / 43`** | **`63%`** |

### Theo Nhóm / Thành viên

| Nhóm / Thành viên | Phạm vi mã việc | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Shared Contracts Tuần 1** | `C1`–`C5` | `5 / 5` | `100%` |
| **Track TV1 — Mục 2 & Azure Retry Pattern** | `T1.1`–`T1.7` | `6 / 7` | `86%` |
| **Track TV2 — Mục 3 (Cache-Aside & Composite Index)** | `T2.1`–`T2.6` | `6 / 6` | `100%` |
| **Track TV3 — Mục 4 & k6 Mixed-Load** | `T3.1`–`T3.6` | `6 / 6` | `100%` |
| **Track TV4 — Mục 5, Kaggle & ZAP** | `T4.1`–`T4.6` | `4 / 6` | `67%` |
| **Nghiệm thu & KPI Phase 2** | `V1`–`V6` | `0 / 6` | `0%` |
| **Thí nghiệm So sánh & Báo cáo (Giai đoạn 5)** | `E1`–`E7` | `0 / 7` | `0%` |

> *Ghi chú: Bảng trên nhóm theo dải mã Track gốc; từ Giai đoạn 4–5, mỗi bước và mỗi mục chỉ do đúng 1 thành viên phụ trách (`T4.5`, `T4.6` chuyển `Owner` sang `TV1`; `V1`–`V6`, `E1`–`E7` giao đơn chủ sở hữu theo từng bước).*

---

## Giai đoạn 1 — Tuần 1: Chốt Shared Contracts & Dựng Hạ tầng Nền tảng (7 mục)

> **Cổng chuyển pha (Gate 1 → 2):** Toàn bộ 5 hợp đồng dùng chung (`C1`–`C5`), khung Redis (`T2.1`) và skeleton `gatekeeper/` (`T4.1`) phải được thống nhất trước khi các nhánh tính năng bắt đầu code song song.

- [x] **`C1`** *(Owner: TV1 & TV2 | Depends on: `—` | Status: `DONE` | LOG: `LOG-006, LOG-007` | Updated: `2026-12-03`)*: Chốt Hợp đồng Schema không thêm Flyway — giữ `ddl-auto: none`, cập nhật đồng bộ `src/main/resources/db/schema.sql` cùng 2 script `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` & `02_p2_menu_query_indexes.sql`, bảo đảm `DatabaseDesignTests` & `seed.sql` pass.
  - **Evidence:** Đã triển khai `schema.sql` (`version`, `cart_revision`, `ck_foods_stock_non_negative`, 4 composite index nội tuyến, bảng `idempotency_keys`) cùng `db/upgrades/01_p2_order_concurrency_idempotency.sql` & `02_p2_menu_query_indexes.sql`; full `.\mvnw.cmd test` pass `98/98` trên Testcontainers MySQL `8.4.13` (gồm `DatabaseDesignTests` `12/12`, `AuthIntegrationTest` `8/8`, `OrderIntegrationTest` `14/14`, `ArchitectureTest` `5/5`, `Phase2ContractsTest` `6/6`) và `.\mvnw.cmd -f gatekeeper/pom.xml test` pass `1/1`.
  - **Amendment (`AMD-003` / `LOG-TV1-004`, `2026-12-10`):** Dọn bỏ 2 cột dư `foods.version` & `orders.version` khỏi `schema.sql`, `01_p2_order_concurrency_idempotency.sql` và `DatabaseDesignTests.java` (do `T1.6` không còn đối chiếu Optimistic Locking; giữ nguyên `carts.cart_revision`, `ck_foods_stock_non_negative`, `idempotency_keys`). `DatabaseDesignTests` đã compile sạch trong `test-compile`, chờ Docker Desktop chạy lại full `DatabaseDesignTests`.
- [x] **`C2`** *(Owner: TV2, TV3 & TV4 | Depends on: `—` | Status: `DONE` | LOG: `LOG-006` | Updated: `2026-12-03`)*: Chốt Hợp đồng Redis Keys (`byteme:menu:meta:version`, `byteme:menu:meta:v{ver}:all`, `byteme:menu:meta:v{ver}:cat:{id}`, `byteme:menu:meta:v{ver}:detail:{foodId}` (đổi ở `LOG-009`), `byteme:menu:stock:all`, `byteme:menu:stock:{foodId}`, `byteme:rl:ip:{route}:{ip}`, `byteme:rl:email:{hash}`).
  - **Evidence:** Tạo `org.example.shared.api.RedisKeys`; `Phase2ContractsTest.redisKeysMatchSharedContract` pass trong lượt chạy `64/64` backend tests.
- [x] **`C3`** *(Owner: TV1, TV2 & TV3 | Depends on: `—` | Status: `DONE` | LOG: `LOG-006` | Updated: `2026-12-03`)*: Chốt Hợp đồng Domain Events thuần Java (`MenuChangedEvent`, `StockChangedEvent`, listener `AFTER_COMMIT`) & Extended HTTP Errors (`409` `INSUFFICIENT_STOCK`/`FOOD_UNAVAILABLE`/`CONCURRENT_UPDATE`/`IDEMPOTENCY_CONFLICT`; `429` `LOGIN_RATE_LIMITED`/`REGISTER_RATE_LIMITED`/`EDGE_RATE_LIMITED`; `503` `AUTH_BUSY`/`SERVICE_OVERLOADED`).
  - **Evidence:** Tạo `MenuChangedEvent`, `StockChangedEvent`, `ErrorCodes`, `ServiceUnavailableException` và handler `503` (`Retry-After`, `Cache-Control: no-store`) trong `GlobalErrors`; `Phase2ContractsTest` (`domainEventsAndErrorCodesAreImmutableAndComplete`, `globalErrorsMapsServiceUnavailableTo503WithRetryAfterAndNoStore`) pass.
- [x] **`C4`** *(Owner: All | Depends on: `—` | Status: `DONE` | LOG: `LOG-006` | Updated: `2026-12-03`)*: Tuân thủ 5 luật `ArchitectureTest.java` (`org.example.service` không import Web/JPA/Hibernate/JDBC/Redis; không gọi `JpaRepository.flush`/`saveAndFlush`; `controller` không phụ thuộc `repository`; các adapter Redis, Bulkhead, Retry đặt ở `org.example.platform.*`).
  - **Evidence:** Cập nhật `ArchitectureTest.java` chặn thêm `io.lettuce..`, `redis.clients..` trong `org.example.service`; `ArchitectureTest` pass `5/5` sau toàn bộ thay đổi mã nguồn.
- [x] **`C5`** *(Owner: TV1, TV2 & TV4 | Depends on: `C3` | Status: `DONE` | LOG: `LOG-006` | Updated: `2026-12-03`)*: Chốt Hợp đồng Retry Policy & Chống Nested Retries chuẩn Azure (Mục `6.5`): `Cancel` ngay `4xx` nghiệp vụ; Backend retry DB transient ngoài `@Transactional` (`maxAttempts = 3`, `50ms..500ms`, `Exponential Backoff + Full Jitter`, `Retry Budget`); Redis Cache fail-fast fallback về MySQL; Gatekeeper chỉ retry `502`/`504` tối đa `1–2` lần cho `GET` và `POST /api/orders` có `Idempotency-Key`; Client/k6 tôn trọng `Retry-After` với `Retry Budget <= 20%`.
  - **Evidence:** Tạo `RetryPolicyProperties` (`byteme.retry.*` cấu hình trong `application.yml`); `Phase2ContractsTest.retryPolicyPropertiesExposeAzureContractDefaults` pass.
- [x] **`T2.1`** *(Owner: TV2 | Depends on: `C2`, `C4` | Status: `DONE` | LOG: `LOG-006` | Updated: `2026-12-03`)*: Cấu hình Redis starter & serializer ở `platform/cache` / `platform/config`, kèm interface cache port thuần Java trong `org.example.service`.
  - **Evidence:** Thêm `spring-boot-starter-data-redis` vào `pom.xml`; tạo `MenuItemView`, `MenuCachePort` (thuần Java), `RedisCacheConfiguration`, `RedisMenuCacheAdapter` (fail-fast fallback), `NoOpMenuCacheAdapter`; `ArchitectureTest` `5/5` + `Phase2ContractsTest` `6/6` + `64/64` backend tests pass.
  - **Sửa ở `LOG-009`:** bật `byteme.cache.enabled=true` vẫn ra `NoOpMenuCacheAdapter`, và giá đọc lại từ Redis mất scale; đã sửa, `RedisCacheConfigurationTest` pass `4/4` (chưa thử với Redis server thật).
- [x] **`T4.1`** *(Owner: TV4 | Depends on: `C2`, `C4` | Status: `DONE` | LOG: `LOG-006` | Updated: `2026-12-03`)*: Khởi tạo module `gatekeeper/` (Spring Cloud Gateway, `pom.xml`, `Dockerfile`, đóng gói `gatekeeper.jar`) **chỉ mount `public.pem` (read-only)**, không có `private.pem` hay `DB_*`.
  - **Evidence:** Tạo Maven project độc lập `gatekeeper/` (`Spring Cloud 2025.0.0`, `GatekeeperProperties` chỉ dùng `public.pem`); `.\mvnw.cmd -f gatekeeper/pom.xml test package` pass `GatekeeperApplicationTest` (`1/1`) và đóng gói `gatekeeper/target/gatekeeper.jar` (`45,781,751` bytes).

---

## Giai đoạn 2 — Tuần 2: Triển khai Lõi theo Thứ tự Phụ thuộc `TV1 → TV2 → TV3 → TV4` (15 mục)

> **Cổng chuyển pha (Gate 2 → 3 / Merge Order):** Thực hiện và merge theo đúng trình tự `TV1` (khóa/idempotency/events) → `TV2` (CQRS/cache/indexes) → `TV3` (bulkhead/rate limit/load shedding) → `TV4` (gatekeeper filters & compose isolation).

### Bước 2A — Track TV1: Lõi Đặt hàng Đồng thời & Events (`feat/tv1-order-concurrency`)
- [x] **`T1.1`** *(Owner: TV1 | Depends on: `C1`, `C4` | Status: `DONE` | LOG: `LOG-008` | Updated: `2026-12-03`)*: Bổ sung khóa `PESSIMISTIC_WRITE` (`@Lock` / `SELECT ... FOR UPDATE`) trong repository cho `Food`, `Cart`, `Order` (bao gồm cả `updateFood`, `deleteFood`, thao tác giỏ hàng, `cancel`, `confirm`, `updateStatus`).
  - **Evidence:** Thêm `findByIdForUpdate` & `findAllByIdInForUpdateOrderByIdAsc` (`FoodRepository`), `findByUserIdForUpdate` (`CartRepository`), `findByIdForUpdate` (`OrderRepository`, `UserRepository`); nối vào `FoodService`, `CartService`, `OrderService`. Full `.\mvnw.cmd test` pass `102/102` (gồm `ArchitectureTest` `5/5`, `FoodServiceTest` `11/11`, `OrderServiceTest` `10/10`, `OrderIntegrationTest` `17/17`).
- [x] **`T1.2`** *(Owner: TV1 | Depends on: `T1.1` | Status: `DONE` | LOG: `LOG-008` | Updated: `2026-12-03`)*: Chuẩn hóa **Lock Ordering** (`Idempotency → User → Cart → Order → Food` theo `id` tăng dần) và lấy X-lock `Food` trước khi insert `order_items` để chống deadlock InnoDB FK.
  - **Evidence:** `CartService` khóa `User → Cart` khi tạo giỏ; `OrderService` khóa `Idempotency → Cart → Food (id ASC)` trước `orders.save(order)` và hoàn kho theo `foodId` tăng dần khi hủy đơn; `OrderServiceTest` (`checkoutUsesServerPricesInAscendingFoodIdOrderAndClearsCartLast`, `customerCanOnlyCancelPendingAndStockIsRestoredOnceInAscendingFoodIdOrder`) & `OrderIntegrationTest` `17/17` pass.
- [x] **`T1.3`** *(Owner: TV1 | Depends on: `C1`, `T1.2` | Status: `DONE` | LOG: `LOG-008` | Updated: `2026-12-03`)*: Triển khai `Idempotency-Key` (`idempotency_keys` với `UNIQUE(user_id, operation, idempotency_key)` + `request_hash` gồm payload & `cart_revision`, replay response khi trùng hợp lệ, trả `409 IDEMPOTENCY_CONFLICT` khi sai payload).
  - **Evidence:** Tạo `IdempotencyKey`, `IdempotencyKeyRepository` (`insertIgnore` + `findForUpdate`), `OrderResponseCodec`/`JacksonOrderResponseCodec`, `IdempotencyService`, nhận `Idempotency-Key` ở `OrderController.create`; `OrderWebTest` `11/11`, `OrderIntegrationTest` (`idempotencyKeyReplaysCompletedCheckoutEvenAfterCartClearedAndRejectsConflicts`, `failedCheckoutRollsBackIdempotencyKeySoRetrySucceeds`) & `ArchitectureTest` `5/5` pass.
- [x] **`T1.4`** *(Owner: TV1 | Depends on: `C3`, `T1.1` | Status: `DONE` | LOG: `LOG-008` | Updated: `2026-12-03`)*: Phát Domain Events `MenuChangedEvent` & `StockChangedEvent` tại điểm kết thúc nghiệp vụ ghi trong `FoodService` / `OrderService` (phối hợp TV2).
  - **Evidence:** Phát `MenuChangedEvent` & `StockChangedEvent` trong `FoodService` và `OrderService`; `FoodServiceTest` `11/11`, `OrderServiceTest` `10/10`, và `OrderIntegrationTest.domainEventsArePublishedAfterCommitOnlyForFoodAndOrderWrites` (xác minh `@TransactionalEventListener(AFTER_COMMIT)` chỉ bắn sau commit, không bắn khi rollback) pass.

### Bước 2B — Track TV2: Logical CQRS, Cache-Aside & Indexes (`feat/tv2-menu-cache-cqrs`)
- [x] **`T2.2`** *(Owner: TV2 | Depends on: `C4`, `T2.1` | Status: `DONE` | LOG: `LOG-009` | Updated: `2026-12-04`)*: Tách Query Side **`MenuQueryService`** (Logical CQRS) khỏi Command Side `FoodService`; thiết kế **`MenuItemView`** (metadata) + lớp **`stock`** nội bộ ghép trả `FoodDto` giữ nguyên hợp đồng `openapi.yaml`.
  - **Evidence:** Tạo `MenuQueryService` (2 `GET` của `FoodController`), bỏ 2 hàm đọc tương ứng khỏi `FoodService`; `./mvnw test` pass `108/108` (`MenuQueryServiceTest` 2, `FoodCartSecurityTest` 9, `ArchitectureTest` 5).
- [x] **`T2.3`** *(Owner: TV2 | Depends on: `T2.1`, `T2.2` | Status: `DONE` | LOG: `LOG-010` | Updated: `2026-12-04`)*: Triển khai **Cache-Aside** (`getActiveFoods`, `getFoodById`) với TTL `60s` + jitter cho `MenuItemView`, TTL `2–5s` cho `stock`, fallback fail-fast có giới hạn về MySQL khi Redis mất kết nối (không chạy retry loop).
  - **Evidence:** Cache-Aside trong `MenuQueryService`; `./mvnw test` pass `114/114` (`MenuQueryServiceTest` 7, `MenuCacheRedisTest` 1 trên Redis thật: đọc lặp không chạm repository, TTL `60-70s`/`3s`, Redis tắt vẫn trả thực đơn). Chưa evict theo event (`T2.4`).
  - **Amendment (`AMD-002` / `LOG-TV1-003`, `2026-12-10`):** Bổ sung in-JVM Single-Flight (`ConcurrentHashMap<String, CompletableFuture<?>>`) trong `MenuQueryService` cho `stock:all`, `stock:{id}`, `meta` (chống stampede) và sentinel `"__NOT_FOUND__"` TTL `15s` (`byteme.cache.not-found-ttl-seconds`) theo `meta:version` (chống penetration); unit test `MenuQueryServiceTest` `8/8`, `RedisCacheConfigurationTest` `8/8`, `ArchitectureTest` `5/5` pass (chờ Docker chạy `MenuCacheRedisTest`).
- [x] **`T2.4`** *(Owner: TV2 | Depends on: `C3`, `T1.4`, `T2.3` | Status: `DONE` | LOG: `LOG-011` | Updated: `2026-12-04`)*: Triển khai listener `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` xử lý `MenuChangedEvent` (`INCR meta version`) và `StockChangedEvent` (`DEL stock`).
  - **Evidence:** `MenuCacheInvalidationListener`; `./mvnw test` pass `116/116` (`MenuCacheInvalidationTest` 2: chỉ evict sau commit, rollback giữ nguyên cache; `MenuCacheRedisTest`: đổi giá thấy ngay sau khi listener chạy).
  - **Amendment (`AMD-002` / `LOG-TV1-003`, `2026-12-10`):** Thêm `byteme.cache.evict-stock-all-on-change: false` (mặc định chỉ `DEL stock:{foodId}`, giữ `stock:all` tự làm mới mỗi `2–3s` + Single-Flight để tránh bão xóa khi checkout dày); `RedisCacheConfigurationTest` `8/8` & `MenuCacheInvalidationTest` `2/2` pass.
- [x] **`T2.5`** *(Owner: TV2 | Depends on: `C1`, `T2.2` | Status: `DONE` | LOG: `LOG-012` | Updated: `2026-12-04`)*: Tách query `FoodRepository` có/không `categoryId`, thêm composite indexes `idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_status_type_created_id`, `idx_orders_user_created_id` (`02_p2_menu_query_indexes.sql` + `schema.sql`) và đo `EXPLAIN ANALYZE`.
  - **Evidence:** Tách `findAllActive`/`findActiveByCategory`; `EXPLAIN ANALYZE` trong `docs/phase2-explain.md` (`MenuQueryExplainTest`): index danh mục và đơn hàng được dùng, list toàn bộ món không hưởng lợi, `idx_foods_status_id` không được dùng; `./mvnw test` pass `117/117`.

### Bước 2C — Track TV3: Bulkhead, Rate Limiting & Load Shedding (`feat/tv3-auth-bulkhead-k6`)
- [x] **`T3.1`** *(Owner: TV3 | Depends on: `C4` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Cài đặt GoF Decorator **`BulkheadPasswordHasher`** dùng `Semaphore` (`tryAcquire()` non-blocking, `finally release()`), nối vào `AdapterConfiguration.passwordHasher(...)` với `${AUTH_BCRYPT_MAX_CONCURRENT:8}`.
  - **Evidence:** Tạo `BulkheadPasswordHasher` + `AuthenticationCapacityExceeded`, nối `AdapterConfiguration` (`auth.bcrypt.max-concurrent: 8`); `BulkheadPasswordHasherTest` `3/3` (giới hạn permit, fail-fast, `0` rò rỉ khi lỗi) & `ArchitectureTest` `5/5` pass trong lượt full `.\mvnw.cmd test` `139/139` (`f734e2e`).
- [x] **`T3.2`** *(Owner: TV3 | Depends on: `C3`, `T3.1` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Ánh xạ `AuthenticationCapacityExceeded` sang **`503 Service Unavailable`** (`AUTH_BUSY`, `Cache-Control: no-store`, `Retry-After`) trong `AuthErrors` và tầng filter.
  - **Evidence:** Bổ sung handler `AuthenticationCapacityExceeded` → `503 AUTH_BUSY` (`Retry-After`, `Cache-Control: no-store`) trong `AuthErrors` và bắt lỗi tầng filter trong `LoadSheddingFilter`; `AuthWebAndServiceTest` `10/10` (`webLoginReturns503AuthBusyWhenBulkheadSaturated`, `webRegisterReturns503AuthBusyWhenBulkheadSaturated`) & `LoadSheddingFilterTest` `3/3` pass (`c868c4d`).
- [x] **`T3.3`** *(Owner: TV3 | Depends on: `C2`, `T2.1` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Mở rộng `LoginIpFilter` + `LoginRateLimiter` bao phủ thêm `POST /api/auth/register` (`REGISTER_RATE_LIMITED`); hỗ trợ Redis shared quota; xử lý trusted `X-Forwarded-For` từ Gatekeeper.
  - **Evidence:** Tạo `RateLimitStore`, `InMemoryRateLimitStore`, `RedisRateLimitStore` (Lua script nguyên tử + fail-fast fallback), `ClientIpResolver` (HMAC-SHA256 `X-Gateway-Signature` + `X-Gateway-Timestamp`), mở rộng `LoginRateLimiter`/`LoginIpFilter` cho `/api/auth/register`; `LoginIpFilterTest` `3/3`, `RateLimiterTest` `4/4`, `RedisRateLimitStoreTest` `2/2`, `RedisCacheConfigurationTest` `4/4`, và `RedisRateLimitIntegrationTest` `1/1` trên Testcontainers `redis:7-alpine` pass (`a87b2ac`).
- [x] **`T3.4`** *(Owner: TV3 | Depends on: `T3.1`, `T3.3` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Thêm Micrometer metrics theo dõi `auth.bcrypt.active`, `auth.bcrypt.rejected.503`, `auth.rate_limit.429` qua `/actuator/metrics`.
  - **Evidence:** Gắn `MeterRegistry` vào `BulkheadPasswordHasher` & `LoginRateLimiter`, mở `health,metrics` trong `application.yml`, giới hạn `/actuator/metrics/**` cho `ADMIN`; `BulkheadPasswordHasherTest` `3/3`, `RateLimiterTest` `4/4`, `FoodCartSecurityTest` `10/10`, và `AuthIntegrationTest` `9/9` (`actuatorAuthMetricsAreExposedOnlyToAdmin` trên MySQL `8.4` Testcontainers) pass (`ce24de5`).
  - **Amendment (`AMD-001` / `LOG-TV1-002`, `2026-12-10`):** Bổ sung Micrometer `byteme.bulkhead.lane.{active,rejected.503}` (tag `lane`: `search`/`customer_write`/`ops`), `hikaricp.connections.*` tách 2 pool (`byteme-public-pool` / `byteme-ops-pool`) và `gatekeeper.bulkhead.{active,rejected.503}` ở Gatekeeper; đã verify unit `TrafficLaneBulkheadFilterTest` (`2/2`) & `GatekeeperBulkheadE2eTest` (`1/1`), phần đo qua `/actuator/metrics` trên Testcontainers (`OpsBulkheadIsolationIntegrationTest`) chờ Docker Desktop.
- [x] **`T3.5`** *(Owner: TV3 | Depends on: `C3`, `T3.1` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Bổ sung `LoadSheddingFilter` bảo vệ nhóm đọc thực đơn / đặt hàng khỏi bão auth.
  - **Evidence:** Tạo `LoadSheddingFilter` (`org.example.platform.web`, `${AUTH_MAX_IN_FLIGHT:16}`, metrics `auth.load_shedding.*`) gắn trước `LoginIpFilter` trên `publicAuth`; `LoadSheddingFilterTest` `3/3` (cắt bão auth `503 AUTH_BUSY`, `GET /api/foods` & `POST /api/orders` đi qua bình thường, `0` rò rỉ permit), full `.\mvnw.cmd test` `139/139` + `gatekeeper` `1/1` pass (`842e694`).
  - **Amendment (`AMD-001` / `LOG-TV1-002`, `2026-12-10`):** Mở rộng Bulkhead bảo vệ `EMPLOYEE`/`ADMIN` giờ cao điểm (Phương án B): `TrafficLaneBulkheadFilter` (làn `search=20`, `customer_write=50`, miễn trừ `EMPLOYEE`/`ADMIN`), `DualPoolRoutingDataSource` + `LazyConnectionDataSourceProxy` (`byteme-public-pool=20`, `byteme-ops-pool=8`), `server.tomcat.threads.max=120`, và Staff JWT TTL `28800s` (`auth.staff-ttl-seconds`); đã pass unit `TrafficLaneBulkheadFilterTest` (`2/2`), `DualPoolRoutingDataSourceTest` (`1/1`), `AdaptersTest` (`3/3`), `ArchitectureTest` (`5/5`) trong `111/111` backend non-Docker (chờ Docker chạy `OpsBulkheadIsolationIntegrationTest`).

### Bước 2D — Track TV4: Gatekeeper Filters & Compose Isolation (`feat/tv4-gatekeeper-infra`)
- [x] **`T4.2`** *(Owner: TV4 | Depends on: `C2`, `C5`, `T4.1` | Status: `DONE` | LOG: `LOG-017, LOG-018` | Updated: `2026-12-06`)*: Cài đặt chuỗi filter biên trên Gatekeeper: body size limit, strip header giả mạo, edge IP rate limit (Redis), verify JWT RS256, gắn `X-Correlation-Id` + `X-Gateway-Signature` + trusted `X-Forwarded-For`, và cấu hình **`Retry` GatewayFilter non-nested theo hợp đồng `6.5` của TV1** (`502`/`504` chỉ cho `GET` và `POST /api/orders` có `Idempotency-Key`, không retry `4xx`/`429`/`503`).
  - **Evidence:** Cài đặt `HeaderSanitizationFilter`, `RequestBodySizeLimitFilter` (`413` + bounded cache replay body), `EdgeRateLimitFilter` + `RedisEdgeRateLimitStore`/`InMemoryEdgeRateLimitStore`, `EdgeJwtVerificationFilter` + `PublicKeyJwtVerifier`, `TrustedForwardingFilter` + `GatewayHmacSigner`, và 3 route `Retry` (`series: []`) trong `gatekeeper/src/main/resources/application.yml`. Full `.\mvnw.cmd -f gatekeeper/pom.xml test` trên Docker `29.8.1` pass `7/7` (`GatekeeperApplicationTest` 1/1, `GatekeeperE2eTest` 5/5, `GatekeeperRedisRateLimitIntegrationTest` 1/1) và `package` đóng gói `gatekeeper.jar` (`46,455,899` bytes).
  - **Amendment (`AMD-001` / `LOG-TV1-002`, `2026-12-10`):** Bổ sung `EdgeBulkheadFilter` (`ORDER = -150`) và `PublicKeyJwtVerifier.verifyAndExtractRole` lưu `ATTR_USER_ROLE`, cắt sớm `503` cho `auth` (`24`), `search` (`20`), `customer_write` (`50`) và miễn trừ `EMPLOYEE`/`ADMIN`; pass `7/7` test non-Docker (`GatekeeperApplicationTest` 1/1, `GatekeeperE2eTest` 5/5, `GatekeeperBulkheadE2eTest` 1/1) và đã đóng gói lại `gatekeeper/target/gatekeeper.jar` (`GatekeeperRedisRateLimitIntegrationTest` chờ Docker Desktop).
- [x] **`T4.3`** *(Owner: TV4 | Depends on: `T4.2` | Status: `DONE` | LOG: `LOG-017, LOG-018` | Updated: `2026-12-06`)*: Cập nhật `compose.yaml` chạy 4 container (`byteme-gatekeeper`, `byteme-backend`, `mysql`, `redis`) cô lập `internal-net`; gắn `InternalGatewayFilter` tại backend chống truy cập trực tiếp (tắt ở test MockMvc qua cờ `gateway.trust.enabled=false`).
  - **Evidence:** Thêm `ClientIpResolver.hasValidGatewaySignature` + `InternalGatewayFilter` (chặn bypass cả `/actuator/health/**` khi `byteme.gateway.enforce-internal-auth=true`) trong `SecurityConfiguration`; nâng cấp `compose.yaml` 4 container cô lập `internal-net`. Full `.\mvnw.cmd test` trên Docker `29.8.1` pass `145/145` (gồm `ArchitectureTest` 5/5, `InternalGatewayFilterTest` 4/4, `GatewayBypassWebTest` 1/1, `GatewayBypassIntegrationTest` 1/1); `docker compose up -d --build --wait` khởi chạy đủ 4 container healthy, `byteme-gatekeeper` chỉ giữ `public.pem` (không có `DB_*` / `private.pem`), và truy cập trực tiếp `byteme-backend:8080/api/foods` bị chặn `403 FORBIDDEN`.

---

## Giai đoạn 3 — Tuần 3: Tích hợp, Retry & Bộ Kiểm thử Tự động theo Thứ tự Phụ thuộc `TV1 → TV2 → TV3 → TV4` (5 mục)

> **Cổng chuyển pha (Gate 3 → 4):** Thực hiện theo đúng thứ tự phụ thuộc `TV1` (concurrency tests & retry policy/k6) → `TV2` (cache/query tests & baseline Tuần 4) → `TV3` (auth resilience & k6 mixed-load) → `TV4` (E2E biên — đã hoàn tất); hoàn tất `TransientRetryExecutor` + `k6 Retry Workload`, tích hợp đầy đủ 4 track trên Testcontainers / Docker Compose 4 container và pass toàn bộ integration/resilience/E2E tests trước khi lên Kaggle.

### Bước 3A — Track TV1: Kiểm thử Đồng thời & Azure Retry Policy (`feat/tv1-order-concurrency`)
- [x] **`T1.5`** *(Owner: TV1 | Depends on: `T1.1`, `T1.2`, `T1.3` | Status: `DONE` | LOG: `LOG-020` | Updated: `2026-12-06`)*: Viết trọn bộ **10 kịch bản kiểm thử đồng thời** (`OrderConcurrencyTest.java`) dùng `CountDownLatch` / `CyclicBarrier` trên Testcontainers MySQL 8.4.
  - **Evidence:** Tạo `src/test/java/org/example/OrderConcurrencyTest.java` (10 kịch bản `CyclicBarrier` trên MySQL `8.4` Testcontainers: mua món cuối `10` khách, mua ngược thứ tự `1→2`/`2→1`, checkout đồng thời cùng & khác `Idempotency-Key`, hủy đơn đồng thời, race hủy vs confirm, admin sửa món/ngừng bán vs checkout, thêm giỏ vs checkout, lỗi món 2 rollback món 1, timeout replay sau commit, race tạo giỏ user mới + sửa `CartService.addToCart` khóa `User → Cart` tránh stale snapshot `REPEATABLE READ`); `OrderConcurrencyTest` pass `10/10` trong lượt full `.\mvnw.cmd test` `163/163` (`0` failures/errors/skipped).
- [x] **`T1.7`** *(Owner: TV1 | Depends on: `C5`, `T1.2`, `T1.3` | Status: `DONE` | LOG: `LOG-020` | Updated: `2026-12-06`)*: Cài đặt **`TransientRetryExecutor`** chuẩn Azure ngoài `@Transactional` (`maxAttempts = 3`, `Exponential Backoff + Full Jitter`, `Retry Budget`, `Cancel` lỗi `4xx`, log `WARN`/`ERROR`, Micrometer metrics `byteme.retry.*`), viết `RetryPolicyTest.java` chứng minh không Nested Retries và viết **kịch bản k6 Retry Workload** (`kaggle/script/`, tôn trọng `Retry-After` với `429`/`503`, `Retry Budget <= 20%`, kiểm chứng chống Retry Storm & `0` đơn trùng).
  - **Evidence:** Tạo `TransientRetryExecutor` + mở rộng `RetryPolicyProperties`/`application.yml` (`budget-window-ms: 10000`, `min-retries-per-window: 10`) + nối `ObjectProvider<TransientRetryExecutor>` ngoài `@Transactional` vào `OrderController`, `CartController`, `FoodController` + mở rộng `GlobalErrors` sang `ConcurrencyFailureException`; viết `RetryPolicyTest.java` (`8/8` pass) + `kaggle/script/k6-retry-workload.js` (validate ES module `node --check` exit `0`). Full `.\mvnw.cmd test` pass `163/163` (gồm `ArchitectureTest` `5/5`, `DatabaseDesignTests` `12/12`) và `.\mvnw.cmd -f gatekeeper/pom.xml test` pass `7/7`.
  - **Amendment (`AMD-001` / `LOG-TV1-002`, `2026-12-10`):** Tách `RetryLane.OPS` (`opsBudget`, `ops-min-retries-per-window: 10`) khỏi `customerBudget` trong `TransientRetryExecutor`, chuyển `OrderController.confirm`/`updateStatus` và `FoodController.updateFood`/`deleteFood` sang `executeOps`, gắn thêm tag `lane` trên `byteme.retry.*`; `RetryPolicyTest` pass `9/9`.
  - **Amendment (`AMD-003` / `LOG-TV1-004`, `2026-12-10`):** Gỡ bỏ nhánh `OptimisticLockException` dư thừa trong `TransientRetryExecutor`, làm sạch comment `GlobalErrors` và thay các mock optimistic trong `RetryPolicyTest` sang `PessimisticLockingFailureException`/`PessimisticLockException`; `RetryPolicyTest` pass `9/9`.

### Bước 3B — Track TV2: Kiểm thử Cache-Aside & Baseline Đối chiếu (`feat/tv2-menu-cache-cqrs`)
- [x] **`T2.6`** *(Owner: TV2 | Depends on: `T2.2`, `T2.3`, `T2.4`, `T2.5` | Status: `DONE` | LOG: `LOG-013, LOG-021` | Updated: `2026-12-06`)*: Viết `MenuCacheAndQueryTest.java` chứng minh warm hit (`0` SQL query), rollback transaction không làm bẩn cache, `ArchitectureTest` pass; và chuẩn bị cấu hình nền cho đối chiếu Tuần 4 cùng TV1.
  - **Evidence:** `MenuCacheAndQueryTest` 5/5 (warm hit `0` SQL, rollback không đổi cache, đặt/hủy đơn và admin đổi món thấy ngay, Redis tắt vẫn xem và đặt được). Phần chuẩn bị đối chiếu Tuần 4: `docs/phase2-comparison-plan.md` (kế hoạch, chỉ số, rủi ro, việc cần chốt với TV1); không sửa code của TV1. Full `./mvnw test` trên `73803ad` pass `163/163`. Việc sửa code và đo thật thuộc `T1.6`.
  - **Amendment (`AMD-002` / `LOG-TV1-003`, `2026-12-10`):** Cập nhật `MenuCacheAndQueryTest` & `MenuCacheRedisTest` xác nhận `stock:all` không bị `DEL` khi checkout (`detail(1)` thấy tồn kho mới tức thì) và sentinel `NOT_FOUND` trả `404` với `0` SQL; đã compile sạch, chờ Docker Desktop để chạy lại full E2E.
  - **Amendment (`AMD-003` / `LOG-TV1-004`, `2026-12-10`):** Hủy bỏ phạm vi đối chiếu Optimistic Locking / Atomic Conditional Update ở `T1.6` (đồng bộ gỡ phụ thuộc `T2.6` của `T1.6` và xóa `docs/phase2-comparison-plan.md`); `T2.6` giữ nguyên phần nghiệm thu Cache-Aside (`MenuCacheAndQueryTest`).

### Bước 3C — Track TV3: Kiểm thử Auth Resilience & k6 Mixed-Load (`feat/tv3-auth-bulkhead-k6`)
- [x] **`T3.6`** *(Owner: TV3 | Depends on: `T3.1`, `T3.2`, `T3.3`, `T3.4`, `T3.5`, `T1.7` | Status: `DONE` | LOG: `LOG-023` | Updated: `2026-12-07`)*: Viết `AuthResilienceTest.java` mô phỏng flood login/register song song với `GET /api/foods`; viết **kịch bản k6 mixed-load** (tích hợp **k6 Retry Workload** của TV1 + đọc thực đơn + tìm kiếm + checkout tranh chấp + duplicate idempotency + auth flood) và **khung báo cáo phân tách `2xx` / `429` / `503` / tỷ lệ retry**.
  - **Evidence:** Tạo `AuthResilienceTest.java` (`3/3` pass trên Tomcat thật + Testcontainers MySQL `8.4`: `GET /api/foods` `100% 200 OK` trong flood login/register, cắt tải `503 AUTH_BUSY` có `Retry-After` + `no-store`, `0` permit leak trên `/actuator/metrics`, tách rõ `429 LOGIN_RATE_LIMITED`/`REGISTER_RATE_LIMITED`, commit `65b1b7c`); tạo `kaggle/script/k6-mixed-load.js` (tích hợp `k6-retry-workload.js` với 6 scenarios + `buildMixedLoadReport`/`handleSummary` tách `2xx`/`409`/`429`/`503`/`5xx` & retry amplification), `kaggle/script/k6-report-template.md`, cập nhật `kaggle/script/README.md` (`node --input-type=module --check` & dry-run `handleSummary` exit `0`). Full `.\mvnw.cmd test` trên Docker `29.8.0` pass `168/168` (`ArchitectureTest` `5/5`, `DatabaseDesignTests` `12/12`) và `.\mvnw.cmd -f gatekeeper/pom.xml test` pass `7/7`.
  - **Amendment (`AMD-001` / `LOG-TV1-002`, `2026-12-10`):** Mở rộng `kaggle/script/k6-mixed-load.js`, `k6-report-template.md`, `README.md` lên 8 scenarios (thêm `employee_ops`, `admin_ops`, metrics `byteme_ops_duration`, `byteme_ops_ok`, `byteme_bulkhead_503_overloaded`, mục `ops_isolation` trong `buildMixedLoadReport`) và bổ sung `OpsBulkheadIsolationIntegrationTest.java`; đã pass `node --input-type=module --check` & dry-run stub `buildMixedLoadReport` (`OpsBulkheadIsolationIntegrationTest` chờ Docker Desktop).

### Bước 3D — Track TV4: Kiểm thử E2E Biên & Chống Bypass (`feat/tv4-gatekeeper-infra`)
- [x] **`T4.4`** *(Owner: TV4 | Depends on: `T4.2`, `T4.3` | Status: `DONE` | LOG: `LOG-017, LOG-018` | Updated: `2026-12-06`)*: Viết E2E test kiểm tra chặn bypass gateway, từ chối token rác tại biên (`401`), giới hạn body quá lớn (`413`), và chặn giả mạo `X-Forwarded-For`.
  - **Evidence:** `GatekeeperE2eTest` (`5/5`), `GatekeeperRedisRateLimitIntegrationTest` (`1/1`), `InternalGatewayFilterTest` (`4/4`), `GatewayBypassWebTest` (`1/1`), `GatewayBypassIntegrationTest` (`1/1`) đều pass trong lượt full Docker (`.\mvnw.cmd test` `145/145`, `.\mvnw.cmd -f gatekeeper/pom.xml test` `7/7`), cùng smoke test `docker compose up --build` (`200` qua Gatekeeper có `X-Correlation-Id`, `401` thiếu/sai JWT tại biên, `403` khi bypass backend).

---

## Giai đoạn 4 — Tuần 4: Kaggle k6, ZAP, Xác minh Đồng thời & Nghiệm thu KPI (9 mục)

> **Cổng chuyển pha (Gate 4 → 5):** Thực hiện tuần tự theo từng thành viên `4A (TV1)` → `4B (TV2)` → `4C (TV3)` → `4D (TV4)` để hoàn tất đóng gói/chạy Kaggle k6, ZAP/BOLA, xác minh đồng thời nội bộ và ký đủ 6 KPI `V1`–`V6` trước khi mở Giai đoạn 5.

### Bước 4A — Track TV1: Đóng gói Hạ tầng Kaggle, Chạy k6/ZAP, Xác minh Đồng thời & Nghiệm thu KPI (V1, V3, V5)
- [ ] **`T4.5`** *(Owner: TV1 | Depends on: `T1.5`, `T2.6`, `T3.6`, `T4.4` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cập nhật `kaggle/script/byteme_kaggle_benchmark.ipynb` để cài `redis-server`, đóng gói `kaggle/dataset/` gồm 4 file (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`) và khởi chạy song song `gatekeeper.jar` (`:8080`) + `application.jar` (`:8081`).
  - **Evidence:** —
- [ ] **`T4.6`** *(Owner: TV1 | Depends on: `T4.5`, `T3.6`, `T1.7` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thực thi bộ kịch bản k6 (gồm **Retry Workload**) trên Kaggle CPU (4 vCPU / 30 GB RAM), xuất biểu đồ/kết quả `kaggle/results/phase2/` đối chiếu baseline Phase 1 (`P95 8,56 s`, `P99 10,02 s`), và chạy lại kiểm tra OWASP ZAP / BOLA cập nhật `docs/security-report.md`.
  - **Evidence:** —
- [ ] **`T1.6`** *(Owner: TV1 | Depends on: `T1.5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Ở Tuần 4, TV1 thực hiện xác minh tính đúng đắn & độ bền đặt hàng đồng thời cho cơ chế chính (**Pessimistic Locking + Lock Ordering + Idempotency + Azure Retry**) dưới tải tranh chấp cao lặp nhiều vòng (không đối chiếu Optimistic Locking hay Atomic Conditional Update), bảo đảm `0` overselling, `0` lost update, `0` double-restock, `0` duplicate checkout và `0` deadlock lọt qua retry.
  - **Evidence:** —
- [ ] **`V1`** *(Owner: TV1 | Depends on: `T4.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Độ trễ k6 trên Kaggle CPU (4 vCPU, 30 GB RAM, 50→200→500 VUs) đạt **`P95 < 500 ms`** và **`P99 < 1.200 ms`** trên tập request hợp lệ (so với baseline Phase 1: `P95 = 8,56 s`, `P99 = 10,02 s`).
  - **Evidence:** —
- [ ] **`V3`** *(Owner: TV1 | Depends on: `T1.5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tính đúng đắn đặt hàng đồng thời — pass **`10 / 10` kịch bản** trên Testcontainers MySQL 8.4 với **`0` overselling, `0` lost update, `0` double-restock, `0` duplicate checkout**.
  - **Evidence:** —
- [ ] **`V5`** *(Owner: TV1 | Depends on: `T1.7`, `T4.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: k6 Retry Workload chuẩn Azure — **`Retry amplification <= 20%`**, `0` đơn trùng sau timeout, không xảy ra Nested Retries hay Retry Storm.
  - **Evidence:** —

### Bước 4B — Track TV2: Nghiệm thu KPI Cache-Aside & Composite Index
- [ ] **`V2`** *(Owner: TV2 | Depends on: `T2.5`, `T4.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Throughput trung bình tăng rõ rệt trên luồng đọc thực đơn (so với baseline `~99 RPS`), Cache-Aside hit ratio `>= 80%`, `EXPLAIN ANALYZE` chứng minh sử dụng đúng composite index.
  - **Evidence:** —

### Bước 4C — Track TV3: Nghiệm thu KPI Cô lập Quá tải Xác thực
- [ ] **`V4`** *(Owner: TV3 | Depends on: `T3.6`, `T4.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tách biệt quá tải xác thực — báo cáo tách rõ `2xx` / `429` (quota) / `503 AUTH_BUSY` (overload), `0` rò rỉ permit `Semaphore`, luồng đọc thực đơn `GET /api/foods` giữ latency ổn định khi flood auth.
  - **Evidence:** —

### Bước 4D — Track TV4: Ký Cổng Kiểm chứng Cuối Phase 2
- [ ] **`V6`** *(Owner: TV4 | Depends on: `V1`, `V2`, `V3`, `V4`, `V5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cổng kiểm chứng cuối trước merge/nộp — full `./mvnw test` (`ArchitectureTest` + `DatabaseDesignTests` + toàn bộ integration tests) pass, `docker compose up` chạy đủ 4 container cô lập `internal-net`, và chạy lại OWASP ZAP / BOLA không phát sinh lỗ hổng mới.
  - **Evidence:** —

---

## Giai đoạn 5 — Tuần 5: Thí nghiệm So sánh Trước/Sau, Ablation & Báo cáo Thực nghiệm (7 mục)

> **Cổng hoàn tất Báo cáo Thực nghiệm Phase 2:** Thực thi tuần tự theo từng thành viên `5A (TV3)` → `5B (TV1)` → `5C (TV2)` → `5D (TV3)` → `5E (TV4)` → `5F (TV2)` để hoàn thiện toàn bộ dữ liệu đối chiếu tại `kaggle/results/comparison/` và báo cáo tổng hợp `docs/phase2-comparison-report.md`.

### Bước 5A — Track TV3: Hạ tầng Đối chứng Phase 1 vs Phase 2 & Telemetry
- [ ] **`E1`** *(Owner: TV3 | Depends on: `V6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Dựng harness/notebook đối chứng trên Kaggle & local chạy cùng cấu hình phần cứng cho cả **Phase 1 (`ed8be73`)** và **Phase 2** (hỗ trợ bật/tắt `Cache-Aside`, `Auth Bulkhead/LoadShedding`, `BYTEME_BULKHEAD_LANES_ENABLED`, `BYTEME_BULKHEAD_DUAL_POOL_ENABLED`, `GATEKEEPER_BULKHEAD_ENABLED`, `Gatekeeper`), tự động xuất báo cáo k6 **tách riêng từng endpoint, nhóm status (`2xx` / `429` / `503 AUTH_BUSY` / `503 SERVICE_OVERLOADED`) & khóa `ops_isolation`** và lưu snapshot telemetry nội bộ (`Actuator` `auth.bcrypt.*`, `byteme.retry.*`, `byteme.bulkhead.lane.*`, `gatekeeper.bulkhead.*`, dual Hikari `byteme-public-pool`/`byteme-ops-pool`, Tomcat, Redis `keyspace_hits`/`misses`, CPU/RAM).
  - **Evidence:** —

### Bước 5B — Track TV1: Đối chứng Đặt hàng Đồng thời & Retry Trước/Sau
- [ ] **`E2`** *(Owner: TV1 | Depends on: `T1.6`, `V3`, `V5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thực nghiệm đối chứng **Before (Phase 1 no-lock / no-idempotency)** vs **After (Phase 2 Pessimistic Locking + Lock Ordering + Idempotency & Azure Retry)** trên cùng bộ kịch bản tranh chấp `CyclicBarrier` (2 mức tranh chấp cao/thấp) và kịch bản retry sau timeout; định lượng số lỗi toàn vẹn bản cũ (`overselling`, `double-restock`, `duplicate order` > 0) so với `0` lỗi ở Phase 2, kèm bảng so sánh latency, conflict rate và retry amplification.
  - **Evidence:** —

### Bước 5C — Track TV2: Ablation Đường đọc Thực đơn & Fallback Redis
- [ ] **`E3`** *(Owner: TV2 | Depends on: `E1`, `V2` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thí nghiệm **Ablation Cache-Aside & Fallback** đối chiếu **Phase 2 Cache OFF** vs **Cache ON** (gồm Single-Flight chống stampede, `NOT_FOUND` sentinel TTL `15s` chống penetration, và `BYTEME_CACHE_EVICT_STOCK_ALL_ON_CHANGE=false` giữ `stock:all` dưới bão checkout) vs **Redis Down (fail-fast fallback)** trên workload đọc thực đơn nặng xen kẽ ghi giá/kho & request `404` lặp; đo RPS, P95/P99 đọc thực đơn, Redis hit ratio (`>= 80%`), tỷ lệ giảm SQL query, `0%` lỗi `5xx` khi Redis tắt và ghép cùng `EXPLAIN ANALYZE` (`docs/phase2-explain.md`).
  - **Evidence:** —

### Bước 5D — Track TV3: Ablation Cô lập Quá tải Xác thực & Vận hành (`Auth + Ops Bulkhead`)
- [ ] **`E4`** *(Owner: TV3 | Depends on: `E1`, `V4` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thí nghiệm **Ablation Bulkhead & Load Shedding** (`Auth Bulkhead` + `TrafficLaneBulkheadFilter` + `DualPoolRoutingDataSource` + `EdgeBulkheadFilter`) dùng `constant-arrival-rate` (bão `/api/auth/token` + `/api/auth/register` + `CUSTOMER` search/checkout song song `GET /api/foods` và luồng `employee_ops`/`admin_ops`), đối chiếu **tắt Bulkhead/LoadShedding (hoặc Phase 1)** vs **bật đầy đủ (`b=8`, `maxInFlight=16`, lane `search=20`/`customer_write=50`, dual Hikari `20/8`, Rate Limit)**; chứng minh `GET /api/foods` và `ops_isolation` giữ latency ổn định dưới SLO cùng số liệu `2xx`/`429`/`503 AUTH_BUSY`/`503 SERVICE_OVERLOADED`, `auth.bcrypt.active <= 8`, `0` rò rỉ permit.
  - **Evidence:** —

### Bước 5E — Track TV4: Đối chứng Apples-to-Apples k6 & Gatekeeper Overhead
- [ ] **`E5`** *(Owner: TV4 | Depends on: `E1`, `V1` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thí nghiệm **Apples-to-Apples Phase 1 (`ed8be73`) vs Phase 2** trên Kaggle CPU (`4 vCPU / 30 GB RAM`) sử dụng **đúng kịch bản k6 gốc của Phase 1** (`50→200→500 VUs`, 4 endpoints) ở 2 chế độ (tắt rate limit so sức chịu tải thuần, và bật bảo vệ đầy đủ), xuất biểu đồ & bảng so sánh P50/P95/P99 theo từng endpoint (`2xx` riêng, `429`/`503` riêng) và RPS.
  - **Evidence:** —
- [ ] **`E6`** *(Owner: TV4 | Depends on: `E1`, `V6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thí nghiệm **Gatekeeper Overhead & Edge Blocking** đối chiếu **Direct Backend (Phase 1)** vs **Qua Gatekeeper (Phase 2)**: đo latency overhead (ms) trên request hợp lệ, tỷ lệ chặn sớm lưu lượng độc hại tại biên (`401` token rác, `413` body > 1 MB, `429` edge spam, `403` bypass), và lập bảng đối chiếu cảnh báo OWASP ZAP / BOLA trước & sau (`docs/security-report.md`).
  - **Evidence:** —

### Bước 5F — Track TV2: Tổng hợp Báo cáo So sánh Trước–Sau & Biểu đồ Nghiệm thu
- [ ] **`E7`** *(Owner: TV2 | Depends on: `E2`, `E3`, `E4`, `E5`, `E6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tổng hợp toàn bộ dữ liệu thô, biểu đồ đối chiếu vào `kaggle/results/comparison/` và viết báo cáo thực nghiệm đối chiếu hoàn chỉnh tại **`docs/phase2-comparison-report.md`** chứng minh mức cải thiện định lượng của từng cải tiến (Mục 2–Mục 5 + Retry) so với phiên bản ban đầu.
  - **Evidence:** —
