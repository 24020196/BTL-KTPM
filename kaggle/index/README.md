# Thí nghiệm index

Tài liệu viết theo hai chuẩn hay dùng khi báo cáo đo hiệu năng:

- Các bước đánh giá hiệu năng có hệ thống của R. Jain, *The Art of Computer Systems Performance Analysis* (Wiley, 1991), chương 2: mục tiêu, thước đo, yếu tố, tải, thiết kế thí nghiệm, phân tích, trình bày.
- Danh sách kiểm tra "đo công bằng" cho database của M. Raasveldt và cộng sự, *Fair Benchmarking Considered Difficult: Common Pitfalls in Database Performance Testing* (DBTest 2018).

**Kết quả ngắn gọn** (1.000.000 đơn, hai lượt Kaggle ngày 13/12/2026):

- Hàng đợi của nhân viên ở Phase 1 đọc 2.000.006 dòng và mất 2 đến 3 giây. Có index thì còn 408 dòng, khoảng 4 ms.
- Lọc "đơn đã hoàn tất" **không** được sửa, còn chậm hơn gấp đôi.
- Đổi lại, thêm 2.000 đơn chậm hơn khoảng 3 lần và index của `orders` lớn thêm 40 MB.

## 1. Mục tiêu

Trả lời ba câu hỏi:

1. Ở Phase 1, câu truy vấn nào chậm dần khi quán có nhiều đơn hơn?
2. Các index nhóm thêm ở Phase 2 có sửa được câu đó không?
3. Đổi lại phải trả giá gì?

Thí nghiệm đi theo ba bước trên cùng một database: **đo Phase 1** để tìm vấn đề, **đề xuất** index kèm lý do, rồi **nghiệm thu** bằng cách chạy file nâng cấp index thật của repo và đo lại y hệt bài đo ban đầu.

**Phạm vi:** chỉ MySQL và các câu truy vấn. Không có app, không có mạng, không có cache, để thấy riêng tác dụng của index.

**Vì sao đo lại:** bài cũ ([`docs/phase2-explain.md`](../../docs/phase2-explain.md)) lấy mốc "trước" bằng cách tắt index trên schema Phase 2. Cách đó tắt luôn index mà MySQL tự tạo cho khóa ngoại (ví dụ trên `orders.user_id`), trong khi Phase 1 thật vẫn có. Bài mới xuất phát đúng từ schema Phase 1 (commit `be5eb8a`).

## 2. Thước đo

| Thước đo | Ý nghĩa | Vì sao chọn |
|---|---|---|
| Số dòng phải đọc | Số lần MySQL đọc một dòng từ bảng hoặc index (bộ đếm `Handler_read_*`) | Không phụ thuộc máy nhanh hay chậm, là thước đo chính |
| Thời gian | Trung vị của 15 lần chạy, tính bằng ms | Là thứ người dùng cảm nhận |
| Số dòng phải sắp xếp | Bộ đếm `Sort_rows` | Cho thấy index có giúp bỏ bước sắp xếp không |
| Kết quả trả về | Danh sách mã đơn, hoặc số đếm | Chắc chắn thêm index không làm đổi dữ liệu |
| Cái giá | Thời gian thêm 2.000 đơn, dung lượng index | Index làm việc ghi chậm hơn và tốn chỗ |

Kèm theo là kế hoạch chạy đầy đủ của từng câu (`EXPLAIN ANALYZE`), để biết MySQL dùng index nào.

## 3. Yếu tố thay đổi và giữ cố định

**Thay đổi:**

- Có hay không có index của Phase 2.
- Cỡ dữ liệu: 10.000 đơn (vài tháng), 100.000 (khoảng một năm của một quán), 1.000.000 (để thấy xu hướng).

**Giữ cố định:** máy, phiên bản MySQL, cấu hình, dữ liệu, câu truy vấn, thứ tự đo.

## 4. Tải

**Dữ liệu** sinh bằng [`data.sql`](data.sql), không dùng `seed.sql` (file đó phục vụ app demo và các test khác). Công thức cố định nên chạy lại ra đúng dữ liệu cũ.

