# Mô tả Kịch bản Thí nghiệm TN3 — Quy trình Lặp 4 Vòng (`Base → 4.1 → 4.2 → 4.3`)

> [← Quay lại README chính](../../README.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Changelog TV1](../logs/tv1/changelog.md)

**Bản chất thí nghiệm:** TN3 thực hiện **quy trình lặp 4 vòng** trên **cùng 1 bộ kịch bản, cùng dữ liệu đầu vào và cùng tập 6 endpoint bị tác động** bởi mục `4.1`–`4.3`: chạy test → đọc tín hiệu HTTP & Micrometer/CPU → chẩn đoán nút thắt BCrypt/spam → áp dụng đúng 1 mục cải tiến → chạy lại để thấy lỗi đặc trưng của vòng trước biến mất về `0` và quan sát lớp bảo vệ mới.

```mermaid
flowchart LR
    V0["Vòng 0: Base\n(BCrypt không trần, /register thả nổi)"] -->|"Chạy TN3: CPU 100%,\nlộ 504 lây sang thực đơn"| V1["Vòng 1: +4.1\n(BulkheadPasswordHasher Semaphore 8)"]
    V1 -->|"Chạy lại: 504=0, lộ 423 BCrypt Busy\nvà spam /register vẫn ăn permit"| V2["Vòng 2: +4.2\n(Rate Limiting Redis + /register + HMAC IP)"]
    V2 -->|"Chạy lại: chặn 429 sớm,\nnhưng burst phân tán lộ 500 Queue Overflow"| V3["Vòng 3: +4.3\n(LoadSheddingFilter Semaphore 16)"]
    V3 -->|"Chạy lại: 500=0, 503 chỉ ở auth,\nthực đơn p99 giữ ổn định"| DONE["Chốt kết quả 4.1 → 4.3"]
```

---

## 1. Bộ Kịch bản TN3 Cố định (Dùng chung cho cả 4 Vòng)

### 1.1. Toàn bộ 6/6 Endpoint bị ảnh hưởng bởi `4.1` → `4.3`

