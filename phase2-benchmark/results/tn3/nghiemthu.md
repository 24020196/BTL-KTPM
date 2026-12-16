# Báo cáo Nghiệm thu Kết quả TN3 — Auth Resilience (`Base → +4.1 → +4.2 → +4.3`)

> [← Đặc tả kịch bản TN3](../../../docs/ThiNghiem/tn3-auth-resilience-spec.md) · [Báo cáo thông số Phase 2](../../../docs/ThiNghiem/phase2-benchmark-metrics-report.md) · [Workload Checklist](../../../docs/logs/workload-checklist.md) · [Changelog TV3](../../../docs/logs/tv3/changelog.md)

## Kết luận Nghiệm thu: `PASS` (`W4.5` & `V3`)

- **Phạm vi (Scope):** `API Integration / Resilience` — phủ `6/6` endpoint bị tác động bởi mục `4.1`–`4.3` (kèm `POST /api/cart/items` nạp giỏ cho `POST /api/orders`), gọi trực tiếp Backend `http://127.0.0.1:8080` trên Kaggle CPU (`4 vCPU / 30 GB RAM`), MySQL `8.4.10`, Redis `7`, `BYTEME_CACHE_ENABLED=false`, `1 vòng = 1 file .jar` cô lập.
- **Mục tiêu (Objective):** Chứng minh từng lớp phòng vệ xác thực (`4.1` Bulkhead `Semaphore(8)` → `4.2` Rate Limiting Redis + `/register` + HMAC `ClientIpResolver` → `4.3` `LoadSheddingFilter(16)`), kiểm chứng tách bạch `2xx` / `4xx` / `429` / `503 AUTH_BUSY`, `0` permit leak, `0` rò `503` sang `/api/foods` & `/api/orders`, và bảo vệ SLO đọc thực đơn (`p95 < 500 ms`, `p99 < 1.200 ms`) trong bão auth.
- **Mô hình tải (Workload):** Closed model `ramping-vus` 3 phút (`startVUs: 20` → `45s` lên `80 VUs` → `1m30s` lên `200 VUs` → `45s` hạ `0 VUs`, `0` HTTP retry ở k6, chế độ **Pure Raw-Metrics Collection** — xem [k6_tn3.js](../../dataset/scripts/tn3/k6_tn3.js) và [runner_tn3.py](../../dataset/scripts/tn3/runner_tn3.py)).
- **Kết quả tổng quát:** Đủ `24/24` JSON phân tích (`6` JSON/vòng), `k6_returncode == 0` và `dropped_iterations == 0` ở cả `4/4` vòng, tỷ lệ `backend_biz_reqs / k6_reqs == 1.0000` (`diff = +0` trên tổng `311,722` request); vòng `v3_shedding` đạt thông lượng **`95,945` reqs (`+60.6%` so với `base`)**, `GET /api/foods` giữ **`p95 = 170.1 ms` / `p99 = 288.3 ms`** (`0` lần `503`/`429`), `0` lỗi `500 INTERNAL_ERROR`, `check_pass_rate = 100%` trên `7/7` endpoint, `0` permit leak (`auth.bcrypt.active = 0`, `auth.load_shedding.active = 0`), và chặn đứng spam `/register` (`2,514 → 17` user mới) bất chấp `8,014` header `X-Forwarded-For` giả mạo.

---

## 1. Kiểm toán Artifact & Tính hợp lệ Phép đo (`24/24` JSON)

| Vòng | File JSON | JAR thực thi (`env_readiness`) | `k6_rc` | `dropped_iterations` | `k6 http_reqs` | `Σ 7 endpoints` | `Backend biz reqs`\* | Tỷ lệ `backend / k6` |
| :--- | :---: | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **`base`** | `6/6` | `tn3/application-v0-base.jar` | `0` | **`0`** | `59,739` | `59,739` | `59,739` | **`1.0000`** |
| **`v1_bulkhead`** | `6/6` | `tn3/application-v1-bulkhead.jar` | `0` | **`0`** | `63,250` | `63,250` | `63,250` | **`1.0000`** |
| **`v2_ratelimit`** | `6/6` | `tn3/application-v2-ratelimit.jar` | `0` | **`0`** | `92,788` | `92,788` | `92,788` | **`1.0000`** |
| **`v3_shedding`** | `6/6` | `tn3/application-v3-shedding.jar` | `0` | **`0`** | `95,945` | `95,945` | `95,945` | **`1.0000`** |

