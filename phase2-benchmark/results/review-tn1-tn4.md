# Đánh giá kết quả TN1–TN4

**Kết luận chính.** Bằng chứng rõ nhất là sai lệch tồn kho ở TN1 và TN4, cùng mức giảm số lệnh MySQL ở TN2. TN3 và TN4 cho thấy hệ thống có thể giữ một số luồng hoạt động dưới tải cao, nhưng người dùng chung IP có thể bị từ chối hàng loạt. Mỗi cấu hình chỉ có một lượt chạy, nên các lựa chọn dưới đây là ứng viên để kiểm chứng tiếp.

| Thí nghiệm | Lựa chọn theo mục tiêu | Đánh đổi chính | Độ tin cậy |
|---|---|---|---|
| [TN1](#tn1) | Ưu tiên `v3_retry` nếu cần giữ đúng kho và hạn chế lỗi deadlock trả về ứng dụng khách. | `v1_lock` cũng khớp kho và có p95 thấp hơn, nhưng còn 296 phản hồi deadlock. | Cao với đối soát kho trong lượt đo, vừa với lợi ích của retry. |
| [TN2](#tn2) | Chọn `v2_cqrs` nếu cần giảm tải giao dịch MySQL. | `v1_cache` ít SELECT hơn. Cả hai chưa cho thấy p95 đọc tốt hơn `base`. | Vừa với xu hướng giảm truy vấn, thấp với khả năng tăng tốc. |
| [TN3](#tn3) | Giữ giới hạn tài nguyên cho xác thực, kiểm tra lại hạn mức IP trước khi chọn cấu hình. | `v3_shedding` có kết quả tạo đơn tốt nhất, nhưng 99,45% yêu cầu xác thực nhận 429 và bộ giảm tải chưa từ chối lần nào. | Cao với số lần từ chối, thấp với tác dụng riêng của load shedding. |
| [TN4](#tn4) | Ưu tiên `v3_parity` để thử tiếp hệ thống tích hợp. | Đúng kho và chặn truy cập trực tiếp trong kịch bản, nhưng ít nhất 89,17% tìm kiếm thông thường bị giới hạn. | Cao với các phép thử cụ thể, thấp khi suy rộng sang lưu lượng thực. |

## Phạm vi và cách đọc

- Đã đối chiếu **90 tệp JSON, 15 cấu hình, 889.530 yêu cầu HTTP** trong các lượt `full` ngày 15–16/12/2026 UTC. Không chạy lại benchmark. Mỗi cấu hình có sáu tệp trong thư mục tương ứng. Tổng trên không gồm pha ngắt Redis riêng của TN2.
- Cả 15 lượt có `k6_returncode = 0`, `dropped_iterations = 0`, không có cảnh báo thiết lập. Từng `http_metrics.json` trùng phần HTTP của `run_result.json`. Tổng theo endpoint và tổng ba nhóm thành công, từ chối dự kiến, lỗi ngoài dự kiến đều khớp số yêu cầu. Trong từng TN, số bản ghi và tồn kho ban đầu giống nhau giữa các cấu hình.
- Theo [kịch bản chạy](../kernel/benchmark_runner.ipynb), mỗi lượt chính kéo dài danh định 180 giây. k6 tăng giảm số người dùng ảo (VU), mỗi VU chờ phản hồi rồi mới tiếp tục. Phản hồi từ chối nhanh cũng làm tăng tổng yêu cầu. Chỉ so trong cùng TN, ưu tiên tỷ lệ và kết quả nghiệp vụ. Không suy ra công suất tối đa từ tổng HTTP.
- Theo [bộ thu k6](../dataset/scripts/common/k6_common.js), p95 và p99 tính bằng **ms** trên mọi phản hồi của endpoint, kể cả từ chối. Một số 409, 429, 503 vẫn có thể đạt kiểm tra. Cột **201/lần tạo** đếm phản hồi tạo đơn có mã 201 và ID chia cho số lần gọi `order_create`. Đơn có thể bị hủy sau đó. **Lệch kho** là tổng theo món của `|tồn đầu − số lượng trong đơn chưa hủy − tồn cuối|`, tính bằng đơn vị hàng.
- **Cao** khi có thể đối chiếu trực tiếp trong lượt đo. **Vừa** khi nhiều chỉ số cùng chiều nhưng còn yếu tố gây nhiễu. **Thấp** khi thiếu đối chứng, cơ chế chưa được kích hoạt hoặc chênh lệch nhỏ. Đây là đánh giá định tính. Hàng nghìn yêu cầu trong một lượt cùng chia sẻ trạng thái hệ thống, chưa đủ để ước lượng biến thiên giữa các lượt.

<a id="tn1"></a>
## TN1 — Tranh chấp giỏ hàng, đơn hàng và tồn kho

[Kịch bản](../dataset/scripts/tn1/k6_tn1.js) tăng đến 55 VU, giữ 120 giây rồi giảm tải. Có thao tác đồng thời trên giỏ, tạo đơn, xác nhận và hủy. [Phép kiểm SQL](../dataset/scripts/tn1/runner_tn1.py) đối soát sáu món.

| Cấu hình | HTTP | 201/lần tạo | Lệch kho | Deadlock DB / 409 deadlock | DB deadlock/1.000 HTTP | 500 | p95 / p99 tạo đơn |
|---|---:|---:|---:|---:|---:|---:|---:|
| [base](tn1/base/run_result.json) | 43.062 | 958/8.211 (11,67%) | 1.504 | 1.219 / 1.219 | 28,31 | 13 | 306 / 428 |
| [v1_lock](tn1/v1_lock/run_result.json) | 46.655 | 312/8.979 (3,47%) | 0 | 296 / 296 | 6,34 | 0 | 271 / 398 |
| [v2_order](tn1/v2_order/run_result.json) | 29.140 | 1.239/5.282 (23,46%) | 0 | 10 / 10 | 0,34 | 0 | 792 / 947 |
| [v3_retry](tn1/v3_retry/run_result.json) | 38.164 | 1.191/7.038 (16,92%) | 0 | 13 / 0 | 0,34 | 0 | 663 / 814 |

**Tính đúng đắn.** Cả bốn bản đều không có tồn âm, số đơn DB khớp 201 và các kiểm tra vòng đời không ghi nhận lỗi. Tuy nhiên, ba món đầu của `base` có tổng tồn đầu 450, đơn chưa hủy chứa 1.916 đơn vị và còn 38 trong kho. Chênh lệch 1.504 cho thấy chỉ kiểm tra tồn âm sẽ bỏ sót sai lệch lớn. Ba bản sau đều khớp từng món.

**Chi phí của việc giảm deadlock.** Từ v1 sang v2, deadlock trên 1.000 HTTP giảm khoảng 95%, nhưng thời gian chờ khóa dòng cộng dồn trên mỗi HTTP tăng từ 7,19 lên 27,31 ms và p95 tạo đơn gần gấp ba. v3 còn 19,06 ms chờ khóa/HTTP. Đây là tỷ số từ bộ đếm InnoDB, không phải thời gian chờ của riêng từng đơn.

**Vì sao chọn có điều kiện.** v3 ghi nhận 13 lần thử lại, 13 thành công và 0 phản hồi `409_DB_DEADLOCK`. DB vẫn có 13 deadlock. Mẫu nhỏ và hai bộ đếm hết lượt, hết ngân sách đều là `null`. v2 thực tế tạo được nhiều đơn hơn v3. v1 có p95 thấp nhất nhưng ghi nhận 8.460 lỗi thiếu hàng. Tần suất cạn kho và hủy đơn làm thay đổi lượng công việc tiếp theo, nên cần đo riêng đơn thành công khi còn hàng trước khi xếp hạng tốc độ.

<a id="tn2"></a>
## TN2 — Cache Redis và tách luồng đọc/ghi

[Kịch bản](../dataset/scripts/tn2/k6_tn2.js) tăng đến 320 VU, giữ 75 giây. Đọc menu chiếm khoảng 94,2% HTTP thực tế. Các cột MySQL lấy từ `mysql_status_delta`, chuẩn hóa theo **1.000 HTTP toàn lượt**, gồm cả ghi và quản trị.

| Cấu hình | HTTP | Lượt đọc menu | p95 / p99 menu | p95 tạo đơn | SELECT | COMMIT | Questions |
|---|---:|---:|---:|---:|---:|---:|---:|
| [base](tn2/base/run_result.json) | 63.246 | 59.548 | 495 / 715 | 368 | 1.662 | 999 | 6.696 |
| [v1_cache](tn2/v1_cache/run_result.json) | 63.171 | 59.498 | 530 / 730 | 432 | 352 | 999 | 5.386 |
| [v2_cqrs](tn2/v2_cqrs/run_result.json) | 66.169 | 62.312 | 497 / 696 | 428 | 369 | 93 | 871 |

**Lợi ích rõ nhất nằm ở DB.** So với `base`, v1 giảm 78,8% SELECT/1.000 HTTP, tỷ lệ trúng cache metadata danh sách và chi tiết lần lượt là 96,8% và 97,2%. v2 giảm 77,8% SELECT, 90,7% COMMIT và 87,0% `Questions`. Số mẫu có yêu cầu chờ kết nối Hikari lần lượt là [40/159](tn2/base/telemetry_samples.json), [41/160](tn2/v1_cache/telemetry_samples.json) và [0/160](tn2/v2_cqrs/telemetry_samples.json). Lấy mẫu có thể bỏ qua các đợt chờ ngắn.

**Người dùng chưa thấy lợi ích tương đương.** p95 menu của v1 tăng 7,0% so với `base`. v2 gần ngang ở p95 (+0,4%), p99 giảm 2,6% và số lượt đọc tăng 4,6%. p95 tạo đơn ở cả hai bản tăng khoảng 16–17%. Nếu mục tiêu duy nhất là giảm độ trễ, dữ liệu chưa đủ để biện minh cho chi phí vận hành Redis và đồng bộ cache.

**Nhất quán và sự cố.** Cả ba bản có 0 lỗi ngoài dự kiến, khớp tồn 199 món được kiểm tra, khớp số đơn và giữ nguyên tên món 4 sau thao tác đổi tên bị từ chối. [Runner](../dataset/scripts/tn2/runner_tn2.py) chỉ thử đọc ngay sau ghi giá món 4 **sau tải**, đúng 5/5 lần mỗi bản. Chưa kiểm tra đọc tồn kho cũ khi có ghi đồng thời. Pha Redis riêng chạy 50 VU trong 45 giây, dừng Redis khoảng giây 15–30. v1 và v2 có 0 lỗi ngoài dự kiến trên 7.863 và 7.653 HTTP, Redis phản hồi sau khởi động lại. p95 menu 14,7 và 30,4 ms gộp cả ba giai đoạn, chưa cho biết độ trễ riêng khi Redis ngừng ở tải đỉnh.

<a id="tn3"></a>
## TN3 — Bảo vệ luồng đặt món khi xác thực quá tải

[Kịch bản](../dataset/scripts/tn3/k6_tn3.js) tăng đến 200 VU, trộn đăng nhập đúng/sai, đăng ký, đọc menu và đặt món. Mẫu số của tỷ lệ 429 chỉ gồm đăng nhập và đăng ký. p95 menu dùng `foods_list`.

| Cấu hình | HTTP | p95 menu / tạo đơn | 201/lần tạo | 429/xác thực | Đăng ký 201 | 503 auth | 500 (% HTTP) |
|---|---:|---:|---:|---:|---:|---:|---:|
| [base](tn3/base/run_result.json) | 59.739 | 588 / 686 | 2.481/4.870 (50,94%) | 9.655/14.616 (66,06%) | 2.514 | 0 | 281 (0,47%) |
| [v1_bulkhead](tn3/v1_bulkhead/run_result.json) | 63.250 | 506 / 594 | 2.561/5.156 (49,67%) | 10.214/15.457 (66,08%) | 2.368 | 323 | 357 (0,56%) |
| [v2_ratelimit](tn3/v2_ratelimit/run_result.json) | 92.788 | 154 / 239 | 3.364/7.571 (44,43%) | 22.538/22.668 (99,43%) | 16 | 19 | 460 (0,50%) |
| [v3_shedding](tn3/v3_shedding/run_result.json) | 95.945 | 170 / 216 | 6.089/7.834 (77,73%) | 23.331/23.461 (99,45%) | 17 | 17 | 0 (0,00%) |

**Cách ly tải.** Cả bốn lượt đều có 0 phản hồi 503 trên menu, giỏ và đơn, kể cả `base`. v1 chạm 8 tác vụ BCrypt, từ chối 323 lần và trả hết quyền xử lý cuối lượt. p95 menu và tạo đơn giảm, nhưng tỷ lệ 500 tăng. v2 có p95 danh sách thấp nhất và số lỗi 500 tuyệt đối cao nhất, còn tỷ lệ 500 thấp hơn v1.

**Cái giá của giới hạn IP.** `base` đã có 429 đăng nhập. Ở v2/v3, toàn bộ 429 trong telemetry thuộc nhóm IP và 0 thuộc nhóm email. Cả hai chỉ còn 130 yêu cầu xác thực mỗi lượt không bị 429, bao gồm cả yêu cầu sai. p95 đăng ký giảm từ 1.418 xuống 12 ms ở v3 chủ yếu mô tả phản hồi từ chối. Chưa có tỷ lệ thành công riêng của người thật dùng thông tin hợp lệ, nhất là khi nhiều người cùng IP.

**Chưa tách được tác dụng của load shedding.** v3 có đỉnh 9 tác vụ ở lớp này và `auth.load_shedding.rejected.503 = 0`. Cả 17 phản hồi 503 đến từ giới hạn BCrypt. Đồng thời, deadlock DB giảm từ 3.559 ở v2 xuống 739 ở v3, còn 409 deadlock giảm từ 3.559 xuống 2. Cần giữ nguyên cơ chế xử lý DB để đo riêng tác dụng của lớp giảm tải. v3 vẫn có 1.745 lần giỏ rỗng, và p95 danh sách tăng so với v2.

**Cảnh báo về kho.** [Runner TN3](../dataset/scripts/tn3/runner_tn3.py) xác nhận số tài khoản mới và số đơn khớp k6, nhưng thiếu phép cộng số lượng hàng theo đơn chưa hủy. Từ [trạng thái đầu](tn3/base/baseline_state.json) và [cuối](tn3/base/post_state.json), `base` thêm 3.600 dòng hàng trong khi kho chỉ giảm 2.963 đơn vị. Nếu mỗi dòng có ít nhất một đơn vị và không có hủy hay nhập bù như kịch bản, chênh tối thiểu là **637**. Tương tự, [v1](tn3/v1_bulkhead/post_state.json) chênh ít nhất **681** và [v2](tn3/v2_ratelimit/post_state.json) **596**. [v3](tn3/v3_shedding/post_state.json) có 7.206 dòng và giảm 7.832 đơn vị, chưa đủ để kết luận khớp kho vì một dòng có thể chứa nhiều đơn vị.

<a id="tn4"></a>
## TN4 — Gatekeeper, bộ lọc và cấu hình tích hợp

[Kịch bản](../dataset/scripts/tn4/k6_tn4.js) tăng đến 500 VU. `base` gọi thẳng backend, v1 đi qua gateway, v2 bật bộ lọc và xác thực nội bộ, [v3](tn4/v3_parity/env_readiness.json) còn bật cache và giới hạn Redis phía backend. Các bản dùng JAR khác nhau.

| Cấu hình | HTTP | p95 danh sách / tạo đơn | 201/lần tạo | 500 / 504 | Lệch kho | Deadlock DB / 409 deadlock |
|---|---:|---:|---:|---:|---:|---:|
| [base](tn4/base/run_result.json) | 18.859 | 5.599 / 6.049 | 816/1.773 (46,02%) | 30 / 0 | 685 | 715 / 715 |
| [v1_gateway](tn4/v1_gateway/run_result.json) | 55.283 | 2.124 / 2.326 | 2.290/5.059 (45,27%) | 84 / 24 | 2.050 | 2.072 / 2.071 |
| [v2_filters](tn4/v2_filters/run_result.json) | 79.962 | 1.587 / 1.691 | 2.643/7.254 (36,44%) | 89 / 0 | 3.251 | 3.744 / 3.744 |
| [v3_parity](tn4/v3_parity/run_result.json) | 74.097 | 1.642 / 1.680 | 4.726/6.758 (69,93%) | 0 / 0 | 0 | 272 / 0 |

**Đối soát trước khi so tốc độ.** v1 có 2.291 đơn trong DB so với 2.290 xác nhận và 492 tài khoản mới so với 483 xác nhận. Có 24 lỗi 504 cùng lượt, nhưng thiếu ID để gắn từng chênh lệch với timeout. Cần kiểm tra nguy cơ ghi trùng khi khách thử lại. [Đối soát kho](../dataset/scripts/tn4/runner_tn4.py) tách món 4 do quản trị viên cập nhật. Chỉ v3 khớp cả năm món còn lại. Ba bản trước có tồn không âm nhưng lệch ở món 1 và 6.

| Phép thử | base | v1_gateway | v2_filters | v3_parity |
|---|---:|---:|---:|---:|
| Gọi trực tiếp backend, số phản hồi 200 / 403 | 805 / 0 | 2.519 / 0 | 0 / 3.654 | 0 / 3.371 |
| Payload quá lớn, số 413/tổng | 0/878 | 0/2.499 | 3.633/3.633 | 3.346/3.346 |
| Payload hợp lệ khoảng 700 KB, số 200/tổng | 287/293 | 821/837 | 1.191/1.213 | 1.131/1.131 |
| Tìm kiếm, số 429/tổng | 0/2.431 | 0/7.517 | 10.527/10.888 | 9.684/10.044 |

**Phạm vi bảo vệ.** v2/v3 chặn toàn bộ phép thử gọi thẳng hai đường dẫn được kiểm tra, trả 413 cả với dữ liệu gửi theo khối và thay correlation ID giả trong phép thử sau tải. Số phản hồi thiếu ID hoặc giữ ID giả là 1.809 và 1.687, trùng số lượt kiểm tra sức khỏe. Chưa có phân tách theo endpoint để khẳng định nguồn của toàn bộ số thiếu. Cả bốn bản đều trả 401 cho mẫu token sai, nên chỉ đếm 401 không xác định được tầng nào xử lý.

**Ước lượng tối thiểu số tìm kiếm thông thường bị chặn.** Trong kịch bản, bộ đếm gửi header giả chỉ tăng ở bốn nhóm. Lấy tổng này trừ số lần thử 401, thử payload quá lớn và gọi trực tiếp sẽ ra số tìm kiếm dồn dập. Giả sử tất cả lượt dồn dập đều bị chặn, phần 429 còn lại chắc chắn rơi vào nhóm tìm kiếm thông thường.

- [v2](tn4/v2_filters/http_metrics.json) có `18.206 − 3.624 − 3.633 − 3.654 = 7.295` lượt dồn dập. Ít nhất `(10.527 − 7.295) / (10.888 − 7.295) = 3.232/3.593` hay **89,95%** lượt thông thường bị chặn.
- [v3](tn4/v3_parity/http_metrics.json) có `16.775 − 3.339 − 3.346 − 3.371 = 6.719` lượt dồn dập. Ít nhất `(9.684 − 6.719) / (10.044 − 6.719) = 2.965/3.325` hay **89,17%** lượt thông thường bị chặn.

Đây là cận dưới trong môi trường thử chung nguồn truy cập. p95 tìm kiếm 164 ms của v3 bao gồm 96,42% phản hồi 429. Với xác thực, v3 chỉ có 94 đăng nhập và 29 đăng ký thành công trên 3.335 lượt. Vì vậy, 0 lỗi ngoài dự kiến vẫn đi kèm tỷ lệ phục vụ thấp ở hai luồng này.

**Chọn v3 vì kết quả tích hợp.** So với v2, v3 xử lý ít hơn 7,3% HTTP, p95 danh sách cao hơn 3,5% và p95 tạo đơn gần ngang. Điểm mạnh là số đơn được xác nhận tăng trong khi kho khớp và hết 500/504 trong lượt đo. Cả hai đều chạm 200 luồng Tomcat bận và 190 yêu cầu chờ kết nối ở đỉnh lấy mẫu. Chưa thể tách lợi ích riêng của gateway hoặc kết luận còn dư công suất.

## Nên kiểm chứng gì trước khi chốt

1. **Ưu tiên tính đúng đắn.** Bổ sung kiểm tra tổng số lượng theo món cho TN3. Ở TN4, nối ID yêu cầu với kết quả ghi DB, kiểm tra thử lại sau 504 có tạo bản ghi trùng không. Với TN1, tách giai đoạn còn hàng và hết hàng.
2. **Đo phần việc phục vụ được.** Tách người dùng hợp lệ, dùng chung IP và nguồn tải bất thường. Báo cáo 2xx/giây, tỷ lệ bị chặn nhầm và p95 riêng của 2xx. Chạy TN3 bật/tắt riêng load shedding trên cùng backend, đo ở mức tải thực sự kích hoạt lớp này.
3. **Đo độ lặp lại.** Đề xuất ít nhất năm lượt độc lập mỗi cấu hình, đảo thứ tự, giữ cùng dữ liệu đầu, cấu hình máy và thời gian làm nóng. Lưu mã băm JAR, báo cáo trung vị và khoảng dao động giữa các lượt. Bổ sung lượt có tốc độ gửi cố định để so cùng tải đầu vào. Với TN2, tách số đo trước, trong và sau khi ngắt Redis dưới tải tương đương lượt chính.
