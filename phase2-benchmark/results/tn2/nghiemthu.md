# Báo cáo Nghiệm thu Kết quả TN2 — Cache-Aside & Logical CQRS (`Base → +3.1 → +3.2`)

> [← Đặc tả kịch bản TN2](../../../docs/ThiNghiem/tn2-cache-cqrs-spec.md) · [Báo cáo thông số Phase 2](../../../docs/ThiNghiem/phase2-benchmark-metrics-report.md) · [Workload Checklist](../../../docs/logs/workload-checklist.md) · [Changelog TV1](../../../docs/logs/tv1/changelog.md) · [Changelog TV2](../../../docs/logs/tv2/changelog.md)

## Kết luận Nghiệm thu: `PASS` (`W4.3` & `V2` — đạt `6/6` tiêu chí `V2`)

- **Phạm vi (Scope):** `API Integration / Cache & Read Path` — phủ `9/9` endpoint bị tác động trực tiếp bởi mục `3.1`–`3.2` (cộng `POST /api/cart/items` phụ trợ tạo `8` nhóm metric trong `k6_tn2.js`, bỏ `GET /api/foods/search` vốn không thay đổi qua 3 vòng), `200` món / `4` danh mục, gọi trực tiếp Backend `http://127.0.0.1:8080` trên Kaggle CPU (`4 vCPU / 30 GB RAM`), MySQL `8.4`, Redis `7`, `BYTEME_CACHE_ENABLED` bật ở `v1_cache` / `v2_cqrs`, `1 vòng = 1 file .jar` cô lập.
- **Mục tiêu (Objective):** Cô lập biến số `3.1` Cache-Aside (`MenuItemView` + `stock` + `AFTER_COMMIT`) và `3.2` Logical CQRS (`MenuQueryService` không `@Transactional`), chứng minh cải tiến đường đọc đạt `menu_read p95 < 500 ms` / `p99 < 1.200 ms`, hit ratio `meta >= 95%`, giảm mạnh lượt mượn kết nối DB & `Com_commit`, giữ toàn vẹn SQL & đọc ngay sau ghi, và tắt Redis vẫn fallback trả `200`.
- **Mô hình tải (Workload):** Closed model `ramping-vus` 3 phút (`startVUs: 30` → `45s` lên `120 VUs` → `60s` lên `320 VUs` → giữ `75s`), mỗi VU một tài khoản khách riêng (`320` khách), `0` HTTP retry ở k6, chế độ **Pure Raw-Metrics Collection**. Chu kỳ `1000` slot cố định: xem thực đơn `97.9%` (`979` slot), đặt hàng `2.0%` (`20` slot rải đều `199` món `[1..3, 5..200]`), admin `0.1%` (`1` slot) — xem [k6_tn2.js](../../dataset/scripts/tn2/k6_tn2.js) và [runner_tn2.py](../../dataset/scripts/tn2/runner_tn2.py).
- **Kết quả tổng quát:** Đủ `18/18` JSON phân tích (`6` JSON/vòng, `setup_warnings = []`), `k6_returncode == 0` và `dropped_iterations == 0` ở cả `3/3` vòng trên tổng **`192,586` request**, khớp kế toán `backend_biz_reqs / k6_reqs == 1.0000` (`diff = +0` cả `3/3` vòng) và `0` lỗi `500 INTERNAL_ERROR`. Ở `v2_cqrs`, đường đọc đạt **`menu_read p95 = 496.88 ms < 500 ms` / `p99 = 695.82 ms < 1.200 ms`**, hit ratio **`meta_list = 95.98%` / `meta_detail = 96.30% >= 95%`**, **`Com_commit` giảm `-90.3%`** (`63,108 → 6,124`), **`Com_select` giảm `-76.8%`** (`105,107 → 24,430`), lượt mượn pool **`hikaricp.connections.acquire` giảm `-81.3%`** (`63,173 → 11,820`) với tổng thời gian mượn pool giảm **`-97.6%`** (`528.90s → 12.85s`) và **`peak_hikaricp_connections_pending = 0`** (`0/160` mẫu có pending), `0` lệch kho trên `199` món, `0/5` đọc giá cũ sau commit và pha tắt Redis `15s` đạt `0` lỗi `5xx` (`check_pass = 100%`).
- **Ghi chú phân vùng (`AGENTS.md` Mục 2.1):** Báo cáo nghiệm thu đợt đo Nhóm 2 này do `TV1` thực hiện (`LOG-TV1-035`, nối tiếp `LOG-TV1-033` & `LOG-TV1-034` trên nhánh `lam`); dòng `V2` (`Owner: TV2`) trong [workload-checklist.md](../../../docs/logs/workload-checklist.md) được giữ nguyên để `TV2` hoặc bước Consolidation `V5` chốt cập nhật.

