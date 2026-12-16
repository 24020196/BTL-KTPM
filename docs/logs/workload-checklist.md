# Workload Checklist — Dự án ByteMe Phase 2 (`org.example`)

> [← Quay lại README chính](../../README.md) | [Xem Bản đồ Mã nguồn (`codebase-log.md`)](./codebase-log.md) | [Xem Nhật ký Thay đổi (`changelog.md`)](./changelog.md) | [Kế hoạch Phase 2 (`phase2-improvements.md`)](../phase2-improvements.md) | TV1–TV4: [TV1](./tv1/changelog.md) · [TV2](./tv2/changelog.md) · [TV3](./tv3/changelog.md) · [TV4](./tv4/changelog.md)

Tài liệu này theo dõi tiến độ triển khai và nghiệm thu toàn bộ **39 hạng mục Phase 2** của dự án **ByteMe (`org.example`)** được sắp xếp theo **lịch trình tuần tự 4 Giai đoạn / 4 Tuần** (thứ tự phụ thuộc từ trên xuống dưới), đồng bộ với Mục `7.3` của [docs/phase2-improvements.md](../phase2-improvements.md) và quy trình benchmark Tuần 4 tại [phase2-benchmark-playbook](../../.agents/skills/phase2-benchmark-playbook/SKILL.md).

---

## Quy ước Cập nhật Bắt buộc cho AI Agent

Mọi AI Agent làm việc trên dự án **phải** tuân thủ quy trình cập nhật checklist gắn với quy trình 5 bước trong [`AGENTS.md`](../../AGENTS.md):

1. **Bước 1 (`Read Log`):** Đọc file này cùng 2 file mốc nền [`codebase-log.md`](./codebase-log.md), [`changelog.md`](./changelog.md) và các file log phân vùng trong `docs/logs/tv1..4/` để nắm trạng thái hiện tại, kiểm tra các mục tiên quyết trong `Depends on`, tránh xung đột hoặc làm trùng đầu việc.
2. **Bước 4 (`Pre-Execution Log`):** Ghi `IN_PROGRESS` vào `docs/logs/tv{x}/changelog.md` với mã `LOG-TV{x}-xxx`. Nếu tác vụ gắn với một hoặc nhiều mã việc thuộc sở hữu (`Owner`) của mình trong checklist (`C1`–`C5`, `T1.1`–`T4.6`, `V1`–`V6`), **chỉ cập nhật duy nhất dòng mã việc đó** sang `IN_PROGRESS`, điền `LOG-TV{x}-xxx` và ngày `YYYY-MM-DD` trước khi sửa code/chạy lệnh. **CẤM sửa 2 bảng `Progress Summary` trên nhánh cá nhân/PR.**
3. **Bước 5 (`Execute, Verify & Post-Execution Log`):** **Chỉ tick `- [x]` và đổi `Status` sang `DONE` sau khi đã chạy kiểm chứng thực tế thành công**, đồng thời:
   - Chỉ cập nhật dòng mã việc thuộc sở hữu (`Owner`) của mình (không sửa dòng của thành viên khác).
   - Điền mã `LOG-TV{x}-xxx` và ngày hoàn thành (`YYYY-MM-DD`).
   - Ghi rõ bằng chứng kiểm chứng ở dòng con `- **Evidence:**` (ví dụ: tên test class pass, kết quả `./mvnw test`, output `EXPLAIN ANALYZE`, số liệu k6/metric).
   - **CẤM sửa 2 bảng `Progress Summary` trên nhánh cá nhân/PR** để tránh xung đột merge; 2 bảng tổng quan chỉ được tính toán và cập nhật khi chốt giai đoạn trên nhánh chính (`main`) theo lệnh tường minh của người dùng.
   - Nếu tác vụ bị chặn, đặt `Status: BLOCKED` và nêu rõ nguyên nhân ở `Evidence`; nếu phải hoàn tác (`ROLLED_BACK`), trả về `- [ ]` và `Status: TODO`.

**Cấu trúc chuẩn mỗi mục:**
```markdown
- [ ] **`T1.1`** *(Owner: TV1 | Depends on: `C1`, `C4` | Status: `TODO` | LOG: `LOG-TV1-001` | Updated: `—`)*: <Mô tả đầu việc>
  - **Evidence:** —
```

**4 trạng thái chuẩn:** `TODO` | `IN_PROGRESS` | `DONE` | `BLOCKED`

---

## Tổng quan Tiến độ (Progress Summary)

> [!IMPORTANT]
> **Quy tắc chống xung đột merge:** Trên mọi nhánh cá nhân / PR, **CẤM sửa** 2 bảng `Progress Summary` dưới đây. Chỉ cập nhật số đếm tổng quan khi chốt giai đoạn trên nhánh chính (`main`) theo lệnh tường minh của người dùng.

### Theo Giai đoạn / Tuần (Lịch trình tuần tự)

| Giai đoạn | Phạm vi mã việc | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Giai đoạn 1 — Tuần 1: Shared Contracts & Hạ tầng** | `C1`–`C5`, `T2.1`, `T4.1` | `7 / 7` | `100%` |
| **Giai đoạn 2 — Tuần 2: Triển khai Lõi (`TV1 → TV2 → TV3 → TV4`)** | `T1.1`–`T1.4`, `T2.2`–`T2.5`, `T3.1`–`T3.5`, `T4.2`–`T4.3` | `15 / 15` | `100%` |
| **Giai đoạn 3 — Tuần 3: Tích hợp, Retry & Kiểm thử (`TV1 → TV2 → TV3 → TV4`)** | `T1.5`, `T1.7`, `T2.6`, `T3.6`, `T4.4` | `5 / 5` | `100%` |
| **Giai đoạn 4 — Tuần 4: Benchmark Lặp TN1–TN4 trên Kaggle, ZAP & Nghiệm thu** | `W4.1`–`W4.7`, `V1`–`V5` | `0 / 12` | `0%` |
| **Tổng cộng toàn Phase 2** | **39 hạng mục** | **`27 / 39`** | **`69%`** |

