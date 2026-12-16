# Báo cáo tổng hợp thí nghiệm Phase 2 của ByteMe

Ngày đo 16/12/2026 (UTC+7) · 4 thí nghiệm · 14 vòng tải chính · 802.862 yêu cầu HTTP

## Mục lục

1. [Kết quả chính](#1-kết-quả-chính)
2. [Cách tổ chức và đọc kết quả](#2-cách-tổ-chức-và-đọc-kết-quả)
3. [TN1. Đặt hàng đồng thời và bảo toàn tồn kho](#3-tn1-đặt-hàng-đồng-thời-và-bảo-toàn-tồn-kho)
4. [TN2. Đọc thực đơn qua Redis và tách luồng đọc, ghi](#4-tn2-đọc-thực-đơn-qua-redis-và-tách-luồng-đọc-ghi)
5. [TN3. Bảo vệ luồng đặt món khi xác thực quá tải](#5-tn3-bảo-vệ-luồng-đặt-món-khi-xác-thực-quá-tải)
6. [TN4. Kiểm tra hệ thống tích hợp qua Gatekeeper](#6-tn4-kiểm-tra-hệ-thống-tích-hợp-qua-gatekeeper)
7. [Các phép kiểm tra bổ sung](#7-các-phép-kiểm-tra-bổ-sung)
8. [Kết luận và hướng kiểm chứng tiếp](#8-kết-luận-và-hướng-kiểm-chứng-tiếp)

## 1. Kết quả chính

Cả 14 vòng đo đều hợp lệ. Hai kết quả rõ nhất là tồn kho khớp với đơn hàng sau khi có khóa (TN1) và số giao dịch MySQL giảm mạnh khi tách luồng đọc (TN2). Độ trễ đọc thực đơn ở TN2 thì gần bằng mức ban đầu.

Ở vòng đầu của TN1, không món nào có tồn kho âm. Tuy vậy, ba món chỉ có 450 đơn vị mà các đơn chưa hủy chứa tới 1.916 đơn vị. Như vậy hệ thống đã bán vượt, kho trừ thiếu 1.504 đơn vị. Sau khi nhóm bổ sung khóa, số liệu của cả sáu món đều khớp. Vì vậy cần đối chiếu đơn hàng với tồn kho, không chỉ kiểm tra tồn kho âm.

| Thí nghiệm | Câu hỏi | Kết quả nổi bật | Điểm cần lưu ý |
|---|---|---|---|
| [TN1](../phase2-benchmark/results/tn1/nghiemthu.md) | Nhiều khách đặt cùng món có làm sai tồn kho? | Cả ba vòng có khóa đều khớp kho. Vòng cuối xử lý thành công 13 lần thử lại do xung đột. | p95 tạo đơn tăng khi áp dụng thứ tự khóa cố định. |
| [TN2](../phase2-benchmark/results/tn2/nghiemthu.md) | Redis và việc tách luồng đọc giúp giảm bao nhiêu việc cho MySQL? | Số lệnh `COMMIT` trên 1.000 yêu cầu giảm 90,7% so với vòng đầu. | p95 đọc thực đơn đạt 496,88 ms, sát ngưỡng 500 ms và gần bằng mức ban đầu. |
| [TN3](../phase2-benchmark/results/tn3/nghiemthu.md) | Khi xác thực quá tải, khách có thể tiếp tục xem món và đặt hàng không? | p95 xem danh sách món giảm từ 518,97 xuống 259,94 ms. Số đơn tạo thành công tăng từ 3.873 lên 5.303. | 99,39% yêu cầu xác thực nhận mã 429 khi các máy khách dùng chung IP. |
| [TN4](../phase2-benchmark/results/tn4/nghiemthu.md) | Hệ thống tích hợp qua Gatekeeper xử lý tải và kiểm soát truy cập ra sao? | Vòng cuối ghi nhận 4.726 đơn khớp với cơ sở dữ liệu và chặn cả 3.371 lần gọi trực tiếp vào backend trong phép thử. | 96,42% lượt tìm kiếm bị giới hạn. p95 tạo đơn vẫn ở mức 1,68 giây. |

## 2. Cách tổ chức và đọc kết quả

Nhóm chạy [kịch bản k6 trên Kaggle](../phase2-benchmark/kernel/benchmark_runner.ipynb) với 4 vCPU, 30 GB RAM, MySQL 8.4 và Redis 7 cho các cấu hình cần Redis. Mỗi vòng dùng một bộ JAR riêng và một kịch bản tải dài 180 giây. TN1 đến TN3 gọi thẳng backend. TN4 chuyển từ gọi trực tiếp sang đi qua Gatekeeper từ vòng thứ hai.

| Kịch bản | Số vòng | Số người dùng ảo cao nhất | Hoạt động chính | Tổng yêu cầu HTTP |
|---|---:|---:|---|---:|
| [TN1](../phase2-benchmark/dataset/scripts/tn1/k6_tn1.js) | 4 | 55 | Sửa giỏ, đặt, xác nhận và hủy đơn | 157.021 |
| [TN2](../phase2-benchmark/dataset/scripts/tn2/k6_tn2.js) | 3 | 320 | Xem thực đơn, đặt món và cập nhật dữ liệu món | 192.586 |
| [TN3](../phase2-benchmark/dataset/scripts/tn3/k6_tn3.js) | 3 | 200 | Đăng nhập, đăng ký xen kẽ xem món và đặt hàng | 225.054 |
| [TN4](../phase2-benchmark/dataset/scripts/tn4/k6_tn4.js) | 4 | 500 | Truy cập qua cổng, đặt hàng và kiểm tra bộ lọc | 228.201 |

Trong cả 14 vòng, k6 kết thúc với mã 0, không bỏ lượt chạy và không ghi nhận cảnh báo thiết lập. Tổng số yêu cầu theo từng API khớp với tổng HTTP của mỗi vòng. Hai lượt ngắt Redis của TN2 được tính riêng.

**Độ trễ.** p95 bằng 500 ms nghĩa là 95% phản hồi hoàn tất trong 500 ms hoặc ít hơn. p99 và p99,9 mô tả những phản hồi chậm nhất. [Bộ thu k6](../phase2-benchmark/dataset/scripts/common/k6_common.js) tính cả phản hồi từ chối. Mỗi người dùng ảo chờ phản hồi rồi mới tiếp tục, nên hệ thống trả 429 nhanh có thể ghi nhận nhiều yêu cầu hơn dù phục vụ được ít người hơn.

**Đơn hàng và tồn kho.** Cột “Đơn tạo” đếm phản hồi HTTP 201 có mã đơn. Một đơn đã tạo vẫn có thể bị hủy sau đó. Để đối soát kho, nhóm tính `|tồn đầu − số lượng trong đơn chưa hủy − tồn cuối|` cho từng món rồi cộng các giá trị tuyệt đối. Cách tính này tránh để sai lệch thừa và thiếu ở hai món triệt tiêu nhau.

**Mốc so sánh.** Mỗi thí nghiệm có cấu hình `base` riêng. Chẳng hạn, TN3 đã bật khóa và thử lại giao dịch ngay từ đầu, còn TN1 đo chính các thay đổi này. Các bảng dưới đây chỉ so sánh các vòng trong cùng thí nghiệm. Tên vòng dẫn tới tệp số liệu gốc.

## 3. TN1. Đặt hàng đồng thời và bảo toàn tồn kho

Nhóm tăng tải lên 55 người dùng ảo trong 30 giây, giữ mức này hai phút rồi giảm về 0. Ba thay đổi được thêm lần lượt là khóa bi quan khi cập nhật dữ liệu, lấy khóa theo thứ tự cố định và thử lại giao dịch khi cơ sở dữ liệu gặp lỗi tạm thời. k6 không gửi lại yêu cầu HTTP.

| Vòng | Đơn tạo / lần gọi | Lệch kho (đơn vị) | Deadlock MySQL | HTTP 409 do deadlock | HTTP 500 | p95 / p99 tạo đơn (ms) |
|---|---:|---:|---:|---:|---:|---:|
| [base](../phase2-benchmark/results/tn1/base/run_result.json) | 958 / 8.211 | 1.504 | 1.219 | 1.219 | 13 | 305,50 / 428,20 |
| [v1_lock](../phase2-benchmark/results/tn1/v1_lock/run_result.json) | 312 / 8.979 | 0 | 296 | 296 | 0 | 270,91 / 397,98 |
| [v2_order](../phase2-benchmark/results/tn1/v2_order/run_result.json) | 1.239 / 5.282 | 0 | 10 | 10 | 0 | 792,03 / 946,97 |
| [v3_retry](../phase2-benchmark/results/tn1/v3_retry/run_result.json) | 1.191 / 7.038 | 0 | 13 | 0 | 0 | 663,39 / 813,86 |

Ở `base`, ba món đầu có tổng tồn ban đầu 450 đơn vị. Cuối vòng, kho còn 38, suy ra chỉ có thể bán 412 đơn vị. Các đơn chưa hủy lại chứa 1.916 đơn vị. Chênh lệch 1.504 đơn vị tập trung ở đúng ba món này. [Phép đối soát SQL](../phase2-benchmark/dataset/scripts/tn1/runner_tn1.py) cho thấy từ `v1_lock`, cả sáu món đều khớp.

Khi hai giao dịch cùng chờ khóa do nhau giữ, MySQL có thể phải hủy một giao dịch để phá thế chờ vòng (deadlock). Từ `v1_lock` sang `v2_order`, số deadlock trên 1.000 yêu cầu giảm từ 6,34 xuống 0,34. Đổi lại, p95 tạo đơn tăng gần ba lần. Riêng `v1_lock` có tới 8.460 phản hồi thiếu hàng, nên p95 thấp nhất ở vòng này chưa cho biết khách đặt thành công phải chờ bao lâu.

Ở `v3_retry`, MySQL vẫn ghi nhận 13 deadlock. Backend thử lại thành công cả 13 lần và không trả lỗi `409 DB_DEADLOCK` nào cho khách. Số đơn trong cơ sở dữ liệu khớp với 1.191 phản hồi tạo đơn. Mẫu 13 lần còn nhỏ, và vòng trước thực tế tạo được nhiều đơn hơn.

## 4. TN2. Đọc thực đơn qua Redis và tách luồng đọc, ghi

Đợt đo lại dùng 200 món thuộc bốn danh mục. Trong 1.000 lượt chọn thao tác, kịch bản dành 979 lượt cho đọc thực đơn, 20 lượt cho đặt hàng và một lượt cho quản trị. Mỗi thao tác có thể phát sinh nhiều yêu cầu HTTP. Nhóm dành riêng món số 4 cho quản trị và phân bổ đơn hàng trên 199 món còn lại.

Ở `v1_cache`, ứng dụng tìm dữ liệu trong Redis trước khi truy vấn MySQL, nhưng đường đọc vẫn nằm trong `@Transactional(readOnly = true)`. Vì vậy mỗi yêu cầu vẫn mượn một kết nối MySQL dù dữ liệu đã có trong Redis. Ở `v2_cqrs`, nhóm tách phần đọc sang `MenuQueryService` không mở giao dịch, nên các lần trúng cache không cần mượn kết nối.

| Vòng | Lượt đọc thực đơn | p95 / p99 đọc (ms) | Lệnh SELECT | Lệnh COMMIT | Lượt mượn kết nối | Số yêu cầu chờ kết nối cao nhất ghi nhận |
|---|---:|---:|---:|---:|---:|---:|
| [base](../phase2-benchmark/results/tn2/base/run_result.json) | 59.548 | 494,90 / 714,58 | 105.107 | 63.182 | 63.049 | 29 |
| [v1_cache](../phase2-benchmark/results/tn2/v1_cache/run_result.json) | 59.498 | 529,65 / 730,31 | 22.263 | 63.108 | 63.173 | 57 |
| [v2_cqrs](../phase2-benchmark/results/tn2/v2_cqrs/run_result.json) | 62.312 | 496,88 / 695,82 | 24.430 | 6.124 | 11.820 | 0 |

**MySQL xử lý ít việc hơn.** Redis giúp giảm số lệnh `SELECT` ngay ở vòng thứ hai, trong khi số lệnh `COMMIT` và số lượt mượn kết nối gần như giữ nguyên vì đường đọc vẫn mở giao dịch. Số yêu cầu chờ kết nối cao nhất còn tăng từ 29 lên 57, và `v1_cache` có p95 đọc cao nhất trong ba vòng. Sau khi tách luồng đọc, số lệnh `COMMIT` giảm còn 6.124. Tính trên 1.000 yêu cầu HTTP để điều chỉnh chênh lệch tải, vòng cuối giảm 77,8% số lệnh `SELECT` và 90,7% số lệnh `COMMIT` so với `base`.

**Khách xem thực đơn vẫn chờ gần nửa giây ở p95.** Vòng cuối đạt cả hai ngưỡng p95 dưới 500 ms và p99 dưới 1.200 ms. Tỷ lệ tìm thấy thông tin món trong cache đạt 95,98% ở danh sách và 96,30% ở trang chi tiết. Tuy vậy, p95 cao hơn `base` 1,98 ms và p99,9 tăng từ 1.101,85 lên 1.123,39 ms. Lợi ích đo được rõ nhất nằm ở số giao dịch MySQL.

**Tính nhất quán của dữ liệu.** Cả ba vòng đều khớp kho trên 199 món. Món số 4 giữ nguyên tên sau khi hệ thống từ chối yêu cầu đổi sang tên trùng. Sau khi kết thúc tải, nhóm cập nhật giá rồi đọc lại năm lần ở mỗi vòng. Cả năm lần đều trả đúng giá mới. Phép thử này chưa kiểm tra việc đọc giá trong lúc nhiều người cùng cập nhật.

**Khi Redis ngừng hoạt động.** Trong [phép thử riêng](../phase2-benchmark/dataset/scripts/tn2/runner_tn2.py) kéo dài 45 giây với 50 người dùng ảo, nhóm dừng Redis khoảng 15 giây. Hai vòng có cache ghi nhận lần lượt 7.863 và 7.653 yêu cầu, không có lỗi ngoài dự kiến. Số liệu này gộp cả thời gian trước, trong và sau khi dừng Redis.

**Hai đợt đo TN2.** Đợt đầu dùng 28 món, 15% lượt đặt hàng dồn vào ba món, và vòng `base` chưa có khóa của TN1. Ở đợt này, `v2_cqrs` có p95 đọc 1.830 ms, không đạt ngưỡng 500 ms (số liệu còn trong lịch sử git, commit `e5179f9`). Đợt đo lại ở trên dùng 200 món, 2% lượt đặt hàng rải trên 199 món và `base` đã có khóa, để ba vòng chỉ khác nhau ở cache và cách tách luồng đọc. [Biên bản đo lại](../phase2-benchmark/results/tn2/nghiemthu.md) ghi đạt 6/6 tiêu chí. Do hai đợt dùng kịch bản tải khác nhau, không thể quy chênh lệch giữa hai đợt cho thay đổi mã nguồn. Kết quả đợt đo lại chỉ áp dụng cho tải thiên về đọc.

## 5. TN3. Bảo vệ luồng đặt món khi xác thực quá tải

Nhóm chạy đồng thời các thao tác đăng nhập, đăng ký, xem món và đặt hàng. Cả ba vòng đều tắt cache thực đơn và dùng chung cơ chế khóa, sắp thứ tự khóa và thử lại giao dịch của TN1. Cấu hình `base` đã giới hạn đăng nhập theo IP, vì vậy có phản hồi 429 ngay từ vòng đầu.

| Vòng | p95 / p99 danh sách món (ms) | p95 tạo đơn (ms) | Đơn tạo / lần gọi | 429 / yêu cầu xác thực | 503 AUTH_BUSY | Đăng ký thành công |
|---|---:|---:|---:|---:|---:|---:|
| [base](../phase2-benchmark/results/tn3/base/run_result.json) | 518,97 / 799,85 | 569,09 | 3.873 / 5.213 | 10.321 / 15.597 | 0 | 2.692 |
| [v1_bulkhead](../phase2-benchmark/results/tn3/v1_bulkhead/run_result.json) | 365,99 / 589,11 | 409,73 | 4.612 / 6.121 | 12.143 / 18.342 | 107 | 3.070 |
| [v2_ratelimit](../phase2-benchmark/results/tn3/v2_ratelimit/run_result.json) | 259,94 / 423,79 | 304,94 | 5.303 / 7.043 | 20.952 / 21.081 | 15 | 16 |

Ở `v1_bulkhead`, backend chỉ cho phép tối đa tám tác vụ băm hoặc kiểm tra mật khẩu bằng BCrypt cùng lúc. Khi hết chỗ, backend trả `503 AUTH_BUSY`. Ngay ở bước này, p95 danh sách món đã xuống dưới 500 ms. Trong cả ba vòng, số liệu của sáu món đều khớp với đơn hàng. Nhóm không ghi nhận lỗi 500 hay phản hồi 503 ở luồng xem món và đặt hàng. Tuy vậy, MySQL vẫn ghi nhận 473, 594 và 763 deadlock ở ba vòng, và khách nhận lần lượt 4, 1 và 4 lỗi `409 DB_DEADLOCK`. Khác với vòng cuối của TN1, cơ chế thử lại chưa xử lý hết deadlock ở tải này. Nhóm chưa tìm ra nguyên nhân.

Ở `v2_ratelimit`, nhóm dùng Redis để giới hạn tần suất và mở rộng giới hạn sang cả đăng ký. Trong 20.952 phản hồi 429 có 13.952 lượt đăng nhập và 7.000 lượt đăng ký. Chỉ 129 yêu cầu xác thực vượt qua giới hạn này, trong đó có 24 lượt đăng nhập và 16 lượt đăng ký thành công.

Kết quả cho thấy luồng đặt món vẫn hoạt động khi hệ thống từ chối phần lớn lưu lượng xác thực. Do các máy khách dùng chung một IP và kịch bản có cả thông tin đăng nhập sai, chưa thể xác định tỷ lệ khách hợp lệ bị chặn nhầm. Độ trễ đăng ký thấp ở vòng cuối chủ yếu phản ánh thời gian trả lời từ chối.

Báo cáo dùng [ba vòng TN3 đã đo lại](../phase2-benchmark/results/tn3/nghiemthu.md). Nhóm đã bỏ `LoadSheddingFilter` vì lần thử trước không ghi nhận yêu cầu nào bị bộ lọc này từ chối. Các kết quả trên chỉ đánh giá giới hạn BCrypt và giới hạn tần suất.

## 6. TN4. Kiểm tra hệ thống tích hợp qua Gatekeeper

Nhóm tăng tải từ 50 lên 200 rồi 500 người dùng ảo. Sau vòng gọi thẳng backend, nhóm lần lượt đưa Gatekeeper vào đường đi của yêu cầu, bật bộ lọc và xác thực nội bộ, rồi tích hợp các thay đổi ở backend, gồm cache, bảo vệ xác thực và kiểm soát giao dịch.

| Vòng | Tổng HTTP | Đơn tạo / lần gọi | Lệch kho (đơn vị) | HTTP 500 / 504 | p95 / p99 tạo đơn (ms) |
|---|---:|---:|---:|---:|---:|
| [base](../phase2-benchmark/results/tn4/base/run_result.json) | 18.859 | 816 / 1.773 | 685 | 30 / 0 | 6.049,40 / 8.136,21 |
| [v1_gateway](../phase2-benchmark/results/tn4/v1_gateway/run_result.json) | 55.283 | 2.290 / 5.059 | 2.050 | 84 / 24 | 2.326,45 / 3.224,47 |
| [v2_filters](../phase2-benchmark/results/tn4/v2_filters/run_result.json) | 79.962 | 2.643 / 7.254 | 3.251 | 89 / 0 | 1.690,53 / 2.311,74 |
| [v3_parity](../phase2-benchmark/results/tn4/v3_parity/run_result.json) | 74.097 | 4.726 / 6.758 | 0 | 0 / 0 | 1.679,88 / 2.202,82 |

**Đơn hàng và tồn kho.** Tại `v1_gateway`, MySQL ghi nhận nhiều hơn k6 một đơn và chín tài khoản. Cùng vòng có 24 phản hồi 504, nhưng chưa có dữ liệu ghép từng yêu cầu với giao dịch để xác định nguyên nhân. Đến `v3_parity`, số đơn và tài khoản đều khớp. Cả năm món dùng để đối soát đều có sai lệch bằng 0. Món số 4 được kiểm tra riêng vì quản trị viên cập nhật món này trong lúc chạy.

**Hiệu quả của bộ lọc.** Ở `v2_filters`, cả 3.654 lần gọi thẳng backend trong phép thử đều nhận 403. Ở `v3_parity`, nhóm ghi nhận các kết quả sau.

| Phép thử ở vòng tích hợp | Kết quả |
|---|---:|
| Gọi thẳng backend trên các đường dẫn kiểm tra | 3.371 / 3.371 nhận 403 |
| Gửi nội dung vượt giới hạn kích thước | 3.346 / 3.346 nhận 413 |
| Gửi nội dung hợp lệ khoảng 700 KB | 1.131 / 1.131 nhận 200 |
| Tìm kiếm món, gồm cả lượt gửi dồn dập | 9.684 / 10.044 nhận 429 |

**Khả năng phục vụ.** Vòng cuối nhận ít hơn 5.865 yêu cầu HTTP so với `v2_filters` nhưng tạo thành công nhiều hơn 2.083 đơn. Tỷ lệ tạo đơn tăng từ 36,44% lên 69,93%. Trong khi đó, chỉ 360 lượt tìm kiếm không bị giới hạn ở cổng. Cần đo riêng tìm kiếm thông thường và tìm kiếm dồn dập để đánh giá ảnh hưởng đến khách.

**So với Phase 1.** [Biên bản TN4](../phase2-benchmark/results/tn4/nghiemthu.md) ghi mốc Phase 1 khoảng 99 yêu cầu/giây, p95 toàn hệ thống 8,56 giây và p99 10,02 giây. Tệp số liệu gốc của Phase 1 không có trong repo. Chia 74.097 yêu cầu cho 180 giây của kịch bản, vòng tích hợp đạt khoảng 411,7 yêu cầu/giây, gồm cả các phản hồi từ chối. Thao tác thêm vào giỏ có p95 cao nhất ở vòng này, 1.773,68 ms. Phân vị của từng API và phân vị toàn hệ thống có tập mẫu khác nhau, nên chưa thể suy ra mọi thao tác đều nhanh hơn theo cùng một tỷ lệ.

Trong thời gian thử tải, [số liệu vòng tích hợp](../phase2-benchmark/results/tn4/v3_parity/run_result.json) ghi nhận tới 200 luồng Tomcat bận và 190 yêu cầu chờ kết nối cơ sở dữ liệu. Bản chạy TN4 còn ghi nhận hoạt động của `LoadSheddingFilter`, với 0 lần từ chối. TN4 diễn ra trước khi nhóm gỡ bộ lọc này và đo lại TN3. Vì vậy, kết quả TN4 gắn với bộ JAR đã chạy hôm đó.

## 7. Các phép kiểm tra bổ sung

### Phân quyền và bảo mật qua Gatekeeper

Nhóm kiểm tra riêng trên hệ thống Docker Compose gồm Gatekeeper, backend, MySQL và Redis. Các phép kiểm tra này không cộng vào tổng yêu cầu k6.

| Phép kiểm tra | Kết quả và phạm vi |
|---|---|
| [OWASP ZAP](../zap/phase2/zap-gatekeeper-api.md) | 0 cảnh báo cao, 0 trung bình, 1 thấp và 3 thông tin. Cảnh báo thấp liên quan đến header `Cross-Origin-Resource-Policy`. |
| [Phân quyền theo vai trò](../zap/phase2/bola-edge-audit.json) | Đạt 72/72 tổ hợp vai trò và thao tác. |
| [Truy cập dữ liệu của người khác](../zap/phase2/bola-edge-audit.json) | Đạt 4/4 phép kiểm tra về xem, hủy, liệt kê đơn và sửa giỏ hàng của tài khoản khác. |

ZAP ghi nhận 99% phản hồi thuộc nhóm 4xx. Khi đọc báo cáo bảo mật chi tiết từ đợt kiểm tra trước, cần tính đến giới hạn này vì nhiều yêu cầu quét có thể bị từ chối trước khi đi sâu vào nghiệp vụ.

### Thử nghiệm chỉ mục MySQL

Trong một phép đo riêng với một triệu đơn, nhật ký thí nghiệm của TV2 ghi nhận truy vấn hàng đợi nhân viên giảm từ 2.000.006 xuống 408 dòng đọc khi thêm chỉ mục. Truy vấn lọc đơn chờ tại bàn còn đọc 51 dòng. Đổi lại, thời gian ghi 2.000 đơn tăng khoảng ba lần và dung lượng chỉ mục phụ của bảng `orders` tăng từ 51 lên 92 MB. Riêng truy vấn lọc đơn đã hoàn tất không cải thiện, thời gian còn tăng khoảng gấp đôi.

Nhóm sau đó gỡ bốn chỉ mục thử nghiệm khỏi schema tại `LOG-TV1-004`. Kết quả trên lấy từ nhật ký `LOG-TV2-001` và được trình bày riêng để tránh quy mức giảm truy vấn trong TN2 cho các chỉ mục này. Nhật ký này và thư mục `kaggle/index/` không còn trong repo. Có thể xem lại nhật ký ở commit `716329b`.

## 8. Kết luận và hướng kiểm chứng tiếp

Kết quả nhất quán nhất là tồn kho khớp với đơn hàng sau khi có khóa và số lần xác nhận giao dịch MySQL giảm khi tách luồng đọc. Ở tải xác thực cao, số đơn tạo được tăng nhưng gần như toàn bộ yêu cầu xác thực từ IP dùng chung bị giới hạn. Với Gatekeeper, số đơn và tồn kho ở vòng tích hợp đều khớp, trong khi tìm kiếm và thời gian chờ kết nối vẫn cần được theo dõi.

Mỗi cấu hình hiện có một lượt tải chính. Ba phép đo tiếp theo sẽ giúp nhóm quyết định cấu hình vận hành.

1. Đo lại TN3 và TN4 với cả khách dùng chung IP và khách dùng IP riêng. Tách tỷ lệ 429 của khách hợp lệ, số phản hồi thành công mỗi giây và p95 của riêng các phản hồi thành công.
2. Đối chiếu mã yêu cầu với kết quả ghi đơn khi xảy ra 504. Với TN1, tách kết quả trước và sau khi hết hàng để đo đúng thời gian đặt thành công.
3. Lặp lại các cấu hình với cùng dữ liệu đầu và đảo thứ tự chạy. Ưu tiên TN2 vì p95 chỉ thấp hơn ngưỡng 500 ms khoảng 3,12 ms. Đo riêng khoảng thời gian Redis ngừng hoạt động ở tải cao.

### Nguồn dữ liệu

Báo cáo tổng hợp [kết quả đã lưu](../phase2-benchmark/results/) theo bộ tiêu chí chỉ số Phase 2 (trình bày chi tiết tại [tài liệu hướng dẫn benchmark](../phase2-benchmark/README.md)). Mỗi vòng có sáu tệp JSON. `run_result.json` chứa kết quả chung và đối soát nghiệp vụ, `http_metrics.json` chứa bộ đếm và độ trễ theo API, `baseline_state.json` và `post_state.json` lưu trạng thái đầu và cuối, `telemetry_samples.json` lưu các mẫu giám sát, còn `env_readiness.json` ghi cấu hình chạy.

Checklist nghiệm thu V1–V5 đã được gỡ khỏi repo cùng thư mục `docs/`. Báo cáo này không thay đổi trạng thái nghiệm thu của dự án.