---

## 1. Kiểm toán Artifact & Tính hợp lệ Phép đo (`18/18` JSON)

| Vòng | File JSON | JAR thực thi (`env_readiness`) | `foods_count` | `k6_rc` | `dropped_iterations` | `k6 http_reqs` | `Σ 8 endpoints` | `Backend biz reqs`\* | Tỷ lệ `backend / k6` |
| :--- | :---: | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **`base`** | `6/6` | `tn2/application-v0-base.jar` *(cache `false`)* | `200` | `0` | **`0`** | `63,246` | `63,246` | `63,246` | **`1.0000`** |
| **`v1_cache`** | `6/6` | `tn2/application-v1-cache.jar` *(cache `true`)* | `200` | `0` | **`0`** | `63,171` | `63,171` | `63,171` | **`1.0000`** |
| **`v2_cqrs`** | `6/6` | `tn2/application-v2-cqrs.jar` *(cache `true`)* | `200` | `0` | **`0`** | `66,169` | `66,169` | `66,169` | **`1.0000`** |

- **Đủ `18/18` JSON phân tích** tại `phase2-benchmark/results/tn2/{base,v1_cache,v2_cqrs}/` gồm `run_result.json`, `http_metrics.json`, `baseline_state.json`, `post_state.json`, `telemetry_samples.json`, `env_readiness.json` (`0` file thiếu, `0` file thừa, `setup_warnings = []`, `http_metrics.json == run_result.http_metrics` cả `3/3` vòng, `baseline_state` và `post_state` đủ `200` món). Các vòng chạy tuần tự lúc `11:24`, `11:29`, `11:34` UTC ngày `2026-12-16`.
- **Khớp kế toán tuyệt đối (`diff = 0`) trên toàn bộ `192,586` request:** trên cả `3/3` vòng, `tx_success_total + tx_rejected_expected_total + tx_unknown_error_total == http_reqs_total == Σ 8 endpoints`, `tx_rejected_expected_total + tx_unknown_error_total == Σ by_error_code`, `tx_unknown_error_total == 0`, và mọi `8/8` nhóm endpoint đều có `count > 0` (`menu_read` gồm `menu_list_total` + `menu_category_total` + `menu_detail_total` khớp `100%`).
- \*`Backend biz reqs = http_server_requests_delta - (sample_count × 7 + fixed_probe)`: loại trừ chính xác `7` lệnh poll `/actuator/metrics/**` mỗi mẫu của `TelemetrySampler` (`sample_count`: `159`, `160`, `160`) cùng các lệnh probe đầu/cuối vòng trong cửa sổ đo `http.server.requests` (`9` lệnh ở `base` do `fetch_cache_counters` dừng sau `1` probe `404`; `39` lệnh ở `v1_cache`/`v2_cqrs` gồm `16` pre + `16` post tagged cache counter + `7` pre/post actuator): chênh lệch **`+0` request** ở cả `3/3` vòng, xác nhận **`0` HTTP retry** ở client/k6.
- **Ba bản code cô lập đúng biến số TN2 (`LOG-TV1-033`):** `v0-base` (`e96ea04`) dựng từ `tn1/v2-order` (đã có `PESSIMISTIC_WRITE` + `Lock Ordering` của TV1, ánh xạ lỗi `exception.md` và mở `/actuator/metrics`, **không** có cache hay CQRS); `v1-cache` (`ebfb185`) = mã `main` **bọc thêm** `@Transactional(readOnly = true)` trên [MenuQueryService](../../../src/main/java/org/example/service/MenuQueryService.java) (bản **xấp xỉ** `+3.1` để tách riêng tác dụng của cache khỏi việc bỏ `@Transactional`); `v2-cqrs` (`d049f42`) = mã `main` hiện hành (`MenuQueryService` không `@Transactional`).

