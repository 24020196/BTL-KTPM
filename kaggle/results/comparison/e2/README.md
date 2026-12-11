# E2: đặt hàng cùng lúc

Kết quả: đạt cả 4 ngưỡng đặt ra trước khi đo.

Khi nhiều người bấm cùng lúc, Phase 1 làm kho lệch và sinh đơn trùng. Phase 2 không sai lần nào. Cái giá là mỗi request chậm hơn.

## Cách đo

- 40 khách giả bấm đúng cùng một lúc (chờ nhau rồi xuất phát cùng nhau), qua API thật.
- Bốn tình huống, mỗi tình huống lặp 10 vòng:
  - `oversell_high`: 40 người giành một món chỉ còn 10 phần.
  - `oversell_low`: 40 người mua rải nhiều món còn nhiều hàng.
  - `double_cancel`: khách và nhân viên cùng hủy một đơn.
  - `retry`: mỗi khách gửi hai lần cùng một yêu cầu đặt hàng cùng lúc, rồi gửi thêm lần thứ ba.
- Sau mỗi vòng, đọc thẳng database để đếm lỗi: bán quá số hàng (`oversold`), kho khác với số đã bán (`drift`), đơn trùng.
- Mỗi bản đo 3 lượt, lấy số ở giữa.

## Kết quả

Tổng lỗi mỗi lượt (trung vị):

| | Phase 1 | Phase 2 |
|---|---|---|
| Kho lệch so với đơn đã bán | 207 | **0** |
| Đơn trùng | 2 | **0** |
| Bán quá số hàng | 0 (có lượt 1) | **0** |
| Lỗi 5xx | 71 | **0** |

Qua 3 lượt, Phase 1 có 629 lỗi toàn vẹn, Phase 2 có 0.

Theo từng tình huống:

| Tình huống | Phase 1 | Phase 2 |
|---|---|---|
| `oversell_high`: số đơn thành công | 79 | **100** (đúng 10 đơn mỗi vòng, bằng số hàng còn) |
| `double_cancel`: lần hủy thành công | 280 trên 200 đơn, tức 80 đơn bị hủy hai lần | **200**, mỗi đơn hủy đúng một lần |
| `retry`: yêu cầu thành công | 200 trên 600, kèm 71 lỗi 5xx | **600**, không sinh đơn trùng |

Điểm đáng chú ý: ở Phase 1, "bán quá số hàng" gần như không xuất hiện (chỉ 1 lần trong 3 lượt). Lỗi chính của nó là **kho ghi sai**, cộng thêm đơn trùng khi gửi lại yêu cầu.

## Cái giá phải trả

Phase 2 chậm hơn vì phải xếp hàng chờ khóa:

| Tình huống | P50 Phase 1 | P50 Phase 2 | P95 Phase 1 | P95 Phase 2 |
|---|---|---|---|---|
| `oversell_high` | 276 ms | 581 ms | 669 ms | 1.009 ms |
| `oversell_low` | 199 ms | 345 ms | 323 ms | 499 ms |
| `retry` | 99 ms | 182 ms | 219 ms | 313 ms |
| `double_cancel` | 134 ms | 152 ms | 217 ms | 223 ms |

P50 là mức giữa, P95 là mức mà 95% request nhanh hơn.

## Đối chiếu ngưỡng

| Ngưỡng | Đo được | Kết luận |
|---|---|---|
| Phase 1 có lỗi toàn vẹn | 629 lỗi qua 3 lượt | Đạt |
| Phase 2 không có lỗi toàn vẹn | 0 lỗi | Đạt |
| Phase 2 không có lỗi 5xx lọt qua cơ chế thử lại | 0 | Đạt |
| Số lần thử lại không quá 20% số request | 0% | Đạt |

Ngưỡng được ghi trong [`e2.py`](../../../compare/e2.py) trước khi đo và giữ nguyên.

## Giới hạn của phép đo

- Ngưỡng thử lại đạt vì chưa có lần thử lại nào, nên nó chưa chứng minh được gì về cơ chế thử lại. Nếu số đếm bằng 0 thì metric không được tạo ra, và công cụ đo không phân biệt được "chưa xảy ra" với "không ghi lại". Muốn xem cơ chế này chạy thế nào thì dùng báo cáo `docs/phase2-concurrency-verification.md`, nơi có 148 lần thử lại thành công.
- Chỉ 40 khách và 10 vòng mỗi tình huống, trên một máy: dùng để so hai bản, không phải con số tuyệt đối.
- Phase 1 không có cơ chế đếm thử lại nên cột này chỉ có ý nghĩa với Phase 2.

## Môi trường

Kaggle CPU (4 vCPU, 32 GB), ngày 12/12/2026. Phase 1 tại commit `be5eb8a`, Phase 2 tại `16dbd36`.

## File

- [`results.md`](results.md), [`results.json`](results.json): bảng đầy đủ và số từng lượt

Log của backend không lưu vào repo vì rất nặng (khoảng 2,8 MB mỗi lượt ở Phase 1).
