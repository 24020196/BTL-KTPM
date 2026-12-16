# Báo cáo Nghiệm thu Kết quả TN4 — Gatekeeper Edge & Kaggle Parity (`Base → +5.1 → +5.2 → +5.3`)

> [← Đặc tả kịch bản TN4](../../../docs/ThiNghiem/tn4-gatekeeper-parity-spec.md) · [Báo cáo thông số Phase 2](../../../docs/ThiNghiem/phase2-benchmark-metrics-report.md) · [Báo cáo Bảo mật](../../../docs/security-report.md) · [Workload Checklist](../../../docs/logs/workload-checklist.md) · [Changelog TV4](../../../docs/logs/tv4/changelog.md)

## Kết luận Nghiệm thu: `PASS` (`W4.7` & `V4`)

- **Phạm vi (Scope):** `API Integration / Edge Security & Full-Stack Parity` — phủ `6/6` nhóm route (`15/15` endpoint bao gồm mũi dò bypass `:8081`); vòng `base` chạy trực tiếp Backend `:8080` (`TOPOLOGY_MODE="direct"`), còn `v1_gateway` / `v2_filters` / `v3_parity` chạy `TOPOLOGY_MODE="gatekeeper"` (`gatekeeper.jar :8080` → `application.jar :8081`, MySQL `8.4`, Redis `7`) trên Kaggle CPU (`4 vCPU / 30 GB RAM`), `1 vòng = 1 bộ .jar` cô lập.
- **Mục tiêu (Objective):** Chứng minh tiến hóa `5.1` (tách cổng `byteme-gatekeeper` & cô lập bí mật khỏi tiến trình biên) → `5.2` (5 `GlobalFilter` biên `-500 → -100` cắt `100%` tải rác `413`/`429`/`401` tại biên + `InternalGatewayFilter` chặn bypass `:8081` bằng `403`, `0` edge retry) → `5.3` (hợp nhất Full Phase 2 + Redis Cache + Auth Resilience + Pessimistic Locking/Retry trên 4 tiến trình Kaggle vượt Baseline Phase 1 `P95 = 8,56 s`, `P99 = 10,02 s`, `~99 RPS`), kết hợp tái kiểm thử OWASP ZAP & BOLA `72` tổ hợp trên stack 4 container `compose.yaml`.
- **Mô hình tải (Workload):** Closed model `ramping-vus` 3 phút (`50 → 200 → 500 VUs` khớp Baseline Phase 1, `0` HTTP retry ở k6 & Gatekeeper, chế độ **Pure Raw-Metrics Collection** — xem [k6_tn4.js](../../dataset/scripts/tn4/k6_tn4.js) và [runner_tn4.py](../../dataset/scripts/tn4/runner_tn4.py)).
- **Kết quả tổng quát:** Đủ `24/24` JSON phân tích (`6` JSON/vòng, `setup_warnings = []`), `k6_returncode == 0` và `dropped_iterations == 0` ở cả `4/4` vòng trên tổng **`228,201` request**; khớp kế toán tuyệt đối `diff = +0` đến từng request trên cả `3/3` vòng Gatekeeper (`v1_gateway`, `v2_filters`, `v3_parity`). Vòng `v3_parity` đạt thông lượng **`74,097` reqs (`411.7 req/s` — gấp `4.16×` Baseline Phase 1 & `3.93×` `base`)**, cắt **`100%` (`19,544/19,544`)** tải rác `401`/`413`/`429` ngay tại biên (`0` chạm Backend), `backend_biz / k6 = 0.7135 <= 1.0` (`0` edge retry), `bypass_403 = 3,371` (`bypass_200 = 0`), `0` lỗi `500 INTERNAL_ERROR` & `0` lỗi `502`/`504`, `stock_conservation = 0` (`4,726/4,726` đơn khớp `diff = 0`), `check_pass_rate = 100%` trên `15/15` endpoint, và endpoint chậm nhất `cart_add` (`p95 = 1,773.7 ms`, `p99 = 2,529.9 ms`) thấp hơn `4.8×` ở `p95` và `4.0×` ở `p99` so với Baseline Phase 1; song hành cùng OWASP ZAP `FAIL-NEW = 0` (`High = 0`, `Medium = 0`) & BOLA `72/72` RBAC / `4/4` cross-owner PASS.

