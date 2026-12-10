# Kế hoạch Triển khai Phase 2 — Dự án ByteMe (`org.example`, Nhóm 4 Thành viên)

> [← Quay lại README chính](../README.md) | [Xem Codebase Log](./logs/codebase-log.md) | [Xem Workload Checklist](./logs/workload-checklist.md) | [Nghiên cứu Design Patterns](./design-pattern-research.md) | [Baseline k6 Phase 1](../kaggle/results/phase1-baseline/README.md)

## Mục lục

- [Phần 1: Tổng quan Phase 2 & Mốc Baseline k6 Phase 1](#phần-1-tổng-quan-phase-2--mốc-baseline-k6-phase-1)
- [Phần 2: Mục 2 — Đặt hàng đúng khi đông người](#phần-2-mục-2--đặt-hàng-đúng-khi-đông-người)
- [Phần 3: Mục 3 — Thực đơn tải nhanh hơn (Cache-Aside & Logical CQRS)](#phần-3-mục-3--thực-đơn-tải-nhanh-hơn-cache-aside--logical-cqrs)
- [Phần 4: Mục 4 — Đăng nhập không làm chậm cả web (Bulkhead, Rate Limiting & Load Shedding)](#phần-4-mục-4--đăng-nhập-không-làm-chậm-cả-web-bulkhead-rate-limiting--load-shedding)
- [Phần 5: Mục 5 — Bảo vệ Server với Gatekeeper Pattern (Container Riêng)](#phần-5-mục-5--bảo-vệ-server-với-gatekeeper-pattern-container-riêng)
- [Phần 6: Giao ước Kỹ thuật Dùng chung (Shared Contracts & Luật ArchUnit)](#phần-6-giao-ước-kỹ-thuật-dùng-chung-shared-contracts--luật-archunit)
- [Phần 7: Kế hoạch Phân công Nhóm 4 Thành viên & Lộ trình 5 Tuần (5 Giai đoạn)](#phần-7-kế-hoạch-phân-công-nhóm-4-thành-viên--lộ-trình-5-tuần-5-giai-đoạn)
- [Phần 8: Kế hoạch Kiểm chứng Trước/Sau trên Kaggle CPU (k6) & Quản trị Rủi ro](#phần-8-kế-hoạch-kiểm-chứng-trướcsau-trên-kaggle-cpu-k6--quản-trị-rủi-ro)

---

## Phần 1: Tổng quan Phase 2 & Mốc Baseline k6 Phase 1

### 1.1. Phân tích hiện trạng & khoảng trống từ Phase 1

Dự án **ByteMe** (`org.example:byteme`, Spring Boot `3.5.16`, Java `21`, MySQL `8.4`, JWT `RS256`, 18 Use Cases `UC01`–`UC18`) ở Phase 1 (baseline commit `be5eb8a`) mới giải quyết nghiệp vụ tuần tự và đạt các mốc đo tải sau trên Kaggle CPU (4 vCPU, 30 GB RAM, k6 50→200→500 VUs):

- **Baseline k6 Phase 1 (`kaggle/results/phase1-baseline/README.md`):** `18.029 requests`, `0%` lỗi, throughput trung bình `~99 RPS` (đỉnh `162 RPS`), `P50 = 1,16 s`, **`P95 = 8,56 s`** (vượt ngưỡng `< 500 ms`), **`P99 = 10,02 s`** (vượt ngưỡng `< 1.200 ms`).

Đối chiếu trực tiếp với [docs/design-pattern-research.md](./design-pattern-research.md), Phase 2 cần giải quyết dứt điểm 4 bài toán chất lượng (Mục 2–5):

| Mục tiêu Phase 2 | Hiện trạng trong mã nguồn (`be5eb8a`) | Vấn đề khi tải cao / đồng thời | Giải pháp mục tiêu Phase 2 |
| :--- | :--- | :--- | :--- |
| **Mục 2: Đặt hàng đúng khi đông người** | `FoodService.reserveStock` đọc `findById` không khóa; `OrderService.create` duyệt map giỏ chưa sort `foodId`; chưa có `Idempotency-Key` | Lost update bán vượt tồn kho; deadlock khi mua ngược thứ tự; hủy/checkout đúp hoàn kho hoặc tạo 2 đơn | **Pessimistic Locking** + **Lock Ordering** + **Unit of Work/Transaction** + **Idempotency Key** + **Azure Retry** (xác minh tính đúng & độ bền, không đối chiếu Optimistic/Atomic Conditional) |
| **Mục 3: Thực đơn tải nhanh hơn** | `FoodController` → `FoodService` → `FoodRepository.findActive/searchActive` truy vấn thẳng MySQL mỗi lượt; chưa có cache hay composite index | `P95 = 8,56s`; đọc lặp liên tục danh mục & chi tiết món tạo áp lực không cần thiết lên DB | **Cache-Aside** (TTL + jitter + evict `AFTER_COMMIT`) + **Logical CQRS** (`MenuQueryService` giữ sạch `ArchitectureTest`) + **Composite Index MySQL** (`EXPLAIN ANALYZE`) |
| **Mục 4: Đăng nhập không làm chậm cả web** | `LoginIpFilter` + `LoginRateLimiter` chỉ chặn `/api/auth/token` trong RAM một node; `/api/auth/register` chưa giới hạn; chưa có bulkhead quanh `BCryptPasswordHasher` | Flood đăng nhập/đăng ký tốn CPU BCrypt làm chậm lan sang luồng đọc thực đơn và checkout | **Bulkhead** cài bằng **Decorator GoF (`BulkheadPasswordHasher` + `Semaphore`)** + mở rộng **Rate Limiting** (`/register` + Redis shared quota) + **Load Shedding** (`503 AUTH_BUSY`) |
| **Mục 5: Bảo vệ server** | `compose.yaml` chỉ có `mysql` + `backend`; `SecurityConfiguration` nằm chung JVM với `DB_PASSWORD` và `.local/private.pem` | Bề mặt tấn công trực diện vào service nắm giữ DB credentials và JWT private key | Tách container **`byteme-gatekeeper`** (Spring Cloud Gateway) ở `public-net`; cô lập `byteme-backend`, `mysql`, `redis` trong `internal-net`; Gatekeeper **chỉ giữ `public.pem`** |

### 1.2. Kiến trúc Đích ByteMe Phase 2

```mermaid
flowchart LR
    C["Client / k6"] --> GK["byteme-gatekeeper (Spring Cloud Gateway - public-net :8080)"]
    GK -->|"Verify JWT (public.pem), Body Limit, Edge IP Quota, Signed Headers"| APP["byteme-backend (Spring Boot 3.5.16 - internal-net)"]
    GK -.->|"Shared Edge Quota"| RD["byteme-redis (Redis 7 - internal-net)"]
    APP -->|"Auth Bulkhead (BulkheadPasswordHasher + Semaphore)"| AUTH["BCryptPasswordHasher & RS256 (private.pem)"]
    APP -->|"Command Side (Pessimistic Lock, Lock Ordering, Idempotency)"| DB["byteme-mysql (MySQL 8.4 - internal-net)"]
    APP -->|"Query Side (Cache-Aside MenuQueryService + AFTER_COMMIT Evict)"| RD
    APP -->|"Query Side (Composite Indexes)"| DB
```

---

## Phần 2: Mục 2 — Đặt hàng đúng khi đông người

Mục 2 triển khai đầy đủ toàn bộ các kỹ thuật trong Phần 2 của [docs/design-pattern-research.md](./design-pattern-research.md) để bảo vệ các bất biến: không bán vượt tồn kho, một lần hủy chỉ hoàn kho một lần, giỏ không bị checkout hai lần, cập nhật giỏ không mất khi checkout, admin sửa món không ghi đè tồn kho, và snapshot `food_name`/`unit_price` nhất quán.

### 2.1. Pessimistic Locking (Hướng chính cho tính đúng đắn)

- **Nguyên tắc kiến trúc (`ArchitectureTest`):** Các annotation `@Lock(LockModeType.PESSIMISTIC_WRITE)` và `SELECT ... FOR UPDATE` **chỉ đặt trong gói `org.example.repository`**, không để `service` import `jakarta.persistence` hay `org.springframework.data`.
- **Bao phủ toàn bộ 5 đường ghi đồng thời:**
  1. `CartRepository.findByUserIdForUpdate(Long userId)`: khóa hàng `carts` ngay khi thêm/sửa/xóa món trong giỏ (`CartService`) và khi bắt đầu checkout (`OrderService.create`). Khi khách chưa có giỏ, khóa hàng `users` tương ứng hoặc dùng `UNIQUE(user_id)` + retry transaction mới để tránh race tạo 2 giỏ.
  2. `FoodRepository.findByIdForUpdate(Long id)` / `findAllByIdInForUpdateOrderByIdAsc(List<Long> ids)`: khóa dòng `foods` trước khi trừ kho (`reserveStock`), hoàn kho (`releaseStock`), và **kể cả đường ghi Admin** (`FoodService.updateFood`, `deleteFood`) để tránh admin ghi đè mất lượt trừ kho vừa xảy ra.
  3. `OrderRepository.findByIdForUpdate(Long id)`: khóa hàng `orders` trước khi kiểm tra trạng thái hợp lệ trong `cancel`, `confirm`, `updateStatus` — chặn tuyệt đối tình huống hai request cùng hủy một đơn dẫn đến hoàn kho 2 lần.

### 2.2. Lock Ordering (Chống Deadlock)

- Áp dụng quy ước thứ tự khóa thống nhất trên toàn bộ hệ thống:
  **`Idempotency (nếu có) → User (khi tạo giỏ) → Cart → Order (đã tồn tại) → Food theo id tăng dần`**
- Trước khi gọi `reserveStock` khi tạo đơn hoặc `releaseStock` khi hủy đơn, toàn bộ danh sách `foodId` được lọc trùng và sắp xếp tăng dần (`distinct().sorted()`).
- **Lưu ý InnoDB FK:** Khóa ghi (`X-lock`) các hàng `foods` phải được lấy **trước** khi insert `order_items` có khóa ngoại trỏ sang `foods`, tránh hai transaction giữ `S-lock` rồi cùng nâng cấp lên `X-lock` gây deadlock.

### 2.3. Unit of Work & Transaction Boundary

- Giữ nguyên ranh giới `@Transactional` ở điểm vào ngoài cùng của `OrderService` (`create`, `cancel`, `confirm`, `updateStatus`).
- **Tuyệt đối không dùng `REQUIRES_NEW`** cho `reserveStock` hay `clearCart` (phá vỡ tính nguyên tử All-or-Nothing).
- Khi xảy ra deadlock hoặc lock wait timeout (`PessimisticLockingFailureException` / SQL transient error), bọc cơ chế **retry hữu hạn** ở **bên ngoài** transaction đã rollback qua `TransientRetryExecutor` (chi tiết tại Mục `2.6`); nếu vẫn vượt ngưỡng mới để `GlobalErrors` trả `409 CONCURRENT_UPDATE`.

### 2.4. Idempotency Key (Chống Retry / Double-Click khi Checkout)

- **Schema (`idempotency_keys`):** `id`, `user_id`, `operation` (`CHECKOUT`), `idempotency_key` (`VARCHAR(128)`), `request_hash` (`CHAR(64)` SHA-256 gồm `CreateOrderRequest` chuẩn hóa + `cart_revision`), `status` (`PROCESSING` / `COMPLETED`), `order_id` (`FK -> orders`), `response_status`, `response_body` (`JSON`), `expires_at` (`DATETIME(6)`), ràng buộc **`UNIQUE(user_id, operation, idempotency_key)`** làm hàng rào cuối.
- **Tích hợp sạch ArchUnit:** `OrderController.create` nhận header `Idempotency-Key` (tùy chọn hoặc bắt buộc qua cấu hình), truyền vào `OrderService.create(...)` thông qua DTO/tham số thuần Java (service không đọc `HttpServletRequest`).
- **Luồng xử lý:**
  1. Tra/đăng ký key **trước** khi đọc giỏ: nếu đã `COMPLETED` và `request_hash` khớp → replay nguyên response/order cũ (kể cả khi giỏ hiện tại đã rỗng hoặc có món mới); nếu `request_hash` khác → trả `409 IDEMPOTENCY_CONFLICT`.
  2. Nếu bản ghi đang ở `PROCESSING` → trả `409 CONCURRENT_UPDATE` (hoặc đợi ngắn có giới hạn).
  3. Ghi hoàn tất `idempotency_keys`, tạo `Order`, trừ kho `foods`, dọn giỏ `carts` trong cùng transaction; nếu thất bại/rollback thì giải phóng key thất bại để client gửi lại hợp lệ.
  4. Lưu thêm `cart_revision` trên `carts` để phát hiện giỏ thay đổi giữa các ý định đặt hàng khác nhau.

### 2.5. Phạm vi Xác minh Tuần 4 (`T1.6` — Không đối chiếu 2 loại khóa khác)

*(Điều chỉnh theo `AMD-003` / `LOG-TV1-004`):* Đã chốt **bỏ nhánh đối chiếu Optimistic Locking (`@Version`) & Atomic Conditional Update** và dọn các cột `version` dư trên `foods`/`orders`. Ở Tuần 4 (`T1.6`), TV1 tập trung xác minh tính đúng đắn và độ bền của cơ chế chính (**Pessimistic Locking + Lock Ordering + Idempotency + Azure Retry**) dưới tải tranh chấp cao lặp nhiều vòng (`0` overselling, `0` lost update, `0` double-restock, `0` duplicate checkout, `0` deadlock lọt qua retry).

### 2.6. Retry Pattern chuẩn Azure & Chống Nested Retries

Áp dụng chuẩn kiến trúc [Microsoft Azure Architecture — Retry Pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/retry) để xử lý lỗi tạm thời (transient faults) mà không gây bão thử lại (**Retry Storm**) hay nhân bội độ trễ do thử lại lồng nhau (**Nested Retries**):

```mermaid
flowchart TD
    ERR["Phát hiện lỗi kết nối / tranh chấp"] --> Q{"Lỗi tạm thời (Transient Fault)?"}
    Q -- "Không (400 / 401 / 403 / 404 / 409 nghiệp vụ)" --> C["1. Cancel ngay lập tức (Fail Fast)"]
    Q -- "Có (Lỗi gói tin / mạng hi hữu)" --> I["2. Retry immediately (Tối đa 1 lần, chỉ thao tác Idempotent)"]
    Q -- "Có (Deadlock, Lock Timeout, 502/504, 429, 503)" --> D["3. Retry after delay (Exponential Backoff + Full Jitter / Retry-After)"]
    D --> B{"Trong Max Attempts & Retry Budget?"}
    B -- "Còn" --> R["Thử lại (Log WARN, tăng byteme.retry.attempts)"]
    B -- "Cạn lượt / Vượt Budget" --> F["Dừng & Trả lỗi (Log ERROR, tăng byteme.retry.exhausted)"]
```

- **3 chiến lược phản ứng chuẩn Azure:**
  1. **Cancel:** Với mọi lỗi không phải tạm thời (`400 VALIDATION_ERROR`, `401`, `403`, `404`, `409 INSUFFICIENT_STOCK` / `FOOD_UNAVAILABLE` / `INVALID_ORDER_TRANSITION` / `IDEMPOTENCY_CONFLICT`), hủy ngay lập tức, tuyệt đối không retry.
  2. **Retry immediately:** Với lỗi mạng cục bộ bất thường/hi hữu trên thao tác an toàn (`GET` hoặc `POST` có `Idempotency-Key`), có thể thử lại ngay tối đa 1 lần trước khi lùi bước.
  3. **Retry after delay:** Với lỗi tranh chấp khóa DB hoặc quá tải tạm thời, chờ theo **Exponential Backoff + Full Jitter** (`sleep = random(0, min(cap, base * 2^attempt))`) hoặc tôn trọng tuyệt đối header **`Retry-After`** khi nhận `429` / `503`.
- **Kiến trúc 3 tầng có kiểm soát (Single-Layer Retry Ownership — Chống Nested Retries):**
  - **Tầng 1 — Backend DB Transient Retry (`TransientRetryExecutor` ở `org.example.platform.*`):** Chỉ bọc **ngoài `@Transactional`** cho `ConcurrencyFailureException` / `PessimisticLockingFailureException` (InnoDB deadlock, lock wait timeout) và `QueryTimeoutException`/`TransientDataAccessResourceException`. Các lớp repository/JPA bên dưới **fail-fast**, không tự retry lồng nhau. Tham số chuẩn: `maxAttempts = 3`, `baseDelay = 50ms`, `maxDelay = 500ms`, **Full Jitter** và **Retry Budget** giới hạn tổng tỷ lệ retry nội bộ.
  - **Tầng 2 — Gatekeeper Upstream Retry có điều kiện:** Chỉ retry khi kết nối tới `byteme-backend` gặp lỗi mạng/`502`/`504` (tối đa `1–2` lần) và **chỉ áp dụng cho `GET` (`/api/foods`, `/api/foods/{id}`) hoặc `POST /api/orders` có `Idempotency-Key`**. **Không retry `4xx`, `429`, `503`** tại Gatekeeper.
  - **Tầng 3 — Client / k6 Retry Workload:** Mô phỏng hành vi client thực tế: tôn trọng `Retry-After` với `429`/`503 AUTH_BUSY`, áp dụng `Exponential Backoff + Full Jitter`, `maxAttempts = 3` và **Retry Budget ≤ 20%** tổng lưu lượng để không kích hoạt **Retry Storm**.
  - *(Tầng Redis Cache của TV2 giữ **fail-fast fallback** về MySQL, không chạy retry loop).*
- **Logging, Metrics & ArchUnit:** Chỉ ghi log `WARN` cho các lần retry trung gian và chỉ log `ERROR` khi đã cạn lượt/vượt budget; xuất Micrometer metrics `byteme.retry.attempts`, `byteme.retry.succeeded`, `byteme.retry.exhausted`, `byteme.retry.budget_rejected`. `TransientRetryExecutor` cài tại `platform/` hoặc điều phối ở tầng web/facade ngoài `@Transactional`, không đưa exception JPA/SQL vào `org.example.service`.

---

## Phần 3: Mục 3 — Thực đơn tải nhanh hơn (Cache-Aside & Logical CQRS)

### 3.1. Cache-Aside với Redis + Tách nội bộ `MenuItemView` & `Stock` (Phương án 1)

- **Phạm vi ưu tiên:** `GET /api/foods` (`getActiveFoods(categoryId)`) và `GET /api/foods/{id}` (`getFoodById(id)`) — không cache tràn lan `GET /api/foods/search?q=...` để tránh bùng nổ key.
- **Chốt hợp đồng `stockQuantity` (Phương án 1 — Không phá `openapi.yaml` & test Phase 1):**
  - **API đầu ra giữ nguyên `FoodDto`** (`id`, `categoryId`, `name`, `description`, `price`, `imageUrl`, `stockQuantity`, `status`), bảo toàn 100% tương thích với `openapi.yaml`, `FoodServiceTest`, `FoodCartSecurityTest` và `scripts/test-endpoints.py`.
  - **Bên trong `MenuQueryService` tách thành 2 tầng đọc/cache độc lập:**
    1. **Metadata thực đơn (`MenuItemView`):** Gồm `id`, `categoryId`, `name`, `description`, `price`, `imageUrl`, `status`. Cache trong Redis (`byteme:menu:meta:v{ver}:all`, `:cat:{id}`, `byteme:menu:meta:v{ver}:detail:{foodId}`; đọc `ver` trước khi đọc DB) với **TTL dài `60s` + jitter**, **chỉ evict `AFTER_COMMIT` khi `ADMIN` tạo/sửa/ngừng bán món (`MenuChangedEvent`)** — nhờ đó checkout liên tục không làm mất cache metadata.
    2. **Tồn kho hiển thị (`foodId → stockQuantity`):** Cache riêng với **TTL ngắn `2–5s`** (`byteme:menu:stock:all`, `byteme:menu:stock:{foodId}`) hoặc truy vấn nhẹ `SELECT id, stock_quantity FROM foods`, evict `AFTER_COMMIT` theo `StockChangedEvent`, rồi ghép với `MenuItemView` để trả về `FoodDto`. `stock:all` luôn chứa toàn bộ món đang bán (danh sách theo danh mục không ghi đè); map thiếu id thì đọc lại DB.
  - **Bất biến tuyệt đối:** `FoodService.reserveStock` và kiểm tra chốt đơn (`POST /api/orders`) **tuyệt đối không đọc từ cache**, luôn khóa dòng trực tiếp trên MySQL (`SELECT ... FOR UPDATE`).
- **Luồng Evict sau Commit & Chống Stampede/Outage:**
  - Cache chỉ lưu immutable DTO/record (không bao giờ lưu JPA Entity), thêm jitter vào TTL chống Cache Stampede, và fallback về MySQL có giới hạn khi Redis lỗi.
  - Command Side (`FoodService`, `OrderService`) phát Domain Event (`MenuChangedEvent`, `StockChangedEvent`); listener tại tầng adapter dùng `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` (hoặc `TransactionAwareCacheDecorator`) chỉ xóa key liên quan và tăng `INCR byteme:menu:meta:version` **sau khi transaction ngoài cùng commit thành công**.

### 3.2. Logical CQRS (Tuân thủ 100% ArchUnit)

```mermaid
flowchart TD
    FC["FoodController & OrderController"] -->|"POST / PUT / DELETE"| CMD["Command Side: FoodService, CartService, OrderService"]
    FC -->|"GET /api/foods, /api/foods/{id}"| QRY["Query Side: MenuQueryService (Read-Only)"]

    CMD -->|"Write + Pessimistic Lock"| DBW["MySQL 8.4"]
    CMD -->|"MenuChangedEvent (Admin)"| EVTM["AFTER_COMMIT: INCR meta version"]
    CMD -->|"StockChangedEvent (Order/Stock)"| EVTS["AFTER_COMMIT: DEL stock keys"]
    EVTM --> RDM["Redis: MenuItemView Metadata Cache (60s + jitter)"]
    EVTS --> RDS["Redis: Stock Cache (2-5s)"]

    QRY -->|"1a. Read MenuItemView"| RDM
    QRY -->|"1b. Read Stock Snapshot"| RDS
    RDM -- "Miss" --> DBR["MySQL 8.4 (Composite Indexes + EXPLAIN ANALYZE)"]
    RDS -- "Miss" --> DBR
    QRY -->|"2. Merge MenuItemView + Stock -> FoodDto"| FC
```

- Tách rõ read facade **`MenuQueryService`** (tổng hợp nội bộ `MenuItemView` + `stock` thành `FoodDto`) khỏi Command Side **`FoodService`** (tạo/sửa/xóa/trừ kho/hoàn kho), không cần tách database riêng hay broker bất đồng bộ ở quy mô một nhà hàng.
- Cả Command Service và Query Service đều nằm trong `org.example.service` và chỉ giao tiếp qua interface repository/cache port thuần Java → **giữ pass 100% `ArchitectureTest`**.

### 3.3. Tối ưu Index MySQL

- Tách query trong `FoodRepository` thay vì biểu thức `(:categoryId is null or ...)` để MySQL optimizer chọn đúng index:
  - `CREATE INDEX idx_foods_status_category_id ON foods(status, category_id, id);`
  - `CREATE INDEX idx_foods_status_id ON foods(status, id);`
  - Bổ sung index cho `orders` (`idx_orders_status_type_created_id ON orders(status, order_type, created_at, id)` và `idx_orders_user_created_id ON orders(user_id, created_at, id)`) phục vụ `OrderController.list`.
- Mọi index mới đều phải kiểm chứng thực tế bằng `EXPLAIN ANALYZE` trên bộ dữ liệu đại diện.

---

## Phần 4: Mục 4 — Đăng nhập không làm chậm cả web (Bulkhead, Rate Limiting & Load Shedding)

### 4.1. Bulkhead bằng Decorator GoF quanh `PasswordHasher`

- **Thiết kế sát code hiện tại (`AdapterConfiguration.java` & `BCryptPasswordHasher.java`):**
  - Tạo **`BulkheadPasswordHasher`** trong `org.example.platform.security` triển khai cùng interface `org.example.service.PasswordHasher`.
  - Bên trong dùng `java.util.concurrent.Semaphore(maxConcurrent)` với **`tryAcquire()` không chờ** (fail-fast):
    - Nếu không còn permit → ném ngay `AuthenticationCapacityExceeded` (không giữ servlet thread xếp hàng chờ BCrypt).
    - Nếu giành được permit → gọi `delegate.hash(...)` hoặc `delegate.matches(...)`, bắt buộc `release()` trong khối `finally`.
  - Cập nhật `AdapterConfiguration.passwordHasher(...)` để bọc `BCryptPasswordHasher` bằng `BulkheadPasswordHasher` với tham số cấu hình `${AUTH_BCRYPT_MAX_CONCURRENT:8}`.
  - **Lợi ích kép:** Cả `LoginService` (kể cả đường `dummyHash` khi email không tồn tại) lẫn `RegisterService` đều được bảo vệ tự động mà **không sửa 1 dòng code trong `org.example.service`**, đảm bảo pass 100% `ArchitectureTest`.

### 4.2. Rate Limiting (Chống lạm dụng + Bảo vệ `/register`)

- **Nâng cấp `LoginIpFilter` & `LoginRateLimiter` hiện có:**
  1. Bổ sung quota cho `POST /api/auth/register` (hiện tại `LoginIpFilter` mới lọc `/api/auth/token`, bỏ lọt `register` dù `register` cũng gọi BCrypt).
  2. Hỗ trợ backend đếm phân tán trên **Redis** (Fixed/Sliding Window hoặc Token Bucket qua Lua script) để đồng bộ quota giữa nhiều instance, giữ tùy chọn in-memory cho unit test.
  3. **Trust Boundary cho IP:** Chỉ đọc `X-Forwarded-For` khi request đi qua Gatekeeper tin cậy (xác thực qua `X-Gateway-Signature`), tránh attacker tự giả mạo header `X-Forwarded-For` để né quota IP.
  4. Trả chuẩn `429 Too Many Requests` (`LOGIN_RATE_LIMITED` / `REGISTER_RATE_LIMITED`, kèm `Retry-After` và `Cache-Control: no-store`).

### 4.3. Load Shedding (Trả `503 AUTH_BUSY` & Bảo vệ Thực đơn)

- **Tầng xác thực (`AuthErrors` & Filter):** Ánh xạ `AuthenticationCapacityExceeded` sang **`503 Service Unavailable`** với mã lỗi `AUTH_BUSY`, `Cache-Control: no-store`, header `Retry-After` (tuyệt đối không trả `401` vì chưa xác minh được mật khẩu, và không để rơi vào `500` ở `GlobalErrors`).
- **Tầng biên / Web Adapter (`LoadSheddingFilter`):** Giới hạn tổng số request đồng thời vào nhóm auth (`maxInFlightAuth`) tách riêng với nhóm đọc thực đơn/đặt hàng (`GET /api/foods`, `POST /api/orders`) để khi bão login nổ ra, tải xác thực bị cắt sớm ở `503` mà luồng thực đơn & đặt hàng vẫn duy trì dưới ngưỡng SLO.
- **Quy tắc báo cáo tải:** Mọi benchmark k6 Phase 2 phải tách rõ số lượng `2xx` thành công, `429` có chủ đích (vượt quota) và `503` có chủ đích (quá tải năng lực).

---

## Phần 5: Mục 5 — Bảo vệ Server với Gatekeeper Pattern (Container Riêng)

### 5.1. Tách Container `byteme-gatekeeper` & Cô lập Mạng trong `compose.yaml`

| Service / Container | Network Docker | Port Expose | Tài nguyên / Bí mật được cấp |
| :--- | :--- | :---: | :--- |
| **`byteme-gatekeeper`** *(Spring Cloud Gateway)* | `public-net` + `internal-net` | `127.0.0.1:${SERVER_PORT:-8080}:8080` | **Chỉ mount `public.pem` (read-only)** để verify JWT RS256 + kết nối `redis` cho edge rate limit. **KHÔNG có `private.pem`, KHÔNG có `DB_URL`/`DB_USERNAME`/`DB_PASSWORD`.** |
| **`byteme-backend`** *(ByteMe Spring Boot)* | `internal-net` (`internal: true`) | Chỉ mở nội bộ `8080` | Giữ `private.pem` (ký JWT khi login), kết nối `mysql` và `redis`, giữ kiểm tra BOLA ownership ở `service`. |
| **`mysql`** (`mysql:8.4`) | `internal-net` (`internal: true`) | Chỉ mở nội bộ `3306` | Lưu trữ 7+ bảng MySQL ByteMe. |
| **`redis`** (`redis:7-alpine`) | `internal-net` (`internal: true`) | Chỉ mở nội bộ `6379` | Shared Rate Limit, Cache-Aside `MenuQueryService`. |

### 5.2. Chuỗi Kiểm soát Biên của Gatekeeper

1. **Sanitize & Boundary Protection:** Giới hạn kích thước request body (ví dụ ≤ 1 MB), timeout kết nối upstream, xóa sạch mọi header nội bộ giả mạo từ ngoài (`X-Gateway-Signature`, `X-Gateway-Timestamp`, `X-Correlation-Id`, `X-Real-Client-Ip`).
2. **Edge IP Rate Limit:** Chặn sớm IP spam vào `/api/auth/**` hoặc `/api/foods/search` ngay tại Gatekeeper trước khi chạm `byteme-backend`.
3. **Edge JWT RS256 Verification (`public.pem`):** Với các route yêu cầu đăng nhập (`/api/cart/**`, `/api/orders/**`, `POST/PUT/DELETE /api/foods/**`), Gatekeeper kiểm tra chữ ký RS256, `iss`, `aud`, `exp` ngay tại biên → từ chối sớm `401` token rác.
4. **Trusted Forwarding & Chống Bypass:** Gatekeeper gắn `X-Correlation-Id`, `X-Real-Client-Ip`, `X-Gateway-Timestamp` và chữ ký HMAC `X-Gateway-Signature` (`GATEWAY_SHARED_SECRET`). Phía `byteme-backend` kiểm tra chữ ký này (có cờ `gateway.trust.enabled=false` khi chạy test MockMvc trực tiếp) để không ai có thể gọi vòng qua Gatekeeper; mọi kiểm tra sở hữu dữ liệu (`OrderService.requireOwner`) vẫn giữ tại backend.
5. **Upstream Retry có điều kiện (Chống Nested Retries):** Gatekeeper chỉ bật `Retry` GatewayFilter cho lỗi mạng/`502`/`504` (tối đa `1–2` lần) áp dụng **riêng cho `GET` hoặc `POST /api/orders` có `Idempotency-Key`**; **Cancel ngay** với `4xx` và **tuyệt đối không retry `429`/`503`** (chuyển tiếp `Retry-After` cho Client).

### 5.3. Đồng bộ Triển khai Docker Compose và Kaggle CPU

- **Trên Docker Compose (`compose.yaml`):** Khởi chạy đầy đủ 4 container (`byteme-gatekeeper`, `byteme-backend`, `mysql`, `redis`) tách 2 vùng mạng `public-net` và `internal-net`.
- **Trên Kaggle CPU (`kaggle/script/byteme_kaggle_benchmark.ipynb`):** Do Kaggle Notebook không chạy Docker daemon, đóng gói `kaggle/dataset/` gồm **4 file** (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`), cài đặt thêm `redis-server` (qua `apt-get`), và chạy song song 4 tiến trình trên cùng cấu hình 4 vCPU / 30 GB RAM:
  - `mysql` (port `3306`) + `redis-server` (port `6379`)
  - `application.jar` (`byteme-backend`, lắng nghe port nội bộ `8081`)
  - `gatekeeper.jar` (`byteme-gatekeeper`, lắng nghe port `8080`, chỉ đọc `public.pem`) → k6 bắn vào `:8080` để đo đạc đúng kiến trúc **Client → Gatekeeper → Backend → Redis/MySQL**.

---

## Phần 6: Giao ước Kỹ thuật Dùng chung (Shared Contracts & Luật ArchUnit)

Toàn bộ 4 thành viên **bắt buộc chốt 6 hợp đồng sau ở Tuần 1**:

### 6.1. Hợp đồng Schema (Không thêm Flyway — `schema.sql` + `db/upgrades/`)

- **Chiến lược đã chốt (`Không thêm Flyway`):** Giữ nguyên cơ chế `spring.jpa.hibernate.ddl-auto: none` để tương thích 100% với [`DatabaseDesignTests.java`](../src/test/java/org/example/DatabaseDesignTests.java) (khởi tạo trực tiếp từ `db/schema.sql`), `compose.yaml` và `kaggle/dataset/schema.sql`.
- Mọi bảng/cột/index mới đều được cập nhật đồng bộ vào **`src/main/resources/db/schema.sql`** (cho môi trường mới/Testcontainers/Kaggle), kèm 2 script nâng cấp độc lập dưới `src/main/resources/db/upgrades/` cho DB đang chạy:

| File SQL nâng cấp | Chủ sở hữu | Thay đổi chính (cập nhật đồng bộ vào `schema.sql`) |
| :--- | :---: | :--- |
| **`src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql`** | **TV1** | Bảng `idempotency_keys` (`UNIQUE(user_id, operation, idempotency_key)`), cột `cart_revision BIGINT NOT NULL DEFAULT 0` trên `carts`, và `CHECK (stock_quantity >= 0)` trên `foods` |
| **`src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql`** | **TV2** | `idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_status_type_created_id`, `idx_orders_user_created_id` |

*(Lưu ý: khi cập nhật `schema.sql`, luôn chạy lại `DatabaseDesignTests` để bảo đảm dữ liệu mẫu `seed.sql` và toàn bộ ràng buộc CHECK/FK vẫn pass.)*

### 6.2. Hợp đồng Redis Keys

| Key Pattern | TTL / Kiểu | Chủ sở hữu | Mục đích |
| :--- | :--- | :---: | :--- |
| `byteme:menu:meta:version` | Counter `Long` (không TTL) | TV2 | Version tăng sau commit khi ADMIN đổi món (`MenuChangedEvent`) |
| `byteme:menu:meta:v{ver}:all` / `:cat:{id}` | JSON immutable `List<MenuItemView>`, TTL `60s` + jitter | TV2 | Cache metadata danh sách thực đơn đang bán |
| `byteme:menu:meta:v{ver}:detail:{foodId}` | JSON immutable `MenuItemView`, TTL `60s` + jitter | TV2 | Cache metadata chi tiết món ăn |
| `byteme:menu:stock:all` / `byteme:menu:stock:{foodId}` | `Map<Long, Integer>` / `Integer`, TTL `2–5s` | TV2 | Cache tồn kho hiển thị ngắn hạn, evict theo `StockChangedEvent` |
| `byteme:rl:ip:{route}:{ip}` / `:email:{hash}` | Counter/Bucket theo window | TV3 & TV4 | Shared rate limiting login, register & edge |

### 6.3. Hợp đồng Domain Events (`AFTER_COMMIT`) & Extended HTTP Errors

- **Domain Events (thuần Java POJO trong `org.example.dto` hoặc `org.example.shared.api`):** `MenuChangedEvent(Long foodId)` và `StockChangedEvent(List<Long> foodIds)` phát từ `FoodService`/`OrderService` (TV1), lắng nghe bởi `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` ở adapter cache (TV2).
- **Extended Error Codes (`ApiError`):**
  - `409 CONFLICT`: `INSUFFICIENT_STOCK`, `FOOD_UNAVAILABLE`, `CONCURRENT_UPDATE`, `IDEMPOTENCY_CONFLICT`.
  - `429 TOO_MANY_REQUESTS`: `LOGIN_RATE_LIMITED`, `REGISTER_RATE_LIMITED`, `EDGE_RATE_LIMITED` (kèm `Retry-After`).
  - `503 SERVICE_UNAVAILABLE`: `AUTH_BUSY`, `SERVICE_OVERLOADED` (kèm `Retry-After` và `Cache-Control: no-store`).

### 6.4. Checklist Tuân thủ 5 Luật `ArchitectureTest.java`

1. Không import `org.springframework.web.*`, `jakarta.servlet.*`, `org.springframework.data.*`, `jakarta.persistence.*`, `org.hibernate.*`, `java.sql.*` vào bất kỳ class nào trong `org.example.service`.
2. Không gọi `flush`/`saveAndFlush` của `JpaRepository` trong `service` (phải bọc trong method repository).
3. `controller` không phụ thuộc trực tiếp vào `repository`.
4. Adapter cache (`Redis`), bulkhead (`BulkheadPasswordHasher`) và retry (`TransientRetryExecutor`) cài đặt ở `org.example.platform.*` thông qua interface/ranh giới ngoài `org.example.service`.

### 6.5. Hợp đồng Retry Policy & Chống Nested Retries (Azure Retry Pattern)

| Nhóm lỗi / Tình huống | Tầng được phép Retry | Chiến lược chuẩn | Giới hạn & Chống Nested Retries |
| :--- | :---: | :--- | :--- |
| `4xx` nghiệp vụ (`400`, `401`, `403`, `404`, `409` nghiệp vụ) | **Không tầng nào** | **Cancel** ngay lập tức | Tuyệt đối không retry ở cả Gatekeeper, Backend lẫn Client |
| Lỗi DB tạm thời (Deadlock InnoDB, lock timeout, `@Version`) | **Backend (TV1)** ngoài `@Transactional` | **Retry after delay** (`Exponential Backoff + Full Jitter`) | `maxAttempts = 3`, `50ms..500ms`, Retry Budget; Repository/JDBC fail-fast bên dưới |
| Lỗi Redis Cache tạm thời | **Không retry loop (TV2)** | Fail-fast fallback về MySQL | Không kéo dài tail latency trên đường đọc |
| Lỗi kết nối / `502` / `504` Gatekeeper → Backend | **Gatekeeper (TV4)** | **Retry immediately** (1 lần) / delay ngắn | Tối đa `1–2` lần; **chỉ cho `GET` và `POST /api/orders` có `Idempotency-Key`** |
| `429 RATE_LIMITED` hoặc `503 AUTH_BUSY` | **Client / k6 Workload (TV1)** | **Retry after delay** (tôn trọng **`Retry-After`** + Full Jitter) | `maxAttempts = 3`, **Retry Budget ≤ 20%**; Gatekeeper không tự retry `429`/`503` |

---

## Phần 7: Kế hoạch Phân công Nhóm 4 Thành viên & Lộ trình 5 Tuần (5 Giai đoạn)

### 7.1. Bảng Tổng quan Phân công (Tái cân bằng cho 4 Thành viên)

| Thành viên | Mục phụ trách | Phạm vi chính | Nhánh Git |
| :--- | :---: | :--- | :--- |
| **Thành viên 1** | **Mục 2 (Lõi) + Retry + Hạ tầng Kaggle** | Đặt hàng đúng khi đông người (Pessimistic Locking + Lock Ordering + Transaction + Idempotency Key + 10 kịch bản Testcontainers) **+ chủ sở hữu Azure Retry Pattern (`TransientRetryExecutor`, `byteme.retry.*`, Policy chống Nested Retries), kịch bản k6 Retry Workload & đóng gói/chạy Kaggle Tuần 4 (`T4.5`, `T4.6`)** | `feat/tv1-order-concurrency` |
| **Thành viên 2** | **Mục 3 + Tổng hợp Báo cáo** | Thực đơn tải nhanh hơn (Cache-Aside tách `MenuItemView` + `stock`, `AFTER_COMMIT` invalidation, `MenuQueryService` Logical CQRS, Composite Indexes + `EXPLAIN ANALYZE`) **+ tổng hợp báo cáo thực nghiệm đối chiếu cuối (`E7`)** | `feat/tv2-menu-cache-cqrs` |
| **Thành viên 3** | **Mục 4 + Kịch bản k6** | Đăng nhập không làm chậm cả web (`BulkheadPasswordHasher` Decorator + `Semaphore`, Rate Limiting `/token` & `/register` + Redis, Load Shedding `503 AUTH_BUSY`) **+ viết kịch bản k6 mixed-load (tích hợp Retry Workload của TV1) & khung báo cáo tách `2xx`/`429`/`503`** | `feat/tv3-auth-bulkhead-k6` |
| **Thành viên 4** | **Mục 5 + Cổng Kiểm chứng & Đối chứng** | Bảo vệ server (`gatekeeper/` + `gatekeeper.jar`, `compose.yaml` 4 container, `internal-net`, chống bypass, cấu hình Retry `502`/`504` non-nested theo hợp đồng TV1) **+ cổng kiểm chứng cuối `V6` & đối chứng Apples-to-Apples / Gatekeeper Overhead (`E5`–`E6`)** | `feat/tv4-gatekeeper-infra` |

---

### 7.2. Chi tiết Đầu việc từng Thành viên

#### Thành viên 1 — Mục 2 (Lõi) + Chủ sở hữu Azure Retry Pattern & k6 Retry Workload
- **File/Package sở hữu:** `FoodRepository`, `CartRepository`, `OrderRepository` (thêm các method `ForUpdate`), `OrderService`, `CartService`, `FoodService` (các đường ghi), `IdempotencyKey` entity/repository/service, `OrderController.create` (header `Idempotency-Key`), `platform/resilience/TransientRetryExecutor.java` + Retry Policy & metrics `byteme.retry.*`, `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` + cập nhật `schema.sql`, `src/test/java/org/example/OrderConcurrencyTest.java`, `src/test/java/org/example/RetryPolicyTest.java`, kịch bản **k6 Retry Workload** (`kaggle/script/`).
- **Checklist (`T1.1` – `T1.7`):**
  - `T1.1`: Bổ sung khóa `PESSIMISTIC_WRITE` cho `Food`, `Cart`, `Order` (bao gồm cả `updateFood`, `deleteFood`, thao tác giỏ, `cancel`, `confirm`, `updateStatus`).
  - `T1.2`: Chuẩn hóa **Lock Ordering** (`Idempotency → User → Cart → Order → Food ASC`) và khóa X `Food` trước khi insert `order_items`.
  - `T1.3`: Triển khai `Idempotency-Key` (`idempotency_keys` + `request_hash` gồm body & `cart_revision`, replay response, `409 IDEMPOTENCY_CONFLICT` khi sai payload).
  - `T1.4`: Phát `MenuChangedEvent` & `StockChangedEvent` tại điểm kết thúc nghiệp vụ ghi (phối hợp TV2).
  - `T1.5`: Viết trọn bộ **10 kịch bản kiểm thử đồng thời** (Mục `8.1` `design-pattern-research.md`) dùng `CountDownLatch` / `CyclicBarrier` trên Testcontainers MySQL 8.4.
  - `T1.6`: Ở Tuần 4, xác minh tính đúng đắn & độ bền đặt hàng đồng thời cho cơ chế chính (Pessimistic Locking + Lock Ordering + Idempotency + Azure Retry), không đối chiếu Optimistic Locking hay Atomic Conditional Update.
  - `T1.7`: Cài đặt **`TransientRetryExecutor`** chuẩn Azure ngoài `@Transactional` (`maxAttempts = 3`, `Exponential Backoff + Full Jitter`, `Retry Budget`, `Cancel` lỗi `4xx`, log `WARN`/`ERROR`, metrics `byteme.retry.*`), viết unit/integration test chứng minh không **Nested Retries** và viết **kịch bản k6 Retry Workload** (tôn trọng `Retry-After` với `429`/`503`, `Retry Budget ≤ 20%`, kiểm chứng chống **Retry Storm** & `0` đơn trùng).
- **DoD:** 10/10 kịch bản concurrency pass với 0 lost update, 0 overselling, 0 double-restock; Retry tuân thủ hợp đồng `6.5` (không Nested Retries, `0` Retry Storm khi test Retry Workload); `DatabaseDesignTests` & `ArchitectureTest` pass.

#### Thành viên 2 — Mục 3: Thực đơn tải nhanh hơn & Tổng hợp Báo cáo Cuối (`E7`)
- **File/Package sở hữu:** `pom.xml` (Redis starter), `platform/cache/`, `service/MenuQueryService.java`, `dto/MenuItemView.java`, `FoodController` (chuyển `GET` sang `MenuQueryService` vẫn trả `FoodDto`), `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql` + phần index trong `schema.sql`, `src/test/java/org/example/MenuCacheAndQueryTest.java`.
- **Checklist (`T2.1` – `T2.6`):**
  - `T2.1`: Cấu hình Redis client/serializer ở `platform/config` và interface cache port thuần Java trong `service`.
  - `T2.2`: Tách Query Side **`MenuQueryService`** (Logical CQRS) tách biệt khỏi Command Side `FoodService`; thiết kế **`MenuItemView`** (metadata) và lớp **`stock`** nội bộ ghép trả `FoodDto` giữ nguyên `openapi.yaml`.
  - `T2.3`: Triển khai **Cache-Aside** (`getActiveFoods`, `getFoodById`) với TTL `60s` + jitter cho `MenuItemView`, TTL `2–5s` cho `stock`, fallback fail-fast có giới hạn về MySQL khi Redis mất kết nối (không chạy retry loop).
  - `T2.4`: Triển khai listener `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` xử lý `MenuChangedEvent` (`INCR meta version`) và `StockChangedEvent` (`DEL stock`).
  - `T2.5`: Tách query `FoodRepository` có/không `categoryId`, thêm composite indexes `idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_*` và đo `EXPLAIN ANALYZE`.
  - `T2.6`: Viết integration test chứng minh warm hit (0 SQL query), rollback transaction không làm bẩn cache, `ArchitectureTest` pass; đồng thời chuẩn bị baseline cấu hình cho Giai đoạn 4.
- **DoD:** Hit ratio ≥ 80% trên workload đọc thực đơn; rollback transaction ghi không lộ dữ liệu bẩn ra cache; `EXPLAIN ANALYZE` chứng minh sử dụng index đúng thiết kế; không phá test Phase 1.

#### Thành viên 3 — Mục 4 + Kịch bản k6 Mixed-Load: Bảo vệ Đăng nhập & Báo cáo Tải
- **File/Package sở hữu:** `platform/security/BulkheadPasswordHasher.java`, `platform/security/AuthenticationCapacityExceeded.java` (hoặc ngoại lệ trong `service`), `platform/config/AdapterConfiguration.java`, `platform/security/LoginIpFilter.java`, `platform/security/LoginRateLimiter.java`, `controller/AuthErrors.java`, `platform/web/LoadSheddingFilter.java`, `src/test/java/org/example/AuthResilienceTest.java`, kịch bản k6 mixed-load (`kaggle/script/`).
- **Checklist (`T3.1` – `T3.6`):**
  - `T3.1`: Cài đặt GoF Decorator **`BulkheadPasswordHasher`** dùng Java `Semaphore` (`tryAcquire()` non-blocking, `finally release()`), nối vào `AdapterConfiguration.passwordHasher()`.
  - `T3.2`: Ánh xạ `AuthenticationCapacityExceeded` → **`503 Service Unavailable`** (`AUTH_BUSY`, `Cache-Control: no-store`, `Retry-After`) trong `AuthErrors` và tại tầng filter.
  - `T3.3`: Mở rộng `LoginIpFilter` + `LoginRateLimiter` bao phủ thêm `POST /api/auth/register`; hỗ trợ Redis shared quota; xử lý trusted `X-Forwarded-For` từ Gatekeeper.
  - `T3.4`: Thêm Micrometer metrics theo dõi `auth.bcrypt.active`, `auth.bcrypt.rejected.503`, `auth.rate_limit.429` qua `/actuator/metrics`.
  - `T3.5`: Bổ sung `LoadSheddingFilter` bảo vệ nhóm đọc thực đơn/đặt hàng khỏi bão auth.
  - `T3.6`: Viết test mô phỏng flood login/register song song với `GET /api/foods`; **phụ trách viết kịch bản k6 mixed-load** (tích hợp **k6 Retry Workload** của TV1 với đọc thực đơn + tìm kiếm + checkout tranh chấp + duplicate idempotency + auth flood) và **khung báo cáo phân tách `2xx` / `429` / `503` / tỷ lệ retry**.
- **DoD:** Khi flood auth, permit BCrypt không vượt `b`, không rò rỉ permit khi lỗi, `GET /api/foods` giữ latency ổn định, kịch bản k6 phân tách rõ tỷ lệ `2xx` / `429` / `503` / retry amplification, và `ArchitectureTest` pass.

#### Thành viên 4 — Mục 5: Bảo vệ Server (Gatekeeper) & Cổng Kiểm chứng Tổng hợp (`V6`, `E5`–`E6`)
- **File/Package sở hữu:** Module mới `gatekeeper/` (`pom.xml`, `Dockerfile`, đóng gói `gatekeeper.jar`, `application.yml`, các GlobalFilter), `compose.yaml` (thêm `byteme-gatekeeper`, `redis`, tách `public-net` & `internal-net`), `platform/security/InternalGatewayFilter.java` (chống bypass `byteme-backend`), `docs/security-report.md` (đối chiếu Phase 2 tại `V6`/`E6`). *(Lưu ý: `T4.5`, `T4.6` đóng gói và chạy benchmark Kaggle Tuần 4 đã chuyển sang `TV1` ở `Bước 4A`.)*
- **Checklist (`T4.1` – `T4.4`):**
  - `T4.1`: Khởi tạo service `gatekeeper/` (Spring Cloud Gateway, build ra `gatekeeper.jar`) **chỉ mount `public.pem`**, không có `private.pem` hay `DB_*`.
  - `T4.2`: Cài đặt chuỗi filter biên: body size limit, strip header giả mạo, edge IP rate limit (nối Redis), verify JWT RS256, gắn `X-Correlation-Id` + `X-Gateway-Signature` + trusted `X-Forwarded-For`, và **cấu hình `Retry` GatewayFilter non-nested theo hợp đồng `6.5` của TV1** (`502`/`504` chỉ cho `GET` và `POST /api/orders` có `Idempotency-Key`, không retry `4xx`/`429`/`503`).
  - `T4.3`: Cập nhật `compose.yaml` cô lập `internal-net` (`byteme-backend`, `mysql`, `redis`); gắn `InternalGatewayFilter` tại backend chống truy cập trực tiếp (tắt ở test MockMvc).
  - `T4.4`: Viết E2E test kiểm tra chặn bypass gateway, từ chối token rác tại biên, giới hạn body quá lớn (`413`), và giả mạo `X-Forwarded-For`.
- **DoD:** `docker compose up` chạy đủ 4 container cô lập `internal-net`; `byteme-gatekeeper` không truy cập được MySQL; toàn bộ bộ test (`./mvnw test`, `./mvnw -f gatekeeper/pom.xml test`) pass, ký cổng `V6` và hoàn tất đối chứng `E5`–`E6` (Apples-to-Apples & Gatekeeper Overhead + ZAP/BOLA).

---

### 7.3. Lộ trình 5 Tuần (5 Giai đoạn) & Thứ tự Merge Git

```mermaid
flowchart LR
    W1["Tuần 1: Chốt Shared Contracts, Docker + Redis, schema.sql + db/upgrades/"] --> W2["Tuần 2: Triển khai song song 4 Track (TV1-TV4)"]
    W2 --> W3["Tuần 3: Tích hợp Events, Gatekeeper + InternalAuth, Testcontainers"]
    W3 --> W4["Tuần 4 (Giai đoạn 4): Kaggle k6, ZAP & Xác minh Đồng thời (TV1), Nghiệm thu V1-V6"]
    W4 --> W5["Tuần 5 (Giai đoạn 5): Thí nghiệm So sánh Trước/Sau, Ablation & Báo cáo (E1-E7)"]
```

- **Thứ tự merge lên `develop` tại Tuần 3:** `TV1` (`01_p2_*` + `schema.sql` + Events) → `TV2` (`02_p2_*` + Cache-Aside `AFTER_COMMIT`) → `TV3` (Bulkhead + RateLimit + `503` + k6 script) → `TV4` (Gatekeeper `gatekeeper.jar` + `compose.yaml` + `InternalAuth`).
- **Quy tắc bắt buộc trên mọi PR (theo [`AGENTS.md`](../AGENTS.md)):** Pass `./mvnw test` (gồm `ArchitectureTest` và `DatabaseDesignTests`), chỉ cập nhật bộ log riêng của thành viên phụ trách tại **`docs/logs/tv{x}/{changelog,workload-checklist,codebase-log}.md`** (với mã `LOG-TV{x}-nnn`), **tuyệt đối không sửa 3 file log tổng tại `docs/logs/` hay thư mục `tv{y}` khác trên nhánh PR** để tránh xung đột merge trên GitHub.

---

## Phần 8: Kế hoạch Kiểm chứng Trước/Sau trên Kaggle CPU (k6) & Quản trị Rủi ro

### 8.1. Mục tiêu Định lượng Phase 2 so với Baseline Phase 1 (k6 Kaggle)

| Chỉ số đo đạc (4 vCPU, 30 GB RAM, 50→200→500 VUs) | Baseline Phase 1 (`be5eb8a`, mốc đo `ed8be73`) | Mục tiêu Phase 2 |
| :--- | :---: | :---: |
| **P95 Latency** | `8,56 s` *(Không đạt)* | **`< 500 ms`** *(Đạt SLO)* |
| **P99 Latency** | `10,02 s` *(Không đạt)* | **`< 1.200 ms`** *(Đạt SLO)* |
| **Throughput trung bình** | `~99 RPS` (bão hòa) | **Tăng rõ rệt trên luồng đọc nhờ Cache-Aside** |
| **Tính đúng đắn đặt hàng (10 kịch bản đồng thời)** | Chưa khóa (nguy cơ lost update) | **`0` overselling, `0` double-restock, `0` duplicate checkout** |
| **Tách biệt quá tải xác thực** | Dùng chung pool không giới hạn | **`429` (quota) & `503 AUTH_BUSY` (overload) tách riêng; luồng thực đơn ổn định** |
| **k6 Retry Workload (chuẩn Azure)** | Chưa có Retry Policy / Budget | **Tỷ lệ khuếch đại retry (`Retry amplification`) `<= 20%`, `0` đơn trùng sau timeout, không xảy ra Retry Storm** |

### 8.2. Ma trận Thí nghiệm So sánh Trước/Sau & Ablation (Giai đoạn 5 — `E1`–`E7`)

Sau khi ký cổng nghiệm thu `V1`–`V6` của Giai đoạn 4, Giai đoạn 5 thực thi tuần tự 7 hạng mục đối chứng thực nghiệm (`Bước 5A` → `Bước 5F`, mỗi bước và mỗi hạng mục do đúng 1 thành viên phụ trách) nhằm chứng minh định lượng mức cải thiện của từng thành phần Phase 2 so với phiên bản Phase 1 (nhánh `phase1-baseline`, commit `be5eb8a`). Toàn bộ dữ liệu thô và biểu đồ đối chiếu lưu tại `kaggle/results/comparison/`, báo cáo tổng hợp lưu tại `docs/phase2-comparison-report.md`.

*(Ghi chú phân công đơn chủ sở hữu từ Giai đoạn 4–5: ở Giai đoạn 4, `T4.5` & `T4.6` do `TV1` phụ trách tại `Bước 4A` cùng `T1.6`, `V1`, `V3`, `V5`; ở Giai đoạn 5, `E7` do `TV2` phụ trách tại `Bước 5F`.)*

| Mã | Bước tuần tự | Owner | Cặp đối chiếu (A vs B) | Chỉ số định lượng cần thu thập & Ngưỡng Đạt |
| :--- | :---: | :---: | :--- | :--- |
| **`E1`** | `5A` | TV3 | Harness đối chứng **Phase 1 (nhánh `phase1-baseline`, `be5eb8a`)** vs **Phase 2** (cố định `-Xms`/`-Xmx`; toggle `Cache`, `Auth Bulkhead/LoadShedding`, `BYTEME_BULKHEAD_LANES_ENABLED`, `BYTEME_BULKHEAD_DUAL_POOL_ENABLED`, `GATEKEEPER_BULKHEAD_ENABLED`, `Gatekeeper`) | Báo cáo k6 tách riêng từng endpoint, nhóm status (`2xx` / `429` / `503 AUTH_BUSY` / `503 SERVICE_OVERLOADED`) & khóa `ops_isolation`; snapshot Actuator (`auth.bcrypt.*`, `byteme.retry.*`, `byteme.bulkhead.lane.*`, `gatekeeper.bulkhead.*`, dual Hikari `byteme-public-pool`/`byteme-ops-pool`), Redis hits/misses, CPU/RAM; **hàm benchmark dùng chung** theo Giao thức Đo chung trên Kaggle (reset dữ liệu, warm-up `60s`, `n >= 3`, xen kẽ A-B-A-B, `env.json`, CPU/RAM theo tiến trình kể cả k6, goodput; ghi chú Tomcat `120` & Hikari `20+8=28` là chủ đích Bulkhead) |
| **`E2`** | `5B` | TV1 | **Phase 1 (no-lock / no-idempotency)** vs **Phase 2 (`Pessimistic Locking`, `Lock Ordering`, `Idempotency` & Azure Retry)** | Số lỗi toàn vẹn bản cũ (`overselling`, `double-restock`, `duplicate order` > 0) vs `0` lỗi ở Phase 2; bảng so sánh latency, conflict rate, `Retry amplification`. **Ngưỡng Đạt:** `0` lỗi toàn vẹn trên Phase 2 (`> 0` ở Phase 1), `0` deadlock lọt qua retry, `Retry amplification <= 20%` |
| **`E3`** | `5C` | TV2 | **Phase 2 Cache OFF** vs **Cache ON** (Single-Flight, `NOT_FOUND` sentinel `15s`, `BYTEME_CACHE_EVICT_STOCK_ALL_ON_CHANGE=false`) vs **Redis Down (fail-fast fallback)** + ghép `EXPLAIN ANALYZE` (`docs/phase2-explain.md`) | RPS & P95/P99 đọc thực đơn, Redis hit ratio (`>= 80%`), tỷ lệ giảm SQL query, `0%` lỗi `5xx` khi tắt Redis, `0` SQL lặp khi lặp `404`, thời gian phục hồi (giây) sau khi bật lại `redis-server`. **Ngưỡng Đạt:** Cache ON đạt hit ratio `>= 80%` & giảm rõ rệt SQL query + P95 so với Cache OFF; `0` SQL lặp khi lặp `404`; Redis Down `0%` `5xx`; phục hồi `<= 30s` (hit ratio `>= 80%`) |
| **`E4`** | `5D` | TV3 | **Tắt Bulkhead/LoadShedding (hoặc Phase 1)** vs **Bật đầy đủ (`Auth Bulkhead b=8/16`, `TrafficLaneBulkheadFilter`, `DualPoolRoutingDataSource`, `EdgeBulkheadFilter`, Rate Limit)** dưới flood `constant-arrival-rate` | P95/P99 của `GET /api/foods`, `POST /api/orders` & `employee_ops`/`admin_ops` (`ops_isolation`) khi bão auth/khách; phân tách `2xx`/`429`/`503 AUTH_BUSY`/`503 SERVICE_OVERLOADED`, `auth.bcrypt.active <= 8`, `0` rò rỉ permit; thời gian phục hồi sau dừng bão. **Ngưỡng Đạt:** `GET /api/foods` & `ops_isolation` giữ `P95 < 500 ms` khi bão, `auth.bcrypt.active <= 8`, `0` rò rỉ permit; phục hồi về `0%` `503` trong `<= 15s` sau dừng bão |
| **`E5`** | `5E` | TV4 | **Apples-to-Apples Phase 1 (nhánh `phase1-baseline`, `be5eb8a`)** vs **Phase 2** trên Kaggle CPU (`4 vCPU / 30 GB RAM`, cùng `-Xms`/`-Xmx`, đúng kịch bản k6 gốc `50→200→500 VUs`) | So sánh P50/P95/P99 theo từng endpoint (`2xx` riêng, `429`/`503` riêng), RPS trung bình/đỉnh, goodput, CPU/RAM trên mỗi 100 request hợp lệ/giây ở cả chế độ tắt & bật rate limit (ghi chú Tomcat `120` & Hikari `20+8=28` vs `200`/`50`); step-load có giới hạn tìm mức tải tối đa giữ `P95 < 500 ms`. **Ngưỡng Đạt:** Request hợp lệ `2xx` đạt `P95 < 500 ms`, `P99 < 1.200 ms`, goodput & tải cực đại vượt Phase 1 ở cả 2 chế độ |
| **`E6`** | `5E` | TV4 | **Direct Backend (Phase 1)** vs **Qua Gatekeeper (Phase 2)** + đối chiếu OWASP ZAP / BOLA (`docs/security-report.md`) | Latency overhead (ms) trên request hợp lệ, tỷ lệ chặn sớm tại biên (`401`, `413`, `429`, `403` bypass), bảng so sánh cảnh báo ZAP / BOLA trước & sau. **Ngưỡng Đạt:** Chặn `100%` request độc hại/sai chuẩn tại biên (`401`/`413`/`429`/`403`), `0` cảnh báo ZAP/BOLA High/Medium mới, định lượng rõ latency overhead (`ms`) |
| **`E7`** | `5F` | TV2 | Tổng hợp `E2`–`E6` | Xuất biểu đồ & dữ liệu vào `kaggle/results/comparison/` và hoàn thiện báo cáo so sánh tại `docs/phase2-comparison-report.md` kèm bảng kết luận đạt/không đạt, median ± độ lệch và mục Hạn chế của thí nghiệm |

> **Giao thức Đo chung trên Kaggle (áp dụng cho `E2`–`E6`):** reset dữ liệu (`schema.sql` + `seed.sql`, `FLUSHALL` Redis) trước mỗi lần chạy → warm-up `60s` (loại bỏ) → chạy lặp `n >= 3`, báo cáo median ± độ lệch → xen kẽ Phase 1 (`phase1-baseline` `be5eb8a`) / Phase 2 (A-B-A-B) trong cùng một phiên với **cùng `-Xms/-Xmx`** → ghi môi trường (`nproc`, `lscpu`, `free -m`, phiên bản JDK/MySQL/Redis/k6) → lấy mẫu CPU/RAM theo tiến trình (kể cả k6, vì k6 chạy chung 4 vCPU với hệ thống) → tính goodput → đối chiếu **Ngưỡng Đạt** đã chốt cho từng `E`. Lỗi MySQL chậm/mất kết nối nằm ngoài phạm vi Kaggle (kiểm chứng local nếu cần).

### 8.3. Quản trị Rủi ro Kỹ thuật

| Rủi ro | Tác động | Biện pháp phòng ngừa & Fallback |
| :--- | :--- | :--- |
| **Vi phạm luật `ArchitectureTest`** | Build test fail khi merge | Cấm service import Web/JPA/Redis; mọi adapter cài ở `platform/*` qua interface port. |
| **Deadlock / Chờ khóa lâu khi món nóng** | Giảm throughput checkout | Lock Ordering (`foodId` tăng dần), giữ transaction ngắn (không BCrypt trong TX), retry hữu hạn ngoài TX. |
| **Nested Retries & Retry Storm** | Nhân bội độ trễ, đánh sập backend khi đang hồi phục | Áp dụng Single-Layer Retry Ownership (Hợp đồng `6.5`), `Exponential Backoff + Full Jitter`, `Retry Budget <= 20%`, tôn trọng `Retry-After` và không retry `4xx`/`429`/`503` ở Gatekeeper. |
| **Cache stale / Race reader nạp giá trị cũ** | Hiển thị sai thực đơn/giá | Chỉ cache DTO immutable sau `AFTER_COMMIT`, thêm version counter + TTL ngắn (`30–60s`), `reserveStock` luôn đọc DB thật. |
| **Chặn nhầm `X-Forwarded-For` tại Gatekeeper** | Đếm chung tất cả user vào 1 IP | Gatekeeper strip header giả từ ngoài, gắn IP thật kèm `X-Gateway-Signature` HMAC; backend chỉ tin header có chữ ký hợp lệ. |
| **Redis gặp sự cố** | Gián đoạn đọc thực đơn | `MenuQueryService` fallback fail-fast về MySQL có giới hạn kết nối khi Redis timeout/lỗi. |
