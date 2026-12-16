# Mô tả Kịch bản Thí nghiệm TN3 — Quy trình Lặp 4 Vòng (`Base → +4.1 → +4.2 → +4.3`)

> [← Quay lại README chính](../../README.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Chuẩn Exception RFC 9110 (`exception.md`)](./exception.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Changelog TV3](../logs/tv3/changelog.md)

**Bản chất thí nghiệm:** TN3 thực hiện **quy trình lặp 4 vòng (`1 vòng = 1 file .jar`)** trên **cùng 1 bộ kịch bản, cùng dữ liệu đầu vào (`tn3-seed.sql`) và cùng tập 6 endpoint bị tác động** bởi mục `4.1`–`4.3`: chạy test → đọc tín hiệu HTTP chuẩn **RFC 9110** (`(status, body.code)`) & Micrometer/CPU → chẩn đoán nút thắt BCrypt/spam → áp dụng đúng 1 mục cải tiến → chạy lại để thấy điểm nghẽn đặc trưng của vòng trước biến mất và quan sát lớp bảo vệ mới.

```mermaid
flowchart LR
    V0["Vòng 0: base\n(BCrypt không trần, /register thả nổi)"] -->|"Chạy TN3: CPU 100%,\nGET /api/foods trượt p99,\nlộ 503 DB_POOL_EXHAUSTED / spam users"| V1["Vòng 1: v1_bulkhead (+4.1)\n(BulkheadPasswordHasher Semaphore 8)"]
    V1 -->|"Chạy lại: auth.bcrypt.active <= 8,\ncắt 503 AUTH_BUSY, nhưng spam /register\nvà lặp IP/email vẫn chiếm permit"| V2["Vòng 2: v2_ratelimit (+4.2)\n(Rate Limit Redis + /register + HMAC IP)"]
    V2 -->|"Chạy lại: chặn 429 sớm (kể cả XFF giả),\nnhưng burst phân tán vẫn ăn Tomcat threads\nvà đụng Bulkhead tầng trong"| V3["Vòng 3: v3_shedding (+4.3)\n(LoadSheddingFilter Semaphore 16)"]
    V3 -->|"Chạy lại: auth <= 16/200 threads,\n503 AUTH_BUSY chỉ ở /api/auth/*,\nGET /api/foods p95<500ms, p99<1200ms"| DONE["Chốt kết quả 4.1 → 4.3"]
```

---

## 1. Bộ Kịch bản TN3 Cố định (Dùng chung cho cả 4 Vòng)

### 1.1. Toàn bộ 6/6 Endpoint bị ảnh hưởng bởi `4.1` → `4.3`

