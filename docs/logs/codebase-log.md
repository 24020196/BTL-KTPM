# Codebase Log — Dự án ByteMe (`org.example`)

> [← Quay lại README chính](../../README.md) | [Xem Nhật ký Thay đổi (`changelog.md`)](./changelog.md) | [Xem Workload Checklist (`workload-checklist.md`)](./workload-checklist.md)

Tài liệu này là bản đồ kiến trúc và danh mục chi tiết toàn bộ mã nguồn, cơ sở dữ liệu, cấu hình, bộ kiểm thử, script vận hành và báo cáo benchmark/bảo mật hiện tại của dự án **ByteMe** (`org.example`, baseline commit `be5eb8a`). Mọi AI Agent phải đọc tài liệu này trước khi phân tích, lập kế hoạch hoặc sửa đổi mã nguồn, và cập nhật đồng bộ sau khi hoàn tất thay đổi.

---

## 1. Tổng quan Dự án, Tech Stack & Cấu hình Build/Deploy

- **Tên / Artifact:** `org.example:byteme:0.0.1-SNAPSHOT` (`ByteMe — backend đặt món cho một nhà hàng`)
- **Baseline Commit:** `be5eb8a` (`phase 2 initial`)
- **Kiến trúc:** Phân tầng theo nhiệm vụ (**Package-by-Layer**: `controller` → `service` → `repository`), ranh giới tầng được kiểm tra tự động bằng **ArchUnit** (`ArchitectureTest`).
- **Entrypoint:** `org.example.Application` (`@SpringBootApplication`).

### 1.1. Công nghệ & Dependencies (`pom.xml`)

| Thành phần | Công nghệ / Thư viện | Phiên bản / Ghi chú |
| :--- | :--- | :--- |
| Ngôn ngữ | Java | `21` |
| Framework | `spring-boot-starter-parent` | `3.5.16` |
| Web & Validation | `spring-boot-starter-web`, `spring-boot-starter-validation` | REST JSON, strict enum/int deserialization |
| Data & Persistence | `spring-boot-starter-data-jpa`, `mysql-connector-j` (runtime) | MySQL `8.4`, `open-in-view: false` |
| Security & JWT | `spring-boot-starter-security`, `spring-boot-starter-oauth2-resource-server`, `jjwt-*` | JWT bất đối xứng **RS256** (`jjwt 0.13.0`), BCrypt |
| Monitoring | `spring-boot-starter-actuator` | Health check (`/actuator/health`) |
| API Docs | `springdoc-openapi-starter-webmvc-ui` | `2.8.17` (đọc file viết tay `/openapi.yaml`) |
| Boilerplate | `lombok` (optional + compiler annotationProcessorPath) | — |
| Testing | `spring-boot-starter-test`, `org.testcontainers:junit-jupiter`, `org.testcontainers:mysql`, `archunit-junit5` (`1.4.1`) | Testcontainers MySQL 8.4 + ArchUnit 5 luật |

### 1.2. Cấu hình Ứng dụng, Build & Deploy

- **`src/main/resources/application.yml`**:
  - `spring.application.name: byteme`, `autoconfigure.exclude: UserDetailsServiceAutoConfiguration`.
  - `datasource`: `${DB_URL}`, `${DB_USERNAME}`, `${DB_PASSWORD}`, `hikari.connection-init-sql: SET time_zone = '+00:00'`.
  - `jackson.deserialization`: `fail-on-numbers-for-enums: true`, `accept-float-as-int: false`.
  - `jpa`: `open-in-view: false`, `hibernate.ddl-auto: none`, `hibernate.jdbc.time_zone: UTC`.
  - `auth`: `private-key-file` (`.local/private.pem`), `public-key-file` (`.local/public.pem`), `ttl-seconds: 5400`, `login.email-limit: 10`, `login.ip-limit: 100`, `login.window-seconds: 900`.
  - `server.port`: `${SERVER_PORT:8080}`.
  - `springdoc.swagger-ui.url`: `/openapi.yaml`.
