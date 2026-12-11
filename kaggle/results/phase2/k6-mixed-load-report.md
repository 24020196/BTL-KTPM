# ByteMe Phase 2 — Mixed-Load k6 Report (profile: `full`)

## 1. Phân tách phản hồi HTTP (`2xx` / `409` / `429` / `503` / `5xx`)

| Nhóm phản hồi | Số lượng | Tỷ lệ (trên tổng tracked) | Diễn giải |
| :--- | ---: | ---: | :--- |
| **`2xx` Thành công** | 124006 | 96.74% | Phục vụ hợp lệ (đọc thực đơn, tìm kiếm, đặt hàng, auth thành công) |
| **`409` Xung đột nghiệp vụ** | 3534 | 2.76% | Hết tồn kho / xung đột cạnh tranh có kiểm soát |
| **`429` Vượt quota (có chủ đích)** | 190 | 0.15% | Rate limiting IP/Email/Edge (auth `429`=0) |
| **`503` Quá tải (có chủ đích)** | 455 | 0.35% | Bulkhead / Load Shedding `AUTH_BUSY` (auth `503`=0) |
| **`5xx` Khác (lỗi ngoài ý muốn)** | 0 | 0.00% | Mục tiêu = `0` |

> Tổng `http_reqs`: **134381** | Throughput trung bình: **638.16 RPS** (Baseline Phase 1: ~99 RPS)

## 2. Độ trễ luồng đọc thực đơn & request hợp lệ (Đối chiếu Phase 1 & `V1`)

| Chỉ số | P50 | P95 | P99 | Ngưỡng KPI `V1` |
| :--- | ---: | ---: | ---: | :--- |
| **`menu_read` (`GET /api/foods*`)** | 139.0 ms | 436.7 ms | 598.0 ms | P95 < 500 ms, P99 < 1200 ms |
| **`valid_requests` (`2xx`)** | 140.9 ms | 442.4 ms | 613.0 ms | P95 < 500 ms, P99 < 1200 ms |
| **Baseline Phase 1 (26/10/2026)** | 1160.0 ms | 8560.0 ms | 10020.0 ms | Không đạt |

- `menu_search` P95: **941.8 ms** | `checkout` P95: **1386.5 ms** | Tỷ lệ `GET /api/foods` thành công khi auth flood: **100.00%**
- **Ops (`EMPLOYEE`/`ADMIN`) Isolation:** thành công **100.00%**, P50=**231.3 ms**, P95=**514.6 ms**, P99=**660.7 ms** | Làn khách cắt tải `503 SERVICE_OVERLOADED`: **266**

## 3. Chỉ số Azure Retry Pattern & Chống Retry Storm (`V5`)

| Chỉ số Retry | Giá trị | Ngưỡng KPI `V5` |
| :--- | ---: | :--- |
| **Retry Amplification Rate** | 0.39% | <= 20.00% |
| **Client Retry Attempts** | 583 | Hữu hạn theo maxAttempts & budget |
| **Retry Budget Rejected** | 10 | Ngăn Retry Storm khi quá ngưỡng 20% |
| **Non-Retryable 4xx Canceled** | 5765 | 0 retry cho lỗi 4xx nghiệp vụ |
| **Retry-After Honored Rate** | 100.00% | = 100% với 429/503 |
| **Duplicate Orders (Idempotency)** | 0 | = 0 |

## 4. Tổng kết Cổng KPI tự động
- **V1 (Latency P95 < 500ms, P99 < 1200ms):** PASS
- **V4 (Auth Isolation & 0 unexpected 5xx):** PASS
- **Ops Isolation (EMPLOYEE/ADMIN >= 99% & P95 < 500ms):** CHECK
- **V5 (Retry Amplification <= 20% & 0 Duplicate Orders):** PASS