---

## 1. Kiểm toán Artifact & Tính hợp lệ Phép đo (`24/24` JSON)

| Vòng | File JSON | JAR thực thi (`env_readiness`) | `k6_rc` | `dropped_iterations` | `k6 http_reqs` | `Σ 15 endpoints` | `Backend biz reqs`\* | `backend / k6` | `diff` đối soát |
| :--- | :---: | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **`base`** | `6/6` | `application-v0-base.jar` *(direct `:8080`)* | `0` | **`0`** | `18,859` | `18,859` | `18,871` | `1.0006` | `+12`\*\* |
| **`v1_gateway`** | `6/6` | `application-v1-gateway.jar` + `gatekeeper-v1-passthrough.jar` | `0` | **`0`** | `55,283` | `55,283` | `54,022` | `0.9772` | **`0`** |
| **`v2_filters`** | `6/6` | `application-v2-filters.jar` + `gatekeeper-v2-filters.jar` | `0` | **`0`** | `79,962` | `79,962` | `56,922` | **`0.7119`** | **`0`** |
| **`v3_parity`** | `6/6` | `application-v3-parity.jar` + `gatekeeper-v3-parity.jar` | `0` | **`0`** | `74,097` | `74,097` | `52,866` | **`0.7135`** | **`0`** |

- **Đủ `24/24` JSON phân tích** tại `phase2-benchmark/results/tn4/{base,v1_gateway,v2_filters,v3_parity}/` gồm `run_result.json`, `http_metrics.json`, `baseline_state.json`, `post_state.json`, `telemetry_samples.json`, `env_readiness.json` (`0` file thiếu, `0` file thừa, `setup_warnings = []`, `http_metrics.json == run_result.http_metrics` trên cả `4/4` vòng).
- **Khớp kế toán hoàn toàn (`diff = 0`) trên toàn bộ `228,201` request ở client/k6:** trên cả `4/4` vòng, `tx_success_total + tx_rejected_expected_total + tx_unknown_error_total == http_reqs_total == Σ 15 endpoints`, `Σ by_error_code == tx_rejected_expected_total + tx_unknown_error_total`, và mọi `15/15` endpoint đều có `count > 0`.
- \*`Backend biz reqs = http_server_requests_delta - (sample_count × 12 + 20)`: loại trừ chính xác `12` lệnh poll `/actuator/metrics/**` mỗi mẫu của `TelemetrySampler` (`sample_count`: `46`, `70`, `73`, `84`), `8` lệnh `pre_cache_tagged` và `12` lệnh snapshot `pre/post_actuator` (1 lệnh từ `pre_actuator` được ghi nhận sau phép đọc `http.server.requests` thứ `12` + `11` lệnh đầu của `post_actuator`). Công thức đối soát từng vòng:
  - `v1_gateway`: `54,022 == 55,283 - 1,261 (health_local)` → **`diff = 0`** (mọi request còn lại kể cả `401`/body `>1MB`/`bypass` đều xuyên qua proxy vào Backend).
  - `v2_filters`: `56,922 == 79,962 - 21,231 (edge_cut: 3,624 [401] + 3,633 [413] + 13,974 [429_EDGE]) - 1,809 (health_local)` → **`diff = 0`** (`0` tải rác lọt qua Netty, `0` edge retry; `3,654` `bypass_probe` gọi thẳng `:8081` bị `InternalGatewayFilter` chặn `403` vẫn được đếm trong Backend `http.server.requests`).
  - `v3_parity`: `52,866 == 74,097 - 19,544 (edge_cut: 3,339 [401] + 3,346 [413] + 12,859 [429_EDGE]) - 1,687 (health_local)` → **`diff = 0`**, **`ratio = 0.7135 <= 1.0`**.