### Theo Nhóm / Thành viên

| Nhóm / Thành viên | Phạm vi mã việc | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Shared Contracts Tuần 1** | `C1`–`C5` | `5 / 5` | `100%` |
| **Track TV1 — Mục 2, Retry & TN1** | `T1.1`–`T1.5`, `T1.7`, `W4.1` | `6 / 7` | `86%` |
| **Track TV2 — Mục 3, Cache/CQRS & TN2** | `T2.1`–`T2.6`, `W4.2`–`W4.3` | `6 / 8` | `75%` |
| **Track TV3 — Mục 4, Auth Resilience & TN3** | `T3.1`–`T3.6`, `W4.4`–`W4.5` | `6 / 8` | `75%` |
| **Track TV4 — Mục 5, Gatekeeper, TN4 & ZAP** | `T4.1`–`T4.4`, `W4.6`–`W4.7` | `4 / 6` | `67%` |
| **Nghiệm thu & KPI Phase 2** | `V1`–`V5` | `0 / 5` | `0%` |

---

## Giai đoạn 1 — Tuần 1: Chốt Shared Contracts & Dựng Hạ tầng Nền tảng (7 mục)

> **Cổng chuyển pha (Gate 1 → 2):** Toàn bộ 5 hợp đồng dùng chung (`C1`–`C5`), khung Redis (`T2.1`) và skeleton `gatekeeper/` (`T4.1`) phải được thống nhất trước khi các nhánh tính năng bắt đầu code song song.

- [x] **`C1`** *(Owner: TV1 & TV2 | Depends on: `—` | Status: `DONE` | LOG: `LOG-006, LOG-007` | Updated: `2026-12-03`)*: Chốt Hợp đồng Schema không thêm Flyway — giữ `ddl-auto: none`, cập nhật đồng bộ `src/main/resources/db/schema.sql` cùng 2 script `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` & `02_p2_menu_query_indexes.sql`, bảo đảm `DatabaseDesignTests` & `seed.sql` pass.
  - **Evidence:** Đã triển khai `schema.sql` (`version`, `cart_revision`, `ck_foods_stock_non_negative`, 4 composite index nội tuyến, bảng `idempotency_keys`) cùng `db/upgrades/01_p2_order_concurrency_idempotency.sql` & `02_p2_menu_query_indexes.sql`; full `.\mvnw.cmd test` pass `98/98` trên Testcontainers MySQL `8.4.13` (gồm `DatabaseDesignTests` `12/12`, `AuthIntegrationTest` `8/8`, `OrderIntegrationTest` `14/14`, `ArchitectureTest` `5/5`, `Phase2ContractsTest` `6/6`) và `.\mvnw.cmd -f gatekeeper/pom.xml test` pass `1/1`.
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
- [x] **`T1.3`** *(Owner: TV1 | Depends on: `C1`, `T1.2` | Status: `DONE` | LOG: `LOG-008, LOG-TV1-002` | Updated: `2026-12-13`)*: Triển khai `Idempotency-Key` (`idempotency_keys` với `UNIQUE(user_id, operation, idempotency_key)` + `request_hash` gồm payload & `cart_revision`, replay response khi trùng hợp lệ, trả `409 IDEMPOTENCY_CONFLICT` khi sai payload).
  - **Evidence:** Đã triển khai ở `LOG-008`; đến `LOG-TV1-002` (2026-12-13) đã **gỡ bỏ hoàn toàn** `idempotency_keys`/`Idempotency-Key`/`cart_revision` theo quyết định tinh giản (chỉ giữ Pessimistic Locking + `TransientRetryExecutor` tại Backend DB, tắt retry `POST /api/orders` ở Gatekeeper & k6).
- [x] **`T1.4`** *(Owner: TV1 | Depends on: `C3`, `T1.1` | Status: `DONE` | LOG: `LOG-008` | Updated: `2026-12-03`)*: Phát Domain Events `MenuChangedEvent` & `StockChangedEvent` tại điểm kết thúc nghiệp vụ ghi trong `FoodService` / `OrderService` (phối hợp TV2).
  - **Evidence:** Phát `MenuChangedEvent` & `StockChangedEvent` trong `FoodService` và `OrderService`; `FoodServiceTest` `11/11`, `OrderServiceTest` `10/10`, và `OrderIntegrationTest.domainEventsArePublishedAfterCommitOnlyForFoodAndOrderWrites` (xác minh `@TransactionalEventListener(AFTER_COMMIT)` chỉ bắn sau commit, không bắn khi rollback) pass.

### Bước 2B — Track TV2: Logical CQRS, Cache-Aside & Indexes (`feat/tv2-menu-cache-cqrs`)
- [x] **`T2.2`** *(Owner: TV2 | Depends on: `C4`, `T2.1` | Status: `DONE` | LOG: `LOG-009` | Updated: `2026-12-04`)*: Tách Query Side **`MenuQueryService`** (Logical CQRS) khỏi Command Side `FoodService`; thiết kế **`MenuItemView`** (metadata) + lớp **`stock`** nội bộ ghép trả `FoodDto` giữ nguyên hợp đồng `openapi.yaml`.
  - **Evidence:** Tạo `MenuQueryService` (2 `GET` của `FoodController`), bỏ 2 hàm đọc tương ứng khỏi `FoodService`; `./mvnw test` pass `108/108` (`MenuQueryServiceTest` 2, `FoodCartSecurityTest` 9, `ArchitectureTest` 5).
- [x] **`T2.3`** *(Owner: TV2 | Depends on: `T2.1`, `T2.2` | Status: `DONE` | LOG: `LOG-010` | Updated: `2026-12-04`)*: Triển khai **Cache-Aside** (`getActiveFoods`, `getFoodById`) với TTL `60s` + jitter cho `MenuItemView`, TTL `2–5s` cho `stock`, fallback fail-fast có giới hạn về MySQL khi Redis mất kết nối (không chạy retry loop).
  - **Evidence:** Cache-Aside trong `MenuQueryService`; `./mvnw test` pass `114/114` (`MenuQueryServiceTest` 7, `MenuCacheRedisTest` 1 trên Redis thật: đọc lặp không chạm repository, TTL `60-70s`/`3s`, Redis tắt vẫn trả thực đơn). Chưa evict theo event (`T2.4`).
