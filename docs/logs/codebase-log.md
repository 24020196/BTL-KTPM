# Codebase Log — Dự án KTPM

> [← Quay lại README chính](../../README.md) | [Xem Nhật ký Thay đổi (`changelog.md`)](./changelog.md)

Tài liệu này là bản đồ kiến trúc và danh mục chi tiết toàn bộ mã nguồn, cơ sở dữ liệu, cấu hình và bộ kiểm thử hiện tại của dự án **KTPM**. Mọi AI Agent phải đọc tài liệu này trước khi phân tích, lập kế hoạch hoặc sửa đổi mã nguồn, và cập nhật đồng bộ sau khi hoàn tất thay đổi.

---

## 1. Tổng quan Dự án, Tech Stack & Cấu hình Build/Deploy

- **Nhóm / Artifact:** `com.test:KTPM:0.0.1-SNAPSHOT`
- **Baseline Commit:** `d2bcd85` (`stres benchmark`)
- **Kiến trúc:** Layered Architecture (`JwtAuthenticationFilter` → `Controller` → `Service` → `Repository` → `MySQL`)
- **Entrypoint:** `com.test.ktpm.KtpmApplication` (`@SpringBootApplication`, `@OpenAPIDefinition` title `"Inventory Management System API"`, version `"1.0"`, `@SecurityScheme(name = "BearerAuth", type = HTTP, scheme = "bearer", bearerFormat = "JWT")`)

### 1.1. Công nghệ & Dependencies (`pom.xml`)

| Thành phần | Công nghệ / Thư viện | Phiên bản / Ghi chú |
| :--- | :--- | :--- |
| Ngôn ngữ | Java | `21` |
| Framework | `spring-boot-starter-parent` | `4.1.1` |
| Web / MVC / Template | `spring-boot-starter-web`, `spring-boot-starter-jackson`, `spring-boot-starter-thymeleaf` | `4.1.1` |
| Data & Persistence | `spring-boot-starter-data-jpa`, `mysql-connector-j` (runtime) | MySQL 8.0 |
| Database Migration | `spring-boot-starter-flyway`, `flyway-mysql` | Quản lý schema qua `db/migration/` |
| Security & JWT | `spring-boot-starter-security`, `jjwt-api`, `jjwt-impl`, `jjwt-jackson` | `jjwt 0.12.6`, BCrypt |
| Validation | `spring-boot-starter-validation` | Jakarta Bean Validation |
| API Docs | `springdoc-openapi-starter-webmvc-ui` | `3.1.0` |
| Boilerplate | `lombok` (optional + compiler annotationProcessorPath) | `1.18.38` |
| Testing & Coverage | `spring-boot-starter-test`, `junit-platform-launcher`, `h2` (test), `maven-surefire-report-plugin` (`3.5.6`), `jacoco-maven-plugin` (`0.8.12`) | H2 in-memory ở profile `test` |

### 1.2. Cấu hình Ứng dụng, Build & Deploy

- **`src/main/resources/application.yaml`**:
  - `server.port`: `${SERVER_PORT}`
  - `spring.application.name`: `KTPM`
  - `spring.datasource`: URL `${SPRING_DATASOURCE_URL}`, username `${SPRING_DATASOURCE_USERNAME}`, password `${SPRING_DATASOURCE_PASSWORD}`, driver `com.mysql.cj.jdbc.Driver`
  - `spring.jpa`: `hibernate.ddl-auto: validate`, `show-sql: true`
  - `spring.flyway`: `enabled: true`, `baseline-on-migrate: true`, `validate-on-migrate: false`
  - `jwt.secret`: `${JWT_SECRET:...}` (có chuỗi fallback mặc định 64 ký tự hex), `jwt.expiration`: `${JWT_EXPIRATION:86400000}` (24 giờ)
- **`src/test/resources/application-test.yaml`**:
  - `server.port: 0`, `spring.application.name: KTPM-Test`
  - H2 in-memory: `jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;MODE=MySQL`, `ddl-auto: create-drop`, `show-sql: false`, `H2Dialect`
  - `spring.flyway.enabled: false`
- **`Dockerfile`**: Multi-stage build (`maven:3.9.6-amazoncorretto-21` build `mvn clean package -DskipTests` → `amazoncorretto:21-alpine` chạy `java -jar app.jar`).
- **`docker-compose.yml`**:
  - Service `mysql` (`mysql:8.0`, container `ktpm-db`, port host `3308:3306`, volume `mysql-data`, healthcheck `mysqladmin ping`).
  - Service `app` (container `ktpm-app`, `restart: on-failure`, depends_on `mysql` healthy, map `${SERVER_PORT}:${SERVER_PORT}`).