- \*\*Ở `base`, Tomcat bão hòa cục bộ `200/200` khiến `TelemetrySampler` có `8` khoảng chờ kéo dài `4.4s–22.5s` (gián đoạn đọc `metrics` tại mẫu `33–34`), nên `http_server_requests_delta` chênh `+12` call (`18,871` vs `18,859`, sai số `0.06%`, `dropped_iterations = 0`).

---

## 2. Bảng Đối chiếu Tiến hóa 4 Vòng (`Base → +5.1 → +5.2 → +5.3`)

Nguồn dữ liệu: [base/run_result.json](./base/run_result.json), [v1_gateway/run_result.json](./v1_gateway/run_result.json), [v2_filters/run_result.json](./v2_filters/run_result.json), [v3_parity/run_result.json](./v3_parity/run_result.json).

| Chỉ số / Tín hiệu | Vòng 0: `base` | Vòng 1: `v1_gateway` (`+5.1`) | Vòng 2: `v2_filters` (`+5.2`) | Vòng 3: `v3_parity` (`+5.3`) | Nhận định |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **Tổng thông lượng (`http_reqs` \| `req/s` TB)** | `18,859` \| `104.8` | `55,283` \| `307.1` | `79,962` \| `444.2` | **`74,097` \| `411.7`** | Gấp **`4.16×`** Phase 1 (`~99 RPS`) & **`3.93×`** `base` |
| **Mũi dò bypass (`200 exposed / 403 blocked`)** | **`805 / 0`** | **`2,519 / 0`** | **`0 / 3,654`** | **`0 / 3,371`** | Cô lập 100% cửa hậu `:8081` từ `+5.2` |
| **Nghẽn proxy biên (`502 / 504_GATEWAY_TIMEOUT`)** | `0 / 0` | **`0 / 24`** *(lộ ngẽn proxy)* | **`0 / 0`** | **`0 / 0`** | Triệt tiêu hoàn toàn timeout biên |
| **`500 INTERNAL_ERROR`** *(kèm `tx_unknown`)* | `30` (`30`) | `84` (`108` gồm `24` `504`) | `89` (`89`) | **`0` (`0`)** | Sạch `100%` ở bản tích hợp Phase 2 |
| **Cắt rác tại biên (`401 / 413 / 429_EDGE`)** | `0 / 0 / 0`\*(chạm DB)\* | `0 / 0 / 0`\*(chạm DB)\* | **`3,624 / 3,633 / 13,974`** (`21,231`) | **`3,339 / 3,346 / 12,859`** (`19,544`) | **`100%`** cắt tại biên (`0` chạm Backend) |
| **Pass-through Auth Backend (`429_LOGIN / 429_REG / 503_AUTH_BUSY`)** | `647 / 0 / 0` | `1,958 / 0 / 0` | `78 / 0 / 0` | **`20 / 10 / 7`** | Khớp `1:1` Micrometer (`30.0` / `7.0`), `0` edge retry |
| **`409_CONFLICT / 409_DB_DEADLOCK`** *(HTTP vs InnoDB)* | `15 / 715` (`715`) | `41 / 2,071` (`2,072`) | `84 / 3,744` (`3,744`) | **`0 / 0`** (`272`, tự phục hồi `100%`) | Khóa bi quan + Retry triệt tiêu lộ `409` |
| **`stock_conservation` (`total_abs_diff` \| `neg` \| `food4`)** | `685` \| `0` \| `50,000` | `2,050` \| `0` \| `50,000` | `3,251` \| `0` \| `50,000` | **`0` \| `0` \| `50,000`** | Không còn lost update / oversell |
| **`orders_match_k6_201` (`db / k6`, `diff`)** | `816 / 816` (`0`) | `2,291 / 2,290` (**`+1`**) | `2,643 / 2,643` (`0`) | **`4,726 / 4,726` (`0`)** | Gấp `5.8×` số đơn `base`, `0` lệch `504` |
| **`registered_users_integrity` (`db / k6`, `diff`)** | `173 / 173` (`0`) | `492 / 483` (**`+9`**) | `40 / 40` (`0`) | **`29 / 29` (`0`)** | Khớp tuyệt đối, chặn spam `/register` |
| **Payload `~700 KB` hợp lệ (`200 / sent`)** | `287 / 293` | `821 / 837` | `1,191 / 1,213` | **`1,131 / 1,131` (`100%`)** | Chịu tải `~700 KB` qua Heap filter không rơi gói |
| **`X-Correlation-Id` (`present / missing` \| `health_local`)** | `0 / 18,054` | `0 / 52,764` | `74,499 / 1,809` (`1,809`) | **`69,039 / 1,687`** (`1,687`) | `100%` tuyến qua filter có ID mới |
| **Post-round probes (`chunked_413` / `header_sanitization`)** | `400` / `false` | `400` / `false` | **`413` (`no-store`) / `true`** | **`413` (`no-store`) / `true`** | Chặn cả `Transfer-Encoding: chunked > 1 MB` |
| **Header giả (`spoofed`) / Redis (`edge / be / email / no_ttl`)** | `4,149` / `0/0/0/0` | `12,530` / `0/0/0/0` | `18,206` / **`2/0/0/0`** | `16,775` / **`2/2/16/0`** | Chống giả `XFF` 100%, `0` key rò TTL |
| **Backend JVM Memory (`peak → post` MB) / `gc_pause_cnt`** | `2,273.4 → 1,071.5` / `51` | `1,753.5 → 418.2` / `169` | **`613.7 → 344.0`** / `37` | **`618.3 → 580.9`** / `31` | Giảm **`-73%`** đỉnh RAM Backend nhờ cắt `>1MB` ở biên |
| **`peak_tomcat_busy` / `hikari active / pending`** | `200` / `10 / 149` | `200` / `10 / 189` | `200` / `10 / 190` | `200` / `10 / 190` | Pool DB `10` bão hòa ở `500 VUs` |
| **`auth.bcrypt.active` / `load_shedding.active` (`peak → post`)** | `N/A` | `N/A` | `N/A` | **`6.0 → 0.0` / `9.0 → 0.0`** | Trong ngưỡng `8` & `16`, **`0` permit leak** |