- **Đủ `24/24` JSON phân tích** tại `phase2-benchmark/results/tn3/{base,v1_bulkhead,v2_ratelimit,v3_shedding}/` gồm `run_result.json`, `http_metrics.json`, `baseline_state.json`, `post_state.json`, `telemetry_samples.json`, `env_readiness.json` (`0` file thiếu, `0` file thừa, `setup_warnings = []`).
- **Khớp kế toán tuyệt đối (`diff = 0`) trên toàn bộ `311,722` request:** trên cả `4/4` vòng, `tx_success_total + tx_rejected_expected_total + tx_unknown_error_total == http_reqs_total == Σ 7 endpoints`, `Σ by_error_code == tx_rejected_expected_total + tx_unknown_error_total`, `new_registered_users == k6_auth_register_201_total`, và `db_orders_count == k6_order_create_201_total`.
- \*`Backend biz reqs = http_server_requests_delta - (sample_count × 10 + 13)` (loại trừ chính xác `10` lệnh poll `/actuator/metrics/**` mỗi mẫu của `TelemetrySampler`, `3` lệnh đọc tagged counter `pre_tagged_rl` và `10` lệnh `post_actuator`): chênh lệch **`+0` request** ở cả `4/4` vòng (`sample_count`: `138`, `142`, `158`, `166`), chứng minh **`0` HTTP retry** ở client/k6.

---

## 2. Bảng Đối chiếu Tiến hóa 4 Vòng (`Base → +4.1 → +4.2 → +4.3`)

Nguồn dữ liệu: [base/run_result.json](./base/run_result.json), [v1_bulkhead/run_result.json](./v1_bulkhead/run_result.json), [v2_ratelimit/run_result.json](./v2_ratelimit/run_result.json), [v3_shedding/run_result.json](./v3_shedding/run_result.json).

| Chỉ số / Tín hiệu | Vòng 0: `base` | Vòng 1: `v1_bulkhead` (`+4.1`) | Vòng 2: `v2_ratelimit` (`+4.2`) | Vòng 3: `v3_shedding` (`+4.3`) | Nhận định |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **Tổng thông lượng (`http_reqs` / 3 phút)** | `59,739` | `63,250` (`+5.9%`) | `92,788` (`+55.3%`) | **`95,945` (`+60.6%`)** | Giải phóng CPU & thread pool rõ rệt |
| **`GET /api/foods` `p95` / `p99` / `p99.9` (ms)** | `587.7 / 881.7 / 1,275.6` *(vượt `500ms`)* | `505.6 / 731.0 / 1,049.1` *(còn sát `500ms`)* | `154.2 / 250.5 / 421.7` | **`170.1 / 288.3 / 480.3`** | Đạt sâu dưới SLO `< 500ms` / `< 1.200ms` |
| **`GET /api/foods/{id}` `p95` / `p99` (ms)** | `584.0 / 872.4` | `510.6 / 793.5` | `149.8 / 253.8` | **`132.0 / 231.2`** | Giảm `4.4×` ở `p95` so với `base` |
| **`foods_503_leak_total` / `orders_503_leak_total`** | `0 / 0` | `0 / 0` | `0 / 0` | **`0 / 0`** | Cô lập tuyệt đối khỏi `503 AUTH_BUSY` |
| **`peak_auth_bcrypt_active` → `post`** | `N/A` | **`8.0 → 0.0`** | **`8.0 → 0.0`** | **`8.0 → 0.0`** | Chặn chuẩn trần `8`, **`0` permit leak** |
| **`peak_auth_load_shedding_active` → `post`** | `N/A` | `N/A` | `N/A` | **`9.0 → 0.0`** | Trong biên `<= 16`, **`0` permit leak** |
| **`503 AUTH_BUSY`** *(k6 vs Micrometer `bcrypt + shed`)* | `0` (`N/A`) | **`323`** (`323 + N/A`) | **`19`** (`19 + N/A`) | **`17`** (`17 + 0`) | Khớp `1:1`, kèm `Retry-After` & `no-store` |
| **`429 LOGIN_RATE_LIMITED`** *(k6 / Micrometer `login_ip`)* | `9,655` (`N/A`) | `10,214` (`N/A`) | **`15,013`** (`15,013`) | **`15,543`** (`15,543`) | Chặn sớm trước BCrypt |
| **`429 REGISTER_RATE_LIMITED`** *(k6 / Micrometer `register_ip`)* | **`0`** *(thả nổi)* | **`0`** *(thả nổi)* | **`7,525`** (`7,525`) | **`7,788`** (`7,788`) | Chặn tuyệt đối spam `/register` |
| **User rác tạo mới DB (`new_registered_users`, `diff`)** | **`2,514`** (`diff=0`) | **`2,368`** (`diff=0`) | **`16`** (`diff=0`) | **`17`** (`diff=0`) | Giảm **`99.3%`** user rác (`<= 30/IP`) |
| **Header `X-Forwarded-For` giả / Redis `ip_keys` / `no_ttl`** | `4,941` / `0` / `0` | `5,247` / `0` / `0` | **`7,767` / `2` / `0`** | **`8,014` / `2` / `0`** | Bỏ qua `100%` XFF giả, `0` key rò TTL |
| **`POST /api/auth/register` `p95` / `p99` (ms)** | `1,417.6 / 1,857.3` | `1,057.8 / 1,492.1` | `23.0 / 50.3` | **`11.5 / 28.7`** | Giảm `123×` nhờ chặn sớm `429` |
| **`500 INTERNAL_ERROR`** *(lỗi đường nền chưa khóa DB)* | `281` | `357` | `460` | **`0`** | Sạch `100%` ở bản tích hợp Phase 2 |
| **`peak_tomcat_threads_busy`** *(trần `200`)* | `137` | `134` | `103` | **`94`** (`47.0%`) | Giảm liên tục qua cả 4 vòng |
| **`peak_hikaricp_connections_pending`** | `129` | `114` | `92` | **`85`** | Giảm mạnh hàng đợi DB khi cắt bão auth |

