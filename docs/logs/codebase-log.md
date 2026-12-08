# Codebase Log — Dự án ByteMe (`org.example`)

> [← Quay lại README chính](../../README.md) | [Xem Nhật ký Thay đổi (`changelog.md`)](./changelog.md) | [Xem Workload Checklist (`workload-checklist.md`)](./workload-checklist.md)
> **Codebase Delta riêng theo thành viên:** [TV1](./tv1/codebase-log.md) | [TV2](./tv2/codebase-log.md) | [TV3](./tv3/codebase-log.md) | [TV4](./tv4/codebase-log.md)

> [!IMPORTANT]
> **Bản đồ nền đóng băng trên nhánh cá nhân / PR từ sau `LOG-023`:** Để tránh xung đột merge GitHub, từng thành viên **KHÔNG** chỉnh sửa file tổng này trên nhánh feature/PR. Mọi thay đổi file/class/endpoint/schema/test mới của `TVx` ghi vào `docs/logs/tv{x}/codebase-log.md`. File tổng chỉ được tổng hợp lại khi chốt giai đoạn trên nhánh chính theo lệnh tường minh.

Tài liệu này là bản đồ kiến trúc và danh mục chi tiết toàn bộ mã nguồn, cơ sở dữ liệu, cấu hình, bộ kiểm thử, script vận hành và báo cáo benchmark/bảo mật hiện tại của dự án **ByteMe** (`org.example`, baseline commit `be5eb8a`). Mọi AI Agent phải đọc tài liệu này (cùng phần delta tại `docs/logs/tv{x}/codebase-log.md`) trước khi phân tích, lập kế hoạch hoặc sửa đổi mã nguồn, và ghi đồng bộ delta vào thư mục riêng của mình sau khi hoàn tất thay đổi.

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
| Data & Persistence | `spring-boot-starter-data-jpa`, `spring-boot-starter-data-redis`, `mysql-connector-j` (runtime) | MySQL `8.4`, Redis 7 client, `open-in-view: false` |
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
  - `data.redis` & `byteme.*`: `REDIS_HOST`, `REDIS_PORT`, `REDIS_TIMEOUT`; `byteme.cache.enabled` (`false` mặc định khi chưa cấu hình/trong `test`), TTL metadata `60s` + jitter `10s`, stock `3s`; `byteme.retry` (`max-attempts: 3`, `base-delay-ms: 50`, `max-delay-ms: 500`, `retry-budget-ratio: 0.20`, `jitter-enabled: true`, `budget-window-ms: 10000`, `min-retries-per-window: 10`); `byteme.idempotency` (`required: false`, `ttl-hours: 24`); `byteme.rate-limit.redis-enabled` (`false` mặc định); `byteme.load-shedding` (`auth-max-in-flight: 16`, `retry-after-seconds: 2`); `byteme.gateway` (`enforce-internal-auth: false`, `trust-forwarded-headers: false`, `shared-secret`, `signature-max-skew-seconds: 60`).
  - `auth`: `private-key-file` (`.local/private.pem`), `public-key-file` (`.local/public.pem`), `ttl-seconds: 5400`, `bcrypt.max-concurrent: 8`, `bcrypt.retry-after-seconds: 2`, `login.email-limit: 10`, `login.ip-limit: 100`, `login.window-seconds: 900`, `register.ip-limit: 30`.
  - `server.port`: `${SERVER_PORT:8080}`.
  - `springdoc.swagger-ui.url`: `/openapi.yaml`.
- **Health & Metrics:** `management.endpoints.web.exposure.include: health,metrics` và `management.health.redis.enabled: false` trong `application.yml` (Redis hỏng không làm `/actuator/health` DOWN, `LOG-015`; `/actuator/metrics/**` chỉ mở cho `ADMIN`, `LOG-016`).
- **`src/main/resources/application-test.yml`**: `spring.jpa.show-sql: false`, `byteme.cache.enabled: false`, `byteme.gateway.enforce-internal-auth: false` (connection MySQL cấp bởi Testcontainers `@DynamicPropertySource`).
- **`Dockerfile`**: Multi-stage build (`eclipse-temurin:21-jdk` đóng gói `target/application.jar` → `eclipse-temurin:21-jre` chạy với user non-root `10001:10001`, expose `8080`).
- **`compose.yaml`** (4 container cô lập mạng `LOG-017`):
  - `mysql` (`mysql:8.4`, chỉ `internal-net`, không expose port host, mount `schema.sql` & `seed.sql`, healthcheck TCP).
  - `redis` (`redis:7-alpine`, chỉ `internal-net`, không expose port host, healthcheck `redis-cli ping`).
  - `byteme-backend` (build `.`, chỉ `internal-net`, mount `./.local/docker-keys:/run/auth:ro`, bật `BYTEME_GATEWAY_ENFORCE_INTERNAL_AUTH=true`, `BYTEME_GATEWAY_TRUST_FORWARDED_HEADERS=true`, `BYTEME_CACHE_ENABLED=true`, `BYTEME_RATE_LIMIT_REDIS_ENABLED=true`, TCP healthcheck `:8080`).
  - `byteme-gatekeeper` (build `./gatekeeper`, gắn `public-net` + `internal-net`, bind `127.0.0.1:${SERVER_PORT:-8080}:8080`, **chỉ mount `./.local/docker-keys/public.pem:/run/auth/public.pem:ro`**, không có `private.pem` hay `DB_*`).
- **`.env.example`**: Biến mẫu `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_ROOT_PASSWORD`, `DB_PORT`, `SERVER_PORT`, `GATEWAY_SHARED_SECRET`, `BYTEME_CACHE_ENABLED`, `BYTEME_RATE_LIMIT_REDIS_ENABLED`, `DB_URL`. *(Tuyệt đối không đọc/log `.env`, `.local/private.pem`, `.local/docker-keys/`).*
- **`.gitignore` / `.dockerignore`**: Loại trừ `target/`, IDE configs, `.env`, `.env.*` (trừ `.env.example`), `.local/`, `.venv/`, `kaggle/dataset/`, `__pycache__/`.

---

## 2. Database Schema & Seed (`src/main/resources/db/`)

> **Quy tắc schema:** Hibernate đặt `ddl-auto: none`, múi giờ UTC (`+00:00`), tiền tệ dùng `DECIMAL(15,2)`. Schema khởi tạo từ `schema.sql` (`CREATE TABLE IF NOT EXISTS`).

### 2.1. `src/main/resources/db/schema.sql` (8 bảng MySQL 8.4) & `db/upgrades/`

