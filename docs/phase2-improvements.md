# Phân tích Kiến trúc & Kế hoạch Triển khai Phase 2 (Nhóm 4 Thành viên)

> [← Quay lại README chính](../README.md) | [Xem Codebase Log](./logs/codebase-log.md) | [Xem Các vấn đề Phase 1](./phase1-issues.md)

## Mục lục

- [Phần 1: Tổng quan Phase 2 & Kiến trúc Đích](#phần-1-tổng-quan-phase-2--kiến-trúc-đích)
- [Phần 2: Mục 2 — Hoàn thiện Nghiệp vụ, Idempotency & Thu hồi Token](#phần-2-mục-2--hoàn-thiện-nghiệp-vụ-idempotency--thu-hồi-token)
- [Phần 3: Mục 3 — Tối ưu Hiệu năng Đọc với Cache-Aside & Logical CQRS](#phần-3-mục-3--tối-ưu-hiệu-năng-đọc-với-cache-aside--logical-cqrs)
- [Phần 4: Mục 4 — Khả năng Chống chịu: Bulkhead, Rate Limiting & Load Shedding](#phần-4-mục-4--khả-năng-chống-chịu-bulkhead-rate-limiting--load-shedding)
- [Phần 5: Mục 5 — Gatekeeper Pattern (Container Riêng)](#phần-5-mục-5--gatekeeper-pattern-container-riêng)
- [Phần 6: Giao ước Kỹ thuật Dùng chung (Shared Contracts)](#phần-6-giao-ước-kỹ-thuật-dùng-chung-shared-contracts)
- [Phần 7: Kế hoạch Phân công Nhóm 4 Thành viên & Lộ trình 4 Tuần](#phần-7-kế-hoạch-phân-công-nhóm-4-thành-viên--lộ-trình-4-tuần)
- [Phần 8: Chiến lược Kiểm thử, Benchmark Locust Phase 2 & Quản trị Rủi ro](#phần-8-chiến-lược-kiểm-thử-benchmark-locust-phase-2--quản-trị-rủi-ro)

---

## Phần 1: Tổng quan Phase 2 & Kiến trúc Đích

### 1.1. Phân tích khoảng trống từ Phase 1

Ở Phase 1 (baseline commit `d2bcd85`, Java 21 + Spring Boot 4.1.1 + MySQL 8.0 + Flyway `V1`/`V2`), hệ thống đã giải quyết thành công các bài toán toàn vẹn dữ liệu cốt lõi (`@Transactional`, `PESSIMISTIC_WRITE` kèm sắp xếp `productCode` tăng dần chống overselling/deadlock, `@Version` optimistic locking trả `409 Conflict`, tách `ProductPatchRequest` khỏi tồn kho) và vượt qua kiểm thử tải Locust 100 VU trên Kaggle với 0% lỗi (Median ~14 ms, P95 ~85 ms).

Tuy nhiên, khi chuyển sang vận hành thực tế ở quy mô lớn và chịu tải bất thường, Phase 1 vẫn còn 4 nhóm khoảng trống lớn:

| Hạng mục | Hiện trạng Phase 1 (`codebase-log.md`) | Rủi ro / Hạn chế | Mục tiêu Phase 2 |
| :--- | :--- | :--- | :--- |
| **Mục 2** | Không có `Idempotency-Key`; JWT Stateless hạn 24h không có revoke/refresh; chưa có `Employee` và `Inventory Audit Log`; `GET /products`, `GET /orders` chưa có bộ lọc đa tiêu chí | Double-submit tạo đơn 2 lần; token lộ/nhân viên nghỉ việc vẫn gọi API; không truy vết lịch sử biến động kho | **2.1 Idempotency**, **2.2 Refresh Token + Redis Blacklist**, **2.3 Employee + Phân quyền cấp bậc + Filter + Audit Log** |
| **Mục 3** | Mọi `GET /products` & `GET /orders` đi thẳng xuống MySQL thông qua cùng Service/Repository với luồng ghi | Đọc lặp lại nhiều gây áp lực DB khi flash sale; trộn lẫn truy vấn báo cáo nặng với luồng giao dịch khóa dòng | **Cache-Aside** (Redis + `AFTER_COMMIT` invalidation) & **Logical CQRS** (tách Command/Query Services + Projection DTO + Indexes) |
| **Mục 4** | Toàn bộ endpoint dùng chung Tomcat thread pool và HikariCP connection pool; chưa giới hạn tần suất theo User/IP | `FlashSaleSpammerUser` hoặc flood login (`BCrypt`) làm cạn thread/connection pool, kéo sập các API quan trọng | **Bulkhead** (Resilience4j) + **Distributed Rate Limiting** (`429`) + **Priority Load Shedding** (`503`) |
| **Mục 5** | `ktpm-app` đứng trực tiếp ở biên nhận traffic ngoài, giữ DB credentials và tự xử lý toàn bộ request thô | Bề mặt tấn công trực diện vào service lõi nắm giữ kết nối MySQL và logic nghiệp vụ | **Gatekeeper Pattern**: tách container `ktpm-gatekeeper` (Spring Cloud Gateway) ở `public-net`, cô lập `ktpm-app` + `MySQL` + `Redis` trong `internal-net` |

### 1.2. Kiến trúc Đích Phase 2

```mermaid
flowchart LR
    C["Client / Locust"] --> GK["ktpm-gatekeeper (Spring Cloud Gateway - public-net :3000)"]
    GK -->|"Verify JWT, Blacklist, Edge Rate Limit, Sanitize, Sign Headers"| APP["ktpm-app (Spring Boot Core - internal-net :8080)"]
    GK -.->|"Blacklist & Edge Token Bucket"| RD["ktpm-redis (Redis 7 - internal-net :6379)"]
    APP -->|"Command Side (ACID, PESSIMISTIC_WRITE, Version, Idempotency, Audit Log)"| DB["ktpm-db (MySQL 8.0 - internal-net :3306)"]
    APP -->|"Query Side (Cache-Aside & Read Projections)"| RD
    APP -->|"Query Side (Read-Only, Specification, Indexes)"| DB
```

---

## Phần 2: Mục 2 — Hoàn thiện Nghiệp vụ, Idempotency & Thu hồi Token

### 2.1. Chống Duplicate Request — Idempotency Key (Kế thừa 4.1)

**Kịch bản lỗi gốc:** Khi client bấm đúp hoặc mạng timeout khiến client retry `POST /api/v1/orders` 2 lần liên tiếp với cùng nội dung, Server xử lý thành 2 giao dịch độc lập, tạo 2 đơn hàng giống hệt nhau và trừ kho 2 lần.

**Thiết kế giải pháp:**
- Áp dụng bắt buộc (hoặc khuyến nghị cấu hình được cho client cũ) header `Idempotency-Key` (UUID v4) trên `POST /api/v1/orders`, `POST /api/v1/products/{id}/stock-adjustments`, và các API tạo giao dịch trọng yếu.
- **Cơ chế 2 lớp (Redis Fast Path + MySQL Persistence):**
  1. Tính `requestHash = SHA-256(method + path + userId + canonicalJsonBody)`.
  2. Thử khóa nhanh trên Redis bằng `SET ktpm:idemp:{userId}:{key} "PROCESSING:{requestHash}" NX EX 30`.
  3. **Trường hợp đang xử lý song song** (lock đã tồn tại với trạng thái `PROCESSING`): trả ngay `409 Conflict` (`"Yêu cầu trùng lặp đang được xử lý"`).
  4. **Trường hợp đã hoàn tất trước đó** (Redis hoặc bảng `idempotency_keys` có bản ghi `COMPLETED`):
     - Nếu `requestHash` khớp → **replay nguyên trạng HTTP Status & JSON Response cũ**, tuyệt đối không chạy lại `OrderCommandService` và không trừ kho lần 2.
     - Nếu `requestHash` khác → trả `400 Bad Request` / `422 Unprocessable Entity` (`"Idempotency-Key đã được sử dụng cho payload khác"`).
  5. **Trường hợp thực thi mới:** Sau khi transaction tạo đơn commit, lưu kết quả (`status_code`, `response_body`, `expires_at` 24h) vào bảng `idempotency_keys` và cập nhật Redis cache để các retry trong 24h phản hồi ngay lập tức. Nếu transaction lỗi nghiệp vụ (`400`/`404`) hoặc sập giữa chừng, giải phóng trạng thái `PROCESSING` hợp lý để client hợp lệ có thể gửi lại.

### 2.2. Khắc phục Lỗ hổng Stateless JWT — Token Revocation & Refresh Token (Kế thừa 4.2)

**Kịch bản lỗi gốc:** `JwtTokenProvider` hiện tại cấp Access Token có hạn mặc định 24 giờ (`86400000` ms) và không lưu trạng thái thu hồi. Nếu token bị lộ hoặc nhân viên nghỉ việc đột xuất, token cũ vẫn vượt qua `JwtAuthenticationFilter` và gọi `GET /api/v1/customers` cho tới khi hết 24 giờ.

**Thiết kế giải pháp:**
1. **Access Token ngắn hạn + `jti`:** Giảm `JWT_EXPIRATION` xuống `15–30 phút` (`900000`–`1800000` ms); bổ sung claim `jti` (UUID), `userId`, `employeeId`, `roles` vào JWT.
2. **Refresh Token Rotation (`refresh_tokens`):**
   - Khi `POST /api/v1/auth/login` hoặc `POST /api/v1/auth/register`, ngoài `accessToken`, trả thêm `refreshToken` (opaque token ngẫu nhiên, chỉ lưu `SHA-256(token)` vào DB kèm `token_family`, `expires_at`, `revoked`, `replaced_by`).
   - API `POST /api/v1/auth/refresh`: xác thực refresh token, **thu hồi token cũ và cấp cặp Access + Refresh mới** (Rotation). Nếu phát hiện một token đã dùng bị gửi lại (**Reuse Detection**), thu hồi toàn bộ `token_family` của phiên đăng nhập đó.
3. **Redis Token Blacklist & Kiểm tra trạng thái nhân viên tức thời:**
   - API `POST /api/v1/auth/logout`: đưa `jti` của Access Token hiện tại vào Redis `SET ktpm:auth:blacklist:{jti} "1" EX <remainingTTL>` và thu hồi Refresh Token tương ứng.
   - API quản trị `POST /api/v1/admin/users/{id}/revoke` (hoặc khi cập nhật `Employee.status = TERMINATED`): thu hồi toàn bộ `refresh_tokens` của user và ghi cờ `ktpm:auth:emp-status:{userId} = "TERMINATED"` (hoặc `ktpm:auth:user-revoked-before:{userId} = <epochMillis>`) vào Redis.
   - **Tại Gatekeeper (lớp biên):** Mọi request có Bearer token đều kiểm tra nhanh chữ ký JWT + `blacklist:{jti}` + `emp-status:{userId}` ngay trên Redis trước khi đi vào `ktpm-app`.

### 2.3. Mở rộng Nghiệp vụ: `Employee`, Phân quyền Cấp bậc, Bộ lọc Đa tiêu chí & `Inventory Audit Log` (Kế thừa 4.3)

#### a. Thực thể `Employee` & Liên kết dữ liệu
- **Bảng `employees`:**
  - `employee_id` (`BIGINT AUTO_INCREMENT PK`)
  - `user_id` (`BIGINT UNIQUE FK -> users.user_id ON DELETE SET NULL`)
  - `full_name` (`VARCHAR(255) NOT NULL`), `email` (`VARCHAR(255) NOT NULL UNIQUE`), `phone` (`VARCHAR(20)`)
  - `job_title` (`VARCHAR(100)`), `hierarchy_level` (`ADMIN` / `MANAGER` / `STAFF`), `status` (`ACTIVE` / `TERMINATED`)
  - `reports_to` (`BIGINT NULL FK -> employees.employee_id ON DELETE SET NULL` — quan hệ tự tham chiếu đệ quy quản lý sơ đồ báo cáo)
- **Mở rộng `customers` & `orders`:**
  - `customers.sales_rep_employee_id` (`BIGINT NULL FK -> employees.employee_id`): nhân viên Sales Rep phụ trách khách hàng (nhận qua `POST/PUT /api/v1/customers`).
  - `orders.employee_id` (`BIGINT NULL FK -> employees.employee_id`): nhân viên xử lý/tạo đơn hàng (gắn tự động từ `Employee` của user đang đăng nhập hoặc truyền `employeeId` khi tạo đơn `POST /api/v1/orders` nếu có quyền) để phục vụ thống kê KPI doanh số.

#### b. Phân quyền chi tiết theo Cấp bậc Nhân viên
Kết hợp Spring Security Roles (`ROLE_ADMIN`, `ROLE_MANAGER`, `ROLE_USER`) với **Hierarchical Data Scope** dựa trên `employees.reports_to`:
- **`ADMIN`**: Toàn quyền trên mọi nhân viên, khách hàng, sản phẩm, đơn hàng, thu hồi token và xem toàn bộ audit log.
- **`MANAGER`**: Xem & quản lý hồ sơ khách hàng, đơn hàng và KPI của **chính mình + toàn bộ nhân viên cấp dưới** trong cây `reports_to` (truy vấn đệ quy CTE `WITH RECURSIVE` trên MySQL 8.0, cache cây cấp dưới theo `employeeId` trên Redis).
- **`STAFF` / `USER`**: Chỉ xem/tạo/cập nhật khách hàng do mình phụ trách và đơn hàng thuộc phạm vi của mình (với `Customer` không gắn `sales_rep` sẽ áp dụng quy tắc mặc định theo cấu hình).

#### c. Bộ lọc tìm kiếm đa tiêu chí kết hợp Phân trang
Mở rộng `GET /api/v1/products` và `GET /api/v1/orders` sử dụng Spring Data JPA `Specification` (vẫn giữ tương thích ngược khi không truyền query params):
- `GET /api/v1/products`: `?keyword=&minPrice=&maxPrice=&minQty=&maxQty=&status=&page=0&size=10&sort=productCode,asc`
- `GET /api/v1/orders`: `?status=&customerNumber=&employeeId=&fromDate=&toDate=&minTotal=&maxTotal=&page=0&size=10&sort=orderDate,desc`
- Bổ sung `GET /api/v1/employees/{id}/kpi`: thống kê số đơn, tổng doanh số hoàn thành (`COMPLETED`) theo khoảng thời gian và cây cấp dưới.

#### d. Bảng lịch sử biến động kho (`inventory_audit_logs`)
- **Bảng `inventory_audit_logs`:** `audit_id` (`PK`), `product_code` (`FK -> products`), `action_type` (`INITIAL_STOCK`, `RESTOCK_MERGE`, `MANUAL_ADJUST`, `ORDER_DEDUCT`, `ORDER_CANCEL_RESTOCK`, `ORDER_EDIT_ADJUST`), `delta_qty` (`INT`, dương khi nhập/hoàn, âm khi xuất/trừ), `before_qty`, `after_qty`, `actor_user_id` (`FK -> users`), `employee_id` (`FK -> employees`), `reference_order_number` (`FK -> orders`), `reason` (`VARCHAR(500)`), `created_at` (`DATETIME`).
- **Tính nguyên tử ACID:** Mọi biến động `quantityInStock` đều phải ghi 1 dòng vào `inventory_audit_logs` trong **cùng `@Transactional` boundary** với thao tác trên `products`:
  - `POST /api/v1/products` (tạo mới hoặc cộng dồn trùng tên) → ghi `INITIAL_STOCK` / `RESTOCK_MERGE`.
  - `POST /api/v1/products/{id}/stock-adjustments` (API mới thay cho việc sửa `qty` qua `PATCH`, yêu cầu quyền `ADMIN`/`MANAGER`, truyền `deltaQty` & `reason`, dùng `findByIdWithLock`) → ghi `MANUAL_ADJUST`.
  - `POST /api/v1/orders` → ghi `ORDER_DEDUCT` cho từng mặt hàng.
  - `PATCH /api/v1/orders/{id}` (hủy sang `CANCELLED` hoặc sửa `items` khi `PENDING`) → ghi `ORDER_CANCEL_RESTOCK` / `ORDER_EDIT_ADJUST`.
  - `GET /api/v1/products/{id}/audit-logs` (có phân trang) cho phép tra cứu truy vết đầy đủ.

---

## Phần 3: Mục 3 — Tối ưu Hiệu năng Đọc với Cache-Aside & Logical CQRS

### 3.1. Cache-Aside Pattern với Redis

**Mục tiêu:** Giảm tải đọc trực tiếp xuống MySQL cho danh mục sản phẩm (`GET /api/v1/products`, `GET /api/v1/products/{id}`) và các Read Projection phổ biến, đưa độ trễ đọc danh mục từ ~9–11 ms xuống < 3–5 ms khi cache hit.

**Quy trình Cache-Aside chuẩn:**
1. **Đọc dữ liệu (`Query Side`):**
   - Kiểm tra Redis trước theo key chuẩn hóa (`ktpm:cache:product:{id}` hoặc `ktpm:cache:products:v{ver}:{filterHash}`).
   - **Cache Hit:** deserialize JSON và trả về ngay cho Controller, không mở JDBC connection tới MySQL.
   - **Cache Miss:** truy vấn MySQL (`@Transactional(readOnly = true)`), ghi vào Redis kèm **TTL 5–10 phút + jitter ngẫu nhiên (0–60s)** để tránh **Cache Stampede** (nhiều key hết hạn cùng lúc).
   - **Chống Cache Penetration:** nếu `id` không tồn tại, lưu giá trị đánh dấu `"__NULL__"` với TTL ngắn (30 giây) hoặc ném `ResourceNotFoundException` có kiểm soát để tránh spam ID ảo đánh sập DB.
2. **Vô hiệu hóa Cache an toàn (`AFTER_COMMIT`):**
   - **Tuyệt đối không xóa/cập nhật cache bên trong transaction chưa commit** (nếu transaction rollback sẽ để lại dữ liệu rác).
   - Khi Command Side thay đổi sản phẩm hoặc tồn kho (`createProduct`, `patchProduct`, `adjustStock`, `createOrder`, `patchOrder`), service phát Spring Event (`ProductChangedEvent`, `StockChangedEvent`).
   - Cache Listener dùng `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` để:
     - Xóa key chi tiết `DEL ktpm:cache:product:{productCode}`.
     - Tăng biến đếm phiên bản danh sách `INCR ktpm:cache:products:version` (O(1), thay thế cho lệnh `KEYS *` gây block Redis) giúp toàn bộ cache trang/bộ lọc cũ tự động hết hiệu lực ngay sau commit.
3. **Ranh giới nhất quán (Consistency Boundary):**
   - Luồng ghi đơn hàng `POST /api/v1/orders` **KHÔNG BAO GIỜ đọc tồn kho từ Redis Cache** mà luôn khóa dòng trực tiếp tại MySQL bằng `ProductRepository.findAllByIdWithLock` (`SELECT ... FOR UPDATE`). Cache chỉ phục vụ hiển thị danh mục ở Query Side.

### 3.2. Logical CQRS (Command Query Responsibility Segregation)

Nhằm tránh độ phức tạp vận hành của Physical CQRS (chạy 2 database riêng + Kafka/Debezium sync) nhưng vẫn tách bạch hoàn toàn mô hình xử lý ghi và đọc trong `ktpm-app`, dự án áp dụng **Logical CQRS**:

```mermaid
flowchart TD
    CTRL["REST Controllers"] -->|"POST / PUT / PATCH"| CMD["Command Side (Services/Command/)"]
    CTRL -->|"GET"| QRY["Query Side (Services/Query/)"]

    CMD -->|"1. Idempotency & Lock Ordering"| DBW["MySQL Primary Write (PESSIMISTIC_WRITE + @Version)"]
    CMD -->|"2. Ghi Audit Log (cùng Transaction)"| DBW
    CMD -->|"3. Publish Domain Event"| EVT["Spring ApplicationEvent"]
    EVT -->|"AFTER_COMMIT Listener"| INV["Redis Cache Invalidation (DEL key / INCR version)"]

    QRY -->|"1. Check Cache-Aside"| RDC["Redis Cache"]
    RDC -- "Cache Miss" --> DBR["MySQL Read-Only (@Transactional readOnly=true + Projection DTO + Indexes)"]
    DBR -->|"Populate TTL + Jitter"| RDC
```

| Khía cạnh | Command Side (`Services/Command/`) | Query Side (`Services/Query/`) |
| :--- | :--- | :--- |
| **Services đại diện** | `OrderCommandService`, `ProductCommandService`, `CustomerCommandService`, `EmployeeCommandService`, `AuthCommandService` | `ProductQueryService`, `OrderQueryService`, `CustomerQueryService`, `EmployeeQueryService`, `KpiQueryService` |
| **Mục tiêu ưu tiên** | Tính đúng đắn, ACID, không overselling, không deadlock, audit đầy đủ | Độ trễ thấp, throughput cao, không N+1 query, lọc linh hoạt |
| **Cơ chế DB** | `@Transactional`, `PESSIMISTIC_WRITE` (`ORDER BY productCode ASC`), `@Version` | `@Transactional(readOnly = true)`, Projection DTO gọn, `@EntityGraph` / `JOIN FETCH`, JPA `Specification` |
| **Tương tác Redis** | Ghi nhận `Idempotency-Key`, Blacklist token, phát event xóa cache `AFTER_COMMIT` | Đọc/ghi Cache-Aside (`product`, `products:v{ver}`, `kpi`) |
| **Tối ưu Schema (`V5`)** | — | Bổ sung composite indexes cho lọc giá/tồn kho/trạng thái/thời gian đơn hàng & `employee_id` |

---

## Phần 4: Mục 4 — Khả năng Chống chịu: Bulkhead, Rate Limiting & Load Shedding

### 4.1. Bulkhead Pattern (Resilience4j)

**Vấn đề ở Phase 1:** Kết quả benchmark Kaggle cho thấy `POST /auth/login` (BCrypt tốn CPU, P95 ~410 ms) và luồng tranh chấp khóa `FlashSaleSpammerUser` (P95 ~130 ms) có độ trễ cao hơn hẳn các luồng đọc (P95 ~25–45 ms). Nếu lưu lượng spam tăng đột biến, một luồng chậm có thể chiếm hết Tomcat worker threads và HikariCP connections, khiến các API quản trị/tra cứu khác bị treo theo.

**Thiết kế cô lập 3 Bulkhead trên `ktpm-app` (Resilience4j `SemaphoreBulkhead` / `ThreadPoolBulkhead`):**

| Tên Bulkhead | Áp dụng cho | Ngưỡng đề xuất (Tuning cho 4 vCPU) | Mục đích bảo vệ |
| :--- | :--- | :--- | :--- |
| `orderCheckoutBulkhead` | `OrderCommandService.createOrder` / `patchOrder` | `maxConcurrentCalls: 40`, `maxWaitDuration: 100ms` | Giới hạn số giao dịch đồng thời xếp hàng khóa dòng MySQL, tránh cạn HikariCP pool |
| `authBcryptBulkhead` | `AuthCommandService.login` / `register` | `maxConcurrentCalls: 16`, `maxWaitDuration: 50ms` | Ngăn flood login/register làm bão hòa 100% CPU bởi BCrypt |
| `catalogReadBulkhead` | `ProductQueryService` / `OrderQueryService` | `maxConcurrentCalls: 120`, `maxWaitDuration: 50ms` | Đảm bảo luồng đọc nhẹ luôn có tài nguyên riêng tách biệt với luồng ghi |

- Phối hợp cấu hình Tomcat (`server.tomcat.threads.max: 200`) và HikariCP (`maximum-pool-size: 30`, `connection-timeout: 2000ms`) để tổng kết nối DB không bị quá tải.
- Khi Bulkhead đầy, `GlobalExceptionHandler` bắt `BulkheadFullException` và trả ngay **`503 Service Unavailable`** kèm header `Retry-After: 2`.

### 4.2. Distributed Rate Limiting (Redis Token Bucket)

Triển khai giới hạn tốc độ phân tán dùng **Redis + Lua Script** (hoặc Spring Cloud Gateway `RedisRateLimiter`) tại **2 tầng**:
- **Tầng biên (Gatekeeper — chính):** Chặn spam ngay ngoài cửa trước khi chạm vào `ktpm-app`.
- **Tầng ứng dụng (`ktpm-app` — bảo vệ dự phòng):** Áp dụng cho các endpoint nhạy cảm theo nghiệp vụ.

| Nhóm API | Khóa định danh (Key) | Replenish Rate | Burst Capacity | Mã lỗi khi vượt |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/auth/login`, `/register` | Client IP (`X-Forwarded-For` / RemoteAddr) | `10 req/phút` (test profile cấu hình nới qua env) | `20` | `429 Too Many Requests` |
| `POST /api/v1/orders`, `PATCH /api/v1/orders/*` | Authenticated `userId` | `30 req/phút` | `50` | `429 Too Many Requests` |
| `GET /api/v1/products/**`, `GET /api/v1/orders/**` | `userId` (hoặc IP) | `120 req/phút` | `200` | `429 Too Many Requests` |
| Nhóm `ADMIN` / `POST /auth/refresh` | `userId` | `180 req/phút` | `250` | `429 Too Many Requests` |

- Response khi bị giới hạn luôn trả JSON chuẩn kèm headers: `Retry-After`, `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`.
- Các ngưỡng rate limit phải cấu hình được qua biến môi trường (`application.yaml` / `.env.example`) để khi chạy bài stress benchmark Locust có thể đo đạc rõ cả chế độ bật giới hạn (verify `429`) và chế độ throughput cao.

### 4.3. Priority-based Load Shedding (Cắt tải Chủ động)

Khi hệ thống chịu đột biến lưu lượng vượt ngưỡng chịu tải vật lý (vượt quá cả mức Rate Limit tổng hợp của nhiều user hợp lệ cùng lúc), **Load Shedding** hy sinh có chọn lọc các request độ ưu tiên thấp để bảo toàn tính khả dụng cho nghiệp vụ sống còn (không để sập dây chuyền / OOM).

- **Phân loại 3 mức độ ưu tiên (`X-Request-Priority`):**
  1. **`CRITICAL`**: `/actuator/health`, `PATCH /api/v1/orders/{id}` (hoàn thành/hủy hoàn kho), `POST /api/v1/auth/logout`, `POST /api/v1/auth/refresh`.
  2. **`NORMAL`**: `POST /api/v1/orders` (tạo đơn), `POST/PUT /api/v1/customers`, `POST /api/v1/auth/login`.
  3. **`LOW`**: `GET /api/v1/products` (search đa tiêu chí không trúng cache), `GET /api/v1/employees/{id}/kpi`, `GET /api/v1/products/{id}/audit-logs`.
- **Cơ chế kích hoạt tại `LoadSheddingFilter` (`ktpm-app`):**
  - Theo dõi đồng thời `inFlightRequests` (AtomicInteger), tỷ lệ bận Tomcat Threads / HikariCP active connections (`HikariPoolMXBean`):
  - **Mức Vàng (ví dụ > 75% ngưỡng `maxInFlight` hoặc HikariCP pending > 5):** Bắt đầu drop 100% request mức `LOW` ngay đầu filter pipeline → trả **`503 Service Unavailable`** (`Retry-After: 3`).
  - **Mức Đỏ (ví dụ > 90% ngưỡng `maxInFlight` hoặc HikariCP pending > 15):** Drop thêm request mức `NORMAL`, chỉ cho phép `CRITICAL` đi qua để xử lý dứt điểm các giao dịch đang dang dở.

---

## Phần 5: Mục 5 — Gatekeeper Pattern (Container Riêng)

### 5.1. Kiến trúc Cô lập Mạng & Tối thiểu Đặc quyền (Minimal Privilege)

Triển khai module **`gatekeeper/`** thành container độc lập **`ktpm-gatekeeper`** sử dụng **Spring Cloud Gateway** (Java 21) trong `docker-compose.yml`:

| Thành phần | Network Docker | Port Expose ra Host | Quyền & Tài nguyên được phép truy cập |
| :--- | :--- | :--- | :--- |
| **`ktpm-gatekeeper`** | `public-net` + `internal-net` | **`${SERVER_PORT}:3000`** (duy nhất) | Chỉ đọc JWT public/secret, Redis (Blacklist + Edge Rate Limit) và forward sang `http://ktpm-app:8080`. **TUYỆT ĐỐI KHÔNG** có `DB_USERNAME`, `DB_PASSWORD`, JDBC driver hay quyền nối tới `ktpm-db`. |
| **`ktpm-app`** | `internal-net` (`internal: true`) | Không expose host (chỉ mở `8080` nội bộ) | Kết nối `ktpm-db` (MySQL) và `ktpm-redis` (Redis). |
| **`ktpm-db`** | `internal-net` (`internal: true`) | Không expose host ở production compose (chỉ dùng override dev nếu cần) | Lưu trữ MySQL 8.0. |
| **`ktpm-redis`** | `internal-net` (`internal: true`) | Không expose host | Lưu Cache-Aside, Blacklist, Edge Rate Limit, Idempotency lock. |

### 5.2. Chuỗi Bộ lọc An ninh tại Gatekeeper (Filter Chain Order)

Mọi HTTP request từ ngoài đi qua `ktpm-gatekeeper` theo đúng thứ tự:
1. **`CorrelationIdFilter` (Order -100):** Sinh `X-Correlation-Id` (UUID) nếu client chưa gửi; đính kèm vào MDC log và response header.
2. **`RequestSanitizationFilter` (Order -80):**
   - Kiểm tra `Content-Length` / giới hạn body tối đa (`1 MB`) tránh payload bomb.
   - Chặn path traversal, HTTP method bất thường, và **xóa sạch mọi header nội bộ giả mạo từ client** (`X-User-Id`, `X-User-Role`, `X-Employee-Id`, `X-Gateway-Signature`, `X-Gateway-Timestamp`, `X-Request-Priority`).
3. **`EdgeRateLimitFilter` (Order -60):** Chạy Redis Token Bucket theo IP / JWT subject trước khi gọi sâu vào hệ thống.
4. **`EdgeJwtAndBlacklistFilter` (Order -40):**
   - Bỏ qua các route public (`/api/v1/auth/login`, `/api/v1/auth/register`, `/api/v1/auth/refresh`, `/swagger-ui/**`, `/v3/api-docs/**`, `/actuator/health`).
   - Với các route bảo vệ: kiểm tra chữ ký + hạn JWT (`jti`, `sub`, `roles`), truy vấn Redis `ktpm:auth:blacklist:{jti}` và `ktpm:auth:emp-status:{userId}`. Nếu token đã logout/revoke hoặc nhân viên đã `TERMINATED`, **từ chối ngay tại Gatekeeper (`401`/`403`)**, `ktpm-app` không tốn bất kỳ tài nguyên nào.
5. **`TrustedForwardFilter` (Order -20):**
   - Gắn `X-Request-Priority` (`CRITICAL` / `NORMAL` / `LOW`) dựa trên route + method.
   - Gắn `X-User-Id`, `X-User-Role`, `X-Employee-Id`, `X-Gateway-Timestamp` và ký HMAC-SHA256 vào `X-Gateway-Signature` (bằng biến môi trường `GATEWAY_SHARED_SECRET` chia sẻ giữa Gatekeeper và `ktpm-app`).

**Bảo vệ phía `ktpm-app` (`InternalGatewayAuthFilter`):** Xác minh chữ ký `X-Gateway-Signature` và cửa sổ thời gian `±30 giây` cho mọi request nội bộ (có flag `gateway.signature.enabled=false` chỉ bật tắt riêng cho profile `test` khi chạy `MockMvc` trực tiếp mà không qua container Gatekeeper).

---

## Phần 6: Giao ước Kỹ thuật Dùng chung (Shared Contracts)

Toàn bộ 4 thành viên **bắt buộc chốt 5 hợp đồng sau ở Tuần 1** trước khi tách nhánh code song song:

### 6.1. Quy ước Đặt tên Redis Keys

| Namespace Key | Kiểu dữ liệu & TTL | Chủ sở hữu | Mục đích |
| :--- | :--- | :---: | :--- |
| `ktpm:auth:blacklist:{jti}` | String `"1"`, TTL = remaining access token TTL | TV1 | Lưu `jti` của Access Token đã logout/revoke |
| `ktpm:auth:emp-status:{userId}` | String (`ACTIVE` / `TERMINATED`), TTL 5 phút (evict khi đổi) | TV1 & TV2 | Chặn tức thời nhân viên nghỉ việc tại Gatekeeper |
| `ktpm:idemp:{userId}:{idempotencyKey}` | String JSON (`PROCESSING` / `COMPLETED`), TTL 24 giờ | TV2 | Chống duplicate request `POST /api/v1/orders` |
| `ktpm:cache:product:{productCode}` | JSON `ProductResponse`, TTL 300s + jitter | TV3 | Cache-Aside chi tiết sản phẩm |
| `ktpm:cache:products:version` | Counter `Long` (không TTL) | TV3 | Version tag vô hiệu hóa cache danh sách sản phẩm |
| `ktpm:cache:products:v{ver}:{hash}` | JSON Page `ProductResponse`, TTL 300s + jitter | TV3 | Cache-Aside danh sách lọc/phân trang sản phẩm |
| `ktpm:rl:{tier}:{principal}` | Hash / Token Bucket keys (qua Lua script) | TV4 & TV1 | Distributed Rate Limiting tại Gatekeeper & App |

### 6.2. Phân bổ Slot Flyway Migration (Chống xung đột Version)

> **Quy tắc bắt buộc:** Tuyệt đối giữ nguyên `V1__create.sql` và `V2__add_version_to_products_and_orders.sql`. Mỗi thành viên chỉ tạo đúng file migration được phân bổ:

| Slot | Tên file dự kiến | Chủ sở hữu | Nội dung chính |
| :--- | :--- | :---: | :--- |
| **`V3`** | `V3__create_refresh_tokens.sql` | **Thành viên 1** | Bảng `refresh_tokens` (`id`, `user_id`, `token_hash`, `token_family`, `expires_at`, `revoked`, `replaced_by`, `created_at`) + index `token_hash`, `user_id` |
| **`V4`** | `V4__add_employee_idempotency_audit_log.sql` | **Thành viên 2** | Bảng `employees` (kèm `reports_to`), cột `sales_rep_employee_id` (`customers`) & `employee_id` (`orders`), bảng `idempotency_keys`, bảng `inventory_audit_logs` |
| **`V5`** | `V5__add_cqrs_query_indexes.sql` | **Thành viên 3** | Composite indexes phục vụ Query Side: `products(status, buy_price, quantity_in_stock)`, `orders(status, order_date, customer_number, employee_id)`, `inventory_audit_logs(product_code, created_at)` |

### 6.3. Hợp đồng Trusted Headers (`ktpm-gatekeeper` ↔ `ktpm-app`)

| Header | Chiều | Ý nghĩa |
| :--- | :---: | :--- |
| `Idempotency-Key` | Client → GK → App | UUID v4 chống trùng lặp tạo đơn / điều chỉnh kho |
| `X-Correlation-Id` | GK → App & Response | Mã truy vết log xuyên suốt 2 service |
| `X-User-Id`, `X-User-Role`, `X-Employee-Id` | GK → App | Ngữ cảnh định danh đã xác thực tại biên |
| `X-Request-Priority` | GK → App | Mức ưu tiên (`CRITICAL` / `NORMAL` / `LOW`) cho Load Shedding |
| `X-Gateway-Timestamp`, `X-Gateway-Signature` | GK → App | Chữ ký HMAC-SHA256 chống bypass Gatekeeper |

### 6.4. Hợp đồng Spring Domain Events (`AFTER_COMMIT`)

| Event Class | Người phát (Command Side) | Người lắng nghe (Query/Cache Side) | Payload tối thiểu |
| :--- | :---: | :---: | :--- |
| `ProductChangedEvent` | **TV2 / TV3** (`ProductCommandService`) | **TV3** (`ProductCacheInvalidator`) | `Long productCode`, `String action` |
| `StockChangedEvent` | **TV2** (`OrderCommandService`, `ProductCommandService`) | **TV3** (`ProductCacheInvalidator`, `KpiCacheInvalidator`) | `List<Long> productCodes`, `Long orderNumber` |
| `EmployeeStatusChangedEvent` | **TV2** (`EmployeeCommandService`) | **TV1** (`AuthCacheSyncListener`) | `Long userId`, `Long employeeId`, `String status` |

### 6.5. Hợp đồng HTTP Error JSON Mở rộng (`GlobalExceptionHandler` & Gatekeeper)

Bổ sung đồng nhất 2 mã lỗi mới vào format `{timestamp, status, error, message, path, correlationId}` hiện có:
- **`429 Too Many Requests`** (`error: "Too Many Requests"`) + header `Retry-After`, `X-RateLimit-Limit`, `X-RateLimit-Remaining`.
- **`503 Service Unavailable`** (`error: "Service Unavailable"`) khi kích hoạt Bulkhead đầy hoặc Load Shedding + header `Retry-After`.
- **`409 Conflict`** (`error: "Conflict"`) dùng chung cho cả Optimistic Locking (`@Version`) lẫn Idempotency `PROCESSING` conflict.

---

## Phần 7: Kế hoạch Phân công Nhóm 4 Thành viên & Lộ trình 4 Tuần

### 7.1. Bảng Tổng quan Phân công (4 Track Độc lập)

| Thành viên | Vai trò / Track | Phạm vi phụ trách chính | Slot Flyway | Nhánh Git chính |
| :--- | :--- | :--- | :---: | :--- |
| **Thành viên 1** | **Gatekeeper & Auth/Token Security** | **Mục 5** (Gatekeeper container + Docker network isolation) + **Mục 2.2** (Access Token ngắn hạn, Refresh Token Rotation, Redis Blacklist, Logout/Revoke) | `V3` | `feat/tv1-gatekeeper-auth` |
| **Thành viên 2** | **Core Domain, Idempotency & Inventory Audit** | **Mục 2.1** (`Idempotency-Key` + `idempotency_keys`) + **Mục 2.3a/c** (`Employee`, `reports_to`, phân quyền cấp bậc, `inventory_audit_logs`, stock adjustment API) | `V4` | `feat/tv2-domain-idemp-audit` |
| **Thành viên 3** | **Cache-Aside, Logical CQRS & Search** | **Mục 3** (Redis config, Cache-Aside + `AFTER_COMMIT` invalidation, tách Command/Query Services) + **Mục 2.3b** (JPA `Specification` lọc đa tiêu chí + KPI Query + Indexes) | `V5` | `feat/tv3-cache-cqrs-search` |
| **Thành viên 4** | **Resilience, Load Shedding & Benchmark QA** | **Mục 4** (Resilience4j Bulkhead, Distributed Rate Limiting `429`, Load Shedding `503`, Actuator/Metrics) + **QA/Locust** (Integration/Resilience tests & Locust Phase 2 Benchmark) | — | `feat/tv4-resilience-benchmark` |

---

### 7.2. Chi tiết Đầu việc từng Thành viên

#### Thành viên 1: Gatekeeper & Auth/Token Security (Mục 5 + Mục 2.2)
- **Phạm vi file/module sở hữu:**
  - Module mới `gatekeeper/` (`pom.xml`, `Dockerfile`, `src/main/java/.../filters/`, `application.yaml`).
  - Cập nhật `docker-compose.yml` (thêm service `ktpm-gatekeeper`, `ktpm-redis`, tách `public-net` và `internal-net`) & `.env.example` (thêm `REDIS_*`, `GATEWAY_SHARED_SECRET`, `JWT_REFRESH_EXPIRATION`).
  - `V3__create_refresh_tokens.sql`, `Entity/RefreshToken.java`, `Repositories/RefreshTokenRepository.java`.
  - Cập nhật `Security/` (`JwtTokenProvider` thêm `jti`/`employeeId`/TTL ngắn, `JwtAuthenticationFilter` & `InternalGatewayAuthFilter`), `AuthController` (`/login`, `/register`, `/refresh`, `/logout`), `AdminAuthController` (`/api/v1/admin/users/{id}/revoke`).
- **Checklist công việc (`T1.1` – `T1.7`):**
  - `T1.1`: Viết `V3__create_refresh_tokens.sql` và entity/repository `RefreshToken`.
  - `T1.2`: Nâng cấp `JwtTokenProvider` & `AuthService` hỗ trợ Access Token 15–30p (có `jti`) + Refresh Token Rotation + Reuse Detection.
  - `T1.3`: Triển khai `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`, `POST /api/v1/admin/users/{id}/revoke` ghi Redis Blacklist (`ktpm:auth:blacklist:{jti}`).
  - `T1.4`: Khởi tạo module `gatekeeper/` (Spring Cloud Gateway) với chuỗi 5 Global Filters (`CorrelationId`, `RequestSanitization`, `EdgeRateLimit`, `EdgeJwtAndBlacklist`, `TrustedForward`).
  - `T1.5`: Bổ sung `InternalGatewayAuthFilter` trên `ktpm-app` xác thực `X-Gateway-Signature` HMAC (bỏ qua hợp lệ ở profile `test`).
  - `T1.6`: Cập nhật `docker-compose.yml` đưa `ktpm-app`, `ktpm-db`, `ktpm-redis` vào `internal-net`, chỉ `ktpm-gatekeeper` mở port ra `public-net`.
  - `T1.7`: Viết integration test chứng minh token bị logout/revoke hoặc user bị `TERMINATED` bị chặn ngay `401`/`403` tại Gatekeeper, và request đi vòng qua Gatekeeper bị từ chối.
- **Tiêu chí hoàn thành (DoD):** `docker compose up` chạy đủ 4 container (`ktpm-gatekeeper`, `ktpm-app`, `ktpm-db`, `ktpm-redis`); `ktpm-gatekeeper` không có biến môi trường DB; test rotation + reuse detection + blacklist pass 100%.

#### Thành viên 2: Core Domain, Idempotency & Inventory Audit (Mục 2.1 + Mục 2.3a/c)
- **Phạm vi file/module sở hữu:**
  - `V4__add_employee_idempotency_audit_log.sql`.
  - `Entity/`: `Employee.java`, `EmployeeLevel.java`, `EmployeeStatus.java`, `IdempotencyKey.java`, `InventoryAuditLog.java`, `InventoryActionType.java`; cập nhật `Customer.java`, `Order.java`.
  - `Repositories/`: `EmployeeRepository.java`, `IdempotencyKeyRepository.java`, `InventoryAuditLogRepository.java`.
  - `Services/IdempotencyService.java`, `Services/Command/EmployeeCommandService.java`, `Services/Command/InventoryAuditService.java`, `Security/HierarchyPermissionEvaluator.java`.
  - `Controllers/EmployeeController.java`, bổ sung endpoint `POST /api/v1/products/{id}/stock-adjustments` và gắn `@Idempotent` / `IdempotencyService` vào `OrderController` & `OrderCommandService`.
- **Checklist công việc (`T2.1` – `T2.7`):**
  - `T2.1`: Viết `V4__add_employee_idempotency_audit_log.sql` tạo `employees`, `idempotency_keys`, `inventory_audit_logs`, và thêm FK `sales_rep_employee_id`, `employee_id`.
  - `T2.2`: Xây dựng CRUD `Employee` (`/api/v1/employees`) hỗ trợ cây `reportsTo` (kiểm tra chống vòng lặp chu trình `A -> B -> A`), cập nhật status `ACTIVE`/`TERMINATED` đồng bộ Redis (`EmployeeStatusChangedEvent`).
  - `T2.3`: Cập nhật `Customer` & `Order` để liên kết `Employee` (Sales Rep & nhân viên xử lý đơn).
  - `T2.4`: Triển khai `HierarchyPermissionEvaluator` (ADMIN toàn quyền, MANAGER xem dữ liệu cấp dưới theo cây `reportsTo`, STAFF xem dữ liệu của mình).
  - `T2.5`: Triển khai `IdempotencyService` (Redis `SET NX EX` + `idempotency_keys` + `requestHash`) bảo vệ `POST /api/v1/orders` khỏi duplicate submit; trả replay response khi trùng hash, `409` khi đang xử lý, `400` khi sai payload.
  - `T2.6`: Tích hợp `InventoryAuditService` ghi tự động mọi biến động kho (`INITIAL_STOCK`, `RESTOCK_MERGE`, `MANUAL_ADJUST`, `ORDER_DEDUCT`, `ORDER_CANCEL_RESTOCK`, `ORDER_EDIT_ADJUST`) trong cùng transaction; tạo API `POST /api/v1/products/{id}/stock-adjustments`.
  - `T2.7`: Phát Domain Events (`StockChangedEvent`, `ProductChangedEvent`, `EmployeeStatusChangedEvent`) và viết integration + concurrency tests cho Idempotency, Employee hierarchy & Audit Log.
- **Tiêu chí hoàn thành (DoD):** Gửi 2 request `POST /api/v1/orders` cùng `Idempotency-Key` đồng thời hoặc tuần tự chỉ tạo đúng **1** đơn hàng và trừ kho đúng **1** lần; tổng `delta_qty` trong `inventory_audit_logs` luôn khớp `quantity_in_stock` hiện tại của từng sản phẩm; toàn bộ 3 Concurrency tests cũ vẫn pass.

#### Thành viên 3: Performance — Cache-Aside, Logical CQRS & Search (Mục 3 + Mục 2.3b)
- **Phạm vi file/module sở hữu:**
  - `V5__add_cqrs_query_indexes.sql`.
  - `Config/RedisConfig.java`, `Events/DomainEvents.java`, `Events/CacheInvalidationListener.java`.
  - Tách cấu trúc `Services/Command/` và `Services/Query/` (`ProductQueryService`, `OrderQueryService`, `CustomerQueryService`, `EmployeeQueryService`, `KpiQueryService`).
  - `Repositories/Specification/`: `ProductSpecification.java`, `OrderSpecification.java`.
  - `Model/Response/Projection/`: `ProductSummaryProjection`, `OrderSummaryProjection`, `EmployeeKpiResponse`, `InventoryAuditLogResponse`.
- **Checklist công việc (`T3.1` – `T3.7`):**
  - `T3.1`: Cấu hình `RedisTemplate` / `CacheManager` (Jackson JSON serializer, TTL + jitter, xử lý fallback an toàn nếu Redis tạm mất kết nối ở Query Side).
  - `T3.2`: Viết `V5__add_cqrs_query_indexes.sql` thêm composite indexes cho truy vấn tìm kiếm sản phẩm, đơn hàng và audit log.
  - `T3.3`: Tái cấu trúc phân tách **Logical CQRS**: chuyển các luồng đọc sang `Services/Query/` với `@Transactional(readOnly = true)`, giữ nguyên luồng ghi ở `Services/Command/`.
  - `T3.4`: Áp dụng **Cache-Aside** cho `ProductQueryService` (`getProductById`, `searchProducts`) kèm cơ chế `ktpm:cache:products:version` và chống Cache Penetration/Stampede.
  - `T3.5`: Viết `CacheInvalidationListener` với `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` lắng nghe `ProductChangedEvent` và `StockChangedEvent` từ TV2.
  - `T3.6`: Xây dựng `ProductSpecification` & `OrderSpecification` phục vụ lọc đa tiêu chí trên `GET /api/v1/products` và `GET /api/v1/orders`, cùng `KpiQueryService` (`GET /api/v1/employees/{id}/kpi`).
  - `T3.7`: Viết unit/integration tests chứng minh Cache Hit/Miss, không xóa cache khi transaction rollback, và kiểm tra SQL query count không bị N+1.
- **Tiêu chí hoàn thành (DoD):** `GET /api/v1/products/{id}` ở lần gọi thứ 2 không phát sinh SQL query xuống DB (Cache Hit); khi `createOrder` bị rollback (ví dụ hết hàng), cache sản phẩm không bị sai lệch; lọc đa tiêu chí & KPI query chạy đúng với `H2` test và `MySQL 8.0`.

#### Thành viên 4: Resilience, Load Shedding & Benchmark Verification (Mục 4 + QA/Locust)
- **Phạm vi file/module sở hữu:**
  - Bổ sung dependencies `resilience4j-spring-boot3`, `spring-boot-starter-actuator`, `micrometer-registry-prometheus` (nếu theo dõi metrics) vào `pom.xml`.
  - `Resilience/` & `Security/Filters/`: `RateLimitingFilter.java` (Redis Lua Token Bucket), `LoadSheddingFilter.java`, `BulkheadConfiguration.java`.
  - Cập nhật `Exceptions/GlobalExceptionHandler.java` xử lý `BulkheadFullException` (`503`), `RateLimitExceededException` (`429`), chuẩn hóa JSON response.
  - Mở rộng `src/test/java/com/test/ktpm/Resilience/` (BulkheadTest, RateLimitTest, LoadSheddingTest) và nâng cấp `benchmark-load-testing-ktpm.ipynb` (hoặc kịch bản Locust Phase 2) + cập nhật tài liệu benchmark.
- **Checklist công việc (`T4.1` – `T4.7`):**
  - `T4.1`: Cấu hình Tomcat threads, HikariCP pool & Spring Boot Actuator (`/actuator/health`, `/actuator/metrics`).
  - `T4.2`: Tích hợp **Resilience4j Bulkhead** cô lập 3 vùng `orderCheckoutBulkhead`, `authBcryptBulkhead`, `catalogReadBulkhead`; cấu hình fallback trả `503`.
  - `T4.3`: Viết Redis Lua script & `RateLimiterService` (Token Bucket phân tán theo IP/User/Endpoint tier) dùng chung cho cả Gatekeeper (phối hợp TV1) và tầng App, trả `429` + `Retry-After` + `X-RateLimit-*`.
  - `T4.4`: Triển khai `LoadSheddingFilter` theo 3 mức ưu tiên (`CRITICAL`, `NORMAL`, `LOW`) dựa trên `inFlightRequests` & HikariCP/Tomcat utilization, trả `503` sớm khi quá tải.
  - `T4.5`: Cập nhật `GlobalExceptionHandler` chuẩn hóa `409` / `429` / `503` cho toàn hệ thống.
  - `T4.6`: Viết bộ Integration/Concurrency tests cho Bulkhead isolation, Rate Limiting burst/refill và Load Shedding priority preservation.
  - `T4.7`: Nâng cấp kịch bản Locust Benchmark Phase 2 kiểm chứng toàn bộ: Duplicate Order spam, Revoked Token, Cache Hit ratio, Bulkhead isolation, `429` & `503`, Deep DB Integrity Check (tổng hợp số liệu báo cáo Phase 2).
- **Tiêu chí hoàn thành (DoD):** Khi bắn flood `LOW` priority hoặc login flood, nhóm `CRITICAL` vẫn đạt tỷ lệ thành công >= 99%; Rate Limit trả đúng `429` và hồi phục sau cửa sổ refill; Deep DB Integrity Check sau Locust Benchmark đạt `DATABASE 100% CONSISTENT`.

---

### 7.3. Lộ trình Thực hiện 4 Tuần & Phụ thuộc Giữa 4 Track

```mermaid
flowchart LR
    W1["Tuần 1: Chốt Shared Contracts, Docker + Redis, Flyway V3-V4-V5"] --> W2["Tuần 2: Triển khai song song 4 Track độc lập"]
    W2 --> W3["Tuần 3: Tích hợp Gatekeeper + Domain Events + Resilience"]
    W3 --> W4["Tuần 4: End-to-End Tests, Locust Phase 2 Benchmark & Tài liệu"]
```

| Thời gian | Thành viên 1 (Gatekeeper & Auth) | Thành viên 2 (Domain, Idemp & Audit) | Thành viên 3 (Cache-Aside & CQRS) | Thành viên 4 (Resilience & Locust) |
| :--- | :--- | :--- | :--- | :--- |
| **Tuần 1** *(Khởi tạo & Contracts)* | Dựng `ktpm-redis` + `docker-compose.yml` mạng 2 lớp; chốt Trusted Headers; tạo `V3` | Chốt Domain Events & Redis keys; tạo `V4` (`employees`, `idempotency_keys`, `inventory_audit_logs`) | Cấu hình Redis Spring; tạo `V5` indexes; dựng khung `Command/` & `Query/` packages | Thêm Resilience4j + Actuator; chốt chuẩn lỗi `429`/`503` & Redis Lua Rate Limiter |
| **Tuần 2** *(Core Coding)* | Access/Refresh Token + Redis Blacklist + dựng module `gatekeeper/` | CRUD `Employee` + phân quyền cấp bậc + `IdempotencyService` + `InventoryAuditService` | Tách `ProductQueryService`/`OrderQueryService` + Cache-Aside + `Specification` | Triển khai 3 Bulkhead + `RateLimitingFilter` + `LoadSheddingFilter` |
| **Tuần 3** *(Tích hợp chéo)* | Bật `EdgeJwtAndBlacklistFilter` & `InternalGatewayAuthFilter`; nối Rate Limit với TV4 | Gắn `Employee` vào `Customer`/`Order`; nối `EmployeeStatusChangedEvent` với TV1 & `StockChangedEvent` với TV3 | Hoàn thiện `AFTER_COMMIT` invalidation listener & `KpiQueryService`; kiểm tra không N+1 | Tích hợp Edge Rate Limit vào Gatekeeper; test Bulkhead & Load Shedding trên Docker Compose 4 container |
| **Tuần 4** *(Kiểm chứng & Đóng gói)* | Test bypass Gatekeeper, test token reuse & employee terminated E2E | Test concurrency Idempotency + cân bằng `inventory_audit_logs` | Đo Cache Hit Ratio & latency trước/sau CQRS; cập nhật `docs/api-specification.md` | Chạy Locust Stress Test Phase 2, Deep DB Integrity Check, xuất biểu đồ & hoàn tất báo cáo |

### 7.4. Quy trình Git & Kiểm soát Xung đột

- **Mô hình nhánh:** `main` (ổn định) ← `develop` (tích hợp) ← nhánh tính năng `feat/tv{1..4}-<ten-tinh-nang>`.
- **Thứ tự merge lên `develop` khuyến nghị ở mỗi mốc tích hợp:**
  1. `TV2` (`V4` + `DomainEvents` + `Command` hooks) →
  2. `TV3` (`V5` + `Query` + `CacheInvalidationListener`) →
  3. `TV1` (`V3` + `Auth` + `Gatekeeper`) →
  4. `TV4` (`Resilience` filters + `GlobalExceptionHandler` + `Locust`).
- **Quy tắc bắt buộc trên mỗi PR (theo [`AGENTS.md`](../AGENTS.md)):**
  - Chạy `./mvnw test` pass 100% (bao gồm 5 Controller tests + 3 Concurrency tests Phase 1 + tests mới Phase 2).
  - Không sửa lại `V1`–`V2` hoặc slot migration của thành viên khác.
  - Cập nhật `docs/logs/changelog.md` (`IN_PROGRESS` → `DONE`) và đồng bộ `docs/logs/codebase-log.md`.

---

## Phần 8: Chiến lược Kiểm thử, Benchmark Locust Phase 2 & Quản trị Rủi ro

### 8.1. Ma trận Kiểm thử Tự động Phase 2

| Thành phần / Pattern | Loại test | Kịch bản kiểm chứng cốt lõi |
| :--- | :--- | :--- |
| **Idempotency (2.1)** | Integration + Concurrency | 5 luồng bắn đồng thời `POST /api/v1/orders` cùng `Idempotency-Key`: chỉ 1 đơn được tạo, kho trừ đúng 1 lần; retry sau khi xong nhận nguyên response cũ; đổi body cùng key bị từ chối |
| **Refresh & Blacklist (2.2)** | Security Integration | Access token hết hạn sau TTL; `refresh` xoay vòng token cũ; dùng lại refresh token cũ thu hồi cả `token_family`; `logout` hoặc `TERMINATED` bị chặn `401`/`403` ngay tức thì |
| **Employee & Audit Log (2.3)** | Integration + DB Assert | `MANAGER` chỉ xem được đơn của mình & cấp dưới; tạo/hủy/sửa đơn/điều chỉnh kho đều sinh đúng bản ghi `inventory_audit_logs` khớp tổng tồn kho |
| **Cache-Aside & CQRS (3)** | Integration + Spy/Metrics | Lần `GET /products/{id}` thứ 2 là Cache Hit (0 SQL select); transaction rollback không làm bẩn cache; transaction commit xong mới xóa cache (`AFTER_COMMIT`); tìm kiếm đa tiêu chí đúng kết quả |
| **Bulkhead (4.1)** | Resilience Concurrency | Bão hòa `authBcryptBulkhead` hoặc `orderCheckoutBulkhead` bằng luồng chậm nhưng `catalogReadBulkhead` vẫn phục vụ bình thường; vượt ngưỡng trả `503` |
| **Rate Limiting (4.2)** | Integration | Vượt ngưỡng token bucket trả `429` + header `Retry-After` & `X-RateLimit-Remaining`; chờ hết cửa sổ refill gọi lại thành công `200` |
| **Load Shedding (4.3)** | Load / Filter Test | Khi đẩy tải giả lập vượt ngưỡng vàng/đỏ, request `LOW` bị cắt (`503`) trước, `CRITICAL` vẫn đạt 200 |
| **Gatekeeper (5)** | E2E Docker Compose | Gọi trực tiếp `ktpm-app` bỏ qua `ktpm-gatekeeper` bị từ chối; giả mạo header `X-User-Role: ROLE_ADMIN` từ client bị Gatekeeper strip sạch; container `ktpm-gatekeeper` không kết nối được `ktpm-db` |

### 8.2. Kịch bản Benchmark Locust Phase 2 & KPI Mục tiêu

Mở rộng kịch bản 3 Persona của Phase 1 trong `benchmark-load-testing-ktpm.ipynb` thêm các tác vụ kiểm chứng Phase 2:
- **CustomerShopperUser:** Thêm `Idempotency-Key` retry ngẫu nhiên (10% request cố tình gửi lặp để xác minh 0 duplicate order), dùng `POST /auth/refresh`, gọi `GET /products` có bộ lọc đa tiêu chí (đo Cache Hit Ratio).
- **WarehouseAdminUser:** Tạo/cập nhật `Employee`, điều chỉnh kho `POST /products/{id}/stock-adjustments`, đối chiếu `inventory_audit_logs`, kiểm tra `GET /employees/{id}/kpi`, test `revoke` token.
- **FlashSaleSpammerUser + BadActor:** Bắn burst vượt ngưỡng để kiểm chứng `429 Too Many Requests`, spam token đã logout để kiểm chứng chặn ngay tại Gatekeeper, và đẩy tải cao kiểm chứng `503` Load Shedding bảo vệ `CRITICAL` traffic.

| Chỉ số đo đạc | Baseline Phase 1 | Mục tiêu Phase 2 |
| :--- | :---: | :---: |
| **Tỷ lệ lỗi hệ thống (5xx ngoài ý muốn)** | `0.0%` (tại 100 VU) | `0.0%` (chỉ có `429`/`503` chủ động khi cố tình test quá tải) |
| **Độ trễ đọc danh mục `GET /products` (Median / P95)** | `~11 ms / ~45 ms` | **`<= 5 ms / <= 15 ms`** (khi Cache Hit >= 80%) |
| **Tỷ lệ duplicate order khi retry mạng** | Chưa bảo vệ | **`0` đơn trùng** |
| **Thời gian vô hiệu hóa token khi nhân viên nghỉ việc** | Tối đa `24 giờ` | **`< 1 giây`** (chặn tức thì tại Gatekeeper) |
| **Tính toàn vẹn kho + Audit Log sau stress test** | `quantity_in_stock >= 0` | `quantity_in_stock >= 0` **và** khớp 100% tổng `inventory_audit_logs.delta_qty` |

### 8.3. Quản trị Rủi ro Kỹ thuật & Phương án Dự phòng

| Rủi ro | Tác động | Biện pháp phòng ngừa & Fallback |
| :--- | :--- | :--- |
| **Redis gặp sự cố / mất kết nối** | Lỗi hàng loạt nếu phụ thuộc cứng | Query Side (`Cache-Aside`) bắt exception Redis và **degrade về đọc trực tiếp MySQL**; Rate Limiter/Idempotency có cờ cấu hình fallback sang DB hoặc Local Bucket (chống sập toàn hệ thống). |
| **Sai lệch Cache tồn kho** | Hiển thị sai `qty` hoặc trừ nhầm kho | Command Side luôn khóa & đọc trực tiếp MySQL (`PESSIMISTIC_WRITE`), chỉ xóa cache ở `AFTER_COMMIT`; TTL cache ngắn (5 phút) làm lớp an toàn cuối. |
| **Gatekeeper thành điểm nghẽn (SPOF)** | Chậm hoặc nghẽn toàn bộ API | Gatekeeper dùng WebFlux non-blocking (Netty), không giữ DB connection, chỉ xác thực JWT + check Redis rất nhẹ; có thể scale ngang `ktpm-gatekeeper` nếu cần. |
| **Xung đột merge giữa 4 thành viên** | Lỗi build, đụng file migration | Cố định trước 5 Shared Contracts (Phần 6), tách hẳn slot Flyway `V3`/`V4`/`V5`, tách `Command/` và `Query/` packages, merge tích hợp theo tuần. |