- **`src/main/resources/application-test.yml`**: `spring.jpa.show-sql: false` (connection cấp bởi Testcontainers `@DynamicPropertySource`).
- **`Dockerfile`**: Multi-stage build (`eclipse-temurin:21-jdk` đóng gói `target/application.jar` → `eclipse-temurin:21-jre` chạy với user non-root `10001:10001`, expose `8080`).
- **`compose.yaml`**:
  - `mysql` (`mysql:8.4`, bind `127.0.0.1:${DB_PORT:-3306}:3306`, mount `schema.sql` vào `/docker-entrypoint-initdb.d/01-schema.sql` và `seed.sql` vào `/opt/byteme/seed.sql`, healthcheck TCP).
  - `backend` (build `.`, bind `127.0.0.1:${SERVER_PORT:-8080}:8080`, mount `./.local/docker-keys:/run/auth:ro`, phụ thuộc `mysql` healthy).
- **`.env.example`**: Biến mẫu `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_ROOT_PASSWORD`, `DB_PORT`, `SERVER_PORT`, `DB_URL`. *(Tuyệt đối không đọc/log `.env`, `.local/private.pem`, `.local/docker-keys/`).*
- **`.gitignore` / `.dockerignore`**: Loại trừ `target/`, IDE configs, `.env`, `.env.*` (trừ `.env.example`), `.local/`, `.venv/`, `kaggle/dataset/`, `__pycache__/`.

---

## 2. Database Schema & Seed (`src/main/resources/db/`)

> **Quy tắc schema:** Hibernate đặt `ddl-auto: none`, múi giờ UTC (`+00:00`), tiền tệ dùng `DECIMAL(15,2)`. Schema khởi tạo từ `schema.sql` (`CREATE TABLE IF NOT EXISTS`).

### 2.1. `src/main/resources/db/schema.sql` (7 bảng MySQL 8.4)

| Bảng | Khóa chính | Cột & Ràng buộc chính |
| :--- | :--- | :--- |
| `users` | `id` | `full_name`, `email` (`uq_users_email`), `phone` (`uq_users_phone`), `password_hash` (`CHAR/VARCHAR(60)` ascii_bin + CHECK BCrypt regex), `role` (`CUSTOMER`/`EMPLOYEE`/`ADMIN`), `status` (`ACTIVE`/`INACTIVE`/`LOCKED`), `created_at`/`updated_at` (`DATETIME(6)` + CHECK) |
| `categories` | `id` | `name` (`uq_categories_name`), `description`, `created_at`, `updated_at` |
| `foods` | `id` | `category_id` (FK → `categories`), `name` (`uq_foods_name`), `description`, `price` (`DECIMAL(15,2)`), `image_url`, `stock_quantity` (`INT DEFAULT 0`), `status` (`ACTIVE` default), `created_at`, `updated_at` *(Phase 1 chưa có `version` & composite index)* |
| `carts` | `id` | `user_id` (`uq_carts_user`, FK → `users`), `created_at`, `updated_at` |
| `cart_items` | `id` | `cart_id` (FK → `carts ON DELETE CASCADE`), `food_id` (FK → `foods`), `quantity`, `uq_cart_items_cart_food` |
| `orders` | `id` | `user_id` (FK → `users`), `status` (`PENDING` default), `order_type` (`DINE_IN`/`DELIVERY`), `table_number`, `recipient_name`, `shipping_phone`, `shipping_address`, `payment_method` (`CASH`/`COD`/`BANK_TRANSFER`), `note`, `confirmed_by` (FK → `users`), `confirmed_at`, `cancelled_at`, `completed_at`, `created_at`, `updated_at` |
| `order_items` | `id` | `order_id` (FK → `orders`), `food_id` (FK → `foods`), `food_name` (snapshot), `unit_price` (`DECIMAL(15,2)` snapshot), `quantity`, `uq_order_items_order_food`, `created_at` |

### 2.2. `src/main/resources/db/seed.sql`

Cung cấp danh mục món ăn mẫu và các tài khoản demo (mật khẩu chung `ByteMeDemo!2026`): `admin@byteme.example` (`ADMIN`), `huong.employee@byteme.example` & `nam.employee@byteme.example` (`EMPLOYEE`), `an.customer@byteme.example` & `binh.customer@byteme.example` (`CUSTOMER`).

---

## 3. Domain Entities & Enums (`src/main/java/org/example/entity/`)

