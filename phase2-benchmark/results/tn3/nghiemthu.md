# Báo cáo Nghiệm thu Thí nghiệm TN3 — Auth Resilience (`base → v1_bulkhead → v2_ratelimit`)

- **Ngày lập báo cáo:** `2026-12-16`
- **Thành viên thực hiện:** `TV3` (nhánh `feat/tv3-tn3-3rounds`, bản cập nhật sạch `LOG-TV3-004`)
- **Hạ tầng đo:** Kaggle CPU (`4 vCPU / 30 GB RAM`), MySQL `8.4.10` (`innodb_buffer_pool_size=2G`, `max_connections=500`), Redis `7`, Java `21`, `k6 v0.54.0`, chế độ `direct` (`:8080`), `BYTEME_CACHE_ENABLED=false` (cô lập hoàn toàn khỏi biến cache TN2).
- **Đặc tả & tài liệu đối chiếu:**
  - Đặc tả TN3: [`docs/ThiNghiem/tn3-auth-resilience-spec.md`](../../../docs/ThiNghiem/tn3-auth-resilience-spec.md)
  - Chuẩn hợp đồng lỗi RFC 9110: [`docs/ThiNghiem/exception.md`](../../../docs/ThiNghiem/exception.md)
  - Báo cáo ma trận chỉ số Phase 2: [`docs/ThiNghiem/phase2-benchmark-metrics-report.md`](../../../docs/ThiNghiem/phase2-benchmark-metrics-report.md)
- **Kết luận nghiệm thu (`V3`):** **`PASS` (100% tiêu chí đạt, `18/18` file JSON sạch, `0` nhiễu tầng DB)**

---

## 1. Phạm vi Thí nghiệm & Thiết kế Cô lập 3 Vòng Sạch

Để khắc phục triệt để hiện tượng nhiễu tầng cơ sở dữ liệu (confounding) khi đối chiếu giữa các vòng và loại bỏ thành phần không kích hoạt trên môi trường đơn IP loopback Kaggle (`127.0.0.1`), bộ thí nghiệm TN3 được chuẩn hóa về **3 vòng lũy tiến sạch trên cùng một nền DB có khóa bi quan + Lock Ordering + Retry của `main` (`1542b0b`)**:

| Vòng | Nhánh / Commit Build | File JAR (`phase2-benchmark/dataset/jars/tn3/`) | SHA-256 (rút gọn) | Cấu hình Auth Resilience | `BYTEME_CACHE_ENABLED` | `BYTEME_RATE_LIMIT_REDIS_ENABLED` |
| :--- | :--- | :--- | :---: | :--- | :---: | :---: |
| **`base`** | `tn3/v0-base` (`3eeb1f3`) | `application-v0-base.jar` (`76,367,343` B) | `AA3A88E3…1CE2` | Nền `main` có khóa DB/Retry; tắt `4.1` Bulkhead (`BCryptPasswordHasher` trần), tắt `4.2` Register/Redis Rate Limit & HMAC IP, tắt `4.3` Load Shedding (`LoginIpFilter` in-memory chỉ phủ `/token`) | `false` | `false` |
| **`v1_bulkhead`** | `tn3/v1-bulkhead` (`cf99738`) | `application-v1-bulkhead.jar` (`76,367,506` B) | `B922453C…7BD2` | `base` **+ `4.1` `BulkheadPasswordHasher`** (`Semaphore(8)`, fail-fast `503 AUTH_BUSY` + `Retry-After` + `Cache-Control: no-store`, metrics `auth.bcrypt.*`) | `false` | `false` |
| **`v2_ratelimit`** | `tn3/v2-ratelimit` (`be80051`) | `application-v2-ratelimit.jar` (`76,367,914` B) | `0C77D20D…6D0` | `v1_bulkhead` **+ `4.2` Redis Rate Limit Lua + phủ `POST /api/auth/register` (`30/phút/IP`) + HMAC `ClientIpResolver`** (chặn giả mạo `X-Forwarded-For`), không gắn `LoadSheddingFilter` | `false` | `true` |

