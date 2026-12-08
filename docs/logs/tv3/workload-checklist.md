# Workload Checklist — TV3 (`feat/tv3-auth-bulkhead-k6`)

> [← Xem Checklist Tổng (`../workload-checklist.md`)](../workload-checklist.md) | [Nhật ký TV3](./changelog.md) | [Codebase Delta TV3](./codebase-log.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** Chỉ **TV3** được phép cập nhật file này trên nhánh cá nhân / PR (`LOG-TV3-nnn`). Các mục `C1`–`C5` (Shared Contracts đã `DONE`) và phần việc của TV1, TV2, TV4 nằm ở checklist tổng hoặc thư mục riêng tương ứng.

## Tổng quan Tiến độ TV3 (Progress Summary)

| Giai đoạn | Mã việc của TV3 | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Giai đoạn 2 — Tuần 2 (`Bước 2C`)** | `T3.1`, `T3.2`, `T3.3`, `T3.4`, `T3.5` | `5 / 5` | `100%` |
| **Giai đoạn 3 — Tuần 3 (`Bước 3C`)** | `T3.6` | `0 / 1` | `0%` |
| **Giai đoạn 4 — Tuần 4 (`Bước 4C`)** | `V1`, `V4` | `0 / 2` | `0%` |
| **Giai đoạn 5 — Tuần 5 (`Bước 5A`, `5D`)** | `E1`, `E4` | `0 / 2` | `0%` |
| **Tổng cộng của TV3** | **10 hạng mục** | **`5 / 10`** | **`50%`** |

---

## Giai đoạn 2 — Tuần 2 (`Bước 2C` — 5 mục)

- [x] **`T3.1`** *(Owner: TV3 | Depends on: `C4` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Cài đặt GoF Decorator **`BulkheadPasswordHasher`** dùng `Semaphore` (`tryAcquire()` non-blocking, `finally release()`), nối vào `AdapterConfiguration.passwordHasher(...)` với `${AUTH_BCRYPT_MAX_CONCURRENT:8}`.
  - **Evidence:** Tạo `BulkheadPasswordHasher` + `AuthenticationCapacityExceeded`, nối `AdapterConfiguration` (`auth.bcrypt.max-concurrent: 8`); `BulkheadPasswordHasherTest` `3/3` (giới hạn permit, fail-fast, `0` rò rỉ khi lỗi) & `ArchitectureTest` `5/5` pass trong lượt full `.\mvnw.cmd test` `139/139` (`f734e2e`).
- [x] **`T3.2`** *(Owner: TV3 | Depends on: `C3`, `T3.1` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Ánh xạ `AuthenticationCapacityExceeded` sang **`503 Service Unavailable`** (`AUTH_BUSY`, `Cache-Control: no-store`, `Retry-After`) trong `AuthErrors` và tầng filter.
  - **Evidence:** Bổ sung handler `AuthenticationCapacityExceeded` → `503 AUTH_BUSY` (`Retry-After`, `Cache-Control: no-store`) trong `AuthErrors` và bắt lỗi tầng filter trong `LoadSheddingFilter`; `AuthWebAndServiceTest` `10/10` (`webLoginReturns503AuthBusyWhenBulkheadSaturated`, `webRegisterReturns503AuthBusyWhenBulkheadSaturated`) & `LoadSheddingFilterTest` `3/3` pass (`c868c4d`).
- [x] **`T3.3`** *(Owner: TV3 | Depends on: `C2`, `T2.1` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Mở rộng `LoginIpFilter` + `LoginRateLimiter` bao phủ thêm `POST /api/auth/register` (`REGISTER_RATE_LIMITED`); hỗ trợ Redis shared quota; xử lý trusted `X-Forwarded-For` từ Gatekeeper.
  - **Evidence:** Tạo `RateLimitStore`, `InMemoryRateLimitStore`, `RedisRateLimitStore` (Lua script nguyên tử + fail-fast fallback), `ClientIpResolver` (HMAC-SHA256 `X-Gateway-Signature` + `X-Gateway-Timestamp`), mở rộng `LoginRateLimiter`/`LoginIpFilter` cho `/api/auth/register`; `LoginIpFilterTest` `3/3`, `RateLimiterTest` `4/4`, `RedisRateLimitStoreTest` `2/2`, `RedisCacheConfigurationTest` `4/4`, và `RedisRateLimitIntegrationTest` `1/1` trên Testcontainers `redis:7-alpine` pass (`a87b2ac`).
- [x] **`T3.4`** *(Owner: TV3 | Depends on: `T3.1`, `T3.3` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Thêm Micrometer metrics theo dõi `auth.bcrypt.active`, `auth.bcrypt.rejected.503`, `auth.rate_limit.429` qua `/actuator/metrics`.
  - **Evidence:** Gắn `MeterRegistry` vào `BulkheadPasswordHasher` & `LoginRateLimiter`, mở `health,metrics` trong `application.yml`, giới hạn `/actuator/metrics/**` cho `ADMIN`; `BulkheadPasswordHasherTest` `3/3`, `RateLimiterTest` `4/4`, `FoodCartSecurityTest` `10/10`, và `AuthIntegrationTest` `9/9` (`actuatorAuthMetricsAreExposedOnlyToAdmin` trên MySQL `8.4` Testcontainers) pass (`ce24de5`).
- [x] **`T3.5`** *(Owner: TV3 | Depends on: `C3`, `T3.1` | Status: `DONE` | LOG: `LOG-016` | Updated: `2026-12-05`)*: Bổ sung `LoadSheddingFilter` bảo vệ nhóm đọc thực đơn / đặt hàng khỏi bão auth.
  - **Evidence:** Tạo `LoadSheddingFilter` (`org.example.platform.web`, `${AUTH_MAX_IN_FLIGHT:16}`, metrics `auth.load_shedding.*`) gắn trước `LoginIpFilter` trên `publicAuth`; `LoadSheddingFilterTest` `3/3` (cắt bão auth `503 AUTH_BUSY`, `GET /api/foods` & `POST /api/orders` đi qua bình thường, `0` rò rỉ permit), full `.\mvnw.cmd test` `139/139` + `gatekeeper` `1/1` pass (`842e694`).

---

## Giai đoạn 3 — Tuần 3 (`Bước 3C` — 1 mục)

- [ ] **`T3.6`** *(Owner: TV3 | Depends on: `T3.1`, `T3.2`, `T3.3`, `T3.4`, `T3.5`, `T1.7` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Viết `AuthResilienceTest.java` mô phỏng flood login/register song song với `GET /api/foods`; viết **kịch bản k6 mixed-load** (tích hợp **k6 Retry Workload** của TV1 + đọc thực đơn + tìm kiếm + checkout tranh chấp + duplicate idempotency + auth flood) và **khung báo cáo phân tách `2xx` / `429` / `503` / tỷ lệ retry**.
  - **Evidence:** —

---

## Giai đoạn 4 — Tuần 4 (`Bước 4C` — 2 mục)

- [ ] **`V1`** *(Owner: TV3 | Depends on: `T4.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Độ trễ k6 trên Kaggle CPU (4 vCPU, 30 GB RAM, 50→200→500 VUs) đạt **`P95 < 500 ms`** và **`P99 < 1.200 ms`** trên tập request hợp lệ (so với baseline Phase 1: `P95 = 8,56 s`, `P99 = 10,02 s`).
  - **Evidence:** —
- [ ] **`V4`** *(Owner: TV3 | Depends on: `T3.6`, `T4.6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Tách biệt quá tải xác thực — báo cáo tách rõ `2xx` / `429` (quota) / `503 AUTH_BUSY` (overload), `0` rò rỉ permit `Semaphore`, luồng đọc thực đơn `GET /api/foods` giữ latency ổn định khi flood auth.
  - **Evidence:** —

---

## Giai đoạn 5 — Tuần 5 (`Bước 5A`, `Bước 5D` — 2 mục)

- [ ] **`E1`** *(Owner: TV3 | Depends on: `V6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Dựng harness/notebook đối chứng trên Kaggle & local chạy cùng cấu hình phần cứng cho cả **Phase 1 (`ed8be73`)** và **Phase 2** (hỗ trợ cờ bật/tắt `Cache-Aside`, `Bulkhead/LoadShedding`, `Gatekeeper`), tự động xuất báo cáo k6 **tách riêng từng endpoint & nhóm status (`2xx` / `429` / `503`)** và lưu snapshot telemetry nội bộ (`Actuator` `auth.bcrypt.*`, `byteme.retry.*`, Hikari, Tomcat, Redis `keyspace_hits`/`misses`, CPU/RAM).
  - **Evidence:** —
- [ ] **`E4`** *(Owner: TV3 | Depends on: `E1`, `V4` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thí nghiệm **Ablation Auth Bulkhead & Load Shedding** dùng `constant-arrival-rate` (bão `/api/auth/token` + `/api/auth/register` song song `GET /api/foods` + `POST /api/orders`), đối chiếu **tắt Bulkhead/LoadShedding (hoặc Phase 1)** vs **bật đầy đủ (`b=8`, `maxInFlight=16`, Rate Limit)**; chứng minh `GET /api/foods` giữ latency ổn định dưới SLO cùng số liệu `2xx`/`429`/`503 AUTH_BUSY`, `auth.bcrypt.active <= 8`, `0` rò rỉ permit.
  - **Evidence:** —