| File | Kiểu | Bảng / Giá trị | Ghi chú chính |
| :--- | :--- | :--- | :--- |
| `User.java` | `@Entity` | `users` | `id`, `fullName`, `email`, `phone`, `passwordHash`, `role`, `status` |
| `AccountStatus.java` | `enum` | `ACTIVE`, `INACTIVE`, `LOCKED` | Trạng thái tài khoản |
| `Category.java` | `@Entity` | `categories` | `id`, `name`, `description` |
| `Food.java` | `@Entity` | `foods` | `id`, `categoryId`, `name`, `description`, `price`, `imageUrl`, `stockQuantity`, `status` |
| `Cart.java` | `@Entity` | `carts` | `id`, `userId`, `@OneToMany(mappedBy = "cart", cascade = ALL, orphanRemoval = true) items` |
| `CartItem.java` | `@Entity` | `cart_items` | `id`, `@ManyToOne(LAZY) cart`, `foodId`, `quantity` |
| `Order.java` | `@Entity` | `orders` | `id`, `userId`, `orderType`, `status`, thông tin bàn/giao hàng, `paymentMethod`, `note`, `confirmedBy`, timestamps, `@OneToMany(mappedBy = "order", cascade = ALL) items` |
| `OrderItem.java` | `@Entity` | `order_items` | `id`, `@ManyToOne(LAZY) order`, `foodId`, `foodName` (immutable snapshot), `unitPrice` (immutable snapshot), `quantity` |
| `OrderStatus.java` | `enum` | `PENDING`, `CONFIRMED`, `PROCESSING`, `SHIPPING`, `COMPLETED`, `CANCELLED` | Vòng đời đơn hàng |
| `OrderType.java` | `enum` | `DINE_IN`, `DELIVERY` | Phân loại ăn tại chỗ / giao hàng |
| `PaymentMethod.java` | `enum` | `CASH`, `COD`, `BANK_TRANSFER` | Phương thức thanh toán |

---

## 4. Repositories (`src/main/java/org/example/repository/`)

| Repository | Vai trò & Phương thức chính | Ghi chú Phase 1 |
| :--- | :--- | :--- |
| `AccountRepository.java` | Interface thuần (`existsByEmailOrPhone`, `createCustomer`, `findCredentialByEmail`) | Tách `service` khỏi Spring Data |
| `MySqlAccountRepository.java` | Triển khai `AccountRepository` dùng `UserRepository`, bắt MySQL error `1062` → `DuplicateAccountException` | — |
| `UserRepository.java` | `JpaRepository<User, Long>`: `existsByEmailOrPhone`, `findByEmail` | — |
| `CategoryRepository.java` | `JpaRepository<Category, Long>` | — |
| `FoodRepository.java` | `findActive(categoryId)`, `searchActive(keyword, categoryId)` (`LIKE` escape `!`), `existsByName`, `existsByNameAndIdNot` | Chưa có `@Lock(PESSIMISTIC_WRITE)` |
| `CartRepository.java` | `findByUserId(Long)`, `default saveChanges(Cart)` (gọi `saveAndFlush`) | Gói `flush` trong repository để pass ArchUnit |
| `OrderRepository.java` | `search(userId, statuses, type, pageable)`, `countMatching(...)`, `default findPage(...)` | Chưa có khóa row khi cập nhật/hủy đơn |

---

## 5. Security, Platform & Common (`config`, `platform`, `common`, `shared.api`)

- **`config/SecurityConfiguration.java`**:
  - `publicAuth` (`@Order(1)`): áp dụng cho `/api/auth/register`, `/api/auth/token`, gắn `LoginIpFilter` trước `UsernamePasswordAuthenticationFilter`.
  - `protectedApi` (`@Order(2)`): Stateless OAuth2 Resource Server JWT (`RS256`), public routes (`/error`, `/openapi.yaml`, `/swagger-ui*`, `/v3/api-docs/swagger-config`, `/actuator/health/**`, `GET /api/foods/**`), RBAC theo role (`ADMIN` quản lý `foods`, `CUSTOMER` dùng `cart` & tạo/hủy `orders`, `EMPLOYEE` confirm/update status, `CUSTOMER`/`EMPLOYEE` đọc `orders`), custom JSON `401` (`UNAUTHENTICATED`) & `403` (`FORBIDDEN`).
