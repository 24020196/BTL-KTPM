# Báo cáo Phân tích Thông số Benchmark Phase 2 (`2.1` → `5.3`) — Dự án ByteMe

> [← Quay lại README chính](../../README.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Codebase Log](./codebase-log.md) | [Changelog TV1](./tv1/changelog.md) | [Workload Checklist](./workload-checklist.md)

- **Phạm vi phân tích:** Mục `2.1` → `5.3` trong [docs/phase2-improvements.md](../phase2-improvements.md) (11 kỹ thuật / design pattern cốt lõi).
- **Mốc mã nguồn đối chiếu:** Baseline commit `95a36b8` trên nhánh `lam` (đọc trực tiếp mã nguồn Java, Gatekeeper, `compose.yaml`, `schema.sql`, `application.yml` và `kaggle/script/`).
- **Phương pháp luận (`code-to-benchmark-metrics-analyzer`):**
  - Mọi nhận định chỉ suy luận từ bằng chứng thực tế trong code.
  - Mỗi mục chốt rõ 3 vai trò chỉ số (**Primary Proof**, **Mechanism**, **Guardrail / Trade-off**) trên 3 tầng (**k6 — Black-box**, **Runtime Telemetry**, **DB & Cache**).
  - **Không dùng độ trễ trung bình (`avg`) làm tiêu chí quyết định:** Luôn dùng độ trễ đuôi (`p95`, `p99`, `p99.9`), **Knee Point** (điểm gãy thông lượng) và mức bão hòa tài nguyên.
  - **Tách bạch mã lỗi bảo vệ khỏi lỗi sập/treo:** Phân biệt rõ `401`/`403`/`409`/`413`/`429`/`503` (từ chối chủ động) với `500`/`502`/`504` (sập/treo hệ thống).
  - **Điều kiện hợp lệ của phép đo:** Bắt buộc kiểm soát `dropped_iterations == 0` (k6) và theo dõi `%iowait` để tách lỗi hạ tầng/bộ phát tải khỏi hiệu quả thuật toán.

---

## Mục lục