- **`.env.example`**: Khai báo biến mẫu `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `SERVER_PORT`. *(Lưu ý bảo mật: không đọc hoặc log file `.env` thực tế).*
- **`.gitignore`**: Loại trừ `HELP.md`, `target/`, `.mvn/wrapper/maven-wrapper.jar`, cấu hình IDE (`.idea`, `.vscode/`, STS/NetBeans), `src/main/resources/static/`, và `src/main/resources/db/migration/V2__seed_data.sql`.

---

## 2. Database Schema & Flyway Migrations

> **Quy tắc schema:** Hibernate đặt `ddl-auto: validate`. Không chỉnh sửa các file migration đã chạy; mọi thay đổi bảng phải tạo file `V{n}__mo_ta.sql` mới.

### 2.1. `src/main/resources/db/migration/V1__create.sql`

| Bảng | Khóa chính | Các cột & Ràng buộc chính |
| :--- | :--- | :--- |
| `revinfo` | `rev` (`BIGINT AUTO_INCREMENT`) | `revtstmp BIGINT NULL` |
| `revchanges` | `(rev, entityname)` | `fk_revchanges_revinfo` → `revinfo(rev) ON DELETE CASCADE` |
| `users` | `user_id` (`BIGINT AUTO_INCREMENT`) | `username VARCHAR(255) NOT NULL UNIQUE`, `password VARCHAR(255) NOT NULL`, `role VARCHAR(20) NOT NULL DEFAULT 'ROLE_USER'` |
| `customers` | `customer_number` (`BIGINT AUTO_INCREMENT`) | `user_id BIGINT UNIQUE` (FK → `users(user_id) ON DELETE SET NULL`), `customer_name VARCHAR(255) NOT NULL`, `phone VARCHAR(20) NOT NULL UNIQUE` |
| `products` | `product_code` (`BIGINT AUTO_INCREMENT`) | `product_name VARCHAR(255) NOT NULL`, `quantity_in_stock INT NOT NULL DEFAULT 0`, `buy_price DECIMAL(15,2) NOT NULL DEFAULT 0.00`, `status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'` |
| `orders` | `order_number` (`BIGINT AUTO_INCREMENT`) | `order_date DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP`, `customer_number BIGINT NOT NULL` (FK → `customers`), `status VARCHAR(20) NOT NULL DEFAULT 'PENDING'`, `total_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00` |
| `order_details` | `(order_number, product_code)` | `quantity_ordered INT NOT NULL`, `price_each DECIMAL(15,2) NOT NULL`, FK `order_number` → `orders ON DELETE CASCADE`, FK `product_code` → `products` |

### 2.2. `src/main/resources/db/migration/V2__add_version_to_products_and_orders.sql`

- `ALTER TABLE products ADD COLUMN version BIGINT NOT NULL DEFAULT 0;`
- `ALTER TABLE orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;`

---

## 3. Domain Entities & Enums (`src/main/java/com/test/ktpm/Entity/`)

| File | Kiểu | Bảng / Giá trị | Quan hệ & Ghi chú đặc biệt |
| :--- | :--- | :--- | :--- |
| `User.java` | `@Entity` | `users` | `userId`, `username` (unique), `password`, `role` (mặc định `"ROLE_USER"`) |
| `Customer.java` | `@Entity` | `customers` | `customerNumber`, `@OneToOne(LAZY) user` (`user_id`, unique), `customerName`, `phone` (unique, max 20) |
| `Product.java` | `@Entity` | `products` | `productCode`, `productName`, `quantityInStock` (`0`), `buyPrice` (`0.00`), `status` (`ProductStatus.ACTIVE`), `@Version Long version` |
| `ProductStatus.java` | `enum` | `ACTIVE`, `INACTIVE` | Trạng thái kinh doanh của sản phẩm |
| `Order.java` | `@Entity` | `orders` | `orderNumber`, `orderDate`, `@ManyToOne(LAZY) customer`, `status` (`OrderStatus.PENDING`), `totalAmount` (`0.00`), `@Version Long version`, `@OneToMany(mappedBy = "order", cascade = ALL, orphanRemoval = true) orderDetails`, helper `addOrderDetail()` |
| `OrderStatus.java` | `enum` | `PENDING`, `SHIPPING`, `COMPLETED`, `CANCELLED` | Máy trạng thái đơn hàng |
| `OrderDetail.java` | `@Entity` | `order_details` | `@EmbeddedId OrderDetailId id`, `@MapsId("orderNumber") @ManyToOne(LAZY) order`, `@MapsId("productCode") @ManyToOne(LAZY) product`, `quantityOrdered`, `@NotNull priceEach` |
| `OrderDetailId.java` | `@Embeddable` | Composite Key | `orderNumber`, `productCode`; triển khai `Serializable`, `equals()`, `hashCode()` |

