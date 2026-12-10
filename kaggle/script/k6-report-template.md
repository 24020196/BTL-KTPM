# Báo cáo Kiểm thử Tải Mixed-Load Phase 2 — ByteMe (`T3.6` / `V1` / `V4` / `V5`)

> Mẫu báo cáo chuẩn dùng để tổng hợp kết quả chạy [`k6-mixed-load.js`](./k6-mixed-load.js) (tích hợp [`k6-retry-workload.js`](./k6-retry-workload.js)) trên Kaggle CPU (4 vCPU, 30 GB RAM, `gatekeeper.jar :8080` → `application.jar :8081` → `MySQL 8.4` + `Redis 7`).

## 1. Thông tin Môi trường Chạy
- **Ngày chạy:** `YYYY-MM-DD`
- **Commit Git:** `<commit-sha>`
- **Cấu hình tải:** `PROFILE=full` (50 → 200 → 500 VUs, đối chiếu Baseline Phase 1 `kaggle/results/phase1-baseline/`)
- **Cấu hình Auth & Cache:** `AUTH_BCRYPT_MAX_CONCURRENT=8`, `AUTH_MAX_IN_FLIGHT=16`, `BYTEME_CACHE_ENABLED=true`, `BYTEME_RATE_LIMIT_REDIS_ENABLED=true`

## 2. Bảng Phân tách Mã Phản hồi (`2xx` / `409` / `429` / `503` / `5xx`)

> **Quy tắc báo cáo tải (Mục 4.3 `docs/phase2-improvements.md`):** Tuyệt đối không gộp `429` (chặn quota có chủ đích) và `503 AUTH_BUSY` (cắt tải quá tải có chủ đích) vào lỗi thất bại hệ thống, và không diễn giải việc từ chối tải thành tăng throughput thành công.

| Nhóm phản hồi | Số lượng | Tỷ lệ | Ý nghĩa kiểm chứng |
| :--- | ---: | ---: | :--- |
| **`2xx` Thành công** | `—` | `—%` | Lưu lượng phục vụ thành công thực sự |
| **`409` Xung đột nghiệp vụ** | `—` | `—%` | `INSUFFICIENT_STOCK` / `CONCURRENT_UPDATE` được xử lý đúng |
| **`429` Vượt quota (có chủ đích)** | `—` | `—%` | `LOGIN_RATE_LIMITED` / `REGISTER_RATE_LIMITED` / `EDGE_RATE_LIMITED` (kèm `Retry-After`) |
| **`503` Quá tải (có chủ đích)** | `—` | `—%` | `AUTH_BUSY` / `SERVICE_OVERLOADED` từ Bulkhead & Load Shedding (kèm `Retry-After`, `no-store`) |
| **`5xx` Khác (lỗi hệ thống thật)** | `—` | `—%` | **Yêu cầu `= 0`** |

## 3. Đối chiếu Độ trễ & Throughput Trước / Sau (`V1`, `V2`, `V4`)

| Chỉ số | Baseline Phase 1 (26/10/2026) | Kết quả Phase 2 (`k6-mixed-load.js`) | Ngưỡng KPI | Đánh giá |
| :--- | ---: | ---: | :--- | :---: |
| **`menu_read` (`GET /api/foods*`) P50 / P95 / P99** | `1,16 s` / `8,56 s` / `10,02 s` | `—` / `—` / `—` | `P95 < 500 ms`, `P99 < 1.200 ms` | `—` |
| **`valid_requests` (`2xx`) P50 / P95 / P99** | `1,16 s` / `8,56 s` / `10,02 s` | `—` / `—` / `—` | `P95 < 500 ms`, `P99 < 1.200 ms` | `—` |
| **Throughput trung bình (`RPS`)** | `~99 RPS` (đỉnh `162 RPS`) | `— RPS` | Tăng rõ rệt trên luồng đọc | `—` |
| **Tỷ lệ `GET /api/foods` `200 OK` khi auth flood** | Không cô lập | `—%` | `>= 99%` (`V4`) | `—` |
| **Ops (`EMPLOYEE`/`ADMIN`) `200 OK` & P95/P99 dưới bão khách** | Không cô lập | `—%` (`—` / `—`) | `>= 99%`, `P95 < 500 ms` | `—` |
| **Cache-Aside Hit Ratio (`byteme.menu.cache`)** | Chưa có cache | `—%` | `>= 80%` (`V2`) | `—` |

## 4. Chỉ số Cô lập Xác thực & Micrometer (`/actuator/metrics`, `V4`)

| Metric (`/actuator/metrics/{name}`, role `ADMIN`) | Giá trị sau tải | Ngưỡng kỳ vọng |
| :--- | ---: | :--- |
| `auth.bcrypt.active` | `0.0` | `= 0` sau khi dứt tải (`0` permit leak) |
| `auth.load_shedding.active` | `0.0` | `= 0` sau khi dứt tải (`0` permit leak) |
| `auth.bcrypt.rejected.503` | `—` | Phản ánh lượt cắt tại BCrypt Bulkhead |
| `auth.load_shedding.rejected.503` | `—` | Phản ánh lượt cắt sớm tại `LoadSheddingFilter` |
| `auth.rate_limit.429` | `—` | Tách rõ tag `route` (`login`/`register`) & `dimension` (`ip`/`email`) |
| `byteme.bulkhead.lane.active` | `0.0` | Theo tag `lane` (`search`, `customer_write`, `ops`) `= 0` sau khi dứt tải |
| `byteme.bulkhead.lane.rejected.503` | `—` | Lượt cắt tải `503 SERVICE_OVERLOADED` trên làn khách (`search`/`customer_write`) |
| `hikaricp.connections.active` | `0.0` | Theo tag `pool` (`byteme-public-pool` max `20`, `byteme-ops-pool` max `8`) |

## 5. Chỉ số Azure Retry Pattern & Chống Retry Storm (`V5`)

| Chỉ số | Giá trị đo được | Ngưỡng KPI `V5` | Đánh giá |
| :--- | ---: | :--- | :---: |
| **Retry Amplification (`byteme_retry_amplification`)** | `—%` | `<= 20%` | `—` |
| **Client Retry Attempts / Budget Rejected** | `—` / `—` | Không kích hoạt Retry Storm | `—` |
| **Non-Retryable `4xx` Canceled** | `—` | `0` retry với lỗi `4xx` nghiệp vụ | `—` |
| **`Retry-After` Honored Rate** | `—%` | `= 100%` với `429`/`503` | `—` |
| **Duplicate Orders (`byteme_duplicate_orders`)** | `—` | `= 0` | `—` |
| **Kiểm tra tồn kho cuối cùng (MySQL `foods.stock_quantity >= 0`)** | `—` | `0` overselling / `0` đơn trùng | `—` |