| # | Endpoint | Role | Cơ chế `4.1`–`4.3` tác động |
| :-: | :--- | :---: | :--- |
| 1 | `POST /api/auth/token` ([AuthController](../../src/main/java/org/example/controller/AuthController.java)) | `PUBLIC` | `LoadSheddingFilter(16)` → `LoginIpFilter` (`100/900s`) → `email` (`10/900s`) → `BulkheadPasswordHasher(8)` (cả `dummyHash`) |
| 2 | `POST /api/auth/register` ([AuthController](../../src/main/java/org/example/controller/AuthController.java)) | `PUBLIC` | `LoadSheddingFilter(16)` → `LoginIpFilter` (`registerIp 30/900s`) → `BulkheadPasswordHasher(8)` (`passwords.hash`) |
| 3 | `GET /api/foods` (kèm `?categoryId=`) ([FoodController](../../src/main/java/org/example/controller/FoodController.java)) | `PUBLIC` | Thuộc `protectedApi` (`shouldNotFilter=true`): chứng minh không bị lây chậm, **`0` lần nhận `503`/`429`** |
| 4 | `GET /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java)) | `PUBLIC` | Luồng chi tiết món cô lập hoàn toàn khỏi bão đăng nhập/đăng ký, **`0` lần nhận `503`/`429`** |
| 5 | `POST /api/orders` *(kèm bước `POST /api/cart/items` nạp giỏ)* ([OrderController](../../src/main/java/org/example/controller/OrderController.java)) | `CUSTOMER` | Luồng đặt hàng ghi DB xác nhận Tomcat thread & HikariCP không bị bão auth chiếm hết |
| 6 | `GET /actuator/metrics/{name}` ([SecurityConfiguration](../../src/main/java/org/example/config/SecurityConfiguration.java)) | `ADMIN` | Quan sát `auth.bcrypt.*`, `auth.rate_limit.429`, `auth.load_shedding.*` (`ADMIN` đọc `200`, `CUSTOMER` nhận `403 FORBIDDEN`) |

### 1.2. Dữ liệu Khởi đầu, Áp lực Tải & 1 Luồng Thống nhất (Pure Raw-Metrics)

- **Bộ thu thập & Seed tách riêng:**
  - Seed kiểm thử idempotent cho MySQL `8.4`: [tn3-seed.sql](../../phase2-benchmark/seeds/tn3-seed.sql) (`1 ADMIN`, `2 EMPLOYEE`, `15 CUSTOMER` nền cho luồng đặt đơn & kiểm tra `403` metrics, `20 CUSTOMER` chuyên dụng login `tn3.login01..20@byteme.example`, `6` món `ACTIVE` tồn kho `50,000`/món để tránh nhiễu hết kho `409 INSUFFICIENT_STOCK`, giỏ/đơn rỗng).
  - Kịch bản & orchestrator mỏng tái sử dụng `scripts/common/`: [k6_tn3.js](../../phase2-benchmark/dataset/scripts/tn3/k6_tn3.js) & [runner_tn3.py](../../phase2-benchmark/dataset/scripts/tn3/runner_tn3.py).
- **Dữ liệu khởi đầu trước mỗi vòng:** Reset DB từ [schema.sql](../../src/main/resources/db/schema.sql) + [tn3-seed.sql](../../phase2-benchmark/seeds/tn3-seed.sql), xóa sạch Redis; pre-authenticate `ADMIN` và pool `CUSTOMER` nền ra file token tạm `0600` (tự xóa trong `finally`), sau đó **xóa sạch `byteme:rl:*`** trong Redis để bước setup không tiêu hao quota vòng đo.
- **Cô lập cấu hình SUT giữa các thí nghiệm:**
  - Gọi trực tiếp Backend `http://127.0.0.1:8080` (`0` HTTP retry ở k6, không đặt `options.thresholds` — chế độ **Pure Raw-Metrics Collection**).
  - Đặt `BYTEME_CACHE_ENABLED=false` để cô lập hoàn toàn hiệu quả `4.1`–`4.3`, không trộn hiệu ứng Cache-Aside của TN2.
  - Từ vòng `v2_ratelimit` trở đi bật `BYTEME_RATE_LIMIT_REDIS_ENABLED=true`.
  - **4 vòng benchmark chính chạy thuần đồng nhất (không dừng Redis giữa chừng)** để bảo toàn độ chính xác `p95`/`p99`; kiểm chứng fallback `InMemoryRateLimitStore` khi Redis tắt chạy qua bài kiểm tra tách biệt (cờ `--verify-redis-fallback` trong `runner_tn3.py` và `RedisRateLimitIntegrationTest`).
- **Áp lực tải (`k6_tn3.js`):**
  - `full`: Closed model `ramping-vus` 3 phút (`startVUs: 20` → `45s` lên `80 VUs` → `1m30s` lên `200 VUs` → `45s` hạ `0 VUs`, bắt buộc `dropped_iterations == 0`, theo dõi CPU `%usr` vs `%iowait`).
  - `smoke`: `constant-vus` (`5 VUs`, `25s`) xác minh hợp đồng cả `6/6` endpoint + `cart_add` đều có `count > 0`.
- **1 luồng hành vi liên hoàn cho mọi VU:**
  1. **Đọc thực đơn nền (~60% lượt):** Gọi `GET /api/foods`, `GET /api/foods?categoryId=1`, `GET /api/foods/{id}` để đo xem bão auth có kéo trượt `p95`/`p99`/`p99.9` (không dùng `avg`) hay không.
  2. **Đặt đơn nền (~10% lượt):** Nạp `POST /api/cart/items` và gọi `POST /api/orders` xác nhận đường ghi không bị nghẽn servlet thread.
  3. **Bão đăng nhập (`POST /api/auth/token`, ~20% lượt):** Trộn login đúng (`200`), sai mật khẩu (`401 INVALID_CREDENTIALS`), **email không tồn tại** (kích hoạt `dummyHash` BCrypt → `401`), lặp `> 10` lượt cùng email (`tn3.login01..03`) và gửi header **`X-Forwarded-For` giả mạo** (không kèm chữ ký HMAC) để kiểm chứng `ClientIpResolver`.
  4. **Bão đăng ký (`POST /api/auth/register`, ~10% lượt):** Tạo tài khoản mới vượt trần `30` lượt/IP (kèm giả `X-Forwarded-For`), xen kẽ trùng email (`409 ACCOUNT_CONFLICT`) và lệch `confirmPassword` (`400 PASSWORD_MISMATCH`), kèm kiểm tra định kỳ `GET /actuator/metrics/{name}` bằng JWT `ADMIN` (`200`) và `CUSTOMER` (`403 FORBIDDEN`).

