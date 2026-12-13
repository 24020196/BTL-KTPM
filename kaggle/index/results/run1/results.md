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
| Khách xem đơn của mình | 12 dòng đọc, 1,34 ms | 102 dòng đọc, 1,73 ms | 1.002 dòng đọc, 7,72 ms | fk_orders_user / fk_orders_user |
| Nhân viên mở hàng đợi (mặc định) | 20.006 dòng đọc, 23,01 ms | 200.006 dòng đọc, 206 ms | 2.000.006 dòng đọc, 1.967 ms | (không) / (không) |
| Nhân viên lọc đơn chờ tại bàn | 20.006 dòng đọc, 19,29 ms | 200.006 dòng đọc, 166 ms | 2.000.006 dòng đọc, 1.602 ms | (không) / (không) |
| Nhân viên lọc đơn đã hoàn tất | 20.006 dòng đọc, 28,09 ms | 200.006 dòng đọc, 276 ms | 2.000.006 dòng đọc, 2.619 ms | (không) / (không) |
| Thực đơn: tất cả món | 38 dòng đọc, 1,19 ms | 38 dòng đọc, 1,41 ms | 38 dòng đọc, 1,35 ms | PRIMARY |
| Thực đơn: theo danh mục | 7 dòng đọc, 0,60 ms | 7 dòng đọc, 0,52 ms | 7 dòng đọc, 0,68 ms | fk_foods_category |

## Bước 3: trước và sau khi chạy file nâng cấp

### 10.000 đơn

| Yêu cầu | Dòng đọc trước → sau | Dòng sắp xếp trước → sau | Thời gian trước → sau (ms) | Index dùng sau | Kết quả giống |
|---|---|---|---|---|---|
| Khách xem đơn của mình | 12 → 12 | 5 → 0 | 1,34 → 1,77 | idx_orders_user_created_id / idx_orders_user_created_id | có |
| Nhân viên mở hàng đợi (mặc định) | 20.006 → 408 | 20 → 20 | 23,01 → 4,51 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn chờ tại bàn | 20.006 → 51 | 20 → 0 | 19,29 → 1,55 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn đã hoàn tất | 20.006 → 18.622 | 20 → 20 | 28,09 → 53,47 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Thực đơn: tất cả món | 38 → 38 | 0 → 0 | 1,19 → 1,34 | PRIMARY | có |
| Thực đơn: theo danh mục | 7 → 6 | 0 → 0 | 0,60 → 0,67 | idx_foods_status_category_id | có |

### 100.000 đơn

| Yêu cầu | Dòng đọc trước → sau | Dòng sắp xếp trước → sau | Thời gian trước → sau (ms) | Index dùng sau | Kết quả giống |
|---|---|---|---|---|---|
| Khách xem đơn của mình | 102 → 71 | 20 → 0 | 1,73 → 1,83 | idx_orders_user_created_id / idx_orders_user_created_id | có |
| Nhân viên mở hàng đợi (mặc định) | 200.006 → 408 | 20 → 20 | 206 → 3,67 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn chờ tại bàn | 200.006 → 51 | 20 → 0 | 166 → 1,56 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn đã hoàn tất | 200.006 → 189.622 | 20 → 20 | 276 → 531 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Thực đơn: tất cả món | 38 → 38 | 0 → 0 | 1,41 → 1,26 | PRIMARY | có |
| Thực đơn: theo danh mục | 7 → 6 | 0 → 0 | 0,52 → 0,59 | idx_foods_status_category_id | có |

### 1.000.000 đơn

| Yêu cầu | Dòng đọc trước → sau | Dòng sắp xếp trước → sau | Thời gian trước → sau (ms) | Index dùng sau | Kết quả giống |
|---|---|---|---|---|---|
| Khách xem đơn của mình | 1.002 → 521 | 20 → 0 | 7,72 → 4,81 | idx_orders_user_created_id / idx_orders_user_created_id | có |
| Nhân viên mở hàng đợi (mặc định) | 2.000.006 → 408 | 20 → 20 | 1.967 → 3,90 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn chờ tại bàn | 2.000.006 → 51 | 20 → 0 | 1.602 → 1,86 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Nhân viên lọc đơn đã hoàn tất | 2.000.006 → 1.899.622 | 20 → 20 | 2.619 → 5.812 | idx_orders_status_type_created_id / idx_orders_status_type_created_id | có |
| Thực đơn: tất cả món | 38 → 38 | 0 → 0 | 1,35 → 1,33 | PRIMARY | có |
| Thực đơn: theo danh mục | 7 → 6 | 0 → 0 | 0,68 → 0,62 | idx_foods_status_category_id | có |

## Đối chiếu ngưỡng

Có vấn đề: ở 1.000.000 đơn, Phase 1 đọc ít nhất 100 lần số dòng trả về. Đạt: ở 100.000 đơn, dòng đọc giảm ít nhất 80%, thời gian giảm ít nhất 50%, kết quả giống hệt ở mọi cỡ.

| Yêu cầu | Đọc / trả về (Phase 1, cỡ lớn nhất) | Có vấn đề | Dòng đọc giảm | Thời gian giảm | Kết luận |
|---|---|---|---|---|---|
| Khách xem đơn của mình | 50,10 lần | không | 30,40% | -5,80% | Không có vấn đề, không xét |
| Nhân viên mở hàng đợi (mặc định) | 100.000 lần | có | 99,80% | 98,20% | Đạt |
| Nhân viên lọc đơn chờ tại bàn | 100.000 lần | có | 100% | 99,10% | Đạt |
| Nhân viên lọc đơn đã hoàn tất | 100.000 lần | có | 5,20% | -92,60% | Không đạt |
| Thực đơn: tất cả món | 1,20 lần | không | 0,00% | 10,30% | Không có vấn đề, không xét |
| Thực đơn: theo danh mục | 1,40 lần | không | 14,30% | -13,10% | Không có vấn đề, không xét |

| Index | Yêu cầu dùng nó | Kết luận |
|---|---|---|
| `idx_foods_status_category_id` | Thực đơn: theo danh mục | Không cần (không yêu cầu nào có vấn đề dùng nó) |
| `idx_foods_status_id` | (không) | Không cần (không yêu cầu nào có vấn đề dùng nó) |
| `idx_orders_status_type_created_id` | Nhân viên mở hàng đợi (mặc định), Nhân viên lọc đơn chờ tại bàn, Nhân viên lọc đơn đã hoàn tất | Đáng giữ |
| `idx_orders_user_created_id` | Khách xem đơn của mình | Không cần (không yêu cầu nào có vấn đề dùng nó) |

## Cái giá của index

| Cỡ | Thêm 2.000 đơn trước → sau (ms) | Dung lượng index phụ của `orders` trước → sau (MB) |
|---|---|---|
| 10.000 | 63,50 → 77,32 | 0,45 → 0,89 |
| 100.000 | 67,48 → 91,75 | 5,03 → 9,55 |
| 1.000.000 | 72,09 → 245 | 51,12 → 91,75 |
