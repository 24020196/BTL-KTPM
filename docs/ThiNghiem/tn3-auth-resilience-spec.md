# Mô tả Kịch bản Thí nghiệm TN3 — Quy trình Lặp 3 Vòng (`Base → +4.1 → +4.2`)

> [← Quay lại README chính](../../README.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Chuẩn Exception RFC 9110 (`exception.md`)](./exception.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Changelog TV3](../logs/tv3/changelog.md)

**Bản chất thí nghiệm:** TN3 thực hiện **quy trình lặp 3 vòng (`1 vòng = 1 file .jar`)** trên **cùng 1 nền DB có khóa/retry của Phase 2 (`main`), cùng 1 bộ kịch bản, cùng dữ liệu đầu vào (`tn3-seed.sql`) và cùng tập 6 endpoint bị tác động** bởi mục `4.1`–`4.2`: chạy test → đọc tín hiệu HTTP chuẩn **RFC 9110** (`(status, body.code)`) & Micrometer/CPU → chẩn đoán nút thắt BCrypt/spam → áp dụng đúng 1 mục cải tiến → chạy lại để cô lập thuần túy hiệu quả của **Bulkhead (`4.1`)** và **Rate Limiting Redis + `/register` + HMAC IP (`4.2`)** mà không bị nhiễu chéo lỗi DB `500` hay lệch tồn kho.

> **Ghi chú phạm vi Mục `4.3` (`LoadSheddingFilter`):** Trên môi trường Kaggle đơn IP (`127.0.0.1`) có `ClientIpResolver` chặn giả `X-Forwarded-For`, lớp Rate Limit IP (`4.2`) đã chặn `> 99%` bão auth ngay cửa filter khiến `LoadSheddingFilter(16)` không kích hoạt (`rejected = 0`). Do đó, **Mục `4.3` được loại khỏi phạm vi benchmark Kaggle của TN3** và giữ nguyên mã nguồn + kiểm chứng trực tiếp trên Tomcat thật qua [AuthResilienceTest.java](../../src/test/java/org/example/AuthResilienceTest.java) (`3/3` pass) & [LoadSheddingFilterTest.java](../../src/test/java/org/example/LoadSheddingFilterTest.java) (`3/3` pass).

```mermaid
flowchart LR
    V0["Vòng 0: base\n(Nền DB có khóa; BCrypt không trần, /register thả nổi)"] -->|"Chạy TN3: CPU 100%,\nGET /api/foods trượt p95 > 500ms,\nspam chèn hàng nghìn user rác"| V1["Vòng 1: v1_bulkhead (+4.1)\n(BulkheadPasswordHasher Semaphore 8)"]
    V1 -->|"Chạy lại: auth.bcrypt.active <= 8,\ncắt 503 AUTH_BUSY, nhưng spam /register\nvẫn chạy BCrypt liên tục"| V2["Vòng 2: v2_ratelimit (+4.2)\n(Rate Limit Redis + /register + HMAC IP)"]
    V2 -->|"Chạy lại: chặn 429 sớm (kể cả XFF giả),\nGET /api/foods p95 << 500ms, p99 << 1200ms,\n0 lỗi 500, 0 lệch kho, 0 permit leak"| DONE["Chốt kết quả TN3 (4.1 → 4.2)"]
```

---

## 1. Bộ Kịch bản TN3 Cố định (Dùng chung cho cả 3 Vòng)

### 1.1. Toàn bộ 6/6 Endpoint bị ảnh hưởng bởi `4.1` → `4.2`