---

## 4. Repositories (`src/main/java/com/test/ktpm/Repositories/`)

| Repository | Entity / ID | Phương thức custom & Cơ chế |
| :--- | :--- | :--- |
| `UserRepository.java` | `User`, `Long` | `Optional<User> findByUsername(String username)`, `boolean existsByUsername(String username)` |
| `CustomerRepository.java` | `Customer`, `Long` | Kế thừa chuẩn `JpaRepository<Customer, Long>` |
| `ProductRepository.java` | `Product`, `Long` | `findByIdWithLock(Long id)` (`@Lock(PESSIMISTIC_WRITE)`), `findAllByIdWithLock(Collection<Long> ids)` (`@Lock(PESSIMISTIC_WRITE)` + `ORDER BY p.productCode ASC` chống deadlock), `findFirstByProductName(String productName)` |
| `OrderRepository.java` | `Order`, `Long` | `List<Order> findByCustomerCustomerNumber(Long customerNumber)` |
| `OrderDetailRepository.java` | `OrderDetail`, `OrderDetailId` | Kế thừa chuẩn `JpaRepository<OrderDetail, OrderDetailId>` |

---

## 5. Security & Exception Handling

### 5.1. Security (`src/main/java/com/test/ktpm/Security/`)

- **`SecurityConfig.java`**:
  - `@EnableWebSecurity`, `@EnableMethodSecurity` (kích hoạt `@PreAuthorize`).
  - Stateless session (`SessionCreationPolicy.STATELESS`), CSRF disabled, CORS defaults.
  - Public endpoints: `/`, `/index.html`, `/favicon.ico`, `/css/**`, `/js/**`, `/images/**`, `/webjars/**`, `/api/v1/auth/**`, `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**`.
  - Mọi request khác yêu cầu `authenticated()`.
  - Custom JSON handlers cho `401 Unauthorized` (`AuthenticationEntryPoint`) và `403 Forbidden` (`AccessDeniedHandler`).
  - Beans: `PasswordEncoder` (`BCryptPasswordEncoder`), `AuthenticationProvider` (`DaoAuthenticationProvider`), `AuthenticationManager`.
  - Filter order: `JwtAuthenticationFilter` chạy trước `UsernamePasswordAuthenticationFilter`.
- **`JwtAuthenticationFilter.java`**: Đọc header `Authorization: Bearer <token>`, xác thực qua `JwtTokenProvider`, nạp `UserDetails` từ `CustomUserDetailsService` và gán vào `SecurityContextHolder`.
- **`JwtTokenProvider.java`**: Ký/verify JWT bằng `Keys.hmacShaKeyFor(...)` (`secret` UTF-8), lưu `subject` (`username`) và claim `"roles"`; cung cấp `generateToken(Authentication)`, `generateTokenFromUsername(String, String)`, `getUsernameFromToken(String)`, `validateToken(String)`.
- **`CustomUserDetails.java`**: Bọc `User`, tự chuẩn hóa quyền nếu thiếu tiền tố `"ROLE_"` (mặc định `"ROLE_USER"`).
- **`CustomUserDetailsService.java`**: Triển khai `UserDetailsService.loadUserByUsername(String)` truy vấn `UserRepository`.

### 5.2. Exceptions (`src/main/java/com/test/ktpm/Exceptions/`)

- Custom exceptions: `BadRequestException` (`400`), `ForbiddenException` (`403`), `ResourceNotFoundException` (`404`).
- **`GlobalExceptionHandler.java`** (`@RestControllerAdvice`): Trả JSON chuẩn `{timestamp, status, error, message}` (riêng validation có thêm `errors` map):

| Exception | HTTP Status | Ghi chú |
| :--- | :--- | :--- |
| `ObjectOptimisticLockingFailureException` | `409 Conflict` | Xung đột cập nhật đồng thời (`@Version`) |
| `ResourceNotFoundException` | `404 Not Found` | Không tìm thấy tài nguyên |
| `BadRequestException` | `400 Bad Request` | Vi phạm quy tắc nghiệp vụ (thiếu hàng, sai trạng thái, trùng username...) |
| `MethodArgumentNotValidException` | `400 Bad Request` | Lỗi `@Valid` trên DTO, kèm `errors: {field: message}` |
| `ForbiddenException` / `AccessDeniedException` | `403 Forbidden` | Thiếu quyền truy cập |
| `BadCredentialsException` | `401 Unauthorized` | Sai username hoặc password khi login |
| `Exception` (fallback) | `500 Internal Server Error` | Lỗi hệ thống chưa phân loại |