| Bảng | Khóa chính | Cột & Ràng buộc chính |
| :--- | :--- | :--- |
| `users` | `id` | `full_name`, `email` (`uq_users_email`), `phone` (`uq_users_phone`), `password_hash` (`CHAR/VARCHAR(60)` ascii_bin + CHECK BCrypt regex), `role` (`CUSTOMER`/`EMPLOYEE`/`ADMIN`), `status` (`ACTIVE`/`INACTIVE`/`LOCKED`), `created_at`/`updated_at` (`DATETIME(6)` + CHECK) |
| `categories` | `id` | `name` (`uq_categories_name`), `description`, `created_at`, `updated_at` |
| `foods` | `id` | `category_id` (FK → `categories`), `name` (`uq_foods_name`), `description`, `price` (`DECIMAL(15,2)`), `image_url`, `stock_quantity` (`INT DEFAULT 0` + `ck_foods_stock_non_negative`), `status` (`ACTIVE` default), `version` (`BIGINT DEFAULT 0`), `idx_foods_status_category_id`, `idx_foods_status_id`, `created_at`, `updated_at` |
| `carts` | `id` | `user_id` (`uq_carts_user`, FK → `users`), `cart_revision` (`BIGINT DEFAULT 0`), `created_at`, `updated_at` |
| `cart_items` | `id` | `cart_id` (FK → `carts ON DELETE CASCADE`), `food_id` (FK → `foods`), `quantity`, `uq_cart_items_cart_food` |
| `orders` | `id` | `user_id` (FK → `users`), `status` (`PENDING` default), `order_type` (`DINE_IN`/`DELIVERY`), `table_number`, `recipient_name`, `shipping_phone`, `shipping_address`, `payment_method` (`CASH`/`COD`/`BANK_TRANSFER`), `note`, `confirmed_by` (FK → `users`), `confirmed_at`, `cancelled_at`, `completed_at`, `version` (`BIGINT DEFAULT 0`), `idx_orders_status_type_created_id`, `idx_orders_user_created_id`, `created_at`, `updated_at` |
| `order_items` | `id` | `order_id` (FK → `orders`), `food_id` (FK → `foods`), `food_name` (snapshot), `unit_price` (`DECIMAL(15,2)` snapshot), `quantity`, `uq_order_items_order_food`, `created_at` |
| `idempotency_keys` | `id` | `user_id` (FK → `users`), `operation`, `idempotency_key`, `uq_idempotency_user_op_key`, `request_hash` (`CHAR(64)`), `status` (`PROCESSING`/`COMPLETED`), `order_id` (FK → `orders`), `response_status`, `response_body` (`JSON`), `expires_at` (`idx_idempotency_expires_at`), `created_at`, `updated_at` |

- **Upgrade scripts (`src/main/resources/db/upgrades/`):** `01_p2_order_concurrency_idempotency.sql` (TV1) và `02_p2_menu_query_indexes.sql` (TV2) cho các database Phase 1 đang chạy.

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
| `Cart.java` | `@Entity` | `carts` | `id`, `userId`, `cartRevision`, `@OneToMany(mappedBy = "cart", cascade = ALL, orphanRemoval = true) items` |
| `CartItem.java` | `@Entity` | `cart_items` | `id`, `@ManyToOne(LAZY) cart`, `foodId`, `quantity` |
| `Order.java` | `@Entity` | `orders` | `id`, `userId`, `orderType`, `status`, thông tin bàn/giao hàng, `paymentMethod`, `note`, `confirmedBy`, timestamps, `@OneToMany(mappedBy = "order", cascade = ALL) items` |
| `OrderItem.java` | `@Entity` | `order_items` | `id`, `@ManyToOne(LAZY) order`, `foodId`, `foodName` (immutable snapshot), `unitPrice` (immutable snapshot), `quantity` |
| `OrderStatus.java` | `enum` | `PENDING`, `CONFIRMED`, `PROCESSING`, `SHIPPING`, `COMPLETED`, `CANCELLED` | Vòng đời đơn hàng |
| `OrderType.java` | `enum` | `DINE_IN`, `DELIVERY` | Phân loại ăn tại chỗ / giao hàng |
| `PaymentMethod.java` | `enum` | `CASH`, `COD`, `BANK_TRANSFER` | Phương thức thanh toán |
| `IdempotencyKey.java` | `@Entity` | `idempotency_keys` | `userId`, `operation`, `idempotencyKey`, `requestHash`, `status`, `orderId`, `responseStatus`, `responseBody`, `expiresAt` |
| `IdempotencyStatus.java` | `enum` | `PROCESSING`, `COMPLETED` | Trạng thái khóa idempotency |

---

## 4. Repositories (`src/main/java/org/example/repository/`)

| Repository | Vai trò & Phương thức chính | Ghi chú Phase 2 |
| :--- | :--- | :--- |
| `AccountRepository.java` | Interface thuần (`existsByEmailOrPhone`, `createCustomer`, `findCredentialByEmail`) | Tách `service` khỏi Spring Data |
| `MySqlAccountRepository.java` | Triển khai `AccountRepository` dùng `UserRepository`, bắt MySQL error `1062` → `DuplicateAccountException` | — |
| `UserRepository.java` | `JpaRepository<User, Long>`: `existsByEmailOrPhone`, `findByEmail`, `findByIdForUpdate` (`PESSIMISTIC_WRITE`) | Tuần tự hóa tạo giỏ `User → Cart` |
| `CategoryRepository.java` | `JpaRepository<Category, Long>` | — |
| `FoodRepository.java` | `findByIdForUpdate`, `findAllByIdInForUpdateOrderByIdAsc`, `findAllActive`, `findActiveByCategory`, `findActiveStock`, `searchActive`, `existsByName`, `existsByNameAndIdNot` | Khóa `PESSIMISTIC_WRITE` cho đường ghi |
| `CartRepository.java` | `findByUserId`, `findByUserIdForUpdate` (`PESSIMISTIC_WRITE`), `default saveChanges(Cart)` | Gói `saveAndFlush` để pass ArchUnit |
| `OrderRepository.java` | `findByIdForUpdate` (`PESSIMISTIC_WRITE`), `search`, `countMatching`, `default findPage(...)` | Khóa đơn khi `cancel`/`confirm`/`updateStatus` |
| `IdempotencyKeyRepository.java` | `insertIgnore` (native `INSERT IGNORE`), `findForUpdate` (`PESSIMISTIC_WRITE`), `default saveChanges(...)` | Chống gap-lock deadlock trên key mới |

---

## 5. Security, Platform & Common (`config`, `platform`, `common`, `shared.api`)

