# E4: bulkhead khi bị dồn tải

Kết quả: đạt 3 trên 5 ngưỡng đặt ra trước khi đo.

Bulkhead làm đúng việc nó sinh ra để làm. Khi có bão đăng nhập, người xem thực đơn và nhân viên vẫn dùng được, thay vì sập cả hệ thống. Nhưng thực đơn và nghiệp vụ nhân viên vẫn chậm hơn mức 500 ms mình đặt ra, nên hai ngưỡng đó không đạt.

## Cách đo

- Cùng một ứng dụng Phase 2, chỉ khác việc bật hay tắt bulkhead (cả ở backend lẫn Gatekeeper). Giới hạn số request theo IP được tắt ở cả hai bản, để chỉ đo tác dụng của bulkhead.
- Suốt lượt đo luôn có người xem thực đơn (50 request mỗi giây) và nhân viên làm việc (5 request mỗi giây). Đó là những người cần được bảo vệ.
- Ở giữa lượt đo có một đợt bão kéo dài 60 giây: 100 lượt đăng nhập, 100 lượt tìm món và 60 lượt ghi giỏ hàng mỗi giây.
- Mỗi bản đo 3 lượt, lấy số ở giữa.

## Kết quả trong lúc có bão

| | Tắt bulkhead | Bật bulkhead |
|---|---|---|
| Xem thực đơn: P95 | 12.345 ms | **1.545 ms** |
| Xem thực đơn: tỉ lệ thành công | 14% | **98%** |
| Nhân viên: P95 | 12.590 ms | **1.128 ms** |
| Nhân viên: tỉ lệ thành công | 6% | **100%** |
| Số lượt băm mật khẩu chạy cùng lúc (tối đa) | 33 | **8** |
| Request bị treo đến hết giờ | 6.988 | **4** |
| Phục hồi sau khi bão hết | không phục hồi trong thời gian đo | **6 giây** |

P95 là mức mà 95% request nhanh hơn. Lúc chưa có bão, thực đơn chỉ mất khoảng 11 đến 14 ms ở cả hai bản.

Khi tắt bulkhead, các lượt đăng nhập chiếm hết CPU (33 lượt băm mật khẩu chạy cùng lúc trên máy 4 nhân), kéo theo mọi chức năng khác chậm gần như không dùng được. Khi bật, chỉ 8 lượt chạy cùng lúc, phần còn lại bị từ chối ngay.

Cái giá là bản bật từ chối nhiều: khoảng 12.500 request nhận mã 503 (5.480 lần `AUTH_BUSY` ở đăng nhập, khoảng 7.000 lần `SERVICE_OVERLOADED` ở tìm món và giỏ hàng). Đó là những người đang gây bão bị chặn, để người còn lại vẫn dùng được.

## Đối chiếu ngưỡng

Tính theo lượt xấu nhất của bản bật.

| Ngưỡng | Đo được | Kết luận |
|---|---|---|
| P95 thực đơn lúc có bão dưới 500 ms | 1.877 ms | Không đạt |
| P95 nghiệp vụ nhân viên lúc có bão dưới 500 ms | 1.164 ms | Không đạt |
| Lượt băm mật khẩu chạy cùng lúc không quá 8 | 8 | Đạt |
| Không còn permit bị giữ sau khi bão hết | 0 | Đạt |
| Phục hồi trong 15 giây | 7 giây | Đạt |

Ngưỡng được ghi trong [`e4.py`](../../../compare/e4.py) trước khi đo và giữ nguyên.

## Vì sao chưa đạt 500 ms

Mình chưa kiểm chứng được nguyên nhân. Có hai manh mối: mọi thứ chạy chung một máy 4 CPU nên vẫn tranh nhau CPU dù đã giới hạn băm mật khẩu, và log của backend có khoảng 80 lần nhóm kết nối database bị cạn trong một lượt. Muốn biết chắc cần đo thêm. Dù vậy, thực đơn từ 12 giây xuống 1,5 giây và từ 14% lên 98% thành công cho thấy hướng đi đúng.

## Giới hạn của phép đo

- Một máy 4 CPU chạy chung cả k6, database và ứng dụng, nên chỉ dùng để so bản bật với bản tắt.
- Một lượt bản bật ghi nhận RAM bất thường (25.596 MB, các lượt khác khoảng 4.400 MB). Chưa rõ nguyên nhân, không dùng số này để kết luận.
- Cơn bão chỉ là một kịch bản: 100 đăng nhập mỗi giây. Cường độ khác có thể cho kết quả khác.

## Môi trường

Kaggle CPU (4 vCPU, 32 GB), ngày 12/12/2026. Phase 2 tại commit `16dbd36`.

## File

- [`results.md`](results.md), [`results.json`](results.json): bảng đầy đủ và số từng lượt
- `runs/`: báo cáo gốc của k6

Log của backend không lưu vào repo vì nặng (khoảng 5 MB mỗi lượt ở bản bật).