---

## 2. Bảng Đối chiếu Tiến hóa 3 Vòng (`Base → +3.1 → +3.2`)

Nguồn dữ liệu: [base/run_result.json](./base/run_result.json), [v1_cache/run_result.json](./v1_cache/run_result.json), [v2_cqrs/run_result.json](./v2_cqrs/run_result.json).

| Chỉ số / Tín hiệu | Vòng 0: `base` | Vòng 1: `v1_cache` (`+3.1`) | Vòng 2: `v2_cqrs` (`+3.2`) | Nhận định |
| :--- | :---: | :---: | :---: | :--- |
| **Tổng thông lượng (`http_reqs` \| `req/s` TB)** | `63,246` \| `351.4` | `63,171` \| `350.9` | **`66,169` \| `367.6`** (`+4.6%`) | Cao nhất ở `v2_cqrs` |
| **`menu_read` `p95` / `p99` / `p99.9` (ms)** | `494.90 / 714.58 / 1,101.85` | `529.65 / 730.31 / 991.11` | **`496.88 / 695.82 / 1,123.39`** | `v2` đạt `< 500 ms` / `< 1.200 ms` |
| **`server_req_avg_ms`** *(trên Backend)* | `23.27 ms` | `25.91 ms` | **`16.01 ms`** (`-31.2%` vs `base`) | Giảm `-38.2%` khi bỏ `@Transactional` |
| **Hit ratio `meta_list` / `meta_detail`** | `N/A` | `96.79% / 97.16%` | **`95.98% / 96.30%`** (`error=0`) | Đạt `>= 95%`, `0` lỗi Redis |
| **Hit ratio `stock_all` / `stock_one`** | `N/A` | `89.66% / 99.41%` | **`89.07% / 99.22%`** (`error=0`) | Tải đơn `2%` giúp `stock_all ~89%` |
| **MySQL `Com_select`** *(`Com_select / req`)* | `105,107` (`1.662`) | **`22,263`** (`0.352`, `-78.8%`) | **`24,430`** (`0.369`, `-76.8%`) | Giảm ~`4.5×` truy vấn `SELECT` |
| **MySQL `Com_commit`** *(`Com_commit / req`)* | `63,182` (`0.999`) | `63,108` (`0.999`) | **`6,124`** (`0.093`, **`-90.3%`**) | Đường đọc không còn `COMMIT` |
| **MySQL `Questions`** *(`Questions / req`)* | `423,484` (`6.696`) | `340,248` (`5.386`) | **`57,615`** (`0.871`, **`-86.4%`**) | Giảm mạnh `SET autocommit` & lệnh DB |
| **`hikaricp.connections.acquire`** *(`cnt \| /req \| total_s`)* | `63,049 \| 0.997 \| 390.59s` | `63,173 \| 1.000 \| 528.90s` | **`11,820 \| 0.179 \| 12.85s`** | Lượt mượn giảm **`-81.3%`**, chờ giảm **`-97.6%`** |
| **`peak_hikaricp_connections_active / pending`** *(mẫu `>0`)* | `10 / 29` (`40/159`) | `10 / 57` (`41/160`) | **`8 / 0`** (`0/160`) | Không bao giờ chạm trần pool `10` ở `v2` |
| **`peak_tomcat_threads_busy`** *(TB nửa sau)* | `54` (`10.7`) | `55` (`11.4`) | **`37`** (`7.8`) | Giảm áp lực giữ thread chờ DB |
| **`jvm.gc.pause`** *(`cnt \| total_s \| max_ms`)* | `48 \| 1.343s \| 102.0` | `60 \| 1.655s \| 70.0` | `59 \| 1.579s \| 79.0` | Đánh đổi JSON/Redis nhẹ (`+0.24s`/3 phút) |
| **Lỗi kỹ thuật & ứng dụng** *(`500 / 503 / 409_DEADLOCK / 400_EMPTY`)* | `0 / 0 / 1 / 1` | **`0 / 0 / 0 / 0`** | **`0 / 0 / 0 / 0`** | InnoDB `lock_deadlocks`: `1 / 2 / 1` |
| **Bất biến SQL** *(`neg \| stock_diff \| orders db/k6 \| food4 / dup \| life`)* | `0 \| 0 \| 1,216/1,216 \| Bánh mì bò / 0 \| 0/0` | `0 \| 0 \| 1,209/1,209 \| Bánh mì bò / 0 \| 0/0` | **`0 \| 0 \| 1,271/1,271 \| Bánh mì bò / 0 \| 0/0`** | Toàn vẹn tuyệt đối trên `199` món |
| **`read_after_write_probe`** *(đọc giá cũ)* | `0/5` | `0/5` | **`0/5`** | Cập nhật món `4` thấy ngay tức thì |
| **Pha tắt Redis `15s`** *(`50 VUs, 45s`)* | `N/A` | `7,863` reqs, `0` lỗi lạ/`5xx`, `p95=14.75ms`, `ping=true` | **`7,653` reqs, `0` lỗi lạ/`5xx`, `p95=30.36ms`, `ping=true`** | Fallback MySQL sạch `100%` |

