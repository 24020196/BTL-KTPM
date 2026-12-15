# Báo cáo Nghiệm thu Kết quả TN1 — Concurrency & Retry (`Base → +2.1 → +2.2 → +2.3`)

> [← Đặc tả kịch bản TN1](../../../docs/ThiNghiem/tn1-concurrency-retry-spec.md) · [Báo cáo thông số Phase 2](../../../docs/ThiNghiem/phase2-benchmark-metrics-report.md) · [Workload Checklist](../../../docs/logs/workload-checklist.md) · [Changelog TV1](../../../docs/logs/tv1/changelog.md)

## Kết luận Nghiệm thu: `PASS` (`W4.1` & `V1`)

- **Phạm vi (Scope):** `API Integration` — phủ `9/9` endpoint ghi chịu tranh chấp của mục `2.1`–`2.3`, gọi trực tiếp Backend `http://127.0.0.1:8080` trên Kaggle CPU (`4 vCPU / 30 GB RAM`), MySQL `8.4`, `1 vòng = 1 file .jar` cô lập.
- **Mục tiêu (Objective):** Kiểm chứng toàn vẹn dữ liệu đồng thời (`5/5` bất biến SQL sống), phân tách nguyên nhân gốc `(HTTP Status, JSON code)` theo RFC 9110, kiểm chứng `0` HTTP retry và đánh giá đánh đổi độ trễ đuôi (`p95`/`p99`/`p99.9`) giữa 4 vòng.
- **Mô hình tải (Workload):** `Average-Load` hình thang 3 chặng (`ramping-vus`: `0 → 55 VUs` trong `30s` → giữ `55 VUs` trong `2m` → `55 → 0 VUs` trong `30s`, tổng `3 phút`, `0` HTTP retry ở k6 — xem [k6_tn1.js](../../dataset/scripts/tn1/k6_tn1.js) và [runner_tn1.py](../../dataset/scripts/tn1/runner_tn1.py)).
- **Kết quả tổng quát:** Đủ `24/24` JSON phân tích (`6` JSON/vòng), `dropped_iterations == 0` ở cả `4/4` vòng, tỷ lệ `backend_biz_reqs / k6_reqs == 1.0000`, `0` lỗi `500 INTERNAL_ERROR` từ Vòng 1 trở đi, vòng `v3_retry` đạt `5/5` bất biến SQL sống và tự phục hồi `13/13` (`100%`) xung đột deadlock ở tầng DB mà không tạo đơn trùng và không retry nhầm lỗi nghiệp vụ `4xx`.

---

## 1. Kiểm toán Artifact & Tính hợp lệ Phép đo (`24/24` JSON)

| Vòng | File JSON | JAR thực thi (`env_readiness`) | `k6_rc` | `dropped_iterations` | `k6 http_reqs` | `Σ 9 endpoints` | `Backend biz reqs`\* | Tỷ lệ `backend / k6` |
| :--- | :---: | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **`base`** | `6/6` | `tn1/application-v0-base.jar` | `0` | **`0`** | `43,062` | `43,062` | `43,062` | **`1.0000`** |
| **`v1_lock`** | `6/6` | `tn1/application-v1-lock.jar` | `0` | **`0`** | `46,655` | `46,655` | `46,655` | **`1.0000`** |
| **`v2_order`** | `6/6` | `tn1/application-v2-order.jar` | `0` | **`0`** | `29,140` | `29,140` | `29,140` | **`1.0000`** |
| **`v3_retry`** | `6/6` | `tn1/application-v3-retry.jar` | `0` | **`0`** | `38,164` | `38,164` | `38,164` | **`1.0000`** |