> **Ghi chú minh bạch về Mục `4.3 LoadSheddingFilter` (`AUTH_MAX_IN_FLIGHT=16`):**
> Trên môi trường chạy đơn máy Kaggle (`127.0.0.1`), `ClientIpResolver` chặn toàn bộ header `X-Forwarded-For` giả nên mọi request auth quy về 1 IP duy nhất; khi `4.2` Rate Limiting hoạt động, `>99%` bão auth bị chặn `429` trong `~15 ms` trước khi số request đồng thời có thể chạm ngưỡng `16`. Do đó, vòng `v3_shedding` được tinh gọn khỏi benchmark Kaggle để giữ bộ thí nghiệm TN3 thuần túy cô lập đúng 2 lớp có tín hiệu định lượng rõ ràng (`4.1` & `4.2`). Mã nguồn `LoadSheddingFilter` vẫn được **giữ nguyên trong `src/`** trên nhánh chính và được kiểm chứng độc lập bởi bộ kiểm thử tự động Tomcat thật: `LoadSheddingFilterTest` (`3/3`) và `AuthResilienceTest` (`3/3`, `T3.5` & `T3.6`).

- **Tải `full` cố định cả 3 vòng:** `k6 v0.54.0`, `ramping-vus` 3 phút (`20 → 80` trong `45s`, `80 → 200` trong `90s`, `200 → 0` trong `45s`, `gracefulRampDown = 10s`), `0` HTTP retry, không đặt `thresholds` để bảo toàn dữ liệu thô (`Pure Raw-Metrics`).
- **Phân bổ tải nền & bão auth:** `~60%` đọc thực đơn (`GET /api/foods`, `GET /api/foods/{id}`), `~10%` giỏ/đặt đơn (`POST /api/cart/items` + `POST /api/orders`), `~20%` bão đăng nhập (`200` hợp lệ, `401` sai mật khẩu, email không tồn tại kích hoạt `dummyHash`, spam hot-email kèm `X-Forwarded-For` giả), `~10%` bão đăng ký (tài khoản mới kèm `X-Forwarded-For` giả, trùng `409`, lệch mật khẩu `400`), kèm dò định kỳ RBAC `/actuator/metrics/{name}` (`ADMIN → 200`, `CUSTOMER → 403`).

---

## 2. Kiểm toán 18/18 JSON, Kế toán Request & Toàn vẹn Dữ liệu

Cả 3 vòng đều đạt `k6_returncode = 0`, `dropped_iterations = 0`, `setup_warnings = []` và `check_pass_rate = 100.0%` trên toàn bộ `7/7` endpoint (`225,054` tổng request):