- [x] **`T2.4`** *(Owner: TV2 | Depends on: `C3`, `T1.4`, `T2.3` | Status: `DONE` | LOG: `LOG-011` | Updated: `2026-12-04`)*: Triển khai listener `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` xử lý `MenuChangedEvent` (`INCR meta version`) và `StockChangedEvent` (`DEL stock`).
  - **Evidence:** `MenuCacheInvalidationListener`; `./mvnw test` pass `116/116` (`MenuCacheInvalidationTest` 2: chỉ evict sau commit, rollback giữ nguyên cache; `MenuCacheRedisTest`: đổi giá thấy ngay sau khi listener chạy).
- [x] **`T2.5`** *(Owner: TV2 | Depends on: `C1`, `T2.2` | Status: `DONE` | LOG: `LOG-012` | Updated: `2026-12-04`)*: Tách query `FoodRepository` có/không `categoryId`, thêm composite indexes `idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_status_type_created_id`, `idx_orders_user_created_id` (`02_p2_menu_query_indexes.sql` + `schema.sql`) và đo `EXPLAIN ANALYZE`.
  - **Evidence:** Tách `findAllActive`/`findActiveByCategory`; `EXPLAIN ANALYZE` trong `docs/phase2-explain.md` (`MenuQueryExplainTest`): index danh mục và đơn hàng được dùng, list toàn bộ món không hưởng lợi, `idx_foods_status_id` không được dùng; `./mvnw test` pass `117/117`. Đo lại từ schema Phase 1 ở `kaggle/index/` (`LOG-TV2-001`): index đơn hàng sửa được hàng đợi, không sửa được lọc đơn đã hoàn tất; hai index thực đơn không đo được lợi ích.

