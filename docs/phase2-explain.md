# `EXPLAIN ANALYZE`: query thực đơn và danh sách đơn (`T2.5`)

> **Đã có thí nghiệm thay thế:** [`kaggle/index/`](../kaggle/index/README.md) đo lại trên Kaggle, xuất phát từ schema Phase 1 thật. Bài dưới đây lấy mốc "không index" bằng cách tắt index trên schema Phase 2, nên mất cả index MySQL tự tạo cho khóa ngoại (ví dụ `orders.user_id`) mà Phase 1 có; mốc "trước" vì vậy tệ hơn thực tế. Vài tên trạng thái đơn trong bài cũng không có trong app.

Sinh bởi `MenuQueryExplainTest` (MySQL 8.4 Testcontainers, bảng tạo từ `schema.sql`, dữ liệu tổng hợp). "Không index" là cùng query kèm `IGNORE INDEX`. Đo trên laptop, 2 lần chạy; **thời gian dao động rất mạnh** (cùng một query theo danh mục: 10 ms và 94 ms), nên chỉ kết luận theo kiểu truy cập và số dòng đọc. Đây không phải đo tải.

## Kết luận

| Query | Có index mới thì MySQL làm gì | Đánh giá |
| :--- | :--- | :--- |
| Tất cả món, 36 món | Vẫn quét theo `PRIMARY` (36 dòng) | Index không được dùng |
| Tất cả món, 20.000 món | Dùng `idx_foods_status_category_id` rồi sắp xếp lại (18.000 dòng thay vì 20.000) | Không có lợi rõ ràng; có lần chậm hơn quét thẳng |
| Theo danh mục, 36 món | Dùng `idx_foods_status_category_id` (5 dòng thay vì 6) | Dùng index nhưng không đáng kể |
| Theo danh mục, 20.000 món | Dùng `idx_foods_status_category_id` (2.667 dòng thay vì 3.334) | Đọc ít hơn khoảng 20% |
| Khách xem đơn của mình | `idx_orders_user_created_id`, đọc 20 dòng thay vì 100.000 | Lợi rõ |
| Đơn đang chờ | `idx_orders_status_type_created_id`, đọc 2.000 dòng rồi sắp xếp | Lợi rõ |
| Đơn chờ tại bàn | `idx_orders_status_type_created_id`, đọc 20 dòng | Lợi rõ |
| Xem mọi trạng thái | Vẫn quét cả bảng và sắp xếp | Index không giúp |

- **Tách query không đổi kiểu truy cập:** query cũ `(:categoryId is null or ...)` và query tách cho cùng lựa chọn index, vì giá trị được điền thẳng vào SQL (Connector/J mặc định) nên MySQL tự rút gọn. Lợi ích của việc tách chỉ là code rõ hơn.
- **`idx_foods_status_id` không được dùng trong lần đo nào.** Chưa xóa; cần nhóm quyết.
- Quán thật chỉ vài chục món, nên index `foods` gần như không đổi độ trễ; phần giảm tải đọc đến từ cache.
- Chưa đo: query đếm `countMatching`, tìm kiếm, và ảnh hưởng của index lên tốc độ ghi.
- Ghi chú cho TV1: "xem mọi trạng thái" sẽ cần index theo `(created_at, id)` nếu số đơn lớn.

## Kết quả thô (lần chạy cuối)