| # | Endpoint | Role | Cơ chế `4.1`–`4.2` tác động |
| :-: | :--- | :---: | :--- |
| 1 | `POST /api/auth/token` ([AuthController](../../src/main/java/org/example/controller/AuthController.java)) | `PUBLIC` | `LoginIpFilter` (`100/900s` + HMAC IP) → `email` (`10/900s`) → `BulkheadPasswordHasher(8)` (cả `dummyHash`) |
| 2 | `POST /api/auth/register` ([AuthController](../../src/main/java/org/example/controller/AuthController.java)) | `PUBLIC` | `LoginIpFilter` (`registerIp 30/900s` + HMAC IP) → `BulkheadPasswordHasher(8)` (`passwords.hash`) |
| 3 | `GET /api/foods` (kèm `?categoryId=`) ([FoodController](../../src/main/java/org/example/controller/FoodController.java)) | `PUBLIC` | Thuộc `protectedApi`: chứng minh không bị lây chậm, **`0` lần nhận `503`/`429`** |
| 4 | `GET /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java)) | `PUBLIC` | Luồng chi tiết món cô lập hoàn toàn khỏi bão đăng nhập/đăng ký, **`0` lần nhận `503`/`429`** |
| 5 | `POST /api/orders` *(kèm bước `POST /api/cart/items` nạp giỏ)* ([OrderController](../../src/main/java/org/example/controller/OrderController.java)) | `CUSTOMER` | Luồng đặt hàng ghi DB có khóa xác nhận `0` lỗi `500`, `0` lệch kho và Tomcat thread không bị bão auth chiếm hết |
| 6 | `GET /actuator/metrics/{name}` ([SecurityConfiguration](../../src/main/java/org/example/config/SecurityConfiguration.java)) | `ADMIN` | Quan sát `auth.bcrypt.*`, `auth.rate_limit.429` (`ADMIN` đọc `200`, `CUSTOMER` nhận `403 FORBIDDEN`) |

### 1.2. Dữ liệu Khởi đầu, Áp lực Tải & 1 Luồng Thống nhất (Pure Raw-Metrics)

- **Bộ thu thập & Seed tách riêng:**
  - Seed kiểm thử idempotent cho MySQL `8.4`: [tn3-seed.sql](../../phase2-benchmark/seeds/tn3-seed.sql) (`1 ADMIN`, `2 EMPLOYEE`, `15 CUSTOMER` nền cho luồng đặt đơn & kiểm tra `403` metrics, `20 CUSTOMER` chuyên dụng login `tn3.login01..20@byteme.example`, `6` món `ACTIVE` tồn kho `50,000`/món, giỏ/đơn rỗng).
  - Kịch bản & orchestrator mỏng tái sử dụng `scripts/common/`: [k6_tn3.js](../../phase2-benchmark/dataset/scripts/tn3/k6_tn3.js) & [runner_tn3.py](../../phase2-benchmark/dataset/scripts/tn3/runner_tn3.py) (tích hợp hậu kiểm sống `no_negative_stock`, `stock_conservation` trên 6 món, `registered_users_integrity`, `orders_match_k6_201`, `permit_leak_check` và `redis_rate_limit_keys`).
- **Cô lập cấu hình SUT giữa các thí nghiệm:**
  - Gọi trực tiếp Backend `http://127.0.0.1:8080` (`0` HTTP retry ở k6, không đặt `options.thresholds` — chế độ **Pure Raw-Metrics Collection**).
  - Cả 3 vòng đều cố định **cùng 1 nền DB có khóa bi quan + Lock Ordering + Retry của `main`**, tắt `BYTEME_CACHE_ENABLED=false` (không trộn Cache TN2) và không gắn `LoadSheddingFilter`.
  - Bật `BYTEME_RATE_LIMIT_REDIS_ENABLED=true` ở vòng `v2_ratelimit`; kiểm chứng fallback `InMemoryRateLimitStore` chạy tách biệt qua `--verify-redis-fallback` và `RedisRateLimitIntegrationTest`.
- **Áp lực tải (`k6_tn3.js`):**
  - `full`: Closed model `ramping-vus` 3 phút (`startVUs: 20` → `45s` lên `80 VUs` → `1m30s` lên `200 VUs` → `45s` hạ `0 VUs`, bắt buộc `dropped_iterations == 0`).
  - `smoke`: `constant-vus` (`5 VUs`, `25s`) xác minh hợp đồng cả `7/7` endpoint có `count > 0`.

### 1.3. Quy ước Mã HTTP Chuẩn RFC 9110 Đồng bộ với `exception.md` & Mã nguồn Thật

| Nhóm kết quả | HTTP Status | JSON `code` & Header bắt buộc | Nguồn sinh thực tế & Dấu hiệu qua 3 vòng |
| :--- | :---: | :--- | :--- |
| **Thành công (cả 3 vòng)** | **`200` / `201`** | `200` (login/foods/cart/metrics `ADMIN`), `201` (register/order) | `GET /api/foods` giữ `p95 < 500ms`, `p99 < 1.200ms` ở `v2_ratelimit` |
| **Từ chối nghiệp vụ / auth hợp lệ (cả 3 vòng)** | **`400` / `401` / `403` / `409`** | `400 PASSWORD_MISMATCH` / `EMPTY_CART`; `401 INVALID_CREDENTIALS`; `403 FORBIDDEN`; `409 ACCOUNT_CONFLICT` | Không bị tính nhầm thành lỗi quá tải kỹ thuật |
| **Van bảo vệ Rate Limit (`+4.2`)** | **`429`** | `LOGIN_RATE_LIMITED` (`10/email`, `100/ip`), `REGISTER_RATE_LIMITED` (`30/ip`) — bắt buộc kèm `Retry-After` & `Cache-Control: no-store` | `base`/`v1`: `/register` không chặn (`REGISTER_RATE_LIMITED == 0`); `v2`: chặn sớm cả spam & `X-Forwarded-For` giả, đo bằng `auth.rate_limit.429{route,dimension}` |
| **Van bảo vệ quá tải BCrypt (`+4.1`, `+4.2`)** | **`503`** | **`AUTH_BUSY`** — bắt buộc kèm `Retry-After: 2` & `Cache-Control: no-store` ([AuthErrors](../../src/main/java/org/example/controller/AuthErrors.java)) | **Chỉ xuất hiện trên `/api/auth/*` (`0` lần trên `/api/foods` & `/api/orders`)**, đo bằng `auth.bcrypt.rejected.503` |
| **Lỗi ứng dụng không mong muốn** | **`500`** | `INTERNAL_ERROR` | Giữ sạch **`0`** trên cả 3 vòng nhờ nền DB có khóa đồng nhất |