| | Giá trị | Lý do |
|---|---|---|
| Khách | 2.000 | khách quen của một quán |
| Đơn đang xử lý | 200 đơn mới nhất | hàng đợi của quán không lớn lên theo thời gian |
| Đơn cũ | 95% hoàn tất, 5% bị hủy | |
| Loại đơn | 60% ăn tại quán, 40% giao hàng | |
| Thực đơn | 6 danh mục, 36 món | cỡ quán thật |

**Câu truy vấn** là đúng các câu app Phase 1 chạy, viết theo dạng Hibernate sinh ra. Mỗi lần mở danh sách đơn, app chạy hai câu (lấy trang 20 dòng và đếm tổng), nên một yêu cầu tính cả hai.

| Yêu cầu | Ai dùng | Code Phase 1 |
|---|---|---|
| Khách xem đơn của mình | khách | `OrderRepository.search`, `countMatching` |
| Nhân viên mở hàng đợi (4 trạng thái đang xử lý) | nhân viên | như trên |
| Nhân viên lọc đơn chờ tại bàn | nhân viên | như trên |
| Nhân viên lọc đơn đã hoàn tất | nhân viên | như trên |
| Thực đơn: tất cả món, và theo danh mục | khách | `FoodRepository.findActive` |

## 5. Thiết kế thí nghiệm

Với mỗi cỡ dữ liệu:

1. Tạo database bằng schema Phase 1, nạp dữ liệu.
2. Đo mọi yêu cầu: mỗi câu chạy nháp 3 lần, đo 15 lần, lấy trung vị.
3. Chạy file nâng cấp thật [`02_p2_menu_query_indexes.sql`](../../src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql).
4. Đo lại y hệt bước 2, so kết quả trả về.