---

## 3. Phân tích Chẩn đoán 3 Phát hiện Cốt lõi (Root-Cause & Guardrails)

1. **Vòng 0 (`base`) → Vòng 1 (`v1_bulkhead`, `+4.1`) chứng minh Bulkhead giảm tải CPU nhưng chưa đủ khi `/register` thả nổi:**
   - Ở `base`, không có giới hạn BCrypt và `/register` thả nổi (`429_REGISTER_RATE_LIMITED = 0`) cho chèn tới **`2,514` tài khoản rác**, đẩy `auth_register p95 = 1,417.6 ms`, `peak_tomcat_threads_busy = 137`, và kéo trượt `GET /api/foods` lên **`p95 = 587.7 ms`** (vượt SLO `< 500 ms`) / `p99.9 = 1,275.6 ms`.
   - Khi bật **`BulkheadPasswordHasher(8)`** ở `v1_bulkhead`, hệ thống giữ chuẩn trần `peak_auth_bcrypt_active = 8.0` (`post = 0.0`, `0` permit leak), cắt **`323`** lượt tràn bằng `503 AUTH_BUSY` (`auth.bcrypt.rejected.503 = 323.0`) và kéo `foods_list p95` giảm từ `587.7 → 505.6 ms`, `p99` từ `881.7 → 731.0 ms`.
   - Tuy nhiên đúng như dự báo guardrail trên máy `4 vCPU`: khi spam `/register` vẫn chưa bị giới hạn (`2,368` user rác tiếp tục được băm BCrypt), `8` luồng BCrypt chạy liên tục trên `4 vCPU` vẫn giữ `GET /api/foods p95 = 505.6 ms` sát ngưỡng `500 ms`.