---

## 3. Phân tích Chẩn đoán 4 Phát hiện Cốt lõi (Root-Cause & Guardrails)

1. **`base` → `v1_cache` (`+3.1`) chứng minh thực nghiệm anti-pattern đặt Cache-Aside bên trong `@Transactional`:**
   - Khi bật Cache-Aside ở `v1_cache`, hit ratio đạt ngay **`96.79%`** (`meta_list`) và **`97.16%`** (`meta_detail`), giúp **`Com_select` giảm `-78.8%`** (`105,107 → 22,263`) và `Questions` giảm `-19.7%` (`423,484 → 340,248`).
   - Tuy nhiên vì `MenuQueryService` vẫn bị bọc `@Transactional(readOnly = true)`, Spring vẫn mở giao dịch DB ở đầu mỗi request đọc thực đơn (kể cả khi `100%` hit Redis): **`Com_commit / req` giữ nguyên `0.999`**, **`hikaricp.connections.acquire / req` giữ nguyên `1.000`** (`63,173` lần), và vì mỗi request phải thực hiện thêm cả đọc/deserialized Redis trong lúc đang giữ kết nối DB nên tổng thời gian chờ/mượn pool tăng từ `390.59s → 528.90s`, **`peak_hikaricp_connections_pending` nhảy từ `29 → 57`**, làm `menu_read p95` tăng ngược từ `494.90 → 529.65 ms` (và `server_req_avg_ms` từ `23.27 → 25.91 ms`).

2. **`v1_cache` → `v2_cqrs` (`+3.2`) tạo bước nhảy dứt khoát khi tách Logical CQRS khỏi `@Transactional`:**
   - Khi bỏ `@Transactional` khỏi `MenuQueryService` ở `v2_cqrs`, toàn bộ các lượt cache hit được phục vụ hoàn toàn ngoài giao dịch DB:
     - **`Com_commit` giảm `-90.3%`** (`63,108 → 6,124`, từ `0.999` xuống **`0.093`/req** — chỉ còn các giao dịch ghi và một phần nhỏ lượt cache miss).
     - **`Questions` giảm `-83.1%`** (`340,248 → 57,615`, từ `5.386` xuống **`0.871`/req**).
     - **`hikaricp.connections.acquire` giảm `-81.3%`** (`63,173 → 11,820`), kéo tổng thời gian mượn pool giảm **`-97.6%`** (`528.90s → 12.85s`) và **`peak_hikaricp_connections_pending` bằng `0` trên toàn bộ `160/160` mẫu** (`peak_hikaricp_connections_active = 8 <= 10`). *(Lưu ý theo quy chuẩn Mục 5.2 [note.md](../../../docs/ThiNghiem/note.md): không lấy phép trừ `66,169 - 11,820` làm số request không chạm DB tuyệt đối vì 1 request miss `?categoryId=` mượn pool 2 lần; bất biến warm hit `delta = 0` cô lập thuộc phạm vi `MenuCacheAndQueryTest` ở `T2.6`.)*
     - **`peak_tomcat_threads_busy` giảm từ `55 → 37`**, **`server_req_avg_ms` giảm `-38.2%`** (`25.91 → 16.01 ms`), thông lượng tăng lên **`66,169` reqs (`367.6 req/s`)** và **`menu_read` đạt `p95 = 496.88 ms < 500 ms` / `p99 = 695.82 ms < 1.200 ms`** với `meta_list = 95.98%` / `meta_detail = 96.30%`.