- **`config/SecurityConfiguration.java`**:
  - `publicAuth` (`@Order(1)`): áp dụng cho `/api/auth/register`, `/api/auth/token`, gắn `InternalGatewayFilter` → `LoadSheddingFilter` → `LoginIpFilter` (trước `UsernamePasswordAuthenticationFilter`) để chặn bypass (khi bật `enforce-internal-auth`), cắt bão auth ở `503 AUTH_BUSY` và giới hạn quota IP cả login/register.
  - `protectedApi` (`@Order(2)`): Gắn `InternalGatewayFilter` trước `BearerTokenAuthenticationFilter` (chặn bypass trên toàn bộ route gồm `/actuator/health/**` khi bật `enforce-internal-auth`); Stateless OAuth2 Resource Server JWT (`RS256`), public routes (`/error`, `/openapi.yaml`, `/swagger-ui*`, `/v3/api-docs/swagger-config`, `/actuator/health/**`, `GET /api/foods/**`), `/actuator/metrics/**` giới hạn cho `ADMIN`, RBAC theo role, custom JSON `401` (`UNAUTHENTICATED`) & `403` (`FORBIDDEN`).
- **`platform/config/` (`AdapterConfiguration`, `RedisCacheConfiguration`, `JacksonOrderResponseCodec`):** `AdapterConfiguration` nạp cặp khóa RSA, `Clock`, `PasswordHasher` (bọc `BCryptPasswordHasher` bằng `BulkheadPasswordHasher` + Micrometer), `TokenIssuer`, `JwtDecoder`, `ClientIpResolver`, `RateLimitStore` (`RedisRateLimitStore` khi `byteme.rate-limit.redis-enabled=true` fallback `InMemoryRateLimitStore`), `LoginRateLimiter`; `RedisCacheConfiguration` cấu hình `RedisTemplate<String, Object>` (`StringRedisSerializer` + `GenericJackson2JsonRedisSerializer`, đọc số thập phân thành `BigDecimal`; khi bật cache hoặc Redis rate-limit, Lettuce từ chối lệnh lúc mất kết nối, connect timeout `500ms`), kích hoạt `RetryPolicyProperties` và bean `MenuCachePort` (`RedisMenuCacheAdapter` khi `byteme.cache.enabled=true`, `NoOpMenuCacheAdapter` khi tắt/không đặt; chọn theo property); `JacksonOrderResponseCodec` triển khai `OrderResponseCodec` tuần tự hóa `OrderDto` cho replay idempotency.
- **`platform/cache/` & `platform/resilience/`:** `RedisMenuCacheAdapter` (fail-fast fallback về MySQL khi Redis lỗi, không chạy retry loop; version `-1` = bỏ qua cache metadata), `NoOpMenuCacheAdapter`, `RetryPolicyProperties` (`byteme.retry.*`), `TransientRetryExecutor` (Azure Retry Pattern ngoài `@Transactional`: guard chống nested retry qua `TransactionSynchronizationManager.isActualTransactionActive()` + `ThreadLocal`, Cancel ngay `4xx` nghiệp vụ, Exponential Backoff + Full Jitter `50ms..500ms`, sliding-window Retry Budget, log `WARN`/`ERROR`, Micrometer `byteme.retry.*`). `MenuCacheInvalidationListener` (`AFTER_COMMIT`): `MenuChangedEvent` → tăng version, `StockChangedEvent` → xóa key tồn kho.
- **`platform/security/` & `platform/web/`:**
  - `BCryptPasswordHasher`: Giới hạn mật khẩu ≤ 72 byte UTF-8.
  - `BulkheadPasswordHasher` & `AuthenticationCapacityExceeded`: GoF Decorator bọc `PasswordHasher` bằng `Semaphore(maxConcurrent)` non-blocking (`tryAcquire()` / `finally release()`), ném `AuthenticationCapacityExceeded` (`503 AUTH_BUSY`) khi bão hòa, xuất Micrometer `auth.bcrypt.active` & `auth.bcrypt.rejected.503`.
  - `LocalRsaTokenIssuer`: Ký JWT RS256 (khóa ≥ 2048 bit, TTL mặc định 5400s).
  - `ClientIpResolver`: Mặc định trả `remoteAddr`; chỉ tin `X-Real-Client-Ip`/`X-Forwarded-For` khi bật `byteme.gateway.trust-forwarded-headers=true` và xác thực khớp chữ ký HMAC-SHA256 `X-Gateway-Signature` + `X-Gateway-Timestamp`; cung cấp `hasValidGatewaySignature(HttpServletRequest)` dùng chung cho `InternalGatewayFilter`.
  - `InternalGatewayFilter`: Khi `byteme.gateway.enforce-internal-auth=true`, kiểm tra chữ ký HMAC-SHA256 từ Gatekeeper trên mọi đường dẫn kể cả `/actuator/health/**`, trả `403 FORBIDDEN` (`Cache-Control: no-store`) nếu gọi bypass.
  - `RateLimitStore`, `InMemoryRateLimitStore`, `RedisRateLimitStore`: Lưu trữ fixed-window cho auth rate limiting; `RedisRateLimitStore` chạy Lua script nguyên tử với khóa `RedisKeys`, fail-fast fallback sang `InMemoryRateLimitStore` khi Redis lỗi.
  - `LoginIpFilter`: Chặn `POST /api/auth/token` (`429 LOGIN_RATE_LIMITED`) và `POST /api/auth/register` (`429 REGISTER_RATE_LIMITED`) quá quota IP qua `ClientIpResolver`, kèm `Retry-After` & `Cache-Control: no-store`.
  - `LoginRateLimiter`: Quota `email`, `ip` (login) và `registerIp` (register) trên `RateLimitStore`, ghi Micrometer counter `auth.rate_limit.429` theo `route`/`dimension`.
  - `platform/web/LoadSheddingFilter`: Giới hạn in-flight auth (`/api/auth/token`, `/api/auth/register`) bằng `Semaphore`, cắt sớm `503 AUTH_BUSY` (và bắt `AuthenticationCapacityExceeded` tầng filter), ghi Micrometer `auth.load_shedding.active` & `auth.load_shedding.rejected.503`, không ảnh hưởng `GET /api/foods` hay `POST /api/orders`.
- **`common/` & `shared/api/`:**
  - `ApiError` (record `{status, code, message, path, fieldErrors}`), `BusinessException` (`INVALID` 400, `FORBIDDEN` 403, `NOT_FOUND` 404, `CONFLICT` 409), `CurrentUser` (parse `userId` dương), `GlobalErrors` (`@RestControllerAdvice` ánh xạ `BusinessException`, validation, `DataIntegrityViolationException` → 409 `CONFLICT`, `ConcurrencyFailureException` [Pessimistic/Optimistic] → 409 `CONCURRENT_UPDATE`, `ServiceUnavailableException` → 503 `Retry-After` + `no-store`, fallback 500), `AuthenticatedUser`, `Role` (`CUSTOMER`, `EMPLOYEE`, `ADMIN`), `RedisKeys`, `MenuChangedEvent`, `StockChangedEvent`, `ErrorCodes`, `ServiceUnavailableException`.
