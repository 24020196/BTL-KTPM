# Kết quả e2

Profile `full`, 3 lượt mỗi bản, 10 vòng mỗi kịch bản, 40 khách. Ô: trung vị (nhỏ nhất – lớn nhất).

## Tổng cộng mỗi lượt

| Số đo | phase1 | phase2 |
|---|---|---|
| `write_requests` | 1800 (1800 – 1800) | 1800 (1800 – 1800) |
| `oversold_units` | 0 (0 – 1) | 0 (0 – 0) |
| `stock_drift_units` | 207 (207 – 207) | 0 (0 – 0) |
| `duplicate_orders` | 2 (1 – 4) | 0 (0 – 0) |
| `server_errors` | 71 (63 – 75) | 0 (0 – 0) |
| `conflict_percent` | 28.6 (28.0 – 29.2) | 27.8 (27.8 – 27.8) |
| `server_retries` | 0.0 (0.0 – 0.0) | 0.0 (0.0 – 0.0) |
| `retry_exhausted` | 0.0 (0.0 – 0.0) | 0.0 (0.0 – 0.0) |
| `retry_amplification_percent` | 0.0 (0.0 – 0.0) | 0.0 (0.0 – 0.0) |

## oversell_high

| Số đo | phase1 | phase2 |
|---|---|---|
| `requests` | 400 (400 – 400) | 400 (400 – 400) |
| `success` | 79 (76 – 81) | 100 (100 – 100) |
| `conflict_409` | 321 (319 – 324) | 300 (300 – 300) |
| `server_errors` | 0 (0 – 0) | 0 (0 – 0) |
| `p50_ms` | 276.1 (271.0 – 283.5) | 580.7 (566.2 – 592.6) |
| `p95_ms` | 668.8 (652.5 – 780.4) | 1008.7 (1002.5 – 1101.4) |
| `oversold_units` | 0 (0 – 1) | 0 (0 – 0) |
| `stock_drift_units` | 38 (37 – 39) | 0 (0 – 0) |
| `duplicate_orders` | 0 (0 – 0) | 0 (0 – 0) |

## oversell_low

| Số đo | phase1 | phase2 |
|---|---|---|
| `requests` | 400 (400 – 400) | 400 (400 – 400) |
| `success` | 363 (357 – 370) | 400 (400 – 400) |
| `conflict_409` | 37 (30 – 43) | 0 (0 – 0) |
| `server_errors` | 0 (0 – 0) | 0 (0 – 0) |
| `p50_ms` | 198.6 (187.5 – 200.5) | 345.3 (336.7 – 349.2) |
| `p95_ms` | 323.4 (312.6 – 332.5) | 498.9 (489.2 – 555.3) |
| `oversold_units` | 0 (0 – 0) | 0 (0 – 0) |
| `stock_drift_units` | 109 (99 – 115) | 0 (0 – 0) |
| `duplicate_orders` | 0 (0 – 0) | 0 (0 – 0) |

## double_cancel

| Số đo | phase1 | phase2 |
|---|---|---|
| `requests` | 400 (400 – 400) | 400 (400 – 400) |
| `success` | 280 (279 – 281) | 200 (200 – 200) |
| `conflict_409` | 120 (119 – 121) | 200 (200 – 200) |
| `server_errors` | 0 (0 – 0) | 0 (0 – 0) |
| `p50_ms` | 134.2 (130.9 – 134.4) | 152.1 (145.1 – 152.6) |
| `p95_ms` | 217.4 (195.7 – 220.9) | 223.2 (205.7 – 224.1) |
| `oversold_units` | 0 (0 – 0) | 0 (0 – 0) |
| `stock_drift_units` | 29 (25 – 33) | 0 (0 – 0) |
| `duplicate_orders` | 0 (0 – 0) | 0 (0 – 0) |

## retry

| Số đo | phase1 | phase2 |
|---|---|---|
| `requests` | 600 (600 – 600) | 600 (600 – 600) |
| `success` | 200 (200 – 200) | 600 (600 – 600) |
| `conflict_409` | 36 (36 – 38) | 0 (0 – 0) |
| `server_errors` | 71 (63 – 75) | 0 (0 – 0) |
| `p50_ms` | 98.9 (96.2 – 103.4) | 182.3 (167.9 – 184.7) |
| `p95_ms` | 219.2 (213.8 – 219.7) | 313.4 (302.2 – 322.4) |
| `oversold_units` | 0 (0 – 0) | 0 (0 – 0) |
| `stock_drift_units` | 31 (30 – 36) | 0 (0 – 0) |
| `duplicate_orders` | 2 (1 – 4) | 0 (0 – 0) |

## Đối chiếu ngưỡng

| Ngưỡng | Đo được | Kết luận |
|---|---|---|
| Phase 1 có lỗi toàn vẹn (> 0) | 629 lỗi qua 3 lượt | Đạt |
| Phase 2 không có lỗi toàn vẹn | 0 lỗi qua 3 lượt | Đạt |
| Phase 2: không lỗi 5xx hay deadlock lọt qua retry | 0.0 | Đạt |
| Retry amplification <= 20.0% | cao nhất 0.0% | Đạt |