---

## 6. DTOs & Mappers

### 6.1. Request DTOs (`src/main/java/com/test/ktpm/Model/Request/`)

| File | Các trường & Ràng buộc Validation (`jakarta.validation`) |
| :--- | :--- |
| `LoginRequest.java` | `username` (`@NotBlank`), `password` (`@NotBlank`) |
| `RegisterRequest.java` | `username` (`@NotBlank`, `@Size(min=3, max=50)`), `password` (`@NotBlank`, `@Size(min=6)`), `role` (optional) |
| `CustomerRequest.java` | `userId` (optional), `customerName` (`@NotBlank`), `phone` (`@NotBlank`, `@Size(max=20)`) |
| `ProductRequest.java` | `name` (`@NotBlank`), `qty` (`@NotNull`, `@Min(0)`), `price` (`@NotNull`, `@Min(0)`) |
| `ProductPatchRequest.java` | `name` (`@Pattern(regexp = ".*\\S.*")`), `price` (`@DecimalMin("0")`), `status` (`ProductStatus`) — **cố tình bỏ `qty` để chống ghi đè tồn kho** |
| `OrderCreateRequest.java` | `customerNumber` (`@NotNull`), `items` (`@NotEmpty`, `@Valid` `List<OrderItemRequest>`) |
| `OrderItemRequest.java` | `productCode` (`@NotNull`), `quantityOrdered` (`@NotNull`, `@Min(1)`) |
| `OrderPatchRequest.java` | `status` (`OrderStatus`), `items` (`@Valid` `List<OrderItemRequest>`) |

### 6.2. Response DTOs (`src/main/java/com/test/ktpm/Model/Response/`)

| File | Các trường trả về |
| :--- | :--- |
| `AuthResponse.java` | `accessToken`, `tokenType` (`"Bearer"`), `userId`, `username`, `role` |
| `UserResponse.java` | `userId`, `username`, `role` |
| `CustomerResponse.java` | `customerNumber`, `userId`, `customerName`, `phone` |
| `ProductResponse.java` | `id` (`productCode`), `name` (`productName`), `qty` (`quantityInStock`), `price` (`buyPrice`), `status` |
| `OrderResponse.java` | `orderNumber`, `orderDate`, `customerNumber`, `customerName`, `status`, `items` (`List<OrderItemResponse>`), `totalAmount` |
| `OrderItemResponse.java` | `productCode`, `productName`, `quantityOrdered`, `priceEach`, `subtotal` |

### 6.3. Mappers (`src/main/java/com/test/ktpm/Mapper/`)

| File | Phương thức chính |
| :--- | :--- |
| `UserMapper.java` | `toResponse(User)`, `toResponsePage(Page<User>)` |
| `CustomerMapper.java` | `toResponse(Customer)`, `toResponsePage(Page<Customer>)` |
| `ProductMapper.java` | `toEntity(ProductRequest)`, `toResponse(Product)`, `patchEntity(Product, ProductPatchRequest)` (trim `name`), `toResponsePage(Page<Product>)`, `toResponseList(List<Product>)` |
| `OrderDetailMapper.java` | `toResponse(OrderDetail)` (tính `subtotal = priceEach * quantityOrdered`) |
| `OrderMapper.java` | `toResponse(Order)` (dùng `OrderDetailMapper`), `toResponsePage(Page<Order>)` |

---

## 7. Business Services (`src/main/java/com/test/ktpm/Services/`)

- **`AuthService.java`**:
  - `login(LoginRequest)`: Xác thực qua `AuthenticationManager`, tìm `User`, phát hành JWT.
  - `register(RegisterRequest)` (`@Transactional`): Kiểm tra trùng `username` (`BadRequestException`), chuẩn hóa `role` (mặc định `"ROLE_USER"`, thêm tiền tố `"ROLE_"` + uppercase nếu chưa có), mã hóa mật khẩu BCrypt, lưu `User` và trả về JWT ngay.
- **`UserService.java`**:
  - `getAllUsers(Pageable)` (`@Transactional(readOnly = true)`): Trả danh sách `UserResponse` phân trang.
- **`CustomerService.java`**:
  - `getAllCustomers(Pageable)`, `getCustomerById(Long)`, `getCustomerOrders(Long)` (`@Transactional(readOnly = true)`).
  - `createCustomer(CustomerRequest)`, `updateCustomer(Long, CustomerRequest)` (`@Transactional`): Kiểm tra `userId` nếu có (khi update mà `userId == null` thì gỡ liên kết `user` về `null`).