| Hạng mục kiểm toán | `base` | `v1_bulkhead` | `v2_ratelimit` | Đánh giá |
| :--- | :---: | :---: | :---: | :---: |
| Số file JSON phân tích | `6/6` | `6/6` | `6/6` | **Đủ `18/18`** |
| `k6_returncode` / `dropped_iterations` / `setup_warnings` | `0 / 0 / []` | `0 / 0 / []` | `0 / 0 / []` | **Sạch tuyệt đối** |
| Tổng `http_reqs_total` (k6) | `63,813` | `74,980` | `86,261` | Tổng `225,054` |
| Tổng `tx_success + tx_rejected + tx_unknown` | `46,252 + 17,561 + 0 = 63,813` | `54,318 + 20,662 + 0 = 74,980` | `59,008 + 27,253 + 0 = 86,261` | **`diff = 0` (3/3)** |
| Số mẫu Actuator (`sample_count`) | `152` | `164` | `165` | — |
| `http_server_requests_delta` (Actuator) | `65,040` | `76,303` | `87,592` | — |
| Sai lệch Actuator (`delta - (k6 + 8*N + 11)`) | **`0`** | **`0`** | **`0`** | **`backend_biz / k6 = 1.0000` (`0` HTTP retry)** |
| `500_INTERNAL_ERROR` | **`0`** | **`0`** | **`0`** | **Không nhiễu DB** |
| `no_negative_stock` (SQL sống) | **`0`** | **`0`** | **`0`** | **An toàn kho** |
| `stock_conservation.total_abs_diff` (6 món, SQL sống) | **`0`** | **`0`** | **`0`** | **Bảo toàn tồn kho 100%** |
| `orders_match_k6_201` (`DB == k6`, `diff`) | `3,873 == 3,873` (`0`) | `4,612 == 4,612` (`0`) | `5,303 == 5,303` (`0`) | **Khớp 100%** |
| `registered_users_integrity` (`DB == k6`, `diff`) | `2,692 == 2,692` (`0`) | `3,070 == 3,070` (`0`) | `16 == 16` (`0`) | **Khớp 100%** |
| `foods_503_leak_total` / `orders_503_leak_total` | `0 / 0` | `0 / 0` | `0 / 0` | **Cô lập lỗi 100%** |
| `auth.bcrypt.rejected.503` (Actuator) vs `503_AUTH_BUSY` (k6) | `null` vs `0` | **`107 == 107`** | **`15 == 15`** | **Khớp 1:1** |
| `auth.rate_limit.429` (Actuator) vs tổng `429` (k6) | **`10,321 == 10,321`** | **`12,143 == 12,143`** | **`20,952 == 20,952`** | **Khớp 1:1** |
| `post_auth_bcrypt_active` (Permit leak sau tải) | `null` | **`0.0`** | **`0.0`** | **`0` rò rỉ permit** |
| Redis RL keys (`total / ip / email / keys_without_ttl`) | `0 / 0 / 0 / 0` | `0 / 0 / 0 / 0` | **`38 / 2 / 36 / 0`** | **`0` key thiếu TTL** |

> **Giải thích công thức đối soát Actuator (`diff = 0`):** Mỗi lần `TelemetrySampler` lấy mẫu gọi đúng `8` endpoint `/actuator/metrics/<name>` (`3` metric auth + `5` metric lõi); ngoài ra có `3` lệnh poll `pre_tagged_rl` trước k6 và `8` lệnh `post_actuator` sau k6 (đều đo giữa 2 mốc đọc `http.server.requests`), nên tổng lệnh poll cố định là `8 × sample_count + 11`. Cả `3/3` vòng khớp chính xác đến từng request đơn lẻ (`0` sai lệch).

---

## 3. Tiến hóa Hiệu năng & Phân tách Độ trễ Đuôi (`Base → +4.1 → +4.2`)

### 3.1. Tổng quan Thông lượng, Goodput & Độ trễ theo từng Endpoint (`p95 / p99 / p99.9`)

