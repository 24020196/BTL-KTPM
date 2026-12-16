# ByteMe: Backend đặt đồ ăn cho nhà hàng

ByteMe là hệ thống REST API đặt món cho một cơ sở nhà hàng, hỗ trợ ăn tại chỗ (`DINE_IN`) và giao hàng tận nơi (`DELIVERY`). Dự án dùng Java 21, Spring Boot 3.5.16, Spring Cloud Gateway (`gatekeeper/`), MySQL 8.4, Redis 7, Spring Data JPA, Spring Security (JWT RS256), Micrometer và Spring Boot Actuator.

- Swagger UI: http://localhost:8080/swagger-ui/index.html
- Đặc tả OpenAPI 3.0: http://localhost:8080/openapi.yaml
- Tài liệu thiết kế và nhật ký làm việc: [docs/](docs/)

## 1. Các cải tiến nhóm đã triển khai trong Phase 2

Ở Phase 1, hệ thống chạy một tiến trình Spring Boot nối thẳng MySQL và bộc lộ bốn nhóm vấn đề khi tải tăng: bán vượt tồn kho kèm deadlock lúc nhiều người đặt cùng món, đường đọc thực đơn phụ thuộc hoàn toàn vào DB, bão đăng nhập/đăng ký bằng BCrypt kéo chậm các API khác, và cổng backend mở trực tiếp không có lớp lọc biên. Trong Phase 2, bốn thành viên chia theo bốn hướng xử lý và kiểm chứng trên cùng một mã nguồn.

### Kiểm soát đồng thời và phục hồi xung đột DB