3. **Toàn vẹn dữ liệu (`AFTER_COMMIT` + khóa TV1) & khả năng chịu lỗi khi mất Redis đạt `100%`:**
   - Trên cả `3/3` vòng, kiểm tra SQL sống xác nhận `0` tồn kho âm, **`stock_conservation = 0`** trên toàn bộ `199` món đặt được (`[1..3, 5..200]`), số đơn DB khớp tuyệt đối `k6 201` (`1,216`, `1,209`, `1,271`, `diff = 0`), tên món `4` giữ nguyên `"Bánh mì bò"` dù có `62`/`63`/`64` lần `PUT /api/foods/4` bị từ chối `409 FOOD_NAME_CONFLICT` trước khi phát sự kiện, và `read_after_write_probe = 0/5` ở cả `3/3` vòng xác nhận cập nhật hợp lệ được evict ngay sau commit *(cơ chế rollback sau khi phát sự kiện được kiểm chứng cô lập tại `MenuCacheAndQueryTest.rolledBackWritesLeaveTheCacheUntouched` ở `T2.6`)*.
   - Trong pha tắt/bật Redis (`50 VUs`, `45s`, tắt ở `15s` → bật lại ở `30s`): cả `v1_cache` (`7,863` reqs, `menu_read p95 = 14.75 ms`) và `v2_cqrs` (`7,653` reqs, `menu_read p95 = 30.36 ms`) đều đạt **`0` lỗi `5xx`**, **`0` `tx_unknown_error`**, `check_pass_rate = 100%`, và `redis_ping_after_restart = true` (đã khắc phục triệt để lỗi trùng tên `food_create` từ đợt đo cũ nhờ thêm `${PROFILE}`).

4. **Giải trình minh bạch về biên độ `menu_read p95` (`base 494.90 ms` vs `v2_cqrs 496.88 ms`, sát ngưỡng `500 ms`):**
   - Dù `server_req_avg_ms` của `v2_cqrs` giảm **`-31.2%`** so với `base` (`23.27 → 16.01 ms`), thông lượng tăng **`+4.6%`** (`351.4 → 367.6 req/s`) và `hikaricp.connections.pending = 0` tuyệt đối, `menu_read p95` đo từ phía client k6 ở `v2_cqrs` (`496.88 ms`) gần bằng `base` (`494.90 ms`) vì hai nguyên nhân cấu trúc:
     1. **Nút thắt đã dịch chuyển từ DB sang tuần tự hóa/giải mã JSON danh sách `50–200` món:** Trong `k6_tn2.js`, `62.5%` lượt đọc thực đơn là `GET /api/foods` (`200` món) hoặc `GET /api/foods?categoryId=...` (`50` món). Cả đường đọc từ MySQL lẫn đường đọc từ Redis đều phải dựng `List<FoodDto>` (`MenuItemView` + `stock`), tuần tự hóa Jackson ra HTTP JSON trên JVM và giải mã lại bằng `res.json()` trong `k6_common.js` trên mọi response.
     2. **Cộng hưởng CPU trên cùng máy `4 vCPU` Kaggle:** `v2_cqrs` phát tổng cộng `66,169` request (nhiều hơn `base` `2,923` request trong cùng `180s` ở `320 VUs`), trong khi cả k6 (`res.json()`), JVM Backend (Jackson + Lettuce), MySQL và Redis chia sẻ chung `4 vCPU` (trung bình CPU Backend nửa sau `32.9%` vs `30.6%` ở `base`, `jvm.gc.pause` `59` lần / `1.579s` vs `48` lần / `1.343s`), khiến độ trễ đuôi phía k6 (`p95`) dao động ở vùng `495–497 ms` thay vì giảm sâu như thời gian xử lý SQL thuần.