- **`platform/config/AdapterConfiguration.java`**: Nạp cặp khóa RSA từ `auth.private-key-file` & `auth.public-key-file`, kiểm tra modulus khớp, cung cấp `Clock` (UTC), `PasswordHasher` (`BCryptPasswordHasher`), `TokenIssuer` (`LocalRsaTokenIssuer`), `JwtDecoder` (verify `iss="sa-local-dev"`, `aud="sa-mock-api"`, `role`, timestamps), `LoginRateLimiter`.
- **`platform/security/`**:
  - `BCryptPasswordHasher`: Giới hạn mật khẩu ≤ 72 byte UTF-8.
  - `LocalRsaTokenIssuer`: Ký JWT RS256 (khóa ≥ 2048 bit, TTL mặc định 5400s).
  - `LoginIpFilter`: Chặn `POST /api/auth/token` quá quota IP, trả `429 LOGIN_RATE_LIMITED` + `Retry-After`.
  - `LoginRateLimiter`: Fixed window trong bộ nhớ (`synchronized`, cleanup định kỳ, tối đa 100.000 bucket keys).
- **`common/` & `shared/api/`**:
  - `ApiError` (record `{status, code, message, path, fieldErrors}`), `BusinessException` (`INVALID` 400, `FORBIDDEN` 403, `NOT_FOUND` 404, `CONFLICT` 409), `CurrentUser` (parse `userId` dương), `GlobalErrors` (`@RestControllerAdvice` ánh xạ `BusinessException`, validation, `DataIntegrityViolationException` → 409 `CONFLICT`, `PessimisticLockingFailureException` → 409 `CONCURRENT_UPDATE`, fallback 500), `AuthenticatedUser`, `Role` (`CUSTOMER`, `EMPLOYEE`, `ADMIN`).

---

## 6. DTOs (`src/main/java/org/example/dto/` — 20 records)

| Nhóm | DTO Records |
| :--- | :--- |
| **Auth** | `RegisterRequest`, `RegisterCommand`, `LoginRequest`, `LoginCommand`, `NewCustomer`, `AccountCredential`, `AccountRecord`, `AccessToken`, `LoginResult`, `TokenResponse` |
| **Food** | `FoodRequest` (`categoryId`, `name`, `description`, `price`, `imageUrl`, `stockQuantity`, `status`), `FoodDto` (`fromEntity`) |
| **Cart** | `AddToCartRequest` (`foodId`, `quantity`), `UpdateCartItemRequest` (`quantity`), `CartDto`, `CartItemDto` |
| **Order** | `CreateOrderRequest` (`orderType`, `tableNumber`, `recipientName`, `shippingPhone`, `shippingAddress`, `paymentMethod`, `note`), `StatusRequest` (`status`), `OrderDto` (`fromEntity` tính `totalAmount`), `OrderItemDto` (`fromEntity` tính `lineTotal`), `OrderPage` |

---

## 7. Business Services (`src/main/java/org/example/service/` — 11 files)

> **Ràng buộc ArchUnit:** Toàn bộ gói `org.example.service` không phụ thuộc web/HTTP (`springframework.web`, `jakarta.servlet`) hay thư viện DB/ORM (`springframework.data`, `jakarta.persistence`, `hibernate`, `java.sql`), và không gọi thẳng `JpaRepository`.

- **Auth (`RegisterService`, `LoginService`, `AuthValidation`, `AuthFailure`, `PasswordHasher`, `TokenIssuer`, `DuplicateAccountException`, `AccountPersistenceException`):**
  - `RegisterService`: Validate `fullName`/`email`/`phone` (nội địa 10 số hoặc `+...`), `password` (8–72 byte UTF-8 khớp `confirmPassword`), check trùng, hash BCrypt, tạo `CUSTOMER` `ACTIVE`.
  - `LoginService`: Tạo `dummyHash` một lần trong constructor và luôn gọi `passwords.matches(...)` kể cả khi email không tồn tại (chống timing attack), kiểm tra `ACTIVE`, cấp `AccessToken` RS256.
