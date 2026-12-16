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

Ở vòng đầu của TN1, không món nào có tồn kho âm. Tuy vậy, ba món chỉ có 450 đơn vị mà các đơn chưa hủy chứa tới 1.916 đơn vị. Như vậy hệ thống đã bán vượt, kho trừ thiếu 1.504 đơn vị. Sau khi nhóm bổ sung khóa, số liệu của cả sáu món đều khớp. Chỉ kiểm tra tồn kho âm thì không thấy lỗi này. Phải đối chiếu từng đơn với tồn kho mới thấy.

| Thí nghiệm | Câu hỏi | Kết quả nổi bật | Điểm cần lưu ý |
|---|---|---|---|
| [TN1](#3-tn1-đặt-hàng-đồng-thời-và-bảo-toàn-tồn-kho) | Nhiều khách đặt cùng món có làm sai tồn kho? | Cả ba vòng có khóa đều khớp kho. Vòng cuối xử lý thành công 13 lần thử lại do xung đột. | p95 tạo đơn tăng khi áp dụng thứ tự khóa cố định. |
| [TN2](#4-tn2-đọc-thực-đơn-qua-redis-và-tách-luồng-đọc-ghi) | Redis và việc tách luồng đọc giúp giảm bao nhiêu việc cho MySQL? | Số lệnh `COMMIT` trên 1.000 yêu cầu giảm 90,7% so với vòng đầu. | p95 đọc thực đơn đạt 496,88 ms, sát ngưỡng 500 ms và gần bằng mức ban đầu. |
| [TN3](#5-tn3-bảo-vệ-luồng-đặt-món-khi-xác-thực-quá-tải) | Khi xác thực quá tải, khách có thể tiếp tục xem món và đặt hàng không? | p95 xem danh sách món giảm từ 518,97 xuống 259,94 ms. Số đơn tạo thành công tăng từ 3.873 lên 5.303. | 99,39% yêu cầu xác thực nhận mã 429 khi các máy khách dùng chung IP. |
| [TN4](#6-tn4-kiểm-tra-hệ-thống-tích-hợp-qua-gatekeeper) | Hệ thống tích hợp qua Gatekeeper xử lý tải và kiểm soát truy cập ra sao? | Vòng cuối ghi nhận 4.726 đơn khớp với cơ sở dữ liệu và chặn cả 3.371 lần gọi trực tiếp vào backend trong phép thử. | 96,42% lượt tìm kiếm bị giới hạn. p95 tạo đơn vẫn ở mức 1,68 giây. |

## 2. Cách tổ chức và đọc kết quả

Nhóm chạy [kịch bản k6 trên Kaggle](../phase2-benchmark/kernel/benchmark_runner.ipynb) với 4 vCPU, 30 GB RAM, MySQL 8.4 và Redis 7 cho các cấu hình cần Redis. Mỗi vòng dùng một bộ JAR riêng và một kịch bản tải dài 180 giây. TN1 đến TN3 gọi thẳng backend. TN4 chuyển từ gọi trực tiếp sang đi qua Gatekeeper từ vòng thứ hai.

| Kịch bản | Số vòng | Số người dùng ảo cao nhất | Hoạt động chính | Tổng yêu cầu HTTP |
|---|---:|---:|---|---:|
| [TN1](../phase2-benchmark/dataset/scripts/tn1/k6_tn1.js) | 4 | 55 | Sửa giỏ, đặt, xác nhận và hủy đơn | 157.021 |
| [TN2](../phase2-benchmark/dataset/scripts/tn2/k6_tn2.js) | 3 | 320 | Xem thực đơn, đặt món và cập nhật dữ liệu món | 192.586 |
| [TN3](../phase2-benchmark/dataset/scripts/tn3/k6_tn3.js) | 3 | 200 | Đăng nhập, đăng ký xen kẽ xem món và đặt hàng | 225.054 |
| [TN4](../phase2-benchmark/dataset/scripts/tn4/k6_tn4.js) | 4 | 500 | Truy cập qua cổng, đặt hàng và kiểm tra bộ lọc | 228.201 |

Trong cả 14 vòng, k6 kết thúc với mã 0, không bỏ lượt chạy và không ghi nhận cảnh báo thiết lập. Tổng số yêu cầu theo từng API khớp với tổng HTTP của mỗi vòng. Hai lượt ngắt Redis của TN2 được tính riêng.

**Độ trễ.** p95 bằng 500 ms nghĩa là 95% phản hồi hoàn tất trong 500 ms hoặc ít hơn. p99 và p99,9 mô tả những phản hồi chậm nhất. Mục tiêu nhóm đặt cho đọc thực đơn là p95 dưới 500 ms và p99 dưới 1.200 ms. [Bộ thu k6](../phase2-benchmark/dataset/scripts/common/k6_common.js) tính cả phản hồi từ chối. Mỗi người dùng ảo chờ phản hồi rồi mới tiếp tục, nên hệ thống trả 429 nhanh có thể ghi nhận nhiều yêu cầu hơn dù phục vụ được ít người hơn.

**Đơn hàng và tồn kho.** Cột “Đơn tạo” đếm phản hồi HTTP 201 có mã đơn. Một đơn đã tạo vẫn có thể bị hủy sau đó. Để đối soát kho, nhóm tính `|tồn đầu − số lượng trong đơn chưa hủy − tồn cuối|` cho từng món rồi cộng các giá trị tuyệt đối. Cách tính này tránh để sai lệch thừa và thiếu ở hai món triệt tiêu nhau.

**Mốc so sánh.** Mỗi thí nghiệm có cấu hình `base` riêng. Chẳng hạn, TN3 đã bật khóa và thử lại giao dịch ngay từ đầu, còn TN1 đo chính các thay đổi này. Các bảng dưới đây chỉ so sánh các vòng trong cùng thí nghiệm. Tên vòng dẫn tới tệp số liệu gốc.

## 3. TN1. Đặt hàng đồng thời và bảo toàn tồn kho

Nhóm tăng tải lên 55 người dùng ảo trong 30 giây, giữ mức này hai phút rồi giảm về 0. Nhóm lần lượt thêm ba thay đổi: khóa bi quan khi cập nhật dữ liệu, lấy khóa theo thứ tự cố định và thử lại giao dịch khi cơ sở dữ liệu gặp lỗi tạm thời. k6 không gửi lại yêu cầu HTTP.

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

Kịch bản dùng 200 món thuộc bốn danh mục. Trong 1.000 lượt chọn thao tác, kịch bản dành 979 lượt cho đọc thực đơn, 20 lượt cho đặt hàng và một lượt cho quản trị. Mỗi thao tác có thể phát sinh nhiều yêu cầu HTTP. Nhóm dành riêng món số 4 cho quản trị và phân bổ đơn hàng trên 199 món còn lại.

Ở `v1_cache`, ứng dụng tìm dữ liệu trong Redis trước khi truy vấn MySQL, nhưng đường đọc vẫn nằm trong `@Transactional(readOnly = true)`. Vì vậy mỗi yêu cầu vẫn mượn một kết nối MySQL dù dữ liệu đã có trong Redis. Ở `v2_cqrs`, nhóm tách phần đọc sang `MenuQueryService` không mở giao dịch, nên các lần trúng cache không cần mượn kết nối.

| Vòng | Lượt đọc thực đơn | p95 / p99 đọc (ms) | Lệnh SELECT | Lệnh COMMIT | Lượt mượn kết nối | Số yêu cầu chờ kết nối cao nhất ghi nhận |
|---|---:|---:|---:|---:|---:|---:|
| [base](../phase2-benchmark/results/tn2/base/run_result.json) | 59.548 | 494,90 / 714,58 | 105.107 | 63.182 | 63.049 | 29 |
| [v1_cache](../phase2-benchmark/results/tn2/v1_cache/run_result.json) | 59.498 | 529,65 / 730,31 | 22.263 | 63.108 | 63.173 | 57 |
| [v2_cqrs](../phase2-benchmark/results/tn2/v2_cqrs/run_result.json) | 62.312 | 496,88 / 695,82 | 24.430 | 6.124 | 11.820 | 0 |

**Tải lên MySQL.** Redis giúp giảm số lệnh `SELECT` ngay ở vòng thứ hai, trong khi số lệnh `COMMIT` và số lượt mượn kết nối gần như giữ nguyên vì đường đọc vẫn mở giao dịch. Số yêu cầu chờ kết nối cao nhất còn tăng từ 29 lên 57, và `v1_cache` có p95 đọc cao nhất trong ba vòng. Sau khi tách luồng đọc, số lệnh `COMMIT` giảm còn 6.124. Tính trên 1.000 yêu cầu HTTP để điều chỉnh chênh lệch tải, vòng cuối giảm 77,8% số lệnh `SELECT` và 90,7% số lệnh `COMMIT` so với `base`.

**Độ trễ đọc thực đơn.** Vòng cuối đạt cả hai ngưỡng p95 dưới 500 ms và p99 dưới 1.200 ms. Tỷ lệ tìm thấy thông tin món trong cache đạt 95,98% ở danh sách và 96,30% ở trang chi tiết. Tuy vậy, p95 cao hơn `base` 1,98 ms và p99,9 tăng từ 1.101,85 lên 1.123,39 ms.

**Tính nhất quán của dữ liệu.** Cả ba vòng đều khớp kho trên 199 món. Món số 4 giữ nguyên tên sau khi hệ thống từ chối yêu cầu đổi sang tên trùng. Sau khi kết thúc tải, nhóm cập nhật giá rồi đọc lại năm lần ở mỗi vòng. Cả năm lần đều trả đúng giá mới. Phép thử này chưa kiểm tra việc đọc giá trong lúc nhiều người cùng cập nhật.

**Khi Redis ngừng hoạt động.** Trong [phép thử riêng](../phase2-benchmark/dataset/scripts/tn2/runner_tn2.py) kéo dài 45 giây với 50 người dùng ảo, nhóm dừng Redis khoảng 15 giây. Hai vòng có cache ghi nhận lần lượt 7.863 và 7.653 yêu cầu, không có lỗi ngoài dự kiến. Số liệu này gộp cả thời gian trước, trong và sau khi dừng Redis.

**Phạm vi.** Kịch bản thiên về đọc, 97,9% thao tác là xem thực đơn. Với tải có nhiều đơn đặt hàng hơn, số liệu có thể khác.

## 5. TN3. Bảo vệ luồng đặt món khi xác thực quá tải

Kịch bản chạy 200 người dùng ảo. Bên cạnh xem món và đặt hàng, các máy khách liên tục đăng nhập và đăng ký, có cả mật khẩu sai và header `X-Forwarded-For` giả. Cả ba vòng đều tắt cache thực đơn và dùng chung cơ chế khóa, sắp thứ tự khóa và thử lại giao dịch của TN1. Vòng `base` đã giới hạn đăng nhập theo IP, nên có phản hồi 429 ngay từ đầu.

Câu hỏi của TN3 là khách xem món và đặt hàng có bị kéo chậm khi phần xác thực quá tải hay không. Hai bảng dưới đây đọc theo ba nhóm số liệu.

- **Khách thường:** p95 danh sách món và tạo đơn, so với mục tiêu 500 ms.
- **Mức tiêu tốn của BCrypt:** p95 đăng ký và số tài khoản được tạo. Mỗi lượt đăng ký thành công phải băm mật khẩu bằng BCrypt, nên số này cho biết BCrypt phải chạy bao nhiêu.
- **Cơ chế bảo vệ:** số tác vụ BCrypt chạy cùng lúc cao nhất, số phản hồi `503 AUTH_BUSY` và số phản hồi 429.

Khách thường và mức nghẽn của backend:

| Vòng | p95 / p99 danh sách món (ms) | p95 tạo đơn (ms) | Đơn tạo / lần gọi | Luồng Tomcat bận cao nhất | Yêu cầu chờ kết nối cao nhất |
|---|---:|---:|---:|---:|---:|
| [base](../phase2-benchmark/results/tn3/base/run_result.json) | 518,97 / 799,85 | 569,09 | 3.873 / 5.213 | 128 | 113 |
| [v1_bulkhead](../phase2-benchmark/results/tn3/v1_bulkhead/run_result.json) | 365,99 / 589,11 | 409,73 | 4.612 / 6.121 | 140 | 121 |
| [v2_ratelimit](../phase2-benchmark/results/tn3/v2_ratelimit/run_result.json) | 259,94 / 423,79 | 304,94 | 5.303 / 7.043 | 107 | 98 |

Xác thực và cơ chế bảo vệ:

| Vòng | p95 đăng ký (ms) | Tài khoản mới / lượt đăng ký | BCrypt cùng lúc cao nhất | 503 AUTH_BUSY | 429 / yêu cầu xác thực |
|---|---:|---:|---:|---:|---:|
| base | 1.113,26 | 2.692 / 5.193 | không đo | 0 | 10.321 / 15.597 |
| v1_bulkhead | 668,99 | 3.070 / 6.116 | 8 | 107 | 12.143 / 18.342 |
| v2_ratelimit | 16,22 | 16 / 7.030 | 6 | 15 | 20.952 / 21.081 |

**`base`.** Đăng ký là nguồn tải BCrypt. Giới hạn theo IP đã chặn 10.321 trong 10.404 lượt đăng nhập, nên p95 đăng nhập chỉ 30,70 ms. Đăng ký thì chưa bị giới hạn. Có 2.692 tài khoản được tạo và p95 đăng ký lên 1.113,26 ms. Cùng lúc đó, p95 danh sách món là 518,97 ms, vượt mục tiêu 500 ms. Hướng cải tiến vì vậy là giới hạn phần việc BCrypt.

**`v1_bulkhead`.** Backend chỉ cho tối đa tám tác vụ BCrypt chạy song song. Khi hết chỗ, yêu cầu nhận ngay `503 AUTH_BUSY`. Số tác vụ cao nhất ghi nhận đúng bằng 8, và có 107 phản hồi 503. p95 đăng ký giảm còn 668,99 ms, p95 danh sách món xuống 365,99 ms và đạt mục tiêu. Nhưng số tài khoản được tạo vẫn tăng lên 3.070. Bulkhead giới hạn số việc làm cùng lúc chứ không giới hạn tổng số việc, nên đăng ký hàng loạt vẫn đi qua.

**`v2_ratelimit`.** Giới hạn tần suất được mở rộng sang đăng ký và dùng chung qua Redis. Trong 20.952 phản hồi 429 có 13.952 lượt đăng nhập và 7.000 lượt đăng ký. Chỉ 129 yêu cầu xác thực vượt qua giới hạn, trong đó có 24 lượt đăng nhập và 16 lượt đăng ký thành công. p95 đăng ký còn 16,22 ms, chủ yếu là thời gian trả lời từ chối. Số tác vụ BCrypt cùng lúc cao nhất giảm còn 6 và chỉ còn 15 phản hồi 503. p95 danh sách món giảm tiếp còn 259,94 ms, luồng Tomcat bận cao nhất giảm từ 140 xuống 107 và số yêu cầu chờ kết nối cao nhất từ 121 xuống 98. Số đơn tạo thành công tăng từ 3.873 ở `base` lên 5.303. Dù kịch bản gửi 7.264 header `X-Forwarded-For` giả, Redis chỉ có 2 khóa giới hạn theo IP, nghĩa là các IP giả không được tính.

**Giới hạn của kết quả.** Các máy khách trong bài đo dùng chung một IP và kịch bản có cả mật khẩu sai, nên 99,39% yêu cầu xác thực nhận 429. Chưa thể biết bao nhiêu khách hợp lệ bị chặn nhầm. Trong cả ba vòng, số liệu sáu món đều khớp với đơn hàng và luồng xem món, đặt hàng không có lỗi 500 hay 503. MySQL vẫn ghi nhận 473, 594 và 763 deadlock ở ba vòng, và khách nhận lần lượt 4, 1 và 4 lỗi `409 DB_DEADLOCK`. Khác với vòng cuối của TN1, cơ chế thử lại chưa xử lý hết deadlock ở tải này. Nhóm chưa tìm ra nguyên nhân.

## 6. TN4. Kiểm tra hệ thống tích hợp qua Gatekeeper

Kịch bản tăng từ 50 lên 200 rồi 500 người dùng ảo. Ngoài thao tác của khách, kịch bản gửi thêm ba loại yêu cầu xấu: token sai, nội dung vượt giới hạn kích thước và tìm kiếm dồn dập kèm header giả. Một phần yêu cầu gọi thẳng backend, bỏ qua cổng. Câu hỏi của TN4 là cổng biên có chặn được các yêu cầu này trước khi chúng tới backend không, và hệ thống tích hợp đủ thay đổi có giữ đúng dữ liệu ở tải 500 người dùng ảo không.

Hai bảng dưới đây đọc theo hai nhóm số liệu.

- **Cổng biên:** yêu cầu xấu bị chặn ngay tại cổng, số lần gọi thẳng backend vẫn nhận 200, và bộ nhớ JVM cao nhất của backend, cho biết backend phải xử lý bao nhiêu việc thừa.
- **Dữ liệu và đơn hàng:** lệch kho, lỗi 500 và 504, tỷ lệ tạo đơn thành công.

Cổng biên:

| Vòng | Tổng HTTP | Yêu cầu xấu bị chặn tại cổng | Gọi thẳng backend nhận 200 | Bộ nhớ JVM backend cao nhất (MB) |
|---|---:|---:|---:|---:|
| [base](../phase2-benchmark/results/tn4/base/run_result.json) | 18.859 | không có cổng | 805 / 805 | 2.273 |
| [v1_gateway](../phase2-benchmark/results/tn4/v1_gateway/run_result.json) | 55.283 | 0 | 2.519 / 2.519 | 1.753 |
| [v2_filters](../phase2-benchmark/results/tn4/v2_filters/run_result.json) | 79.962 | 21.231 | 0 / 3.654 | 614 |
| [v3_parity](../phase2-benchmark/results/tn4/v3_parity/run_result.json) | 74.097 | 19.544 | 0 / 3.371 | 618 |

Dữ liệu, đơn hàng và mức nghẽn của backend:

| Vòng | Lệch kho (đơn vị) | HTTP 500 / 504 | Đơn tạo / lần gọi | p95 / p99 tạo đơn (ms) | Luồng Tomcat bận / yêu cầu chờ kết nối cao nhất |
|---|---:|---:|---:|---:|---:|
| base | 685 | 30 / 0 | 816 / 1.773 | 6.049,40 / 8.136,21 | 200 / 149 |
| v1_gateway | 2.050 | 84 / 24 | 2.290 / 5.059 | 2.326,45 / 3.224,47 | 200 / 189 |
| v2_filters | 3.251 | 89 / 0 | 2.643 / 7.254 | 1.690,53 / 2.311,74 | 200 / 190 |
| v3_parity | 0 | 0 / 0 | 4.726 / 6.758 | 1.679,88 / 2.202,82 | 200 / 190 |

**`base`.** Không có cổng, nên mọi yêu cầu xấu đều vào tới backend. Yêu cầu mang token sai vẫn bị từ chối 401, nhưng phải chờ tới p95 2.373,32 ms. Nội dung quá lớn được backend đọc hết rồi mới trả 400, với p95 15.179,89 ms. Bộ nhớ JVM lên tới 2.273 MB, các thao tác xem món, giỏ hàng và đặt đơn có p95 khoảng 5,6 đến 6,3 giây, và có 30 lỗi 500.

**`v1_gateway`.** Cổng được đặt trước backend nhưng chưa bật bộ lọc. Không yêu cầu xấu nào bị chặn tại cổng, và cả 2.519 lần gọi thẳng backend vẫn nhận 200. Vòng này còn xuất hiện 24 phản hồi 504 khi backend trả lời quá thời gian chờ của cổng. MySQL ghi nhận nhiều hơn k6 một đơn và chín tài khoản, nhưng chưa có dữ liệu ghép từng yêu cầu với giao dịch để xác định nguyên nhân. Đặt cổng mà chưa bật bộ lọc thì backend vẫn nhận đủ tải xấu.

**`v2_filters`.** Cổng bật bộ lọc và chặn 21.231 yêu cầu xấu: 3.624 yêu cầu token sai nhận 401, 3.633 yêu cầu quá kích thước nhận 413 và 13.974 lượt bị giới hạn tần suất nhận 429. Thời gian trả 401 và 413 giảm còn khoảng 160 ms ở p95, vì cổng trả lời mà không chuyển xuống backend. Cả 3.654 lần gọi thẳng backend đều nhận 403. Bộ nhớ JVM cao nhất của backend giảm từ 2.273 xuống 614 MB. Tuy vậy, kho vẫn lệch 3.251 đơn vị, có 89 lỗi 500 và 3.744 lỗi `409 DB_DEADLOCK`. Backend ở vòng này chưa có các thay đổi của TN1 đến TN3, nên cổng chỉ giảm tải xấu chứ không sửa được lỗi giao dịch.

**`v3_parity`.** Backend đã tích hợp các thay đổi của TN1 đến TN3. Cổng giữ nguyên hiệu quả chặn: 19.544 yêu cầu xấu bị chặn và cả 3.371 lần gọi thẳng backend nhận 403. Phía backend, kho khớp trên cả năm món, không còn lỗi 500 hay 504, và khách không nhận lỗi deadlock nào dù MySQL ghi nhận 272 deadlock. Vòng này nhận ít hơn `v2_filters` 5.865 yêu cầu HTTP nhưng tạo thành công nhiều hơn 2.083 đơn. Tỷ lệ tạo đơn thành công tăng từ 36,44% lên 69,93%. Số đơn trong cơ sở dữ liệu khớp với 4.726 phản hồi tạo đơn. Món số 4 được kiểm tra riêng vì quản trị viên cập nhật món này trong lúc chạy.

| Phép thử ở `v3_parity` | Kết quả |
|---|---:|
| Gọi thẳng backend trên các đường dẫn kiểm tra | 3.371 / 3.371 nhận 403 |
| Gửi nội dung vượt giới hạn kích thước | 3.346 / 3.346 nhận 413 |
| Gửi nội dung hợp lệ khoảng 700 KB | 1.131 / 1.131 nhận 200 |
| Tìm kiếm món, gồm cả lượt gửi dồn dập | 9.684 / 10.044 nhận 429 |

**Điều còn chưa đạt.** Ở `v3_parity`, p95 tạo đơn vẫn là 1.679,88 ms và p95 danh sách món là 1.642,46 ms. Giống ba vòng trước, số luồng Tomcat bận chạm 200, và có tới 190 yêu cầu chờ kết nối cơ sở dữ liệu, tức là hồ kết nối vẫn là điểm nghẽn ở 500 người dùng ảo. Cache thực đơn cũng ít tác dụng trong kịch bản này. Tỷ lệ trúng cache chỉ 35,19% ở danh sách và 18,35% ở trang chi tiết, vì quản trị viên gửi 1.665 lần cập nhật món, khoảng 9,25 lần mỗi giây, và mỗi lần cập nhật làm mất hiệu lực cache thông tin món. Ngoài ra, 96,42% lượt tìm kiếm bị giới hạn, chỉ 360 lượt đi qua cổng, vì bài đo chưa tách tìm kiếm thông thường khỏi tìm kiếm dồn dập.

**So với Phase 1.** [Bộ số liệu TN4](../phase2-benchmark/results/tn4/) đối chiếu với mốc Phase 1 khoảng 99 yêu cầu/giây, p95 toàn hệ thống 8,56 giây và p99 10,02 giây. Chia 74.097 yêu cầu cho 180 giây của kịch bản, vòng tích hợp đạt khoảng 411,7 yêu cầu/giây, gồm cả các phản hồi từ chối. Thao tác thêm vào giỏ có p95 cao nhất ở vòng này, 1.773,68 ms. Phân vị của từng API và phân vị toàn hệ thống có tập mẫu khác nhau, nên chưa thể suy ra mọi thao tác đều nhanh hơn theo cùng một tỷ lệ.

## 7. Các phép kiểm tra bổ sung

### Phân quyền và bảo mật qua Gatekeeper

Nhóm kiểm tra riêng trên hệ thống Docker Compose gồm Gatekeeper, backend, MySQL và Redis. Các phép kiểm tra này không cộng vào tổng yêu cầu k6.

| Phép kiểm tra | Kết quả và phạm vi |
|---|---|
| [OWASP ZAP](../zap/phase2/zap-gatekeeper-api.md) | 0 cảnh báo cao, 0 trung bình, 1 thấp và 3 thông tin. Cảnh báo thấp là do thiếu hoặc đặt sai header `Cross-Origin-Resource-Policy`. |
| [Phân quyền theo vai trò](../zap/phase2/bola-edge-audit.json) | Đạt 72/72 tổ hợp vai trò và thao tác. |
| [Truy cập dữ liệu của người khác](../zap/phase2/bola-edge-audit.json) | Đạt 4/4 phép kiểm tra về xem, hủy, liệt kê đơn và sửa giỏ hàng của tài khoản khác. |

ZAP ghi nhận 99% phản hồi thuộc nhóm 4xx. Khi đọc [báo cáo bảo mật chi tiết](security-report.md), cần tính đến giới hạn này vì nhiều yêu cầu quét có thể bị từ chối trước khi đi sâu vào nghiệp vụ.

## 8. Kết luận và hướng kiểm chứng tiếp

Kết quả nhất quán nhất là tồn kho khớp với đơn hàng sau khi có khóa và số lần xác nhận giao dịch MySQL giảm khi tách luồng đọc. Ở tải xác thực cao, số đơn tạo được tăng nhưng gần như toàn bộ yêu cầu xác thực từ IP dùng chung bị giới hạn. Với Gatekeeper, số đơn và tồn kho ở vòng tích hợp đều khớp, trong khi tìm kiếm và thời gian chờ kết nối vẫn cần được theo dõi.

Mỗi cấu hình hiện có một lượt tải chính. Ba phép đo tiếp theo sẽ giúp nhóm quyết định cấu hình vận hành.

1. Đo lại TN3 và TN4 với cả khách dùng chung IP và khách dùng IP riêng. Tách tỷ lệ 429 của khách hợp lệ, số phản hồi thành công mỗi giây và p95 của riêng các phản hồi thành công.
2. Đối chiếu mã yêu cầu với kết quả ghi đơn khi xảy ra 504. Với TN1, tách kết quả trước và sau khi hết hàng để đo đúng thời gian đặt thành công.
3. Lặp lại các cấu hình với cùng dữ liệu đầu và đảo thứ tự chạy. Ưu tiên TN2 vì p95 chỉ thấp hơn ngưỡng 500 ms khoảng 3,12 ms. Đo riêng khoảng thời gian Redis ngừng hoạt động ở tải cao.

### Nguồn dữ liệu

Báo cáo dùng [kết quả đã lưu](../phase2-benchmark/results/). Cách chạy lại từng vòng xem tại [tài liệu hướng dẫn benchmark](../phase2-benchmark/README.md). Mỗi vòng có sáu tệp JSON. `run_result.json` chứa kết quả chung và đối soát nghiệp vụ, `http_metrics.json` chứa bộ đếm và độ trễ theo API, `baseline_state.json` và `post_state.json` lưu trạng thái đầu và cuối, `telemetry_samples.json` lưu các mẫu giám sát, còn `env_readiness.json` ghi cấu hình chạy.