- **`gatekeeper/` (Module độc lập Spring Cloud Gateway):**
  - `gatekeeper/pom.xml` (`Spring Boot 3.5.16`, `Spring Cloud 2025.0.0`, `spring-cloud-starter-gateway-server-webflux`, `actuator`, `data-redis-reactive`, `jjwt 0.13.0`, đóng gói `gatekeeper.jar`), `gatekeeper/Dockerfile` (non-root `10001:10001`), `GatekeeperApplication`, `GatekeeperProperties` (`public.pem`, `backendUri`, `maxBodyBytes`, `sharedSecret`, `jwt.*`, `rateLimit.*`; không có `private.pem` hay `DB_*`), `GatekeeperConfiguration`, `PublicKeyJwtVerifier`, `GatewayHmacSigner`, `EdgeRateLimitStore`/`InMemoryEdgeRateLimitStore`/`RedisEdgeRateLimitStore`, chuỗi `GlobalFilter` (`HeaderSanitizationFilter`, `RequestBodySizeLimitFilter`, `EdgeRateLimitFilter`, `EdgeJwtVerificationFilter`, `TrustedForwardingFilter`, `GatekeeperErrorWriter`, `GatekeeperHeaders`), và 3 route non-nested Retry (`series: []`, `502`/`504` chỉ cho `GET` & `POST /api/orders` có `Idempotency-Key`) trong `gatekeeper/src/main/resources/application.yml`.

---

## 6. DTOs (`src/main/java/org/example/dto/` — 20 records)

| Nhóm | DTO Records |
| :--- | :--- |
| **Auth** | `RegisterRequest`, `RegisterCommand`, `LoginRequest`, `LoginCommand`, `NewCustomer`, `AccountCredential`, `AccountRecord`, `AccessToken`, `LoginResult`, `TokenResponse` |
| **Food** | `FoodRequest` (`categoryId`, `name`, `description`, `price`, `imageUrl`, `stockQuantity`, `status`), `FoodDto` (`fromEntity`), `MenuItemView` (`fromEntity`, `toFoodDto`) |
| **Cart** | `AddToCartRequest` (`foodId`, `quantity`), `UpdateCartItemRequest` (`quantity`), `CartDto`, `CartItemDto` |
| **Order** | `CreateOrderRequest` (`orderType`, `tableNumber`, `recipientName`, `shippingPhone`, `shippingAddress`, `paymentMethod`, `note`), `StatusRequest` (`status`), `OrderDto` (`fromEntity` tính `totalAmount`), `OrderItemDto` (`fromEntity` tính `lineTotal`), `OrderPage` |

---

## 7. Business Services (`src/main/java/org/example/service/` — 15 files)

> **Ràng buộc ArchUnit:** Toàn bộ gói `org.example.service` không phụ thuộc web/HTTP (`springframework.web`, `jakarta.servlet`), thư viện DB/ORM (`springframework.data`, `jakarta.persistence`, `hibernate`, `java.sql`) hay Redis client (`io.lettuce`, `redis.clients`), và không gọi thẳng `JpaRepository`.

- **Ports (`MenuCachePort`, `OrderResponseCodec`):** Interface thuần Java cho cache thực đơn và tuần tự hóa snapshot `OrderDto`.
- **Auth (`RegisterService`, `LoginService`, `AuthValidation`, `AuthFailure`, `PasswordHasher`, `TokenIssuer`, `DuplicateAccountException`, `AccountPersistenceException`):**
  - `RegisterService`: Validate `fullName`/`email`/`phone` (nội địa 10 số hoặc `+...`), `password` (8–72 byte UTF-8 khớp `confirmPassword`), check trùng, hash BCrypt, tạo `CUSTOMER` `ACTIVE`.
  - `LoginService`: Tạo `dummyHash` một lần trong constructor và luôn gọi `passwords.matches(...)` kể cả khi email không tồn tại (chống timing attack), kiểm tra `ACTIVE`, cấp `AccessToken` RS256.
- **`IdempotencyService`**: Chuẩn hóa `Idempotency-Key` (tùy chọn mặc định `byteme.idempotency.required=false`, TTL `24h`), băm SHA-256 (`CreateOrderRequest` + `cart_revision`), `claimCheckout` (`insertIgnore` + `findForUpdate`), `completeCheckout`, trả `409 IDEMPOTENCY_CONFLICT` / `409 CONCURRENT_UPDATE`.
- **`MenuQueryService`** (query side, chỉ đọc, Cache-Aside): `getActiveFoods`, `getFoodById`; TTL metadata `60s` + jitter, tồn kho `3s`; version `-1` thì bỏ qua cache. `FoodRepository.findActiveStock` nạp `stock:all`; danh sách dùng `findAllActive` / `findActiveByCategory` (số đo: `docs/phase2-explain.md`).
- **`FoodService`**: `searchFoods`, `createFood`, `updateFood` (khóa `findByIdForUpdate`), `deleteFood` (`findByIdForUpdate`, soft delete `INACTIVE`), `reserveStock`/`releaseStock` (`findByIdForUpdate`), phát `MenuChangedEvent` & `StockChangedEvent`.
- **`CartService`**: `getCart`, `addToCart` (luôn khóa `User → Cart` trước mọi đọc non-locking để tránh gap-lock deadlock và stale `REPEATABLE READ` snapshot khi tạo giỏ mới, tăng `cart_revision`), `updateCartItem`, `removeCartItem` (tăng `cart_revision`), `getItemsForCheckout` (`findByUserIdForUpdate`), `getCartRevision`, `clearCart` (giữ nguyên `cart_revision`).
- **`OrderService`**:
  - `create(customerId, request, idempotencyKey)` (`@Transactional`): Tuân thủ Lock Ordering **`Idempotency → Cart → Food (id ASC)`**, trừ kho trước khi lưu `Order`/`OrderItems`, dọn giỏ, hoàn tất `IdempotencyKey`, phát `StockChangedEvent`.
  - `list`, `get` (kiểm tra ownership với `CUSTOMER`), `cancel` (`findByIdForUpdate`, hoàn kho theo `foodId` tăng dần + phát `StockChangedEvent`), `confirm`, `updateStatus` (`findByIdForUpdate`).

