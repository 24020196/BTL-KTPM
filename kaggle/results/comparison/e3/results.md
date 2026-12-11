# Kết quả e3

Profile `full`, 3 lượt mỗi biến thể. Ô: trung vị (nhỏ nhất – lớn nhất).

| Số đo | cache-off | cache-on |
|---|---|---|
| `requests` | 49247 (49207 – 49248) | 49250 (49215 – 49252) |
| `rps` | 409.8 (409.3 – 409.8) | 409.8 (409.6 – 409.9) |
| `goodput_rps` | 393.1 (393.0 – 393.2) | 393.2 (392.9 – 393.2) |
| `success_percent` | 95.96 (95.91 – 96.01) | 95.93 (95.93 – 95.95) |
| `server_error_count` | 0 (0 – 0) | 0 (0 – 0) |
| `p50_ms` | 3.5 (3.2 – 3.7) | 2.7 (2.5 – 3.1) |
| `p95_ms` | 14.9 (13.9 – 17.8) | 11.4 (10.5 – 13.5) |
| `p99_ms` | 41.5 (41.0 – 69.0) | 34.5 (32.5 – 46.9) |
| `count_429` | 0 (0 – 0) | 0 (0 – 0) |
| `count_503` | 0 (0 – 0) | 0 (0 – 0) |
| `p50_ok_ms` | 3.5 (3.2 – 3.7) | 2.7 (2.5 – 3.1) |
| `p95_ok_ms` | 14.9 (13.8 – 17.8) | 11.4 (10.5 – 13.5) |
| `p99_ok_ms` | 41.7 (41.0 – 69.0) | 34.4 (32.8 – 46.7) |
| `p50_ms_menu` | 3.5 (3.2 – 3.7) | 2.7 (2.5 – 3.1) |
| `p95_ms_menu` | 14.8 (13.7 – 17.6) | 11.3 (10.4 – 13.4) |
| `p99_ms_menu` | 40.4 (40.3 – 67.4) | 33.8 (31.4 – 44.3) |
| `p50_ms_not_found` | 4.3 (4.0 – 4.6) | 2.7 (2.7 – 3.1) |
| `p95_ms_not_found` | 18.9 (16.7 – 21.1) | 11.6 (10.7 – 12.9) |
| `p99_ms_not_found` | 47.5 (43.9 – 72.2) | 39.6 (31.6 – 40.1) |
| `cpu_avg_percent` | 56.9 (54.4 – 59.0) | 47.0 (46.0 – 52.0) |
| `memory_max_mb` | 4235 (4216 – 4240) | 4211 (4177 – 4255) |
| `sql_selects` | 53519 (52961 – 54140) | 993 (975 – 1001) |
| `sql_for_100_repeated_404` | 100 (100 – 100) | 0 (0 – 0) |
| `hit_ratio_percent` | - | 99.05 (99.04 – 99.06) |
| `meta_hit_ratio_percent` | - | 98.97 (98.93 – 98.98) |

## Redis sập giữa chừng

| Số đo | Giá trị |
|---|---|
| `p95_before_ms` | 21.963035 |
| `p95_during_outage_ms` | 10.420469 |
| `p95_after_ms` | 4.709969 |
| `requests_during_outage` | 24624 |
| `errors_during_outage` | 0 |
| `errors_whole_run` | 0 |
| `recovery_seconds` | 5.9 |

## Đối chiếu ngưỡng

| Ngưỡng | Đo được | Kết luận |
|---|---|---|
| Hit ratio >= 80% | 99.05% | Đạt |
| Cache giảm số SQL | 53519 -> 993 | Đạt |
| Cache giảm P95 đọc thực đơn | 14.8 ms -> 11.3 ms | Đạt |
| 0 SQL lặp khi hỏi lại món không tồn tại | 0 SQL / 100 request | Đạt |
| Redis tắt: không có lỗi 5xx | 0 lỗi / 24624 request | Đạt |
| Phục hồi <= 30 giây | 5.9 giây | Đạt |
