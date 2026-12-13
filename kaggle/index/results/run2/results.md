# Kết quả thí nghiệm index

MySQL 8.4.10, 4 CPU, buffer pool 4096 MB. Mỗi câu chạy nháp 3 lần, đo 15 lần, lấy trung vị. "Dòng đọc" là tổng các lần MySQL đọc một dòng từ bảng hoặc index (Handler_read_*). Mỗi yêu cầu gồm câu lấy trang 20 dòng và câu đếm tổng đi kèm, như app Phase 1.

## Bước 1: Phase 1

Index có sẵn trong Phase 1 (gồm index MySQL tự tạo cho khóa ngoại):

- `foods.fk_foods_category` (category_id)
- `foods.PRIMARY` (id)
- `foods.uq_foods_name` (name)
- `orders.fk_orders_confirmed_by` (confirmed_by)
- `orders.fk_orders_user` (user_id)
- `orders.PRIMARY` (id)

| Yêu cầu | 10.000 đơn | 100.000 đơn | 1.000.000 đơn | Index dùng |
|---|---|---|---|---|
| Khách xem đơn của mình | 12 dòng đọc, 1,04 ms | 102 dòng đọc, 1,79 ms | 1.002 dòng đọc, 7,11 ms | fk_orders_user / fk_orders_user |
| Nhân viên mở hàng đợi (mặc định) | 20.006 dòng đọc, 31,03 ms | 200.006 dòng đọc, 288 ms | 2.000.006 dòng đọc, 2.841 ms | (không) / (không) |
| Nhân viên lọc đơn chờ tại bàn | 20.006 dòng đọc, 26,35 ms | 200.006 dòng đọc, 244 ms | 2.000.006 dòng đọc, 2.417 ms | (không) / (không) |
| Nhân viên lọc đơn đã hoàn tất | 20.006 dòng đọc, 36,20 ms | 200.006 dòng đọc, 341 ms | 2.000.006 dòng đọc, 3.390 ms | (không) / (không) |
| Thực đơn: tất cả món | 38 dòng đọc, 1,31 ms | 38 dòng đọc, 1,45 ms | 38 dòng đọc, 1,59 ms | PRIMARY |
| Thực đơn: theo danh mục | 7 dòng đọc, 0,63 ms | 7 dòng đọc, 0,56 ms | 7 dòng đọc, 0,82 ms | fk_foods_category |

## Bước 3: trước và sau khi chạy file nâng cấp

### 10.000 đơn

| Yêu cầu | Dòng đọc trước → sau | Dòng sắp xếp trước → sau | Thời gian trước → sau (ms) | Index dùng sau | Kết quả giống |
|---|---|---|---|---|---|
| Khách xem đơn của mình | 12 → 12 | 5 → 0 | 1,04 → 1,50 | idx_orders_user_created_id / idx_orders_user_created_id | có |
| Nhân viên mở hàng đợi (mặc định) | 20.006 → 408 | 20 → 20 | 31,03 → 3,51 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn chờ tại bàn | 20.006 → 51 | 20 → 0 | 26,35 → 1,55 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn đã hoàn tất | 20.006 → 18.622 | 20 → 20 | 36,20 → 61,96 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Thực đơn: tất cả món | 38 → 38 | 0 → 0 | 1,31 → 1,46 | PRIMARY | có |
| Thực đơn: theo danh mục | 7 → 6 | 0 → 0 | 0,63 → 0,78 | idx_foods_status_category_id | có |

### 100.000 đơn