| Chỉ số / Endpoint | `base` | `v1_bulkhead` (`+4.1`) | `v2_ratelimit` (`+4.2`) | Cải thiện `base → v1` | Cải thiện `base → v2` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **Tổng `http_reqs_total`** | `63,813` | `74,980` | **`86,261`** | `+17.5%` | **`+35.2%`** |
| **Goodput `tx_success_total` (`2xx`)** | `46,252` | `54,318` | **`59,008`** | `+17.4%` | **`+27.6%`** |
| **Đơn hàng tạo thành công (`201`)** | `3,873` | `4,612` | **`5,303`** | `+19.1%` | **`+36.9%`** |
| **`foods_list`** `p95 / p99 / p99.9` (ms) | `519.0 / 799.8 / 1,223.9` | `366.0 / 589.1 / 963.2` | **`259.9 / 423.8 / 641.6`** | `-29.5%` (`p95`) | **`-49.9%` (`p95`) / `-47.0%` (`p99`)** |
| **`food_detail`** `p95 / p99 / p99.9` (ms) | `469.5 / 727.5 / 1,082.7` | `331.3 / 514.2 / 805.3` | **`201.8 / 342.8 / 545.0`** | `-29.4%` (`p95`) | **`-57.0%` (`p95`) / `-52.9%` (`p99`)** |
| **`cart_add`** `p95 / p99 / p99.9` (ms) | `650.0 / 963.0 / 1,467.5` | `490.4 / 737.8 / 1,088.0` | **`358.7 / 531.1 / 811.4`** | `-24.6%` (`p95`) | **`-44.8%` (`p95`) / `-44.8%` (`p99`)** |
| **`order_create`** `p95 / p99 / p99.9` (ms) | `569.1 / 839.7 / 1,222.2` | `409.7 / 605.9 / 866.8` | **`304.9 / 443.0 / 565.3`** | `-28.0%` (`p95`) | **`-46.4%` (`p95`) / `-47.2%` (`p99`)** |
| **`auth_register`** `p95 / p99 / p99.9` (ms) | `1,113.3 / 1,505.4 / 1,997.4` | `669.0 / 936.3 / 1,230.9` | **`16.2 / 33.2 / 563.6`** | `-39.9%` (`p95`) | **`-98.5%` (`p95`) / `-97.8%` (`p99`)** |
| **`auth_login`** `p95 / p99 / p99.9` (ms) | `30.7 / 116.2 / 589.5` | `15.3 / 39.1 / 368.2` | **`15.4 / 40.8 / 680.6`** | `-50.0%` (`p95`) | **`-49.7%` (`p95`)** |
| **`actuator_metrics`** `p95 / p99 / p99.9` (ms) | `34.9 / 62.9 / 121.5` | `18.3 / 33.2 / 58.1` | **`15.3 / 30.9 / 59.0`** | `-47.6%` (`p95`) | **`-56.3%` (`p95`)** |

### 3.2. Phân tách Phản hồi Bảo vệ Auth & Chống Spam

| Chỉ số Auth / Security | `base` | `v1_bulkhead` (`+4.1`) | `v2_ratelimit` (`+4.2`) |
| :--- | :---: | :---: | :---: |
| `429_LOGIN_RATE_LIMITED` (`login_ip` / `login_email`) | `10,321` (`10,321 / 0`) | `12,143` (`12,143 / 0`) | **`13,952`** (`13,951 / 1`) |
| `429_REGISTER_RATE_LIMITED` (`register_ip`) | `0` | `0` | **`7,000`** |
| `503_AUTH_BUSY` (Bulkhead fail-fast) | `0` | **`107`** | **`15`** |
| Tài khoản rác `/register` tạo mới (`201`) | `2,692` | `3,070` | **`16`** (`-99.4%` vs `base`) |
| Tổng request gắn `X-Forwarded-For` giả | `5,296` | `6,219` | **`7,264`** |
| Số khóa IP thực tế tạo trong Redis (`ip_keys`) | `0` (in-memory) | `0` (in-memory) | **`2`** (`login:127.0.0.1` & `register:127.0.0.1`) |
| `409_DB_DEADLOCK` (rò ra client sau Retry) | `4` (`0.08%` đơn) | `1` (`0.02%` đơn) | `4` (`0.06%` đơn) |

### 3.3. Chuỗi thời gian Tài nguyên Nội bộ (`telemetry_samples.json` — toàn phiên & cửa sổ đỉnh `[45s–135s]`)