2. **Vòng 2 (`v2_ratelimit`, `+4.2`) tạo bước nhảy quyết định & chứng minh chống giả mạo `X-Forwarded-For` 100%:**
   - Khi bật `LoginIpFilter` + `LoginRateLimiter` trên Redis Lua bảo vệ cả `/register` (`30/900s`) và `ClientIpResolver` (xác thực HMAC-SHA256):
     - Tổng cộng **`22,538`** request spam bị chặn tức thì bằng `429` (`15,013 LOGIN_RATE_LIMITED` + `7,525 REGISTER_RATE_LIMITED`, khớp tuyệt đối `auth.rate_limit.429 = 22,538.0`), giảm số user rác từ `2,368` xuống **`16`** (`<= 30/IP`) và giảm `503 AUTH_BUSY` tại Bulkhead từ `323 → 19`.
     - Mặc dù k6 gửi tới **`7,767`** header `X-Forwarded-For` giả (`203.0.113.*`, `198.51.100.*`) không kèm chữ ký HMAC, Redis chỉ tồn tại đúng **`2` IP key** (`byteme:rl:ip:login:127.0.0.1` & `byteme:rl:ip:register:127.0.0.1`) với **`keys_without_ttl = 0`**, chứng minh không thể né quota bằng xoay header.
     - Kết quả trực tiếp: thông lượng tăng `+46.7%` (`63,250 → 92,788` reqs) và `GET /api/foods` giảm mạnh `3.3×` xuống **`p95 = 154.2 ms`**, **`p99 = 250.5 ms`**.

3. **Vòng 3 (`v3_shedding`, `+4.3`) hợp nhất trọn lớp bảo vệ & giải thích minh bạch `auth.load_shedding.rejected.503 = 0`:**
   - Trên `v3_shedding`, hệ thống đạt thông lượng cao nhất (**`95,945` reqs**, **`6,089` đơn hàng** khớp `diff=0`), `0` lỗi `500 INTERNAL_ERROR` (khác với `281`/`357`/`460` ở `v0`–`v2` vốn nhánh từ Phase 1 chưa có khóa bi quan giỏ hàng của TV1), `check_pass_rate = 100%` trên cả `7/7` endpoint, `peak_tomcat_threads_busy` giảm còn `94 / 200`, `GET /api/foods` giữ **`p95 = 170.1 ms` / `p99 = 288.3 ms`**, `GET /api/foods/{id}` giữ **`p95 = 132.0 ms` / `p99 = 231.2 ms`**, và **`0` permit leak** ở cả hai Semaphore (`auth.bcrypt.active = 0.0`, `auth.load_shedding.active = 0.0`).
   - **Ghi chú minh bạch về `auth.load_shedding.rejected.503 = 0.0` (`peak = 9.0 / 16`):** Vì bài đo bắn từ loopback đơn IP `127.0.0.1` và `ClientIpResolver` đã chặn đứng toàn bộ `8,014` header `X-Forwarded-For` giả, ngay sau cửa sổ khởi đầu (`100` login + `30` register), `LoginIpFilter` (Redis Lua `~1ms`) cắt nhanh phần lớn bão auth trong `p95 = 11.5–11.9 ms`, nên số luồng auth in-flight thực tế chỉ lên đỉnh `9.0` (chưa vượt trần `16` của `LoadSheddingFilter`); riêng đợt burst khởi đầu chạm `BulkheadPasswordHasher(8)` cắt `17` lượt `503 AUTH_BUSY`. Với kịch bản burst phân tán đa IP vượt `16` in-flight, cơ chế `LoadSheddingFilter` đã được kiểm chứng trực tiếp bằng Tomcat thật trong `AuthResilienceTest` (`3/3` pass) và `LoadSheddingFilterTest` (`3/3` pass).

---

## 4. Độ trễ Đuôi (`p95 / p99 / p99.9 ms`) trên `7/7` Endpoint