### Bước 2C — Track TV3: Bulkhead, Rate Limiting & Load Shedding (`feat/tv3-auth-bulkhead-k6`)
- [x] **`T3.1`** *(Owner: TV3 | Depends on: `C4` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Cài đặt GoF Decorator **`BulkheadPasswordHasher`** dùng `Semaphore` (`tryAcquire()` non-blocking, `finally release()`), nối vào `AdapterConfiguration.passwordHasher(...)` với `${AUTH_BCRYPT_MAX_CONCURRENT:8}`.
  - **Evidence:** Tạo `BulkheadPasswordHasher` + `AuthenticationCapacityExceeded`, nối `AdapterConfiguration` (`auth.bcrypt.max-concurrent: 8`); `BulkheadPasswordHasherTest` `3/3` (giới hạn permit, fail-fast, `0` rò rỉ khi lỗi) & `ArchitectureTest` `5/5` pass trong lượt full `.\mvnw.cmd test` `139/139` (`f734e2e`).
- [x] **`T3.2`** *(Owner: TV3 | Depends on: `C3`, `T3.1` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Ánh xạ `AuthenticationCapacityExceeded` sang **`503 Service Unavailable`** (`AUTH_BUSY`, `Cache-Control: no-store`, `Retry-After`) trong `AuthErrors` và tầng filter.
  - **Evidence:** Bổ sung handler `AuthenticationCapacityExceeded` → `503 AUTH_BUSY` (`Retry-After`, `Cache-Control: no-store`) trong `AuthErrors` và bắt lỗi tầng filter trong `LoadSheddingFilter`; `AuthWebAndServiceTest` `10/10` (`webLoginReturns503AuthBusyWhenBulkheadSaturated`, `webRegisterReturns503AuthBusyWhenBulkheadSaturated`) & `LoadSheddingFilterTest` `3/3` pass (`c868c4d`).
- [x] **`T3.3`** *(Owner: TV3 | Depends on: `C2`, `T2.1` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Mở rộng `LoginIpFilter` + `LoginRateLimiter` bao phủ thêm `POST /api/auth/register` (`REGISTER_RATE_LIMITED`); hỗ trợ Redis shared quota; xử lý trusted `X-Forwarded-For` từ Gatekeeper.
  - **Evidence:** Tạo `RateLimitStore`, `InMemoryRateLimitStore`, `RedisRateLimitStore` (Lua script nguyên tử + fail-fast fallback), `ClientIpResolver` (HMAC-SHA256 `X-Gateway-Signature` + `X-Gateway-Timestamp`), mở rộng `LoginRateLimiter`/`LoginIpFilter` cho `/api/auth/register`; `LoginIpFilterTest` `3/3`, `RateLimiterTest` `4/4`, `RedisRateLimitStoreTest` `2/2`, `RedisCacheConfigurationTest` `4/4`, và `RedisRateLimitIntegrationTest` `1/1` trên Testcontainers `redis:7-alpine` pass (`a87b2ac`).
- [x] **`T3.4`** *(Owner: TV3 | Depends on: `T3.1`, `T3.3` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Thêm Micrometer metrics theo dõi `auth.bcrypt.active`, `auth.bcrypt.rejected.503`, `auth.rate_limit.429` qua `/actuator/metrics`.
  - **Evidence:** Gắn `MeterRegistry` vào `BulkheadPasswordHasher` & `LoginRateLimiter`, mở `health,metrics` trong `application.yml`, giới hạn `/actuator/metrics/**` cho `ADMIN`; `BulkheadPasswordHasherTest` `3/3`, `RateLimiterTest` `4/4`, `FoodCartSecurityTest` `10/10`, và `AuthIntegrationTest` `9/9` (`actuatorAuthMetricsAreExposedOnlyToAdmin` trên MySQL `8.4` Testcontainers) pass (`ce24de5`).
- [x] **`T3.5`** *(Owner: TV3 | Depends on: `C3`, `T3.1` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Bổ sung `LoadSheddingFilter` bảo vệ nhóm đọc thực đơn / đặt hàng khỏi bão auth.
  - **Evidence:** Tạo `LoadSheddingFilter` (`org.example.platform.web`, `${AUTH_MAX_IN_FLIGHT:16}`, metrics `auth.load_shedding.*`) gắn trước `LoginIpFilter` trên `publicAuth`; `LoadSheddingFilterTest` `3/3` (cắt bão auth `503 AUTH_BUSY`, `GET /api/foods` & `POST /api/orders` đi qua bình thường, `0` rò rỉ permit), full `.\mvnw.cmd test` `139/139` + `gatekeeper` `1/1` pass (`842e694`).

### Bước 2D — Track TV4: Gatekeeper Filters & Compose Isolation (`feat/tv4-gatekeeper-infra`)
- [x] **`T4.2`** *(Owner: TV4 | Depends on: `C2`, `C5`, `T4.1` | Status: `DONE` | LOG: `LOG-017, LOG-018` | Updated: `2026-12-06`)*: Cài đặt chuỗi filter biên trên Gatekeeper: body size limit, strip header giả mạo, edge IP rate limit (Redis), verify JWT RS256, gắn `X-Correlation-Id` + `X-Gateway-Signature` + trusted `X-Forwarded-For`, và cấu hình **`Retry` GatewayFilter non-nested theo hợp đồng `6.5` của TV1** (`502`/`504` chỉ cho `GET` và `POST /api/orders` có `Idempotency-Key`, không retry `4xx`/`429`/`503`).
  - **Evidence:** Cài đặt `HeaderSanitizationFilter`, `RequestBodySizeLimitFilter` (`413` + bounded cache replay body), `EdgeRateLimitFilter` + `RedisEdgeRateLimitStore`/`InMemoryEdgeRateLimitStore`, `EdgeJwtVerificationFilter` + `PublicKeyJwtVerifier`, `TrustedForwardingFilter` + `GatewayHmacSigner`, và 3 route `Retry` (`series: []`) trong `gatekeeper/src/main/resources/application.yml`. Full `.\mvnw.cmd -f gatekeeper/pom.xml test` trên Docker `29.8.1` pass `7/7` (`GatekeeperApplicationTest` 1/1, `GatekeeperE2eTest` 5/5, `GatekeeperRedisRateLimitIntegrationTest` 1/1) và `package` đóng gói `gatekeeper.jar` (`46,455,899` bytes).
- [x] **`T4.3`** *(Owner: TV4 | Depends on: `T4.2` | Status: `DONE` | LOG: `LOG-017, LOG-018` | Updated: `2026-12-06`)*: Cập nhật `compose.yaml` chạy 4 container (`byteme-gatekeeper`, `byteme-backend`, `mysql`, `redis`) cô lập `internal-net`; gắn `InternalGatewayFilter` tại backend chống truy cập trực tiếp (tắt ở test MockMvc qua cờ `gateway.trust.enabled=false`).
  - **Evidence:** Thêm `ClientIpResolver.hasValidGatewaySignature` + `InternalGatewayFilter` (chặn bypass cả `/actuator/health/**` khi `byteme.gateway.enforce-internal-auth=true`) trong `SecurityConfiguration`; nâng cấp `compose.yaml` 4 container cô lập `internal-net`. Full `.\mvnw.cmd test` trên Docker `29.8.1` pass `145/145` (gồm `ArchitectureTest` 5/5, `InternalGatewayFilterTest` 4/4, `GatewayBypassWebTest` 1/1, `GatewayBypassIntegrationTest` 1/1); `docker compose up -d --build --wait` khởi chạy đủ 4 container healthy, `byteme-gatekeeper` chỉ giữ `public.pem` (không có `DB_*` / `private.pem`), và truy cập trực tiếp `byteme-backend:8080/api/foods` bị chặn `403 FORBIDDEN`.

---

## Giai đoạn 3 — Tuần 3: Tích hợp, Retry & Bộ Kiểm thử Tự động theo Thứ tự Phụ thuộc `TV1 → TV2 → TV3 → TV4` (5 mục)

> **Cổng chuyển pha (Gate 3 → 4):** Thực hiện theo đúng thứ tự phụ thuộc `TV1` (concurrency tests & retry policy/k6) → `TV2` (cache/query tests & baseline Tuần 4) → `TV3` (auth resilience & k6 mixed-load) → `TV4` (E2E biên — đã hoàn tất); hoàn tất `TransientRetryExecutor` + `k6 Retry Workload`, tích hợp đầy đủ 4 track trên Testcontainers / Docker Compose 4 container và pass toàn bộ integration/resilience/E2E tests trước khi lên Kaggle.

### Bước 3A — Track TV1: Kiểm thử Đồng thời & Azure Retry Policy (`feat/tv1-order-concurrency`)
- [x] **`T1.5`** *(Owner: TV1 | Depends on: `T1.1`, `T1.2`, `T1.3` | Status: `DONE` | LOG: `LOG-020, LOG-TV1-002` | Updated: `2026-12-13`)*: Viết trọn bộ **10 kịch bản kiểm thử đồng thời** (`OrderConcurrencyTest.java`) dùng `CountDownLatch` / `CyclicBarrier` trên Testcontainers MySQL 8.4.
  - **Evidence:** Tạo `src/test/java/org/example/OrderConcurrencyTest.java` (10 kịch bản `CyclicBarrier` ở `LOG-020`, pass `10/10` trong lượt full `163/163`); từ `LOG-TV1-002` (2026-12-13) rút gọn còn **9 kịch bản** Pessimistic Locking (sửa `scenario03` không dùng `Idempotency-Key`, bỏ `scenario09`).
- [x] **`T1.7`** *(Owner: TV1 | Depends on: `C5`, `T1.2`, `T1.3` | Status: `DONE` | LOG: `LOG-020, LOG-TV1-002` | Updated: `2026-12-13`)*: Cài đặt **`TransientRetryExecutor`** chuẩn Azure ngoài `@Transactional` (`maxAttempts = 3`, `Exponential Backoff + Full Jitter`, `Retry Budget`, `Cancel` lỗi `4xx`, log `WARN`/`ERROR`, Micrometer metrics `byteme.retry.*`), viết `RetryPolicyTest.java` chứng minh không Nested Retries và viết **kịch bản k6 Retry Workload** (`kaggle/script/`, tôn trọng `Retry-After` với `429`/`503`, `Retry Budget <= 20%`, kiểm chứng chống Retry Storm & `0` đơn trùng).
  - **Evidence:** Tạo `TransientRetryExecutor` + `RetryPolicyTest.java` (`8/8` pass ở `LOG-020`); từ `LOG-TV1-002` (2026-12-13) giới hạn Retry **chỉ dừng ở Backend DB `TransientRetryExecutor`** (thu hẹp về `PessimisticLockingFailureException`), tắt Retry ở Gatekeeper & xóa `k6-retry-workload.js`.

### Bước 3B — Track TV2: Kiểm thử Cache-Aside & Baseline Đối chiếu (`feat/tv2-menu-cache-cqrs`)
- [x] **`T2.6`** *(Owner: TV2 | Depends on: `T2.2`, `T2.3`, `T2.4`, `T2.5` | Status: `DONE` | LOG: `LOG-013, LOG-021` | Updated: `2026-12-06`)*: Viết `MenuCacheAndQueryTest.java` chứng minh warm hit (`0` SQL query), rollback transaction không làm bẩn cache, `ArchitectureTest` pass; và chuẩn bị cấu hình nền cho đối chiếu Tuần 4 cùng TV1.
  - **Evidence:** `MenuCacheAndQueryTest` 5/5 (warm hit `0` SQL, rollback không đổi cache, đặt/hủy đơn và admin đổi món thấy ngay, Redis tắt vẫn xem và đặt được). Phần chuẩn bị đối chiếu Tuần 4: `docs/phase2-comparison-plan.md` (kế hoạch, chỉ số, rủi ro, việc cần chốt với TV1); không sửa code của TV1. Full `./mvnw test` trên `73803ad` pass `163/163`. Việc sửa code và đo thật thuộc `T1.6`.

### Bước 3C — Track TV3: Kiểm thử Auth Resilience & k6 Mixed-Load (`feat/tv3-auth-bulkhead-k6`)
- [x] **`T3.6`** *(Owner: TV3 | Depends on: `T3.1`, `T3.2`, `T3.3`, `T3.4`, `T3.5`, `T1.7` | Status: `DONE` | LOG: `LOG-023` | Updated: `2026-12-07`)*: Viết `AuthResilienceTest.java` mô phỏng flood login/register song song với `GET /api/foods`; viết **kịch bản k6 mixed-load** (tích hợp **k6 Retry Workload** của TV1 + đọc thực đơn + tìm kiếm + checkout tranh chấp + duplicate idempotency + auth flood) và **khung báo cáo phân tách `2xx` / `429` / `503` / tỷ lệ retry**.
  - **Evidence:** Tạo `AuthResilienceTest.java` (`3/3` pass trên Tomcat thật + Testcontainers MySQL `8.4`: `GET /api/foods` `100% 200 OK` trong flood login/register, cắt tải `503 AUTH_BUSY` có `Retry-After` + `no-store`, `0` permit leak trên `/actuator/metrics`, tách rõ `429 LOGIN_RATE_LIMITED`/`REGISTER_RATE_LIMITED`, commit `65b1b7c`); tạo `kaggle/script/k6-mixed-load.js` (tích hợp `k6-retry-workload.js` với 6 scenarios + `buildMixedLoadReport`/`handleSummary` tách `2xx`/`409`/`429`/`503`/`5xx` & retry amplification), `kaggle/script/k6-report-template.md`, cập nhật `kaggle/script/README.md` (`node --input-type=module --check` & dry-run `handleSummary` exit `0`). Full `.\mvnw.cmd test` trên Docker `29.8.0` pass `168/168` (`ArchitectureTest` `5/5`, `DatabaseDesignTests` `12/12`) và `.\mvnw.cmd -f gatekeeper/pom.xml test` pass `7/7`.

### Bước 3D — Track TV4: Kiểm thử E2E Biên & Chống Bypass (`feat/tv4-gatekeeper-infra`)
- [x] **`T4.4`** *(Owner: TV4 | Depends on: `T4.2`, `T4.3` | Status: `DONE` | LOG: `LOG-017, LOG-018` | Updated: `2026-12-06`)*: Viết E2E test kiểm tra chặn bypass gateway, từ chối token rác tại biên (`401`), giới hạn body quá lớn (`413`), và chặn giả mạo `X-Forwarded-For`.
  - **Evidence:** `GatekeeperE2eTest` (`5/5`), `GatekeeperRedisRateLimitIntegrationTest` (`1/1`), `InternalGatewayFilterTest` (`4/4`), `GatewayBypassWebTest` (`1/1`), `GatewayBypassIntegrationTest` (`1/1`) đều pass trong lượt full Docker (`.\mvnw.cmd test` `145/145`, `.\mvnw.cmd -f gatekeeper/pom.xml test` `7/7`), cùng smoke test `docker compose up --build` (`200` qua Gatekeeper có `X-Correlation-Id`, `401` thiếu/sai JWT tại biên, `403` khi bypass backend).

---

## Giai đoạn 4 — Tuần 4: Benchmark Lặp TN1–TN4 trên Kaggle, OWASP ZAP & Nghiệm thu Phase 2 (12 mục)

> **Cổng hoàn tất Phase 2:** Áp dụng thống nhất quy trình trong [phase2-benchmark-playbook](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) và thư viện dùng chung [scripts/common/](../../phase2-benchmark/dataset/scripts/common/k6_common.js) trên Kaggle CPU (4 vCPU / 30 GB RAM, `1 vòng = 1 file .jar`, xuất `6` JSON phân tích mỗi vòng về `phase2-benchmark/results/tn{N}/<round>/`), chạy lại OWASP ZAP / BOLA và ký nghiệm thu đủ `V1`–`V5`. *(Ghi chú phạm vi: `T1.6` đối chiếu Optimistic Locking đã được gỡ bỏ theo quyết định tinh giản ở `LOG-TV1-002`.)*

### Hướng dẫn gọi nhanh cho AI Agent từng TV

| Thành viên | Prompt gợi ý cho AI Agent | Skill & Tài liệu Agent tự nạp | Đầu việc thực thi |
| :---: | :--- | :--- | :--- |
| **TV1** | `"Thực hiện công việc Tuần 4 của TV1 theo workload-checklist.md"` | [`AGENTS.md`](../../AGENTS.md) · [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) · [`k6-testing-verify`](../../.agents/skills/k6-testing-verify/SKILL.md) · [`tn1-concurrency-retry-spec.md`](../ThiNghiem/tn1-concurrency-retry-spec.md) | `W4.1` → `V1` |
| **TV2** | `"Thực hiện công việc Tuần 4 của TV2 theo workload-checklist.md"` | [`AGENTS.md`](../../AGENTS.md) · [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) · [`k6-create`](../../.agents/skills/k6-create/SKILL.md) · [`k6-testing-verify`](../../.agents/skills/k6-testing-verify/SKILL.md) · [`tn2-cache-cqrs-spec.md`](../ThiNghiem/tn2-cache-cqrs-spec.md) | `W4.2` → `W4.3` → `V2` |
| **TV3** | `"Thực hiện công việc Tuần 4 của TV3 theo workload-checklist.md"` | [`AGENTS.md`](../../AGENTS.md) · [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) · [`k6-create`](../../.agents/skills/k6-create/SKILL.md) · [`k6-testing-verify`](../../.agents/skills/k6-testing-verify/SKILL.md) · [`tn3-auth-resilience-spec.md`](../ThiNghiem/tn3-auth-resilience-spec.md) | `W4.4` → `W4.5` → `V3` |
| **TV4** | `"Thực hiện công việc Tuần 4 của TV4 theo workload-checklist.md"` | [`AGENTS.md`](../../AGENTS.md) · [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) · [`k6-create`](../../.agents/skills/k6-create/SKILL.md) · [`k6-testing-verify`](../../.agents/skills/k6-testing-verify/SKILL.md) · [`tn4-gatekeeper-parity-spec.md`](../ThiNghiem/tn4-gatekeeper-parity-spec.md) | `W4.6` → `W4.7` → `V4` |
| **All (`main`)** | `"Chốt Phase 2 & chạy Consolidation V5 theo workload-checklist.md"` | [`AGENTS.md`](../../AGENTS.md) (Mục `2.1`) · [`phase2-benchmark-metrics-report.md`](../ThiNghiem/phase2-benchmark-metrics-report.md) | `V5` |

### Bước 4A — Track TV1: Thực thi & Phân tích TN1 (`base → v1_lock → v2_order → v3_retry`)
- [x] **`W4.1`** *(Owner: TV1 | Depends on: `T1.5`, `T1.7` | Status: `DONE` | LOG: `LOG-TV1-026, LOG-TV1-031` | Updated: `2026-12-16`)*: Đẩy Dataset lên Kaggle và chạy đủ **4 vòng `full` TN1** (`base`, `v1_lock`, `v2_order`, `v3_retry` theo [tn1-concurrency-retry-spec.md](../ThiNghiem/tn1-concurrency-retry-spec.md)), export `4 × 6 = 24` JSON về `phase2-benchmark/results/tn1/<round>/` và lập bảng phân tích đối chiếu `Base → +2.1 → +2.2 → +2.3`.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 5–6`) · [`tn1-concurrency-retry-spec.md`](../ThiNghiem/tn1-concurrency-retry-spec.md) · [`run-tn1-round.ps1`](../../phase2-benchmark/scripts/run-tn1-round.ps1)
  - **Evidence:** Đã chạy đủ 4 vòng `full` (`1 vòng = 1 JAR`) trên Kaggle (`k6_returncode = 0`, `dropped_iterations = 0`), export `24/24` JSON về `phase2-benchmark/results/tn1/{base,v1_lock,v2_order,v3_retry}/` và lập bảng đối chiếu tại [`nghiemthu.md`](../../phase2-benchmark/results/tn1/nghiemthu.md).

### Bước 4B — Track TV2: Xây dựng, Chạy & Phân tích TN2 (`base → v1_cache → v2_cqrs`)
- [ ] **`W4.2`** *(Owner: TV2 | Depends on: `T2.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chuẩn bị bộ thu thập **TN2** tái sử dụng `scripts/common/`: đồng bộ [tn2-cache-cqrs-spec.md](../ThiNghiem/tn2-cache-cqrs-spec.md) theo [exception.md](../ThiNghiem/exception.md) (RFC 9110), tạo `phase2-benchmark/seeds/tn2-seed.sql`, `dataset/scripts/tn2/{k6_tn2.js, runner_tn2.py}` (phủ `10/10` endpoint, đo `meta`/`stock` cache hit, MySQL `Com_select`/`Com_begin`, pha tắt/bật Redis) và verify `smoke`.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 1–3`) · [`k6-create`](../../.agents/skills/k6-create/SKILL.md) · [`tn2-cache-cqrs-spec.md`](../ThiNghiem/tn2-cache-cqrs-spec.md) · [`exception.md`](../ThiNghiem/exception.md)
  - **Evidence:** —
- [ ] **`W4.3`** *(Owner: TV2 | Depends on: `W4.2` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Dựng **3 nhánh** lũy tiến (`tn2/v0-base`, `tn2/v1-cache`, `tn2/v2-cqrs`) qua `git worktree` từ `phase1-baseline`, build 3 JAR vào `dataset/jars/tn2/`, chạy **3 vòng `full`** trên Kaggle (`1 vòng = 1 JAR`), export `3 × 6 = 18` JSON về `phase2-benchmark/results/tn2/<round>/` và phân tích `Base → +3.1 → +3.2`.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 4–6`) · [`benchmark_runner.ipynb`](../../phase2-benchmark/kernel/benchmark_runner.ipynb)
  - **Evidence:** —

### Bước 4C — Track TV3: Xây dựng, Chạy & Phân tích TN3 (`base → v1_bulkhead → v2_ratelimit → v3_shedding`)
- [x] **`W4.4`** *(Owner: TV3 | Depends on: `T3.6` | Status: `DONE` | LOG: `LOG-TV3-001` | Updated: `2026-12-16`)*: Chuẩn bị bộ thu thập **TN3** tái sử dụng `scripts/common/`: đồng bộ [tn3-auth-resilience-spec.md](../ThiNghiem/tn3-auth-resilience-spec.md) theo [exception.md](../ThiNghiem/exception.md) (RFC 9110), tạo `phase2-benchmark/seeds/tn3-seed.sql`, `dataset/scripts/tn3/{k6_tn3.js, runner_tn3.py}` (phủ `6/6` endpoint, tách `2xx`/`429`/`503 AUTH_BUSY`, `dummyHash`, giả `X-Forwarded-For`, Micrometer `auth.*`, `0` permit leak) và verify `smoke`.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 1–3`) · [`k6-create`](../../.agents/skills/k6-create/SKILL.md) · [`tn3-auth-resilience-spec.md`](../ThiNghiem/tn3-auth-resilience-spec.md) · [`exception.md`](../ThiNghiem/exception.md)
  - **Evidence:** Đã đồng bộ `tn3-auth-resilience-spec.md` theo RFC 9110, mở rộng tương thích ngược `common/{k6_common.js,telemetry.py}`, tạo `seeds/tn3-seed.sql` và `scripts/tn3/{k6_tn3.js,runner_tn3.py}`. Kiểm chứng pass: `py_compile` & `node --input-type=module --check` exit `0` (cả TN3 & TN1); nạp lặp `tn3-seed.sql` 2 lần liên tiếp trên `mysql:8.4` (`38` users, `6` foods tồn kho `50,000`, `0` lỗi); `grafana/k6:0.54.0 inspect` exit `0` (`smoke` & `full`, `thresholds=null`); chạy thực tế `runner_tn3.py --profile smoke --skip-db-reset --skip-db-verify` + `grafana/k6:0.54.0` qua HTTP stub đạt exit `0`, `dropped_iterations=0`, `7/7` endpoint `count > 0` & `check_pass_rate=1.0` (`408/408` reqs khớp kế toán `diff=0`, `foods_503_leak=0`, `orders_503_leak=0`, `auth_delta` khớp `post - pre`, `post_active_permits=0`, `.tokens.tmp.json` tự xóa sạch).
- [x] **`W4.5`** *(Owner: TV3 | Depends on: `W4.4` | Status: `DONE` | LOG: `LOG-TV3-002, LOG-TV3-003` | Updated: `2026-12-16`)*: Dựng **4 nhánh** lũy tiến (`tn3/v0-base`, `tn3/v1-bulkhead`, `tn3/v2-ratelimit`, `tn3/v3-shedding`) qua `git worktree` từ `phase1-baseline`, build 4 JAR vào `dataset/jars/tn3/`, chạy **4 vòng `full`** trên Kaggle (`1 vòng = 1 JAR`), export `4 × 6 = 24` JSON về `phase2-benchmark/results/tn3/<round>/` và phân tích `Base → +4.1 → +4.2 → +4.3`.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 4–6`) · [`benchmark_runner.ipynb`](../../phase2-benchmark/kernel/benchmark_runner.ipynb)
  - **Evidence:** Đã dựng 4 nhánh local (`tn3/v0-base` `65/65`, `tn3/v1-bulkhead` `68/68`, `tn3/v2-ratelimit` `74/74`, `tn3/v3-shedding` `115/115` tests pass; đã gỡ sạch 4 worktree), build 4 JAR vào `dataset/jars/tn3/`, chạy đủ 4 vòng `full` trên Kaggle (`k6_returncode=0`, `dropped_iterations=0` cả 4/4 vòng), export `24/24` JSON về `phase2-benchmark/results/tn3/{base,v1_bulkhead,v2_ratelimit,v3_shedding}/` và lập bảng đối chiếu tại [`nghiemthu.md`](../../phase2-benchmark/results/tn3/nghiemthu.md).

### Bước 4D — Track TV4: Xây dựng, Chạy TN4 (`base → v1_gateway → v2_filters → v3_parity`) & Kiểm tra ZAP / BOLA
- [ ] **`W4.6`** *(Owner: TV4 | Depends on: `T4.4` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chuẩn bị bộ thu thập **TN4** chế độ `ENTRY_MODE="gatekeeper"` (`gatekeeper.jar :8080` → `application.jar :8081` bật `enforce-internal-auth`): đồng bộ [tn4-gatekeeper-parity-spec.md](../ThiNghiem/tn4-gatekeeper-parity-spec.md) theo [exception.md](../ThiNghiem/exception.md), tạo `phase2-benchmark/seeds/tn4-seed.sql`, `dataset/scripts/tn4/{k6_tn4.js, runner_tn4.py}` (phủ `6/6` nhóm route + mũi dò bypass `:8081` → `403`, `413`/`429`/`401`, `0` edge retry) và verify `smoke`.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 1–3`) · [`k6-create`](../../.agents/skills/k6-create/SKILL.md) · [`tn4-gatekeeper-parity-spec.md`](../ThiNghiem/tn4-gatekeeper-parity-spec.md) · [`exception.md`](../ThiNghiem/exception.md)
  - **Evidence:** —
- [ ] **`W4.7`** *(Owner: TV4 | Depends on: `W4.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Dựng **4 nhánh** lũy tiến (`tn4/v0-base`, `tn4/v1-gateway`, `tn4/v2-filters`, `tn4/v3-parity`) qua `git worktree`, build JAR vào `dataset/jars/tn4/`, chạy **4 vòng `full`** trên Kaggle 4 vCPU, export `4 × 6 = 24` JSON về `phase2-benchmark/results/tn4/<round>/`; đồng thời chạy lại **OWASP ZAP / BOLA** trên stack 4 container và cập nhật `docs/security-report.md`.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 4–6`) · [`benchmark_runner.ipynb`](../../phase2-benchmark/kernel/benchmark_runner.ipynb)
  - **Evidence:** —

### Nghiệm thu & KPI Phase 2 (`V1`–`V5`)
- [x] **`V1`** *(Owner: TV1 | Depends on: `W4.1` | Status: `DONE` | LOG: `LOG-TV1-031` | Updated: `2026-12-16`)*: Nghiệm thu **TN1**: đủ `24` JSON (`dropped_iterations == 0`), vòng `v3_retry` đạt `5/5` bất biến SQL sống (`0` âm kho, `0` lệch tồn kho, `orders_match_k6_201` khớp `100%`, `0` lỗi `500`), `retry_delta` phục hồi deadlock tại Backend DB (`0` HTTP retry).
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 6`) · [`k6-testing-verify`](../../.agents/skills/k6-testing-verify/SKILL.md) · [`phase2-benchmark-metrics-report.md`](../ThiNghiem/phase2-benchmark-metrics-report.md)
  - **Evidence:** Nghiệm thu `PASS` tại [`nghiemthu.md`](../../phase2-benchmark/results/tn1/nghiemthu.md): đủ `24/24` JSON, `dropped_iterations == 0` (`4/4` vòng), `backend_biz / k6 == 1.0000` (`0` HTTP retry trên `157,021` reqs), `v3_retry` đạt `5/5` bất biến SQL (`negative_stock=0`, `stock_conservation=0` so với `1,504` ở `base`, `orders_match_k6_201=1,191/1,191`, `duplicate_cart_users=0`, `order_lifecycle_integrity=0/0/0`), `500 INTERNAL_ERROR` (`13 → 0`), `409 CONFLICT` (`29 → 0`), `409 DB_DEADLOCK` (`1,219 → 296 → 10 → 0`), `retry_delta` phục hồi `13/13` (`exhausted=0`, `budget_rejected=0`, `0` retry trên `6,998` lỗi nghiệp vụ `4xx`).
- [ ] **`V2`** *(Owner: TV2 | Depends on: `W4.3` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Nghiệm thu **TN2**: đủ `18` JSON (`dropped_iterations == 0`), vòng `v2_cqrs` đạt `menu_read p95 < 500 ms` / `p99 < 1.200 ms`, `meta` hit ratio `>= 95%`, warm hit không mượn pool DB, rollback không bẩn cache, tắt Redis fallback trả `200`.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 6`) · [`k6-testing-verify`](../../.agents/skills/k6-testing-verify/SKILL.md) · [`phase2-benchmark-metrics-report.md`](../ThiNghiem/phase2-benchmark-metrics-report.md)
  - **Evidence:** —
- [x] **`V3`** *(Owner: TV3 | Depends on: `W4.5` | Status: `DONE` | LOG: `LOG-TV3-003` | Updated: `2026-12-16`)*: Nghiệm thu **TN3**: đủ `24` JSON (`dropped_iterations == 0`), vòng `v3_shedding` tách bạch `2xx` / `429` / `503 AUTH_BUSY`, `0` permit leak, `GET /api/foods` giữ `p95 < 500 ms` / `p99 < 1.200 ms` (`0` lần `503`) trong bão auth.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 6`) · [`k6-testing-verify`](../../.agents/skills/k6-testing-verify/SKILL.md) · [`phase2-benchmark-metrics-report.md`](../ThiNghiem/phase2-benchmark-metrics-report.md)
  - **Evidence:** Nghiệm thu `PASS` tại [`nghiemthu.md`](../../phase2-benchmark/results/tn3/nghiemthu.md): đủ `24/24` JSON, `dropped_iterations == 0` (`4/4` vòng), `backend_biz / k6 == 1.0000` (`0` HTTP retry trên `311,722` reqs), `v3_shedding` đạt `95,945` reqs (`+60.6%` vs `base`), `500 INTERNAL_ERROR = 0`, `check_pass_rate = 100%` trên `7/7` endpoint, tách bạch `2xx=65,806` / `429=23,331` (`15,543` login + `7,788` register) / `503 AUTH_BUSY=17`, `0` permit leak (`post auth.bcrypt.active=0.0`, `auth.load_shedding.active=0.0`), `GET /api/foods` đạt `p95=170.1 ms` / `p99=288.3 ms` (`foods_503_leak=0`, `orders_503_leak=0`), chặn spam `/register` (`2,514 → 17` user mới bất chấp `8,014` XFF giả, `keys_without_ttl=0`).
- [ ] **`V4`** *(Owner: TV4 | Depends on: `W4.7` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Nghiệm thu **TN4 & Bảo mật biên**: đủ `24` JSON (`dropped_iterations == 0`), `100%` tải rác (`413`/`429`/`401`) cắt tại biên (`0` chạm Backend), bypass `:8081` trả `403`, `0` edge retry (`backend_reqs / k6_reqs <= 1.0`), toàn hệ vượt Baseline Phase 1 (`P95 = 8,56 s`, `P99 = 10,02 s`), ZAP/BOLA không phát sinh lỗ hổng mới.
  - **Skill & Đầu vào:** [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (`Bước 6`) · [`k6-testing-verify`](../../.agents/skills/k6-testing-verify/SKILL.md) · [`phase2-benchmark-metrics-report.md`](../ThiNghiem/phase2-benchmark-metrics-report.md)
  - **Evidence:** —
- [ ] **`V5`** *(Owner: All | Depends on: `V1`, `V2`, `V3`, `V4` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cổng tổng hợp cuối Phase 2: báo cáo đối chiếu `TN1`–`TN4` vs Baseline Phase 1, full `./mvnw test` + `./mvnw -f gatekeeper/pom.xml test` pass `100%`, `docker compose up` chạy đủ 4 container cô lập `internal-net`, và chạy **Consolidation** `docs/logs/tv1..4/` trên `main`.
  - **Skill & Đầu vào:** [`AGENTS.md`](../../AGENTS.md) (`Mục 2.1 Consolidation trên main`) · [`phase2-benchmark-metrics-report.md`](../ThiNghiem/phase2-benchmark-metrics-report.md)
  - **Evidence:** —