Toàn bộ thí nghiệm được chạy **hai lượt** trên hai phiên Kaggle riêng rồi so hai bộ số, theo khuyến nghị chạy mỗi bài ít nhất hai lần để phát hiện phép đo không ổn định ([k6 testing guides](https://grafana.com/docs/k6/latest/testing-guides/automated-performance-testing/)). Số dòng phải đọc không phụ thuộc lần chạy; lượt thứ hai chủ yếu để kiểm tra thời gian.

**Ngưỡng đặt trước khi đo** (ghi trong [`run_index.py`](run_index.py)):

- Một yêu cầu **có vấn đề** nếu ở 1.000.000 đơn, Phase 1 phải đọc **ít nhất 100 lần** số dòng nó trả về.
- Yêu cầu có vấn đề **đạt** nếu ở 100.000 đơn, sau khi thêm index, **số dòng phải đọc giảm ít nhất 80%**, **thời gian giảm ít nhất 50%**, và kết quả trả về giống hệt ở mọi cỡ.
- Yêu cầu không có vấn đề thì không xét ngưỡng giảm, vì không có gì để sửa.
- Một index **đáng giữ** nếu có ít nhất một yêu cầu có vấn đề dùng nó và đạt. Index không yêu cầu nào cần thì chỉ đề xuất bỏ, không tự xóa.

## 6. Kết quả và diễn giải

Môi trường: Kaggle CPU 4 nhân, MySQL 8.4.10, buffer pool 4 GB. Số thô và kế hoạch chạy từng câu nằm ở [`results/run1`](results/run1/results.md) và [`results/run2`](results/run2/results.md). Trong các bảng dưới, hai số thời gian cách nhau bằng dấu `/` là lượt 1 và lượt 2.

### 6.1. Vấn đề ở Phase 1

Phase 1 không có index nào trên `orders.status`. Muốn lấy 20 đơn đang chờ, MySQL phải đọc cả bảng, và làm hai lần (lấy trang rồi đếm tổng). Số dòng phải đọc vì vậy tăng đúng theo số đơn:

| Nhân viên mở hàng đợi | 10.000 đơn | 100.000 đơn | 1.000.000 đơn |
|---|---|---|---|
| Dòng phải đọc | 20.006 | 200.006 | 2.000.006 |
| Thời gian (ms) | 23 / 31 | 206 / 288 | 1.967 / 2.841 |

Hai yêu cầu lọc đơn chờ tại bàn và lọc đơn đã hoàn tất cũng vậy. Khách xem đơn của mình thì không có vấn đề: Phase 1 đã có index trên `user_id` do MySQL tự tạo cho khóa ngoại. Thực đơn chỉ có 36 món nên cũng không chậm.

### 6.2. Đề xuất và lý do

Thêm index bắt đầu bằng `status`, tiếp theo là `order_type`, `created_at`, `id`. MySQL nhảy thẳng tới các đơn đúng trạng thái thay vì đọc cả bảng. Vì hàng đợi của quán không lớn lên theo thời gian, số dòng phải đọc sẽ gần như không đổi khi lịch sử đơn dài ra.

### 6.3. Nghiệm thu bằng đúng bài đo đó

Ở 100.000 đơn, cỡ dùng để xét ngưỡng:

| Yêu cầu | Dòng đọc trước → sau | Thời gian trước (ms) | Thời gian sau (ms) | Kết luận |
|---|---|---|---|---|
| Nhân viên mở hàng đợi | 200.006 → 408 | 206 / 288 | 3,7 / 3,7 | **Đạt** |
| Nhân viên lọc đơn chờ tại bàn | 200.006 → 51 | 166 / 244 | 1,6 / 1,5 | **Đạt** |
| Nhân viên lọc đơn đã hoàn tất | 200.006 → 189.622 | 276 / 341 | 531 / 638 | **Không đạt** |
| Khách xem đơn của mình | 102 → 71 | 1,7 / 1,8 | 1,8 / 2,1 | không có vấn đề, không xét |
| Thực đơn (hai yêu cầu) | gần như không đổi | dưới 1,5 | dưới 1,5 | không có vấn đề, không xét |

Ở 1.000.000 đơn:

| Yêu cầu | Dòng đọc trước → sau | Thời gian trước (ms) | Thời gian sau (ms) |
|---|---|---|---|
| Nhân viên mở hàng đợi | 2.000.006 → 408 | 1.967 / 2.841 | 3,9 / 4,2 |
| Nhân viên lọc đơn chờ tại bàn | 2.000.006 → 51 | 1.602 / 2.417 | 1,9 / 1,8 |
| Nhân viên lọc đơn đã hoàn tất | 2.000.006 → 1.899.622 | 2.619 / 3.390 | 5.812 / 6.881 |

Kết quả trả về trước và sau giống hệt nhau ở mọi yêu cầu, mọi cỡ.

**Vì sao lọc đơn đã hoàn tất chậm đi:**

- 95% đơn cũ là đơn hoàn tất, nên điều kiện `status = 'COMPLETED'` gần như không loại được dòng nào.
- MySQL vẫn chọn đi qua index, rồi từ index nhảy sang bảng để lấy từng dòng. Làm vậy gần một triệu lần thì chậm hơn đọc thẳng cả bảng.
- Vẫn phải sắp xếp: trong index, `order_type` đứng giữa `status` và `created_at`, mà câu này không lọc `order_type`, nên các đơn không theo thứ tự thời gian.

Hướng sửa, **chưa đo**: thêm index `(status, created_at, id)` để câu lấy trang khỏi sắp xếp. Câu đếm tổng vẫn phải đếm gần một triệu dòng, index không giải quyết được; muốn nhanh thì phải đổi cách làm, ví dụ không đếm tổng ở bộ lọc này.

### 6.4. Cái giá

| Cỡ | Thêm 2.000 đơn, trước (ms) | Thêm 2.000 đơn, sau (ms) | Index phụ của `orders` (MB) |
|---|---|---|---|
| 10.000 | 64 / 63 | 77 / 78 | 0,45 → 0,89 |
| 100.000 | 67 / 67 | 92 / 90 | 5,03 → 9,55 |
| 1.000.000 | 72 / 80 | 245 / 214 | 51,12 → 91,75 |

Ở 1.000.000 đơn, chạy file nâng cấp mất khoảng 21 giây.

### 6.5. Hai lượt có khớp nhau không

- **Số dòng đọc, số dòng sắp xếp, số dòng trả về và index được dùng:** giống nhau ở cả 144 giá trị đem so.
- **Thời gian:** không ổn định giữa hai phiên. Riêng các câu quét cả bảng, lượt 2 chậm hơn lượt 1 tới khoảng 50%, nhiều khả năng do máy Kaggle được cấp khác nhau về tốc độ.
- **Kết luận đạt hay không đạt:** giống nhau.

Vì vậy nên đọc thời gian theo độ lớn (hàng giây xuống vài ms), không theo từng mili-giây.

### 6.6. Kết luận cho từng index

| Index | Đề xuất | Lý do |
|---|---|---|
| `idx_orders_status_type_created_id` | Giữ | Sửa được hàng đợi và lọc đơn chờ tại bàn |
| `idx_orders_user_created_id` | Giữ | Không làm nhanh thêm đáng kể, nhưng MySQL đã dùng nó thay index khóa ngoại `fk_orders_user`, nên không xóa suông được |
| `idx_foods_status_category_id` | Có thể bỏ | Thực đơn 36 món, không đo được lợi ích |
| `idx_foods_status_id` | Có thể bỏ | Không câu nào dùng |

`run_index.py` xếp `idx_orders_user_created_id` vào nhóm "Không cần" vì chỉ xét tốc độ đọc; bảng trên bổ sung thêm ràng buộc khóa ngoại. Thí nghiệm không xóa index nào và chưa đo trường hợp sau khi bỏ.

## 7. Kiểm tra đo công bằng

Theo danh sách của Raasveldt và cộng sự:

| Mục cần kiểm tra | Bài này làm thế nào |
|---|---|
| So cùng một chức năng | Cùng câu truy vấn, cùng dữ liệu, cùng database; chỉ khác có hay không có index |
| Mốc "trước" đúng thực tế | Dùng schema Phase 1 thật, giữ index tự tạo cho khóa ngoại |
| Ghi đủ phiên bản và cấu hình | MySQL 8.4.10 (cùng dòng 8.4 với app), ghim mã SHA-256; cấu hình mặc định, chỉ đổi bộ nhớ đệm thành 4 GB; phiên bản, số CPU và commit được ghi vào `results.json` |
| Đo nóng hay lạnh | Đo nóng: chạy nháp trước, dữ liệu nằm hết trong RAM. Không đo trường hợp phải đọc ổ đĩa |
| Lặp lại nhiều lần | 15 lần mỗi câu, báo trung vị, lưu cả số thô từng lần |
| Kiểm tra kết quả đúng | So kết quả trả về trước và sau ở mọi cỡ |
| Người khác chạy lại được | Notebook, script và công thức sinh dữ liệu đều trong repo |

## 8. Cách chạy lại

1. Trên Kaggle: **File → Import Notebook**, chọn [`index_experiment.ipynb`](index_experiment.ipynb).
2. Settings: bật **Internet**, chọn CPU.
3. Ô đầu tiên: `REF` là nhánh hoặc commit cần đo.
4. **Run All**, giữ tab mở, khoảng 6 đến 8 phút. Xong thì tải `index.zip` ở mục Output.

Lượt thứ hai: tắt phiên cũ (Power off), mở lại notebook rồi Run All, tải về đặt tên khác (ví dụ `index-2.zip`).

Nếu Kaggle báo "Kernel died", bấm **Run All** lần nữa: phần đo chạy riêng nên vẫn tiếp tục. Chạy thử nhanh thì đặt `SIZES = "10000"`, số đo đó không dùng để kết luận.

| File | Làm gì |
|---|---|
| `index_experiment.ipynb` | Tải repo, cài MySQL, chạy bài đo, đóng gói kết quả |
| `setup_mysql.sh` | Tải MySQL 8.4.10 chính thức, kiểm mã, khởi động; sai phiên bản thì dừng |
| `data.sql` | Sinh dữ liệu theo cỡ |
| `run_index.py` | Chạy các bước, áp ngưỡng, xuất kết quả |
| `results/run1`, `results/run2` | Hai lượt chạy: `results.md` bảng tổng hợp, `results.json` số thô, `plans.txt` kế hoạch chạy từng câu |

## 9. Giới hạn

- Chỉ đo đường nóng. Khi phải đọc ổ đĩa, khác biệt giữa có và không có index thường còn lớn hơn.
- Đo từng câu một, không đo nhiều người truy cập cùng lúc.
- Dữ liệu giả lập theo các giả định ở mục 4. Quán có tỉ lệ đơn khác sẽ cho số khác.
- Đo trước rồi mới đo sau, không xen kẽ được vì index chỉ thêm một lần. Thời gian dưới 1 ms dễ nhiễu, nên dựa vào số dòng phải đọc là chính.