```text
## Thực đơn: 36 món (cỡ quán thật)

### Tất cả, query cũ
[KHÔNG index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=0.482 rows=3.6) (actual time=2.25..3.14 rows=33 loops=1)
    -> Index scan on foods using PRIMARY  (cost=0.482 rows=36) (actual time=0.316..0.515 rows=36 loops=1)

[CÓ index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=3.85 rows=33) (actual time=0.0265..0.104 rows=33 loops=1)
    -> Index scan on foods using PRIMARY  (cost=3.85 rows=36) (actual time=0.0226..0.0761 rows=36 loops=1)


### Tất cả, query tách
[KHÔNG index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=0.482 rows=3.6) (actual time=0.0412..0.129 rows=33 loops=1)
    -> Index scan on foods using PRIMARY  (cost=0.482 rows=36) (actual time=0.034..0.0951 rows=36 loops=1)

[CÓ index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=3.85 rows=33) (actual time=0.0398..0.175 rows=33 loops=1)
    -> Index scan on foods using PRIMARY  (cost=3.85 rows=36) (actual time=0.0351..0.131 rows=36 loops=1)


### Theo danh mục, query cũ
[KHÔNG index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=1.05 rows=3) (actual time=0.0654..0.111 rows=5 loops=1)
    -> Index lookup on foods using fk_foods_category (category_id=3)  (cost=1.05 rows=6) (actual time=0.056..0.093 rows=6 loops=1)

[CÓ index]
-> Index lookup on foods using idx_foods_status_category_id (status='ACTIVE', category_id=3)  (cost=1.25 rows=5) (actual time=0.0395..0.0729 rows=5 loops=1)


### Theo danh mục, query tách
[KHÔNG index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=1.05 rows=3) (actual time=0.0361..0.0605 rows=5 loops=1)
    -> Index lookup on foods using fk_foods_category (category_id=3)  (cost=1.05 rows=6) (actual time=0.0287..0.0478 rows=6 loops=1)

[CÓ index]
-> Index lookup on foods using idx_foods_status_category_id (status='ACTIVE', category_id=3)  (cost=1.25 rows=5) (actual time=0.0481..0.0853 rows=5 loops=1)


## Thực đơn: 20.000 món

### Tất cả, query cũ
[KHÔNG index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=266 rows=1981) (actual time=4.03..273 rows=18000 loops=1)
    -> Index scan on foods using PRIMARY  (cost=266 rows=19805) (actual time=4.01..232 rows=20000 loops=1)

[CÓ index]
-> Sort: foods.id  (cost=1207 rows=9902) (actual time=163..176 rows=18000 loops=1)
    -> Index lookup on foods using idx_foods_status_category_id (status='ACTIVE')  (cost=1207 rows=9902) (actual time=0.137..120 rows=18000 loops=1)


### Tất cả, query tách
[KHÔNG index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=252 rows=1981) (actual time=0.0685..87.7 rows=18000 loops=1)
    -> Index scan on foods using PRIMARY  (cost=252 rows=19805) (actual time=0.0573..62.9 rows=20000 loops=1)

[CÓ index]
-> Sort: foods.id  (cost=1376 rows=9902) (actual time=404..431 rows=18000 loops=1)
    -> Index lookup on foods using idx_foods_status_category_id (status='ACTIVE')  (cost=1376 rows=9902) (actual time=6.41..317 rows=18000 loops=1)


### Theo danh mục, query cũ
[KHÔNG index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=383 rows=1667) (actual time=0.0826..27.3 rows=2667 loops=1)
    -> Index lookup on foods using fk_foods_category (category_id=3)  (cost=383 rows=3334) (actual time=0.0722..22.6 rows=3334 loops=1)

[CÓ index]
-> Index lookup on foods using idx_foods_status_category_id (status='ACTIVE', category_id=3)  (cost=483 rows=2667) (actual time=0.0596..18.7 rows=2667 loops=1)


### Theo danh mục, query tách
[KHÔNG index]
-> Filter: (foods.`status` = 'ACTIVE')  (cost=383 rows=1667) (actual time=0.0528..21.9 rows=2667 loops=1)
    -> Index lookup on foods using fk_foods_category (category_id=3)  (cost=383 rows=3334) (actual time=0.0455..18.4 rows=3334 loops=1)

[CÓ index]
-> Index lookup on foods using idx_foods_status_category_id (status='ACTIVE', category_id=3)  (cost=598 rows=2667) (actual time=3.66..94.4 rows=2667 loops=1)


## Đơn hàng: 100.000 đơn, 500 khách, trang 20 dòng

### Khách xem đơn của mình
[KHÔNG index]
-> Limit: 20 row(s)  (cost=10110 rows=20) (actual time=136..136 rows=20 loops=1)
    -> Sort: orders.created_at DESC, orders.id DESC, limit input to 20 row(s) per chunk  (cost=10110 rows=99575) (actual time=136..136 rows=20 loops=1)
        -> Filter: ((orders.user_id = 7) and (orders.`status` in ('PENDING','CONFIRMED','PREPARING','READY','DELIVERING','COMPLETED','CANCELLED')))  (cost=10110 rows=99575) (actual time=1.16..135 rows=200 loops=1)
            -> Table scan on orders  (cost=10110 rows=99575) (actual time=1.01..121 rows=100000 loops=1)

[CÓ index]
-> Limit: 20 row(s)  (cost=61.2 rows=20) (actual time=0.389..0.426 rows=20 loops=1)
    -> Filter: (orders.`status` in ('PENDING','CONFIRMED','PREPARING','READY','DELIVERING','COMPLETED','CANCELLED'))  (cost=61.2 rows=112) (actual time=0.386..0.421 rows=20 loops=1)
        -> Index lookup on orders using idx_orders_user_created_id (user_id=7) (reverse)  (cost=61.2 rows=200) (actual time=0.264..0.274 rows=20 loops=1)


### Nhân viên lọc đơn đang chờ
[KHÔNG index]
-> Limit: 20 row(s)  (cost=10110 rows=20) (actual time=177..177 rows=20 loops=1)
    -> Sort: orders.created_at DESC, orders.id DESC, limit input to 20 row(s) per chunk  (cost=10110 rows=99575) (actual time=177..177 rows=20 loops=1)
        -> Filter: (orders.`status` = 'PENDING')  (cost=10110 rows=99575) (actual time=0.113..175 rows=2000 loops=1)
            -> Table scan on orders  (cost=10110 rows=99575) (actual time=0.0513..153 rows=100000 loops=1)

[CÓ index]
-> Limit: 20 row(s)  (cost=657 rows=20) (actual time=17.9..17.9 rows=20 loops=1)
    -> Sort: orders.created_at DESC, orders.id DESC, limit input to 20 row(s) per chunk  (cost=657 rows=2000) (actual time=17.9..17.9 rows=20 loops=1)
        -> Index lookup on orders using idx_orders_status_type_created_id (status='PENDING')  (cost=657 rows=2000) (actual time=0.332..15.7 rows=2000 loops=1)


### Nhân viên lọc đơn chờ tại bàn
[KHÔNG index]
-> Limit: 20 row(s)  (cost=10110 rows=20) (actual time=174..174 rows=20 loops=1)
    -> Sort: orders.created_at DESC, orders.id DESC, limit input to 20 row(s) per chunk  (cost=10110 rows=99575) (actual time=174..174 rows=20 loops=1)
        -> Filter: ((orders.`status` = 'PENDING') and (orders.order_type = 'DINE_IN'))  (cost=10110 rows=99575) (actual time=0.116..171 rows=2000 loops=1)
            -> Table scan on orders  (cost=10110 rows=99575) (actual time=0.0576..141 rows=100000 loops=1)

[CÓ index]
-> Limit: 20 row(s)  (cost=657 rows=20) (actual time=0.153..0.182 rows=20 loops=1)
    -> Index lookup on orders using idx_orders_status_type_created_id (status='PENDING', order_type='DINE_IN') (reverse)  (cost=657 rows=2000) (actual time=0.152..0.178 rows=20 loops=1)


### Nhân viên xem mọi trạng thái
[KHÔNG index]
-> Limit: 20 row(s)  (cost=10170 rows=20) (actual time=474..474 rows=20 loops=1)
    -> Sort: orders.created_at DESC, orders.id DESC, limit input to 20 row(s) per chunk  (cost=10170 rows=99575) (actual time=474..474 rows=20 loops=1)
        -> Filter: (orders.`status` in ('PENDING','CONFIRMED','PREPARING','READY','DELIVERING','COMPLETED','CANCELLED'))  (cost=10170 rows=99575) (actual time=1.39..420 rows=100000 loops=1)
            -> Table scan on orders  (cost=10170 rows=99575) (actual time=1.38..220 rows=100000 loops=1)

[CÓ index]
-> Limit: 20 row(s)  (cost=10110 rows=20) (actual time=527..527 rows=20 loops=1)
    -> Sort: orders.created_at DESC, orders.id DESC, limit input to 20 row(s) per chunk  (cost=10110 rows=99575) (actual time=527..527 rows=20 loops=1)
        -> Filter: (orders.`status` in ('PENDING','CONFIRMED','PREPARING','READY','DELIVERING','COMPLETED','CANCELLED'))  (cost=10110 rows=99575) (actual time=0.0724..464 rows=100000 loops=1)
            -> Table scan on orders  (cost=10110 rows=99575) (actual time=0.0518..231 rows=100000 loops=1)
```
