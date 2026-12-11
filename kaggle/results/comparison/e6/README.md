# E6: Gatekeeper

Kết quả: chặn đủ 100% request xấu ở cả bốn trường hợp. Cái giá là mỗi request chậm thêm vài mili giây và máy tốn thêm CPU và RAM.

Bài này có hai câu hỏi: Gatekeeper làm chậm thêm bao nhiêu, và nó chặn được những gì.

## Độ trễ cộng thêm

Cùng một tải nhẹ (100 request mỗi giây, xem thực đơn và giỏ hàng), chạy ba cấu hình xen kẽ, 3 lượt mỗi cấu hình:

- `phase1`: bản cũ, gọi thẳng.
- `phase2-direct`: Phase 2 nhưng bỏ Gatekeeper.
- `phase2-gateway`: Phase 2 đầy đủ, request đi qua Gatekeeper.

Hai bản Phase 2 chỉ khác đúng Gatekeeper, nên hiệu giữa chúng là phần Gatekeeper cộng thêm.

| Request | P50 thêm | P95 thêm | P99 thêm |
|---|---|---|---|
| Xem thực đơn | 1,2 ms | 2,1 ms | 11,3 ms |
| Xem giỏ hàng (có token) | 1,6 ms | 4,5 ms | 24,4 ms |

P50 là mức giữa, P95 và P99 là mức mà 95% và 99% request nhanh hơn.

Chi phí tài nguyên của cả máy: CPU trung bình từ 21,4% lên 28,8%, RAM từ 3.355 MB lên 4.038 MB (Gatekeeper là một ứng dụng Java chạy riêng). Số request xử lý mỗi giây và tỉ lệ thành công không đổi (khoảng 99,5 mỗi giây, 100%).

Nếu bỏ Gatekeeper thì Phase 2 không chậm hơn Phase 1 (P95 7,2 ms so với 7,1 ms), riêng thực đơn còn nhanh hơn (2,9 ms so với 4,0 ms) nhờ cache.

## Chặn tại biên

Bật Phase 2 với cấu hình mặc định rồi gửi các request xấu. Mình kiểm tra thêm bằng số đếm của backend là những request này có lọt vào trong không.

| Trường hợp | Mã mong đợi | Gửi | Bị chặn | Lọt vào backend |
|---|---|---|---|---|
| Token rác | 401 | 100 | 100 | 0 |
| Thân request lớn hơn 1 MB | 413 | 20 | 20 | 0 |
| Spam tìm kiếm (vượt 120 lần mỗi phút) | 429 | 80 | 80 | 0 |
| Né Gatekeeper, gọi thẳng backend | 403 | 100 | 100 | không áp dụng |

Đối chứng: 20 trên 20 request hợp lệ đi qua bình thường, nên việc chặn không làm hỏng người dùng thật.

Ngưỡng duy nhất đặt trước là "chặn đủ 100%", ghi trong [`e6.py`](../../../compare/e6.py). Đạt cả bốn. Độ trễ cộng thêm không có ngưỡng, chỉ báo cáo số đo.

## Giới hạn của phép đo

- Tải rất nhẹ (100 request mỗi giây), nên độ trễ chỉ tính bằng mili giây. Ở tải nặng, chi phí của Gatekeeper có thể khác.
- P99 chỉ dựa trên khoảng 1% request nên dễ lệch nhất; đừng đọc quá kỹ từng con số nhỏ.
- k6, database và ứng dụng chạy chung một máy, chỉ dùng để so các cấu hình với nhau.
- Cảnh báo bảo mật OWASP ZAP không đo ở bài này, xem `docs/security-report.md`.

## Môi trường

Kaggle CPU (4 vCPU, 32 GB), ngày 12/12/2026. Phase 1 tại commit `be5eb8a`, Phase 2 tại `16dbd36`.

## File

- [`results.md`](results.md), [`results.json`](results.json): bảng đầy đủ và số từng lượt
- [`edge.json`](edge.json): số đo phần chặn tại biên
- `runs/`: báo cáo gốc của k6