- **Đủ `24/24` JSON phân tích** tại `phase2-benchmark/results/tn1/{base,v1_lock,v2_order,v3_retry}/` gồm `run_result.json`, `http_metrics.json`, `baseline_state.json`, `post_state.json`, `telemetry_samples.json`, `env_readiness.json` (`0` file thiếu, `0` file thừa, `setup_warnings = []`).
- **Khớp kế toán tuyệt đối (`diff = 0`) trên toàn bộ `157,021` request:** trên cả 4 vòng, `tx_success_total + tx_rejected_expected_total + tx_unknown_error_total == http_reqs_total == Σ 9 endpoints`, đồng thời `tx_rejected_expected_total + tx_unknown_error_total == Σ by_error_code`, và mọi endpoint đều có `count > 0`.
- \*`Backend biz reqs = http_server_requests_delta - (sample_count × 9 + 9)` (loại trừ chính xác `9` lệnh poll `/actuator/metrics/**` mỗi lần lấy mẫu của `TelemetrySampler` và `9` lệnh lấy post-snapshot): chênh lệch **`+0` request** ở cả `4/4` vòng (`sample_count`: `168`, `169`, `171`, `170`), xác nhận **`0` HTTP retry** ở client/k6.

---

## 2. Bảng Đối chiếu Tiến hóa 4 Vòng (`Base → +2.1 → +2.2 → +2.3`)

Nguồn dữ liệu: [base/run_result.json](./base/run_result.json), [v1_lock/run_result.json](./v1_lock/run_result.json), [v2_order/run_result.json](./v2_order/run_result.json), [v3_retry/run_result.json](./v3_retry/run_result.json).

| Chỉ số / Bất biến | Vòng 0: `base` | Vòng 1: `v1_lock` (`+2.1`) | Vòng 2: `v2_order` (`+2.2`) | Vòng 3: `v3_retry` (`+2.3`) | Nhận định |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **Bất biến 1:** `negative_stock_count` | `0` | **`0`** | **`0`** | **`0`** | Không có tồn kho âm |
| **Bất biến 2:** `stock_conservation` (`total_abs_diff`) | **`1,504`** *(bán vượt)* | **`0`** | **`0`** | **`0`** | Triệt tiêu `100%` lost update / oversell |
| **Bất biến 3:** `orders_match_k6_201` (`db / k6`) | `958 / 958` (`diff=0`) | `312 / 312` (`diff=0`) | `1,239 / 1,239` (`diff=0`) | **`1,191 / 1,191` (`diff=0`)** | `0` đơn trùng |
| **Bất biến 4:** `duplicate_cart_users` | `0` | **`0`** | **`0`** | **`0`** | Duy nhất 1 giỏ/user |
| **Bất biến 5:** `order_lifecycle_integrity` | `0 / 0 / 0` | **`0 / 0 / 0`** | **`0 / 0 / 0`** | **`0 / 0 / 0`** | Không thiếu metadata confirm/cancel hay đơn rỗng |
| **`409 CONFLICT`** *(trùng `uq_carts_user`)* | **`29`** | **`0`** | **`0`** | **`0`** | Khóa `User → Cart` xử lý triệt để |
| **`409 DB_DEADLOCK`** *(HTTP trả client)* | **`1,219`** | **`296`** | **`10`** *(giảm `96.6%`)* | **`0`** | Triệt tiêu hoàn toàn ở tầng HTTP |
| **MySQL `lock_deadlocks`** *(delta trong vòng)* | `1,219` | `296` | `10` | `13` *(13/13 tự phục hồi)* | Xem chẩn đoán Mục 3.2 |
| **`503 DB_LOCK_TIMEOUT` / `DB_POOL_EXHAUSTED`** | `0 / 0` | `0 / 0` | `0 / 0` | **`0 / 0`** | Không timeout khóa `50s`, không cạn pool |
| **`500 INTERNAL_ERROR`** (`tx_unknown_error`) | **`13`** | **`0`** | **`0`** | **`0`** | Sạch `100%` từ Vòng 1 |
| **Từ chối nghiệp vụ** (`INSUFFICIENT_STOCK` / `INVALID_TRANSITION` / `404` / `400`) | `6,453 / 170 / 11 / 5` | `8,460 / 238 / 25 / 4` | `4,022 / 1,132 / 75 / 21` | `5,841 / 1,098 / 53 / 6` | **`0` retry nhầm** trên `6,998` lỗi `4xx` ở `v3_retry` |
| **Retry Delta** (`attempts / succeeded / exhausted / budget_rejected`) | `N/A` | `N/A` | `N/A` | **`13 / 13 / 0 / 0`** | Tự phục hồi `100%` (`13/13`), không kích hoạt budget reject |
| **MySQL `Innodb_row_lock_waits`** *(delta)* | `11,701` | `13,152` | `14,241` | `17,113` | X-lock tuần tự hóa thực tế trên hot-row |
| **`peak_tomcat_threads_busy`** *(trần `200`)* | `58` | `48` | `72` | **`75`** (`37.5%`) | Dư địa an toàn (`~125` thread trống) |
| **`peak_hikaricp_connections_active / pending`** | `10 / 46` | `10 / 37` | `10 / 60` | **`10 / 62`** | Pool `10` bão hòa cục bộ pha đơn sống, về `0` khi hết tải |