---

## 3. Phân tích Chẩn đoán 4 Phát hiện Cốt lõi (Root-Cause & Guardrails)

1. **`base` → `v1_gateway` (`+5.1`) chứng minh vì sao Monolith cần tách Gatekeeper và vì sao proxy rỗng chưa đủ:**
   - Ở `base` (Monolith direct `:8080`), cổng công khai giữ trực tiếp `private.pem`/`DB_*` (`bypass_200 = 805`) và toàn bộ tải rác (`878` JWT rác `401`, `878` payload `> 1 MB`, `2,431` search) đập thẳng vào **Tomcat & JVM Backend** (`backend_biz / k6 = 1.0006`): `edge_attack_413` lên tới **`p95 = 15,179.9 ms` / `p99 = 16,453.3 ms`**, đẩy `auth_register p95 = 10,542.3 ms`, `foods_list p95 = 5,598.5 ms`, `peak_jvm_memory_used = 2,273.4 MB`, thông lượng tụt còn `18,859` reqs (`104.8 req/s`), cùng `stock_conservation = 685` và `30` lỗi `500 INTERNAL_ERROR`.
   - Khi tách `gatekeeper.jar :8080` → `application.jar :8081` ở `v1_gateway` (`+5.1`), lớp biên chỉ giữ `public.pem` (`0` `private.pem`/`DB_*` — xác minh thêm trên `compose.yaml`) và tách tầng nhận kết nối sang Netty event-loop giúp thông lượng tăng `2.93×` (`55,283` reqs, `307.1 req/s`), `foods_list p95` giảm xuống `2,124.1 ms` và đỉnh RAM Backend giảm xuống `1,753.5 MB`. **Tuy nhiên, chỉ tách proxy pass-through chưa đủ**: vì chưa có 5 `GlobalFilter` biên nên toàn bộ `2,499` payload `> 1 MB`, `2,492` JWT rác và `7,517` search vẫn dội qua Netty vào Tomcat:
     - Đúng như dự báo trong [tn4-gatekeeper-parity-spec.md](../../../docs/ThiNghiem/tn4-gatekeeper-parity-spec.md#L68), xuất hiện **`24` lỗi `504_GATEWAY_TIMEOUT`** khi Backend trễ vượt `response-timeout: 5s` (gây **`+1` đơn `order_create`** — `2,291` DB vs `2,290` HTTP `201` — và **`+9` user `/register`** — `492` DB vs `483` HTTP `201` — do Backend vẫn commit sau khi Gatekeeper ngắt kết nối `504`), đồng thời cửa hậu `:8081` vẫn hở (`bypass_200 = 2,519`).

2. **`v2_filters` (`+5.2`) cắt `100%` tải rác tại biên (`diff = 0`), triệt tiêu `502`/`504`, khóa cửa hậu `:8081` & giảm `-73%` RAM Backend:**
   - Kích hoạt 5 `GlobalFilter` (`-500 → -100`) + `InternalGatewayFilter` tại `:8081`: **`504_GATEWAY_TIMEOUT` giảm `24 → 0`**, **`bypass_200` giảm `2,519 → 0`** (`bypass_403 = 3,654`), và trọn bộ **`21,231`** request tấn công biên (`3,624` `401_UNAUTHENTICATED` + `3,633` `413_PAYLOAD_TOO_LARGE` + `13,974` `429_EDGE_RATE_LIMITED`) bị cắt tức thì tại Gatekeeper (`backend_biz = 56,922`, **`diff = 0`** chạm Backend).
   - Xác minh đủ cả 2 probe sau vòng (`chunked_413_probe = 413 PAYLOAD_TOO_LARGE` có `Cache-Control: no-store`; `header_sanitization_probe.correlation_id_replaced = true`) và `100%` (`74,499/74,499`) request đi qua filter nhận `X-Correlation-Id` mới (riêng `1,809` `GET /actuator/health` phục vụ cục bộ bởi Spring Boot Actuator của Gatekeeper không đi qua `GlobalFilter`).
   - Do body `> 1 MB` không còn đi tới Tomcat/Jackson, đỉnh RAM Backend giảm **`-73%`** (`2,273.4 → 613.7 MB`) và số lần GC giảm từ `169 → 37`. Vẫn còn `stock_conservation = 3,251`, `409_DB_DEADLOCK = 3,744`, `500 = 89` vì Backend vòng `v2_filters` cố ý giữ nền Phase 1 để cô lập riêng hiệu quả tầng biên.

3. **`v3_parity` (`+5.3`) hợp nhất trọn Phase 2 với đối soát 1:1 hai tầng phòng vệ & `0` lỗi hệ thống:**
   - Trên `v3_parity`, mọi bất biến toàn vẹn & ổn định đều đạt tuyệt đối: **`500 INTERNAL_ERROR = 0`**, **`502/504 = 0`**, **`stock_conservation = 0`** (`foods` `{1,2,3,5,6}` diff `0`, `food 4` giữ `50,000`), **`orders_match_k6_201 = 4,726/4,726` (`diff = 0`)**, **`registered_users = 29/29` (`diff = 0`)**, **`check_pass_rate = 100%` trên `15/15` endpoint**, **`large_700kb_200 = 1,131/1,131` (`100%`)**, **`272/272` deadlock InnoDB tự phục hồi `100%`** (`409_DB_DEADLOCK = 0` ở client), và **`0` permit leak** (`auth.bcrypt.active = 0.0`, `auth.load_shedding.active = 0.0`).
   - **Khớp kế toán 2 tầng Auth (`EdgeRateLimitFilter` → `LoginIpFilter` → `BulkheadPasswordHasher`) đến từng request:**
     - `auth_login` (`2,667` reqs): `2,547` bị cắt `429_EDGE_RATE_LIMITED` tại Gatekeeper + `120` lọt qua tới Backend = `94` (`200`) + `20` (`429_LOGIN_RATE_LIMITED`) + `6` (`503_AUTH_BUSY`).
     - `auth_register` (`668` reqs): `628` bị cắt `429_EDGE_RATE_LIMITED` tại Gatekeeper + `40` lọt qua tới Backend = `29` (`201`) + `10` (`429_REGISTER_RATE_LIMITED`) + `1` (`503_AUTH_BUSY`).
     - Tổng `20 + 10 = 30 == auth.rate_limit.429` và `6 + 1 = 7 == auth.bcrypt.rejected.503`, chứng minh `0` edge retry (`backend_biz / k6 = 0.7135`, `diff = 0`) và pass-through nguyên vẹn mã `429`/`503`.
   - Chống giả mạo `16,775` header: Redis chỉ phát sinh đúng `20` key (`2` `edge_ip`, `2` `backend_ip`, `16` `email`) với **`keys_without_ttl = 0`**.

4. **Giải trình minh bạch đánh đổi độ trễ ở `500 VUs` (`v3_parity` thắng đậm Baseline Phase 1 nhưng nhóm DB-backed > `500 ms`):**
   - Đối chiếu trực tiếp tiêu chuẩn `V4` (**Baseline Phase 1**: `P95 = 8,560 ms`, `P99 = 10,020 ms`, `~99 RPS`), `v3_parity` đạt thông lượng **`411.7 req/s` (`4.16×`)**, endpoint chậm nhất toàn hệ là `cart_add` (`p95 = 1,773.7 ms` / `p99 = 2,529.9 ms` — thấp hơn **`4.8×`** ở `p95` và **`4.0×`** ở `p99`); đồng thời toàn bộ nhánh biên, tĩnh, search & auth đều giữ **`p95 = 75.4–441.1 ms < 500 ms`**.
   - Lý do gốc khiến `6` endpoint DB-backed (`foods_list 1,642.5 ms`, `food_detail 1,520.5 ms`, `food_update_admin 1,662.0 ms`, `order_create 1,679.9 ms`, `orders_list 1,728.8 ms`, `cart_add 1,773.7 ms`) ở ngưỡng `1.52–1.77 s` tại đỉnh `500 VUs`:
     1. **Nút thắt HikariCP (`maximumPoolSize = 10`) ở `500 VUs`:** `peak_tomcat_threads_busy = 200.0` và **`peak_hikaricp_connections_pending = 190.0`** khiến mọi transaction DB phải xếp hàng dài qua `10` kết nối.
     2. **Xóa toàn bộ cache thực đơn nhân tạo (`9.25` lần/giây):** Slot `food_update_admin` (`5%` lưu lượng = `1,665` lần `PUT /api/foods/4` trong `180s`) liên tục bắn `MenuChangedEvent` tăng `byteme:menu:meta:version` toàn cục, kéo `meta_list` cache hit xuống **`35.2%`** (`5,960` hit / `10,976` miss) và `meta_detail` xuống **`18.3%`** (`1,863` hit / `8,291` miss) — dù `stock_all` vẫn đạt `64.5%` (`3,842/2,118`) và `stock_one` đạt `87.5%` (`1,631/232`). Hệ quả là `19,267` lượt cache-miss cùng dồn vào `10` kết nối HikariCP đang gánh `13,516` lệnh ghi giỏ/đơn. *(Gợi ý sau Phase 2: nâng HikariCP pool lên `20–30` cho tải `500 VUs` và cân nhắc invalidation theo từng `foodId` cho detail cache.)*

---

## 4. Độ trễ Đuôi (`p95 / p99 / p99.9 ms`) trên `15/15` Endpoint

| Endpoint | `base` (`n` \| `p95 / p99 / p99.9`) | `v1_gateway` (`n` \| `p95 / p99 / p99.9`) | `v2_filters` (`n` \| `p95 / p99 / p99.9`) | `v3_parity` (`n` \| `p95 / p99 / p99.9`) | `v3_parity` `check_pass` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `GET /api/foods` (`foods_list`) | `4,225` \| `5,598.5 / 7,852.4 / 10,865.1` | `12,592` \| `2,124.1 / 3,051.9 / 4,329.4` | `18,268` \| `1,586.9 / 2,196.6 / 2,917.3` | **`16,936` \| `1,642.5 / 2,336.3 / 3,115.7`** | **`100%`** |
| `GET /api/foods/{id}` (`food_detail`) | `2,622` \| `5,684.9 / 7,838.4 / 10,646.1` | `7,551` \| `2,103.6 / 3,003.4 / 4,442.2` | `10,923` \| `1,565.5 / 2,194.2 / 3,061.6` | **`10,154` \| `1,520.5 / 2,044.5 / 2,720.5`** | **`100%`** |
| `GET /openapi.yaml` (`openapi_spec`) | `438` \| `2,370.7 / 2,746.0 / 2,961.5` | `1,264` \| `550.3 / 684.3 / 760.9` | `1,821` \| `452.0 / 629.0 / 808.4` | **`1,690` \| `441.1 / 495.9 / 545.9`** | **`100%`** |
| `GET /actuator/health` (`health_check`) | `443` \| `5,467.3 / 7,638.5 / 8,765.2` | `1,261` \| `162.0 / 255.1 / 368.3` | `1,809` \| `228.0 / 336.3 / 409.4` | **`1,687` \| `111.4 / 209.5 / 391.4`** | **`100%`** |
| `GET /api/foods/search` (`foods_search`) | `2,431` \| `5,684.9 / 7,703.1 / 10,352.6` | `7,517` \| `2,106.9 / 2,921.9 / 4,303.5` | `10,888` \| `265.4 / 791.9 / 1,722.3` | **`10,044` \| `164.1 / 883.7 / 2,028.2`** | **`100%`** |
| `POST /api/auth/token` (`auth_login`) | `689` \| `2,348.4 / 2,800.8 / 3,006.8` | `2,000` \| `567.4 / 1,540.1 / 2,271.0` | `2,915` \| `263.1 / 915.2 / 1,792.5` | **`2,667` \| `150.0 / 1,400.4 / 2,439.6`** | **`100%`** |
| `POST /api/auth/register` (`auth_register`) | `173` \| `10,542.3 / 11,887.7 / 14,863.0` | `492` \| `4,029.9 / 5,037.8 / 5,261.3` | `692` \| `629.6 / 1,544.3 / 1,830.9` | **`668` \| `198.3 / 1,650.1 / 2,929.7`** | **`100%`** |
| `POST /api/cart/items` (`cart_add`) | `1,773` \| `6,333.1 / 8,128.1 / 10,057.2` | `5,059` \| `2,301.9 / 3,187.2 / 4,514.3` | `7,254` \| `1,681.5 / 2,293.6 / 3,356.2` | **`6,758` \| `1,773.7 / 2,529.9 / 3,269.0`** | **`100%`** |
| `POST /api/orders` (`order_create`) | `1,773` \| `6,049.4 / 8,136.2 / 9,762.9` | `5,059` \| `2,326.4 / 3,224.5 / 4,454.4` | `7,254` \| `1,690.5 / 2,311.7 / 3,273.5` | **`6,758` \| `1,679.9 / 2,202.8 / 2,799.9`** | **`100%`** |
| `GET /api/orders` (`orders_list`) | `429` \| `6,017.9 / 7,688.3 / 14,149.4` | `1,247` \| `2,352.1 / 3,308.9 / 3,889.5` | `1,804` \| `1,694.2 / 2,360.4 / 3,516.0` | **`1,681` \| `1,728.8 / 2,238.8 / 2,703.1`** | **`100%`** |
| `PUT /api/foods/4` (`food_update_admin`) | `439` \| `6,789.0 / 8,437.0 / 10,825.0` | `1,245` \| `2,336.2 / 3,136.4 / 4,146.6` | `1,813` \| `1,673.5 / 2,408.6 / 3,205.4` | **`1,665` \| `1,662.0 / 2,204.9 / 2,864.9`** | **`100%`** |
| `GET /actuator/metrics/{name}` (`actuator_metrics`) | `863` \| `2,430.9 / 2,818.8 / 3,112.6` | `2,486` \| `545.7 / 674.0 / 740.4` | `3,610` \| `431.0 / 589.1 / 816.5` | **`3,333` \| `433.2 / 507.9 / 712.9`** | **`100%`** |
| `Edge Attack 401` (`edge_attack_401`) | `878` \| `2,373.3 / 2,789.1 / 2,989.7` | `2,492` \| `531.5 / 646.1 / 743.6` | `3,624` \| `157.5 / 249.3 / 367.3` | **`3,339` \| `75.4 / 149.8 / 264.9`** | **`100%`** |
| `Edge Attack 413 >1MB` (`edge_attack_413`) | `878` \| `15,179.9 / 16,453.3 / 17,730.8` | `2,499` \| `704.1 / 896.0 / 3,709.5` | `3,633` \| `163.3 / 247.5 / 345.7` | **`3,346` \| `78.9 / 142.7 / 241.8`** | **`100%`** |
| `Bypass Probe :8081` (`bypass_probe`) | `805` \| `5,676.2 / 7,701.0 / 8,962.6` | `2,519` \| `2,029.5 / 3,033.5 / 4,273.4` | `3,654` \| `288.1 / 343.0 / 407.8` | **`3,371` \| `417.3 / 462.6 / 530.4`** | **`100%`** |

---

## 5. Đối chiếu Tiêu chí Nghiệm thu `W4.7` & `V4`

| Hạng mục Nghiệm thu (`W4.7` & `V4`) | Ngưỡng Yêu cầu | Kết quả Thực đo | Trạng thái |
| :--- | :---: | :--- | :---: |
| Đủ `24` JSON phân tích (`4` vòng × `6` file) | `24/24` | `24/24` JSON sạch tại `phase2-benchmark/results/tn4/`, `setup_warnings = []` | **ĐẠT** |
| Tính hợp lệ bộ phát tải (`dropped_iterations`) | `0` trên `4/4` vòng | `0` (`base`, `v1_gateway`, `v2_filters`, `v3_parity`) | **ĐẠT** |
| `100%` tải rác (`413`/`429`/`401`) cắt tại biên | `0` chạm Backend | `v2_filters` (`21,231/21,231`, `diff=0`), `v3_parity` (`19,544/19,544`, `diff=0`) + `chunked_413_probe = 413 PAYLOAD_TOO_LARGE (no-store)` | **ĐẠT** |
| Chống bypass `:8081` & cô lập bí mật | Bypass trả `403`, chỉ `public.pem` | `bypass_403 = 3,371` (`bypass_200 = 0`) trên Kaggle + `403 FORBIDDEN` trên `internal-net` Docker (`0` `DB_*`/`private.pem`) | **ĐẠT** |
| `0` edge retry ở Gatekeeper & k6 | `backend_reqs / k6_reqs <= 1.0` | `v1_gateway` `0.9772`, `v2_filters` `0.7119`, `v3_parity` `0.7135` (`diff = 0` cả `3/3` vòng), pass-through `429`/`503` nguyên vẹn | **ĐẠT** |
| Toàn hệ vượt Baseline Phase 1 (`50 → 200 → 500 VUs`) | Thắng `P95 = 8,56 s`, `P99 = 10,02 s`, `~99 RPS` | `v3_parity` đạt `411.7 req/s` (`4.16×`), endpoint chậm nhất `cart_add` `p95 = 1,773.7 ms` / `p99 = 2,529.9 ms`, `0` `500`/`502`/`504`, `stock_conservation = 0` | **ĐẠT** |
| OWASP ZAP & BOLA trên stack 4 container | `0` lỗ hổng High/Medium mới, `72/72` RBAC | [zap-gatekeeper-api.md](../../../zap/phase2/zap-gatekeeper-api.md) (`PASS=119`, `FAIL-NEW=0`, `High=0`, `Medium=0`, `Low=1` `90004`), [bola-edge-audit.json](../../../zap/phase2/bola-edge-audit.json) (`72/72` RBAC, `4/4` cross-owner PASS), tổng hợp Mục `9` [security-report.md](../../../docs/security-report.md) | **ĐẠT** |
