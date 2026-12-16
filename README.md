# ByteMe: Backend đặt đồ ăn cho nhà hàng

ByteMe là hệ thống REST API đặt món cho một cơ sở nhà hàng, hỗ trợ ăn tại chỗ (`DINE_IN`) và giao hàng tận nơi (`DELIVERY`). Dự án dùng Java 21, Spring Boot 3.5.16, Spring Cloud Gateway (`gatekeeper/`), MySQL 8.4, Redis 7, Spring Data JPA, Spring Security (JWT RS256), Micrometer và Spring Boot Actuator.

- Swagger UI: http://localhost:8080/swagger-ui/index.html
- Đặc tả OpenAPI 3.0: http://localhost:8080/openapi.yaml
- Tài liệu dự án và báo cáo thí nghiệm: [documents/](documents/)

## Mục lục

1. [Các cải tiến nhóm đã triển khai trong Phase 2](#1-các-cải-tiến-nhóm-đã-triển-khai-trong-phase-2)
2. [Các thí nghiệm hiệu năng và đối chứng (TN1-TN4)](#2-các-thí-nghiệm-hiệu-năng-và-đối-chứng-tn1-tn4)
3. [Kiến trúc và cấu trúc mã nguồn](#3-kiến-trúc-và-cấu-trúc-mã-nguồn)
4. [Cài đặt và khởi chạy](#4-cài-đặt-và-khởi-chạy)
5. [Danh sách API và quy trình đặt hàng](#5-danh-sách-api-và-quy-trình-đặt-hàng)
6. [Kiểm thử](#6-kiểm-thử)
7. [Tài liệu kỹ thuật](#7-tài-liệu-kỹ-thuật)

## 1. Các cải tiến nhóm đã triển khai trong Phase 2

Phase 2 xử lý bốn nhóm vấn đề về đồng thời, hiệu năng đọc, quá tải xác thực và bảo vệ biên.

### Kiểm soát đồng thời và phục hồi xung đột DB

Toàn bộ đường ghi trên giỏ hàng, đơn hàng và thực đơn dùng khóa bi quan `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) theo thứ tự cố định `User -> Cart -> Order -> Food` (khóa các món ăn theo `id` tăng dần trước khi chèn `order_items`). Việc trừ kho, lưu giá bán tại thời điểm đặt và xóa giỏ nằm trong một transaction; khi hủy đơn, hệ thống hoàn kho trong cùng transaction đó.

Với xung đột khóa tạm thời ở MySQL, `TransientRetryExecutor` đặt ngoài `@Transactional` thực hiện thử lại tối đa 3 lần với exponential backoff kèm full jitter và giới hạn retry budget 20%. Bộ thử lại chỉ áp dụng cho `PessimisticLockingFailureException`, bỏ qua lỗi nghiệp vụ `4xx`; tầng HTTP/Gatekeeper không thực hiện retry.

### Tách đường đọc thực đơn và Redis Cache-Aside

Đường đọc thực đơn tách sang `MenuQueryService` riêng khỏi `FoodService` và không mở `@Transactional` để các lượt trúng cache không mượn kết nối HikariCP. Redis Cache-Aside lưu tách hai phần: thông tin tĩnh của món (`MenuItemView`, TTL 60 giây cộng jitter tối đa 10 giây, đổi phiên bản khóa bằng `INCR`) và tồn kho (`stock`, TTL 3 giây).

Việc xóa hoặc đổi phiên bản cache chạy qua `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` cho hai sự kiện `MenuChangedEvent` và `StockChangedEvent`, tránh làm lệch cache khi transaction rollback. Khi Redis ngắt kết nối, adapter chuyển nhanh về đọc MySQL.

### Bảo vệ luồng xác thực trước bão BCrypt và spam

`BulkheadPasswordHasher` bọc quanh `BCryptPasswordHasher` bằng `Semaphore` không chặn (`AUTH_BCRYPT_MAX_CONCURRENT=8`). Khi đủ 8 luồng BCrypt đang chạy, yêu cầu mới nhận `503 AUTH_BUSY` kèm header `Retry-After` và `Cache-Control: no-store`.

Trong mỗi cửa sổ `60` giây, backend mặc định cho phép `15` lượt đăng ký/IP (`POST /api/auth/register`) và `60` lượt đăng nhập/IP, tối đa `5` lượt/email (`POST /api/auth/token`). Khi vượt ngưỡng, API trả `429 REGISTER_RATE_LIMITED` hoặc `429 LOGIN_RATE_LIMITED` kèm `Retry-After`. `LoginIpFilter` và `LoginRateLimiter` dùng chung bộ đếm trên Redis qua Lua script (`RedisRateLimitStore`) và chuyển sang bộ nhớ nội bộ khi thiếu Redis. `ClientIpResolver` chỉ tin header `X-Forwarded-For` khi có chữ ký HMAC-SHA256 hợp lệ từ cổng biên.

### Cổng API biên Gatekeeper và cô lập hạ tầng

Module Spring Cloud Gateway tại [gatekeeper/](gatekeeper) chạy trên mạng `public-net` (cổng `8080`), còn `byteme-backend`, `mysql` và `redis` nằm trong mạng nội bộ `internal-net`. Container Gatekeeper chỉ gắn khóa công khai `public.pem`, không chứa `private.pem` hay thông tin kết nối cơ sở dữ liệu.

Yêu cầu đi qua năm `GlobalFilter` theo thứ tự: dọn header giả mạo và gán `X-Correlation-Id`, chặn thân request quá `1 MB` kể cả `Transfer-Encoding: chunked` (`413`), giới hạn tần suất biên trên Redis (`429`), xác thực chữ ký JWT RS256 (`401`), và ký HMAC-SHA256 chuyển tiếp vào backend. Phía backend gắn `InternalGatewayFilter` chặn truy cập trực tiếp bỏ qua cổng (`403`). Kết quả quét bảo mật trên stack 4 container đạt `0` cảnh báo High/Medium trên OWASP ZAP (`PASS=119`, `FAIL-NEW=0`, `Low=1`) và đạt `72/72` tổ hợp RBAC cùng `4/4` kiểm tra chéo chủ sở hữu BOLA (chi tiết tại [documents/security-report.md](documents/security-report.md)).

## 2. Các thí nghiệm hiệu năng và đối chứng (TN1-TN4)

Bốn thí nghiệm được đo trên Kaggle CPU (`4 vCPU`, `30 GB RAM`) với MySQL `8.4.10`, Redis `7`, Java `21` và `k6 v0.54.0` (`dropped_iterations = 0` trên toàn bộ 14 vòng). Báo cáo chi tiết nằm tại [documents/baocaothinghiem.md](documents/baocaothinghiem.md) và bộ 84 file JSON kết quả nằm tại [phase2-benchmark/](phase2-benchmark/).

| Thí nghiệm | Quy mô tải | Kết quả cuối cùng (so với vòng nền) | Đánh đổi và giới hạn ghi nhận | Chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **TN1: Đồng thời và DB Retry** | 55 VUs, 9 endpoint ghi | Lệch tồn kho giảm từ `1,504` xuống `0`; lỗi `500` từ `13` xuống `0`; lỗi `409 DB_DEADLOCK` trả client giảm từ `1,219` xuống `0` (`13/13` deadlock nội bộ được retry DB phục hồi, `0` retry trên lỗi `4xx`). | `order_create` p95 đạt `663.4 ms` do xử lý `1,191` đơn thành công qua pool HikariCP 10 kết nối. | [TN1](documents/baocaothinghiem.md#3-tn1-đặt-hàng-đồng-thời-và-bảo-toàn-tồn-kho) |
| **TN2: Cache Redis và Logical CQRS** | 320 VUs, 200 món | Giảm `90.3%` lệnh `COMMIT`, `76.8%` lệnh `SELECT` và `81.3%` lượt mượn kết nối DB (`peak_pending = 0`); hit ratio metadata đạt `95.98%` (danh sách) và `96.30%` (chi tiết); `menu_read` đạt p95 `496.9 ms`, p99 `695.8 ms`. | p95 đọc thực đơn phía client gần ngang vòng nền (`496.9` so với `494.9 ms`) do chi phí tuần tự hóa JSON danh sách 200 món trên máy 4 vCPU. | [TN2](documents/baocaothinghiem.md#4-tn2-đọc-thực-đơn-qua-redis-và-tách-luồng-đọc-ghi) |
| **TN3: Bảo vệ xác thực** | 200 VUs, trộn đọc/đặt món và bão auth | Cả 3 vòng chạy trên nền DB có khóa (`0` lỗi `500`, `0` lệch kho, `0` rò `503` sang luồng thực đơn/đặt hàng). `foods_list` p95 giảm `55.9%` (`1,994.0 -> 879.8 ms`, p99 `3,081.8 -> 1,303.3 ms`), `order_create` p95 giảm `56.0%` (`2,122.9 -> 933.3 ms`), số đơn tạo tăng `116.6%` (`1,175 -> 2,545`). Ở `v2_ratelimit`, `93.41%` (`2,579/2,761`) yêu cầu của nhóm tấn công nhận `429`; `919` header `X-Forwarded-For` giả không được tính vào giới hạn theo IP. | Cả 3 vòng vẫn vượt ngưỡng p95 `500 ms` ở danh sách món. Ở `v2_ratelimit`, `3,842` lượt xác thực hợp lệ nhận `503 AUTH_BUSY` khi tải BCrypt dồn vào cùng lúc, và `1,318` lượt nhận `429`. Đăng ký vẫn tạo `1,158` tài khoản, gần bằng `base` (`1,264`). | [TN3](documents/baocaothinghiem.md#5-tn3-bảo-vệ-luồng-đặt-món-khi-xác-thực-quá-tải) |
| **TN4: Gatekeeper và đối chứng Phase 1** | 500 VUs, 15 endpoint kèm dò bypass | Đạt `411.7 req/s` (gấp `4.16` lần mốc Phase 1 `~99 req/s`), `0` lỗi `500`/`502`/`504`, `0` lệch kho (`4,726/4,726` đơn), chặn `100%` (`19,544/19,544`) tải rác tại biên (`backend/k6 = 0.7135`), chặn `3,371/3,371` truy cập trực tiếp backend (`403`), giảm `73%` đỉnh RAM backend; endpoint chậm nhất `cart_add` đạt p95 `1,773.7 ms` / p99 `2,529.9 ms` (Phase 1 là `8,560` / `10,020 ms`). | Ở 500 VUs, pool 10 kết nối DB vẫn đầy hàng đợi (`peak_pending = 190`) và luồng admin sửa món liên tục (`9.25` lần/giây) làm giảm tỷ lệ trúng cache thực đơn. | [TN4](documents/baocaothinghiem.md#6-tn4-kiểm-tra-hệ-thống-tích-hợp-qua-gatekeeper) |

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
└── documents/                # Báo cáo tổng hợp thí nghiệm, thiết kế CSDL và báo cáo bảo mật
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
| Báo cáo tổng hợp thí nghiệm Phase 2 | [documents/baocaothinghiem.md](documents/baocaothinghiem.md) | Tổng hợp kết quả, đánh đổi và kiểm chứng bổ sung cho TN1-TN4 (`14` vòng, `802.862` yêu cầu HTTP) |
| Hướng dẫn chạy benchmark | [phase2-benchmark/README.md](phase2-benchmark/README.md) | Quy trình chuẩn bị dataset, notebook Kaggle và cấu trúc 84 file JSON kết quả (`phase2-benchmark/results/`) |
| Báo cáo bảo mật | [documents/security-report.md](documents/security-report.md) | Kết quả quét OWASP ZAP và kiểm thử phân quyền BOLA ([ZAP](zap/phase2/zap-gatekeeper-api.md), [BOLA](zap/phase2/bola-edge-audit.json)) |
| Thiết kế CSDL | [documents/database-design.md](documents/database-design.md) | Schema 7 bảng MySQL, khóa ngoại, snapshot giá và múi giờ UTC |