### 1.3. Quy ước Mã HTTP Chuẩn RFC 9110 Đồng bộ với `exception.md` & Mã nguồn Thật

Tuân thủ [exception.md](./exception.md) (không dùng `504` ở origin Backend, không tự chế mã ngoài RFC 9110 như `423` hay `500 AUTH_QUEUE_OVERFLOW`; tách lớp phòng vệ `Bulkhead` vs `Load Shedding` qua Micrometer `auth.bcrypt.rejected.503` và `auth.load_shedding.rejected.503`):

| Nhóm kết quả | HTTP Status | JSON `code` & Header bắt buộc | Nguồn sinh thực tế & Dấu hiệu qua 4 vòng |
| :--- | :---: | :--- | :--- |
| **Thành công (cả 4 vòng)** | **`200` / `201`** | `200` (login/foods/cart/metrics `ADMIN`), `201` (register/order) | `GET /api/foods` giữ `p95 < 500ms`, `p99 < 1.200ms` ở `v3_shedding` |
| **Từ chối nghiệp vụ / auth hợp lệ (cả 4 vòng)** | **`400` / `401` / `403` / `409`** | `400 PASSWORD_MISMATCH`; `401 INVALID_CREDENTIALS`; `403 FORBIDDEN` (non-`ADMIN` đọc metrics); `409 ACCOUNT_CONFLICT` | Không bị tính nhầm thành lỗi quá tải kỹ thuật |
| **Van bảo vệ Rate Limit (`+4.2`, `+4.3`)** | **`429`** | `LOGIN_RATE_LIMITED` (`10/email`, `100/ip`), `REGISTER_RATE_LIMITED` (`30/ip`) — bắt buộc kèm `Retry-After` & `Cache-Control: no-store` | `base`/`v1`: `/register` không chặn (`REGISTER_RATE_LIMITED == 0`); `v2`/`v3`: chặn sớm cả spam & `X-Forwarded-For` giả, đo bằng `auth.rate_limit.429{route,dimension}` |
| **Van bảo vệ quá tải Auth (`+4.1`..`+4.3`)** | **`503`** | **`AUTH_BUSY`** — bắt buộc kèm `Retry-After: 2` & `Cache-Control: no-store` ([AuthErrors](../../src/main/java/org/example/controller/AuthErrors.java), [LoadSheddingFilter](../../src/main/java/org/example/platform/web/LoadSheddingFilter.java)) | **Chỉ được xuất hiện trên `/api/auth/*` (`0` lần trên `/api/foods` & `/api/orders`)**. Vòng `v1`/`v2` sinh từ `auth.bcrypt.rejected.503`; Vòng `v3` sinh thêm tầng cửa vào `auth.load_shedding.rejected.503` |
| **Lỗi quá tải DB theo RFC 9110 (`exception.md`)** | **`503` / `409`** | `503 DB_POOL_EXHAUSTED`, `DB_QUERY_TIMEOUT`, `DB_LOCK_TIMEOUT`, `DB_TRANSIENT_FAILURE` (kèm `Retry-After: 1`); `409 DB_DEADLOCK`, `CONCURRENT_UPDATE`, `CONFLICT` | Có thể lộ ở `base` khi bão auth làm nghẽn CPU/pool; giảm về `0` khi có lớp bảo vệ auth |
| **Lỗi ứng dụng không mong muốn** | **`500`** | `INTERNAL_ERROR` | Giữ sạch **`0`** trên mọi vòng cải tiến |

---

## 2. Diễn biến 4 Vòng Thí nghiệm (`base → v1_bulkhead → v2_ratelimit → v3_shedding`)

### Vòng 0 — `base` (`tn3/v0-base`: Không Bulkhead, `/register` thả nổi, không Load Shedding)
- **Hiện trạng:** Nhánh tách từ `phase1-baseline` (`be5eb8a`), chỉ gắn bộ ánh xạ lỗi [exception.md](./exception.md) và mở `/actuator/metrics` (`ADMIN`), `0` thay đổi `service/` & `repository/`. Hàng chục request login/register cùng chạy BCrypt chiếm hết CPU & Tomcat thread pool; `/api/auth/register` không có rate limit.
- **Tín hiệu quan sát & Chẩn đoán:** CPU `%usr` chạm trần `100%`, `GET /api/foods` và `POST /api/orders` bị lây chậm nhiều giây (có thể lộ `503 DB_POOL_EXHAUSTED` / `DB_QUERY_TIMEOUT`); lượng tài khoản rác `INSERT` vào `users` tăng không giới hạn.
- **Quyết định cải tiến:** Giới hạn số luồng BCrypt đồng thời ⇒ áp dụng **Mục `4.1` (Bulkhead Decorator quanh `PasswordHasher`)**.