| Metric Nội bộ (Actuator ~1s/mẫu) | `base` (`n=152`) | `v1_bulkhead` (`n=164`) | `v2_ratelimit` (`n=165`) | Xu hướng `base → v2` |
| :--- | :---: | :---: | :---: | :---: |
| `tomcat.threads.busy` trung bình toàn phiên | `46.4` | `38.1` (`-17.9%`) | **`27.5`** | **`-40.7%`** |
| `tomcat.threads.busy` trung bình cửa sổ đỉnh `[45–135s]` | `69.3` | `56.2` (`-18.9%`) | **`38.5`** | **`-44.4%`** |
| `tomcat.threads.busy` đỉnh (`max`) | `128` | `140` | **`107`** | **`-16.4%`** |
| `hikaricp.connections.pending` trung bình toàn phiên | `32.0` | `26.2` (`-18.1%`) | **`17.7`** | **`-44.7%`** |
| `hikaricp.connections.pending` trung bình đỉnh `[45–135s]` | `52.0` | `41.2` (`-20.8%`) | **`26.3`** | **`-49.4%`** |
| `hikaricp.connections.pending` đỉnh (`max`) | `113` | `121` | **`98`** | **`-13.3%`** |
| `hikaricp.connections.acquire` `MAX` (ms) | `1,774.0` | `1,534.1` (`-13.5%`) | **`774.5`** | **`-56.3%`** |
| `auth.bcrypt.active` trung bình / đỉnh | `null` | `2.70` / **`8`** | **`0.15`** / **`6`** | **`-94.4%` trung bình** |
| Tỷ lệ mẫu có BCrypt đang chạy (`auth.bcrypt.active > 0`) | `null` | `143/164` (`87.2%`) | **`5/165` (`3.0%`)** | **Giải phóng `97%` thời gian CPU** |

---

## 4. Phân tích Nhân quả — Tại sao từng Bước Cải tiến Tạo ra Bước nhảy Rõ rệt

1. **Vòng `base` (Không có `4.1` & `4.2` trên `/register`):** Dù tầng DB đã có khóa bi quan và Retry (nên `500 = 0`, `stock_conservation = 0`), lỗ hổng không giới hạn `/api/auth/register` cùng việc không giới hạn số luồng BCrypt đồng thời khiến hàng chục request đăng ký chạy BCrypt (`cost 10`) cùng lúc trên 4 vCPU. Kết quả là CPU bị nghẽn và tranh chấp ngữ cảnh (context switching) nặng: trung bình `69.3` thread Tomcat bị giữ trong cửa sổ đỉnh, kéo hàng đợi HikariCP lên trung bình `52.0` (đỉnh chờ kết nối `1,774 ms`), làm **dịch vụ vô tội** `GET /api/foods` bị vạ lây lên `p95 = 519.0 ms` (vượt ngưỡng `< 500 ms`) và `auth_register` vọt lên `p95 = 1,113.3 ms`.
2. **Bước `+4.1` (`v1_bulkhead` — `BulkheadPasswordHasher` `Semaphore(8)`):** Chỉ thêm đúng 1 thay đổi là chốt trần `8` phép BCrypt đồng thời và trả nhanh `503 AUTH_BUSY` (`107` lần khớp tuyệt đối với Actuator, `0` rò rỉ permit). Ngay lập tức:
   - Ngăn chặn tình trạng hàng chục luồng BCrypt tranh CPU cùng lúc → **`foods_list p95` giảm thẳng `-29.5%` (`519.0 → 366.0 ms`)**, vượt qua ngưỡng `< 500 ms` ngay từ bước `4.1`!
   - `order_create p95` giảm `-28.0%` (`569.1 → 409.7 ms`), `auth_register p95` giảm `-39.9%` (`1,113.3 → 669.0 ms`), tổng thông lượng tăng `+17.5%` và đơn hàng `201` tăng `+19.1%`.
   - Tuy nhiên, vì `/register` chưa có rate limit, BCrypt vẫn chạy liên tục trong **`87.2%` thời lượng test** (`143/164` mẫu, trung bình `2.70` permit active) và vẫn tạo ra `3,070` tài khoản rác vào bảng `users`.