- **`ProductService.java`**:
  - `getAllProducts(Pageable)`, `getProductById(Long)` (`@Transactional(readOnly = true)`).
  - `createProduct(ProductRequest)` (`@Transactional`): `trim()` tên sản phẩm; nếu `findFirstByProductName(trimmedName)` khớp chính xác (`equals(trimmedName)`, case-sensitive theo Java/MySQL config) thì **cộng dồn `quantityInStock`** vào sản phẩm hiện có và cập nhật `buyPrice` nếu khác giá; ngược lại tạo sản phẩm mới.
  - `patchProduct(Long, ProductPatchRequest)` (`@Transactional`): Chỉ cập nhật `name`, `price`, `status` (không đụng `quantityInStock`).
  - `decreaseStock(Product, int)` (`@Transactional`): Ném `BadRequestException` nếu `quantityInStock < quantity`, ngược lại trừ kho và lưu.
  - `increaseStock(Product, int)` (`@Transactional`): Cộng hoàn kho và lưu.
- **`OrderService.java`**:
  - `getAllOrders(Pageable)`, `getOrderById(Long)` (`@Transactional(readOnly = true)`).
  - `createOrder(OrderCreateRequest)` (`@Transactional`):
    1. Tìm `Customer`.
    2. Trích danh sách `productCode` không trùng, **sắp xếp tăng dần (`distinct().sorted()`)** rồi gọi `productRepository.findAllByIdWithLock(productCodes)` (`SELECT ... FOR UPDATE` chống overselling & deadlock).
    3. Kiểm tra tất cả sản phẩm đều tồn tại và đang `ProductStatus.ACTIVE`.
    4. Trừ kho từng item (`productService.decreaseStock`), snapshot `priceEach = product.getBuyPrice()`, tính `totalAmount`, tạo `Order` ở trạng thái `PENDING`.
  - `patchOrder(Long, OrderPatchRequest)` (`@Transactional`):
    1. Khóa cứng trạng thái kết thúc: nếu `Order` đang `CANCELLED` hoặc `COMPLETED` → ném `BadRequestException`.
    2. Nếu yêu cầu chuyển sang `CANCELLED`: cấm gửi kèm `items`, khóa các `productCode` trong đơn theo thứ tự tăng dần (`sorted()`), gọi `increaseStock` hoàn kho toàn bộ, đặt `status = CANCELLED`.
    3. Nếu đơn không ở trạng thái `PENDING` (ví dụ `SHIPPING`): cấm thay đổi `items`, chỉ cho cập nhật `status`.
    4. Nếu đơn đang `PENDING`: cho phép đổi `status`; nếu có `items` mới không rỗng thì gom hợp nhất toàn bộ `productCode` cũ + mới, **khóa theo thứ tự tăng dần**, hoàn kho toàn bộ `orderDetails` cũ, xóa danh sách cũ (`clear()`), kiểm tra `ACTIVE` & trừ kho từng item mới, tính lại `totalAmount`.

---

## 8. REST Controllers & Endpoints (`src/main/java/com/test/ktpm/Controllers/`)

Base URL: `/api/v1` (mặc định `SERVER_PORT=3000`, Swagger UI `/swagger-ui/index.html`).

| Controller | Method | Endpoint | Phân quyền | Request / Query | Response & Mã HTTP |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `AuthController` | `POST` | `/api/v1/auth/login` | `permitAll` | `LoginRequest` | `AuthResponse` (`200`, `400`, `401`) |
| `AuthController` | `POST` | `/api/v1/auth/register` | `permitAll` | `RegisterRequest` | `AuthResponse` (`201`, `400`) |
| `UserController` | `GET` | `/api/v1/users` | `@PreAuthorize("hasRole('ADMIN')")` | `Pageable` (`size=10`) | `Page<UserResponse>` (`200`, `401`, `403`) |
| `CustomerController` | `GET` | `/api/v1/customers` | `authenticated` | `Pageable` (`size=10, sort=customerNumber DESC`) | `Page<CustomerResponse>` (`200`, `401`) |
| `CustomerController` | `GET` | `/api/v1/customers/{id}` | `authenticated` | Path `id` | `CustomerResponse` (`200`, `401`, `404`) |
| `CustomerController` | `POST` | `/api/v1/customers` | `authenticated` | `CustomerRequest` | `CustomerResponse` (`201`, `400`, `404`) |
| `CustomerController` | `PUT` | `/api/v1/customers/{id}` | `authenticated` | Path `id`, `CustomerRequest` | `CustomerResponse` (`200`, `400`, `404`) |
| `CustomerController` | `GET` | `/api/v1/customers/{id}/orders` | `authenticated` | Path `id` | `List<OrderResponse>` (`200`, `401`, `404`) |
| `ProductController` | `GET` | `/api/v1/products` | `authenticated` | `Pageable` (`size=10`) | `Page<ProductResponse>` (`200`, `401`) |
| `ProductController` | `GET` | `/api/v1/products/{id}` | `authenticated` | Path `id` | `ProductResponse` (`200`, `401`, `404`) |
| `ProductController` | `POST` | `/api/v1/products` | `@PreAuthorize("hasRole('ADMIN')")` | `ProductRequest` | `ProductResponse` (`201`, `400`, `401`, `403`) |
| `ProductController` | `PATCH` | `/api/v1/products/{id}` | `@PreAuthorize("hasRole('ADMIN')")` | Path `id`, `ProductPatchRequest` | `ProductResponse` (`200`, `400`, `401`, `403`, `404`) |
| `OrderController` | `GET` | `/api/v1/orders` | `authenticated` | `Pageable` (`size=10`) | `Page<OrderResponse>` (`200`, `401`) |
| `OrderController` | `GET` | `/api/v1/orders/{id}` | `authenticated` | Path `id` | `OrderResponse` (`200`, `401`, `404`) |
| `OrderController` | `POST` | `/api/v1/orders` | `authenticated` | `OrderCreateRequest` | `OrderResponse` (`201`, `400`, `401`, `404`) |
| `OrderController` | `PATCH` | `/api/v1/orders/{id}` | `@PreAuthorize("hasRole('ADMIN')")` | Path `id`, `OrderPatchRequest` | `OrderResponse` (`200`, `400`, `401`, `403`, `404`) |