### Vòng 1 — `v1_bulkhead` (`tn3/v1-bulkhead`: `+4.1` Bulkhead `Semaphore(8)`)
- **Cải tiến áp dụng:** Bọc `BCryptPasswordHasher` bằng [BulkheadPasswordHasher](../../src/main/java/org/example/platform/security/BulkheadPasswordHasher.java) (`maxConcurrent=8`, `tryAcquire()` non-blocking, luôn `release()` trong `finally`), ánh xạ `AuthenticationCapacityExceeded` → `503 AUTH_BUSY` trong [AuthErrors](../../src/main/java/org/example/controller/AuthErrors.java), xuất `auth.bcrypt.active` & `auth.bcrypt.rejected.503`.
- **Tình huống & Giải thích `dummyHash`:** Trong [LoginService](../../src/main/java/org/example/service/LoginService.java), kể cả khi attacker gửi **email không tồn tại**, hệ thống vẫn gọi `passwords.matches(password, dummyHash)` để chống timing attack. Nhờ GoF Decorator bọc giao diện `PasswordHasher`, cả login hợp lệ, `dummyHash` lẫn `register` đều bị chặn trần `auth.bcrypt.active <= 8` và trả về `0` sau khi dừng tải (`0` permit leak).
- **Tín hiệu quan sát & Chẩn đoán mới:**
  - **Đã giải quyết:** Request auth vượt `8` luồng BCrypt trả nhanh **`503 AUTH_BUSY`** (`auth.bcrypt.rejected.503 > 0`), chặn bớt bão CPU lây sang `GET /api/foods`. *(Guardrail trên Kaggle 4 vCPU: nếu `8` BCrypt vẫn đẩy `%usr` sát `100%`, ghi nhận rõ trong phân tích đánh đổi.)*
  - **Vấn đề MỚI lộ ra:** Spam lặp vào `/api/auth/register` chưa bị giới hạn (`REGISTER_RATE_LIMITED == 0`), tiếp tục chiếm permit BCrypt của người dùng thật và chèn tài khoản rác vào `users`; rate limit cũ vẫn lưu trong RAM đơn node.
- **Quyết định cải tiến:** Chặn spam trước khi chạm BCrypt ⇒ áp dụng **Mục `4.2` (Rate Limiting Redis + `/register` + HMAC IP)**.

### Vòng 2 — `v2_ratelimit` (`tn3/v2-ratelimit`: `+4.2` Rate Limiting đa chiều với Redis & `ClientIpResolver`)
- **Cải tiến áp dụng:** Mở rộng [LoginIpFilter](../../src/main/java/org/example/platform/security/LoginIpFilter.java) & [LoginRateLimiter](../../src/main/java/org/example/platform/security/LoginRateLimiter.java) bảo vệ `/register` (`30/900s`), login IP (`100/900s`), login email (`10/900s`) qua Redis Lua nguyên tử (`TTL > 0`, `BYTEME_RATE_LIMIT_REDIS_ENABLED=true`) và fallback `InMemoryRateLimitStore`, xuất `auth.rate_limit.429{route,dimension}`.
- **Edge-case phòng vệ `X-Forwarded-For`:** [ClientIpResolver](../../src/main/java/org/example/platform/security/ClientIpResolver.java) bỏ qua mọi header `X-Forwarded-For` giả mạo không kèm chữ ký HMAC-SHA256 hợp lệ và rơi về IP socket thật, nên attacker không thể né quota bằng cách xoay header.
- **Tín hiệu quan sát & Chẩn đoán mới:**
  - **Đã giải quyết:** Spam chạm ngưỡng `10`/`30`/`100` trả **`429 LOGIN_RATE_LIMITED` / `REGISTER_RATE_LIMITED`** tức thì trước khi chạm BCrypt hay `INSERT users` (số user mới trong DB bị chặn trần `<= 30`), mọi key `byteme:rl:*` đều có `TTL > 0`.
  - **Vấn đề MỚI lộ ra:** Khi burst lớn đổ vào `/api/auth/*` (chưa bị shed ở cửa vào), hàng chục Tomcat worker thread vẫn bị cuốn vào filter/parse JSON/Redis/DB trước khi chạm tầng BCrypt (`tomcat.threads.busy` tăng cao, `auth.bcrypt.rejected.503` vẫn phải gánh burst lọt qua).