---

## 3. Phân tích Chẩn đoán 3 Phát hiện Cốt lõi (Root-Cause & Guardrails)

1. **Vòng 0 (`base`) chứng minh rõ lỗi mất toàn vẹn nghiêm trọng khi chưa khóa:**
   - Tổng tồn kho ban đầu của 3 món nóng `[1, 2, 3]` là `450` phần (`150 × 3`), nhưng `base` ghi nhận **`1,916` phần đang active** (`650 + 662 + 604`) và vẫn báo còn `38` phần (`7 + 31 + 0`) → **sai lệch/bán vượt `1,504` phần** do lost update khi đọc không khóa.
   - Đồng thời phát sinh `29` lỗi `409 CONFLICT` (trùng `uq_carts_user`), `1,219` deadlock InnoDB và **`13` lỗi `500 INTERNAL_ERROR`** (trong đó `cart_update` fail `9/820`, `order_create` fail `3/8,211`, `cart_add` fail `1/21,916` do đụng đồng thời không khóa).
   - Sang **`v1_lock` (`+2.1`)**, cả `stock_conservation` (`1,504 → 0`), `409 CONFLICT` (`29 → 0`) và `500 INTERNAL_ERROR` (`13 → 0`) đều về **`0` tuyệt đối**, nhưng còn **`296` lỗi `409 DB_DEADLOCK`** do tranh chấp khóa đa món `[1, 2, 3]` vs `[3, 2, 1]` chưa sắp thứ tự.

