# ByteMe — Hệ thống Đặt đồ ăn (Restaurant Ordering Backend)

Backend REST API đặt món cho nhà hàng phục vụ một cơ sở duy nhất, hỗ trợ ăn tại chỗ (`DINE_IN`) và giao hàng tận nơi (`DELIVERY`), đi kèm API Gateway biên (`byteme-gatekeeper`), Redis Cache-Aside và kiểm soát đồng thời an toàn giao dịch.

- **Ngôn ngữ & Nền tảng:** Java 21, Spring Boot 3.5.16, Spring Cloud Gateway (`gatekeeper/`), MySQL 8.4, Redis 7, Spring Data JPA, Spring Security (JWT RS256), Micrometer / Actuator.
- **Tài liệu API:**
  - Swagger UI: http://localhost:8080/swagger-ui/index.html
  - Đặc tả OpenAPI 3.0: http://localhost:8080/openapi.yaml
- **Tài liệu thiết kế & log Phase 2:** Xem thư mục [docs/](docs/).

---

## 1. Tính năng chính

- **Xác thực, Phân quyền (RBAC) & Chống quá tải Auth:** Đăng ký tài khoản (`POST /api/auth/register`), đăng nhập cấp token JWT bất đối xứng (`RS256`), giới hạn tần suất (Rate Limiting theo IP/email, hỗ trợ Redis shared quota qua Lua script và fallback in-memory). Bảo vệ luồng BCrypt bằng **Bulkhead** (`BulkheadPasswordHasher` + `Semaphore`) và **`LoadSheddingFilter`** trả `503 AUTH_BUSY` (`Retry-After`) để bão đăng nhập không làm chậm luồng đọc thực đơn và đặt hàng. Ba vai trò độc lập:
  - `CUSTOMER`: Duyệt thực đơn, quản lý giỏ hàng, đặt đơn, xem và hủy đơn của mình (khi ở `PENDING`).
  - `EMPLOYEE`: Tra cứu danh sách đơn cần xử lý, xác nhận đơn và cập nhật tiến độ (`CONFIRMED`, `PROCESSING`, `SHIPPING`, `COMPLETED`, `CANCELLED`).
  - `ADMIN`: Quản trị thực đơn (thêm, cập nhật giá/tồn kho, ngừng kinh doanh món ăn) và xem `/actuator/metrics/**`.