- **Quyết định cải tiến:** Khóa trần tổng request auth đang bay ngay cửa vào ⇒ áp dụng **Mục `4.3` (Load Shedding)**.

### Vòng 3 — `v3_shedding` (`tn3/v3-shedding`: `+4.3` Load Shedding `Semaphore(16)` & Bảo vệ Thực đơn)
- **Cải tiến áp dụng:** Gắn [LoadSheddingFilter](../../src/main/java/org/example/platform/web/LoadSheddingFilter.java) (`authMaxInFlight=16`, `auth.load_shedding.{active,rejected.503}`) **trước** `LoginIpFilter` trong [SecurityConfiguration](../../src/main/java/org/example/config/SecurityConfiguration.java), cô lập hoàn toàn khỏi `GET /api/foods` và `POST /api/orders`.
- **Tín hiệu quan sát & Đánh đổi (Guardrails):**
  - **Đã giải quyết:** Tuyến auth chỉ chiếm tối đa `16 / 200` Tomcat thread (`auth.load_shedding.active <= 16` → `0` sau test; `auth.bcrypt.active <= 8` → `0` sau test), cắt tải dư bằng **`503 AUTH_BUSY`** (`Retry-After: 2`, `Cache-Control: no-store`) ngay cửa vào; `GET /api/foods` giữ `p95 < 500ms`, `p99 < 1.200ms`, **`0` lần bị `503`/`429`**, `0` lỗi `500 INTERNAL_ERROR`.
  - **Đánh đổi cần ghi nhận:** Vì `LoadSheddingFilter(16)` đứng trước `LoginIpFilter`, burst `> 16` request đồng thời sẽ nhận `503 AUTH_BUSY` trước khi kịp tăng bộ đếm `429`; ngưỡng `auth-max-in-flight` và `auth.bcrypt.max-concurrent` cần cân chỉnh phù hợp số vCPU (4 vCPU Kaggle).

---

## 3. Bảng Tóm tắt Tiến hóa qua 4 Vòng (`base | v1_bulkhead | v2_ratelimit | v3_shedding`)

| Tín hiệu quan sát (HTTP RFC 9110 / Micrometer / DB) | Vòng 0: `base` | Vòng 1: `v1_bulkhead` (`+4.1`) | Vòng 2: `v2_ratelimit` (`+4.2`) | Vòng 3: `v3_shedding` (`+4.3`) |
| :--- | :---: | :---: | :---: | :---: |
| **`GET /api/foods` `p95` / `p99`** (khi bão auth) | Trượt nhiều giây | Cải thiện, còn chịu spam | Ổn định hơn | **`p95 < 500ms`, `p99 < 1.200ms`, `0` `503`/`429`** |
| **Tuyến auth tràn BCrypt (`auth.bcrypt.active` / `rejected.503`)** | Không có trần (`N/A`) | **`<= 8` (`0` leak), `rejected > 0`** | Giảm mạnh ở nhóm spam | Chỉ bắt lớp `9..16` (`0` leak) |
| **Chặn spam IP/email/`/register` (`429` & `auth.rate_limit.429`)** | `/register = 0` (thả nổi) | `/register = 0` (thả nổi) | **`> 0`** *(cả `/register` & chặn XFF giả)* | **`> 0`** (trong cửa `<= 16` in-flight) |
| **User rác tạo mới trong DB (`new_registered_users`)** | Tăng không kiểm soát | Vẫn tăng theo permit | **Chặn trần `<= 30`/IP** | **Chặn trần `<= 30`/IP** |
| **Cắt tải cửa vào auth (`auth.load_shedding.active` / `rejected.503`)** | `N/A` | `N/A` | `N/A` | **`<= 16` (`0` leak), `rejected > 0` (`503 AUTH_BUSY` chỉ ở `/api/auth/*`)** |
| **Lỗi DB quá tải (`503 DB_*`) & ứng dụng (`500 INTERNAL_ERROR`)** | Có thể lộ `503 DB_*` | Giảm về `0` | **`0`** | **`0`** |
| **Kết luận chuyển vòng** | Cần khoang BCrypt ⇒ **`+4.1`** | Cần chặn spam `/register` & Redis ⇒ **`+4.2`** | Cần shed cửa vào auth ⇒ **`+4.3`** | **Hoàn tất**, kiểm chứng KPI `V3` & đánh đổi 4 vCPU |