- **`FoodService`**: `getActiveFoods(categoryId)`, `getFoodById(id)`, `searchFoods(q, categoryId)` (escape `%`/`_`/`!`), `createFood`, `updateFood`, `deleteFood` (soft delete `INACTIVE`), `reserveStock(id, qty)`, `releaseStock(id, qty)`.
- **`CartService`**: `getCart`, `addToCart` (tạo cart nếu chưa có, cộng dồn `Math.addExact`), `updateCartItem`, `removeCartItem`, `getItemsForCheckout`, `clearCart` (lưu qua `cartRepository.saveChanges`).
- **`OrderService`**:
  - `create(customerId, request)` (`@Transactional`): Validate `DINE_IN`/`DELIVERY` + `PaymentMethod`, đọc giỏ, gọi `foodService.reserveStock` từng món + snapshot `foodName`/`unitPrice`, lưu `Order` (`PENDING`), gọi `cartService.clearCart`. *(Phase 1 chưa khóa hàng/lock ordering).*
  - `list`, `get` (kiểm tra ownership với `CUSTOMER`), `cancel` (chỉ khi `PENDING` → gọi `releaseStock`), `confirm`, `updateStatus` (máy trạng thái `PENDING → CONFIRMED → PROCESSING → (SHIPPING nếu DELIVERY) → COMPLETED` và `CANCELLED` trước khi giao).

---

## 8. REST Controllers & 18 Use Cases (`src/main/java/org/example/controller/`)

Đặc tả OpenAPI viết tay: `src/main/resources/static/openapi.yaml` (Swagger UI tại `/swagger-ui/index.html`).

| Controller | UC | Method | Endpoint | Quyền | Ghi chú |
| :--- | :---: | :---: | :--- | :--- | :--- |
| `AuthController` | UC01 | `POST` | `/api/auth/register` | Public | Trả `201` + `AccountRecord` (`Cache-Control: no-store`) |
| `AuthController` | UC02 | `POST` | `/api/auth/token` | Public | Giới hạn IP (`LoginIpFilter`) & email (`LoginRateLimiter`), trả `200 TokenResponse` |
| `FoodController` | UC03 | `GET` | `/api/foods?categoryId=` | Public | Món `ACTIVE` theo danh mục |
| `FoodController` | UC04 | `GET` | `/api/foods/{id}` | Public | Chi tiết món `ACTIVE` |
| `FoodController` | UC05 | `GET` | `/api/foods/search?q=&categoryId=` | Public | Tìm theo tên/mô tả (1–100 ký tự) |
| `FoodController` | UC06 | `POST` | `/api/foods` | `ADMIN` | Tạo món mới (`201`) |
| `FoodController` | UC07 | `PUT` | `/api/foods/{id}` | `ADMIN` | Cập nhật món & tồn kho (`200`) |
| `FoodController` | UC08 | `DELETE` | `/api/foods/{id}` | `ADMIN` | Soft delete `INACTIVE` (`204`) |
| `CartController` | UC09 | `GET` | `/api/cart` | `CUSTOMER` | Xem giỏ hàng |
| `CartController` | UC10 | `POST` | `/api/cart/items` | `CUSTOMER` | Thêm món vào giỏ |
| `CartController` | UC11 | `PUT` | `/api/cart/items/{cartItemId}` | `CUSTOMER` | Cập nhật số lượng |
| `CartController` | UC12 | `DELETE` | `/api/cart/items/{cartItemId}` | `CUSTOMER` | Xóa món khỏi giỏ |
| `OrderController` | UC13 | `POST` | `/api/orders` | `CUSTOMER` | Checkout từ giỏ (`201`, `Location` header) |
| `OrderController` | UC14 | `GET` | `/api/orders/{orderId}` | `CUSTOMER` / `EMPLOYEE` | Khách chỉ xem đơn của mình |
| `OrderController` | UC15 | `DELETE` | `/api/orders/{orderId}` | `CUSTOMER` | Khách hủy đơn `PENDING` + hoàn kho |
| `OrderController` | UC16 | `POST` | `/api/orders/{orderId}/confirm` | `EMPLOYEE` | Tiếp nhận xác nhận đơn |
| `OrderController` | UC17 | `PUT` | `/api/orders/{orderId}/status` | `EMPLOYEE` | Chuyển trạng thái / hủy hoàn kho |
| `OrderController` | UC18 | `GET` | `/api/orders?status=&orderType=&page=&size=` | `EMPLOYEE` | Tra cứu đơn phân trang (mặc định `size=20`) |

*(Xử lý lỗi riêng cho Auth: `AuthErrors.java` ánh xạ `AuthFailure`, `DuplicateAccountException` → 409, `LimitExceeded` → 429; `AuthJsonAdvice.java` ép JSON strict không unknown properties & không coercion số sang chuỗi).*

---