- **Thực đơn, Logical CQRS & Cache-Aside:** Tách Query Side (`MenuQueryService`) khỏi Command Side (`FoodService`); đọc thực đơn và chi tiết món qua **Redis Cache-Aside** tách `MenuItemView` (TTL `60s` + jitter) và `stock` (TTL `3s`), làm mới sau commit (`@TransactionalEventListener(AFTER_COMMIT)`), tự động fallback fail-fast về MySQL khi Redis mất kết nối.
- **Tạo đơn hàng đồng thời & Vòng đời đơn:** Khóa bi quan `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) theo **Lock Ordering** (`User → Cart → Order → Food` theo `id` tăng dần) trừ tồn kho, lưu snapshot cố định tên/đơn giá và dọn giỏ trong **một database transaction duy nhất**; hoàn lại tồn kho khi đơn chuyển sang `CANCELLED`. Các xung đột khóa DB tạm thời được thử lại có kiểm soát tại tầng Backend (`TransientRetryExecutor` ngoài `@Transactional` với Exponential Backoff + Full Jitter & Retry Budget `<= 20%`); không retry ở tầng HTTP/Gatekeeper.
- **Bảo vệ biên (`byteme-gatekeeper`):** Spring Cloud Gateway đứng ở `public-net`, chỉ nắm `public.pem` (không có `private.pem` hay thông tin DB), giới hạn kích thước request (`413`), rate limit biên, xác thực JWT RS256, gỡ header giả mạo và ký HMAC chuyển tiếp vào `byteme-backend` cô lập trong `internal-net` (`InternalGatewayFilter`).

---

## 2. Kiến trúc & Cấu trúc mã nguồn

Mã nguồn Backend được tổ chức theo **kiến trúc phân tầng kỹ thuật (Package-by-Layer)** với ranh giới trách nhiệm rõ ràng (`controller` → `service` → `repository`), đi kèm module biên độc lập `gatekeeper/`:

- [**`controller`**](src/main/java/org/example/controller): Tiếp nhận HTTP/JSON, kiểm tra ràng buộc đầu vào (`@Valid`), bóc tách `CurrentUser`, bọc `TransientRetryExecutor` ngoài `@Transactional` cho các thao tác ghi có khóa DB.
- [**`service`**](src/main/java/org/example/service): Xử lý quy tắc nghiệp vụ, quản lý giao dịch (`@Transactional`) và Query Side `MenuQueryService`. Tầng nghiệp vụ **độc lập hoàn toàn với web framework, thư viện DB và Redis client** (được kiểm tra tự động bởi ArchUnit).
- [**`repository`**](src/main/java/org/example/repository): Truy cập dữ liệu qua Spring Data JPA (`PESSIMISTIC_WRITE` cho đường ghi).
- [**`entity`**](src/main/java/org/example/entity): Các JPA entity (`User`, `Category`, `Food`, `Cart`, `CartItem`, `Order`, `OrderItem`) và enums (`AccountStatus`, `OrderStatus`, `OrderType`, `PaymentMethod`).
- [**`dto`**](src/main/java/org/example/dto): Phân tách `dto/request/` (7 HTTP Request DTO), `dto/response/` (8 HTTP Response DTO) và 7 DTO nội bộ ở `dto/` (`AccessToken`, `AccountCredential`, `LoginCommand`, `LoginResult`, `MenuItemView`, `NewCustomer`, `RegisterCommand`).
- [**`config`**](src/main/java/org/example/config) & [**`platform`**](src/main/java/org/example/platform): `SecurityConfiguration`, adapter Redis cache (`platform/cache`), cấu hình (`platform/config`), `TransientRetryExecutor` (`platform/resilience`), Bulkhead/RateLimit/JWT/HMAC/InternalGateway (`platform/security`) và `LoadSheddingFilter` (`platform/web`).
- [**`common`**](src/main/java/org/example/common) & [**`shared/api`**](src/main/java/org/example/shared/api): `GlobalErrors`, `BusinessException`, `CurrentUser`, `ApiError`, `AuthenticatedUser`, `Role`, `ErrorCodes`, `RedisKeys`, `MenuChangedEvent`, `StockChangedEvent`, `ServiceUnavailableException`.
- [**`gatekeeper/`**](gatekeeper): Module Spring Cloud Gateway (Java 21, WebFlux) đóng gói `gatekeeper.jar`, chạy tách container ở `public-net`.

```text
├── src/main/java/org/example/
│   ├── controller/           # AuthController, AuthErrors, AuthJsonAdvice, FoodController, CartController, OrderController
│   ├── service/              # RegisterService, LoginService, FoodService, MenuQueryService, CartService, OrderService, Ports
│   ├── repository/           # AccountRepository, MySqlAccountRepository, User/Category/Food/Cart/OrderRepository
│   ├── entity/               # User, Category, Food, Cart, CartItem, Order, OrderItem, enums
│   ├── dto/
│   │   ├── request/          # RegisterRequest, LoginRequest, FoodRequest, AddToCartRequest, UpdateCartItemRequest, CreateOrderRequest, StatusRequest
│   │   ├── response/         # AccountRecord, TokenResponse, FoodDto, CartDto, CartItemDto, OrderDto, OrderItemDto, OrderPage
│   │   └── ...               # 7 DTO nội bộ (AccessToken, AccountCredential, LoginCommand, LoginResult, MenuItemView, NewCustomer, RegisterCommand)
│   ├── config/               # SecurityConfiguration
│   ├── platform/             # cache/, config/, resilience/, security/, web/
│   ├── common/               # BusinessException, GlobalErrors, CurrentUser, ApiError
│   └── shared/api/           # AuthenticatedUser, Role, ErrorCodes, RedisKeys, Events, ServiceUnavailableException
└── gatekeeper/               # Module Spring Cloud Gateway (filters/, ratelimit/, security/, config/)
```

---

## 3. Cài đặt và khởi chạy

### Yêu cầu môi trường
- Java 21 trở lên
- Docker & Docker Compose
- Python 3 (thư viện `cryptography==50.0.2` để sinh cặp khóa RSA cho JWT)

### Bước 1: Chuẩn bị cặp khóa RSA cho JWT
```sh
python3 -m venv .venv