*(Các endpoint ghi có khóa DB ở `OrderController`, `CartController`, `FoodController` đều bọc `ObjectProvider<TransientRetryExecutor>` ngoài `@Transactional`.)*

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
| `OrderController` | UC13 | `POST` | `/api/orders` | `CUSTOMER` | Checkout từ giỏ (`201`, `Location`, hỗ trợ `Idempotency-Key`) |
| `OrderController` | UC14 | `GET` | `/api/orders/{orderId}` | `CUSTOMER` / `EMPLOYEE` | Khách chỉ xem đơn của mình |
| `OrderController` | UC15 | `DELETE` | `/api/orders/{orderId}` | `CUSTOMER` | Khách hủy đơn `PENDING` + hoàn kho |
| `OrderController` | UC16 | `POST` | `/api/orders/{orderId}/confirm` | `EMPLOYEE` | Tiếp nhận xác nhận đơn |
| `OrderController` | UC17 | `PUT` | `/api/orders/{orderId}/status` | `EMPLOYEE` | Chuyển trạng thái / hủy hoàn kho |
| `OrderController` | UC18 | `GET` | `/api/orders?status=&orderType=&page=&size=` | `EMPLOYEE` | Tra cứu đơn phân trang (mặc định `size=20`) |

*(Xử lý lỗi riêng cho Auth: `AuthErrors.java` ánh xạ `AuthFailure`, `DuplicateAccountException` → 409, `LimitExceeded` → 429 `LOGIN_RATE_LIMITED`/`REGISTER_RATE_LIMITED`, `AuthenticationCapacityExceeded` → 503 `AUTH_BUSY` kèm `Retry-After` & `no-store`; `AuthJsonAdvice.java` ép JSON strict không unknown properties & không coercion số sang chuỗi).*

---

## 9. Test Suite (`src/test/java/org/example/` — 31 files + `gatekeeper/src/test/` — 3 files)

| File Test | Số `@Test` | Phạm vi kiểm thử |
| :--- | :---: | :--- |
| `ArchitectureTest.java` | 5 | 5 luật ArchUnit: service không import Web/JPA/JDBC/Redis, không gọi trực tiếp `JpaRepository`, controller qua service, repository/service không phụ thuộc controller |
| `Phase2ContractsTest.java` | 6 | Hợp đồng Phase 2: `RedisKeys`, `MenuChangedEvent`, `StockChangedEvent`, `ErrorCodes`, `RetryPolicyProperties`, `MenuItemView`, `NoOpMenuCacheAdapter`, ánh xạ `503` |
| `gatekeeper/.../GatekeeperApplicationTest.java` | 1 | Context Spring Cloud Gateway khởi động độc lập không có DB hay `private.pem` |
| `gatekeeper/.../GatekeeperE2eTest.java` | 5 | E2E biên Gatekeeper: từ chối JWT rác `401`, chặn body quá lớn `413`, strip/ký lại HMAC IP thực, edge `429` + fail-fast fallback in-memory, non-nested Retry (`502`/`504` chỉ `GET` & `POST /api/orders` có `Idempotency-Key`) |
| `gatekeeper/.../GatekeeperRedisRateLimitIntegrationTest.java` | 1 | Edge IP quota trên Redis 7 Testcontainers (`byteme:rl:ip:*`) & fail-fast fallback khi Redis dừng |
| `InternalGatewayFilterTest.java` | 4 | Chặn bypass `403 FORBIDDEN` trên mọi path gồm `/actuator/health`, sai chữ ký/timestamp/method/path, cho qua request ký hợp lệ |
| `GatewayBypassWebTest.java` | 1 | `SecurityFilterChain` (`publicAuth` & `protectedApi`) chặn bypass `403` và cho qua request ký HMAC hợp lệ |
| `GatewayBypassIntegrationTest.java` | 1 | E2E Testcontainers MySQL 8.4 bật `enforce-internal-auth=true`: chặn bypass `403`, cho qua `/actuator/health`, `/api/foods`, `/api/auth/token` có chữ ký hợp lệ |
| `DatabaseDesignTests.java` | 12 | Kiểm tra schema Phase 1/2, constraints/indexes & 2 upgrade scripts trên Testcontainers MySQL 8.4 |
| `AuthIntegrationTest.java` | 9 | Đăng ký, đăng nhập, kiểm tra DB thật với Testcontainers, và bảo vệ `/actuator/metrics/**` chỉ cho `ADMIN` |
| `AuthResilienceTest.java` | 3 | E2E trên Tomcat thật + Testcontainers MySQL `8.4`: flood login/register song song với `GET /api/foods`, cắt tải `503 AUTH_BUSY`, `0` rò rỉ permit qua `/actuator/metrics`, tách biệt `429` và `503` |
| `AuthWebAndServiceTest.java` | 10 | AuthController MockMvc, strict JSON (`AuthJsonAdvice`), Login/Register service, ánh xạ `503 AUTH_BUSY` |
| `BulkheadPasswordHasherTest.java` | 3 | Giới hạn đồng thời Semaphore, fail-fast `AuthenticationCapacityExceeded`, `0` rò rỉ permit khi lỗi, Micrometer `auth.bcrypt.*` |
| `LoadSheddingFilterTest.java` | 3 | Cắt bão in-flight auth `503 AUTH_BUSY`, không ảnh hưởng `GET /api/foods` & `POST /api/orders`, bắt lỗi tầng filter, `0` rò rỉ permit |
| `FoodCartSecurityTest.java` | 10 | Phân quyền RBAC Food, Cart và `/actuator/metrics/**` qua MockMvc |
| `FoodServiceTest.java` | 11 | Nghiệp vụ `FoodService`, stock reserve/release, search |
| `MenuQueryServiceTest.java` | 7 | Hợp đồng đọc thực đơn và Cache-Aside với cache giả |
| `MenuCacheRedisTest.java` | 1 | Cache-Aside trên Redis thật: hit, TTL, fallback |
| `MenuCacheInvalidationTest.java` | 2 | Evict chỉ sau commit, rollback không đụng cache |
| `MenuQueryExplainTest.java` | 1 | `EXPLAIN ANALYZE` thực đơn & đơn hàng, ghi `target/phase2-explain.txt` |
| `MenuCacheAndQueryTest.java` | 5 | Toàn luồng cache với MySQL & Redis thật: 0 SQL khi hit, rollback, đơn hàng, admin đổi món, Redis tắt |
| `RedisCacheConfigurationTest.java` | 6 | Chọn adapter theo property, giữ scale giá, version lỗi thì bỏ qua cache, đếm `byteme.menu.cache` hit/miss/error |
| `LoginIpFilterTest.java` | 3 | Rate limit IP `/token` & `/register` (`429`), chống giả mạo và xác thực HMAC `X-Forwarded-For` / `X-Real-Client-Ip` |
| `RateLimiterTest.java` | 4 | Fixed window quota login/register, `RedisKeys`, đồng thời & Micrometer `auth.rate_limit.429` |
| `RedisRateLimitStoreTest.java` | 2 | Lua script rate limit và fail-fast fallback sang in-memory khi Redis lỗi |
| `RedisRateLimitIntegrationTest.java` | 1 | Shared quota trên Redis 7 Testcontainers giữa 2 node và fail-fast fallback khi Redis dừng |
| `AdaptersTest.java` | 2 | `BCryptPasswordHasher` & `LocalRsaTokenIssuer` |
| `OrderIntegrationTest.java` | 17 | Vòng đời đặt hàng/hủy/xác nhận, `Idempotency-Key` replay/conflict/rollback, `AFTER_COMMIT` events trên Testcontainers MySQL |
| `OrderConcurrencyTest.java` | 10 | Trọn bộ 10 kịch bản đồng thời (`CyclicBarrier`) trên Testcontainers MySQL `8.4`: mua cuối, đảo thứ tự khóa, idempotency cùng/khác key, race hủy/confirm, admin update/xóa vs checkout, sửa giỏ vs checkout, rollback món 2, timeout replay, race tạo giỏ |
| `RetryPolicyTest.java` | 8 | Azure Retry Policy: Full Jitter/Backoff, Cancel `4xx`, Budget cửa sổ trượt, chống Nested Retries (`@Transactional` & lồng executor), Controller retry + `409`, đối chiếu Gatekeeper `application.yml` |
| `OrderServiceTest.java` | 10 | Unit test `OrderService` (`DINE_IN`/`DELIVERY`, Lock Ordering tăng dần, state machine) |
| `OrderWebTest.java` | 11 | `OrderController` MockMvc, RBAC, BOLA ownership, header `Idempotency-Key` & `409 IDEMPOTENCY_CONFLICT` |
| `TestAuthKeys.java` | 0 | Helper sinh/nạp khóa RSA cho bộ test |
| `dev/LocalTokenCli.java` | 0 | Công cụ CLI local sinh JWT fixture |