---

## 4. Độ trễ Đuôi (`p95 / p99 / p99.9 ms`) trên `8/8` Endpoint

| Endpoint | `base` (`n` \| `p95 / p99 / p99.9`) | `v1_cache` (`n` \| `p95 / p99 / p99.9`) | `v2_cqrs` (`n` \| `p95 / p99 / p99.9`) | `check_pass` (`3/3` vòng) |
| :--- | :---: | :---: | :---: | :---: |
| `GET /api/foods` + `?categoryId=` + `/{id}` (`menu_read`) | `59,548` \| `494.90 / 714.58 / 1,101.85` | `59,498` \| `529.65 / 730.31 / 991.11` | **`62,312` \| `496.88 / 695.82 / 1,123.39`** | **`100%`** |
| `POST /api/cart/items` (`cart_add`) | `1,623` \| `511.43 / 723.06 / 980.89` | `1,611` \| `521.74 / 730.87 / 981.16` | **`1,693` \| `501.57 / 713.88 / 999.21`** | **`100%`** |
| `POST /api/orders` (`order_create`) | `1,217` \| `368.37 / 524.09 / 709.85` | `1,209` \| `431.98 / 658.52 / 899.19` | **`1,271` \| `427.53 / 618.97 / 985.65`** | **`100%`** |
| `DELETE /api/orders/{id}` (`order_cancel`) | `305` \| `370.14 / 541.09 / 903.69` | `299` \| `411.00 / 495.72 / 624.54` | **`320` \| `469.91 / 678.82 / 777.15`** | **`100%`** |
| `PUT /api/orders/{id}/status` (`order_update_status`) | `305` \| `392.10 / 507.13 / 558.89` | `302` \| `382.87 / 573.46 / 807.21` | **`317` \| `396.44 / 572.02 / 746.00`** | **`100%`** |
| `POST /api/foods` (`food_create`) | `62` \| `442.60 / 552.22 / 665.75` | `63` \| `642.05 / 743.90 / 775.81` | **`64` \| `696.62 / 981.87 / 990.84`** | **`100%`** |
| `PUT /api/foods/{id}` (`food_update`) | `124` \| `365.14 / 440.98 / 500.66` | `126` \| `432.48 / 573.26 / 734.56` | **`128` \| `420.77 / 607.97 / 678.32`** | **`100%`** |
| `DELETE /api/foods/{id}` (`food_delete`) | `62` \| `431.29 / 461.92 / 462.32` | `63` \| `458.16 / 578.78 / 616.01` | **`64` \| `462.02 / 635.28 / 817.91`** | **`100%`** |

`http_fail_rate = 0` và `check_pass_rate = 100%` trên toàn bộ `8/8` nhóm endpoint của cả `3/3` vòng (`base`, `v1_cache`, `v2_cqrs`).

---

## 5. Đối chiếu Tiêu chí `W4.3` / `V2` & Ghi chú Minh bạch