# Linux / macOS:
.venv/bin/pip install cryptography==50.0.2
.venv/bin/python scripts/generate-keys.py

# Windows (PowerShell):
.\.venv\Scripts\pip install cryptography==50.0.2
.\.venv\Scripts\python scripts/generate-keys.py
```

### Bước 2: Khởi chạy hệ thống

#### Cách 1: Sử dụng Docker Compose (Khuyên dùng — 4 container cô lập mạng)
Stack gồm `mysql`, `redis`, `byteme-backend` (chỉ trong `internal-net`) và `byteme-gatekeeper` (mở `127.0.0.1:8080`, chỉ mount `public.pem`):

```sh
# Chuẩn bị bản sao khóa phân quyền cho container Docker (.local/docker-keys/)
python scripts/prepare-docker-keys.py

# Khởi chạy toàn bộ 4 container và chờ healthy
docker compose up --build -d --wait

# Nạp dữ liệu mẫu vào MySQL (chạy một lần)
docker compose exec mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" < /opt/byteme/seed.sql'
```

#### Cách 2: Chạy trực tiếp trên máy host (Local JVM)
Ở chế độ mặc định local (`application.yml`), Redis cache, Redis rate-limit và xác thực chữ ký gateway nội bộ đều đặt `false` để có thể chạy trực tiếp `byteme-backend` với MySQL 8.4 trên cổng `3306` *(lưu ý: `compose.yaml` mặc định không expose port `3306` ra host để giữ cô lập `internal-net`, nên dùng MySQL local hoặc map tạm port khi dev)*:

- **Linux / macOS**:
  ```sh
  DB_URL=jdbc:mysql://localhost:3306/starter DB_USERNAME=starter DB_PASSWORD=local-development-only ./mvnw spring-boot:run
  ```
- **Windows (PowerShell)**:
  ```powershell
  $env:DB_URL="jdbc:mysql://localhost:3306/starter"; $env:DB_USERNAME="starter"; $env:DB_PASSWORD="local-development-only"; .\mvnw.cmd spring-boot:run
  ```

### Bước 3: Tài khoản thử nghiệm (Seed Accounts)
Sau khi nạp [seed.sql](src/main/resources/db/seed.sql), hệ thống có sẵn các tài khoản với mật khẩu chung là **`ByteMeDemo!2026`**:
- **ADMIN:** `admin@byteme.example` (thêm, sửa, ngừng kinh doanh món, xem `/actuator/metrics/**`)
- **EMPLOYEE:** `huong.employee@byteme.example` hoặc `nam.employee@byteme.example` (tiếp nhận & xử lý đơn)
- **CUSTOMER:** `an.customer@byteme.example`, `binh.customer@byteme.example`, `chi.customer@byteme.example` (đặt món, quản lý giỏ hàng)

Sinh nhanh token JWT fixture để kiểm tra phân quyền:
```sh
bash scripts/issue-local-tokens.sh
```

---

## 4. Danh sách API (18 Use Cases)

| UC | Method | Endpoint | Quyền hạn | Mô tả tóm tắt |
| :--- | :--- | :--- | :--- | :--- |
| **UC01** | POST | `/api/auth/register` | Public | Đăng ký tài khoản khách hàng |
| **UC02** | POST | `/api/auth/token` | Public | Đăng nhập và nhận accessToken JWT |
| **UC03** | GET | `/api/foods?categoryId=` | Public | Xem danh sách món ăn đang bán |
| **UC04** | GET | `/api/foods/{id}` | Public | Xem chi tiết thông tin một món ăn |
| **UC05** | GET | `/api/foods/search?q=&categoryId=` | Public | Tìm kiếm món ăn theo từ khóa và danh mục |
| **UC06** | POST | `/api/foods` | ADMIN | Thêm món ăn mới vào thực đơn |
| **UC07** | PUT | `/api/foods/{id}` | ADMIN | Cập nhật thông tin món ăn, giá bán, tồn kho |
| **UC08** | DELETE | `/api/foods/{id}` | ADMIN | Ngừng kinh doanh món ăn (Soft delete) |
| **UC09** | GET | `/api/cart` | CUSTOMER | Xem giỏ hàng hiện tại của khách |
| **UC10** | POST | `/api/cart/items` | CUSTOMER | Thêm món ăn vào giỏ hàng |
| **UC11** | PUT | `/api/cart/items/{cartItemId}` | CUSTOMER | Cập nhật số lượng món trong giỏ |
| **UC12** | DELETE | `/api/cart/items/{cartItemId}` | CUSTOMER | Xóa món khỏi giỏ hàng |
| **UC13** | POST | `/api/orders` | CUSTOMER | Tạo đơn hàng mới từ giỏ hàng hiện tại |
| **UC14** | GET | `/api/orders/{orderId}` | CUSTOMER / EMPLOYEE | Xem chi tiết đơn hàng (khách chỉ xem đơn của mình) |
| **UC15** | DELETE | `/api/orders/{orderId}` | CUSTOMER | Khách hủy đơn hàng của mình (khi ở PENDING) |
| **UC16** | POST | `/api/orders/{orderId}/confirm` | EMPLOYEE | Tiếp nhận và xác nhận đơn hàng |
| **UC17** | PUT | `/api/orders/{orderId}/status` | EMPLOYEE | Cập nhật trạng thái đơn (chế biến, giao hàng, hoàn thành, hủy) |
| **UC18** | GET | `/api/orders?status=&orderType=&page=&size=` | EMPLOYEE | Tra cứu danh sách đơn hàng cần xử lý có phân trang |

---

## 5. Quy trình Đặt hàng & Vòng đời đơn

### Tạo đơn hàng (`POST /api/orders`)
Client không gửi danh sách món hay đơn giá; hệ thống tự đọc từ giỏ hàng hiện tại và tính toán tổng tiền.

- **Đơn ăn tại chỗ (`DINE_IN`):**
  ```json
  {
    "orderType": "DINE_IN",
    "tableNumber": "B05",
    "paymentMethod": "CASH",
    "note": "Ít cay"
  }
  ```
  *Phương thức thanh toán:* `CASH` hoặc `BANK_TRANSFER`.

- **Đơn giao hàng (`DELIVERY`):**
  ```json
  {
    "orderType": "DELIVERY",
    "recipientName": "Nguyễn Văn A",
    "shippingPhone": "0900000004",
    "shippingAddress": "123 Đường ABC, Phường 1, Quận 1",
    "paymentMethod": "COD"
  }
  ```
  *Phương thức thanh toán:* `COD` hoặc `BANK_TRANSFER`.

### Vòng đời trạng thái đơn hàng
```text
[PENDING] ──► [CONFIRMED] ──► [PROCESSING] ──(DINE_IN)──────────► [COMPLETED]
    │              │                │
    │              │                └──(DELIVERY)──► [SHIPPING] ──► [COMPLETED]
    │              │                                     │
    └──────────────┴─────────────────────────────────────┴──────► [CANCELLED]
```
- Khách hàng chỉ được hủy đơn khi ở trạng thái `PENDING`.
- Nhân viên có quyền hủy đơn ở `PENDING`, `CONFIRMED` hoặc `PROCESSING`.
- Khi đơn chuyển sang `CANCELLED`, hệ thống tự động hoàn lại tồn kho trong cùng database transaction.

---

## 6. Kiểm thử

- **Backend Unit, Web & Architecture Tests (không yêu cầu Docker):**
  ```sh
  ./mvnw test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest"
  ```
  *Kiểm tra nghiệp vụ, retry policy, bảo mật MockMvc và 5 luật phân tầng ArchUnit ([`ArchitectureTest.java`](src/test/java/org/example/ArchitectureTest.java)).*

- **Gatekeeper Tests:**
  ```sh
  # Không cần Docker (bỏ qua Redis Testcontainers):
  ./mvnw -f gatekeeper/pom.xml test -Dtest="!*IntegrationTest"

  # Toàn bộ Gatekeeper suite (yêu cầu Docker):
  ./mvnw -f gatekeeper/pom.xml test
  ```

- **Toàn bộ Backend Test Suites (yêu cầu Docker daemon cho Testcontainers MySQL 8.4 & Redis 7):**
  ```sh
  ./mvnw test
  ```

- **Kiểm thử kịch bản API tự động (Black-box Test):**
  ```sh
  python -X utf8 scripts/test-endpoints.py
  ```

- **Đo tải k6 & Báo cáo bảo mật:**
  - Kịch bản k6 mixed-load Phase 2: [kaggle/script/k6-mixed-load.js](kaggle/script/k6-mixed-load.js) & hướng dẫn tại [kaggle/script/README.md](kaggle/script/README.md).
  - Baseline k6 Phase 1 trên Kaggle CPU: [kaggle/results/phase1-baseline/README.md](kaggle/results/phase1-baseline/README.md).
  - Đánh giá OWASP ZAP & kiểm tra phân quyền BOLA: [docs/security-report.md](docs/security-report.md).

---

## 7. Tài liệu kỹ thuật chi tiết

| Tài liệu | Đường dẫn | Nội dung chính |
| :--- | :--- | :--- |
| **Kế hoạch Phase 2** | [docs/phase2-improvements.md](docs/phase2-improvements.md) | Thiết kế tổng thể Phase 2 (Pessimistic Locking, DB Retry, Cache-Aside, Bulkhead, Gatekeeper) & phân công 4 thành viên |
| **Nghiên cứu Design Patterns** | [docs/design-pattern-research.md](docs/design-pattern-research.md) | Phân tích lý thuyết & phương án mẫu thiết kế cho Mục 2–5 |
| **Kiến trúc hệ thống** | [docs/architecture-single-restaurant.md](docs/architecture-single-restaurant.md) | Phân tầng theo nhiệm vụ, sequence diagrams tạo đơn & hủy đơn, quy tắc transaction |
| **Thiết kế CSDL** | [docs/database-design.md](docs/database-design.md) | Schema 7 bảng MySQL, khóa ngoại, snapshot giá và múi giờ UTC |
| **Khảo sát `EXPLAIN ANALYZE`** | [docs/phase2-explain.md](docs/phase2-explain.md) | Kết quả đo tham khảo về index thực đơn/đơn hàng (kèm thí nghiệm Kaggle tại [kaggle/index/README.md](kaggle/index/README.md)) |
| **Báo cáo Bảo mật** | [docs/security-report.md](docs/security-report.md) | Kết quả quét lỗ hổng OWASP ZAP và kiểm thử phân quyền BOLA |
| **Bản đồ Mã nguồn** | [docs/logs/codebase-log.md](docs/logs/codebase-log.md) | Danh mục kiến trúc mốc nền và delta TV1–TV4 ([TV1](docs/logs/tv1/codebase-log.md)) |
| **Tiến độ Công việc** | [docs/logs/workload-checklist.md](docs/logs/workload-checklist.md) | Checklist 36 hạng mục Phase 2 và bằng chứng kiểm chứng |
