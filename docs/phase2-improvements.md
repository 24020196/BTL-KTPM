# Kế hoạch Triển khai Phase 2 — Dự án ByteMe (`org.example`, Nhóm 4 Thành viên)

> [← Quay lại README chính](../README.md) | [Xem Codebase Log](./logs/codebase-log.md) | [Xem Workload Checklist](./logs/workload-checklist.md) | [Nghiên cứu Design Patterns](./design-pattern-research.md) | [Baseline k6 Phase 1](../kaggle/results/phase1-baseline/README.md)

## Mục lục

- [Phần 1: Tổng quan Phase 2 & Mốc Baseline k6 Phase 1](#phần-1-tổng-quan-phase-2--mốc-baseline-k6-phase-1)
- [Phần 2: Mục 2 — Đặt hàng đúng khi đông người](#phần-2-mục-2--đặt-hàng-đúng-khi-đông-người)
- [Phần 3: Mục 3 — Thực đơn tải nhanh hơn (Cache-Aside & Logical CQRS)](#phần-3-mục-3--thực-đơn-tải-nhanh-hơn-cache-aside--logical-cqrs)
- [Phần 4: Mục 4 — Đăng nhập không làm chậm cả web (Bulkhead, Rate Limiting & Load Shedding)](#phần-4-mục-4--đăng-nhập-không-làm-chậm-cả-web-bulkhead-rate-limiting--load-shedding)
- [Phần 5: Mục 5 — Bảo vệ Server với Gatekeeper Pattern (Container Riêng)](#phần-5-mục-5--bảo-vệ-server-với-gatekeeper-pattern-container-riêng)
- [Phần 6: Giao ước Kỹ thuật Dùng chung (Shared Contracts & Luật ArchUnit)](#phần-6-giao-ước-kỹ-thuật-dùng-chung-shared-contracts--luật-archunit)
- [Phần 7: Kế hoạch Phân công Nhóm 4 Thành viên & Lộ trình 4 Tuần](#phần-7-kế-hoạch-phân-công-nhóm-4-thành-viên--lộ-trình-4-tuần)
- [Phần 8: Kế hoạch Kiểm chứng Trước/Sau trên Kaggle CPU (k6) & Quản trị Rủi ro](#phần-8-kế-hoạch-kiểm-chứng-trướcsau-trên-kaggle-cpu-k6--quản-trị-rủi-ro)

---

## Phần 1: Tổng quan Phase 2 & Mốc Baseline k6 Phase 1

### 1.1. Phân tích hiện trạng & khoảng trống từ Phase 1

Dự án **ByteMe** (`org.example:byteme`, Spring Boot `3.5.16`, Java `21`, MySQL `8.4`, JWT `RS256`, 18 Use Cases `UC01`–`UC18`) ở Phase 1 (baseline commit `be5eb8a`) mới giải quyết nghiệp vụ tuần tự và đạt các mốc đo tải sau trên Kaggle CPU (4 vCPU, 30 GB RAM, k6 50→200→500 VUs):

- **Baseline k6 Phase 1 (`kaggle/results/phase1-baseline/README.md`):** `18.029 requests`, `0%` lỗi, throughput trung bình `~99 RPS` (đỉnh `162 RPS`), `P50 = 1,16 s`, **`P95 = 8,56 s`** (vượt ngưỡng `< 500 ms`), **`P99 = 10,02 s`** (vượt ngưỡng `< 1.200 ms`).

Đối chiếu trực tiếp với [docs/design-pattern-research.md](./design-pattern-research.md), Phase 2 giải quyết 4 bài toán chất lượng (Mục 2–5) theo kiến trúc tinh gọn sau:

| Mục tiêu Phase 2 | Hiện trạng trong mã nguồn (`be5eb8a`) | Vấn đề khi tải cao / đồng thời | Giải pháp hiện hành Phase 2 |
| :--- | :--- | :--- | :--- |
| **Mục 2: Đặt hàng đúng khi đông người** | `FoodService.reserveStock` đọc `findById` không khóa; `OrderService.create` duyệt map giỏ chưa sort `foodId` | Lost update bán vượt tồn kho; deadlock khi mua ngược thứ tự; hủy/checkout đúp hoàn kho hoặc tạo 2 đơn | **Pessimistic Locking (`SELECT ... FOR UPDATE`)** + **Lock Ordering** + **Unit of Work/Transaction** + **Backend DB Transient Retry (`TransientRetryExecutor`)** |
| **Mục 3: Thực đơn tải nhanh hơn** | `FoodController` → `FoodService` → `FoodRepository.findActive/searchActive` truy vấn thẳng MySQL mỗi lượt; chưa có cache | `P95 = 8,56s`; đọc lặp liên tục danh mục & chi tiết món tạo áp lực không cần thiết lên DB | **Cache-Aside (Redis)** (TTL + jitter + evict `AFTER_COMMIT`) + **Logical CQRS** (`MenuQueryService` giữ sạch `ArchitectureTest`) |
| **Mục 4: Đăng nhập không làm chậm cả web** | `LoginIpFilter` + `LoginRateLimiter` chỉ chặn `/api/auth/token` trong RAM một node; `/api/auth/register` chưa giới hạn; chưa có bulkhead quanh `BCryptPasswordHasher` | Flood đăng nhập/đăng ký tốn CPU BCrypt làm chậm lan sang luồng đọc thực đơn và checkout | **Bulkhead** cài bằng **Decorator GoF (`BulkheadPasswordHasher` + `Semaphore`)** + mở rộng **Rate Limiting** (`/register` + Redis shared quota) + **Load Shedding** (`503 AUTH_BUSY`) |
| **Mục 5: Bảo vệ server** | `compose.yaml` chỉ có `mysql` + `backend`; `SecurityConfiguration` nằm chung JVM với `DB_PASSWORD` và `.local/private.pem` | Bề mặt tấn công trực diện vào service nắm giữ DB credentials và JWT private key | Tách container **`byteme-gatekeeper`** (Spring Cloud Gateway) ở `public-net`; cô lập `byteme-backend`, `mysql`, `redis` trong `internal-net`; Gatekeeper **chỉ giữ `public.pem`** |

### 1.2. Kiến trúc Đích ByteMe Phase 2

```mermaid
flowchart LR
    C["Client / k6 (0 HTTP Retry)"] --> GK["byteme-gatekeeper (Spring Cloud Gateway - public-net :8080)"]
    GK -->|"Verify JWT (public.pem), Body Limit, Edge IP Quota, Signed Headers (0 Edge Retry)"| APP["byteme-backend (Spring Boot 3.5.16 - internal-net)"]
    GK -.->|"Shared Edge Quota"| RD["byteme-redis (Redis 7 - internal-net)"]
    APP -->|"Auth Bulkhead (BulkheadPasswordHasher + Semaphore)"| AUTH["BCryptPasswordHasher & RS256 (private.pem)"]
    APP -->|"Command Side (Pessimistic Lock, Lock Ordering, TransientRetryExecutor)"| DB["byteme-mysql (MySQL 8.4 - 7 bảng - internal-net)"]
    APP -->|"Query Side (Cache-Aside MenuQueryService + AFTER_COMMIT Evict)"| RD
    APP -->|"Query Side Fallback / Miss"| DB
```

---

## Phần 2: Mục 2 — Đặt hàng đúng khi đông người

Mục 2 triển khai đầy đủ các kỹ thuật lõi trong Phần 2 của [docs/design-pattern-research.md](./design-pattern-research.md) để bảo vệ các bất biến: không bán vượt tồn kho, một lần hủy chỉ hoàn kho một lần, giỏ không bị checkout hai lần, cập nhật giỏ không mất khi checkout, admin sửa món không ghi đè tồn kho, và snapshot `food_name`/`unit_price` nhất quán.

### 2.1. Pessimistic Locking (Cơ chế khóa chính)

- **Nguyên tắc kiến trúc (`ArchitectureTest`):** Các annotation `@Lock(LockModeType.PESSIMISTIC_WRITE)` và `SELECT ... FOR UPDATE` **chỉ đặt trong gói `org.example.repository`**, không để `service` import `jakarta.persistence` hay `org.springframework.data`.
- **Bao phủ toàn bộ các đường ghi đồng thời:**
  1. `CartRepository.findByUserIdForUpdate(Long userId)`: khóa hàng `carts` ngay khi thêm/sửa/xóa món trong giỏ (`CartService`) và khi bắt đầu checkout (`OrderService.create`). Khi khách chưa có giỏ, `CartService.addToCart` luôn khóa `UserRepository.findByIdForUpdate(userId)` trước `cartRepository.findByUserIdForUpdate(userId)` để vừa tránh gap-lock deadlock khi tạo giỏ mới, vừa tránh stale snapshot dưới `REPEATABLE READ`.
  2. `FoodRepository.findByIdForUpdate(Long id)` / `findAllByIdInForUpdateOrderByIdAsc(List<Long> ids)`: khóa dòng `foods` trước khi trừ kho (`reserveStock`), hoàn kho (`releaseStock`), và **kể cả đường ghi Admin** (`FoodService.updateFood`, `deleteFood`) để tránh admin ghi đè mất lượt trừ kho vừa xảy ra.
  3. `OrderRepository.findByIdForUpdate(Long id)`: khóa hàng `orders` trước khi kiểm tra trạng thái hợp lệ trong `cancel`, `confirm`, `updateStatus` — chặn tuyệt đối tình huống hai request cùng hủy một đơn dẫn đến hoàn kho 2 lần.

### 2.2. Lock Ordering (Chống Deadlock)

- Áp dụng quy ước thứ tự khóa thống nhất trên toàn bộ hệ thống:
  **`User (khi tạo giỏ) → Cart → Order (đã tồn tại) → Food theo id tăng dần`**
- Trước khi gọi `reserveStock` khi tạo đơn hoặc `releaseStock` khi hủy đơn, toàn bộ danh sách `foodId` được lọc trùng và sắp xếp tăng dần (`distinct().sorted()`).
- **Lưu ý InnoDB FK:** Khóa ghi (`X-lock`) các hàng `foods` phải được lấy **trước** khi insert `order_items` có khóa ngoại trỏ sang `foods`, tránh hai transaction giữ `S-lock` rồi cùng nâng cấp lên `X-lock` gây deadlock.

### 2.3. Unit of Work & Transaction Boundary

- Giữ nguyên ranh giới `@Transactional` ở điểm vào ngoài cùng của `OrderService` (`create`, `cancel`, `confirm`, `updateStatus`), `CartService` và `FoodService`.
- **Tuyệt đối không dùng `REQUIRES_NEW`** cho `reserveStock` hay `clearCart` (phá vỡ tính nguyên tử All-or-Nothing).
- Khi xảy ra deadlock hoặc lock wait timeout (`PessimisticLockingFailureException` / `PessimisticLockException` / `LockTimeoutException`), transaction tự rollback và lớp `TransientRetryExecutor` bọc **bên ngoài** `@Transactional` thực hiện thử lại hữu hạn (chi tiết tại Mục `2.4`); nếu vẫn vượt ngưỡng mới để `GlobalErrors` trả `409 CONCURRENT_UPDATE`.

### 2.4. Retry Pattern chuẩn Azure (Single-Layer tại Backend DB)

Áp dụng mô hình [Microsoft Azure Architecture — Retry Pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/retry) có kiểm soát nghiêm ngặt để xử lý xung đột khóa tạm thời ở DB mà không gây bão thử lại (**Retry Storm**) hay thử lại lồng nhau (**Nested Retries**):

```mermaid
flowchart TD
    CTRL["Controller (Order / Cart / Food)\nngoài @Transactional"] --> EXEC["TransientRetryExecutor"]
    EXEC --> TX["Service (@Transactional + PESSIMISTIC_WRITE)"]
    TX -- "Thành công" --> OK["Trả kết quả HTTP 2xx"]
    TX -- "Lỗi nghiệp vụ 4xx / Integrity" --> CANCEL["1. Cancel ngay lập tức (0 retry)"]
    TX -- "PessimisticLock / LockTimeout / QueryTimeout" --> CHECK{"Trong maxAttempts (3) &\nRetry Budget (<= 20%)?"}
    CHECK -- "Còn" --> WAIT["2. Retry after delay\n(Exponential Backoff 50..500ms + Full Jitter,\nLog WARN, tăng byteme.retry.attempts)"] --> TX
    CHECK -- "Cạn lượt / Vượt Budget" --> ERR["Dừng & Trả 409 CONCURRENT_UPDATE\n(Log ERROR, tăng byteme.retry.exhausted / budget_rejected)"]
```

- **Single-Layer Retry Ownership (Retry chỉ dừng ở Tầng Backend DB):**
  - **Tầng Backend DB (`TransientRetryExecutor` ở `org.example.platform.resilience`):** Bọc qua `ObjectProvider<TransientRetryExecutor>` tại `OrderController`, `CartController`, `FoodController` (**bên ngoài `@Transactional`**).
    - **Anti-Nested-Retry Guard:** Kiểm tra `TransactionSynchronizationManager.isActualTransactionActive()` và `ThreadLocal<Boolean>` để đảm bảo không bao giờ retry bên trong một transaction đang mở hoặc lồng hai `TransientRetryExecutor`.
    - **Cancel ngay lỗi không phải tạm thời:** Mọi `BusinessException` (`400`, `403`, `404`, `409` nghiệp vụ như `INSUFFICIENT_STOCK`/`FOOD_UNAVAILABLE`/`INVALID_ORDER_TRANSITION`), `DataIntegrityViolationException`, `ServiceUnavailableException`, `AuthenticationCapacityExceeded`, `IllegalArgumentException` và mọi lỗi không thuộc nhóm transient DB đều bị hủy ngay ở lần thử đầu tiên (`0` retry).
    - **Retry có điều kiện với lỗi DB tạm thời:** Chỉ thử lại cho `PessimisticLockingFailureException`, `PessimisticLockException`, `LockTimeoutException`, `QueryTimeoutException`, `TransientDataAccessResourceException` với `maxAttempts = 3`, `baseDelay = 50ms`, `maxDelay = 500ms`, **Exponential Backoff + Full Jitter**, và cửa sổ trượt **Retry Budget** (`retryBudgetRatio = 0.20`, `budgetWindowMs = 10000`, `minRetriesPerWindow = 10`).
    - **Logging & Metrics:** Ghi `WARN` ở các lượt retry trung gian, `ERROR` khi cạn lượt/vượt budget; xuất Micrometer metrics `byteme.retry.attempts`, `byteme.retry.succeeded`, `byteme.retry.exhausted`, `byteme.retry.budget_rejected`.
  - **Tầng Gatekeeper & Client/k6 (0 HTTP Retry):** Do hệ thống **không** dùng cơ chế idempotency cho `POST /api/orders`, việc retry từ ngoài mạng khi gặp `502`/`504`/timeout sau khi DB đã commit có thể tạo đơn trùng. Vì vậy Gatekeeper chạy 1 route pass-through duy nhất (không gắn `Retry` filter) và kịch bản k6 gửi request HTTP trực tiếp (`0` client retry), giữ nguyên toàn bộ ranh giới Retry tại tầng Backend DB.
  - **Tầng Redis Cache (`MenuQueryService` / `RedisMenuCacheAdapter`):** Giữ **fail-fast fallback** về MySQL khi Redis mất kết nối/timeout, không chạy retry loop.

---

## Phần 3: Mục 3 — Thực đơn tải nhanh hơn (Cache-Aside & Logical CQRS)

### 3.1. Cache-Aside với Redis + Tách nội bộ `MenuItemView` & `Stock` (Phương án 1)

- **Phạm vi ưu tiên:** `GET /api/foods` (`getActiveFoods(categoryId)`) và `GET /api/foods/{id}` (`getFoodById(id)`) — không cache tràn lan `GET /api/foods/search?q=...` để tránh bùng nổ key.
- **Chốt hợp đồng `stockQuantity` (Phương án 1 — Không phá `openapi.yaml` & test Phase 1):**
  - **API đầu ra giữ nguyên `FoodDto`** (`id`, `categoryId`, `name`, `description`, `price`, `imageUrl`, `stockQuantity`, `status`), bảo toàn 100% tương thích với `openapi.yaml`, `FoodServiceTest`, `FoodCartSecurityTest` và `scripts/test-endpoints.py`.
  - **Bên trong `MenuQueryService` tách thành 2 tầng đọc/cache độc lập:**
    1. **Metadata thực đơn (`MenuItemView`):** Gồm `id`, `categoryId`, `name`, `description`, `price`, `imageUrl`, `status`. Cache trong Redis (`byteme:menu:meta:v{ver}:all`, `:cat:{id}`, `byteme:menu:meta:v{ver}:detail:{foodId}`; đọc `ver` trước khi đọc DB, `ver = -1` thì bỏ qua cache) với **TTL dài `60s` + jitter `10s`**, **chỉ evict `AFTER_COMMIT` khi `ADMIN` tạo/sửa/ngừng bán món (`MenuChangedEvent`)** — nhờ đó checkout liên tục không làm mất cache metadata.
    2. **Tồn kho hiển thị (`foodId → stockQuantity`):** Cache riêng với **TTL ngắn `3s`** (`byteme:menu:stock:all`, `byteme:menu:stock:{foodId}`), evict `AFTER_COMMIT` theo `StockChangedEvent`, rồi ghép với `MenuItemView` để trả về `FoodDto`. `stock:all` luôn chứa toàn bộ món đang bán (danh sách theo danh mục không ghi đè); map thiếu id thì đọc lại DB.
  - **Bất biến tuyệt đối:** `FoodService.reserveStock` và kiểm tra chốt đơn (`POST /api/orders`) **tuyệt đối không đọc từ cache**, luôn khóa dòng trực tiếp trên MySQL (`SELECT ... FOR UPDATE`).
- **Luồng Evict sau Commit & Chống Stampede/Outage:**
  - Cache chỉ lưu immutable DTO/record (không bao giờ lưu JPA Entity), thêm jitter vào TTL chống Cache Stampede, và fallback fail-fast về MySQL khi Redis lỗi.
  - Command Side (`FoodService`, `OrderService`) phát Domain Event (`MenuChangedEvent`, `StockChangedEvent`); `MenuCacheInvalidationListener` dùng `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` chỉ xóa key tồn kho liên quan và tăng `INCR byteme:menu:meta:version` **sau khi transaction ngoài cùng commit thành công**.

### 3.2. Logical CQRS (Tuân thủ 100% ArchUnit)

```mermaid
flowchart TD
    FC["FoodController & OrderController"] -->|"POST / PUT / DELETE"| CMD["Command Side: FoodService, CartService, OrderService"]
    FC -->|"GET /api/foods, /api/foods/{id}"| QRY["Query Side: MenuQueryService (Read-Only)"]

    CMD -->|"Write + Pessimistic Lock"| DBW["MySQL 8.4"]
    CMD -->|"MenuChangedEvent (Admin)"| EVTM["AFTER_COMMIT: INCR meta version"]
    CMD -->|"StockChangedEvent (Order/Stock)"| EVTS["AFTER_COMMIT: DEL stock keys"]
    EVTM --> RDM["Redis: MenuItemView Metadata Cache (60s + jitter)"]
    EVTS --> RDS["Redis: Stock Cache (3s)"]

    QRY -->|"1a. Read MenuItemView"| RDM
    QRY -->|"1b. Read Stock Snapshot"| RDS
    RDM -- "Miss" --> DBR["MySQL 8.4"]
    RDS -- "Miss" --> DBR
    QRY -->|"2. Merge MenuItemView + Stock -> FoodDto"| FC
```

- Tách rõ read facade **`MenuQueryService`** (tổng hợp nội bộ `MenuItemView` + `stock` thành `FoodDto`) khỏi Command Side **`FoodService`** (tạo/sửa/xóa/trừ kho/hoàn kho), không cần tách database riêng hay broker bất đồng bộ ở quy mô một nhà hàng.
- Cả Command Service và Query Service đều nằm trong `org.example.service` và chỉ giao tiếp qua interface repository/cache port thuần Java (`MenuCachePort`) → **giữ pass 100% `ArchitectureTest`**.
- `FoodRepository` giữ `findAllActive()` và `findActiveByCategory(categoryId)` phục vụ `MenuQueryService`; schema MySQL giữ nguyên 7 bảng gốc không thêm composite index hay script nâng cấp ngoài `schema.sql` (các kết quả khảo sát `EXPLAIN ANALYZE` được lưu tham khảo tại [docs/phase2-explain.md](./phase2-explain.md) và [kaggle/index/README.md](../kaggle/index/README.md)).

---

## Phần 4: Mục 4 — Đăng nhập không làm chậm cả web (Bulkhead, Rate Limiting & Load Shedding)

### 4.1. Bulkhead bằng Decorator GoF quanh `PasswordHasher`

- **Thiết kế sát code (`AdapterConfiguration.java` & `BCryptPasswordHasher.java`):**
  - **`BulkheadPasswordHasher`** trong `org.example.platform.security` triển khai cùng interface `org.example.service.PasswordHasher`.
  - Bên trong dùng `java.util.concurrent.Semaphore(maxConcurrent)` với **`tryAcquire()` không chờ** (fail-fast):
    - Nếu không còn permit → ném ngay `AuthenticationCapacityExceeded` (không giữ servlet thread xếp hàng chờ BCrypt).
    - Nếu giành được permit → gọi `delegate.hash(...)` hoặc `delegate.matches(...)`, bắt buộc `release()` trong khối `finally`.
  - `AdapterConfiguration.passwordHasher(...)` bọc `BCryptPasswordHasher` bằng `BulkheadPasswordHasher` với tham số cấu hình `${AUTH_BCRYPT_MAX_CONCURRENT:8}` và xuất Micrometer metrics `auth.bcrypt.active`, `auth.bcrypt.rejected.503`.
  - **Lợi ích kép:** Cả `LoginService` (kể cả đường `dummyHash` khi email không tồn tại) lẫn `RegisterService` đều được bảo vệ tự động mà **không sửa 1 dòng code trong `org.example.service`**, đảm bảo pass 100% `ArchitectureTest`.

### 4.2. Rate Limiting (Chống lạm dụng + Bảo vệ `/register`)

- **Nâng cấp `LoginIpFilter` & `LoginRateLimiter`:**
  1. Bao phủ cả `POST /api/auth/token` (`LOGIN_RATE_LIMITED`) lẫn `POST /api/auth/register` (`REGISTER_RATE_LIMITED`).
  2. Hỗ trợ backend đếm phân tán trên **Redis** (`RedisRateLimitStore` qua Lua script nguyên tử, fail-fast fallback sang `InMemoryRateLimitStore` khi Redis lỗi) thông qua cờ `byteme.rate-limit.redis-enabled`.
  3. **Trust Boundary cho IP (`ClientIpResolver`):** Chỉ đọc `X-Real-Client-Ip`/`X-Forwarded-For` khi `byteme.gateway.trust-forwarded-headers=true` và xác thực khớp chữ ký HMAC-SHA256 `X-Gateway-Signature` + `X-Gateway-Timestamp` từ Gatekeeper, tránh giả mạo header để né quota IP.
  4. Trả chuẩn `429 Too Many Requests` (`LOGIN_RATE_LIMITED` / `REGISTER_RATE_LIMITED`, kèm `Retry-After` và `Cache-Control: no-store`) và ghi Micrometer counter `auth.rate_limit.429`.

### 4.3. Load Shedding (Trả `503 AUTH_BUSY` & Bảo vệ Thực đơn)

- **Tầng xác thực (`AuthErrors` & Filter):** Ánh xạ `AuthenticationCapacityExceeded` sang **`503 Service Unavailable`** với mã lỗi `AUTH_BUSY`, `Cache-Control: no-store`, header `Retry-After`.
- **Tầng biên / Web Adapter (`LoadSheddingFilter`):** Giới hạn tổng số request đồng thời vào nhóm auth (`/api/auth/token`, `/api/auth/register`, mặc định `${AUTH_MAX_IN_FLIGHT:16}`) bằng `Semaphore`, tách riêng với nhóm đọc thực đơn/đặt hàng (`GET /api/foods`, `POST /api/orders`) và xuất Micrometer metrics `auth.load_shedding.active`, `auth.load_shedding.rejected.503`.
- **Quy tắc báo cáo tải:** Mọi benchmark k6 Phase 2 phải tách rõ số lượng `2xx` thành công, `429` có chủ đích (vượt quota) và `503` có chủ đích (quá tải năng lực).

---

## Phần 5: Mục 5 — Bảo vệ Server với Gatekeeper Pattern (Container Riêng)

### 5.1. Tách Container `byteme-gatekeeper` & Cô lập Mạng trong `compose.yaml`

| Service / Container | Network Docker | Port Expose | Tài nguyên / Bí mật được cấp |
| :--- | :--- | :---: | :--- |
| **`byteme-gatekeeper`** *(Spring Cloud Gateway)* | `public-net` + `internal-net` | `127.0.0.1:${SERVER_PORT:-8080}:8080` | **Chỉ mount `public.pem` (read-only)** để verify JWT RS256 + kết nối `redis` cho edge rate limit. **KHÔNG có `private.pem`, KHÔNG có `DB_URL`/`DB_USERNAME`/`DB_PASSWORD`.** |
| **`byteme-backend`** *(ByteMe Spring Boot)* | `internal-net` (`internal: true`) | Chỉ mở nội bộ `8080` | Giữ `private.pem` (ký JWT khi login), kết nối `mysql` và `redis`, giữ kiểm tra BOLA ownership ở `service`. |
| **`mysql`** (`mysql:8.4`) | `internal-net` (`internal: true`) | Chỉ mở nội bộ `3306` | Lưu trữ 7 bảng MySQL ByteMe. |
| **`redis`** (`redis:7-alpine`) | `internal-net` (`internal: true`) | Chỉ mở nội bộ `6379` | Shared Rate Limit, Cache-Aside `MenuQueryService`. |

### 5.2. Chuỗi Kiểm soát Biên của Gatekeeper

1. **Sanitize & Boundary Protection (`HeaderSanitizationFilter`, `RequestBodySizeLimitFilter`):** Xóa sạch mọi header nội bộ giả mạo từ ngoài (`X-Gateway-Signature`, `X-Gateway-Timestamp`, `X-Correlation-Id`, `X-Real-Client-Ip`); giới hạn kích thước request body (mặc định ≤ 1 MB, trả `413 PAYLOAD_TOO_LARGE` cho cả `Content-Length` lẫn chunked stream).
2. **Edge IP Rate Limit (`EdgeRateLimitFilter`):** Chặn sớm IP spam vào `/api/auth/**` hoặc `/api/foods/search` (`429 EDGE_RATE_LIMITED`) qua `RedisEdgeRateLimitStore` (fail-fast fallback sang `InMemoryEdgeRateLimitStore`) trước khi chạm `byteme-backend`.
3. **Edge JWT RS256 Verification (`EdgeJwtVerificationFilter` + `PublicKeyJwtVerifier`):** Với các route yêu cầu đăng nhập (`/api/cart/**`, `/api/orders/**`, `POST/PUT/DELETE /api/foods/**`, `/actuator/metrics/**`), Gatekeeper kiểm tra chữ ký RS256 bằng `public.pem`, `iss`, `aud`, `exp` và `role` ngay tại biên → từ chối sớm `401 UNAUTHENTICATED` token rác.
4. **Trusted Forwarding & Chống Bypass (`TrustedForwardingFilter` + `InternalGatewayFilter`):** Gatekeeper gắn `X-Correlation-Id`, `X-Real-Client-Ip`, `X-Gateway-Timestamp` và chữ ký HMAC `X-Gateway-Signature` (`GATEWAY_SHARED_SECRET`). Phía `byteme-backend` kiểm tra chữ ký này trên mọi đường dẫn (gồm `/actuator/health/**`) khi `byteme.gateway.enforce-internal-auth=true` (tắt ở local/MockMvc qua cấu hình mặc định `false`); mọi kiểm tra sở hữu dữ liệu (`OrderService.requireOwner`) vẫn giữ tại backend.
5. **Pass-Through không Retry tại Biên (Single-Layer Retry):** Gatekeeper dùng duy nhất 1 route pass-through `byteme-backend` không gắn `Retry` filter, giữ nguyên status và header `Retry-After` khi backend trả `429`/`503` (hoặc `502`/`504`) để bảo toàn tính an toàn của `POST /api/orders` và tránh Nested Retries.

### 5.3. Đồng bộ Triển khai Docker Compose và Kaggle CPU

- **Trên Docker Compose (`compose.yaml`):** Khởi chạy đầy đủ 4 container (`byteme-gatekeeper`, `byteme-backend`, `mysql`, `redis`) tách 2 vùng mạng `public-net` và `internal-net`.
- **Trên Kaggle CPU (`kaggle/script/byteme_kaggle_benchmark.ipynb`):** Do Kaggle Notebook không chạy Docker daemon, đóng gói `kaggle/dataset/` gồm **4 file** (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`), cài đặt thêm `redis-server` (qua `apt-get`), và chạy song song 4 tiến trình trên cùng cấu hình 4 vCPU / 30 GB RAM:
  - `mysql` (port `3306`) + `redis-server` (port `6379`)
  - `application.jar` (`byteme-backend`, lắng nghe port nội bộ `8081`)
  - `gatekeeper.jar` (`byteme-gatekeeper`, lắng nghe port `8080`, chỉ đọc `public.pem`) → k6 bắn vào `:8080` để đo đạc đúng kiến trúc **Client → Gatekeeper → Backend → Redis/MySQL**.

---

## Phần 6: Giao ước Kỹ thuật Dùng chung (Shared Contracts & Luật ArchUnit)

### 6.1. Hợp đồng Schema (Không thêm Flyway — giữ `schema.sql` 7 bảng gốc)

- **Chiến lược đã chốt (`Không thêm Flyway`):** Giữ nguyên cơ chế `spring.jpa.hibernate.ddl-auto: none` và khởi tạo trực tiếp từ [`src/main/resources/db/schema.sql`](../src/main/resources/db/schema.sql) gồm **7 bảng nghiệp vụ gốc** (`users`, `categories`, `foods`, `carts`, `cart_items`, `orders`, `order_items`), tương thích hoàn toàn với [`DatabaseDesignTests.java`](../src/test/java/org/example/DatabaseDesignTests.java), `compose.yaml` và Kaggle.
- Không thêm bảng, cột phiên bản/revision, check constraint phụ hay composite index ngoài 7 bảng gốc (`LOG-TV1-002`..`004`).

*(Lưu ý: khi thay đổi `schema.sql`, luôn chạy lại `DatabaseDesignTests` để bảo đảm dữ liệu mẫu `seed.sql` và toàn bộ ràng buộc UNIQUE/FK/CHECK vẫn pass.)*

### 6.2. Hợp đồng Redis Keys

| Key Pattern | TTL / Kiểu | Chủ sở hữu | Mục đích |
| :--- | :--- | :---: | :--- |
| `byteme:menu:meta:version` | Counter `Long` (không TTL) | TV2 | Version tăng sau commit khi ADMIN đổi món (`MenuChangedEvent`) |
| `byteme:menu:meta:v{ver}:all` / `:cat:{id}` | JSON immutable `List<MenuItemView>`, TTL `60s` + jitter | TV2 | Cache metadata danh sách thực đơn đang bán |
| `byteme:menu:meta:v{ver}:detail:{foodId}` | JSON immutable `MenuItemView`, TTL `60s` + jitter | TV2 | Cache metadata chi tiết món ăn |
| `byteme:menu:stock:all` / `byteme:menu:stock:{foodId}` | `Map<Long, Integer>` / `Integer`, TTL `3s` | TV2 | Cache tồn kho hiển thị ngắn hạn, evict theo `StockChangedEvent` |
| `byteme:rl:ip:{route}:{ip}` / `:email:{hash}` | Counter/Bucket theo window | TV3 & TV4 | Shared rate limiting login, register & edge |

### 6.3. Hợp đồng Domain Events (`AFTER_COMMIT`) & Extended HTTP Errors

- **Domain Events (thuần Java record trong `org.example.shared.api`):** `MenuChangedEvent(Long foodId)` và `StockChangedEvent(List<Long> foodIds)` phát từ `FoodService`/`OrderService` (TV1), lắng nghe bởi `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` ở `MenuCacheInvalidationListener` (TV2).
- **Extended Error Codes (`ErrorCodes` & `ApiError`):**
  - `409 CONFLICT`: `INSUFFICIENT_STOCK`, `FOOD_UNAVAILABLE`, `CONCURRENT_UPDATE`.
  - `429 TOO_MANY_REQUESTS`: `LOGIN_RATE_LIMITED`, `REGISTER_RATE_LIMITED`, `EDGE_RATE_LIMITED` (kèm `Retry-After`).
  - `503 SERVICE_UNAVAILABLE`: `AUTH_BUSY`, `SERVICE_OVERLOADED` (kèm `Retry-After` và `Cache-Control: no-store`).

### 6.4. Checklist Tuân thủ 5 Luật `ArchitectureTest.java`

1. Không import `org.springframework.web.*`, `jakarta.servlet.*`, `org.springframework.data.*`, `jakarta.persistence.*`, `org.hibernate.*`, `java.sql.*`, `io.lettuce.*`, `redis.clients.*` vào bất kỳ class nào trong `org.example.service`.
2. Không gọi `flush`/`saveAndFlush` của `JpaRepository` trong `service` (phải bọc trong method repository).
3. `controller` không phụ thuộc trực tiếp vào `repository`.
4. `repository` và `service` không phụ thuộc vào `controller`.
5. Adapter cache (`Redis`), bulkhead (`BulkheadPasswordHasher`) và retry (`TransientRetryExecutor`) cài đặt ở `org.example.platform.*` thông qua interface/ranh giới ngoài `org.example.service`.

### 6.5. Hợp đồng Retry Policy (Single-Layer tại Backend DB)

| Nhóm lỗi / Tình huống | Tầng được phép Retry | Chiến lược chuẩn | Giới hạn & Chống Nested Retries |
| :--- | :---: | :--- | :--- |
| `4xx` nghiệp vụ (`400`, `401`, `403`, `404`, `409` nghiệp vụ) & `OptimisticLock*` | **Không tầng nào** | **Cancel** ngay lập tức | Tuyệt đối không retry ở Gatekeeper, Backend lẫn Client |
| Lỗi khóa bi quan / timeout DB tạm thời (`PessimisticLockingFailureException`, `LockTimeoutException`, `QueryTimeoutException`) | **Backend (TV1)** ngoài `@Transactional` | **Retry after delay** (`Exponential Backoff + Full Jitter`) | `maxAttempts = 3`, `50ms..500ms`, Retry Budget `<= 20%`; Repository/JDBC fail-fast bên dưới; chặn nested retry |
| Lỗi Redis Cache tạm thời | **Không retry loop (TV2)** | Fail-fast fallback về MySQL | Không kéo dài tail latency trên đường đọc |
| Lỗi biên/mạng, `502`/`504`, `429`, `503` tại Gatekeeper & Client/k6 | **Không tầng nào (0 HTTP retry)** | Pass-through nguyên trạng | Gatekeeper không gắn `Retry` filter; Client/k6 gửi HTTP trực tiếp để tránh trùng đơn & Nested Retries |

---

## Phần 7: Kế hoạch Phân công Nhóm 4 Thành viên & Lộ trình 4 Tuần

### 7.1. Bảng Tổng quan Phân công (Nhóm 4 Thành viên)

| Thành viên | Mục phụ trách | Phạm vi chính hiện hành | Nhánh tham chiếu |
| :--- | :---: | :--- | :--- |
| **Thành viên 1** | **Mục 2 (Lõi) + Backend DB Retry** | Đặt hàng đúng khi đông người (`PESSIMISTIC_WRITE` + Lock Ordering `User → Cart → Order → Food ASC` + Transaction + `OrderConcurrencyTest` 9 kịch bản) **+ `TransientRetryExecutor` (`byteme.retry.*`, `RetryPolicyTest`) giới hạn ở tầng Backend DB** | `feat/tv1-order-concurrency` |
| **Thành viên 2** | **Mục 3 (Cache & CQRS)** | Thực đơn tải nhanh hơn (Cache-Aside tách `MenuItemView` + `stock`, `AFTER_COMMIT` invalidation, `MenuQueryService` Logical CQRS, tách query `FoodRepository`, `MenuCacheAndQueryTest`); tư liệu khảo sát index lưu tham khảo ở `docs/phase2-explain.md` & `kaggle/index/` | `feat/tv2-menu-cache-cqrs` |
| **Thành viên 3** | **Mục 4 + Kịch bản k6 Mixed-Load** | Đăng nhập không làm chậm cả web (`BulkheadPasswordHasher` + `Semaphore`, Rate Limiting `/token` & `/register` + Redis, Load Shedding `503 AUTH_BUSY`, `AuthResilienceTest`) **+ kịch bản `k6-mixed-load.js` (4 kịch bản gọi HTTP trực tiếp) & khung báo cáo tách `2xx`/`429`/`503`** | `feat/tv3-auth-bulkhead-k6` |
| **Thành viên 4** | **Mục 5 + Hạ tầng Kaggle & ZAP** | Bảo vệ server (`gatekeeper/` + `gatekeeper.jar` pass-through 0 edge retry, `compose.yaml` 4 container, `internal-net`, `InternalGatewayFilter`, E2E chống bypass) **+ đóng gói dataset Kaggle 4 file (`redis-server` + `gatekeeper.jar`), chạy benchmark k6 & kiểm chứng ZAP/BOLA** | `feat/tv4-gatekeeper-infra` |

---

### 7.2. Chi tiết Đầu việc từng Thành viên

#### Thành viên 1 — Mục 2 (Lõi) + Backend DB Transient Retry
- **File/Package sở hữu:** `FoodRepository`, `CartRepository`, `OrderRepository` (các method `ForUpdate`), `UserRepository.findByIdForUpdate`, `OrderService`, `CartService`, `FoodService` (các đường ghi), `platform/resilience/TransientRetryExecutor.java` + `RetryPolicyProperties` & metrics `byteme.retry.*`, `GlobalErrors`, `src/test/java/org/example/OrderConcurrencyTest.java`, `src/test/java/org/example/RetryPolicyTest.java`.
- **Checklist hiện hành (`T1.1`–`T1.7`, đã tinh giản ở `LOG-TV1-002`..`004`):**
  - `T1.1`: Bổ sung khóa `PESSIMISTIC_WRITE` cho `Food`, `Cart`, `Order` (bao gồm `updateFood`, `deleteFood`, thao tác giỏ, `cancel`, `confirm`, `updateStatus`).
  - `T1.2`: Chuẩn hóa **Lock Ordering** (`User → Cart → Order → Food ASC`) và khóa X `Food` trước khi insert `order_items`.
  - `T1.3`: *(Đã gỡ bỏ cơ chế idempotency checkout tại `LOG-TV1-002`; thay bằng tắt HTTP retry ngoài Backend DB.)*
  - `T1.4`: Phát `MenuChangedEvent` & `StockChangedEvent` tại điểm kết thúc nghiệp vụ ghi (phối hợp TV2).
  - `T1.5`: Bộ **9 kịch bản kiểm thử đồng thời** (`OrderConcurrencyTest.java`) dùng `CyclicBarrier` trên Testcontainers MySQL 8.4.
  - `T1.6`: *(Đã hủy bỏ phạm vi nhánh đối chiếu Optimistic Locking/`@Version` ở `LOG-TV1-002`.)*
  - `T1.7`: Cài đặt **`TransientRetryExecutor`** chuẩn Azure ngoài `@Transactional` chỉ cho lỗi khóa bi quan/timeout DB (`maxAttempts = 3`, `Exponential Backoff + Full Jitter`, `Retry Budget <= 20%`, `Cancel` lỗi `4xx`, log `WARN`/`ERROR`, metrics `byteme.retry.*`) và `RetryPolicyTest.java` (chứng minh không Nested Retries & Gatekeeper không retry biên).
- **DoD:** 9/9 kịch bản concurrency pass với 0 lost update, 0 overselling, 0 double-restock, 0 duplicate checkout; Retry chỉ chạy tại Backend DB theo hợp đồng `6.5`; `DatabaseDesignTests` & `ArchitectureTest` pass.

#### Thành viên 2 — Mục 3: Thực đơn tải nhanh hơn
- **File/Package sở hữu:** `pom.xml` (Redis starter), `platform/cache/`, `platform/config/RedisCacheConfiguration.java`, `service/MenuCachePort.java`, `service/MenuQueryService.java`, `dto/MenuItemView.java`, `FoodController` (chuyển `GET` sang `MenuQueryService` vẫn trả `FoodDto`), `src/test/java/org/example/MenuCacheAndQueryTest.java`.
- **Checklist hiện hành (`T2.1`–`T2.6`):**
  - `T2.1`: Cấu hình Redis client/serializer ở `platform/config` và interface `MenuCachePort` thuần Java trong `service`.
  - `T2.2`: Tách Query Side **`MenuQueryService`** (Logical CQRS) tách biệt khỏi Command Side `FoodService`; thiết kế **`MenuItemView`** (metadata) và lớp **`stock`** nội bộ ghép trả `FoodDto` giữ nguyên `openapi.yaml`.
  - `T2.3`: Triển khai **Cache-Aside** (`getActiveFoods`, `getFoodById`) với TTL `60s` + jitter cho `MenuItemView`, TTL `3s` cho `stock`, fallback fail-fast về MySQL khi Redis mất kết nối (không chạy retry loop).
  - `T2.4`: Triển khai listener `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` xử lý `MenuChangedEvent` (`INCR meta version`) và `StockChangedEvent` (`DEL stock`).
  - `T2.5`: Tách query `FoodRepository.findAllActive()` / `findActiveByCategory()` (các composite index thử nghiệm và script nâng cấp đã gỡ khỏi bản chạy ở `LOG-TV1-004`; giữ tư liệu đo `EXPLAIN ANALYZE` tại `docs/phase2-explain.md` & `kaggle/index/`).
  - `T2.6`: Viết `MenuCacheAndQueryTest.java` chứng minh warm hit (0 SQL query), rollback transaction không làm bẩn cache, `ArchitectureTest` pass, và đếm hit/miss `byteme.menu.cache`.
- **DoD:** Hit ratio ≥ 80% trên workload đọc thực đơn; rollback transaction ghi không lộ dữ liệu bẩn ra cache; không phá test Phase 1.

#### Thành viên 3 — Mục 4 + Kịch bản k6 Mixed-Load: Bảo vệ Đăng nhập & Báo cáo Tải
- **File/Package sở hữu:** `platform/security/BulkheadPasswordHasher.java`, `platform/security/AuthenticationCapacityExceeded.java`, `platform/config/AdapterConfiguration.java`, `platform/security/LoginIpFilter.java`, `platform/security/LoginRateLimiter.java`, `platform/security/{RateLimitStore,InMemoryRateLimitStore,RedisRateLimitStore,ClientIpResolver}.java`, `controller/AuthErrors.java`, `platform/web/LoadSheddingFilter.java`, `src/test/java/org/example/AuthResilienceTest.java`, `kaggle/script/{k6-mixed-load.js,k6-report-template.md}`.
- **Checklist (`T3.1`–`T3.6`):**
  - `T3.1`: Cài đặt GoF Decorator **`BulkheadPasswordHasher`** dùng Java `Semaphore` (`tryAcquire()` non-blocking, `finally release()`), nối vào `AdapterConfiguration.passwordHasher()`.
  - `T3.2`: Ánh xạ `AuthenticationCapacityExceeded` → **`503 Service Unavailable`** (`AUTH_BUSY`, `Cache-Control: no-store`, `Retry-After`) trong `AuthErrors` và tại tầng filter.
  - `T3.3`: Mở rộng `LoginIpFilter` + `LoginRateLimiter` bao phủ thêm `POST /api/auth/register`; hỗ trợ Redis shared quota; xử lý trusted `X-Forwarded-For` từ Gatekeeper.
  - `T3.4`: Thêm Micrometer metrics theo dõi `auth.bcrypt.active`, `auth.bcrypt.rejected.503`, `auth.rate_limit.429` qua `/actuator/metrics`.
  - `T3.5`: Bổ sung `LoadSheddingFilter` bảo vệ nhóm đọc thực đơn/đặt hàng khỏi bão auth.
  - `T3.6`: Viết `AuthResilienceTest.java` mô phỏng flood login/register song song với `GET /api/foods`; viết kịch bản **`kaggle/script/k6-mixed-load.js`** gồm **4 scenarios gọi HTTP trực tiếp** (`menu_read`, `menu_search`, `checkout_contention`, `auth_flood`, không client retry) và **khung báo cáo phân tách `2xx` / `409` / `429` / `503` / `5xx`**.
- **DoD:** Khi flood auth, permit BCrypt không vượt `b`, không rò rỉ permit khi lỗi, `GET /api/foods` giữ latency ổn định, kịch bản k6 phân tách rõ tỷ lệ `2xx` / `409` / `429` / `503` / `5xx`, và `ArchitectureTest` pass.

#### Thành viên 4 — Mục 5 + Hạ tầng Kaggle & Kiểm chứng Tổng hợp
- **File/Package sở hữu:** Module `gatekeeper/` (`pom.xml`, `Dockerfile`, đóng gói `gatekeeper.jar`, `application.yml`, các GlobalFilter), `compose.yaml` (4 container cô lập `public-net` & `internal-net`), `platform/security/InternalGatewayFilter.java`, `kaggle/script/byteme_kaggle_benchmark.ipynb`, `kaggle/script/README.md`, `kaggle/results/phase2/`, `docs/security-report.md`.
- **Checklist (`T4.1`–`T4.6`):**
  - `T4.1`: Khởi tạo service `gatekeeper/` (Spring Cloud Gateway, build ra `gatekeeper.jar`) **chỉ mount `public.pem`**, không có `private.pem` hay `DB_*`.
  - `T4.2`: Cài đặt chuỗi filter biên: body size limit, strip header giả mạo, edge IP rate limit (nối Redis), verify JWT RS256, gắn `X-Correlation-Id` + `X-Gateway-Signature` + trusted `X-Forwarded-For`, và chạy route pass-through **0 edge retry**.
  - `T4.3`: Cập nhật `compose.yaml` cô lập `internal-net` (`byteme-backend`, `mysql`, `redis`); gắn `InternalGatewayFilter` tại backend chống truy cập trực tiếp (tắt ở test MockMvc).
  - `T4.4`: Viết E2E test (`GatekeeperE2eTest`, `GatekeeperRedisRateLimitIntegrationTest`, `InternalGatewayFilterTest`, `GatewayBypass*Test`) kiểm tra chặn bypass gateway, từ chối token rác tại biên (`401`), giới hạn body quá lớn (`413`), giả mạo `X-Forwarded-For` và xác nhận không retry tại biên.
  - `T4.5`: Cập nhật `kaggle/script/byteme_kaggle_benchmark.ipynb` để cài `redis-server`, đóng gói `kaggle/dataset/` 4 file (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`) và khởi chạy song song `gatekeeper.jar` + `application.jar`.
  - `T4.6`: Chạy thực thi bộ kịch bản `k6-mixed-load.js` trên Kaggle CPU (4 vCPU / 30 GB RAM), xuất biểu đồ đối chiếu với baseline Phase 1 (`P95 8,56s`, `P99 10,02s`), và chạy lại kiểm tra OWASP ZAP/BOLA.
- **DoD:** `docker compose up` chạy đủ 4 container; `byteme-gatekeeper` không truy cập được MySQL; k6 Phase 2 trên Kaggle chạy qua `gatekeeper.jar` + `redis-server` đạt `P95 < 500ms`, `P99 < 1.200ms` (trên tập request hợp lệ được nhận) và 0% sai lệch tồn kho.

---

### 7.3. Lộ trình 4 Tuần & Quy tắc Quản trị Log

```mermaid
flowchart LR
    W1["Tuần 1: Chốt Shared Contracts, Docker + Redis, schema.sql"] --> W2["Tuần 2: Triển khai song song 4 Track (TV1-TV4)"]
    W2 --> W3["Tuần 3: Tích hợp Events, Gatekeeper + InternalAuth, Testcontainers & k6"]
    W3 --> W4["Tuần 4: Tinh giản kiến trúc, Chạy Kaggle Benchmark (TV4) & ZAP/KPI"]
```

- **Thứ tự tích hợp nền:** `TV1` (Locking + Events + Backend DB Retry) → `TV2` (Cache-Aside `AFTER_COMMIT`) → `TV3` (Bulkhead + RateLimit + `503` + `k6-mixed-load.js`) → `TV4` (Gatekeeper `gatekeeper.jar` + `compose.yaml` + Kaggle run).
- **Quy tắc bắt buộc trên mọi PR (theo [`AGENTS.md`](../AGENTS.md)):** Pass `./mvnw test` (gồm `ArchitectureTest` và `DatabaseDesignTests`) + `./mvnw -f gatekeeper/pom.xml test`, ghi nhật ký phân vùng vào **`docs/logs/tv{x}/changelog.md`** và **`docs/logs/tv{x}/codebase-log.md`** (mã `LOG-TV{x}-xxx`), và chỉ cập nhật đúng dòng mã việc thuộc sở hữu của mình trong [`docs/logs/workload-checklist.md`](./logs/workload-checklist.md) (không sửa 2 file tổng `FROZEN` hay bảng `Progress Summary` trên PR).

---

## Phần 8: Kế hoạch Kiểm chứng Trước/Sau trên Kaggle CPU (k6) & Quản trị Rủi ro

### 8.1. Mục tiêu Định lượng Phase 2 so với Baseline Phase 1 (k6 Kaggle)

| Chỉ số đo đạc (4 vCPU, 30 GB RAM, 50→200→500 VUs) | Baseline Phase 1 (`ed8be73`) | Mục tiêu Phase 2 |
| :--- | :---: | :---: |
| **P95 Latency** | `8,56 s` *(Không đạt)* | **`< 500 ms`** *(Đạt SLO)* |
| **P99 Latency** | `10,02 s` *(Không đạt)* | **`< 1.200 ms`** *(Đạt SLO)* |
| **Throughput trung bình** | `~99 RPS` (bão hòa) | **Tăng rõ rệt trên luồng đọc nhờ Cache-Aside (`hit ratio >= 80%`)** |
| **Tính đúng đắn đặt hàng (9 kịch bản đồng thời)** | Chưa khóa (nguy cơ lost update) | **`0` overselling, `0` double-restock, `0` duplicate checkout** |
| **Tách biệt quá tải xác thực** | Dùng chung pool không giới hạn | **`429` (quota) & `503 AUTH_BUSY` (overload) tách riêng; luồng thực đơn ổn định (`>= 99% 200 OK`)** |
| **Backend DB Transient Retry (`byteme.retry.*`)** | Chưa có Retry Policy / Budget | **Chỉ retry DB lock/timeout tại Backend với Retry Budget `<= 20%`, 0 HTTP retry từ Gatekeeper/k6, không Nested Retries hay Retry Storm** |

### 8.2. Quản trị Rủi ro Kỹ thuật

| Rủi ro | Tác động | Biện pháp phòng ngừa & Fallback |
| :--- | :--- | :--- |
| **Vi phạm luật `ArchitectureTest`** | Build test fail khi merge | Cấm `service` import Web/JPA/Redis; mọi adapter cài ở `platform/*` qua interface port. |
| **Deadlock / Chờ khóa lâu khi món nóng** | Giảm throughput checkout | Lock Ordering (`User → Cart → Order → Food id ASC`), giữ transaction ngắn (không BCrypt trong TX), retry hữu hạn ngoài TX (`TransientRetryExecutor`). |
| **Nested Retries & Tạo trùng đơn qua mạng** | Nhân bội độ trễ hoặc tạo đơn trùng khi retry timeout | Áp dụng Single-Layer Retry tại Backend DB (Hợp đồng `6.5`), `Exponential Backoff + Full Jitter`, `Retry Budget <= 20%`, **tắt hoàn toàn HTTP retry** ở Gatekeeper và k6. |
| **Cache stale / Race reader nạp giá trị cũ** | Hiển thị sai thực đơn/giá | Chỉ cache DTO immutable sau `AFTER_COMMIT`, thêm version counter + TTL ngắn (`60s`/`3s`), `reserveStock` luôn đọc DB thật. |
| **Chặn nhầm `X-Forwarded-For` tại Gatekeeper** | Đếm chung tất cả user vào 1 IP | Gatekeeper strip header giả từ ngoài, gắn IP thật kèm `X-Gateway-Signature` HMAC; backend chỉ tin header có chữ ký hợp lệ. |
| **Redis gặp sự cố** | Gián đoạn đọc thực đơn | `MenuQueryService` fallback fail-fast về MySQL khi Redis timeout/lỗi (`management.health.redis.enabled: false`). |
