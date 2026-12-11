# `E3`: Cache-Aside bật, tắt, và Redis sập giữa chừng

**Kết luận: đạt cả 6 ngưỡng.** Cache làm số câu truy vấn tới database giảm khoảng **98%** và P95 đọc thực đơn giảm từ 14,8 ms xuống 11,3 ms. Tắt Redis giữa lúc đang tải không gây lỗi nào.

## Cách đo

- Hai cấu hình của Phase 2, chỉ khác `BYTEME_CACHE_ENABLED`; xen kẽ tắt/bật, **3 lượt mỗi bên**, lấy trung vị. Mỗi lượt nạp lại dữ liệu, warm-up 60 giây rồi đo 120 giây.
- Cùng tải cho cả hai: 400 request đọc thực đơn mỗi giây, kèm 10 request hỏi một món không tồn tại mỗi giây, và cứ 5 giây một lần admin đổi giá và tồn kho.
- Phần sự cố: bật cache, chạy 60 giây, tắt `redis-server` 60 giây, bật lại và chạy thêm 60 giây.
- Ngưỡng đạt và định nghĩa "phục hồi" viết trong [`e3.py`](../../../compare/e3.py) trước khi đo.

## Cache tắt so với cache bật

| Số đo (trung vị 3 lượt) | Cache tắt | Cache bật | Thay đổi |
|---|---|---|---|
| Câu `SELECT` tới MySQL trong 120 giây | 53.519 | **993** | giảm 98% |
| SQL khi hỏi lại 100 lần một món không tồn tại | 100 | **0** | |
| P50 đọc thực đơn | 3,5 ms | 2,7 ms | giảm 23% |
| P95 đọc thực đơn | 14,8 ms | **11,3 ms** | giảm 24% |
| P99 đọc thực đơn | 40,4 ms | 33,8 ms | giảm 16% |
| %CPU trung bình cả máy | 56,9 | 47,0 | giảm khoảng 10 điểm |
| Cache hit ratio | – | **99,05%** | |
| Lỗi 5xx | 0 | 0 | |

Số request đọc được xử lý mỗi giây bằng nhau (khoảng 410) vì tải được giữ cố định; cache làm giảm chi phí cho mỗi request chứ lượt đo này không tìm giới hạn thông lượng.

## Redis sập giữa chừng

| Số đo | Kết quả |
|---|---|
| Request trong 60 giây Redis tắt | 24.624 |
| Lỗi (5xx hoặc mất kết nối) | **0** |
| P95 đọc thực đơn trước / trong / sau sự cố | 22,0 / 10,4 / 4,7 ms |
| Thời gian phục hồi sau khi bật lại Redis | **5,9 giây** (ngưỡng 30 giây) |

Khi Redis tắt, ứng dụng đọc thẳng từ MySQL (fail-fast fallback).

## Đối chiếu ngưỡng

| Ngưỡng | Đo được | Kết luận |
|---|---|---|
| Hit ratio ≥ 80% | 99,05% | Đạt |
| Cache giảm số SQL | 53.519 → 993 | Đạt |
| Cache giảm P95 đọc thực đơn | 14,8 → 11,3 ms | Đạt |
| 0 SQL lặp khi hỏi lại món không tồn tại | 0 / 100 request | Đạt |
| Redis tắt không gây lỗi 5xx | 0 / 24.624 request | Đạt |
| Phục hồi ≤ 30 giây | 5,9 giây | Đạt |

## Giới hạn

- Thực đơn mẫu chỉ vài chục món và vừa trong bộ nhớ đệm của MySQL, nên truy vấn vốn đã nhanh. Vì vậy độ trễ giảm ít (vài ms) so với mức giảm tải database; cũng vì vậy P95 trong lúc Redis tắt không tăng. Không suy ra được hệ thống chịu được mất cache ở dữ liệu lớn hơn.
- P95 trước sự cố (22 ms) cao hơn lúc sau, nhiều khả năng vì ứng dụng mới khởi động; phần sự cố chỉ chạy một lần.
- k6, MySQL, Redis và ứng dụng chạy chung một máy 4 CPU.
- Giới hạn tần suất ở Gatekeeper được tắt vì mọi request đến từ một IP.
- Trước lượt này có một lượt chạy thử ngắn, dùng để sửa hai lỗi của công cụ đo (đếm dư 1 câu SQL; thiếu warm-up ở phần sự cố). Ngưỡng đạt không đổi.

Truy vấn và index phía database: [`docs/phase2-explain.md`](../../../../docs/phase2-explain.md).

## Môi trường

Kaggle CPU (4 vCPU, 32 GB), ngày 11/12/2026, phiên tương tác. Java 21, MySQL 8.0.46, Redis 7.0.15, k6 2.4.0. Backend `-Xms2g -Xmx6g`, Gatekeeper `-Xms512m -Xmx1g`. Mã sản phẩm tại commit `16dbd36`.

## File

| File | Nội dung |
|---|---|
| [`results.md`](results.md), [`results.json`](results.json) | Bảng đầy đủ và số từng lượt |
| [`outage.json`](outage.json) | Số đo phần Redis sập |
| `runs/` | Báo cáo k6 của từng lượt |

Chạy lại: xem [`kaggle/compare/README.md`](../../../compare/README.md).
