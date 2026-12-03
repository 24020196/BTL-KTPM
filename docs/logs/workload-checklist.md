# Workload Checklist — Dự án ByteMe Phase 2 (`org.example`)

> [← Quay lại README chính](../../README.md) | [Xem Bản đồ Mã nguồn (`codebase-log.md`)](./codebase-log.md) | [Xem Nhật ký Thay đổi (`changelog.md`)](./changelog.md) | [Kế hoạch Phase 2 (`phase2-improvements.md`)](../phase2-improvements.md)

Tài liệu này theo dõi tiến độ triển khai và nghiệm thu toàn bộ **36 hạng mục Phase 2** của dự án **ByteMe (`org.example`)**, được đồng bộ từ [docs/phase2-improvements.md](../phase2-improvements.md).

---

## Quy ước Cập nhật Bắt buộc cho AI Agent

Mọi AI Agent làm việc trên dự án **phải** tuân thủ quy trình cập nhật checklist gắn với quy trình 5 bước trong [`AGENTS.md`](../../AGENTS.md):

1. **Bước 1 (`Read Log`):** Đọc file này cùng `codebase-log.md` và `changelog.md` trước khi lập kế hoạch để nắm trạng thái hiện tại, tránh xung đột hoặc làm trùng đầu việc.
2. **Bước 4 (`Pre-Execution Log`):** Nếu tác vụ gắn với một hoặc nhiều mã việc trong checklist (`C1`–`C5`, `T1.1`–`T4.6`, `V1`–`V6`), cập nhật trạng thái các mục đó sang `IN_PROGRESS`, điền `LOG-xxx` và ngày `YYYY-MM-DD` trước khi sửa code/chạy lệnh.
3. **Bước 5 (`Execute, Verify & Post-Execution Log`):** **Chỉ tick `- [x]` và đổi `Status` sang `DONE` sau khi đã chạy kiểm chứng thực tế thành công**, đồng thời:
   - Điền mã `LOG-xxx` và ngày hoàn thành (`YYYY-MM-DD`).
   - Ghi rõ bằng chứng kiểm chứng ở dòng con `- **Evidence:**` (ví dụ: tên test class pass, kết quả `./mvnw test`, output `EXPLAIN ANALYZE`, số liệu k6/metric).
   - Cập nhật lại số đếm hoàn thành trong bảng **Tổng quan Tiến độ (`Progress Summary`)**.
   - Nếu tác vụ bị chặn, đặt `Status: BLOCKED` và nêu rõ nguyên nhân ở `Evidence`; nếu phải hoàn tác (`ROLLED_BACK`), trả về `- [ ]` và `Status: TODO`.

**Cấu trúc chuẩn mỗi mục:**
```markdown
- [ ] **`T1.1`** *(Owner: TV1 | Status: `TODO` | LOG: `—` | Updated: `—`)*: <Mô tả đầu việc>
  - **Evidence:** —
```

**4 trạng thái chuẩn:** `TODO` | `IN_PROGRESS` | `DONE` | `BLOCKED`

---

## Tổng quan Tiến độ (Progress Summary)

| Nhóm hạng mục | Phạm vi | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Shared Contracts Tuần 1** | `C1` – `C5` | `0 / 5` | `0%` |
| **Track TV1 — Mục 2 & Azure Retry Pattern** | `T1.1` – `T1.7` | `0 / 7` | `0%` |
| **Track TV2 — Mục 3 & Đối chiếu Tuần 4** | `T2.1` – `T2.6` | `0 / 6` | `0%` |
| **Track TV3 — Mục 4 & k6 Mixed-Load** | `T3.1` – `T3.6` | `0 / 6` | `0%` |
| **Track TV4 — Mục 5, Kaggle & ZAP** | `T4.1` – `T4.6` | `0 / 6` | `0%` |
| **Nghiệm thu & KPI Phase 2** | `V1` – `V6` | `0 / 6` | `0%` |
| **Tổng cộng toàn Phase 2** | **36 hạng mục** | **`0 / 36`** | **`0%`** |

---

## 1. Hợp đồng Dùng chung Tuần 1 (`C1`–`C5`)