- [Mục 2.1 — Pessimistic Locking (Cơ chế khóa chính)](#mục-21--pessimistic-locking-cơ-chế-khóa-chính)
- [Mục 2.2 — Lock Ordering (Chống Deadlock)](#mục-22--lock-ordering-chống-deadlock)
- [Mục 2.3 — Retry Pattern chuẩn Azure (Single-Layer tại Backend DB)](#mục-23--retry-pattern-chuẩn-azure-single-layer-tại-backend-db)
- [Mục 3.1 — Cache-Aside với Redis + Tách nội bộ `MenuItemView` & `Stock`](#mục-31--cache-aside-với-redis--tách-nội-bộ-menuitemview--stock)
- [Mục 3.2 — Logical CQRS (Tuân thủ 100% ArchUnit)](#mục-32--logical-cqrs-tuân-thủ-100-archunit)
- [Mục 4.1 — Bulkhead bằng Decorator GoF quanh `PasswordHasher`](#mục-41--bulkhead-bằng-decorator-gof-quanh-passwordhasher)
- [Mục 4.2 — Rate Limiting (Chống lạm dụng + Bảo vệ `/register`)](#mục-42--rate-limiting-chống-lạm-dụng--bảo-vệ-register)
- [Mục 4.3 — Load Shedding (Trả `503 AUTH_BUSY` & Bảo vệ Thực đơn)](#mục-43--load-shedding-trả-503-auth_busy--bảo-vệ-thực-đơn)
- [Mục 5.1 — Tách Container `byteme-gatekeeper` & Cô lập Mạng trong `compose.yaml`](#mục-51--tách-container-byteme-gatekeeper--cô-lập-mạng-trong-composeyaml)
- [Mục 5.2 — Chuỗi Kiểm soát Biên của Gatekeeper](#mục-52--chuỗi-kiểm-soát-biên-của-gatekeeper)
- [Mục 5.3 — Đồng bộ Triển khai Docker Compose và Kaggle CPU](#mục-53--đồng-bộ-triển-khai-docker-compose-và-kaggle-cpu)
- [Tóm tắt Nhanh: 4 Điểm Nóng Phát hiện trực tiếp từ Code cần lưu ý khi dựng Bài đo Phase 2](#tóm-tắt-nhanh-4-điểm-nóng-phát-hiện-trực-tiếp-từ-code-cần-lưu-ý-khi-dựng-bài-đo-phase-2)

---

## Mục 2.1 — Pessimistic Locking (Cơ chế khóa chính)

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Pessimistic Locking (`SELECT ... FOR UPDATE` / `LockModeType.PESSIMISTIC_WRITE`) bao phủ toàn bộ đường ghi đồng thời trong ranh giới `@Transactional`.
- **Bằng chứng trong code:**
  - [FoodRepository.java](../../src/main/java/org/example/repository/FoodRepository.java#L14-L20): `@Lock(LockModeType.PESSIMISTIC_WRITE)` trên `findByIdForUpdate` và `findAllByIdInForUpdateOrderByIdAsc`.
  - [CartRepository.java](../../src/main/java/org/example/repository/CartRepository.java#L14-L16), [OrderRepository.java](../../src/main/java/org/example/repository/OrderRepository.java#L18-L20), [UserRepository.java](../../src/main/java/org/example/repository/UserRepository.java#L16-L18): `findByUserIdForUpdate`, `findByIdForUpdate`.
  - [FoodService.java](../../src/main/java/org/example/service/FoodService.java#L69-L133): `reserveStock`, `releaseStock`, `updateFood`, `deleteFood` đều gọi `findFoodForUpdate`.
  - [CartService.java](../../src/main/java/org/example/service/CartService.java#L38-L111): `addToCart` khóa `userRepository.findByIdForUpdate(userId)` rồi `cartRepository.findByUserIdForUpdate(userId)`; `updateCartItem`/`removeCartItem`/`getItemsForCheckout`/`clearCart` khóa `Cart`.
  - [OrderService.java](../../src/main/java/org/example/service/OrderService.java#L107-L128): `cancel`, `confirm`, `updateStatus` gọi `orders.findByIdForUpdate(orderId)`.
- **Nút thắt Baseline nhắm tới:** Đọc không khóa (`findById`) dưới tải ghi đồng thời gây lost update (bán vượt tồn kho / `stock_quantity < 0`), hủy đúp hoàn kho 2 lần, checkout đúp cùng giỏ, admin sửa món ghi đè mất lượt trừ kho.
- **Áp lực tải cần tạo để kích hoạt:** Nhiều VU (20–55 VU) đồng thời `POST /api/orders` tranh mua cùng 1–5 món nóng có tồn kho hữu hạn; song song `DELETE /api/orders/{id}` trùng đơn, `PUT /api/foods/{id}` (admin) và `POST /api/cart/items` cùng user.

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | DB / Nghiệp vụ | Sai lệch tồn kho (`initial_stock - sum(active_ordered_qty) - current_stock`), số món `stock_quantity < 0`, số đơn trùng từ 1 giỏ | Từ `> 0` (lost update / oversell) → **`== 0` tuyệt đối** | Chứng minh khóa bi quan giữ nguyên toàn vẹn dữ liệu khi tranh chấp cao. |
| **Primary Proof** | k6 (Black-box) | Tách status `201` (mua thành công) vs `409` (`INSUFFICIENT_STOCK`/`EMPTY_CART`/`INVALID_ORDER_TRANSITION`) vs `500`/`504` | Lỗi `500`/`504` giảm về `0`; yêu cầu hết hàng/trùng hủy chuyển thành **`409` có kiểm soát** | Tách bạch từ chối nghiệp vụ hợp lệ khỏi lỗi sập/treo hệ thống. |
| **Mechanism** | DB (MySQL) | `Innodb_row_lock_waits`, `Innodb_row_lock_time_avg/max`, `SELECT ... FOR UPDATE` trong `performance_schema` | Từ `0` (không khóa) → tăng có kiểm soát trên hot-row (`foods`/`carts`/`orders`) | Xác nhận khóa X-lock thực sự được MySQL cấp và tuần tự hóa giao dịch. |
| **Mechanism** | Runtime | `hikaricp.connections.active`, `hikaricp.connections.pending`, `hikaricp.connections.acquire` (`p95`/`p99`) | `active` tăng tương ứng số luồng chờ khóa, không giữ kết nối vô hạn | Xác nhận giao dịch được gói gọn trong `@Transactional` và trả connection đúng hạn. |
| **Guardrail / Trade-off** | k6 + Runtime | `byteme_checkout_duration` (`p95`/`p99`/`p99.9`), `dropped_iterations`, CPU `%usr` vs `%iowait` | `dropped_iterations == 0`; checkout `p99` tăng nhẹ có biên so với không khóa nhưng không sụp đổ; `%iowait` thấp | Phát hiện đánh đổi tuần tự hóa: khóa giữ quá lâu làm cạn HikariCP hoặc làm đứng hệ thống. |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, sai lệch tồn kho `== 0`, `stock_quantity < 0` bằng `0`, `500`/`504 == 0`, checkout `p99` ổn định dưới ngưỡng SLO (và không lan sang `GET /api/foods`), `hikaricp.connections.pending` về `0` ngay khi hết burst.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **Sai lệch tồn kho `> 0` dù `Innodb_row_lock_waits == 0`:** Một đường ghi (ví dụ `updateFood` hoặc `create`) đang đọc `findById` không khóa hoặc chạy ngoài `@Transactional`.
  2. **CPU `%usr` thấp (`< 30%`) + `hikaricp.connections.pending` tăng vọt + `checkout p99.9` dựng đứng & `500`/`504`:** Transaction giữ X-lock quá lâu (như gọi tác vụ chậm trong TX) gây cạn kiệt connection pool.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Tách `Trend` riêng `byteme_checkout_duration` (`p95`/`p99`/`p99.9`), tách `Counter` cho `201`, `409` (theo JSON `code`), `500`/`504`, kiểm tra `dropped_iterations == 0`.
- **Runtime:** Bật Micrometer `hikaricp.connections.{active,pending,acquire}`, `tomcat.threads.busy`, `mpstat`/`pidstat` (`%usr`, `%sys`, `%iowait`).
- **DB / Cache:** Query `SHOW GLOBAL STATUS LIKE 'Innodb_row_lock%'`, `SELECT * FROM performance_schema.data_locks`, và SQL hậu kiểm đối soát `foods.stock_quantity` với `SUM(order_items.quantity)` của đơn khác `CANCELLED`.

---

## Mục 2.2 — Lock Ordering (Chống Deadlock)

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Global Lock Ordering (`User → Cart → Order → Food` theo `id` tăng dần) kết hợp lấy X-lock `Food` trước khi `INSERT` vào `order_items` (tránh nâng cấp S-lock FK lên X-lock).
- **Bằng chứng trong code:**
  - [CartService.java](../../src/main/java/org/example/service/CartService.java#L41-L43): Khóa `userRepository.findByIdForUpdate(userId)` trước `cartRepository.findByUserIdForUpdate(userId)`.
  - [OrderService.java](../../src/main/java/org/example/service/OrderService.java#L61-L75): `cart.keySet().stream().distinct().sorted().toList()` → vòng lặp gọi `foodService.reserveStock(foodId, quantity)` (lấy `X-lock` trên từng dòng `foods` theo `id` tăng dần) **trước** `orders.save(order)` (insert `order_items` có `fk_order_items_food`).
  - [OrderService.java](../../src/main/java/org/example/service/OrderService.java#L147-L150): `moveTo(CANCELLED)` sắp xếp `Comparator.comparing(OrderItem::getFoodId)` trước khi gọi `foodService.releaseStock`.
- **Nút thắt Baseline nhắm tới:** Hai giao dịch mua chéo `(Food A, Food B)` và `(Food B, Food A)` hoặc vừa checkout vừa hủy đơn chứa nhiều món tạo chu trình chờ khóa → InnoDB phát sinh `Deadlock (Error 1213)` và rollback liên tục.
- **Áp lực tải cần tạo để kích hoạt:** Nhiều VU đồng thời checkout các giỏ có **nhiều món giao nhau theo thứ tự thêm vào giỏ đảo ngược** (`[1, 2, 3]` vs `[3, 2, 1]`), chạy song song với `DELETE /api/orders/{id}` (hủy đơn nhiều món) và `PUT /api/foods/{id}`.

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | DB (MySQL) | `Innodb_deadlocks` (`SHOW ENGINE INNODB STATUS` / `information_schema.INNODB_METRICS` `lock_deadlocks`) | Từ `> 0` (tăng theo mức đồng thời đa món) → **`== 0`** | Trực tiếp chứng minh không còn chu trình chờ khóa (circular wait). |
| **Primary Proof** | k6 (Black-box) | Tỷ lệ `409 CONCURRENT_UPDATE` / `500` và `checkout p99`/`p99.9` khi mua giỏ đa món giao nhau | Lỗi deadlock rollback giảm về `0`; `p99.9` không còn gai nhọn do rollback/retry | Chứng minh loại trừ deadlock cải thiện ổn định độ trễ đuôi cho người dùng. |
| **Mechanism** | DB (MySQL) | Thứ tự câu `SELECT ... FROM foods WHERE id = ? FOR UPDATE` trong `performance_schema.events_statements_history` | Luôn tăng dần `id` trong mọi TX `create` và `cancel`, luôn chạy trước `INSERT INTO order_items` | Xác nhận thứ tự khóa thực thi đúng thiết kế tại DB engine. |
| **Mechanism** | Runtime | `byteme.retry.attempts` (tag `operation=order.create` / `order.cancel`) | Giảm mạnh về `~0` trên workload đảo thứ tự giỏ | Xác nhận `TransientRetryExecutor` không phải gánh thay deadlock do sai thứ tự khóa. |
| **Guardrail / Trade-off** | DB + k6 | Số roundtrip SQL `SELECT ... FOR UPDATE` mỗi checkout (vòng `for` gọi `findByIdForUpdate` từng món thay vì 1 batch `findAllByIdInForUpdateOrderByIdAsc`), `http_req_waiting` (`p95`/`p99`), `dropped_iterations` | `dropped_iterations == 0`; `http_req_waiting` tăng tuyến tính nhẹ theo số món/giỏ (cần theo dõi nếu giỏ nhiều món) | Phát hiện chi phí phụ của việc khóa từng dòng nối tiếp trong vòng `for` (N roundtrip DB trong 1 TX). |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, `lock_deadlocks == 0` dưới tải mua chéo đa món + hủy đơn song song, `500 == 0`, `byteme.retry.attempts` không phát sinh vì deadlock.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **`lock_deadlocks > 0` kèm log InnoDB cho thấy `S-lock` trên `foods`:** Có nhánh insert `order_items` trước khi lấy X-lock `foods` hoặc 1 nhánh khác chưa sort `foodId`.
  2. **`lock_deadlocks == 0` nhưng `Innodb_row_lock_time_max` & `hikaricp.connections.active` tăng mạnh khi giỏ có 10–20 món:** Vòng lặp gọi lẻ `findByIdForUpdate` từng món kéo dài thời gian giữ khóa hơn so với gọi 1 lệnh `findAllByIdInForUpdateOrderByIdAsc`.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Tạo giỏ 3–5 món với thứ tự `POST /api/cart/items` đảo ngược giữa các VU; tách tag `scenario=checkout_multi_item`, theo dõi `p95`/`p99`/`p99.9`, `dropped_iterations`.
- **Runtime:** Đọc `/actuator/metrics/byteme.retry.attempts` và `hikaricp.connections.active`.
- **DB / Cache:** Bật `INNODB_METRICS` (`lock_deadlocks`, `lock_row_lock_time_max`), kiểm tra `SHOW ENGINE INNODB STATUS\G` mục `LATEST DETECTED DEADLOCK`.

---

## Mục 2.3 — Retry Pattern chuẩn Azure (Single-Layer tại Backend DB)

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Single-Layer Bounded Retry + Exponential Backoff + Full Jitter + Sliding-Window Retry Budget + Anti-Nested-Retry Guard (đặt ngoài `@Transactional`), đồng thời tắt hoàn toàn HTTP retry ở Gatekeeper và Client/k6.
- **Bằng chứng trong code:**
  - [TransientRetryExecutor.java](../../src/main/java/org/example/platform/resilience/TransientRetryExecutor.java#L90-L239): Guard `TransactionSynchronizationManager.isActualTransactionActive() || RETRY_IN_PROGRESS.get()`; chỉ retry 5 nhóm lỗi transient DB (`PessimisticLockingFailureException`, Spring/JPA `QueryTimeoutException`, `TransientDataAccessResourceException`, `PessimisticLockException`, `LockTimeoutException`); hủy ngay `BusinessException`/`DataIntegrityViolationException`/`ServiceUnavailableException`/`AuthenticationCapacityExceeded`; dùng `Thread::sleep` cho delay `50ms..500ms` (Full Jitter), `maxAttempts=3`; `SlidingWindowRetryBudget` (`synchronized`, `retryBudgetRatio=0.20`, `budgetWindowMs=10000`, `minRetriesPerWindow=10`); Micrometer `byteme.retry.{attempts,succeeded,exhausted,budget_rejected}`.
  - [OrderController.java](../../src/main/java/org/example/controller/OrderController.java#L38-L80), [CartController.java](../../src/main/java/org/example/controller/CartController.java#L38-L62), [FoodController.java](../../src/main/java/org/example/controller/FoodController.java#L51-L66): Bọc `withRetry(...)` ngoài `@Transactional`.
  - [GlobalErrors.java](../../src/main/java/org/example/common/GlobalErrors.java#L87-L222): Chuẩn hóa HTTP Status theo RFC 9110 và chia tách JSON `code` theo nguyên nhân gốc (xem thêm hướng dẫn áp dụng cho Phase 1 tại [exception.md](./exception.md)): `409 DB_DEADLOCK` (`DeadlockLoserDataAccessException` / MySQL `1213` / `40001`), `409 CONCURRENT_UPDATE` (`PessimisticLockingFailureException` / `PessimisticLockException` không kèm `1213`/`1205`), `409 CONFLICT` (`DataIntegrityViolationException`), và `503` (`Retry-After: 1`, `Cache-Control: no-store`) tách 4 mã `DB_LOCK_TIMEOUT` (`LockTimeoutException` / MySQL `1205`), `DB_QUERY_TIMEOUT` (`QueryTimeoutException` / `SQLTimeoutException`), `DB_POOL_EXHAUSTED` (`CannotGetJdbcConnectionException` / `CannotCreateTransactionException` / `SQLTransientConnectionException`), `DB_TRANSIENT_FAILURE` (`TransientDataAccessResourceException`), kể cả khi bị bọc trong cause chain (`AccountPersistenceException`, `JpaSystemException`); giữ `500 INTERNAL_ERROR` sạch cho lỗi ứng dụng thật.
  - [gatekeeper/application.yml](../../gatekeeper/src/main/resources/application.yml#L21-L26) & [k6-mixed-load.js](../../kaggle/script/k6-mixed-load.js#L8-L9): 1 route pass-through duy nhất, 0 HTTP retry ở Gatekeeper và k6.
- **Nút thắt Baseline nhắm tới:** Xung đột khóa DB thoáng qua (`Lock wait timeout` / transient failure) khiến request thất bại ngay lập tức (`409`/`500`) thay vì tự phục hồi; hoặc retry thiếu kiểm soát ở nhiều tầng gây Retry Storm, cạn Tomcat thread và tạo đơn trùng.
- **Áp lực tải cần tạo để kích hoạt:** Tranh chấp khóa cao trên cùng tập `foodId` (đẩy tải ghi đồng thời vượt ngưỡng tranh chấp khóa với cấu hình `innodb_lock_wait_timeout` cố định), kèm tải hỗn hợp lỗi `4xx` nghiệp vụ (`INSUFFICIENT_STOCK`) để kiểm tra không retry nhầm.

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | k6 (Black-box) | Tỷ lệ thành công (`201`/`200`) trên workload tranh chấp khóa tạm thời và số đơn trùng (`duplicate_orders`) | Tỷ lệ `201`/`200` tăng nhờ `byteme.retry.succeeded > 0`; `duplicate_orders == 0` (0 HTTP retry) | Chứng minh phục hồi lỗi khóa tạm thời mà không tạo đơn trùng. |
| **Primary Proof** | k6 (Black-box) | Phân tách `409` (`DB_DEADLOCK` vs `CONCURRENT_UPDATE` vs `CONFLICT` vs `INSUFFICIENT_STOCK`) và `503` (`DB_LOCK_TIMEOUT` / `DB_QUERY_TIMEOUT` / `DB_POOL_EXHAUSTED` / `DB_TRANSIENT_FAILURE`) vs `500`/`504`, kèm `checkout p99`/`p99.9` | `500`/`504` do Retry Storm `== 0`; khi quá tải khóa chuyển nhanh sang `409 CONCURRENT_UPDATE` hoặc `503 DB_LOCK_TIMEOUT` (kèm `Retry-After: 1`) | Chứng minh giới hạn biên `maxAttempts=3` và Retry Budget chặn đứng bão thử lại, tách sạch nguyên nhân gốc. |
| **Mechanism** | Runtime (Micrometer) | `byteme.retry.attempts`, `byteme.retry.succeeded`, `byteme.retry.exhausted`, `byteme.retry.budget_rejected` | `attempts / total_calls <= 0.20` (sau ngưỡng `minRetriesPerWindow=10`); `attempts == 0` với lỗi `4xx` nghiệp vụ | Xác nhận Retry Budget, Cancel `4xx` và Backoff đang thực thi đúng hợp đồng. |
| **Mechanism** | Runtime + Gatekeeper | Số lượng gọi backend / 1 request k6 (`backend_reqs / k6_reqs`) | Luôn **`== 1.0`** (0 edge retry, 0 client retry) | Xác nhận Single-Layer Retry Ownership, không có Nested Retries. |
| **Guardrail / Trade-off** | Runtime + k6 | `tomcat.threads.busy` (do `Thread.sleep` giữ servlet thread trong 50–500ms), contention trên khóa `synchronized` của `SlidingWindowRetryBudget`, tỷ lệ `503 DB_POOL_EXHAUSTED`, `dropped_iterations`, `%iowait` | `dropped_iterations == 0`; `tomcat.threads.busy` không chạm trần `200` trong khi sleep backoff; lỗi timeout/pool tách sang `503` (`0` tăng `500 INTERNAL_ERROR`) | Bắt rủi ro đánh đổi của blocking `Thread.sleep` trên Tomcat thread (kèm nguy cơ cạn HikariCP pool `503 DB_POOL_EXHAUSTED`). |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, `backend_reqs / k6_reqs == 1.0`, tỷ lệ retry thực tế bị chặn trần bởi `retryBudgetRatio <= 0.20` khi lỗi kéo dài (`budget_rejected > 0`), `byteme.retry.attempts == 0` cho các lỗi `INSUFFICIENT_STOCK`/`400`/`404`, `duplicate_orders == 0`, và `tomcat.threads.busy` có dư địa an toàn.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **`byteme.retry.attempts` tăng trên lỗi `409 INSUFFICIENT_STOCK` hoặc `byteme.retry.attempts / total_calls >> 0.20`:** Lỗi phân loại `isTransient` hoặc hỏng `SlidingWindowRetryBudget`, tạo Retry Storm làm nghẽn DB và tăng `p99.9`.
  2. **`tomcat.threads.busy` chạm trần + `GET /api/foods p99` tăng vọt khi DB chậm, dù CPU `%usr` thấp:** `Thread.sleep` trong `TransientRetryExecutor` kết hợp lock wait timeout giữ quá nhiều Tomcat thread, cần kiểm tra `innodb_lock_wait_timeout` / kích thước pool hoặc giảm `maxDelayMs`.
  3. **Xuất hiện `500 INTERNAL_ERROR` khi `byteme.retry.exhausted > 0` hoặc `503 DB_POOL_EXHAUSTED` tăng vọt:** Kiểm tra ngoại lệ mới chưa nằm trong `GlobalErrors.classifyDbError` (nếu `500`) hoặc HikariCP pool đang bị giữ quá lâu trong `Thread.sleep`/TX (nếu `503 DB_POOL_EXHAUSTED`).

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Tách Counter `409` theo `code` (`DB_DEADLOCK`, `CONCURRENT_UPDATE`, `CONFLICT`, `INSUFFICIENT_STOCK`) và Counter `503` theo `code` (`DB_LOCK_TIMEOUT`, `DB_QUERY_TIMEOUT`, `DB_POOL_EXHAUSTED`, `DB_TRANSIENT_FAILURE`, `AUTH_BUSY`), đếm `500`/`504`, `checkout p95`/`p99`/`p99.9`, `dropped_iterations`.
- **Runtime:** Thu thập `/actuator/metrics/byteme.retry.{attempts,succeeded,exhausted,budget_rejected}` theo tag `operation`, `tomcat.threads.busy`, `hikaricp.connections.pending`, log đếm `WARN`/`ERROR` từ `TransientRetryExecutor`.
- **DB / Cache:** Đếm `Innodb_row_lock_waits`, `lock_timeouts` và đối chiếu số bản ghi `orders` với số HTTP `201` nhận được tại k6.

---

## Mục 3.1 — Cache-Aside với Redis + Tách nội bộ `MenuItemView` & `Stock`

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Cache-Aside hai tầng tách biệt (`MenuItemView` metadata TTL dài + versioned key + jitter; `Stock` TTL ngắn), Invalidation `AFTER_COMMIT` qua Domain Events, Fail-fast fallback về MySQL (không retry loop), không mở DB transaction khi hit.
- **Bằng chứng trong code:**
  - [MenuQueryService.java](../../src/main/java/org/example/service/MenuQueryService.java#L24-L126): Không có `@Transactional` (để warm hit không mượn kết nối HikariCP). Đọc `currentMetaVersion()` trước (`ver == -1` thì bỏ qua cache). Metadata TTL `60s + random(0..10s)`; stock TTL `3s` (`byteme:menu:stock:all`, `byteme:menu:stock:{foodId}`).
  - [RedisMenuCacheAdapter.java](../../src/main/java/org/example/platform/cache/RedisMenuCacheAdapter.java#L50-L234): Đếm Micrometer `byteme.menu.cache{kind, result}` (`meta_list`, `meta_detail`, `meta_version`, `stock_all`, `stock_one` × `hit`/`miss`/`error`); dùng `GenericJackson2JsonRedisSerializer` + `objectMapper.convertValue(...)`; bắt mọi `RuntimeException` để fail-fast fallback.
  - [RedisCacheConfiguration.java](../../src/main/java/org/example/platform/config/RedisCacheConfiguration.java#L39-L45): Lettuce `DisconnectedBehavior.REJECT_COMMANDS`, `connectTimeout=500ms`.
  - [MenuCacheInvalidationListener.java](../../src/main/java/org/example/platform/cache/MenuCacheInvalidationListener.java#L24-L32): `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` → `MenuChangedEvent` gọi `INCR byteme:menu:meta:version`, `StockChangedEvent` gọi `DEL byteme:menu:stock:all` + `byteme:menu:stock:{foodId}`.
- **Nút thắt Baseline nhắm tới:** Mọi request `GET /api/foods` và `GET /api/foods/{id}` (chiếm đa số lưu lượng đọc — 320/500 VU trong `k6-mixed-load.js`) đều đánh thẳng vào MySQL, chiếm HikariCP và kéo `P95 = 8,56s`, `P99 = 10,02s` ở Phase 1.
- **Áp lực tải cần tạo để kích hoạt:** Kịch bản đọc lặp cường độ cao (`menu_read` 30→120→320 VU) chạy đồng thời với `checkout_contention` (liên tục bắn `StockChangedEvent`) và định kỳ `PUT /api/foods/{id}` (bắn `MenuChangedEvent`), cộng thêm bài test tắt/khởi động lại Redis để đo fail-fast fallback.

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | k6 (Black-box) | `byteme_menu_read_duration` (`p95`, `p99`, `p99.9`), `http_req_waiting`, và **Knee Point** (RPS tối đa trước khi `p99` dựng đứng) | `p95` từ `8,56s` → **`< 500ms`**, `p99` từ `10,02s` → **`< 1.200ms`**; Knee Point RPS dịch mạnh sang phải | Trực tiếp chứng minh Cache-Aside giải quyết nút thắt đọc thực đơn. |
| **Primary Proof** | DB (MySQL) | MySQL QPS (`Com_select`) cho bảng `foods`/`categories` ở cùng mức tải đọc | Giảm mạnh (`>= 80%`) so với Baseline | Chứng minh tải đọc đã được cắt khỏi tầng MySQL. |
| **Mechanism** | Cache & Runtime | `byteme.menu.cache{kind,result}` tách riêng `meta_list`/`meta_detail` vs `stock_all`/`stock_one`, Redis `keyspace_hits / (hits + misses)` | Meta Hit Ratio `>= 95%` (không bị checkout làm mất cache); tổng Hit Ratio `>= 80%`; `error == 0` lúc bình thường | Xác nhận thiết kế tách `MenuItemView` (60s+jitter) và `stock` (3s) vận hành đúng như kiến trúc. |
| **Mechanism** | Runtime | `hikaricp.connections.active` & `pending` trên workload đọc thuần (`menu_read`) | Tiến gần `0` khi warm hit (do `MenuQueryService` không `@Transactional`) | Chứng minh warm hit không tiêu thụ DB connection nào. |
| **Guardrail / Trade-off** | Runtime + DB + k6 | Heap allocation & `GC Pause (STW)` (do 3 lần Redis GET + `GenericJackson2JsonRedisSerializer` + `objectMapper.convertValue` mỗi request); số query `findActiveStock()` lúc `stock:all` hết hạn/bị evict liên tục (*mini-stampede*); `dropped_iterations`, `%iowait` | `dropped_iterations == 0`; `%iowait` thấp; GC STW không tạo gai `p99.9`; khi tắt Redis, `p99` suy giảm có kiểm soát và `5xx == 0` | Phát hiện đánh đổi: 3 roundtrip Redis + double deserialization tốn CPU/Heap, và `evictStock` xóa `stock:all` mỗi đơn hàng không có singleflight có thể gây bão `findActiveStock()` khi checkout dồn dập. |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, `byteme_menu_read_duration` đạt `p95 < 500ms` & `p99 < 1.200ms`, `byteme_menu_read_ok >= 99%`, `meta` Hit Ratio `>= 95%`, tổng Cache Hit Ratio `>= 80%`, MySQL `Com_select` giảm mạnh, `hikaricp.connections.pending == 0` khi đọc, và tắt Redis không phát sinh `500`/`504`.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **`meta` Hit Ratio `>= 95%` nhưng `stock_all` Hit Ratio `< 30%` + MySQL `Com_select` (`findActiveStock`) tăng đột biến theo nhịp checkout:** `StockChangedEvent` liên tục `DEL byteme:menu:stock:all` trong khi không có singleflight khiến hàng trăm VU đọc tràn xuống DB đồng thời (mini-stampede trên stock).
  2. **Hit Ratio cao (`> 90%`) nhưng `p99` vẫn cao và CPU `%usr` backend `> 85%` kèm `GC Pause` răng cưa dày:** Overhead của 3 lệnh Redis tuần tự + `GenericJackson2JsonRedisSerializer` + `objectMapper.convertValue` (chuyển Map/List trung gian) trở thành nút thắt CPU/Heap mới.
  3. **Khi tắt Redis, `menu_read p99` vượt `5s` hoặc phát sinh `504`:** Lettuce không fail-fast (`REJECT_COMMANDS`/timeout 500ms không hiệu lực) hoặc còn retry loop ẩn.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Tách `byteme_menu_read_duration` (`GET /api/foods`, `?categoryId=`, `/{id}`) riêng khỏi `byteme_menu_search_duration` (không cache); ghi `http_req_waiting`, `dropped_iterations`.
- **Runtime:** Thu thập `/actuator/metrics/byteme.menu.cache` (theo `kind` và `result`), `jvm.gc.pause`, `jvm.memory.used`, `hikaricp.connections.{active,pending}`, `%usr`/`%iowait`.
- **DB / Cache:** `redis-cli INFO stats` (`keyspace_hits`, `keyspace_misses`, `instantaneous_ops_per_sec`), `redis-cli INFO memory`, `redis-cli --latency-history`, và MySQL `Com_select` / `performance_schema` đếm riêng truy vấn `findActiveStock` vs `findAllActive`.

---

## Mục 3.2 — Logical CQRS (Tuân thủ 100% ArchUnit)

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Logical CQRS trong cùng tiến trình — tách hẳn đường đọc (`MenuQueryService`, chỉ đọc, không `@Transactional`, có cache) khỏi đường ghi (`FoodService`, `@Transactional` + `PESSIMISTIC_WRITE` + phát event), đồng thời tách truy vấn không có branch nullable (`findAllActive` vs `findActiveByCategory`) trên schema 7 bảng gốc (không thêm composite index).
- **Bằng chứng trong code:**
  - [FoodController.java](../../src/main/java/org/example/controller/FoodController.java#L23-L61): `GET /api/foods` và `GET /api/foods/{id}` định tuyến sang `MenuQueryService`; `GET /api/foods/search` và `POST`/`PUT`/`DELETE` định tuyến sang `FoodService`.
  - [MenuQueryService.java](../../src/main/java/org/example/service/MenuQueryService.java#L24-L63): Chỉ gọi `MenuCachePort` (thuần Java) và `FoodRepository.findAllActive()` / `findActiveByCategory(categoryId)` / `findActiveStock()`.
  - [FoodRepository.java](../../src/main/java/org/example/repository/FoodRepository.java#L22-L38): Tách 2 JPQL rõ ràng `findAllActive()` và `findActiveByCategory(Long categoryId)` + projection `StockRow` (`findActiveStock()`), trong khi `searchActive` vẫn giữ `LIKE '%keyword%'`.
  - [schema.sql](../../src/main/resources/db/schema.sql#L44-L58): Bảng `foods` giữ đúng 7 bảng gốc (`PRIMARY KEY (id)`, `uq_foods_name`, `fk_foods_category`), không có composite index phụ.
- **Nút thắt Baseline nhắm tới:** Trộn chung đường đọc vào `FoodService` (`@Transactional(readOnly = true)`) khiến mọi request đọc phải mở transaction/giữ kết nối DB, chia sẻ cùng luồng khóa/entity với Command Side, và không tách được chiến lược tối ưu đọc/ghi độc lập.
- **Áp lực tải cần tạo để kích hoạt:** Chạy đồng thời `menu_read` (Query Side) + `menu_search` (đọc thẳng DB không cache) + `checkout_contention` & admin `PUT /api/foods/{id}` (Command Side giữ `PESSIMISTIC_WRITE` trên `foods`).

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | k6 (Black-box) | Chênh lệch `p95`/`p99` giữa `menu_read` (Query Side) và `checkout_contention` (Command Side) khi chạy đồng thời | `menu_read p99` giữ phẳng `< 1.200ms` ngay cả khi Command Side đang tranh chấp X-lock nặng trên `foods` | Chứng minh tách Query Side cô lập hiệu năng đọc khỏi tranh chấp khóa ở Command Side. |
| **Primary Proof** | DB (MySQL) | Thời gian thực thi & kiểu quét (`EXPLAIN ANALYZE`) của `findActiveByCategory` (dùng `fk_foods_category`) và `findActiveStock` (projection 2 cột) so với `searchActive` | `findActiveByCategory` dùng `Index lookup` trên `fk_foods_category`; `findActiveStock` đọc payload nhỏ hơn full entity | Xác nhận tách query giúp planner chọn kế hoạch ổn định trên schema 7 bảng gốc. |
| **Mechanism** | Runtime + ArchUnit | `hikaricp.connections.usage` / `active` tách giữa đường đọc (cache hit = `0` TX) và đường ghi; kết quả `ArchitectureTest` | Query Side warm hit không tạo TX DB (`0` `BEGIN/COMMIT`); `ArchitectureTest` pass `5/5` | Xác nhận CQRS tuân thủ ranh giới sạch và không giữ DB connection thừa. |
| **Mechanism** | DB + Cache | Độ trễ lan truyền cập nhật (`Eventual Consistency lag`): thời gian từ lúc Command Side commit `PUT /api/foods/{id}` hoặc `POST /api/orders` tới khi `GET /api/foods` phản ánh giá/tồn kho mới | Metadata đổi ngay sau `AFTER_COMMIT` (`INCR version`); tồn kho lệch tối đa `<= 3s` (nếu mất event) hoặc `~0ms` (khi `DEL` thành công) | Chứng minh cơ chế đồng bộ Command → Query hoạt động đúng hợp đồng và không lộ dữ liệu rollback. |
| **Guardrail / Trade-off** | k6 + DB | `byteme_menu_search_duration` (`p95`/`p99`, do `searchActive` vẫn `Seq Scan` + `LIKE '%...%'` thẳng MySQL), tỷ lệ `409 INSUFFICIENT_STOCK` do đọc tồn kho stale `<= 3s` trước checkout, `dropped_iterations`, `%iowait` | `dropped_iterations == 0`; `menu_search` không làm bão hòa DB kéo sập `menu_read`; không có sai lệch nghiệp vụ ở checkout (vì Command Side đọc DB thật) | Phơi bày điểm yếu cần kiểm soát của quyết định bỏ composite index và không cache `/search`. |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, `menu_read p95/p99` cô lập hoàn toàn khỏi biến động khóa ở `checkout_contention`, dữ liệu cập nhật từ Admin hiển thị ngay sau commit (và không hiển thị nếu rollback), `ArchitectureTest` pass 100%, và `menu_search` không làm `%iowait`/MySQL CPU bão hòa ở tải mục tiêu.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **Khi `checkout_contention` tăng mạnh, `menu_read p99` tăng song hành dù Cache Hit Ratio cao:** Query Side vẫn vô tình dính `@Transactional` hoặc `stock` miss liên tục rơi vào `foods` đang bị X-lock/CPU MySQL bão hòa.
  2. **`EXPLAIN ANALYZE` trên tập dữ liệu lớn cho thấy `findAllActive`/`searchActive` chuyển sang `Full Table Scan` làm MySQL CPU `> 90%` & `http_req_waiting` trên `menu_search` vượt ngưỡng:** Quyết định giữ 7 bảng gốc không composite index / không giới hạn search chạm trần ở quy mô dữ liệu lớn hơn.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Chạy song song 3 scenario `menu_read`, `menu_search`, `checkout_contention` trong [k6-mixed-load.js](../../kaggle/script/k6-mixed-load.js#L82-L131); xuất riêng `p95`/`p99` cho từng scenario + `dropped_iterations`.
- **Runtime:** Theo dõi `hikaricp.connections.active`, `byteme.menu.cache`, và chạy `./mvnw test -Dtest=ArchitectureTest,MenuCacheAndQueryTest`.
- **DB / Cache:** Chạy `EXPLAIN ANALYZE` cho `findAllActive`, `findActiveByCategory`, `findActiveStock`, `searchActive`; theo dõi `Com_begin`/`Com_commit` và `Handler_read_rnd_next` (chỉ báo table scan).

---

## Mục 4.1 — Bulkhead bằng Decorator GoF quanh `PasswordHasher`

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Semaphore Bulkhead (fail-fast `tryAcquire()`, không xếp hàng chờ) triển khai bằng GoF Decorator quanh `PasswordHasher`.
- **Bằng chứng trong code:**
  - [BulkheadPasswordHasher.java](../../src/main/java/org/example/platform/security/BulkheadPasswordHasher.java#L16-L96): Triển khai `PasswordHasher`, dùng `new Semaphore(maxConcurrent)` (`permits.tryAcquire()` non-blocking); khi hết permit tăng `auth.bcrypt.rejected.503` và ném `AuthenticationCapacityExceeded`; thành công thì tăng `auth.bcrypt.active`, chạy `delegate.hash`/`matches`, luôn `decrementAndGet()` và `permits.release()` trong `finally`.
  - [AdapterConfiguration.java](../../src/main/java/org/example/platform/config/AdapterConfiguration.java#L24-L33): Nối `BulkheadPasswordHasher(new BCryptPasswordHasher(), maxConcurrent=8, retryAfterSeconds=2, meterRegistry)`.
  - Bảo vệ tự động cả `LoginService` (kể cả `dummyHash`) lẫn `RegisterService` mà không đụng `org.example.service`.
- **Nút thắt Baseline nhắm tới:** BCrypt tiêu tốn CPU rất nặng (~60–100ms CPU/lượt); khi bị flood login/register, hàng trăm Tomcat thread cùng chạy BCrypt đẩy CPU `%usr` lên 100%, làm chậm dây chuyền toàn bộ `GET /api/foods` và `POST /api/orders`.
- **Áp lực tải cần tạo để kích hoạt:** Bắn burst `POST /api/auth/token` (nhiều email khác nhau, IP hợp lệ hoặc nới rate-limit ở bài test cô lập Bulkhead) và `POST /api/auth/register` với `> 8` request đồng thời (ví dụ 40–75 VU `auth_flood`) chạy song song với `menu_read` (320 VU).

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | k6 (Black-box) | `byteme_menu_read_duration` (`p95`/`p99`) và `byteme_menu_read_ok` **trong lúc `auth_flood` đang chạy** | `menu_read p95 < 500ms`, `p99 < 1.200ms`, `ok >= 99%` (thay vì bị kéo lên nhiều giây như Baseline) | Chứng minh khoang ngăn BCrypt cô lập thành công CPU cho luồng nghiệp vụ chính. |
| **Primary Proof** | k6 (Black-box) | Tách status `auth_flood`: `2xx`/`401` vs `503 AUTH_BUSY` (kèm độ trễ của riêng `503`) vs `500`/`504` | `500`/`504 == 0`; các request vượt `8` concurrent trả `503 AUTH_BUSY` **fail-fast trong vài ms** | Chứng minh cắt tải tức thì không giữ luồng xếp hàng chờ BCrypt. |
| **Mechanism** | Runtime (Micrometer) | `auth.bcrypt.active` (Gauge) và `auth.bcrypt.rejected.503` (Counter) | `auth.bcrypt.active <= 8` tại mọi thời điểm và **trở về `0`** sau khi tắt tải; `auth.bcrypt.rejected.503 > 0` khi burst `> 8` | Xác nhận Semaphore chặn đúng trần `maxConcurrent=8` và không rò rỉ permit. |
| **Mechanism** | Runtime (OS/JVM) | CPU `%usr` backend và `tomcat.threads.busy` | CPU `%usr` được kìm dưới ngưỡng nghẽn tuyệt đối (hoặc chia sẻ được cho luồng đọc thay vì 200 thread tranh BCrypt), `tomcat.threads.busy` không cạn kiệt | Xác nhận BCrypt không còn chiếm dụng toàn bộ thread pool & CPU. |
| **Guardrail / Trade-off** | k6 + Runtime | Tỷ lệ `503 AUTH_BUSY` trên người dùng đăng nhập hợp lệ (false rejection khi `maxConcurrent` quá nhỏ so với 4 vCPU), `dropped_iterations`, `%iowait` | `dropped_iterations == 0`; trên máy 4 vCPU, `maxConcurrent=8` vẫn cho `auth_2xx` đạt thông lượng tối đa của CPU mà không tự cắt quá sớm | Phát hiện cấu hình sai: `maxConcurrent` quá lớn (ví dụ 32 trên 4 vCPU) làm mất tác dụng cô lập; quá nhỏ (ví dụ 1–2) làm tụt thông lượng đăng nhập hợp lệ. |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, `auth.bcrypt.active` không bao giờ vượt `8` và quay về `0` sau test, `auth_503` fail-fast (`p99` nhóm `503` tính bằng ms), `500`/`504 == 0`, và `menu_read` giữ `p95 < 500ms` / `p99 < 1.200ms` xuyên suốt đợt flood auth.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **`auth.bcrypt.active` không giảm về `0` sau khi dừng tải (permit leak) hoặc `auth.bcrypt.rejected.503` tăng vĩnh viễn dù không có tải:** Lỗi giải phóng permit trong `finally` hoặc thread bị treo trong `delegate`.
  2. **Trên Kaggle 4 vCPU, `auth.bcrypt.active == 8` liên tục nhưng CPU `%usr` vẫn chạm `98–100%` và `menu_read p99 > 1.200ms`:** Ngưỡng mặc định `AUTH_BCRYPT_MAX_CONCURRENT=8` đang quá lớn cho 4 vCPU (2 luồng BCrypt/vCPU làm cạn CPU cho Redis/Tomcat/Gatekeeper), cần hạ xuống `2–4` trên Kaggle 4 vCPU.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Tách `byteme_auth_503_busy` (check `status == 503 && body.code == "AUTH_BUSY" && header["Retry-After"]`), đo riêng `p95`/`p99` của request `503` vs `200`, song song `byteme_menu_read_duration` và `dropped_iterations`.
- **Runtime:** Poll định kỳ (mỗi 1s) `/actuator/metrics/auth.bcrypt.active`, `/actuator/metrics/auth.bcrypt.rejected.503`, `tomcat.threads.busy`, `process.cpu.usage` / `mpstat`.
- **DB / Cache:** Đảm bảo không có `SELECT` người dùng nào bị giữ khóa trong lúc chạy BCrypt (`Innodb_row_lock_waits == 0` trên bảng `users`).

---

## Mục 4.2 — Rate Limiting (Chống lạm dụng + Bảo vệ `/register`)

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Fixed-Window Rate Limiting đa chiều (IP login, Email login, IP register) dùng Redis Lua Script nguyên tử (`INCR` + `EXPIRE` + `TTL`), fail-fast fallback sang `InMemoryRateLimitStore`, kết hợp Trust Boundary IP xác thực chữ ký HMAC-SHA256.
- **Bằng chứng trong code:**
  - [LoginIpFilter.java](../../src/main/java/org/example/platform/security/LoginIpFilter.java#L37-L67): Lọc cả `POST /api/auth/token` và `POST /api/auth/register`, lấy IP qua `ClientIpResolver.resolve(r)`, trả `429` (`LOGIN_RATE_LIMITED` / `REGISTER_RATE_LIMITED`, `Retry-After`, `Cache-Control: no-store`).
  - [LoginRateLimiter.java](../../src/main/java/org/example/platform/security/LoginRateLimiter.java#L88-L119): Quotas mặc định từ [application.yml](../../src/main/resources/application.yml#L60-L65): `email=10`, `ip=100`, `registerIp=30` trong `window=900s`; hash email bằng SHA-256; xuất Micrometer `auth.rate_limit.429{route, dimension}`.
  - [RedisRateLimitStore.java](../../src/main/java/org/example/platform/security/RedisRateLimitStore.java#L17-L58): Chạy `LUA_FIXED_WINDOW` nguyên tử, bắt mọi `RuntimeException` fallback sang `InMemoryRateLimitStore`.
  - [ClientIpResolver.java](../../src/main/java/org/example/platform/security/ClientIpResolver.java#L42-L105): Chỉ đọc `X-Real-Client-Ip`/`X-Forwarded-For` khi `trustForwardedHeaders=true` **và** khớp HMAC-SHA256 `X-Gateway-Signature` + `X-Gateway-Timestamp` trong biên `±60s`.
- **Nút thắt Baseline nhắm tới:** `/api/auth/register` không có rate limit (dễ bị spam tạo tài khoản + đốt CPU BCrypt); bộ đếm RAM không đồng bộ giữa nhiều node; giả mạo `X-Forwarded-For` có thể né quota IP hoặc gây đếm nhầm toàn bộ user vào 1 IP của proxy.
- **Áp lực tải cần tạo để kích hoạt:** Bắn vượt ngưỡng `> 10` lượt/email, `> 100` lượt/IP login, `> 30` lượt/IP register (kèm gửi header `X-Forwarded-For` giả mạo để test chống bypass); thử dừng Redis giữa chừng để kiểm tra fallback in-memory.

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | k6 (Black-box) | Số request bị chặn `429` (`LOGIN_RATE_LIMITED` & `REGISTER_RATE_LIMITED`) kèm `Retry-After`, độ trễ `p99` của phản hồi `429` | `/register` chuyển từ không giới hạn → chặn đúng sau `30` lượt; phản hồi `429` trả nhanh tính bằng **vài ms** (không chạm BCrypt/MySQL), `500 == 0` | Chứng minh chặn lạm dụng sớm ở cả `/token` và `/register` trước khi tốn tài nguyên nặng. |
| **Primary Proof** | DB + Runtime | Số lượt gọi `BCrypt` (`auth.bcrypt.active`) và `INSERT users` trên MySQL khi bị spam cùng IP/email | Dừng tăng ngay sau khi chạm trần quota (`10`/`30`/`100`) | Chứng minh Rate Limiter bảo vệ thực sự CPU BCrypt và bảng `users`. |
| **Mechanism** | Runtime (Micrometer) | `auth.rate_limit.429{route=login,dimension=ip}`, `{login,email}`, `{register,ip}` | Tăng khớp số `429` k6 đo được (trừ phần bị Gatekeeper chặn `EDGE_RATE_LIMITED` trước đó) | Xác nhận đúng chiều quota (IP vs email, login vs register) đang chặn. |
| **Mechanism** | Cache (Redis) | Thời gian thực thi lệnh `EVALSHA` (Lua script) và số key `byteme:rl:ip:*` / `byteme:rl:email:*` có TTL `> 0` | `EVALSHA` `< 1ms`; mọi key đều có TTL `<= 900s` (không rò rỉ key vô hạn) | Xác nhận tính nguyên tử của Lua script và cơ chế tự hết hạn key. |
| **Guardrail / Trade-off** | k6 + Runtime | Độ trễ phụ cộng thêm trên request `200` hợp lệ (HMAC verify + Redis Lua), tỷ lệ false `429` khi chạy qua proxy (nếu sai `ClientIpResolver`), `dropped_iterations`, `%iowait` | `dropped_iterations == 0`; overhead trên `200` chỉ vài ms; khi Redis tắt, fallback sang `InMemoryRateLimitStore` vẫn trả `429` (không `500`) | Phát hiện lỗi gộp chung IP proxy (khi `trust-forwarded-headers` sai) hoặc nghẽn Redis Lua. |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, chạm đúng ngưỡng `10`/`30`/`100` thì trả `429` với `Retry-After > 0` trong vài ms, giả mạo `X-Forwarded-For` không vượt qua được quota, `500 == 0` kể cả khi tắt Redis, và không có key `byteme:rl:*` nào có `TTL == -1`.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **Tất cả người dùng hợp lệ từ nhiều IP khác nhau đều nhận `429` sau 100 lượt tổng cộng:** `byteme.gateway.trust-forwarded-headers` đang tắt hoặc `GATEWAY_SHARED_SECRET` lệch khiến `ClientIpResolver` rơi về `remoteAddr` (IP container Gatekeeper).
  2. **Số lượng `429` ở Backend (`auth.rate_limit.429`) bằng `0` dù gửi `> 100` request đồng thời, thay vào đó toàn `503 AUTH_BUSY`:** Thứ tự filter trong [SecurityConfiguration.java](../../src/main/java/org/example/config/SecurityConfiguration.java#L41-L43) đặt `LoadSheddingFilter` (`16`) **trước** `LoginIpFilter`, nên burst đồng thời `> 16` sẽ bị shed `503` trước khi kịp đếm `429` (đặc biệt nếu test từ 1 IP duy nhất vượt cả Edge limit).
  3. **Redis `EVALSHA` p99 tăng vọt hoặc `byteme:rl:*` phình RAM không hết hạn:** Lỗi script Lua không set `EXPIRE` hoặc key cardinality quá cao do spam email ngẫu nhiên không có chính sách eviction Redis.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Tách `429` theo JSON `code` (`EDGE_RATE_LIMITED` vs `LOGIN_RATE_LIMITED` vs `REGISTER_RATE_LIMITED`), đo riêng `p95`/`p99` của phản hồi `429`, kiểm tra header `Retry-After` và `Cache-Control: no-store`, `dropped_iterations`.
- **Runtime:** Đọc `/actuator/metrics/auth.rate_limit.429` theo từng tag `route`/`dimension`, kiểm tra log fallback `RedisRateLimitStore`.
- **DB / Cache:** `redis-cli INFO commandstats` (`cmdstat_evalsha` / `cmdstat_eval`), `redis-cli --scan --pattern "byteme:rl:*"` kiểm tra TTL (`> 0`), và đếm `Com_insert` bảng `users`.

---

## Mục 4.3 — Load Shedding (Trả `503 AUTH_BUSY` & Bảo vệ Thực đơn)

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Admission Control / In-Flight Semaphore Load Shedding cho riêng nhóm `/api/auth/*`, tách rời hoàn toàn khỏi luồng đọc thực đơn và đặt hàng.
- **Bằng chứng trong code:**
  - [LoadSheddingFilter.java](../../src/main/java/org/example/platform/web/LoadSheddingFilter.java#L24-L116): Chỉ lọc `POST /api/auth/token` và `POST /api/auth/register` (`shouldNotFilter` bỏ qua mọi route khác như `GET /api/foods`, `POST /api/orders`); dùng `Semaphore(authMaxInFlight=16)` fail-fast `tryAcquire()`; trả `503 AUTH_BUSY` (`Retry-After: 2`, `Cache-Control: no-store`); đồng thời bắt `AuthenticationCapacityExceeded` từ tầng dưới; xuất Micrometer `auth.load_shedding.active` và `auth.load_shedding.rejected.503`.
  - [SecurityConfiguration.java](../../src/main/java/org/example/config/SecurityConfiguration.java#L38-L43): Gắn `LoadSheddingFilter` chỉ trong chain `publicAuth` (`@Order(1)`), ngay sau `InternalGatewayFilter` và trước `LoginIpFilter`.
  - [AuthErrors.java](../../src/main/java/org/example/controller/AuthErrors.java#L44-L50): Ánh xạ `AuthenticationCapacityExceeded` → `503 AUTH_BUSY` ở tầng MVC.
- **Nút thắt Baseline nhắm tới:** Khi xảy ra bão đăng nhập/đăng ký (50–200 VU đồng thời), toàn bộ Tomcat worker threads (`max=200`) bị nhồi đầy bởi request auth đang chờ parse JSON / kiểm tra Redis / DB / BCrypt → làm kẹt hàng đợi servlet của cả `GET /api/foods` và `POST /api/orders`.
- **Áp lực tải cần tạo để kích hoạt:** Bắn đột biến (spike) `> 16` request đồng thời (ví dụ 75 VU `auth_flood`) song song với `menu_read` (320 VU) và `checkout_contention` (55 VU).

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | k6 (Black-box) | `byteme_menu_read_duration` (`p95`/`p99`) và `byteme_valid_req_duration` (`p95`/`p99`) trong đỉnh spike `auth_flood` | Giữ ổn định `p95 < 500ms`, `p99 < 1.200ms`, `byteme_menu_read_ok >= 99%` thay vì trượt dây chuyền | Chứng minh Load Shedding bảo vệ thành công độ trễ và độ sẵn sàng của thực đơn & đặt hàng. |
| **Primary Proof** | k6 (Black-box) | Phân tách rõ `2xx` vs `429` vs `503 AUTH_BUSY` vs `500`/`504`, kèm `p99` của phản hồi `503` | `500`/`504 == 0`; `503 AUTH_BUSY` trả về tức thì (vài ms), `GET /api/foods` không bao giờ nhận `503` | Chứng minh hệ thống từ chối chủ động đúng nhóm endpoint thay vì treo/sập. |
| **Mechanism** | Runtime (Micrometer) | `auth.load_shedding.active` (Gauge), `auth.load_shedding.rejected.503` (Counter) đối chiếu với `auth.bcrypt.rejected.503` | `auth.load_shedding.active <= 16` mọi lúc và về `0` sau tải; `load_shedding.rejected.503` chặn tầng ngoài (`> 16`), `bcrypt.rejected.503` chặn tầng trong (`9..16`) | Xác nhận 2 lớp phòng thủ (`16` in-flight → `8` BCrypt) hoạt động đúng thứ tự, không rò rỉ permit. |
| **Mechanism** | Runtime | `tomcat.threads.busy` và `hikaricp.connections.pending` trong đỉnh bão auth | Luồng auth chiếm tối đa `16 / 200` Tomcat thread (≤ 8% thread pool), phần lớn thread còn trống cho thực đơn & checkout | Chứng minh ranh giới phân bổ tài nguyên Tomcat thread hoạt động đúng thiết kế. |
| **Guardrail / Trade-off** | k6 + Runtime | Tỷ lệ `503` trên tổng auth khi tải bình thường (dưới Knee Point), `dropped_iterations`, `%iowait` | `dropped_iterations == 0`; ở tải auth bình thường (`<= 8` concurrent) `503 == 0`; chỉ xuất hiện `503` khi vượt ngưỡng bão hòa | Tránh đặt `auth-max-in-flight` quá thấp làm từ chối sớm lưu lượng hợp lệ. |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, `auth.load_shedding.active <= 16` và trả về `0` sau khi dừng tải, `byteme_menu_read_ok >= 99%` với `p95 < 500ms` & `p99 < 1.200ms`, `0` request `GET /api/foods` hoặc `POST /api/orders` bị dính `503`, `500`/`504 == 0`.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **`tomcat.threads.busy` vẫn chạm gần `200` khi `auth_flood` lên cao dù `auth.load_shedding.active <= 16`:** Nghẽn nằm ở tầng trước `LoadSheddingFilter` (ví dụ `InternalGatewayFilter`, chậm đọc body mạng, hoặc `menu_search` chiếm hết thread).
  2. **Xuất hiện `503 AUTH_BUSY` trên `GET /api/foods` hoặc `auth.load_shedding.active` không về `0`:** Sai phạm vi `shouldNotFilter` / `securityMatcher` hoặc rò rỉ permit khi exception ngoài dự kiến.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Dùng sẵn bộ counter trong [k6-mixed-load.js](../../kaggle/script/k6-mixed-load.js#L28-L44): `byteme_auth_503_busy`, `byteme_auth_429_limited`, `byteme_auth_2xx`, `byteme_unexpected_5xx`, `byteme_menu_read_duration`, `dropped_iterations`.
- **Runtime:** Poll `/actuator/metrics/auth.load_shedding.{active,rejected.503}`, `auth.bcrypt.{active,rejected.503}`, `tomcat.threads.busy`, `tomcat.threads.current`.
- **DB / Cache:** Theo dõi `hikaricp.connections.active` để xác nhận request auth bị shed không bao giờ mượn kết nối DB/Redis.

---

## Mục 5.1 — Tách Container `byteme-gatekeeper` & Cô lập Mạng trong `compose.yaml`

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Gatekeeper Pattern (tách biên không nắm bí mật lõi) kết hợp Network Segmentation (`public-net` vs `internal-net` với `internal: true`) và Non-blocking Reactive Edge Proxy (Spring Cloud Gateway WebFlux / Netty) đứng trước Blocking Backend (Tomcat).
- **Bằng chứng trong code:**
  - [compose.yaml](../../compose.yaml#L1-L92): 4 service (`mysql`, `redis`, `byteme-backend`, `byteme-gatekeeper`); chỉ `byteme-gatekeeper` gắn cả `public-net` + `internal-net` và expose `127.0.0.1:8080:8080`; 3 service còn lại cô lập trong `internal-net` (`internal: true`, không expose port host). `byteme-gatekeeper` chỉ mount `public.pem:ro`, **không** có `private.pem` hay `DB_*`.
  - [gatekeeper/pom.xml](../../gatekeeper/pom.xml#L33-L44): Chạy trên `spring-cloud-starter-gateway-server-webflux` (Netty non-blocking) + `spring-boot-starter-data-redis-reactive`.
  - [gatekeeper/application.yml](../../gatekeeper/src/main/resources/application.yml#L18-L26): `connect-timeout: 2000ms`, `response-timeout: 5s`, 1 route pass-through tới `BACKEND_URI`.
- **Nút thắt Baseline nhắm tới:** Phase 1 chỉ có 1 container `backend` vừa đón trực tiếp lưu lượng Internet/k6 vừa giữ `DB_PASSWORD` và `private.pem`; đồng thời việc thêm 1 network hop + 1 JVM proxy (Netty → Tomcat) tạo ra **chi phí trễ và tài nguyên biên** cần đo định lượng để chứng minh Gatekeeper không trở thành nút thắt mới.
- **Áp lực tải cần tạo để kích hoạt:** So sánh trực tiếp cùng tải `k6-mixed-load.js` (50 → 200 → 500 VU) đi qua `byteme-gatekeeper:8080` vs đo trực tiếp `byteme-backend` (tắt `enforce-internal-auth` ở lượt đối chứng), kèm kiểm tra cô lập mạng/bypass trực tiếp vào `byteme-backend`/`mysql`.

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | Bảo mật / Mạng | Kết quả truy cập trực tiếp `byteme-backend` / `mysql` / `redis` từ ngoài & kiểm tra biến môi trường/file trong container `byteme-gatekeeper` | `0` port DB/Redis/Backend mở ra host; bypass bị từ chối `403 FORBIDDEN` (`InternalGatewayFilter`); `0` bí mật `DB_*`/`private.pem` trong Gatekeeper | Chứng minh mục tiêu cô lập bề mặt tấn công đạt được tuyệt đối. |
| **Primary Proof** | k6 (Black-box) | Chi phí độ trễ thêm của hop Gatekeeper: `Δp95`, `Δp99` (`http_req_duration` qua Gatekeeper trừ trực tiếp Backend) và **Knee Point** toàn hệ thống | Overhead biên nhỏ (`Δp95` chỉ vài ms–chục ms), toàn luồng vẫn đạt `p95 < 500ms`, `p99 < 1.200ms`, `502`/`504 == 0` | Chứng minh tách container không phá vỡ SLO độ trễ đuôi hay hạ thấp Knee Point. |
| **Mechanism** | Runtime (Netty vs Tomcat) | `reactor.netty.http.client.connections.{active,pending}`, `jvm.memory.used` & CPU `%usr` tách riêng 2 tiến trình `gatekeeper` và `backend` | `reactor.netty` connection pool tái sử dụng ổn định (`pending ~ 0`), `gatekeeper` dùng ít RAM/CPU hơn `backend` nhờ event loop non-blocking | Xác nhận kiến trúc proxy WebFlux chuyển tiếp hiệu quả không nghẽn socket/connection. |
| **Guardrail / Trade-off** | k6 + Runtime | Lỗi `502 Bad Gateway` / `504 Gateway Timeout` (khi backend vượt `response-timeout: 5s`), tổng CPU `%usr` + `%sys` (tăng context switch khi thêm 1 JVM trên cùng host 4 vCPU), `dropped_iterations`, `%iowait` | `dropped_iterations == 0`; `502`/`504 == 0`; `%sys` không tăng đột biến do network loopback/container bridge | Phát hiện đánh đổi lớn nhất: thêm 1 JVM + 1 hop TCP trên cùng 4 vCPU có thể chiếm CPU/RAM và gây `504` sớm hơn timeout mặc định của Tomcat. |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, cô lập mạng và kiểm tra `0` bí mật lõi ở Gatekeeper đạt 100%, `502`/`504 == 0`, overhead `Δp99` của Gatekeeper nằm trong ngân sách để toàn hệ thống đạt `p95 < 500ms` & `p99 < 1.200ms`, `reactor.netty` không bị cạn connection pool.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **Phát sinh `502`/`504` ở k6 trong khi Backend không có `500`:** `reactor.netty` cạn connection pool / hết ephemeral port hoặc `response-timeout: 5s` bị kích hoạt do backend chậm ở `checkout`/`search`.
  2. **Cùng mức tải 500 VU nhưng Knee Point tụt mạnh và `%sys` + CPU của `gatekeeper` chiếm `> 40%` tổng 4 vCPU:** Hop proxy Netty (cộng thêm chi phí filter) đang cạnh tranh CPU trực tiếp với Backend & MySQL trên cùng máy.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Tách `502`/`504` (lỗi kết nối biên) khỏi `500` (lỗi ứng dụng), đo `http_req_waiting`, `http_req_connecting`, `p95`/`p99`/`p99.9`, `dropped_iterations`.
- **Runtime:** Thu thập `docker stats` hoặc `pidstat -u -r -p <gk_pid>,<be_pid> 1` tách CPU `%usr`/`%sys` & RSS giữa `gatekeeper` và `backend`; bật tạm `metrics` trên môi trường đo nội bộ để xem `reactor.netty.*` và `jvm.gc.pause` của Gatekeeper (chỉ mở `health` ở production).
- **DB / Cache:** Xác nhận từ container `byteme-gatekeeper` không kết nối được `mysql:3306` hoặc không có `DB_PASSWORD`, chỉ có kết nối tới `redis:6379`.

---

## Mục 5.2 — Chuỗi Kiểm soát Biên của Gatekeeper

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Chuỗi 5 `GlobalFilter` tuần tự theo `Ordered` tại WebFlux Edge (`Sanitize → Body Limit → Edge Rate Limit → Edge JWT RS256 → HMAC Trusted Forwarding`) + `InternalGatewayFilter` tại Backend chống bypass, **0 edge retry**.
- **Bằng chứng trong code:**
  - `ORDER = -500` [HeaderSanitizationFilter.java](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/HeaderSanitizationFilter.java#L17-L46): Strip 6 header nội bộ/forwarding giả mạo, sinh `UUID` `X-Correlation-Id`.
  - `ORDER = -400` [RequestBodySizeLimitFilter.java](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/RequestBodySizeLimitFilter.java#L23-L91): Chặn `> 1 MB` (`413 PAYLOAD_TOO_LARGE`) cho cả `Content-Length` và chunked stream; mọi request `POST`/`PUT`/`PATCH` đều bị buffer toàn bộ body vào `ByteArrayOutputStream` trong JVM Heap rồi bọc lại `ServerHttpRequestDecorator`.
  - `ORDER = -300` [EdgeRateLimitFilter.java](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeRateLimitFilter.java#L18-L83) + [RedisEdgeRateLimitStore.java](../../gatekeeper/src/main/java/org/example/gatekeeper/ratelimit/RedisEdgeRateLimitStore.java#L19-L55): Chặn IP (`429 EDGE_RATE_LIMITED`) cho `/api/auth/token` (`120/900s`), `/api/auth/register` (`40/900s`), `/api/foods/search` (`120/60s`) bằng Reactive Redis Lua `INCR`/`PEXPIRE`/`PTTL`, timeout `200ms` fallback in-memory.
  - `ORDER = -200` [EdgeJwtVerificationFilter.java](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeJwtVerificationFilter.java#L17-L89) + [PublicKeyJwtVerifier.java](../../gatekeeper/src/main/java/org/example/gatekeeper/security/PublicKeyJwtVerifier.java#L52-L102): Verify RS256 bằng `public.pem`, kiểm tra `iss`/`aud`/`exp`/`role`, từ chối sớm `401 UNAUTHENTICATED` **trước** khi chạm Backend *(các request JWT hợp lệ sau đó sẽ được Backend verify RS256 lần thứ 2 trong `SecurityConfiguration.protectedApi`)*.
  - `ORDER = -100` [TrustedForwardingFilter.java](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/TrustedForwardingFilter.java#L16-L53) + [InternalGatewayFilter.java](../../src/main/java/org/example/platform/security/InternalGatewayFilter.java#L17-L50): Ký HMAC-SHA256 `timestamp:method:path:clientIp` tại Gatekeeper và kiểm tra bắt buộc trên mọi đường dẫn tại Backend (`403 FORBIDDEN` nếu bypass).
- **Nút thắt Baseline nhắm tới:** Token JWT rác (`401`), payload khổng lồ (`413`), spam `/api/foods/search` (`429`) và spam auth đều đi thẳng vào `byteme-backend`, chiếm Tomcat thread và chạm DB/BCrypt ở Backend.
- **Áp lực tải cần tạo để kích hoạt:** Tạo tải rác/tấn công biên hỗn hợp: flood JWT giả/hết hạn vào `/api/orders` & `/api/cart`, flood payload `> 1 MB` (cả chunked), flood `GET /api/foods/search`, kèm tải hợp lệ `menu_read` & `checkout_contention` chạy song song.

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline → Optimized) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | k6 (Black-box) | Độ trễ `p95`/`p99` của luồng hợp lệ (`menu_read`, `checkout`) **khi có bão request rác** (`401` JWT giả, `413` body lớn, `429` spam search) | Luồng hợp lệ giữ `p95 < 500ms`, `p99 < 1.200ms`; nhóm rác nhận `401`/`413`/`429` nhanh trong vài ms, `500`/`504 == 0` | Chứng minh chuỗi filter biên cắt gọn lưu lượng độc hại mà không làm chậm người dùng thật. |
| **Primary Proof** | Runtime (Backend) | Lưu lượng request thực tế chạm tới `byteme-backend` (`http.server.requests` tại Backend) trong đợt flood rác | Số request rác (`401` token sai, `413`, `429 EDGE_RATE_LIMITED`) chạm Backend **`== 0`** | Chứng minh cắt sớm 100% tại biên, không tốn 1 Tomcat thread hay 1 DB query nào ở Backend. |
| **Mechanism** | k6 + Gatekeeper | Phân rã mã trả về tại biên: `401 UNAUTHENTICATED`, `413 PAYLOAD_TOO_LARGE`, `429 EDGE_RATE_LIMITED` (kèm `Retry-After`) và `X-Correlation-Id` trên mọi phản hồi | Mỗi nhóm lỗi trả đúng mã HTTP + JSON `code`; header giả `X-Gateway-Signature`/`X-Forwarded-For` bị strip 100% | Xác nhận cả 5 `GlobalFilter` thực thi đúng thứ tự `-500 → -100`. |
| **Mechanism** | Cache (Redis) | Thời gian `EVALSHA` cho `byteme:rl:ip:edge-*` trên `RedisEdgeRateLimitStore` và tần suất kích hoạt timeout `200ms` fallback | `EVALSHA < 1ms`; fallback chỉ kích hoạt khi cố tình tắt Redis (không phát sinh `500`) | Xác nhận reactive edge rate limit không làm block Netty event loop. |
| **Guardrail / Trade-off** | Runtime (Gatekeeper + Backend) | **Heap & `GC Pause (STW)` của Gatekeeper** (do `RequestBodySizeLimitFilter` buffer body `POST`/`PUT` vào `ByteArrayOutputStream`); **CPU `%usr` của Gatekeeper & Backend** (do verify RS256 2 lần + HMAC 2 lần trên mỗi request có auth); `dropped_iterations`, `%iowait` | `dropped_iterations == 0`; Heap Gatekeeper không phình/OOM khi nhiều `POST` gần 1MB đồng thời; CPU verify RS256 trên Netty event loop không làm tăng `p99.9` của `GET /api/foods` | Phơi bày 2 đánh đổi thực tế từ code: (1) buffering body trên RAM ở Gatekeeper, (2) double RS256 verify + double HMAC trên đường có auth. |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN giải pháp:** `dropped_iterations == 0`, 100% request `401` token rác / `413` body > 1MB / `429 EDGE_RATE_LIMITED` bị chặn ngay tại Gatekeeper (`0` chạm Backend), `500`/`502`/`504 == 0`, luồng hợp lệ đạt `p95 < 500ms` & `p99 < 1.200ms`, và Heap/GC của Gatekeeper ổn định dưới tải `POST` lớn.
- **Dấu hiệu BÁC BỎ / CẤU HÌNH SAI:**
  1. **Trong đợt flood JWT rác `401`, CPU `%usr` Gatekeeper chạm `95–100%` và kéo `GET /api/foods p99` (public route) tăng vọt:** `PublicKeyJwtVerifier.verify(token)` chạy tính toán RSA đồng bộ ngay trên Netty event loop thread, làm tắc nghẽn event loop của cả route không cần JWT.
  2. **Nhiều request `POST` body 500KB–1MB đồng thời khiến Gatekeeper xuất hiện `GC Pause (STW)` dài hoặc `OutOfMemoryError`:** `RequestBodySizeLimitFilter` nhân bản mảng byte (`ByteArrayOutputStream` + `toByteArray()`) trong Heap cho từng request đang bay.
  3. **Request hợp lệ bị trả `403 FORBIDDEN` từ `InternalGatewayFilter`:** Lệch đồng hồ `> 60s` (`signature-max-skew-seconds`), khác `GATEWAY_SHARED_SECRET`, hoặc lệch chuẩn hóa `rawPath` vs `servletPath` giữa Gatekeeper và Backend.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Thêm kịch bản/nhóm tách biệt cho `401` (token rác), `413` (payload > 1MB), `429 EDGE_RATE_LIMITED` (`/api/foods/search`), so sánh `p95`/`p99` luồng `menu_read`/`checkout` trước và trong khi tiêm tải rác; luôn kiểm tra `dropped_iterations == 0`.
- **Runtime:** Đo `http.server.requests` tại Backend (xác nhận `== 0` cho tải rác bị biên chặn); đo `pidstat` (`%usr`, `%sys`, RSS) và `jstat -gcutil` trên cả 2 JVM (`gatekeeper` và `backend`).
- **DB / Cache:** `redis-cli INFO commandstats` cho `byteme:rl:ip:edge-*`; MySQL `Com_select` cho `/api/foods/search` phải chạm trần theo `search-ip-limit=120/60s`.

---

## Mục 5.3 — Đồng bộ Triển khai Docker Compose và Kaggle CPU

### 1. Nhận diện Kỹ thuật từ Mã nguồn
- **Thuật toán / Design Pattern:** Parity Environment / Co-located Multi-Process Topology — mô phỏng kiến trúc 4 thành phần của Docker Compose (`mysql`, `redis`, `byteme-backend`, `byteme-gatekeeper`) thành 4 tiến trình song song trên 1 máy Kaggle CPU (4 vCPU / 30 GB RAM) cùng chạy chung với `k6` (load generator).
- **Bằng chứng trong code:**
  - [compose.yaml](../../compose.yaml#L1-L92): Đã đồng bộ đủ 4 container (`mysql:8.4`, `redis:7-alpine`, `byteme-backend`, `byteme-gatekeeper`).
  - [k6-mixed-load.js](../../kaggle/script/k6-mixed-load.js#L81-L142): Đã sẵn sàng chạy 4 scenario `menu_read` (320 VU) + `menu_search` (50 VU) + `checkout_contention` (55 VU) + `auth_flood` (75 VU) = tổng 500 VU với `0` HTTP retry.
  - **Khoảng trống thực tế phát hiện trong code:** [byteme_kaggle_benchmark.ipynb](../../kaggle/script/byteme_kaggle_benchmark.ipynb#L25-L180) và [kaggle/script/README.md](../../kaggle/script/README.md#L7-L10) **hiện vẫn là bản Phase 1** (chỉ cài `openjdk-21-jdk mysql-server`, chưa cài `redis-server`, chưa khởi chạy `gatekeeper.jar` trên `:8080` → `application.jar` trên `:8081`, và chưa gọi `k6-mixed-load.js`; dataset hiện mới mô tả 3 file thay vì 4 file). Do đó, khi hoàn tất đồng bộ `T4.5`/`T4.6`, **phép đo đồng vị (co-location) 5 tiến trình (`k6` + `gatekeeper.jar` + `application.jar` + `mysql` + `redis-server`) trên đúng 4 vCPU** là rủi ro sai số môi trường lớn nhất cần đo kiểm soát.
- **Nút thắt Baseline nhắm tới:** Nguy cơ sai lệch cấu hình/topology giữa môi trường phát triển (`compose.yaml`) và môi trường benchmark (`Kaggle CPU`), hoặc tranh chấp CPU giữa bộ phát tải `k6` với 4 tiến trình SUT trên cùng 4 vCPU làm méo mó kết quả đo.
- **Áp lực tải cần tạo để kích hoạt:** Chạy full profile `50 → 200 → 500 VUs` của `k6-mixed-load.js` bắn vào `gatekeeper.jar:8080` → `application.jar:8081` → `mysql:3306` + `redis-server:6379` trên Kaggle CPU (4 vCPU, 30 GB RAM), đồng thời giám sát tài nguyên từng tiến trình.

### 2. Ma trận Thông số cần Thu thập & Phân tích

| Vai trò | Tầng | Thông số cụ thể | Kỳ vọng Delta (Baseline Phase 1 → Phase 2 Kaggle) | Ý nghĩa chứng minh lựa chọn |
| :--- | :--- | :--- | :--- | :--- |
| **Primary Proof** | k6 (Black-box) | `byteme_valid_req_duration` & `byteme_menu_read_duration` (`p95`, `p99`), throughput (`http_reqs`/RPS) & Knee Point trên cùng cấu hình Kaggle 4 vCPU / 30 GB RAM | `p95`: `8,56s` → **`< 500ms`**; `p99`: `10,02s` → **`< 1.200ms`**; throughput vượt mốc `~99 RPS` Baseline | Chứng minh tổng hợp toàn bộ Phase 2 thắng Baseline Phase 1 trên cùng phần cứng Kaggle. |
| **Primary Proof** | k6 (Black-box) | Bảng phân tách trạng thái chuẩn hóa (`2xx` / `409` / `429` / `503 AUTH_BUSY` / `5xx`) | `byteme_unexpected_5xx == 0`; `byteme_menu_read_ok >= 99%`; không gộp `429`/`503`/`409` thành lỗi sập hệ thống | Đảm bảo so sánh công bằng và trung thực giữa các cơ chế bảo vệ và lỗi thật. |
| **Mechanism** | Topology / Parity | Kiểm tra khởi động đúng 4 tiến trình (`gatekeeper:8080`, `backend:8081` bật `enforce-internal-auth=true`, `redis:6379`, `mysql:3306`), kết quả kiểm chứng `byteme.menu.cache` (hit > 0) và `403` khi gọi thẳng `:8081` | `100%` request k6 đi qua `:8080`, gọi thẳng `:8081` trả `403 FORBIDDEN`, Redis nhận ops từ cả cache & rate limit | Xác nhận môi trường Kaggle phản ánh đúng kiến trúc Docker Compose 4 container (không vô tình tắt cache/gatekeeper). |
| **Guardrail / Trade-off** | k6 + Runtime (Co-location Validity) | **`dropped_iterations` (k6)**, **CPU `%usr` của tiến trình `k6`**, **`%iowait` toàn máy**, phân bổ CPU/RAM cho cả 5 tiến trình (`k6`, `gatekeeper`, `backend`, `mysql`, `redis`) | **`dropped_iterations == 0`**; `%iowait < 5–10%`; tiến trình `k6` không bị đói CPU; tổng RSS của 2 JVM (`-Xmx`) + MySQL + Redis nằm gọn trong `30 GB RAM` (không swap) | Bắt buộc để chứng minh kết quả đo hợp lệ, không bị lỗi nghẽn bộ phát tải `k6` hay tranh chấp tài nguyên nền trên Kaggle 4 vCPU. |

### 3. Tổ hợp Chẩn đoán Quyết định (Chấp nhận vs Bác bỏ)
- **Điều kiện CHẤP NHẬN kết quả benchmark:** **`dropped_iterations == 0`**, `%iowait` thấp (không nghẽn đĩa ảo Kaggle), không có swap/OOM, cả 4 tiến trình SUT hoạt động đúng cờ parity (`BYTEME_CACHE_ENABLED=true`, `BYTEME_RATE_LIMIT_REDIS_ENABLED=true`, `BYTEME_GATEWAY_ENFORCE_INTERNAL_AUTH=true`), `byteme_menu_read_duration` và `byteme_valid_req_duration` đạt `p95 < 500ms` & `p99 < 1.200ms`, `byteme_unexpected_5xx == 0`, và đối soát DB cuối buổi có `0` sai lệch tồn kho.
- **Dấu hiệu BÁC BỎ / PHÉP ĐO VÔ HIỆU:**
  1. **`dropped_iterations > 0` hoặc `k6` chiếm CPU cao trong khi toàn máy 4 vCPU đạt 100%:** Phép đo **vô hiệu** do hiện tượng *Coordinated Omission* / nghẽn bộ phát tải (5 tiến trình chen nhau trên 4 vCPU); cần hạ `-Xmx`/threads hoặc điều chỉnh phân bổ VU / `AUTH_BCRYPT_MAX_CONCURRENT` thay vì tin vào con số `p99` bị sai lệch.
  2. **`%iowait` tăng vọt (`> 20%`) kèm MySQL `fsync` chậm (do đĩa ephemeral Kaggle) dù CPU `%usr` thấp:** Độ trễ đuôi đang phản ánh nghẽn đĩa hạ tầng chứ không phải thuật toán ứng dụng; cần tách riêng nguyên nhân hạ tầng trong báo cáo.
  3. **`byteme.menu.cache` không tồn tại hoặc `http_reqs` tăng nhưng `gatekeeper.log` trống:** Notebook vẫn đang chạy bản Phase 1 (`application.jar` chiếm `:8080`, `BYTEME_CACHE_ENABLED=false`) chưa đồng bộ với `T4.5`.

### 4. Gợi ý Thu thập Tối thiểu (Instrumentation Checklist)
- **k6:** Chạy [k6-mixed-load.js](../../kaggle/script/k6-mixed-load.js) với `-e PROFILE=full -e WRITE_REPORT=true`; bắt buộc in và kiểm tra `dropped_iterations` (nếu đổi sang arrival-rate executor) + `vus_max` + `iteration_duration` + phân tách đầy đủ `2xx`/`409`/`429`/`503`/`500`/`502`/`504`.
- **Runtime (Python orchestrator trên Kaggle):** Chạy nền `pidstat -u -r -p <k6>,<gk>,<be>,<mysqld>,<redis> 1` + `vmstat 1` (theo dõi `wa` = `%iowait`, `si`/`so` = swap) song song lúc k6 chạy; chụp snapshot `/actuator/metrics/*` (qua Gatekeeper với token `ADMIN`) ngay trước và sau khi chạy k6.
- **DB / Cache:** Chụp snapshot trước/sau bài test: `SHOW GLOBAL STATUS` (`Com_select`, `Innodb_row_lock_waits`, `Innodb_deadlocks`), `redis-cli INFO stats` (`keyspace_hits`, `keyspace_misses`, `evicted_keys`), và chạy truy vấn SQL hậu kiểm tồn kho `foods` vs `order_items`.

---

## Tóm tắt Nhanh: 4 Điểm Nóng Phát hiện trực tiếp từ Code cần lưu ý khi dựng Bài đo Phase 2

1. **Chưa đồng bộ Kaggle Notebook (`Mục 5.3`):** [byteme_kaggle_benchmark.ipynb](../../kaggle/script/byteme_kaggle_benchmark.ipynb) hiện vẫn là bản Phase 1 (chưa có `redis-server`, chưa có `gatekeeper.jar`, chưa chạy `k6-mixed-load.js`). Cần hoàn tất `T4.5` trước khi chạy đo đối chứng Phase 2.
2. **Tương tác `LoadSheddingFilter` (16) → `LoginIpFilter` → `BulkheadPasswordHasher` (8) (`Mục 4.1–4.3`):** Do `LoadSheddingFilter` đứng **trước** `LoginIpFilter` trong [SecurityConfiguration.java](../../src/main/java/org/example/config/SecurityConfiguration.java#L41-L43), burst đồng thời `> 16` sẽ tạo `503 AUTH_BUSY` trước khi chạm `429`. Ngoài ra, trên Kaggle **4 vCPU**, cần theo dõi xem `AUTH_BCRYPT_MAX_CONCURRENT=8` có đẩy `%usr` chạm 100% làm ảnh hưởng `menu_read` không.
3. **Mini-stampede trên `byteme:menu:stock:all` (`Mục 3.1`):** Mỗi `OrderService.create`/`cancel` bắn `StockChangedEvent` xóa `stock:all` (TTL `3s`) mà không có singleflight lock → bắt buộc tách riêng metric `byteme.menu.cache{kind=stock_all}` khỏi `kind=meta_list` để kiểm chứng xem `findActiveStock()` có bị dội xuống MySQL khi `checkout_contention` chạy song song với `menu_read` hay không.
4. **Phân tách lỗi `GlobalErrors` & Heap Buffer `RequestBodySizeLimitFilter` (`Mục 2.3`, `5.2`):** [GlobalErrors.java](../../src/main/java/org/example/common/GlobalErrors.java#L87-L222) đã chia tách đủ 409 (`DB_DEADLOCK`, `CONCURRENT_UPDATE`, `CONFLICT`) và 503 (`DB_LOCK_TIMEOUT`, `DB_QUERY_TIMEOUT`, `DB_POOL_EXHAUSTED`, `DB_TRANSIENT_FAILURE`, giữ `500 INTERNAL_ERROR` cho bug thật); cần đồng bộ lớp phân loại này sang nhánh Phase 1 theo [exception.md](./exception.md) để lấy bằng chứng đối chứng công bằng, đồng thời vẫn theo dõi Heap/GC của Gatekeeper khi buffer body `POST`/`PUT` trong [RequestBodySizeLimitFilter.java](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/RequestBodySizeLimitFilter.java#L52-L89).