## 9. Test Suite (`src/test/java/org/example/` — 14 files)

| File Test | Số `@Test` | Phạm vi kiểm thử |
| :--- | :---: | :--- |
| `ArchitectureTest.java` | 5 | 5 luật ArchUnit: service không import Web/JPA/JDBC, không gọi trực tiếp `JpaRepository`, controller qua service, repository/service không phụ thuộc controller |
| `DatabaseDesignTests.java` | 11 | Kiểm tra schema & constraints trên Testcontainers MySQL 8.4 |
| `AuthIntegrationTest.java` | 9 | Đăng ký, đăng nhập, kiểm tra DB thật với Testcontainers |
| `AuthWebAndServiceTest.java` | 8 | AuthController MockMvc, strict JSON (`AuthJsonAdvice`), Login/Register service |
| `FoodCartSecurityTest.java` | 9 | Phân quyền RBAC Food & Cart qua MockMvc |
| `FoodServiceTest.java` | 11 | Nghiệp vụ `FoodService`, stock reserve/release, search |
| `LoginIpFilterTest.java` | 1 | Rate limit IP tại `LoginIpFilter` (`429`) |
| `RateLimiterTest.java` | 2 | Fixed window quota & reset trên `LoginRateLimiter` |
| `AdaptersTest.java` | 2 | `BCryptPasswordHasher` & `LocalRsaTokenIssuer` |
| `OrderIntegrationTest.java` | 15 | Vòng đời đặt hàng/hủy/xác nhận trên Testcontainers MySQL |
| `OrderServiceTest.java` | 10 | Unit test `OrderService` (`DINE_IN`/`DELIVERY`, state machine) |
| `OrderWebTest.java` | 10 | `OrderController` MockMvc, RBAC, BOLA ownership |
| `TestAuthKeys.java` | 0 | Helper sinh/nạp khóa RSA cho bộ test |
| `dev/LocalTokenCli.java` | 0 | Công cụ CLI local sinh JWT fixture |

---

## 10. Tooling, Benchmark & Security Reports

- **`scripts/` (4 file):** `generate-keys.py` (sinh `.local/private.pem` & `public.pem`), `prepare-docker-keys.py` (copy vào `.local/docker-keys/`), `issue-local-tokens.sh`, `test-endpoints.py` (black-box test 18 UC).
- **`kaggle/` (5 file):**
  - `kaggle/script/byteme_kaggle_benchmark.ipynb`, `kaggle/script/README.md`.
  - `kaggle/results/phase1-baseline/` (`README.md`, `k6-summary.txt`, `load_test_report.png`): Benchmark Phase 1 ngày 26/10/2026 trên Kaggle CPU (4 vCPU, 30 GB RAM, k6 50→200→500 VUs): **18.029 requests, 0% lỗi, ~99 RPS (đỉnh 162 RPS), P50 = 1,16s, P95 = 8,56s (không đạt ngưỡng < 500ms), P99 = 10,02s (không đạt ngưỡng < 1200ms)**.
- **`zap/` (6 file) & `docs/security-report.md`:** 3 đợt kiểm thử `be-anonymous`, `be-authenticated`, `bola-ownership` (72 tổ hợp thao tác-vai trò, không ghi nhận sai lệch quyền BOLA).
- **`docs/` (10 file):** `2026.md` (đề bài), `Project KTPM.md` (18 UC), `architecture-single-restaurant.md`, `database-design.md`, `design-pattern-research.md` (nghiên cứu Mục 2–5), `security-report.md`, `phase2-improvements.md`, `logs/codebase-log.md`, `logs/changelog.md`, `logs/workload-checklist.md`.

---

## 11. Quick File Index (Chỉ mục đầy đủ 119 file dự án)

### 11.1. Cấu hình gốc & Build/Deploy (6 file)

| STT | Đường dẫn | Vai trò |
| :--- | :--- | :--- |
| 1 | `pom.xml` | Khai báo Maven, Spring Boot 3.5.16, OAuth2/JJWT, ArchUnit, Testcontainers |
| 2 | `Dockerfile` | Multi-stage Docker build (Temurin 21 JDK → JRE non-root) |
| 3 | `compose.yaml` | Docker Compose `mysql:8.4` + `backend` + mount RSA keys |
| 4 | `.env.example` | Mẫu biến môi trường MySQL & server port |
| 5 | `.gitignore` | Loại trừ build, `.env`, `.local/`, `.venv/`, `kaggle/dataset/` |
| 6 | `.dockerignore` | Loại trừ `.git`, `target`, `.env`, `.local`, `.venv` khỏi Docker context |