| # | Endpoint | Role | Cơ chế `4.1`–`4.3` tác động |
| :-: | :--- | :---: | :--- |
| 1 | `POST /api/auth/token` ([AuthController](../../src/main/java/org/example/controller/AuthController.java#L31-L39)) | `PUBLIC` | `LoadSheddingFilter(16)` → `LoginIpFilter` (`100/900s`) → `email` (`10/900s`) → `BulkheadPasswordHasher(8)` (cả `dummyHash`) |
| 2 | `POST /api/auth/register` ([AuthController](../../src/main/java/org/example/controller/AuthController.java#L25-L29)) | `PUBLIC` | `LoadSheddingFilter(16)` → `LoginIpFilter` (`registerIp 30/900s`) → `BulkheadPasswordHasher(8)` (`passwords.hash`) |
| 3 | `GET /api/foods` (kèm `?categoryId=`) ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L27-L30)) | `PUBLIC` | Thuộc `protectedApi` (`shouldNotFilter=true`): chứng minh không bị lây chậm, `0` lần nhận `503`/`429` |
| 4 | `GET /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L32-L35)) | `PUBLIC` | Luồng chi tiết món cô lập hoàn toàn khỏi bão đăng nhập/đăng ký |
| 5 | `POST /api/orders` ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L33-L42)) | `CUSTOMER` | Luồng đặt hàng ghi DB xác nhận Tomcat thread không bị bão auth chiếm hết |
| 6 | `GET /actuator/metrics/{name}` ([SecurityConfiguration](../../src/main/java/org/example/config/SecurityConfiguration.java#L55)) | `ADMIN` | Quan sát `auth.bcrypt.*`, `auth.rate_limit.429`, `auth.load_shedding.*` (`ADMIN` đọc `200`, non-`ADMIN` nhận `403`) |

### 1.2. Dữ liệu Khởi đầu, Áp lực Tải & 1 Luồng Thống nhất (Không chia VU theo vai)

- **Dữ liệu khởi đầu trước mỗi vòng:** Reset DB từ [schema.sql](../../src/main/resources/db/schema.sql) + [seed.sql](../../src/main/resources/db/seed.sql), xóa sạch key `byteme:rl:*` trong Redis; chuẩn bị sẵn JWT `CUSTOMER` (kèm 1 món sẵn trong giỏ để tạo đơn) và `ADMIN`, cùng tập email đăng nhập hợp lệ, sai mật khẩu và **email không tồn tại**.
- **Áp lực tải & Điểm vào:** Gọi trực tiếp Backend `http://localhost:8080` (`0` HTTP retry từ client), chạy 1 kịch bản hỗn hợp duy nhất (`ramping-vus` `20 → 80 → 200 VUs` trong 3 phút trên 4 vCPU, bắt buộc `dropped_iterations == 0`, theo dõi CPU `%usr` vs `%iowait`). Ở Vòng 2 có pha tắt ngắn Redis để xác nhận fallback `InMemoryRateLimitStore`.
- **1 luồng hành vi liên hoàn cho mọi VU:**
  1. **Đọc thực đơn nền (~60% lượt):** Gọi `GET /api/foods`, `?categoryId=1`, `GET /api/foods/{id}` để đo xem bão auth có kéo trượt `p95`/`p99`/`p99.9` (không dùng `avg`) hay không.
  2. **Đặt đơn nền (~10% lượt):** Thêm món và gọi `POST /api/orders` xác nhận đường ghi không bị nghẽn servlet thread.
  3. **Bão đăng nhập (`POST /api/auth/token`, ~20% lượt):** Trộn login đúng (`200`), sai mật khẩu (`401`), **email không tồn tại** (kích hoạt `dummyHash` BCrypt), lặp `> 10` lượt cùng email và giả mạo `X-Forwarded-For` (không kèm chữ ký HMAC) để thử vượt quota IP.
  4. **Bão đăng ký (`POST /api/auth/register`, ~10% lượt):** Tạo tài khoản vượt `30` lượt/IP, xen kẽ trùng email (`409`) và lệch `confirmPassword` (`400`), kèm đọc định kỳ `/actuator/metrics/*` bằng JWT `ADMIN`.

### 1.3. Quy ước Mã HTTP Tách biệt Hoàn toàn giữa 4 Vòng

| Nhóm kết quả | HTTP Code | Mã lỗi đại diện & Ý nghĩa trong TN3 | Dấu hiệu qua các vòng |
| :--- | :---: | :--- | :--- |
| **Thành công (cả 4 vòng)** | **`200` / `201`** | `200` (đăng nhập/đọc thực đơn/metrics), `201` (đăng ký/tạo đơn) | `GET /api/foods p95 < 500ms`, `p99 < 1.200ms` |
| **Từ chối auth/nghiệp vụ hợp lệ (cả 4 vòng)** | **`400` / `401` / `403` / `409`** | `400 PASSWORD_MISMATCH`; `401 INVALID_CREDENTIALS`; `403` (non-`ADMIN` đọc metrics); `409 ACCOUNT_CONFLICT` | Không bị tính nhầm thành lỗi quá tải kỹ thuật |
| **Lỗi đặc trưng Vòng 0 (`Base`)** | **`504`** | `CPU_STARVATION_TIMEOUT` (BCrypt không trần kéo tụt `GET /api/foods` & `POST /api/orders`) | Vòng 0 `> 0` → sang **Vòng 1 phải `== 0`** trên thực đơn |
| **Lỗi đặc trưng Vòng 1 (`+4.1`)** | **`423`** | `AUTH_BCRYPT_BUSY` (Bulkhead cắt nhanh khi `> 8` BCrypt đồng thời) | Vòng 1 `> 0` → Vòng 2 giảm ở nhóm spam IP/email |
| **Lỗi đặc trưng Vòng 2 (`+4.2`)** | **`429` & `500`** | `429` (`LOGIN_RATE_LIMITED`/`REGISTER_RATE_LIMITED` + `Retry-After`); lộ **`500 AUTH_QUEUE_OVERFLOW`** khi burst phân tán `> 16` chưa chạm quota | `429 > 0` với spam; **`500` sang Vòng 3 phải `== 0`** |
| **Van xả đặc trưng Vòng 3 (`+4.3`)** | **`503`** | `AUTH_BUSY` (`Retry-After: 2`, `Cache-Control: no-store` chặn ngay cửa `> 16` in-flight) | Chỉ ở `/api/auth/*`, **`0` lần** xuất hiện trên `/api/foods` |

> **Lưu ý đối chiếu mã nguồn ([AuthErrors.java](../../src/main/java/org/example/controller/AuthErrors.java#L44-L50), [LoadSheddingFilter.java](../../src/main/java/org/example/platform/web/LoadSheddingFilter.java#L107-L116)):** Mã nguồn hiện tại trả chung `503 AUTH_BUSY` cho cả `BulkheadPasswordHasher` lẫn `LoadSheddingFilter` (tách bằng Micrometer `auth.bcrypt.rejected.503` vs `auth.load_shedding.rejected.503`). Bảng trên dùng `423`/`500`/`503` như quy ước **tách mã HTTP cho 4 build thí nghiệm của TN3**.

---

## 2. Diễn biến 4 Vòng Thí nghiệm (`Chạy → Chẩn đoán → Cải tiến → Chạy lại`)

### Vòng 0 — `Base` (Không Bulkhead, `/register` thả nổi, không Load Shedding)
- **Hiện trạng:** Hàng trăm request login/register cùng chạy BCrypt chiếm hết CPU & Tomcat thread pool; `/api/auth/register` chưa có rate limit.
- **Kết quả chạy TN3 & Chẩn đoán:** CPU `%usr` chạm `100%`, `GET /api/foods` và `POST /api/orders` bị lây chậm nhiều giây và rớt **`504` (`CPU_STARVATION_TIMEOUT`)**; hàng loạt user rác bị `INSERT` vào `users`.
- **Quyết định cải tiến:** Giới hạn số luồng BCrypt đồng thời ⇒ áp dụng **Mục `4.1` (Bulkhead Decorator quanh `PasswordHasher`)**.

### Vòng 1 — Cải tiến `4.1` (Bulkhead `Semaphore(8)` bằng Decorator GoF)
- **Cải tiến áp dụng:** Bọc `BCryptPasswordHasher` bằng [BulkheadPasswordHasher](../../src/main/java/org/example/platform/security/BulkheadPasswordHasher.java#L81-L95) (`maxConcurrent=8`, `tryAcquire()` không chờ, luôn `release()` trong `finally`), giữ nguyên `ArchitectureTest`.
- **Tình huống & Giải thích `dummyHash`:** Trong [LoginService](../../src/main/java/org/example/service/LoginService.java#L28-L30), kể cả khi kẻ tấn công gửi **email không tồn tại**, hệ thống vẫn gọi `passwords.matches(password, dummyHash)` (tốn 1 lượt BCrypt) để chống dò tài khoản. Nhờ Decorator bọc ở giao diện `PasswordHasher`, cả login hợp lệ, `dummyHash` lẫn `register` đều bị chặn trần `auth.bcrypt.active <= 8` và nhả về `0` sau khi dừng tải (`0` rò rỉ permit).
- **Kết quả chạy lại TN3 & Chẩn đoán mới:**
  - **Đã giải quyết:** **`504` trên thực đơn giảm về `0`**, request vượt `8` trả nhanh **`423` (`AUTH_BCRYPT_BUSY`)** trong vài ms. *(Guardrail trên máy 4 vCPU: nếu `8` BCrypt vẫn đẩy `%usr` sát `100%`, cần hạ xuống `2–4`.)*
  - **Vấn đề MỚI lộ ra:** Spam lặp cùng 1 email/IP vào `/api/auth/token` và `/api/auth/register` vẫn đi qua tới tầng BCrypt, chiếm mất permit của người dùng thật và tiếp tục tạo tài khoản rác trong `users`.
- **Quyết định cải tiến:** Chặn spam trước khi chạm BCrypt ⇒ áp dụng **Mục `4.2` (Rate Limiting Redis + `/register`)**.

### Vòng 2 — Cải tiến `4.2` (Rate Limiting đa chiều với Redis & `ClientIpResolver`)
- **Cải tiến áp dụng:** Mở rộng `LoginIpFilter` & `LoginRateLimiter` bảo vệ cả `/register` (`30/900s`), login IP (`100/900s`), login email (`10/900s`) qua Redis Lua nguyên tử (`TTL > 0`) và fallback `InMemoryRateLimitStore`.
- **Edge-case phòng vệ `X-Forwarded-For`:** Trong [ClientIpResolver](../../src/main/java/org/example/platform/security/ClientIpResolver.java#L42-L90), mọi header `X-Forwarded-For` giả mạo không kèm chữ ký HMAC-SHA256 hợp lệ đều bị bỏ qua và rơi về IP socket thật, nên attacker không thể né quota bằng cách xoay header.
- **Kết quả chạy lại TN3 & Chẩn đoán mới:**
  - **Đã giải quyết:** Spam chạm trần `10`/`30`/`100` trả **`429`** tức thì trước khi chạm BCrypt hay `INSERT users`; tắt Redis vẫn trả `429` (`0` lỗi `500` Redis).
  - **Vấn đề MỚI lộ ra:** Khi burst phân tán (nhiều IP/email khác nhau chưa chạm ngưỡng `429`) vượt quá năng lực tiếp nhận JSON/filter, hàng đợi Tomcat vẫn bị dồn tạo **`500` (`AUTH_QUEUE_OVERFLOW`)**.
- **Quyết định cải tiến:** Khóa trần tổng request auth đang bay trước mọi bước đọc/đếm ⇒ áp dụng **Mục `4.3` (Load Shedding)**.

### Vòng 3 — Cải tiến `4.3` (Load Shedding `Semaphore(16)` & Bảo vệ Thực đơn)
- **Cải tiến áp dụng:** Gắn `LoadSheddingFilter` (`authMaxInFlight=16`) **trước** `LoginIpFilter` trong [SecurityConfiguration](../../src/main/java/org/example/config/SecurityConfiguration.java#L41-L43), tách hoàn toàn khỏi `GET /api/foods` và `POST /api/orders`.
- **Kết quả chạy lại TN3 & Chẩn đoán đánh đổi:**
  - **Đã giải quyết:** **`500` giảm về `0`**, tuyến auth chỉ chiếm tối đa `16 / 200` Tomcat thread (`auth.load_shedding.active <= 16` → `0` sau test), cắt tải dư bằng **`503` (`AUTH_BUSY`, `Retry-After: 2`)** trong vài ms; `GET /api/foods` giữ `>= 99%` `200 OK` (`p95 < 500ms`, `p99 < 1.200ms`, `0` lần bị `503`).
  - **Đánh đổi (Guardrails):** Vì `LoadSheddingFilter(16)` chạy trước `LoginIpFilter`, burst `> 16` request đồng thời từ 1 IP sẽ nhận `503` trước khi kịp đếm `429`; không đặt ngưỡng in-flight quá nhỏ làm từ chối oan lúc bình thường.

---

## 3. Bảng Tóm tắt Tiến hóa qua 4 Vòng (`Base | +4.1 | +4.2 | +4.3`)

| Tín hiệu quan sát | Vòng 0: `Base` | Vòng 1: `+4.1` (Bulkhead `8`) | Vòng 2: `+4.2` (+ Rate Limit Redis) | Vòng 3: `+4.3` (+ Load Shedding `16`) |
| :--- | :---: | :---: | :---: | :---: |
| **Thực đơn `GET /api/foods` `p99`** (khi bão auth) | Trượt nhiều giây | Ổn định có kiểm soát | Ổn định | **`< 1.200ms` (`>= 99%` `200`, `0` `503`)** |
| **Sập thực đơn do CPU — `504`** (`CPU_STARVATION_TIMEOUT`) | **`> 0`** *(lộ lỗi)* | **`0`** *(đã xử lý)* | **`0`** | **`0`** |
| **Tràn khoang BCrypt — `423`** (`AUTH_BCRYPT_BUSY`) | `0` | **`> 0`** *(cắt `> 8` BCrypt)* | Giảm ở nhóm spam | Chỉ bắt lớp `9..16` |
| **Chặn spam IP/email/`/register` — `429`** (`*_RATE_LIMITED`) | `0` (`/register` thả nổi) | `0` (`/register` thả nổi) | **`> 0`** *(chặn `X-Forwarded-For` giả)* | **`> 0`** (sau cửa `<= 16`) |
| **Tràn hàng đợi burst phân tán — `500`** (`AUTH_QUEUE_OVERFLOW`) | Không tách biệt | Còn nguy cơ ở tầng ngoài | **`> 0`** *(lộ lỗi chưa shed cửa vào)* | **`0`** *(đã xử lý)* |
| **Cắt tải cửa vào auth — `503`** (`AUTH_BUSY` / `<= 16` threads) | `0` | `0` | `0` | **`> 0`** *(chỉ ở `/api/auth/*`)* |
| **Kết luận chẩn đoán chuyển vòng** | Cần khoang BCrypt ⇒ **`+4.1`** | Cần chặn spam trước BCrypt ⇒ **`+4.2`** | Cần shed cửa vào ⇒ **`+4.3`** | **Hoàn tất**, cân chỉnh `maxConcurrent` trên 4 vCPU |
