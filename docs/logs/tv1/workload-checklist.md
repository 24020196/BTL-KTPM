# Workload Checklist — TV1 (`feat/tv1-order-concurrency`)

> [← Xem Checklist Tổng (`../workload-checklist.md`)](../workload-checklist.md) | [Nhật ký TV1](./changelog.md) | [Codebase Delta TV1](./codebase-log.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** Chỉ **TV1** được phép cập nhật file này trên nhánh cá nhân / PR (`LOG-TV1-nnn`). Các mục `C1`–`C5` (Shared Contracts đã `DONE`) và phần việc của TV2–TV4 nằm ở checklist tổng hoặc thư mục riêng tương ứng.

## Tổng quan Tiến độ TV1 (Progress Summary)

| Giai đoạn | Mã việc của TV1 | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Giai đoạn 2 — Tuần 2 (`Bước 2A`)** | `T1.1`, `T1.2`, `T1.3`, `T1.4` | `4 / 4` | `100%` |
| **Giai đoạn 3 — Tuần 3 (`Bước 3A`)** | `T1.5`, `T1.7` | `2 / 2` | `100%` |
| **Giai đoạn 4 — Tuần 4 (`Bước 4A`)** | `T4.5`, `T4.6`, `T1.6`, `V1`, `V3`, `V5` | `1 / 6` | `17%` |
| **Giai đoạn 5 — Tuần 5 (`Bước 5B`)** | `E2` | `0 / 1` | `0%` |
| **Tổng cộng của TV1** | **13 hạng mục** | **`7 / 13`** | **`54%`** |

---

## Giai đoạn 2 — Tuần 2 (`Bước 2A` — 4 mục)

- [x] **`T1.1`** *(Owner: TV1 | Depends on: `C1`, `C4` | Status: `DONE` | LOG: `LOG-008` | Updated: `2026-12-03`)*: Bổ sung khóa `PESSIMISTIC_WRITE` (`@Lock` / `SELECT ... FOR UPDATE`) trong repository cho `Food`, `Cart`, `Order` (bao gồm cả `updateFood`, `deleteFood`, thao tác giỏ hàng, `cancel`, `confirm`, `updateStatus`).
  - **Evidence:** Thêm `findByIdForUpdate` & `findAllByIdInForUpdateOrderByIdAsc` (`FoodRepository`), `findByUserIdForUpdate` (`CartRepository`), `findByIdForUpdate` (`OrderRepository`, `UserRepository`); nối vào `FoodService`, `CartService`, `OrderService`. Full `.\mvnw.cmd test` pass `102/102` (gồm `ArchitectureTest` `5/5`, `FoodServiceTest` `11/11`, `OrderServiceTest` `10/10`, `OrderIntegrationTest` `17/17`).
- [x] **`T1.2`** *(Owner: TV1 | Depends on: `T1.1` | Status: `DONE` | LOG: `LOG-008` | Updated: `2026-12-03`)*: Chuẩn hóa **Lock Ordering** (`Idempotency → User → Cart → Order → Food` theo `id` tăng dần) và lấy X-lock `Food` trước khi insert `order_items` để chống deadlock InnoDB FK.
  - **Evidence:** `CartService` khóa `User → Cart` khi tạo giỏ; `OrderService` khóa `Idempotency → Cart → Food (id ASC)` trước `orders.save(order)` và hoàn kho theo `foodId` tăng dần khi hủy đơn; `OrderServiceTest` (`checkoutUsesServerPricesInAscendingFoodIdOrderAndClearsCartLast`, `customerCanOnlyCancelPendingAndStockIsRestoredOnceInAscendingFoodIdOrder`) & `OrderIntegrationTest` `17/17` pass.
- [x] **`T1.3`** *(Owner: TV1 | Depends on: `C1`, `T1.2` | Status: `DONE` | LOG: `LOG-008` | Updated: `2026-12-03`)*: Triển khai `Idempotency-Key` (`idempotency_keys` với `UNIQUE(user_id, operation, idempotency_key)` + `request_hash` gồm payload & `cart_revision`, replay response khi trùng hợp lệ, trả `409 IDEMPOTENCY_CONFLICT` khi sai payload).
  - **Evidence:** Tạo `IdempotencyKey`, `IdempotencyKeyRepository` (`insertIgnore` + `findForUpdate`), `OrderResponseCodec`/`JacksonOrderResponseCodec`, `IdempotencyService`, nhận `Idempotency-Key` ở `OrderController.create`; `OrderWebTest` `11/11`, `OrderIntegrationTest` (`idempotencyKeyReplaysCompletedCheckoutEvenAfterCartClearedAndRejectsConflicts`, `failedCheckoutRollsBackIdempotencyKeySoRetrySucceeds`) & `ArchitectureTest` `5/5` pass.
- [x] **`T1.4`** *(Owner: TV1 | Depends on: `C3`, `T1.1` | Status: `DONE` | LOG: `LOG-008` | Updated: `2026-12-03`)*: Phát Domain Events `MenuChangedEvent` & `StockChangedEvent` tại điểm kết thúc nghiệp vụ ghi trong `FoodService` / `OrderService` (phối hợp TV2).
  - **Evidence:** Phát `MenuChangedEvent` & `StockChangedEvent` trong `FoodService` và `OrderService`; `FoodServiceTest` `11/11`, `OrderServiceTest` `10/10`, và `OrderIntegrationTest.domainEventsArePublishedAfterCommitOnlyForFoodAndOrderWrites` (xác minh `@TransactionalEventListener(AFTER_COMMIT)` chỉ bắn sau commit, không bắn khi rollback) pass.

---

## Giai đoạn 3 — Tuần 3 (`Bước 3A` — 2 mục)

- [x] **`T1.5`** *(Owner: TV1 | Depends on: `T1.1`, `T1.2`, `T1.3` | Status: `DONE` | LOG: `LOG-020` | Updated: `2026-12-06`)*: Viết trọn bộ **10 kịch bản kiểm thử đồng thời** (`OrderConcurrencyTest.java`) dùng `CountDownLatch` / `CyclicBarrier` trên Testcontainers MySQL 8.4.
  - **Evidence:** Tạo `src/test/java/org/example/OrderConcurrencyTest.java` (10 kịch bản `CyclicBarrier` trên MySQL `8.4` Testcontainers: mua món cuối `10` khách, mua ngược thứ tự `1→2`/`2→1`, checkout đồng thời cùng & khác `Idempotency-Key`, hủy đơn đồng thời, race hủy vs confirm, admin sửa món/ngừng bán vs checkout, thêm giỏ vs checkout, lỗi món 2 rollback món 1, timeout replay sau commit, race tạo giỏ user mới + sửa `CartService.addToCart` khóa `User → Cart` tránh stale snapshot `REPEATABLE READ`); `OrderConcurrencyTest` pass `10/10` trong lượt full `.\mvnw.cmd test` `163/163` (`0` failures/errors/skipped).
- [x] **`T1.7`** *(Owner: TV1 | Depends on: `C5`, `T1.2`, `T1.3` | Status: `DONE` | LOG: `LOG-020` | Updated: `2026-12-06`)*: Cài đặt **`TransientRetryExecutor`** chuẩn Azure ngoài `@Transactional` (`maxAttempts = 3`, `Exponential Backoff + Full Jitter`, `Retry Budget`, `Cancel` lỗi `4xx`, log `WARN`/`ERROR`, Micrometer metrics `byteme.retry.*`), viết `RetryPolicyTest.java` chứng minh không Nested Retries và viết **kịch bản k6 Retry Workload** (`kaggle/script/`, tôn trọng `Retry-After` với `429`/`503`, `Retry Budget <= 20%`, kiểm chứng chống Retry Storm & `0` đơn trùng).
  - **Evidence:** Tạo `TransientRetryExecutor` + mở rộng `RetryPolicyProperties`/`application.yml` (`budget-window-ms: 10000`, `min-retries-per-window: 10`) + nối `ObjectProvider<TransientRetryExecutor>` ngoài `@Transactional` vào `OrderController`, `CartController`, `FoodController` + mở rộng `GlobalErrors` sang `ConcurrencyFailureException`; viết `RetryPolicyTest.java` (`8/8` pass) + `kaggle/script/k6-retry-workload.js` (validate ES module `node --check` exit `0`). Full `.\mvnw.cmd test` pass `163/163` (gồm `ArchitectureTest` `5/5`, `DatabaseDesignTests` `12/12`) và `.\mvnw.cmd -f gatekeeper/pom.xml test` pass `7/7`.

---

## Giai đoạn 4 — Tuần 4 (`Bước 4A` — 6 mục)

- [x] **`T4.5`** *(Owner: TV1 | Depends on: `T1.5`, `T2.6`, `T3.6`, `T4.4` | Status: `DONE` | LOG: `LOG-TV1-011` | Updated: `2026-12-10`)*: Cập nhật `kaggle/script/byteme_kaggle_benchmark.ipynb` để cài `redis-server`, đóng gói `kaggle/dataset/` gồm 4 file (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`) và khởi chạy song song `gatekeeper.jar` (`:8080`) + `application.jar` (`:8081`).
  - **Evidence:** Cập nhật `kaggle/script/byteme_kaggle_benchmark.ipynb` (7 cell thuần Python: OpenJDK 21, MySQL `8.0.46`, Redis `7.0.15`, `k6 v2.4.0`, khởi chạy song song `application.jar :8081` + `gatekeeper.jar :8080`, kiểm chứng bảo mật, `k6-mixed-load.js`, telemetry Actuator/Redis/MySQL, biểu đồ & shutdown sạch) + `kaggle/script/README.md` + `scripts/kaggle-deploy.ps1`; đóng gói 6 file (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`, `k6-mixed-load.js`, `k6-retry-workload.js`) vào `kaggle/dataset/`, đẩy lên dataset private `vnnon123/byteme-dataset` (`ready`), và chạy smoke test sống trên Kaggle CPU (`4 vCPU`, `32098 MB RAM`, `KernelWorkerStatus.COMPLETE`, startup `281.1s`): `redis_ping=PONG`, bypass `:8081/api/foods` & `:8081/actuator/health` đều trả `403`, token rác `:8080/api/cart` trả `401`, `edge_foods=200` (`17` món, có `X-Correlation-Id`), `k6` `PROFILE=smoke` exit `0` (`1983` reqs, `1693` `2xx`, `0` `unexpected_5xx`, `menu_read` P95 `224.2 ms`, `ops` P95 `446.6 ms`, `byteme.menu.cache` hit ratio `95.36%`, `negative_stock_count=0`, `0` permit leak trên `auth.bcrypt.active`/`auth.load_shedding.active`/`search`/`customer_write`).
- [ ] **`T4.6`** *(Owner: TV1 | Depends on: `T4.5`, `T3.6`, `T1.7` | Status: `IN_PROGRESS` | LOG: `LOG-TV1-012` | Updated: `2026-12-11`)*: Chạy thực thi bộ kịch bản k6 (gồm **Retry Workload**) trên Kaggle CPU (4 vCPU / 30 GB RAM), xuất biểu đồ/kết quả `kaggle/results/phase2/` đối chiếu baseline Phase 1 (`P95 8,56 s`, `P99 10,02 s`), và chạy lại kiểm tra OWASP ZAP / BOLA cập nhật `docs/security-report.md`.
  - **Evidence:** *(Tạm dừng — checkpoint tại `LOG-TV1-012`)* Đã vá Dual HikariCP & `p(99)`, viết `scripts/bola-phase2-check.py` (`72/72` + `6/6` + `8/8`) và cập nhật notebook chạy OWASP ZAP `-port 8090`; đang chờ chạy lại trọn bộ Kaggle CPU để thu `zap-phase2-report.{json,md}` rồi lưu `kaggle/results/phase2/`, `zap/phase2/` và `docs/security-report.md`.
- [ ] **`T1.6`** *(Owner: TV1 | Depends on: `T1.5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Ở Tuần 4, TV1 thực hiện xác minh tính đúng đắn & độ bền đặt hàng đồng thời cho cơ chế chính (**Pessimistic Locking + Lock Ordering + Idempotency + Azure Retry**) dưới tải tranh chấp cao lặp nhiều vòng (không đối chiếu Optimistic Locking hay Atomic Conditional Update), bảo đảm `0` overselling, `0` lost update, `0` double-restock, `0` duplicate checkout và `0` deadlock lọt qua retry.
  - **Evidence:** —
- [ ] **`V1`** *(Owner: TV1 | Depends on: `T4.6` | Status: `IN_PROGRESS` | LOG: `LOG-TV1-012` | Updated: `2026-12-11`)*: Độ trễ k6 trên Kaggle CPU (4 vCPU, 30 GB RAM, 50→200→500 VUs) đạt **`P95 < 500 ms`** và **`P99 < 1.200 ms`** trên tập request hợp lệ (so với baseline Phase 1: `P95 = 8,56 s`, `P99 = 10,02 s`).
  - **Evidence:** *(Tạm dừng — chờ chốt cùng `T4.6`)* Đã đo được ở lượt chạy trước trên Kaggle CPU `PROFILE=full`: `valid_requests` P95 `415.2 ms` / P99 `583.1 ms`, `menu_read` P95 `409.1 ms` / P99 `570.0 ms`, `674.17 RPS`, `0` `unexpected_5xx`; chờ xác nhận lại ở lượt chạy cuối cùng `T4.6`.
- [ ] **`V3`** *(Owner: TV1 | Depends on: `T1.5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tính đúng đắn đặt hàng đồng thời — pass **`10 / 10` kịch bản** trên Testcontainers MySQL 8.4 với **`0` overselling, `0` lost update, `0` double-restock, `0` duplicate checkout**.
  - **Evidence:** —
- [ ] **`V5`** *(Owner: TV1 | Depends on: `T1.7`, `T4.6` | Status: `IN_PROGRESS` | LOG: `LOG-TV1-012` | Updated: `2026-12-11`)*: k6 Retry Workload chuẩn Azure — **`Retry amplification <= 20%`**, `0` đơn trùng sau timeout, không xảy ra Nested Retries hay Retry Storm.
  - **Evidence:** *(Tạm dừng — chờ chốt cùng `T4.6`)* Đã đo được ở lượt chạy trước trên Kaggle CPU: `k6-retry-workload.js` độc lập `exit=0` (`RetryAmplificationRate=0.01%`, `DuplicateOrders=0`, `negative_stock=0`) và `k6-mixed-load.js` (`0.36%`, `Retry-After` `100%`, `0` duplicate); chờ xác nhận lại ở lượt chạy cuối cùng `T4.6`.

---

## Giai đoạn 5 — Tuần 5 (`Bước 5B` — 1 mục)

- [ ] **`E2`** *(Owner: TV1 | Depends on: `T1.6`, `V3`, `V5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thực nghiệm đối chứng **Before (Phase 1 no-lock / no-idempotency)** vs **After (Phase 2 Pessimistic Locking + Lock Ordering + Idempotency & Azure Retry)** trên cùng bộ kịch bản tranh chấp `CyclicBarrier` (2 mức tranh chấp cao/thấp) và kịch bản retry sau timeout; định lượng số lỗi toàn vẹn bản cũ (`overselling`, `double-restock`, `duplicate order` > 0) so với `0` lỗi ở Phase 2, kèm bảng so sánh latency, conflict rate và retry amplification.
  - **Evidence:** —