### 11.2. Mã nguồn chính & Tài nguyên (`src/main/` — 74 file)

| STT | Đường dẫn | STT | Đường dẫn |
| :--- | :--- | :--- | :--- |
| 7 | `src/main/java/org/example/Application.java` | 44 | `src/main/java/org/example/entity/OrderItem.java` |
| 8 | `src/main/java/org/example/common/ApiError.java` | 45 | `src/main/java/org/example/entity/OrderStatus.java` |
| 9 | `src/main/java/org/example/common/BusinessException.java` | 46 | `src/main/java/org/example/entity/OrderType.java` |
| 10 | `src/main/java/org/example/common/CurrentUser.java` | 47 | `src/main/java/org/example/entity/PaymentMethod.java` |
| 11 | `src/main/java/org/example/common/GlobalErrors.java` | 48 | `src/main/java/org/example/entity/User.java` |
| 12 | `src/main/java/org/example/config/SecurityConfiguration.java` | 49 | `src/main/java/org/example/platform/config/AdapterConfiguration.java` |
| 13 | `src/main/java/org/example/controller/AuthController.java` | 50 | `src/main/java/org/example/platform/security/BCryptPasswordHasher.java` |
| 14 | `src/main/java/org/example/controller/AuthErrors.java` | 51 | `src/main/java/org/example/platform/security/LocalRsaTokenIssuer.java` |
| 15 | `src/main/java/org/example/controller/AuthJsonAdvice.java` | 52 | `src/main/java/org/example/platform/security/LoginIpFilter.java` |
| 16 | `src/main/java/org/example/controller/CartController.java` | 53 | `src/main/java/org/example/platform/security/LoginRateLimiter.java` |
| 17 | `src/main/java/org/example/controller/FoodController.java` | 54 | `src/main/java/org/example/repository/AccountRepository.java` |
| 18 | `src/main/java/org/example/controller/OrderController.java` | 55 | `src/main/java/org/example/repository/CartRepository.java` |
| 19 | `src/main/java/org/example/dto/AccessToken.java` | 56 | `src/main/java/org/example/repository/CategoryRepository.java` |
| 20 | `src/main/java/org/example/dto/AccountCredential.java` | 57 | `src/main/java/org/example/repository/FoodRepository.java` |
| 21 | `src/main/java/org/example/dto/AccountRecord.java` | 58 | `src/main/java/org/example/repository/MySqlAccountRepository.java` |
| 22 | `src/main/java/org/example/dto/AddToCartRequest.java` | 59 | `src/main/java/org/example/repository/OrderRepository.java` |
| 23 | `src/main/java/org/example/dto/CartDto.java` | 60 | `src/main/java/org/example/repository/UserRepository.java` |
| 24 | `src/main/java/org/example/dto/CartItemDto.java` | 61 | `src/main/java/org/example/service/AccountPersistenceException.java` |
| 25 | `src/main/java/org/example/dto/CreateOrderRequest.java` | 62 | `src/main/java/org/example/service/AuthFailure.java` |
| 26 | `src/main/java/org/example/dto/FoodDto.java` | 63 | `src/main/java/org/example/service/AuthValidation.java` |
| 27 | `src/main/java/org/example/dto/FoodRequest.java` | 64 | `src/main/java/org/example/service/CartService.java` |
| 28 | `src/main/java/org/example/dto/LoginCommand.java` | 65 | `src/main/java/org/example/service/DuplicateAccountException.java` |
| 29 | `src/main/java/org/example/dto/LoginRequest.java` | 66 | `src/main/java/org/example/service/FoodService.java` |
| 30 | `src/main/java/org/example/dto/LoginResult.java` | 67 | `src/main/java/org/example/service/LoginService.java` |
| 31 | `src/main/java/org/example/dto/NewCustomer.java` | 68 | `src/main/java/org/example/service/OrderService.java` |
| 32 | `src/main/java/org/example/dto/OrderDto.java` | 69 | `src/main/java/org/example/service/PasswordHasher.java` |
| 33 | `src/main/java/org/example/dto/OrderItemDto.java` | 70 | `src/main/java/org/example/service/RegisterService.java` |
| 34 | `src/main/java/org/example/dto/OrderPage.java` | 71 | `src/main/java/org/example/service/TokenIssuer.java` |
| 35 | `src/main/java/org/example/dto/RegisterCommand.java` | 72 | `src/main/java/org/example/shared/api/AuthenticatedUser.java` |
| 36 | `src/main/java/org/example/dto/RegisterRequest.java` | 73 | `src/main/java/org/example/shared/api/Role.java` |
| 37 | `src/main/java/org/example/dto/StatusRequest.java` | 74 | `src/main/resources/application.yml` |
| 38 | `src/main/java/org/example/dto/TokenResponse.java` | 75 | `src/main/resources/application-test.yml` |
| 39 | `src/main/java/org/example/dto/UpdateCartItemRequest.java` | 76 | `src/main/resources/db/schema.sql` |
| 40 | `src/main/java/org/example/entity/AccountStatus.java` | 77 | `src/main/resources/db/seed.sql` |
| 41 | `src/main/java/org/example/entity/Cart.java` | 78 | `src/main/resources/static/openapi.yaml` |
| 42 | `src/main/java/org/example/entity/CartItem.java` | 79 | `src/main/java/org/example/entity/Category.java` |
| 43 | `src/main/java/org/example/entity/Food.java` | 80 | `src/main/java/org/example/entity/Order.java` |