- [ ] **`C1`** *(Owner: TV1 & TV2 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chốt Hợp đồng Schema không thêm Flyway — giữ `ddl-auto: none`, cập nhật đồng bộ `src/main/resources/db/schema.sql` cùng 2 script `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` & `02_p2_menu_query_indexes.sql`, bảo đảm `DatabaseDesignTests` & `seed.sql` pass.
  - **Evidence:** —
- [ ] **`C2`** *(Owner: TV2, TV3 & TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chốt Hợp đồng Redis Keys (`byteme:menu:meta:version`, `byteme:menu:meta:v{ver}:all`, `byteme:menu:meta:v{ver}:cat:{id}`, `byteme:menu:meta:detail:{foodId}`, `byteme:menu:stock:all`, `byteme:menu:stock:{foodId}`, `byteme:rl:ip:{route}:{ip}`, `byteme:rl:email:{hash}`).
  - **Evidence:** —
- [ ] **`C3`** *(Owner: TV1, TV2 & TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chốt Hợp đồng Domain Events thuần Java (`MenuChangedEvent`, `StockChangedEvent`, listener `AFTER_COMMIT`) & Extended HTTP Errors (`409` `INSUFFICIENT_STOCK`/`FOOD_UNAVAILABLE`/`CONCURRENT_UPDATE`/`IDEMPOTENCY_CONFLICT`; `429` `LOGIN_RATE_LIMITED`/`REGISTER_RATE_LIMITED`/`EDGE_RATE_LIMITED`; `503` `AUTH_BUSY`/`SERVICE_OVERLOADED`).
  - **Evidence:** —
- [ ] **`C4`** *(Owner: All | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tuân thủ 5 luật `ArchitectureTest.java` (`org.example.service` không import Web/JPA/Hibernate/JDBC/Redis; không gọi `JpaRepository.flush`/`saveAndFlush`; `controller` không phụ thuộc `repository`; các adapter Redis, Bulkhead, Retry đặt ở `org.example.platform.*`).
  - **Evidence:** —
- [ ] **`C5`** *(Owner: TV1, TV2 & TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chốt Hợp đồng Retry Policy & Chống Nested Retries chuẩn Azure (Mục `6.5`): `Cancel` ngay `4xx` nghiệp vụ; Backend retry DB transient ngoài `@Transactional` (`maxAttempts = 3`, `50ms..500ms`, `Exponential Backoff + Full Jitter`, `Retry Budget`); Redis Cache fail-fast fallback về MySQL; Gatekeeper chỉ retry `502`/`504` tối đa `1–2` lần cho `GET` và `POST /api/orders` có `Idempotency-Key`; Client/k6 tôn trọng `Retry-After` với `Retry Budget <= 20%`.
  - **Evidence:** —

---

## 2. Track TV1 — Mục 2 (Lõi) + Azure Retry Pattern & k6 Retry Workload (`T1.1`–`T1.7`)

> **Nhánh Git:** `feat/tv1-order-concurrency` | **DoD TV1:** 10/10 kịch bản concurrency pass với 0 lost update, 0 overselling, 0 double-restock; Retry tuân thủ hợp đồng `6.5` (không Nested Retries, 0 Retry Storm khi test Retry Workload); `DatabaseDesignTests` & `ArchitectureTest` pass.

- [ ] **`T1.1`** *(Owner: TV1 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Bổ sung khóa `PESSIMISTIC_WRITE` (`@Lock` / `SELECT ... FOR UPDATE`) trong repository cho `Food`, `Cart`, `Order` (bao gồm cả `updateFood`, `deleteFood`, thao tác giỏ hàng, `cancel`, `confirm`, `updateStatus`).
  - **Evidence:** —
- [ ] **`T1.2`** *(Owner: TV1 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chuẩn hóa **Lock Ordering** (`Idempotency → User → Cart → Order → Food` theo `id` tăng dần) và lấy X-lock `Food` trước khi insert `order_items` để chống deadlock InnoDB FK.
  - **Evidence:** —
- [ ] **`T1.3`** *(Owner: TV1 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Triển khai `Idempotency-Key` (`idempotency_keys` với `UNIQUE(user_id, operation, idempotency_key)` + `request_hash` gồm payload & `cart_revision`, replay response khi trùng hợp lệ, trả `409 IDEMPOTENCY_CONFLICT` khi sai payload).
  - **Evidence:** —
- [ ] **`T1.4`** *(Owner: TV1 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Phát Domain Events `MenuChangedEvent` & `StockChangedEvent` tại điểm kết thúc nghiệp vụ ghi trong `FoodService` / `OrderService` (phối hợp TV2).
  - **Evidence:** —
- [ ] **`T1.5`** *(Owner: TV1 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Viết trọn bộ **10 kịch bản kiểm thử đồng thời** (`OrderConcurrencyTest.java`) dùng `CountDownLatch` / `CyclicBarrier` trên Testcontainers MySQL 8.4.
  - **Evidence:** —
- [ ] **`T1.6`** *(Owner: TV1 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Ở Tuần 4, phối hợp TV2 chạy nhánh thí nghiệm đối chiếu **Optimistic Locking (`@Version`) & Atomic Conditional Update** trên cùng bộ test tranh chấp.
  - **Evidence:** —
- [ ] **`T1.7`** *(Owner: TV1 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cài đặt **`TransientRetryExecutor`** chuẩn Azure ngoài `@Transactional` (`maxAttempts = 3`, `Exponential Backoff + Full Jitter`, `Retry Budget`, `Cancel` lỗi `4xx`, log `WARN`/`ERROR`, Micrometer metrics `byteme.retry.*`), viết `RetryPolicyTest.java` chứng minh không Nested Retries và viết **kịch bản k6 Retry Workload** (`kaggle/script/`, tôn trọng `Retry-After` với `429`/`503`, `Retry Budget <= 20%`, kiểm chứng chống Retry Storm & `0` đơn trùng).
  - **Evidence:** —

---

## 3. Track TV2 — Mục 3 (Cache-Aside & Logical CQRS) + Hỗ trợ Đối chiếu Tuần 4 (`T2.1`–`T2.6`)

> **Nhánh Git:** `feat/tv2-menu-cache-cqrs` | **DoD TV2:** Hit ratio >= 80% trên workload đọc thực đơn; rollback transaction ghi không lộ dữ liệu bẩn ra cache; `EXPLAIN ANALYZE` chứng minh sử dụng index đúng thiết kế; không phá test Phase 1.

- [ ] **`T2.1`** *(Owner: TV2 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cấu hình Redis starter & serializer ở `platform/cache` / `platform/config`, kèm interface cache port thuần Java trong `org.example.service`.
  - **Evidence:** —
- [ ] **`T2.2`** *(Owner: TV2 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tách Query Side **`MenuQueryService`** (Logical CQRS) khỏi Command Side `FoodService`; thiết kế **`MenuItemView`** (metadata) + lớp **`stock`** nội bộ ghép trả `FoodDto` giữ nguyên hợp đồng `openapi.yaml`.
  - **Evidence:** —
- [ ] **`T2.3`** *(Owner: TV2 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Triển khai **Cache-Aside** (`getActiveFoods`, `getFoodById`) với TTL `60s` + jitter cho `MenuItemView`, TTL `2–5s` cho `stock`, fallback fail-fast có giới hạn về MySQL khi Redis mất kết nối (không chạy retry loop).
  - **Evidence:** —
- [ ] **`T2.4`** *(Owner: TV2 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Triển khai listener `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` xử lý `MenuChangedEvent` (`DEL meta detail` + `INCR meta version`) và `StockChangedEvent` (`DEL stock`).
  - **Evidence:** —
- [ ] **`T2.5`** *(Owner: TV2 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tách query `FoodRepository` có/không `categoryId`, thêm composite indexes `idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_status_type_created_id`, `idx_orders_user_created_id` (`02_p2_menu_query_indexes.sql` + `schema.sql`) và đo `EXPLAIN ANALYZE`.
  - **Evidence:** —
- [ ] **`T2.6`** *(Owner: TV2 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Viết `MenuCacheAndQueryTest.java` chứng minh warm hit (`0` SQL query), rollback transaction không làm bẩn cache, `ArchitectureTest` pass; và **hỗ trợ TV1 ở Tuần 4** dựng cấu hình/benchmark đối chiếu Optimistic Locking (`@Version`) & Atomic Conditional Update.
  - **Evidence:** —

---

## 4. Track TV3 — Mục 4 (Auth Bulkhead, Rate Limiting & Load Shedding) + k6 Mixed-Load (`T3.1`–`T3.6`)

> **Nhánh Git:** `feat/tv3-auth-bulkhead-k6` | **DoD TV3:** Khi flood auth, permit BCrypt không vượt `b`, không rò rỉ permit khi lỗi, `GET /api/foods` giữ latency ổn định, kịch bản k6 phân tách rõ tỷ lệ `2xx` / `429` / `503` / retry amplification, và `ArchitectureTest` pass.

- [ ] **`T3.1`** *(Owner: TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cài đặt GoF Decorator **`BulkheadPasswordHasher`** dùng `Semaphore` (`tryAcquire()` non-blocking, `finally release()`), nối vào `AdapterConfiguration.passwordHasher(...)` với `${AUTH_BCRYPT_MAX_CONCURRENT:8}`.
  - **Evidence:** —
- [ ] **`T3.2`** *(Owner: TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Ánh xạ `AuthenticationCapacityExceeded` sang **`503 Service Unavailable`** (`AUTH_BUSY`, `Cache-Control: no-store`, `Retry-After`) trong `AuthErrors` và tầng filter.
  - **Evidence:** —
- [ ] **`T3.3`** *(Owner: TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Mở rộng `LoginIpFilter` + `LoginRateLimiter` bao phủ thêm `POST /api/auth/register` (`REGISTER_RATE_LIMITED`); hỗ trợ Redis shared quota; xử lý trusted `X-Forwarded-For` từ Gatekeeper.
  - **Evidence:** —
- [ ] **`T3.4`** *(Owner: TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Thêm Micrometer metrics theo dõi `auth.bcrypt.active`, `auth.bcrypt.rejected.503`, `auth.rate_limit.429` qua `/actuator/metrics`.
  - **Evidence:** —
- [ ] **`T3.5`** *(Owner: TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Bổ sung `LoadSheddingFilter` bảo vệ nhóm đọc thực đơn / đặt hàng khỏi bão auth.
  - **Evidence:** —
- [ ] **`T3.6`** *(Owner: TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Viết `AuthResilienceTest.java` mô phỏng flood login/register song song với `GET /api/foods`; viết **kịch bản k6 mixed-load** (tích hợp **k6 Retry Workload** của TV1 + đọc thực đơn + tìm kiếm + checkout tranh chấp + duplicate idempotency + auth flood) và **khung báo cáo phân tách `2xx` / `429` / `503` / tỷ lệ retry**.
  - **Evidence:** —

---

## 5. Track TV4 — Mục 5 (Gatekeeper) + Hạ tầng Kaggle & Kiểm chứng Tổng hợp (`T4.1`–`T4.6`)

> **Nhánh Git:** `feat/tv4-gatekeeper-infra` | **DoD TV4:** `docker compose up` chạy đủ 4 container; `byteme-gatekeeper` không truy cập được MySQL; k6 Phase 2 trên Kaggle chạy qua `gatekeeper.jar` + `redis-server` đạt `P95 < 500 ms`, `P99 < 1.200 ms` (trên tập request hợp lệ) và 0% sai lệch tồn kho.

- [ ] **`T4.1`** *(Owner: TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Khởi tạo module `gatekeeper/` (Spring Cloud Gateway, `pom.xml`, `Dockerfile`, đóng gói `gatekeeper.jar`) **chỉ mount `public.pem` (read-only)**, không có `private.pem` hay `DB_*`.
  - **Evidence:** —
- [ ] **`T4.2`** *(Owner: TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cài đặt chuỗi filter biên trên Gatekeeper: body size limit, strip header giả mạo, edge IP rate limit (Redis), verify JWT RS256, gắn `X-Correlation-Id` + `X-Gateway-Signature` + trusted `X-Forwarded-For`, và cấu hình **`Retry` GatewayFilter non-nested theo hợp đồng `6.5` của TV1** (`502`/`504` chỉ cho `GET` và `POST /api/orders` có `Idempotency-Key`, không retry `4xx`/`429`/`503`).
  - **Evidence:** —
- [ ] **`T4.3`** *(Owner: TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cập nhật `compose.yaml` chạy 4 container (`byteme-gatekeeper`, `byteme-backend`, `mysql`, `redis`) cô lập `internal-net`; gắn `InternalGatewayFilter` tại backend chống truy cập trực tiếp (tắt ở test MockMvc qua cờ `gateway.trust.enabled=false`).
  - **Evidence:** —
- [ ] **`T4.4`** *(Owner: TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Viết E2E test kiểm tra chặn bypass gateway, từ chối token rác tại biên (`401`), giới hạn body quá lớn (`413`), và chặn giả mạo `X-Forwarded-For`.
  - **Evidence:** —
- [ ] **`T4.5`** *(Owner: TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cập nhật `kaggle/script/byteme_kaggle_benchmark.ipynb` để cài `redis-server`, đóng gói `kaggle/dataset/` gồm 4 file (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`) và khởi chạy song song `gatekeeper.jar` (`:8080`) + `application.jar` (`:8081`).
  - **Evidence:** —
- [ ] **`T4.6`** *(Owner: TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thực thi bộ kịch bản k6 (gồm **Retry Workload**) trên Kaggle CPU (4 vCPU / 30 GB RAM), xuất biểu đồ/kết quả `kaggle/results/phase2/` đối chiếu baseline Phase 1 (`P95 8,56 s`, `P99 10,02 s`), và chạy lại kiểm tra OWASP ZAP / BOLA cập nhật `docs/security-report.md`.
  - **Evidence:** —

---

## 6. Nghiệm thu Tổng thể & KPI Phase 2 (`V1`–`V6`)

- [ ] **`V1`** *(Owner: TV4 & TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Độ trễ k6 trên Kaggle CPU (4 vCPU, 30 GB RAM, 50→200→500 VUs) đạt **`P95 < 500 ms`** và **`P99 < 1.200 ms`** trên tập request hợp lệ (so với baseline Phase 1: `P95 = 8,56 s`, `P99 = 10,02 s`).
  - **Evidence:** —
- [ ] **`V2`** *(Owner: TV2 & TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Throughput trung bình tăng rõ rệt trên luồng đọc thực đơn (so với baseline `~99 RPS`), Cache-Aside hit ratio `>= 80%`, `EXPLAIN ANALYZE` chứng minh sử dụng đúng composite index.
  - **Evidence:** —
- [ ] **`V3`** *(Owner: TV1 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tính đúng đắn đặt hàng đồng thời — pass **`10 / 10` kịch bản** trên Testcontainers MySQL 8.4 với **`0` overselling, `0` lost update, `0` double-restock, `0` duplicate checkout**.
  - **Evidence:** —
- [ ] **`V4`** *(Owner: TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tách biệt quá tải xác thực — báo cáo tách rõ `2xx` / `429` (quota) / `503 AUTH_BUSY` (overload), `0` rò rỉ permit `Semaphore`, luồng đọc thực đơn `GET /api/foods` giữ latency ổn định khi flood auth.
  - **Evidence:** —
- [ ] **`V5`** *(Owner: TV1 & TV3 | Status: `TODO` | LOG: `—` | Updated: `—`)*: k6 Retry Workload chuẩn Azure — **`Retry amplification <= 20%`**, `0` đơn trùng sau timeout, không xảy ra Nested Retries hay Retry Storm.
  - **Evidence:** —
- [ ] **`V6`** *(Owner: All / TV4 | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cổng kiểm chứng cuối trước merge/nộp — full `./mvnw test` (`ArchitectureTest` + `DatabaseDesignTests` + toàn bộ integration tests) pass, `docker compose up` chạy đủ 4 container cô lập `internal-net`, và chạy lại OWASP ZAP / BOLA không phát sinh lỗ hổng mới.
  - **Evidence:** —