2. **Bằng chứng chuỗi thời gian về `10` deadlock (`v2_order`) & `13` deadlock tự phục hồi (`v3_retry`):**
   - Kiểm tra chuỗi thời gian trong [v3_retry/telemetry_samples.json](./v3_retry/telemetry_samples.json): **100% (`13/13`) `byteme.retry.attempts` chỉ xuất hiện trong cửa sổ `t = 14.9s → 34.4s`**, còn toàn bộ **`145.6s` còn lại (kể cả trọn `2 phút` tải đỉnh `55 VUs`) có `0` deadlock và `0` retry**.
   - Khớp chính xác với cơ chế ramp-up tại [k6_tn1.js](../../dataset/scripts/tn1/k6_tn1.js#L133-L134): từ `t ≈ 13.6s` (`25/55 × 30s`), `VU 26..55` khởi chạy `iter === 0` dùng chung `customers[0..24]` gọi `POST /api/cart/items` (`User X-lock → Cart X-lock`) đụng đúng lúc `VU 1..25` đang chạy `POST /api/orders` (`Cart X-lock → INSERT orders → User S-lock` qua `fk_orders_user`), trùng khớp hoàn toàn với biên thiết kế đã dự báo tại [tn1-concurrency-retry-spec.md](../../../docs/ThiNghiem/tn1-concurrency-retry-spec.md#L89).
   - Điều này khẳng định đồng thời cả hai lớp:
     - **Mục `2.2` (Global Lock Ordering):** triệt tiêu **`100%` deadlock đa món `Food`** trên toàn bộ pha tải đỉnh `55 VUs` (từ `296` → `0` ở pha steady).
     - **Mục `2.3` (Single-Layer Azure Retry):** được kích hoạt thực tế bởi `13` deadlock thật và **tự phục hồi `13/13` (`100%`)** về `0` lỗi `409 DB_DEADLOCK` ở client, `0` đơn trùng, `0` retry trên `6,998` lỗi nghiệp vụ `4xx`.

3. **Lý giải độ trễ đuôi (`p95`/`p99`/`p99.9`) & Trade-off HikariCP Pool (`10` kết nối):**
   - **`v2_order` / `v3_retry` có `p95`/`p99` cao hơn `v1_lock` không phải do thuật toán chậm hơn, mà do dịch chuyển workload (Survivorship Bias):** ở `v1_lock`, `296` deadlock ngắt sớm các lệnh hủy đơn làm tồn kho kẹt cứng chỉ sau ~`45s` (chỉ tạo tổng cộng **`312` đơn**, `8,460` lần thoát nhanh `409 INSUFFICIENT_STOCK`). Ngược lại, ở `v2_order` (`1,239` đơn) và `v3_retry` (`1,191` đơn), hủy đơn thành công liên tục hoàn kho giúp hệ thống xử lý **gấp ~`4×` số chu kỳ checkout + confirm/cancel/status thực** đi qua HikariCP `maximumPoolSize = 10` (tạo hàng đợi `peak_hikaricp_connections_pending = 60..62` trong khoảng `30–90s`). Khi tồn kho cạn sau giây `90s`, `v3_retry` đạt lại thông lượng `328.7–354.9 req/s` tương đương `v1_lock`.
   - So sánh trực tiếp cùng cường độ đơn hàng (`v2_order` `1,239` đơn vs `v3_retry` `1,191` đơn), **`v3_retry` đạt thông lượng cao hơn (`38,164` vs `29,140` reqs) và độ trễ đuôi thấp hơn** (`order_create p95: 663.4ms` vs `792.0ms`, `p99: 813.9ms` vs `947.0ms`), chứng tỏ overhead của backoff trong `TransientRetryExecutor` không làm suy giảm hiệu năng tổng thể.

---

## 4. Độ trễ Đuôi (`p95 / p99 / p99.9 ms`) trên `9/9` Endpoint

| Endpoint | `base` (`n` \| `p95 / p99 / p99.9`) | `v1_lock` (`n` \| `p95 / p99 / p99.9`) | `v2_order` (`n` \| `p95 / p99 / p99.9`) | `v3_retry` (`n` \| `p95 / p99 / p99.9`) | `v3_retry` `check_pass` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `POST /api/cart/items` (`cart_add`) | `21,916` \| `295.0 / 416.7 / 573.3` | `23,964` \| `251.8 / 354.7 / 475.0` | `14,104` \| `651.4 / 828.5 / 1,201.2` | **`18,788` \| `537.5 / 701.2 / 1,003.5`** | **`100%`** |
| `PUT /api/cart/items/{id}` (`cart_update`) | `820` \| `272.0 / 387.5 / 640.7` | `892` \| `250.6 / 359.4 / 419.0` | `528` \| `657.8 / 815.2 / 1,175.4` | **`702` \| `517.1 / 679.6 / 976.6`** | **`100%`** |
| `DELETE /api/cart/items/{id}` (`cart_remove`) | `7,277` \| `264.9 / 387.1 / 562.3` | `9,360` \| `218.9 / 314.2 / 416.7` | `4,550` \| `318.1 / 531.0 / 672.0` | **`6,549` \| `218.4 / 433.7 / 598.9`** | **`100%`** |
| `POST /api/orders` (`order_create`) | `8,211` \| `305.5 / 428.2 / 600.6` | `8,979` \| `270.9 / 398.0 / 554.3` | `5,282` \| `792.0 / 947.0 / 1,216.4` | **`7,038` \| `663.4 / 813.9 / 1,119.7`** | **`100%`** |
| `DELETE /api/orders/{id}` (`order_cancel`) | `752` \| `410.1 / 512.7 / 620.8` | `220` \| `424.6 / 518.7 / 557.0` | `925` \| `807.3 / 1,013.5 / 1,207.0` | **`884` \| `712.0 / 793.0 / 944.0`** | **`100%`** |
| `POST /api/orders/{id}/confirm` (`order_confirm`) | `952` \| `330.0 / 419.8 / 537.0` | `334` \| `340.5 / 464.0 / 524.9` | `1,275` \| `733.5 / 941.8 / 1,197.2` | **`1,223` \| `643.2 / 804.0 / 1,047.1`** | **`100%`** |
| `PUT /api/orders/{id}/status` (`order_update_status`) | `671` \| `379.3 / 510.5 / 594.0` | `224` \| `494.9 / 618.0 / 694.2` | `889` \| `899.8 / 1,129.2 / 1,439.5` | **`868` \| `821.0 / 955.7 / 1,118.6`** | **`100%`** |
| `PUT /api/foods/{id}` (`food_update`) | `1,642` \| `307.6 / 429.9 / 538.6` | `1,788` \| `250.3 / 377.1 / 524.5` | `1,058` \| `640.4 / 823.9 / 1,023.1` | **`1,408` \| `510.3 / 721.0 / 896.7`** | **`100%`** |
| `DELETE /api/foods/{id}` (`food_delete`) | `821` \| `262.1 / 396.2 / 494.2` | `894` \| `239.4 / 332.6 / 515.6` | `529` \| `591.8 / 688.2 / 1,133.5` | **`704` \| `471.8 / 648.7 / 954.2`** | **`100%`** |

---

## 5. Đối chiếu Tiêu chí `W4.1` / `V1` & Ghi chú Minh bạch

| Hạng mục Nghiệm thu (`W4.1` & `V1`) | Ngưỡng Yêu cầu | Kết quả Thực đo | Trạng thái |
| :--- | :---: | :---: | :---: |
| Đủ `24` JSON phân tích (`4` vòng × `6` file) | `24/24` | `24/24` JSON sạch tại `phase2-benchmark/results/tn1/` | **ĐẠT** |
| Tính hợp lệ bộ phát tải (`dropped_iterations`) | `0` trên `4/4` vòng | `0` (`base`, `v1_lock`, `v2_order`, `v3_retry`) | **ĐẠT** |
| `0` HTTP retry ở client/k6 | `backend / k6 == 1.0` | `1.0000` (`diff = +0` cả `4/4` vòng) | **ĐẠT** |
| `v3_retry`: `5/5` bất biến SQL sống | `0` âm kho, `0` lệch kho, `orders == 201`, `0` dup cart, `0` lifecycle | `0`, `0`, `1,191/1,191` (`diff=0`), `0`, `0/0/0` | **ĐẠT** |
| `v3_retry`: `0` lỗi ứng dụng `500 INTERNAL_ERROR` | `0` | `0` (từ `13` ở `base` → `0`) | **ĐẠT** |
| `retry_delta` phục hồi deadlock tại Backend DB | Tự phục hồi, `0` retry trên `4xx` nghiệp vụ | `13/13` thành công (`exhausted=0`, `budget_rejected=0`), `409 DB_DEADLOCK = 0` | **ĐẠT** |

### Ghi chú Minh bạch & Đề xuất sau Phase 2
1. **`503 DB_LOCK_TIMEOUT = 0` trên cả 4 vòng:** Tuân thủ kỷ luật không tiêm lỗi hạ tầng (`innodb_lock_wait_timeout` giữ nguyên mặc định `50s`), trong khi thời gian chờ khóa tối đa đo được chỉ `<= 565ms`. Cơ chế `TransientRetryExecutor` vẫn được kiểm chứng sống trực tiếp qua `13/13` pha phục hồi `409 DB_DEADLOCK`.
2. **`Innodb_row_lock_time_max` là đỉnh tích lũy phiên `mysqld`:** Vì 4 vòng chạy tuần tự trên cùng tiến trình `mysqld`, các bộ đếm cộng dồn (`waits`, `time`, `deadlocks`) đã được trừ delta `post - pre` độc lập từng vòng, riêng `Innodb_row_lock_time_max` (`289 → 410 → 565 → 565 ms`) là high-water mark tích lũy nên tại `v3_retry` là `<= 565 ms`.
3. **Hướng tối ưu kế tiếp (ngoài phạm vi Phase 2):** Có thể neo `userRepository.findByIdForUpdate(customerId)` trong [OrderService.create](../../../src/main/java/org/example/service/OrderService.java#L38-L44) để loại bỏ hoàn toàn biên `User ↔ Cart`, và cân nhắc nâng HikariCP `maximumPoolSize` từ `10` lên `15–20` khi tải ghi đồng thời vượt `50 VUs`.