---

## 9. Test Suite (`src/test/`)

### 9.1. Hạ tầng kiểm thử (`src/test/java/com/test/ktpm/`)

- **`BaseIntegrationTest.java`**: `@SpringBootTest`, `@ActiveProfiles("test")`, cấu hình `MockMvc` tích hợp `springSecurityFilterChain`, cung cấp `getBearerToken()`, `getUserToken()`, `getAdminToken()`.
- **`TestDataHelper.java`**: Component tạo dữ liệu test (`User`, `Product`, `Customer`, DTO requests) và `cleanDatabase()` xóa bảng theo đúng thứ tự khóa ngoại (`orderDetail` → `order` → `customer` → `product` → `user`).

### 9.2. Controller Integration Tests (`src/test/java/com/test/ktpm/Controllers/`)

| File Test | Số test case | Kịch bản kiểm thử chính |
| :--- | :--- | :--- |
| `AuthControllerTest.java` | 4 | Đăng ký thành công (`201`), trùng username (`400`), đăng nhập đúng (`200` + JWT), sai mật khẩu (`401`) |
| `UserControllerTest.java` | 3 | Admin lấy danh sách user (`200`), User thường bị chặn (`403`), chưa xác thực (`401`) |
| `CustomerControllerTest.java` | 4 | Phân trang danh sách (`200`), chi tiết theo ID (`200`), tạo mới có `userId` (`201`), cập nhật hồ sơ (`200`) |
| `ProductControllerTest.java` | 7 | Phân trang (`200`), chi tiết (`200`), Admin tạo SP (`201`), POST trùng tên cộng dồn `qty` & cập nhật `price` giữ nguyên ID, POST khác hoa/thường tạo SP mới, User thường tạo SP bị `403`, Admin `PATCH` (`200`) vs User `PATCH` (`403`) |
| `OrderControllerTest.java` | 6 | Tạo đơn trừ kho (`201`), vượt tồn kho (`400`), phân trang (`200`), chi tiết theo ID (`200`), Admin `PATCH` sang `SHIPPING` (`200`), User thường `PATCH` bị `403` |

### 9.3. Concurrency Tests (`src/test/java/com/test/ktpm/Concurrency/`)

| File Test | Kịch bản kiểm thử |
| :--- | :--- |
| `OversellingConcurrencyTest.java` | 10 luồng đồng thời mua cùng SP (tồn kho 10, mua 2/đơn) → đúng 5 đơn thành công, 5 thất bại, tồn kho về `0` |
| `DeadlockConcurrencyTest.java` | 10 luồng mua chéo `[A, B]` và `[B, A]` đồng thời → 0 lỗi/deadlock, 10/10 đơn thành công |
| `OptimisticLockingConcurrencyTest.java` | 2 phiên đọc cùng `Product` ở cùng `version`, phiên 1 lưu thành công, phiên 2 lưu với version cũ bị văng `ObjectOptimisticLockingFailureException` |

---

## 10. Quick File Index (Chỉ mục đầy đủ 71 file)

### 10.1. Cấu hình gốc & Build/Deploy (5 file)