---

## 2. Diễn biến 3 Vòng Thí nghiệm (`base → v1_bulkhead → v2_ratelimit`)

### Vòng 0 — `base` (`tn3/v0-base`: Nền DB có khóa; Không Bulkhead, `/register` thả nổi)
- **Hiện trạng:** Dựng từ `main` (giữ nguyên khóa DB & retry để `500 == 0` và `stock_conservation == 0`), gỡ `BulkheadPasswordHasher` (dùng trực tiếp `BCryptPasswordHasher`), `LoginIpFilter` chỉ giới hạn `/token` in-memory (bỏ `/register` & `ClientIpResolver`), bỏ `LoadSheddingFilter`.
- **Tín hiệu chẩn đoán:** Hàng chục lượt BCrypt cùng chiếm 4 lõi CPU, spam `/register` chèn hàng nghìn tài khoản rác vào `users`, kéo trượt `GET /api/foods` lên `p95 > 500 ms`.

### Vòng 1 — `v1_bulkhead` (`tn3/v1-bulkhead`: `+4.1` Bulkhead `Semaphore(8)`)
- **Cải tiến áp dụng:** Bọc `BCryptPasswordHasher` bằng [BulkheadPasswordHasher](../../src/main/java/org/example/platform/security/BulkheadPasswordHasher.java) (`maxConcurrent=8`, `tryAcquire()` non-blocking, luôn `release()` trong `finally`), ánh xạ `503 AUTH_BUSY` và xuất `auth.bcrypt.{active,rejected.503}`.
- **Tín hiệu chẩn đoán:** Giữ chuẩn trần `auth.bcrypt.active <= 8` (`0` permit leak), cắt nhanh tràn BCrypt bằng `503 AUTH_BUSY`, giảm đuôi độ trễ `GET /api/foods`; nhưng spam `/register` chưa bị chặn vẫn đốt BCrypt liên tục suốt 3 phút.

### Vòng 2 — `v2_ratelimit` (`tn3/v2-ratelimit`: `+4.2` Rate Limiting Redis + `/register` + HMAC `ClientIpResolver`)
- **Cải tiến áp dụng:** Bật [LoginIpFilter](../../src/main/java/org/example/platform/security/LoginIpFilter.java) + [LoginRateLimiter](../../src/main/java/org/example/platform/security/LoginRateLimiter.java) trên Redis Lua (`BYTEME_RATE_LIMIT_REDIS_ENABLED=true`) bảo vệ cả `/register` (`30/900s`) và [ClientIpResolver](../../src/main/java/org/example/platform/security/ClientIpResolver.java) chống giả `X-Forwarded-For`, xuất `auth.rate_limit.429{route,dimension}`.
- **Tín hiệu chẩn đoán:** Cắt `> 99%` spam và tài khoản rác (`<= 30/IP`) bất chấp hàng nghìn header `X-Forwarded-For` giả, giải phóng CPU cho `GET /api/foods` (`p95 << 500 ms`, `p99 << 1.200 ms`, `0` lần `503`), `0` lỗi `500`, `0` lệch kho, `0` permit leak, `0` key Redis thiếu TTL.

---

## 3. Bảng Tóm tắt Tiến hóa qua 3 Vòng (`base | v1_bulkhead | v2_ratelimit`)

| Tín hiệu quan sát (HTTP RFC 9110 / Micrometer / DB) | Vòng 0: `base` | Vòng 1: `v1_bulkhead` (`+4.1`) | Vòng 2: `v2_ratelimit` (`+4.2`) |
| :--- | :---: | :---: | :---: |
| **`GET /api/foods` `p95` / `p99`** (khi bão auth) | Trượt `> 500ms` | Giảm mạnh, còn chịu spam `/register` | **`p95 < 500ms`, `p99 < 1.200ms`, `0` `503`/`429`** |
| **Tuyến auth tràn BCrypt (`auth.bcrypt.active` / `rejected.503`)** | Không có trần (`N/A`) | **`<= 8` (`0` leak), `rejected > 0`** | Chỉ bắt đợt burst khởi đầu (`0` leak) |
| **Chặn spam `/register` (`429` & `auth.rate_limit.429`)** | `/register = 0` (thả nổi) | `/register = 0` (thả nổi) | **`> 0`** *(chặn cả XFF giả, `keys_without_ttl = 0`)* |
| **User rác tạo mới trong DB (`new_registered_users`)** | Hàng nghìn user rác | Vẫn cao theo permit | **Chặn trần `<= 30`/IP** |
| **Toàn vẹn DB (`500 INTERNAL_ERROR` & `stock_conservation`)** | **`0` / `0`** *(cùng nền khóa)* | **`0` / `0`** *(cùng nền khóa)* | **`0` / `0`** *(cùng nền khóa)* |