### 11.3. Bộ kiểm thử (`src/test/` — 14 file)

| STT | Đường dẫn | STT | Đường dẫn |
| :--- | :--- | :--- | :--- |
| 81 | `src/test/java/org/example/AdaptersTest.java` | 88 | `src/test/java/org/example/FoodServiceTest.java` |
| 82 | `src/test/java/org/example/ArchitectureTest.java` | 89 | `src/test/java/org/example/LoginIpFilterTest.java` |
| 83 | `src/test/java/org/example/AuthIntegrationTest.java` | 90 | `src/test/java/org/example/OrderIntegrationTest.java` |
| 84 | `src/test/java/org/example/AuthWebAndServiceTest.java` | 91 | `src/test/java/org/example/OrderServiceTest.java` |
| 85 | `src/test/java/org/example/DatabaseDesignTests.java` | 92 | `src/test/java/org/example/OrderWebTest.java` |
| 86 | `src/test/java/org/example/dev/LocalTokenCli.java` | 93 | `src/test/java/org/example/RateLimiterTest.java` |
| 87 | `src/test/java/org/example/FoodCartSecurityTest.java` | 94 | `src/test/java/org/example/TestAuthKeys.java` |

### 11.4. Tooling, Benchmark, Security Scans & Docs (`scripts/`, `kaggle/`, `zap/`, `docs/` — 25 file)

| STT | Đường dẫn | STT | Đường dẫn |
| :--- | :--- | :--- | :--- |
| 95 | `scripts/generate-keys.py` | 107 | `zap/be-authenticated/ALERTS.json` |
| 96 | `scripts/issue-local-tokens.sh` | 108 | `zap/be-authenticated/RUN.json` |
| 97 | `scripts/prepare-docker-keys.py` | 109 | `zap/bola-ownership/ALERTS.json` |
| 98 | `scripts/test-endpoints.py` | 110 | `zap/bola-ownership/RUN.json` |
| 99 | `kaggle/results/phase1-baseline/k6-summary.txt` | 111 | `docs/2026.md` |
| 100 | `kaggle/results/phase1-baseline/load_test_report.png` | 112 | `docs/architecture-single-restaurant.md` |
| 101 | `kaggle/results/phase1-baseline/README.md` | 113 | `docs/database-design.md` |
| 102 | `kaggle/script/byteme_kaggle_benchmark.ipynb` | 114 | `docs/design-pattern-research.md` |
| 103 | `kaggle/script/README.md` | 115 | `docs/logs/changelog.md` |
| 104 | `zap/be-anonymous/ALERTS.json` | 116 | `docs/logs/codebase-log.md` |
| 105 | `zap/be-anonymous/RUN.json` | 117 | `docs/phase2-improvements.md` |
| 106 | `docs/security-report.md` | 118 | `docs/Project KTPM.md` |
| 119 | `docs/logs/workload-checklist.md` | | |