---

## 10. Tooling, Benchmark & Security Reports

- **`scripts/` (4 file):** `generate-keys.py` (sinh `.local/private.pem` & `public.pem`), `prepare-docker-keys.py` (copy vào `.local/docker-keys/`), `issue-local-tokens.sh`, `test-endpoints.py` (black-box test 18 UC).
- **`kaggle/` (8 file):**
  - `kaggle/script/byteme_kaggle_benchmark.ipynb`, `kaggle/script/k6-retry-workload.js` (module k6 chuẩn Azure Retry Pattern `T1.7`/`V5`, export helper cho `T3.6`), `kaggle/script/k6-mixed-load.js` (kịch bản mixed-load 6 scenarios tích hợp TV1 + báo cáo tách `2xx`/`409`/`429`/`503`/`5xx` & retry `T3.6`/`V1`/`V4`/`V5`), `kaggle/script/k6-report-template.md`, `kaggle/script/README.md`.
  - `kaggle/results/phase1-baseline/` (`README.md`, `k6-summary.txt`, `load_test_report.png`): Benchmark Phase 1 ngày 26/10/2026 trên Kaggle CPU (4 vCPU, 30 GB RAM, k6 50→200→500 VUs): **18.029 requests, 0% lỗi, ~99 RPS (đỉnh 162 RPS), P50 = 1,16s, P95 = 8,56s (không đạt ngưỡng < 500ms), P99 = 10,02s (không đạt ngưỡng < 1200ms)**.
- **`zap/` (6 file) & `docs/security-report.md`:** 3 đợt kiểm thử `be-anonymous`, `be-authenticated`, `bola-ownership` (72 tổ hợp thao tác-vai trò, không ghi nhận sai lệch quyền BOLA).
- **`docs/` (22 file):** `2026.md` (đề bài), `Project KTPM.md` (18 UC), `architecture-single-restaurant.md`, `database-design.md`, `design-pattern-research.md` (nghiên cứu Mục 2–5), `security-report.md`, `phase2-improvements.md`, `logs/codebase-log.md`, `logs/changelog.md`, `logs/workload-checklist.md`, và 12 file log riêng theo thành viên `logs/tv1..4/{changelog,workload-checklist,codebase-log}.md`.

---

## 11. Quick File Index (Chỉ mục đầy đủ 201 file dự án)

### 11.1. Cấu hình gốc & Build/Deploy (6 file)

| STT | Đường dẫn | Vai trò |
| :--- | :--- | :--- |
| 1 | `pom.xml` | Khai báo Maven, Spring Boot 3.5.16, OAuth2/JJWT, ArchUnit, Testcontainers |
| 2 | `Dockerfile` | Multi-stage Docker build (Temurin 21 JDK → JRE non-root) |
| 3 | `compose.yaml` | Docker Compose 4 container (`mysql`, `redis`, `byteme-backend`, `byteme-gatekeeper`) cô lập `internal-net` |
| 4 | `.env.example` | Mẫu biến môi trường MySQL & server port |
| 5 | `.gitignore` | Loại trừ build, `.env`, `.local/`, `.venv/`, `kaggle/dataset/` |
| 6 | `.dockerignore` | Loại trừ `.git`, `target`, `.env`, `.local`, `.venv` khỏi Docker context |

### 11.2. Mã nguồn chính & Tài nguyên (`src/main/` — 104 file)