| STT | Đường dẫn | Vai trò |
| :--- | :--- | :--- |
| 1 | `pom.xml` | Khai báo Maven, Spring Boot 4.1.1, dependencies & plugins (Surefire, JaCoCo) |
| 2 | `Dockerfile` | Multi-stage Docker build (Maven builder + Corretto 21 Alpine runtime) |
| 3 | `docker-compose.yml` | Khởi chạy MySQL 8.0 (`ktpm-db`) và ứng dụng (`ktpm-app`) |
| 4 | `.env.example` | Mẫu biến môi trường (`DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `SERVER_PORT`) |
| 5 | `.gitignore` | Quy tắc loại trừ file build, IDE, static, seed data khỏi Git |

### 10.2. Mã nguồn chính & Tài nguyên (`src/main/` — 55 file)

| STT | Đường dẫn | Tầng / Thành phần |
| :--- | :--- | :--- |
| 6 | `src/main/java/com/test/ktpm/KtpmApplication.java` | Entrypoint & OpenAPI BearerAuth |
| 7 | `src/main/java/com/test/ktpm/Controllers/AuthController.java` | Controller xác thực |
| 8 | `src/main/java/com/test/ktpm/Controllers/CustomerController.java` | Controller khách hàng |
| 9 | `src/main/java/com/test/ktpm/Controllers/OrderController.java` | Controller đơn hàng |
| 10 | `src/main/java/com/test/ktpm/Controllers/ProductController.java` | Controller sản phẩm |
| 11 | `src/main/java/com/test/ktpm/Controllers/UserController.java` | Controller tài khoản |
| 12 | `src/main/java/com/test/ktpm/Services/AuthService.java` | Service xác thực & đăng ký |
| 13 | `src/main/java/com/test/ktpm/Services/CustomerService.java` | Service khách hàng |
| 14 | `src/main/java/com/test/ktpm/Services/OrderService.java` | Service đơn hàng & lock ordering |
| 15 | `src/main/java/com/test/ktpm/Services/ProductService.java` | Service sản phẩm & tồn kho |
| 16 | `src/main/java/com/test/ktpm/Services/UserService.java` | Service người dùng |
| 17 | `src/main/java/com/test/ktpm/Repositories/CustomerRepository.java` | Repository khách hàng |
| 18 | `src/main/java/com/test/ktpm/Repositories/OrderDetailRepository.java` | Repository chi tiết đơn hàng |
| 19 | `src/main/java/com/test/ktpm/Repositories/OrderRepository.java` | Repository đơn hàng |
| 20 | `src/main/java/com/test/ktpm/Repositories/ProductRepository.java` | Repository sản phẩm & `PESSIMISTIC_WRITE` |
| 21 | `src/main/java/com/test/ktpm/Repositories/UserRepository.java` | Repository người dùng |
| 22 | `src/main/java/com/test/ktpm/Entity/Customer.java` | Entity `customers` |
| 23 | `src/main/java/com/test/ktpm/Entity/Order.java` | Entity `orders` (`@Version`) |
| 24 | `src/main/java/com/test/ktpm/Entity/OrderDetail.java` | Entity `order_details` |
| 25 | `src/main/java/com/test/ktpm/Entity/OrderDetailId.java` | Composite key `OrderDetailId` |
| 26 | `src/main/java/com/test/ktpm/Entity/OrderStatus.java` | Enum trạng thái đơn hàng |
| 27 | `src/main/java/com/test/ktpm/Entity/Product.java` | Entity `products` (`@Version`) |
| 28 | `src/main/java/com/test/ktpm/Entity/ProductStatus.java` | Enum trạng thái sản phẩm |
| 29 | `src/main/java/com/test/ktpm/Entity/User.java` | Entity `users` |
| 30 | `src/main/java/com/test/ktpm/Model/Request/CustomerRequest.java` | Request DTO khách hàng |
| 31 | `src/main/java/com/test/ktpm/Model/Request/LoginRequest.java` | Request DTO đăng nhập |
| 32 | `src/main/java/com/test/ktpm/Model/Request/OrderCreateRequest.java` | Request DTO tạo đơn hàng |
| 33 | `src/main/java/com/test/ktpm/Model/Request/OrderItemRequest.java` | Request DTO item trong đơn |
| 34 | `src/main/java/com/test/ktpm/Model/Request/OrderPatchRequest.java` | Request DTO cập nhật đơn |
| 35 | `src/main/java/com/test/ktpm/Model/Request/ProductPatchRequest.java` | Request DTO cập nhật sản phẩm |
| 36 | `src/main/java/com/test/ktpm/Model/Request/ProductRequest.java` | Request DTO tạo/nhập sản phẩm |
| 37 | `src/main/java/com/test/ktpm/Model/Request/RegisterRequest.java` | Request DTO đăng ký |
| 38 | `src/main/java/com/test/ktpm/Model/Response/AuthResponse.java` | Response DTO xác thực |
| 39 | `src/main/java/com/test/ktpm/Model/Response/CustomerResponse.java` | Response DTO khách hàng |
| 40 | `src/main/java/com/test/ktpm/Model/Response/OrderItemResponse.java` | Response DTO chi tiết item |
| 41 | `src/main/java/com/test/ktpm/Model/Response/OrderResponse.java` | Response DTO đơn hàng |
| 42 | `src/main/java/com/test/ktpm/Model/Response/ProductResponse.java` | Response DTO sản phẩm |
| 43 | `src/main/java/com/test/ktpm/Model/Response/UserResponse.java` | Response DTO người dùng |
| 44 | `src/main/java/com/test/ktpm/Mapper/CustomerMapper.java` | Mapper Customer |
| 45 | `src/main/java/com/test/ktpm/Mapper/OrderDetailMapper.java` | Mapper OrderDetail |
| 46 | `src/main/java/com/test/ktpm/Mapper/OrderMapper.java` | Mapper Order |
| 47 | `src/main/java/com/test/ktpm/Mapper/ProductMapper.java` | Mapper Product |
| 48 | `src/main/java/com/test/ktpm/Mapper/UserMapper.java` | Mapper User |
| 49 | `src/main/java/com/test/ktpm/Security/CustomUserDetails.java` | Security UserDetails adapter |
| 50 | `src/main/java/com/test/ktpm/Security/CustomUserDetailsService.java` | Security UserDetailsService |
| 51 | `src/main/java/com/test/ktpm/Security/JwtAuthenticationFilter.java` | Filter xác thực Bearer JWT |
| 52 | `src/main/java/com/test/ktpm/Security/JwtTokenProvider.java` | Tiện ích tạo/parse/validate JWT |
| 53 | `src/main/java/com/test/ktpm/Security/SecurityConfig.java` | Cấu hình Spring Security & RBAC |
| 54 | `src/main/java/com/test/ktpm/Exceptions/BadRequestException.java` | Exception 400 |
| 55 | `src/main/java/com/test/ktpm/Exceptions/ForbiddenException.java` | Exception 403 |
| 56 | `src/main/java/com/test/ktpm/Exceptions/GlobalExceptionHandler.java` | Bộ xử lý ngoại lệ toàn cục |
| 57 | `src/main/java/com/test/ktpm/Exceptions/ResourceNotFoundException.java` | Exception 404 |
| 58 | `src/main/resources/application.yaml` | Cấu hình Spring Boot, JPA, Flyway, JWT |
| 59 | `src/main/resources/db/migration/V1__create.sql` | Flyway V1 khởi tạo 7 bảng |
| 60 | `src/main/resources/db/migration/V2__add_version_to_products_and_orders.sql` | Flyway V2 thêm cột `version` |

### 10.3. Bộ kiểm thử & Cấu hình Test (`src/test/` — 11 file)

| STT | Đường dẫn | Vai trò |
| :--- | :--- | :--- |
| 61 | `src/test/java/com/test/ktpm/BaseIntegrationTest.java` | Lớp nền `@SpringBootTest` + `MockMvc` + JWT helper |
| 62 | `src/test/java/com/test/ktpm/TestDataHelper.java` | Helper tạo dữ liệu mẫu & dọn DB theo FK |
| 63 | `src/test/java/com/test/ktpm/Controllers/AuthControllerTest.java` | Integration test `AuthController` |
| 64 | `src/test/java/com/test/ktpm/Controllers/CustomerControllerTest.java` | Integration test `CustomerController` |
| 65 | `src/test/java/com/test/ktpm/Controllers/OrderControllerTest.java` | Integration test `OrderController` |
| 66 | `src/test/java/com/test/ktpm/Controllers/ProductControllerTest.java` | Integration test `ProductController` |
| 67 | `src/test/java/com/test/ktpm/Controllers/UserControllerTest.java` | Integration test `UserController` |
| 68 | `src/test/java/com/test/ktpm/Concurrency/DeadlockConcurrencyTest.java` | Test chống deadlock bằng lock ordering |
| 69 | `src/test/java/com/test/ktpm/Concurrency/OptimisticLockingConcurrencyTest.java` | Test `@Version` optimistic locking |
| 70 | `src/test/java/com/test/ktpm/Concurrency/OversellingConcurrencyTest.java` | Test chống overselling bằng `PESSIMISTIC_WRITE` |
| 71 | `src/test/resources/application-test.yaml` | Cấu hình profile `test` (H2 `MODE=MySQL`, Flyway off) |