3. **Bước `+4.2` (`v2_ratelimit` — Redis Rate Limit Lua + `/register` `30/phút/IP` + HMAC `ClientIpResolver`):**
   - **Cắt tận gốc bão `/register` tại tầng Filter trước khi vào BCrypt/DB:** `7,000` request đăng ký quá hạn bị chặn `429 REGISTER_RATE_LIMITED` chỉ trong `p95 = 16.2 ms` (`-98.5%` so với `base`), kéo số tài khoản rác từ `2,692` (`base`) / `3,070` (`v1`) xuống còn đúng **`16`** (`-99.4%`).
   - **Chống 100% giả mạo `X-Forwarded-For`:** Bất chấp `7,264` request gửi header `X-Forwarded-For` ngẫu nhiên (`203.0.113.x`, `198.51.100.x`), `ClientIpResolver` từ chối mọi header không có chữ ký HMAC hợp lệ → Redis chỉ xuất hiện đúng **`2` khóa IP** (`login:127.0.0.1`, `register:127.0.0.1`) và `0` khóa thiếu TTL.
   - **Hiệu ứng giải phóng CPU toàn hệ thống (Defense-in-Depth cùng `4.1`):** Bulkhead vẫn đứng chốt chặn đợt bùng phát đầu tiên (`15` lần `503 AUTH_BUSY` trước khi quota `30/phút` đóng cửa), sau đó `97%` thời lượng bài test không còn bị BCrypt chiếm CPU (`auth.bcrypt.active > 0` chỉ còn `5/165` mẫu, trung bình `0.15`). Nhờ đó:
     - `foods_list p95` giảm tiếp xuống **`259.9 ms`** (`-49.9%` so với `base`, gần bằng một nửa ngưỡng `500 ms`), `p99 = 423.8 ms` (thấp hơn `2.8×` ngưỡng `1,200 ms`).
     - `food_detail p95` giảm `-57.0%` (`469.5 → 201.8 ms`), `order_create p95` giảm `-46.4%` (`569.1 → 304.9 ms`).
     - `tomcat.threads.busy` trung bình cửa sổ đỉnh giảm `-44.4%` (`69.3 → 38.5`), `hikaricp.connections.pending` đỉnh giảm `-49.4%` (`52.0 → 26.3`), thời gian chờ mượn kết nối cực đại `acquire.MAX` giảm `-56.3%` (`1,774.0 → 774.5 ms`).
     - Lưu ý phụ: `lock_deadlocks` ở InnoDB tăng nhẹ theo tỷ lệ thuận với số đơn hàng xử lý thành công tăng `+36.9%` (`3,873 → 5,303` đơn), và cơ chế `TransientRetryExecutor` của TV1 đã tự phục hồi `>99.4%` deadlock nội bộ (chỉ `4/7,043` lệnh `order_create` trả `409 DB_DEADLOCK`, `0` lỗi `500`, `0` lệch kho).

---

## 5. Bảng Đối chiếu Tiêu chí Nghiệm thu (`V3`)