| STT | Đường dẫn | STT | Đường dẫn |
| :--- | :--- | :--- | :--- |
| 7 | `src/main/java/org/example/Application.java` | 54 | `src/main/java/org/example/platform/config/AdapterConfiguration.java` |
| 8 | `src/main/java/org/example/common/ApiError.java` | 55 | `src/main/java/org/example/platform/config/JacksonOrderResponseCodec.java` |
| 9 | `src/main/java/org/example/common/BusinessException.java` | 56 | `src/main/java/org/example/platform/config/RedisCacheConfiguration.java` |
| 10 | `src/main/java/org/example/common/CurrentUser.java` | 57 | `src/main/java/org/example/platform/resilience/RetryPolicyProperties.java` |
| 11 | `src/main/java/org/example/common/GlobalErrors.java` | 58 | `src/main/java/org/example/platform/security/BCryptPasswordHasher.java` |
| 12 | `src/main/java/org/example/config/SecurityConfiguration.java` | 59 | `src/main/java/org/example/platform/security/LocalRsaTokenIssuer.java` |
| 13 | `src/main/java/org/example/controller/AuthController.java` | 60 | `src/main/java/org/example/platform/security/LoginIpFilter.java` |
| 14 | `src/main/java/org/example/controller/AuthErrors.java` | 61 | `src/main/java/org/example/platform/security/LoginRateLimiter.java` |
| 15 | `src/main/java/org/example/controller/AuthJsonAdvice.java` | 62 | `src/main/java/org/example/repository/AccountRepository.java` |
| 16 | `src/main/java/org/example/controller/CartController.java` | 63 | `src/main/java/org/example/repository/CartRepository.java` |
| 17 | `src/main/java/org/example/controller/FoodController.java` | 64 | `src/main/java/org/example/repository/CategoryRepository.java` |
| 18 | `src/main/java/org/example/controller/OrderController.java` | 65 | `src/main/java/org/example/repository/FoodRepository.java` |
| 19 | `src/main/java/org/example/dto/AccessToken.java` | 66 | `src/main/java/org/example/repository/IdempotencyKeyRepository.java` |
| 20 | `src/main/java/org/example/dto/AccountCredential.java` | 67 | `src/main/java/org/example/repository/MySqlAccountRepository.java` |
| 21 | `src/main/java/org/example/dto/AccountRecord.java` | 68 | `src/main/java/org/example/repository/OrderRepository.java` |
| 22 | `src/main/java/org/example/dto/AddToCartRequest.java` | 69 | `src/main/java/org/example/repository/UserRepository.java` |
| 23 | `src/main/java/org/example/dto/CartDto.java` | 70 | `src/main/java/org/example/service/AccountPersistenceException.java` |
| 24 | `src/main/java/org/example/dto/CartItemDto.java` | 71 | `src/main/java/org/example/service/AuthFailure.java` |
| 25 | `src/main/java/org/example/dto/CreateOrderRequest.java` | 72 | `src/main/java/org/example/service/AuthValidation.java` |
| 26 | `src/main/java/org/example/dto/FoodDto.java` | 73 | `src/main/java/org/example/service/CartService.java` |
| 27 | `src/main/java/org/example/dto/FoodRequest.java` | 74 | `src/main/java/org/example/service/DuplicateAccountException.java` |
| 28 | `src/main/java/org/example/dto/LoginCommand.java` | 75 | `src/main/java/org/example/service/FoodService.java` |
| 29 | `src/main/java/org/example/dto/LoginRequest.java` | 76 | `src/main/java/org/example/service/IdempotencyService.java` |
| 30 | `src/main/java/org/example/dto/LoginResult.java` | 77 | `src/main/java/org/example/service/LoginService.java` |
| 31 | `src/main/java/org/example/dto/MenuItemView.java` | 78 | `src/main/java/org/example/service/MenuCachePort.java` |
| 32 | `src/main/java/org/example/dto/NewCustomer.java` | 79 | `src/main/java/org/example/service/OrderResponseCodec.java` |
| 33 | `src/main/java/org/example/dto/OrderDto.java` | 80 | `src/main/java/org/example/service/OrderService.java` |
| 34 | `src/main/java/org/example/dto/OrderItemDto.java` | 81 | `src/main/java/org/example/service/PasswordHasher.java` |
| 35 | `src/main/java/org/example/dto/OrderPage.java` | 82 | `src/main/java/org/example/service/RegisterService.java` |
| 36 | `src/main/java/org/example/dto/RegisterCommand.java` | 83 | `src/main/java/org/example/service/TokenIssuer.java` |
| 37 | `src/main/java/org/example/dto/RegisterRequest.java` | 84 | `src/main/java/org/example/shared/api/AuthenticatedUser.java` |
| 38 | `src/main/java/org/example/dto/StatusRequest.java` | 85 | `src/main/java/org/example/shared/api/ErrorCodes.java` |
| 39 | `src/main/java/org/example/dto/TokenResponse.java` | 86 | `src/main/java/org/example/shared/api/MenuChangedEvent.java` |
| 40 | `src/main/java/org/example/dto/UpdateCartItemRequest.java` | 87 | `src/main/java/org/example/shared/api/RedisKeys.java` |
| 41 | `src/main/java/org/example/entity/AccountStatus.java` | 88 | `src/main/java/org/example/shared/api/Role.java` |
| 42 | `src/main/java/org/example/entity/Cart.java` | 89 | `src/main/java/org/example/shared/api/ServiceUnavailableException.java` |
| 43 | `src/main/java/org/example/entity/CartItem.java` | 90 | `src/main/java/org/example/shared/api/StockChangedEvent.java` |
| 44 | `src/main/java/org/example/entity/Category.java` | 91 | `src/main/resources/application.yml` |
| 45 | `src/main/java/org/example/entity/Food.java` | 92 | `src/main/resources/application-test.yml` |
| 46 | `src/main/java/org/example/entity/IdempotencyKey.java` | 93 | `src/main/resources/db/schema.sql` |
| 47 | `src/main/java/org/example/entity/IdempotencyStatus.java` | 94 | `src/main/resources/db/seed.sql` |
| 48 | `src/main/java/org/example/entity/Order.java` | 95 | `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` |
| 49 | `src/main/java/org/example/entity/OrderItem.java` | 96 | `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql` |
| 50 | `src/main/java/org/example/entity/OrderStatus.java` | 97 | `src/main/resources/static/openapi.yaml` |
| 51 | `src/main/java/org/example/entity/OrderType.java` | 98 | `src/main/java/org/example/platform/cache/NoOpMenuCacheAdapter.java` |
| 52 | `src/main/java/org/example/entity/PaymentMethod.java` | 99 | `src/main/java/org/example/platform/cache/RedisMenuCacheAdapter.java` |
| 53 | `src/main/java/org/example/entity/User.java` | 99a | `src/main/java/org/example/service/MenuQueryService.java` |
| 99b | `src/main/java/org/example/platform/cache/MenuCacheInvalidationListener.java` | 99c | `src/main/java/org/example/platform/security/AuthenticationCapacityExceeded.java` |
| 99d | `src/main/java/org/example/platform/security/BulkheadPasswordHasher.java` | 99e | `src/main/java/org/example/platform/security/ClientIpResolver.java` |
| 99f | `src/main/java/org/example/platform/security/InMemoryRateLimitStore.java` | 99g | `src/main/java/org/example/platform/security/RateLimitStore.java` |
| 99h | `src/main/java/org/example/platform/security/RedisRateLimitStore.java` | 99i | `src/main/java/org/example/platform/web/LoadSheddingFilter.java` |
| 99j | `src/main/java/org/example/platform/security/InternalGatewayFilter.java` | 99k | `src/main/java/org/example/platform/resilience/TransientRetryExecutor.java` |

### 11.3. Bộ kiểm thử (`src/test/` — 31 file)