| Yêu cầu | Dòng đọc trước → sau | Dòng sắp xếp trước → sau | Thời gian trước → sau (ms) | Index dùng sau | Kết quả giống |
|---|---|---|---|---|---|
| Khách xem đơn của mình | 102 → 71 | 20 → 0 | 1,79 → 2,07 | idx_orders_user_created_id / idx_orders_user_created_id | có |
| Nhân viên mở hàng đợi (mặc định) | 200.006 → 408 | 20 → 20 | 288 → 3,69 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn chờ tại bàn | 200.006 → 51 | 20 → 0 | 244 → 1,45 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn đã hoàn tất | 200.006 → 189.622 | 20 → 20 | 341 → 638 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Thực đơn: tất cả món | 38 → 38 | 0 → 0 | 1,45 → 1,48 | PRIMARY | có |
| Thực đơn: theo danh mục | 7 → 6 | 0 → 0 | 0,56 → 0,88 | idx_foods_status_category_id | có |

### 1.000.000 đơn

| Yêu cầu | Dòng đọc trước → sau | Dòng sắp xếp trước → sau | Thời gian trước → sau (ms) | Index dùng sau | Kết quả giống |
|---|---|---|---|---|---|
| Khách xem đơn của mình | 1.002 → 521 | 20 → 0 | 7,11 → 5,03 | idx_orders_user_created_id / idx_orders_user_created_id | có |
| Nhân viên mở hàng đợi (mặc định) | 2.000.006 → 408 | 20 → 20 | 2.841 → 4,20 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn chờ tại bàn | 2.000.006 → 51 | 20 → 0 | 2.417 → 1,81 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn đã hoàn tất | 2.000.006 → 1.899.622 | 20 → 20 | 3.390 → 6.881 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Thực đơn: tất cả món | 38 → 38 | 0 → 0 | 1,59 → 1,20 | PRIMARY | có |
| Thực đơn: theo danh mục | 7 → 6 | 0 → 0 | 0,82 → 0,58 | idx_foods_status_category_id | có |

## Đối chiếu ngưỡng

Có vấn đề: ở 1.000.000 đơn, Phase 1 đọc ít nhất 100 lần số dòng trả về. Đạt: ở 100.000 đơn, dòng đọc giảm ít nhất 80%, thời gian giảm ít nhất 50%, kết quả giống hệt ở mọi cỡ.

| Yêu cầu | Đọc / trả về (Phase 1, cỡ lớn nhất) | Có vấn đề | Dòng đọc giảm | Thời gian giảm | Kết luận |
|---|---|---|---|---|---|
| Khách xem đơn của mình | 50,10 lần | không | 30,40% | -15,90% | Không có vấn đề, không xét |
| Nhân viên mở hàng đợi (mặc định) | 100.000 lần | có | 99,80% | 98,70% | Đạt |
| Nhân viên lọc đơn chờ tại bàn | 100.000 lần | có | 100% | 99,40% | Đạt |
| Nhân viên lọc đơn đã hoàn tất | 100.000 lần | có | 5,20% | -86,90% | Không đạt |
| Thực đơn: tất cả món | 1,20 lần | không | 0,00% | -1,90% | Không có vấn đề, không xét |
| Thực đơn: theo danh mục | 1,40 lần | không | 14,30% | -56,70% | Không có vấn đề, không xét |

| Index | Yêu cầu dùng nó | Kết luận |
|---|---|---|
| `idx_foods_status_category_id` | Thực đơn: theo danh mục | Không cần (không yêu cầu nào có vấn đề dùng nó) |
| `idx_foods_status_id` | (không) | Không cần (không yêu cầu nào có vấn đề dùng nó) |
| `idx_orders_status_type_created_id` | Nhân viên mở hàng đợi (mặc định), Nhân viên lọc đơn chờ tại bàn, Nhân viên lọc đơn đã hoàn tất | Đáng giữ |
| `idx_orders_user_created_id` | Khách xem đơn của mình | Không cần (không yêu cầu nào có vấn đề dùng nó) |

## Cái giá của index

| Cỡ | Thêm 2.000 đơn trước → sau (ms) | Dung lượng index phụ của `orders` trước → sau (MB) |
|---|---|---|
| 10.000 | 62,83 → 78,18 | 0,45 → 0,89 |
| 100.000 | 67,08 → 90,09 | 5,03 → 9,55 |
| 1.000.000 | 80,27 → 214 | 51,12 → 91,75 |
