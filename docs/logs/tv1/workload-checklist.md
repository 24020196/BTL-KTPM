# Workload Checklist — TV1 (`feat/tv1-order-concurrency`)

> [← Xem Checklist Tổng (`../workload-checklist.md`)](../workload-checklist.md) | [Nhật ký TV1](./changelog.md) | [Codebase Delta TV1](./codebase-log.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** Chỉ **TV1** được phép cập nhật file này trên nhánh cá nhân / PR (`LOG-TV1-nnn`). Các mục `C1`–`C5` (Shared Contracts đã `DONE`) và phần việc của TV2–TV4 nằm ở checklist tổng hoặc thư mục riêng tương ứng.

## Tổng quan Tiến độ TV1 (Progress Summary)

| Giai đoạn | Mã việc của TV1 | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Giai đoạn 2 — Tuần 2 (`Bước 2A`)** | `T1.1`, `T1.2`, `T1.3`, `T1.4` | `4 / 4` | `100%` |
| **Giai đoạn 3 — Tuần 3 (`Bước 3A`)** | `T1.5`, `T1.7` | `2 / 2` | `100%` |
| **Giai đoạn 4 — Tuần 4 (`Bước 4B`)** | `T1.6`, `V3`, `V5` | `0 / 3` | `0%` |
| **Giai đoạn 5 — Tuần 5 (`Bước 5B`, `5F`)** | `E2`, `E7` | `0 / 2` | `0%` |
| **Tổng cộng của TV1** | **11 hạng mục** | **`6 / 11`** | **`55%`** |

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

## Giai đoạn 4 — Tuần 4 (`Bước 4B` — 3 mục)

- [ ] **`T1.6`** *(Owner: TV1 | Depends on: `T1.5`, `T2.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Ở Tuần 4, TV1 dựng cấu hình (trên nền baseline từ `T2.6`) và chạy nhánh thí nghiệm đối chiếu **Optimistic Locking (`@Version`) & Atomic Conditional Update** trên cùng bộ test tranh chấp.
  - **Evidence:** —
- [ ] **`V3`** *(Owner: TV1 | Depends on: `T1.5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tính đúng đắn đặt hàng đồng thời — pass **`10 / 10` kịch bản** trên Testcontainers MySQL 8.4 với **`0` overselling, `0` lost update, `0` double-restock, `0` duplicate checkout**.
  - **Evidence:** —
- [ ] **`V5`** *(Owner: TV1 | Depends on: `T1.7`, `T4.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: k6 Retry Workload chuẩn Azure — **`Retry amplification <= 20%`**, `0` đơn trùng sau timeout, không xảy ra Nested Retries hay Retry Storm.
  - **Evidence:** —

---

## Giai đoạn 5 — Tuần 5 (`Bước 5B`, `Bước 5F` — 2 mục)

- [ ] **`E2`** *(Owner: TV1 | Depends on: `T1.6`, `V3`, `V5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thực nghiệm đối chứng **Before (Phase 1 no-lock / no-idempotency)** vs **After (Phase 2 Pessimistic, Optimistic `@Version`, Atomic Conditional Update & Azure Retry)** trên cùng bộ kịch bản tranh chấp `CyclicBarrier` (2 mức tranh chấp cao/thấp) và kịch bản retry sau timeout; định lượng số lỗi toàn vẹn bản cũ (`overselling`, `double-restock`, `duplicate order` > 0) so với `0` lỗi ở Phase 2, kèm bảng so sánh latency/conflict/retry amplification.
  - **Evidence:** —
- [ ] **`E7`** *(Owner: TV1 | Depends on: `E2`, `E3`, `E4`, `E5`, `E6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tổng hợp toàn bộ dữ liệu thô, biểu đồ đối chiếu vào `kaggle/results/comparison/` và viết báo cáo thực nghiệm đối chiếu hoàn chỉnh tại **`docs/phase2-comparison-report.md`** chứng minh mức cải thiện định lượng của từng cải tiến (Mục 2–Mục 5 + Retry) so với phiên bản ban đầu.
  - **Evidence:** —