| STT | Đường dẫn | STT | Đường dẫn |
| :--- | :--- | :--- | :--- |
| 100 | `src/test/java/org/example/AdaptersTest.java` | 108 | `src/test/java/org/example/LoginIpFilterTest.java` |
| 101 | `src/test/java/org/example/ArchitectureTest.java` | 109 | `src/test/java/org/example/OrderIntegrationTest.java` |
| 102 | `src/test/java/org/example/AuthIntegrationTest.java` | 110 | `src/test/java/org/example/OrderServiceTest.java` |
| 103 | `src/test/java/org/example/AuthWebAndServiceTest.java` | 111 | `src/test/java/org/example/OrderWebTest.java` |
| 104 | `src/test/java/org/example/DatabaseDesignTests.java` | 112 | `src/test/java/org/example/Phase2ContractsTest.java` |
| 105 | `src/test/java/org/example/dev/LocalTokenCli.java` | 113 | `src/test/java/org/example/RateLimiterTest.java` |
| 106 | `src/test/java/org/example/FoodCartSecurityTest.java` | 114 | `src/test/java/org/example/TestAuthKeys.java` |
| 107 | `src/test/java/org/example/FoodServiceTest.java` | 114a | `src/test/java/org/example/MenuQueryServiceTest.java` |
| 114b | `src/test/java/org/example/RedisCacheConfigurationTest.java` | | |
| 114c | `src/test/java/org/example/MenuCacheRedisTest.java` | | |
| 114d | `src/test/java/org/example/MenuCacheInvalidationTest.java` | | |
| 114e | `src/test/java/org/example/MenuQueryExplainTest.java` | | |
| 114f | `src/test/java/org/example/MenuCacheAndQueryTest.java` | 114g | `src/test/java/org/example/BulkheadPasswordHasherTest.java` |
| 114h | `src/test/java/org/example/LoadSheddingFilterTest.java` | 114i | `src/test/java/org/example/RedisRateLimitStoreTest.java` |
| 114j | `src/test/java/org/example/RedisRateLimitIntegrationTest.java` | 114k | `src/test/java/org/example/InternalGatewayFilterTest.java` |
| 114l | `src/test/java/org/example/GatewayBypassWebTest.java` | 114m | `src/test/java/org/example/GatewayBypassIntegrationTest.java` |
| 114n | `src/test/java/org/example/OrderConcurrencyTest.java` | 114o | `src/test/java/org/example/RetryPolicyTest.java` |
| 114p | `src/test/java/org/example/AuthResilienceTest.java` | | |

### 11.4. Module `gatekeeper/` (22 file)

| STT | Đường dẫn | STT | Đường dẫn |
| :--- | :--- | :--- | :--- |
| 115 | `gatekeeper/pom.xml` | 119 | `gatekeeper/src/main/resources/application.yml` |
| 116 | `gatekeeper/Dockerfile` | 120 | `gatekeeper/src/test/resources/application-test.yml` |
| 117 | `gatekeeper/src/main/java/org/example/gatekeeper/GatekeeperApplication.java` | 121 | `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperApplicationTest.java` |
| 118 | `gatekeeper/src/main/java/org/example/gatekeeper/config/GatekeeperProperties.java` | 121a | `gatekeeper/src/main/java/org/example/gatekeeper/config/GatekeeperConfiguration.java` |
| 121b | `gatekeeper/src/main/java/org/example/gatekeeper/security/PublicKeyJwtVerifier.java` | 121c | `gatekeeper/src/main/java/org/example/gatekeeper/security/GatewayHmacSigner.java` |
| 121d | `gatekeeper/src/main/java/org/example/gatekeeper/ratelimit/EdgeRateLimitStore.java` | 121e | `gatekeeper/src/main/java/org/example/gatekeeper/ratelimit/InMemoryEdgeRateLimitStore.java` |
| 121f | `gatekeeper/src/main/java/org/example/gatekeeper/ratelimit/RedisEdgeRateLimitStore.java` | 121g | `gatekeeper/src/main/java/org/example/gatekeeper/filter/GatekeeperHeaders.java` |
| 121h | `gatekeeper/src/main/java/org/example/gatekeeper/filter/GatekeeperErrorWriter.java` | 121i | `gatekeeper/src/main/java/org/example/gatekeeper/filter/HeaderSanitizationFilter.java` |
| 121j | `gatekeeper/src/main/java/org/example/gatekeeper/filter/RequestBodySizeLimitFilter.java` | 121k | `gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeRateLimitFilter.java` |
| 121l | `gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeJwtVerificationFilter.java` | 121m | `gatekeeper/src/main/java/org/example/gatekeeper/filter/TrustedForwardingFilter.java` |
| 121n | `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperE2eTest.java` | 121o | `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperRedisRateLimitIntegrationTest.java` |

### 11.5. Tooling, Benchmark, Security Scans & Docs (`scripts/`, `kaggle/`, `zap/`, `docs/` — 38 file)

| STT | Đường dẫn | STT | Đường dẫn |
| :--- | :--- | :--- | :--- |
| 122 | `scripts/generate-keys.py` | 134 | `zap/be-authenticated/ALERTS.json` |
| 123 | `scripts/issue-local-tokens.sh` | 135 | `zap/be-authenticated/RUN.json` |
| 124 | `scripts/prepare-docker-keys.py` | 136 | `zap/bola-ownership/ALERTS.json` |
| 125 | `scripts/test-endpoints.py` | 137 | `zap/bola-ownership/RUN.json` |
| 126 | `kaggle/results/phase1-baseline/k6-summary.txt` | 138 | `docs/2026.md` |
| 127 | `kaggle/results/phase1-baseline/load_test_report.png` | 139 | `docs/architecture-single-restaurant.md` |
| 128 | `kaggle/results/phase1-baseline/README.md` | 140 | `docs/database-design.md` |
| 129 | `kaggle/script/byteme_kaggle_benchmark.ipynb` | 141 | `docs/design-pattern-research.md` |
| 130 | `kaggle/script/README.md` | 142 | `docs/logs/changelog.md` |
| 131 | `zap/be-anonymous/ALERTS.json` | 143 | `docs/logs/codebase-log.md` |
| 132 | `zap/be-anonymous/RUN.json` | 144 | `docs/phase2-improvements.md` |
| 133 | `docs/security-report.md` | 145 | `docs/Project KTPM.md` |
| 146 | `docs/logs/workload-checklist.md` | 147 | `kaggle/script/k6-retry-workload.js` |
| 148 | `docs/logs/tv1/changelog.md` | 154 | `docs/logs/tv3/changelog.md` |
| 149 | `docs/logs/tv1/workload-checklist.md` | 155 | `docs/logs/tv3/workload-checklist.md` |
| 150 | `docs/logs/tv1/codebase-log.md` | 156 | `docs/logs/tv3/codebase-log.md` |
| 151 | `docs/logs/tv2/changelog.md` | 157 | `docs/logs/tv4/changelog.md` |
| 152 | `docs/logs/tv2/workload-checklist.md` | 158 | `docs/logs/tv4/workload-checklist.md` |
| 153 | `docs/logs/tv2/codebase-log.md` | 159 | `docs/logs/tv4/codebase-log.md` |