| # | Tiêu chí Nghiệm thu (`V3` / `tn3-auth-resilience-spec.md`) | Ngưỡng Yêu cầu | Kết quả Thực đo (`v2_ratelimit` & chuỗi 3 vòng) | Trạng thái |
| :-: | :--- | :--- | :--- | :---: |
| 1 | Đủ bộ artifact JSON phân tích sạch | `18/18` JSON (`3 × 6`), `k6_rc = 0`, `dropped_iterations = 0`, `setup_warnings = []` | `18/18` JSON hợp lệ, `0` dropped, `0` warnings ở `3/3` vòng | **PASS** |
| 2 | Không nhiễu tầng DB & Bảo toàn tồn kho | `500_INTERNAL_ERROR = 0`, `no_negative_stock = 0`, `stock_conservation = 0` (`3/3` vòng) | `500 = 0`, `no_negative_stock = 0`, `stock_conservation.total_abs_diff = 0` cả `3/3` vòng | **PASS** |
| 3 | Khớp kế toán request & `0` HTTP retry | `diff = 0`, `backend_biz / k6 = 1.0000` | `0` sai lệch Actuator ở cả `3/3` vòng (`65,040`, `76,303`, `87,592`) | **PASS** |
| 4 | Bảo vệ endpoint đọc thực đơn trong bão auth | `GET /api/foods` `p95 < 500 ms`, `p99 < 1,200 ms`, `foods_503_leak = 0`, `orders_503_leak = 0` | `foods_list`: `p95 = 259.9 ms`, `p99 = 423.8 ms`; `food_detail`: `p95 = 201.8 ms`, `p99 = 342.8 ms`; `0` rò `503` | **PASS** |
| 5 | Tách bạch phản hồi `2xx` / `429` / `503 AUTH_BUSY` & hợp đồng header | `check_pass_rate = 100%` (gồm `Retry-After` & `Cache-Control: no-store` trên mọi `429`/`503`) | `check_pass_rate = 100%` trên `7/7` endpoint; `2xx = 59,008`, `429 = 20,952` (`13,952` login + `7,000` register), `503 AUTH_BUSY = 15` (và `107` ở `v1`) | **PASS** |
| 6 | Không rò rỉ Semaphore permit & Không rò rỉ Redis key | `post auth.bcrypt.active == 0.0`, `keys_without_ttl == 0`, chặn giả `X-Forwarded-For` | `post auth.bcrypt.active = 0.0` (`v1`, `v2`), `keys_without_ttl = 0`, chỉ `2` khóa IP dù `7,264` XFF giả | **PASS** |
| 7 | Khớp toàn vẹn DB User & Order | `registered_users_integrity.diff = 0`, `orders_match_k6_201.diff = 0` | Khớp `0` sai lệch cả `3/3` vòng; tài khoản rác `/register` giảm `99.4%` (`2,692 → 16`) | **PASS** |
| 8 | Phạm vi `4.3 LoadSheddingFilter` (ngoài Kaggle đơn IP) | Bảo toàn mã nguồn `src/` & chứng minh bằng test Tomcat thật | `LoadSheddingFilterTest` (`3/3`) & `AuthResilienceTest` (`3/3`) pass (đã xác nhận ở `T3.5`, `T3.6`) | **PASS** |

---

## 6. Danh mục `18` Artifact JSON đã Export

- **Vòng `base` (`tn3/v0-base`, `application-v0-base.jar`):**
  [`run_result.json`](./base/run_result.json) · [`http_metrics.json`](./base/http_metrics.json) · [`baseline_state.json`](./base/baseline_state.json) · [`post_state.json`](./base/post_state.json) · [`telemetry_samples.json`](./base/telemetry_samples.json) · [`env_readiness.json`](./base/env_readiness.json)
- **Vòng `v1_bulkhead` (`tn3/v1-bulkhead`, `application-v1-bulkhead.jar`):**
  [`run_result.json`](./v1_bulkhead/run_result.json) · [`http_metrics.json`](./v1_bulkhead/http_metrics.json) · [`baseline_state.json`](./v1_bulkhead/baseline_state.json) · [`post_state.json`](./v1_bulkhead/post_state.json) · [`telemetry_samples.json`](./v1_bulkhead/telemetry_samples.json) · [`env_readiness.json`](./v1_bulkhead/env_readiness.json)
- **Vòng `v2_ratelimit` (`tn3/v2-ratelimit`, `application-v2-ratelimit.jar`):**
  [`run_result.json`](./v2_ratelimit/run_result.json) · [`http_metrics.json`](./v2_ratelimit/http_metrics.json) · [`baseline_state.json`](./v2_ratelimit/baseline_state.json) · [`post_state.json`](./v2_ratelimit/post_state.json) · [`telemetry_samples.json`](./v2_ratelimit/telemetry_samples.json) · [`env_readiness.json`](./v2_ratelimit/env_readiness.json)