| Hạng mục Nghiệm thu (`W4.3` & `V2`) | Ngưỡng Yêu cầu | Kết quả Thực đo | Trạng thái |
| :--- | :---: | :--- | :---: |
| Đủ `18` JSON phân tích (`3` vòng × `6` file) | `18/18` | `18/18` JSON sạch tại `phase2-benchmark/results/tn2/` (`setup_warnings = []`) | **ĐẠT** |
| Tính hợp lệ bộ phát tải (`dropped_iterations`) | `0` trên `3/3` vòng | `0` (`base`, `v1_cache`, `v2_cqrs`), `backend / k6 = 1.0000` (`diff = +0`) | **ĐẠT** |
| `v2_cqrs`: `menu_read` `p95` / `p99` | `< 500 ms` / `< 1.200 ms` | **`496.88 ms`** / **`695.82 ms`** | **ĐẠT** |
| `v2_cqrs`: hit ratio `meta` | `>= 95%` | **`95.98%`** (`meta_list`) / **`96.30%`** (`meta_detail`), `error = 0` | **ĐẠT** |
| Giảm áp lực pool DB & giao dịch đọc | Giảm rõ `hikari acquire`, `pending = 0`, giảm `Com_commit` | `hikari acquire` giảm `63,173 → 11,820` (`-81.3%`), `total_time` `-97.6%`, `peak_pending = 0`, `Com_commit` `-90.3%` | **ĐẠT** |
| Toàn vẹn dữ liệu & đọc ngay sau ghi | `0` lệch kho/đơn, `0/5` đọc giá cũ sau commit | `stock_conservation = 0`, `orders diff = 0`, tên món `4` giữ nguyên (`0` trùng tên), `read_after_write_probe = 0/5` | **ĐẠT** |
| Tắt Redis vẫn fallback trả `200` | `200`, `0` lỗi `5xx` | Pha tắt Redis `15s`: `7,653` reqs, `menu_read` `7,208/7,208` `200 OK` (`p95 = 30.36 ms`), `0` lỗi `5xx`, `0` lỗi lạ | **ĐẠT** |

### Ghi chú Minh bạch & Đề xuất sau Phase 2
1. **Tiến hóa từ đợt đo cũ (`28` món, `LOG-TV2-004`) sang đợt đo Nhóm 2 (`200` món, `LOG-TV1-033`):** Đợt đo cũ đặt `15%` đơn hàng dồn vào `3` món nóng với `v0-base` chưa có khóa TV1, làm `stock` bị xóa liên tục và `v0-base` gãy deadlock/lost-update. Đợt đo Nhóm 2 mở rộng thực đơn lên `200` món (`97.9%` đọc / `2.0%` đơn rải `199` món / `0.1%` admin), bỏ `menu_search` và dựng `v0-base` từ `tn1/v2-order` (có sẵn khóa TV1) để cô lập hoàn toàn biến số cache/CQRS và kiểm chứng sạch các tiêu chí tải thật của `V2` (tách riêng 2 bất biến white-box về `T2.6` theo Mục 5.3 [note.md](../../../docs/ThiNghiem/note.md)).
2. **Giải thích `1` `409_DB_DEADLOCK` & `1` `400_EMPTY_CART` ở `base` vs `0` ở `v1_cache`/`v2_cqrs`:** Do `tn2/v0-base` (`e96ea04`) dừng ở nhánh `tn1/v2-order` (chưa có `TransientRetryExecutor`), `1` deadlock InnoDB tại `base` trả thẳng `409 DB_DEADLOCK` (làm giỏ bị rỗng hoặc hủy lượt sau phát sinh `1` `400_EMPTY_CART`), trong khi `v1_cache` (`2` deadlock InnoDB) và `v2_cqrs` (`1` deadlock InnoDB) được `TransientRetryExecutor` tự phục hồi về `0` lỗi ở client.
3. **Tính xấp xỉ của `v1_cache` & giới hạn môi trường đo:** `tn2/v1-cache` là bản tái dựng xấp xỉ `+3.1` (bọc `@Transactional(readOnly = true)` lên `MenuQueryService` của `main`), và cả 4 tiến trình (`k6`, JVM Backend, MySQL `8.4`, Redis `7`) chạy chung trên `4 vCPU` Kaggle.
4. **Hướng tối ưu kế tiếp (ngoài phạm vi Phase 2):**
   - Bổ sung phân trang hoặc projection nhẹ cho `GET /api/foods` (khi danh sách đạt `200+` món) và bật nén HTTP `gzip` để giảm chi phí serialize/deserialize JSON trên CPU.
   - Tách bộ phát tải `k6` sang node riêng khi đo tải cao để loại bỏ chi phí `res.json()` của `k6` khỏi cùng `4 vCPU` của SUT.