Toàn bộ đường ghi trên giỏ hàng, đơn hàng và thực đơn được chuyển sang khóa bi quan `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) theo thứ tự cố định `User -> Cart -> Order -> Food` (khóa các món ăn theo `id` tăng dần trước khi chèn `order_items`). Việc trừ kho, lưu giá bán tại thời điểm đặt và xóa giỏ nằm chung trong một transaction; khi hủy đơn, hệ thống hoàn kho trong cùng transaction đó.

Với xung đột khóa tạm thời ở MySQL, nhóm cài `TransientRetryExecutor` đặt ngoài `@Transactional` (tối đa 3 lần thử, exponential backoff kèm full jitter, giới hạn retry budget 20%). Bộ thử lại chỉ chạy cho `PessimisticLockingFailureException`, bỏ qua lỗi nghiệp vụ `4xx`. Trong quá trình rà soát, nhóm đã gỡ cơ chế `Idempotency-Key` (bảng `idempotency_keys`) và tắt hoàn toàn HTTP retry tại Gatekeeper cũng như k6 để tránh tạo đơn trùng và khuếch đại tải.

### Tách đường đọc thực đơn và Redis Cache-Aside

Nhóm tách đường đọc sang `MenuQueryService` riêng khỏi `FoodService` và bỏ `@Transactional` khỏi luồng đọc để các lượt trúng cache không mượn kết nối HikariCP. Redis Cache-Aside lưu tách hai phần: thông tin tĩnh của món (`MenuItemView`, TTL 60 giây cộng jitter tối đa 10 giây, đổi phiên bản khóa bằng `INCR`) và tồn kho (`stock`, TTL 3 giây).

Việc xóa hoặc đổi phiên bản cache chạy qua `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` cho hai sự kiện `MenuChangedEvent` và `StockChangedEvent`, nên transaction rollback không làm lệch cache. Khi Redis ngắt kết nối, adapter chuyển nhanh về đọc MySQL. Nhóm cũng thêm các composite index trong `02_p2_menu_query_indexes.sql`; đo `EXPLAIN ANALYZE` cho thấy index hàng đợi đơn hàng cải thiện truy vấn lọc đơn chờ xử lý, còn hai index thực đơn ít tạo khác biệt trên tập món nhỏ.

### Bảo vệ luồng xác thực trước bão BCrypt và spam

Để các yêu cầu đăng nhập và đăng ký không chiếm hết CPU của luồng xem thực đơn và đặt hàng, `BulkheadPasswordHasher` bọc quanh `BCryptPasswordHasher` bằng `Semaphore` không chặn (`AUTH_BCRYPT_MAX_CONCURRENT=8`). Khi đủ 8 luồng BCrypt đang chạy, yêu cầu mới nhận ngay `503 AUTH_BUSY` kèm header `Retry-After` và `Cache-Control: no-store`.

Song song đó, `LoginIpFilter` và `LoginRateLimiter` được mở rộng sang cả `POST /api/auth/register` (`30` lượt/IP, trả `429 REGISTER_RATE_LIMITED`) bên cạnh `POST /api/auth/token` (`100` lượt/IP, `10` lượt/email), dùng chung quota trên Redis qua Lua script (`RedisRateLimitStore`) và tự lùi về bộ nhớ nội bộ khi thiếu Redis. `ClientIpResolver` chỉ tin header `X-Forwarded-For` khi đi kèm chữ ký HMAC-SHA256 hợp lệ từ cổng biên, tránh bị qua mặt bằng header giả.

Nhóm từng thử nghiệm thêm `LoadSheddingFilter` (giới hạn 16 yêu cầu auth đồng thời ở tầng filter), nhưng kết quả đo thực tế cho thấy trên ByteMe chỉ có BCrypt là tác vụ nặng CPU và đã bị chặn bởi Bulkhead cùng Rate Limit trước đó (`rejected = 0`). Nhóm đã gỡ `LoadSheddingFilter` khỏi `src/` để mã nguồn gọn và khớp với cấu hình đo.

### Cổng API biên Gatekeeper và cô lập hạ tầng

Nhóm tách một module Spring Cloud Gateway riêng tại [gatekeeper/](gatekeeper) chạy trên mạng `public-net` (cổng `8080`), còn `byteme-backend`, `mysql` và `redis` nằm hoàn toàn trong mạng nội bộ `internal-net`. Container Gatekeeper chỉ được gắn khóa công khai `public.pem`, không có `private.pem` hay biến kết nối cơ sở dữ liệu.

Mọi yêu cầu đi qua năm `GlobalFilter` theo thứ tự: dọn header giả mạo và gán `X-Correlation-Id`, chặn thân request quá `1 MB` kể cả `Transfer-Encoding: chunked` (`413`), giới hạn tần suất biên trên Redis (`429`), xác thực chữ ký JWT RS256 ngay tại biên (`401`), rồi ký HMAC-SHA256 chuyển tiếp vào backend. Phía backend gắn `InternalGatewayFilter` để chặn truy cập trực tiếp bỏ qua cổng (`403`). Trên stack 4 container Docker, nhóm chạy lại quét bảo mật OWASP ZAP (`PASS=119`, `FAIL-NEW=0`, `High=0`, `Medium=0`, `Low=1`) và bộ kiểm thử phân quyền BOLA/RBAC (`72/72` tổ hợp và `4/4` trường hợp chéo chủ sở hữu đều đạt, chi tiết tại [docs/security-report.md](docs/security-report.md)).

## 2. Các thí nghiệm hiệu năng và đối chứng (TN1-TN4)

Toàn bộ bốn thí nghiệm được chạy trên Kaggle CPU (`4 vCPU`, `30 GB RAM`) với MySQL `8.4.10`, Redis `7`, Java `21` và `k6 v0.54.0`. Mỗi vòng đo dựng từ một file `.jar` tách biệt để cô lập đúng một thay đổi kiến trúc, tắt HTTP retry ở k6 và Gatekeeper, xuất đủ 6 file JSON số liệu thô mỗi vòng (`dropped_iterations = 0` trên mọi vòng). Thư mục kết quả và kịch bản nằm tại [phase2-benchmark/](phase2-benchmark/) và [docs/ThiNghiem/](docs/ThiNghiem/).

| Thí nghiệm | Các vòng đối chứng | Tải k6 (3 phút) | Kết quả đo chính | Đánh đổi và giới hạn ghi nhận | Báo cáo |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **TN1: Đồng thời và DB Retry** | `base` -> `v1_lock` -> `v2_order` -> `v3_retry` (24 JSON) | 55 VUs, 9 endpoint ghi | Lệch tồn kho giảm từ `1,504` xuống `0`; lỗi `500` từ `13` xuống `0`; `409 DB_DEADLOCK` trả client giảm `1,219 -> 296 -> 10 -> 0` (`13/13` deadlock lúc tăng tải được retry DB tự phục hồi, `0` retry nhầm trên `6,998` lỗi `4xx`). | `order_create` p95 ở `v3_retry` là `663.4 ms` (cao hơn `v1_lock` `270.9 ms`) vì hệ thống xử lý thành công gấp gần 4 lần số đơn (`1,191` so với `312`) qua pool HikariCP 10 kết nối. | [TN1](phase2-benchmark/results/tn1/nghiemthu.md) |
| **TN2: Cache Redis và Logical CQRS** | `base` -> `v1_cache` -> `v2_cqrs` (18 JSON) | 320 VUs, 200 món | Đặt cache trong `@Transactional` (`v1_cache`) vẫn mượn pool DB mỗi request (`63,173` lần). Bỏ `@Transactional` ở `v2_cqrs` giảm `Com_commit` `90.3%`, `Com_select` `76.8%`, lượt mượn pool `81.3%` (`54,349` request không chạm DB, `peak_pending = 0`), hit ratio metadata `95.98%` / `96.30%`, `menu_read` p95 `496.9 ms` / p99 `695.8 ms`. Ngắt Redis 15 giây vẫn trả `7,208/7,208` `200 OK`. | Độ trễ p95 đọc thực đơn phía client gần ngang `base` (`496.9` so với `494.9 ms`) do chi phí tuần tự hóa và giải mã JSON danh sách 200 món trên cùng máy 4 vCPU. | [TN2](phase2-benchmark/results/tn2/nghiemthu.md) |
| **TN3: Bảo vệ xác thực** | `base` -> `v1_bulkhead` -> `v2_ratelimit` (18 JSON) | 200 VUs, trộn đọc/đặt món và bão auth | Cả 3 vòng chạy trên cùng nền DB có khóa (`0` lỗi `500`, `0` lệch kho). Bật `4.1` Bulkhead kéo `foods_list` p95 từ `519.0` xuống `366.0 ms` (`-29.5%`, `107` lần `503 AUTH_BUSY`, `0` rò sang menu/đơn). Bật thêm `4.2` Rate Limit kéo `foods_list` p95 xuống `259.9 ms` (`-49.9%`, p99 `423.8 ms`), `order_create` p95 giảm `46.4%`, tài khoản rác `/register` giảm `99.4%` (`2,692 -> 16`), tổng request tăng `35.2%` (`63,813 -> 86,261`). `7,264` header `X-Forwarded-For` giả chỉ tạo `2` khóa IP Redis (`0` khóa thiếu TTL). | Kịch bản bắn từ một IP loopback (`127.0.0.1`) nên `99.4%` request auth ở `v2_ratelimit` bị chặn `429`; người dùng thật dùng chung IP NAT với nguồn spam sẽ chịu ảnh hưởng nếu chỉ giới hạn theo IP. | [TN3](phase2-benchmark/results/tn3/nghiemthu.md) |
| **TN4: Gatekeeper và đối chứng Phase 1** | `base` -> `v1_gateway` -> `v2_filters` -> `v3_parity` (24 JSON) | 500 VUs, 15 endpoint kèm dò bypass | `v1_gateway` không có filter làm lộ `24` lỗi `504` và lệch DB. Bật 5 filter (`v2_filters`) cắt `100%` tải rác tại biên (`21,231` request), giảm `73%` đỉnh RAM backend (`2,273 -> 614 MB`) và chặn toàn bộ mũi dò `:8081` bằng `403`. Bản hợp nhất `v3_parity` đạt `411.7 req/s` (gấp `4.16` lần Baseline Phase 1 `~99 req/s`), `0` lỗi `500`/`502`/`504`, `0` lệch kho (`4,726/4,726` đơn), `19,544/19,544` tải rác cắt tại biên (`backend/k6 = 0.7135`), endpoint chậm nhất `cart_add` p95 `1,773.7 ms` / p99 `2,529.9 ms` (Phase 1 là `8,560` / `10,020 ms`). | Ở mức 500 VUs, pool 10 kết nối DB vẫn đầy hàng đợi (`peak_pending = 190`) và luồng admin sửa món liên tục (`9.25` lần/giây) làm mất hiệu lực cache thực đơn thường xuyên. | [TN4](phase2-benchmark/results/tn4/nghiemthu.md) |

## 3. Kiến trúc và cấu trúc mã nguồn

Backend tổ chức theo phân tầng kỹ thuật `controller -> service -> repository`, kèm module cổng biên độc lập `gatekeeper/`. Tầng `service` không import thư viện web (`org.springframework.web`, `jakarta.servlet`), ORM/JDBC (`org.springframework.data`, `jakarta.persistence`, `java.sql`) hay Redis client (`io.lettuce`, `redis.clients`); ranh giới này được kiểm tra tự động bằng 5 luật ArchUnit trong [ArchitectureTest.java](src/test/java/org/example/ArchitectureTest.java).

```text
├── src/main/java/org/example/
│   ├── controller/           # AuthController, AuthErrors, AuthJsonAdvice, FoodController, CartController, OrderController
│   ├── service/              # RegisterService, LoginService, FoodService, MenuQueryService, CartService, OrderService, Ports
│   ├── repository/           # AccountRepository, MySqlAccountRepository, User/Category/Food/Cart/OrderRepository
│   ├── entity/               # User, Category, Food, Cart, CartItem, Order, OrderItem, enums
│   ├── dto/
│   │   ├── request/          # 7 HTTP Request DTO
│   │   ├── response/         # 8 HTTP Response DTO
│   │   └── ...               # 7 DTO nội bộ (AccessToken, AccountCredential, LoginCommand, LoginResult, MenuItemView, NewCustomer, RegisterCommand)
│   ├── config/               # SecurityConfiguration
│   ├── platform/             # cache/, config/, resilience/, security/
│   ├── common/               # BusinessException, GlobalErrors, CurrentUser, ApiError
│   └── shared/api/           # AuthenticatedUser, Role, ErrorCodes, RedisKeys, Events, ServiceUnavailableException
├── gatekeeper/               # Spring Cloud Gateway (filters/, ratelimit/, security/, config/)
├── phase2-benchmark/         # Dataset, k6 scripts, Kaggle notebook và 84 file JSON kết quả TN1-TN4
└── docs/                     # Đặc tả thiết kế, thí nghiệm, báo cáo bảo mật và log phân vùng TV1-TV4
```

## 4. Cài đặt và khởi chạy

### Yêu cầu môi trường

- Java 21 trở lên
- Docker và Docker Compose
- Python 3 (cài `cryptography==50.0.2` để sinh cặp khóa RSA cho JWT)

### Bước 1: Sinh cặp khóa RSA cho JWT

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

Cách 1 dùng Docker Compose với 4 container cô lập mạng (`mysql`, `redis`, `byteme-backend` trong `internal-net` và `byteme-gatekeeper` mở `127.0.0.1:8080`, chỉ gắn `public.pem`):

```sh
# Tạo bản sao khóa phân quyền cho Docker (.local/docker-keys/)
python scripts/prepare-docker-keys.py

