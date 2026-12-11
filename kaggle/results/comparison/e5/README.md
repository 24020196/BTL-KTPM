# E5: Phase 1 so với Phase 2

Kết quả: đạt 2 trên 5 ngưỡng đặt ra trước khi đo.

Khi quá tải, Phase 2 xử lý thành công nhiều hơn khoảng 3,8 lần và trả lời nhanh hơn nhiều. Đổi lại, nó chủ động từ chối một phần request, và khi bật đầy đủ lớp bảo vệ thì phục vụ được ít hơn Phase 1.

## Cách đo

- Chạy lại đúng kịch bản tải của Phase 1: tăng dần từ 50 lên 500 người dùng giả, gọi 4 API (đăng nhập, xem thực đơn, tìm món, giỏ hàng).
- Đo ở hai chế độ. `raw`: nới giới hạn số request ở cả hai bản để so sức chịu tải. `protected`: để nguyên cấu hình mặc định.
- Mỗi trường hợp đo 3 lần, lấy số ở giữa.
- Đo thêm một lượt tăng tải theo bậc, từ 40 đến 640 request mỗi giây.

## Chế độ raw: sức chịu tải

| | Phase 1 | Phase 2 |
|---|---|---|
| Request thành công mỗi giây | 102 | 385 |
| P95 của request thành công | 6.883 ms | 877 ms |
| P99 của request thành công | 9.927 ms | 1.330 ms |
| P95 xem thực đơn | 5.165 ms | 821 ms |
| P95 tìm món | 5.106 ms | 662 ms |
| P95 giỏ hàng | 5.558 ms | 823 ms |
| P95 đăng nhập | 8.846 ms | 1.699 ms |
| Tỉ lệ thành công | 100% | 65% |

P95 là mức mà 95% request nhanh hơn.

35% request Phase 2 không thành công đều là mã 503, tức hệ thống báo "đang bận, thử lại sau": khoảng 25.000 ở đăng nhập và 12.000 ở tìm món. Phase 1 không từ chối ai nhưng bắt mọi người chờ vài giây. Xem thực đơn và giỏ hàng của Phase 2 không bị từ chối request nào.

## Chế độ protected: cấu hình mặc định

| | Phase 1 | Phase 2 |
|---|---|---|
| Request thành công mỗi giây | 1.060 | 653 |
| P95 của request thành công | 509 ms | 403 ms |
| P99 của request thành công | 742 ms | 516 ms |
| Tỉ lệ thành công | 75% | 50% |

Số của Phase 2 thấp hơn chủ yếu vì nó chặn nhiều hơn. Kịch bản gửi mọi request từ một địa chỉ IP. Phase 1 chỉ giới hạn đăng nhập nên mất 1 trong 4 API; Phase 2 giới hạn cả đăng nhập lẫn tìm món nên mất 2.

Nhưng đó không phải toàn bộ lý do. Số vòng người dùng hoàn thành của Phase 2 cũng ít hơn khoảng 8%. Có thể do request phải đi thêm qua Gatekeeper trên cùng một máy; lượt đo này không tách riêng được, E6 sẽ đo.

## Tăng tải theo bậc

| Request gửi mỗi giây | Phase 1: thành công mỗi giây | Phase 1: P95 | Phase 2: thành công mỗi giây | Phase 2: P95 |
|---|---|---|---|---|
| 40 | 40 | 117 ms | 40 | 119 ms |
| 80 | 80 | 141 ms | 80 | 353 ms |
| 160 | 124 | 4.506 ms | 142 | 401 ms |
| 240 | 132 | 5.859 ms | 200 | 430 ms |
| 320 | 131 | 7.448 ms | 258 | 438 ms |
| 480 | 120 | 8.580 ms | 371 | 101 ms |
| 640 | 124 | 9.266 ms | 476 | 199 ms |

Ở mức tải vừa (80), Phase 2 còn chậm hơn Phase 1: 353 ms so với 141 ms.

Khi tải cao, Phase 1 chững lại quanh 130 request mỗi giây rồi càng lúc càng chậm. Phase 2 vẫn tăng tiếp và giữ P95 dưới 500 ms.

Theo tiêu chí đặt ra (95% request thành công), cả hai đều chỉ đạt đến mức 80. Từ mức 160, Phase 2 trượt vì từ chối trên 5% request, còn Phase 1 trượt vì quá chậm.

## Đối chiếu ngưỡng

| Ngưỡng | Đo được | Kết luận |
|---|---|---|
| raw: Phase 2 có P95 dưới 500 ms, P99 dưới 1.200 ms | 877 ms, 1.330 ms | Không đạt |
| raw: Phase 2 thành công nhiều hơn ít nhất 1,2 lần | 102 lên 385 mỗi giây | Đạt |
| protected: Phase 2 có P95 dưới 500 ms, P99 dưới 1.200 ms | 403 ms, 516 ms | Đạt |
| protected: Phase 2 thành công nhiều hơn ít nhất 1,2 lần | 1.060 xuống 653 mỗi giây | Không đạt |
| Mức tải cao nhất còn đạt yêu cầu: Phase 2 cao hơn | cả hai 80 mỗi giây | Không đạt |

Ngưỡng được ghi trong [`e5.py`](../../../compare/e5.py) trước khi đo và giữ nguyên.

## Giới hạn của phép đo

- k6, database và ứng dụng chạy chung một máy 4 CPU. CPU gần 100% ở mọi trường hợp, nên chỉ dùng để so hai bản với nhau.
- Phần tăng tải theo bậc chỉ chạy một lượt.
- E5 so cả gói thay đổi, không cho biết riêng từng cải tiến đóng góp bao nhiêu.

## Môi trường

Kaggle CPU (4 vCPU, 32 GB), ngày 11/12/2026. Java 21, MySQL 8.0.46, Redis 7.0.15, k6 2.4.0. Phase 1 tại commit `be5eb8a`, Phase 2 tại `16dbd36`.

## File

- [`results.md`](results.md), [`results.json`](results.json): bảng đầy đủ và số từng lượt
- [`steps.json`](steps.json): phần tăng tải theo bậc
- `runs/`, `steps/`: báo cáo gốc của k6