| Endpoint | `base` (`n` \| `p95 / p99 / p99.9`) | `v1_bulkhead` (`n` \| `p95 / p99 / p99.9`) | `v2_ratelimit` (`n` \| `p95 / p99 / p99.9`) | `v3_shedding` (`n` \| `p95 / p99 / p99.9`) | `v3_shedding` `check_pass` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `GET /api/foods` (`foods_list`) | `19,473` \| `587.7 / 881.7 / 1,275.6` | `20,635` \| `505.6 / 731.0 / 1,049.1` | `30,285` \| `154.2 / 250.5 / 421.7` | **`31,294` \| `170.1 / 288.3 / 480.3`** | **`100%`** |
| `GET /api/foods/{id}` (`food_detail`) | `9,740` \| `584.0 / 872.4 / 1,329.0` | `10,311` \| `510.6 / 793.5 / 1,111.5` | `15,141` \| `149.8 / 253.8 / 408.7` | **`15,655` \| `132.0 / 231.2 / 371.9`** | **`100%`** |
| `POST /api/cart/items` (`cart_add`) | `4,870` \| `668.6 / 956.9 / 1,451.1` | `5,156` \| `578.0 / 846.3 / 1,220.5` | `7,571` \| `209.0 / 321.3 / 885.4` | **`7,834` \| `257.8 / 409.6 / 665.7`** | **`100%`** |
| `POST /api/orders` (`order_create`) | `4,870` \| `685.9 / 993.0 / 1,316.3` | `5,156` \| `593.9 / 854.6 / 1,289.1` | `7,571` \| `238.7 / 333.2 / 486.0` | **`7,834` \| `215.6 / 316.5 / 441.0`** | **`100%`** |
| `POST /api/auth/token` (`auth_login`) | `9,738` \| `41.9 / 138.9 / 758.4` | `10,297` \| `40.9 / 122.4 / 497.4` | `15,113` \| `22.8 / 60.2 / 586.3` | **`15,643` \| `11.9 / 39.5 / 502.2`** | **`100%`** |
| `POST /api/auth/register` (`auth_register`) | `4,878` \| `1,417.6 / 1,857.3 / 2,381.4` | `5,160` \| `1,057.8 / 1,492.1 / 2,069.4` | `7,555` \| `23.0 / 50.3 / 484.5` | **`7,818` \| `11.5 / 28.7 / 418.6`** | **`100%`** |
| `GET /actuator/metrics/{name}` (`actuator_metrics`) | `6,170` \| `47.3 / 81.0 / 138.6` | `6,535` \| `44.8 / 80.4 / 162.0` | `9,552` \| `21.6 / 42.0 / 78.5` | **`9,867` \| `11.1 / 22.7 / 59.1`** | **`100%`** |

---

## 5. Đối chiếu Tiêu chí Nghiệm thu `W4.5` & `V3`

| Hạng mục Nghiệm thu (`W4.5` & `V3`) | Ngưỡng Yêu cầu | Kết quả Thực đo | Trạng thái |
| :--- | :---: | :--- | :---: |
| Đủ `24` JSON phân tích (`4` vòng × `6` file) | `24/24` | `24/24` JSON sạch tại `phase2-benchmark/results/tn3/` | **ĐẠT** |
| Tính hợp lệ bộ phát tải (`dropped_iterations`) | `0` trên `4/4` vòng | `0` (`base`, `v1_bulkhead`, `v2_ratelimit`, `v3_shedding`) | **ĐẠT** |
| `0` HTTP retry ở client/k6 | `backend / k6 == 1.0` | `1.0000` (`diff = +0` trên `311,722` reqs cả `4/4` vòng) | **ĐẠT** |
| `v3_shedding`: tách bạch `2xx` / `429` / `503 AUTH_BUSY` | Rõ ràng, kèm `Retry-After` & `no-store`, `0` `500` | `2xx=65,806`, `429=23,331`, `503 AUTH_BUSY=17`, `500=0`, `check_pass=100%` | **ĐẠT** |
| `v3_shedding`: `0` permit leak sau tải | `auth.bcrypt.active == 0` & `auth.load_shedding.active == 0` | `0.0` và `0.0` (đỉnh `8.0 <= 8` và `9.0 <= 16`) | **ĐẠT** |
| `v3_shedding`: bảo vệ `GET /api/foods` trong bão auth | `p95 < 500 ms`, `p99 < 1.200 ms`, `0` lần `503` | `p95 = 170.1 ms`, `p99 = 288.3 ms`, `foods_503_leak = 0`, `orders_503_leak = 0` | **ĐẠT** |
| Chống giả `X-Forwarded-For` & Redis TTL sạch | Không né quota IP, `keys_without_ttl == 0` | `8,014` XFF giả chỉ tạo `2` IP key, `17` user mới (`<= 30/IP`), `keys_without_ttl = 0` | **ĐẠT** |