# Khởi chạy 4 container và chờ trạng thái healthy
docker compose up --build -d --wait

# Nạp dữ liệu mẫu vào MySQL (chạy một lần)
docker compose exec mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" < /opt/byteme/seed.sql'
```

Cách 2 chạy trực tiếp trên máy host với cấu hình mặc định trong `application.yml` (tắt Redis cache, Redis rate-limit và xác thực chữ ký nội bộ để kết nối thẳng MySQL 8.4 trên cổng `3306`; vì `compose.yaml` không mở cổng `3306` ra host, cần dùng MySQL local hoặc map tạm cổng khi phát triển):

```sh
# Linux / macOS:
DB_URL=jdbc:mysql://localhost:3306/starter DB_USERNAME=starter DB_PASSWORD=local-development-only ./mvnw spring-boot:run
```

```powershell
# Windows (PowerShell):
$env:DB_URL="jdbc:mysql://localhost:3306/starter"; $env:DB_USERNAME="starter"; $env:DB_PASSWORD="local-development-only"; .\mvnw.cmd spring-boot:run
```

### Bước 3: Tài khoản mẫu

Sau khi nạp [seed.sql](src/main/resources/db/seed.sql), hệ thống có sẵn các tài khoản dùng chung mật khẩu `ByteMeDemo!2026`:

- `ADMIN`: `admin@byteme.example` (quản lý thực đơn và xem `/actuator/metrics/**`)
- `EMPLOYEE`: `huong.employee@byteme.example`, `nam.employee@byteme.example` (xác nhận và xử lý đơn)
- `CUSTOMER`: `an.customer@byteme.example`, `binh.customer@byteme.example`, `chi.customer@byteme.example` (giỏ hàng và đặt món)

Sinh nhanh token JWT cục bộ để thử phân quyền:

```sh
bash scripts/issue-local-tokens.sh
```

## 5. Danh sách API và quy trình đặt hàng

### 18 Use Cases

| UC | Method | Endpoint | Quyền hạn | Mô tả |
| :--- | :--- | :--- | :--- | :--- |
| UC01 | POST | `/api/auth/register` | Public | Đăng ký tài khoản khách hàng |
| UC02 | POST | `/api/auth/token` | Public | Đăng nhập và nhận accessToken JWT |
| UC03 | GET | `/api/foods?categoryId=` | Public | Xem danh sách món đang bán |
| UC04 | GET | `/api/foods/{id}` | Public | Xem chi tiết một món ăn |
| UC05 | GET | `/api/foods/search?q=&categoryId=` | Public | Tìm kiếm món ăn theo từ khóa và danh mục |
| UC06 | POST | `/api/foods` | ADMIN | Thêm món mới vào thực đơn |
| UC07 | PUT | `/api/foods/{id}` | ADMIN | Cập nhật thông tin món, giá bán và tồn kho |
| UC08 | DELETE | `/api/foods/{id}` | ADMIN | Ngừng kinh doanh món (soft delete) |
| UC09 | GET | `/api/cart` | CUSTOMER | Xem giỏ hàng hiện tại |
| UC10 | POST | `/api/cart/items` | CUSTOMER | Thêm món vào giỏ hàng |
| UC11 | PUT | `/api/cart/items/{cartItemId}` | CUSTOMER | Cập nhật số lượng món trong giỏ |
| UC12 | DELETE | `/api/cart/items/{cartItemId}` | CUSTOMER | Xóa món khỏi giỏ hàng |
| UC13 | POST | `/api/orders` | CUSTOMER | Tạo đơn hàng từ giỏ hàng hiện tại |
| UC14 | GET | `/api/orders/{orderId}` | CUSTOMER / EMPLOYEE | Xem chi tiết đơn (khách chỉ xem đơn của mình) |
| UC15 | DELETE | `/api/orders/{orderId}` | CUSTOMER | Khách hủy đơn ở trạng thái `PENDING` |
| UC16 | POST | `/api/orders/{orderId}/confirm` | EMPLOYEE | Xác nhận tiếp nhận đơn hàng |
| UC17 | PUT | `/api/orders/{orderId}/status` | EMPLOYEE | Cập nhật trạng thái đơn |
| UC18 | GET | `/api/orders?status=&orderType=&page=&size=` | EMPLOYEE | Tra cứu danh sách đơn có phân trang |

### Tạo đơn hàng (`POST /api/orders`)

Client không gửi danh sách món hay đơn giá; backend đọc trực tiếp từ giỏ hàng hiện tại và tự tính tổng tiền.

Đơn ăn tại chỗ (`DINE_IN`, chấp nhận `CASH` hoặc `BANK_TRANSFER`):

```json
{
  "orderType": "DINE_IN",
  "tableNumber": "B05",
  "paymentMethod": "CASH",
  "note": "Ít cay"
}
```

Đơn giao hàng (`DELIVERY`, chấp nhận `COD` hoặc `BANK_TRANSFER`):

```json
{
  "orderType": "DELIVERY",
  "recipientName": "Nguyễn Văn A",
  "shippingPhone": "0900000004",
  "shippingAddress": "123 Đường ABC, Phường 1, Quận 1",
  "paymentMethod": "COD"
}
```

### Vòng đời trạng thái đơn

```text
[PENDING] ──► [CONFIRMED] ──► [PROCESSING] ──(DINE_IN)──────────► [COMPLETED]
    │              │                │
    │              │                └──(DELIVERY)──► [SHIPPING] ──► [COMPLETED]
    │              │                                     │
    └──────────────┴─────────────────────────────────────┴──────► [CANCELLED]
```

Khách hàng chỉ được hủy đơn khi ở `PENDING`. Nhân viên có thể hủy đơn ở `PENDING`, `CONFIRMED` hoặc `PROCESSING`. Khi đơn chuyển sang `CANCELLED`, hệ thống tự hoàn tồn kho trong cùng transaction.

## 6. Kiểm thử

Bộ kiểm thử hiện gồm 168 bài test ở backend (unit, MockMvc, ArchUnit và integration trên Testcontainers MySQL 8.4 / Redis 7) và 7 bài test ở module `gatekeeper/`.

Chạy unit, web và 5 luật ArchUnit của backend không cần Docker:

```sh
./mvnw test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest"
```

Chạy toàn bộ 168 bài test backend (cần Docker daemon cho Testcontainers):

```sh
./mvnw test
```

Chạy kiểm thử module Gatekeeper:

```sh
# Không cần Docker:
./mvnw -f gatekeeper/pom.xml test -Dtest="!*IntegrationTest"

# Toàn bộ 7 bài test (cần Docker):
./mvnw -f gatekeeper/pom.xml test
```

Chạy kịch bản black-box qua API thật:

```sh
python -X utf8 scripts/test-endpoints.py
```

## 7. Tài liệu kỹ thuật

| Tài liệu | Đường dẫn | Nội dung |
| :--- | :--- | :--- |
| Kế hoạch Phase 2 | [docs/phase2-improvements.md](docs/phase2-improvements.md) | Thiết kế tổng thể Phase 2 và phân công 4 thành viên |
| Đặc tả thí nghiệm TN1-TN4 | [docs/ThiNghiem/phase2-benchmark-metrics-report.md](docs/ThiNghiem/phase2-benchmark-metrics-report.md) | Ma trận thông số, tiêu chí nghiệm thu và liên kết 4 đặc tả chi tiết |
| Quy trình đo và chuẩn lỗi | [docs/ThiNghiem/note.md](docs/ThiNghiem/note.md), [docs/ThiNghiem/exception.md](docs/ThiNghiem/exception.md) | Quy ước đo lặp Phase 1 -> Phase 2 (`P95 = 8.56 s`, `~99 req/s`) và bảng mã lỗi RFC 9110 |
| Báo cáo bảo mật | [docs/security-report.md](docs/security-report.md) | Kết quả quét OWASP ZAP và kiểm thử phân quyền BOLA |
| Nghiên cứu Design Patterns | [docs/design-pattern-research.md](docs/design-pattern-research.md) | Phân tích lý thuyết và lựa chọn mẫu thiết kế cho Phase 2 |
| Kiến trúc hệ thống | [docs/architecture-single-restaurant.md](docs/architecture-single-restaurant.md) | Phân tầng, biểu đồ tuần tự tạo/hủy đơn và quy tắc transaction |
| Thiết kế CSDL | [docs/database-design.md](docs/database-design.md) | Schema 7 bảng MySQL, khóa ngoại, snapshot giá và múi giờ UTC |
| Khảo sát EXPLAIN ANALYZE | [docs/phase2-explain.md](docs/phase2-explain.md) | Đo hiệu quả index thực đơn và đơn hàng trên MySQL 8.4 |
| Bản đồ mã nguồn | [docs/logs/codebase-log.md](docs/logs/codebase-log.md) | Mốc nền hệ thống và delta của các thành viên |
| Tiến độ công việc | [docs/logs/workload-checklist.md](docs/logs/workload-checklist.md) | Checklist các hạng mục Phase 2 và bằng chứng kiểm chứng |
