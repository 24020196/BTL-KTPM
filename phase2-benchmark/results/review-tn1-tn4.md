# ByteMe · Rà soát nghiệm thu Phase 2

**TV2 · 16/12/2026 · [Bản main được kiểm định tại 1542b0b](https://github.com/24020196/BTL-KTPM/commit/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e)**

**Đề xuất chưa chốt V5.** Cả bốn báo cáo đều ghi PASS. Hai điểm cần trưởng nhóm quyết định là cách xử lý độ trễ vượt mục tiêu ở TN4 và phạm vi công nhận kết quả TN2 sau khi đổi kịch bản tải. Có thể giữ kết quả V1 và V3 với giới hạn nêu dưới đây.

| Báo cáo | [Checklist tại thời điểm rà soát](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/docs/logs/workload-checklist.md#L194-L206) | Đề xuất cho trưởng nhóm |
| --- | --- | --- |
| [TN1 · Giao dịch đồng thời và retry](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn1/nghiemthu.md) | V1 · DONE | Giữ kết quả toàn vẹn dữ liệu. Sửa nhận định về deadlock và hai bộ đếm thiếu dữ liệu. |
| [TN2 · Cache và CQRS](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn2/nghiemthu.md) | V2 · BLOCKED | Công nhận các chỉ tiêu hiệu năng của đợt mới. Bổ sung bằng chứng về kết nối DB và rollback trước khi đóng V2. |
| [TN3 · Chịu tải xác thực](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn3/nghiemthu.md) | V3 · DONE | Giữ V3. Tách kết quả bảo vệ thực đơn khỏi kết luận về bộ lọc giảm tải. |
| [TN4 · Gatekeeper và hiệu năng toàn hệ](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn4/nghiemthu.md) | V4 · DONE | Công nhận kết quả bảo vệ biên. Mở lại phần hiệu năng theo mục tiêu đã duyệt ở mục 5.3. |

## 1. TN4 — Tách nghiệm thu bảo vệ biên và độ trễ

**Bảo vệ biên có bằng chứng tốt.** Tại `v3_parity`, 74.097 yêu cầu trừ 19.544 phản hồi do biên chặn và 1.687 lần kiểm tra sức khỏe cục bộ còn 52.866 yêu cầu, khớp số đếm backend đã loại lưu lượng đo. Cả 3.371 lần gọi thẳng backend đều nhận 403. [ZAP](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/zap/phase2/zap-gatekeeper-api.md) ghi nhận 0 cảnh báo High/Medium. [Kiểm tra phân quyền](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/zap/phase2/bola-edge-audit.json) đạt 72/72 tổ hợp vai trò và 4/4 trường hợp truy cập dữ liệu người khác.

**Độ trễ đọc thực đơn vượt mục tiêu.** [Tiêu chí 5.3](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/docs/ThiNghiem/phase2-benchmark-metrics-report.md#L405) yêu cầu p95 dưới 500 ms và p99 dưới 1.200 ms. [Kết quả vòng cuối](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn4/v3_parity/http_metrics.json#L48-L166) cho thấy 8/15 nhóm vượt ít nhất một ngưỡng. Bảng dưới đây trích bốn thao tác chính.

| Thao tác | p95 (ms) | p99 (ms) |
| --- | ---: | ---: |
| Xem danh sách món | 1.642,46 | 2.336,31 |
| Xem chi tiết món | 1.520,51 | 2.044,47 |
| Thêm vào giỏ | 1.773,68 | 2.529,89 |
| Đặt đơn | 1.679,88 | 2.202,82 |

Mốc **411,7 yêu cầu/giây** tính cả phản hồi từ chối và kiểm tra hạ tầng. Trong 180 giây danh nghĩa, 47.456 phản hồi 2xx tương ứng khoảng 263,6/giây. Không đủ cơ sở để diễn giải mức tăng 4,16 lần so với Phase 1 thành mức tăng số giao dịch nghiệp vụ thành công.

**TV4 cần bổ sung** p95/p99 riêng cho lưu lượng hợp lệ và đọc thực đơn từ mẫu gốc, kèm dữ liệu chờ I/O, swap và OOM. Nếu thiếu mẫu, đo lại cùng kịch bản và tách nhóm yêu cầu ngay khi thu thập. Không tính percentile toàn hệ bằng cách lấy trung bình các percentile endpoint. [Dữ liệu DB](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn4/v3_parity/run_result.json#L216-L244) ghi nhận 272 deadlock nhưng thiếu `retry_delta`, nên chỉ kết luận client không nhận lỗi `409 DB_DEADLOCK`.

## 2. TN2 — Đạt ngưỡng trong kịch bản thiên về đọc

[Đợt mới](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn2/nghiemthu.md#L107-L111) tăng từ 28 lên 200 món, giảm tỷ lệ lượt đặt hàng từ 15% xuống 2%, phân tán đặt hàng trên 199 món và bỏ tìm kiếm. Kết quả chỉ áp dụng cho kịch bản này. Dòng [V2](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/docs/logs/workload-checklist.md#L197-L199) vẫn dẫn số liệu đợt cũ.

| Chỉ số đọc thực đơn | Base mới | Cache | Cache + CQRS | Mục tiêu |
| --- | ---: | ---: | ---: | ---: |
| p95 (ms) | 494,90 | 529,65 | **496,88** | < 500 |
| p99 (ms) | 714,58 | 730,31 | **695,82** | < 1.200 |
| Tỷ lệ trúng cache danh sách / chi tiết | Chưa bật | 96,79% / 97,16% | **95,98% / 96,30%** | ≥ 95% |

[Ở vòng cuối](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn2/v2_cqrs/run_result.json), p95 chỉ cách ngưỡng 3,12 ms và cao hơn base mới 1,98 ms. Lợi ích rõ nhất là giảm 76,8% số lệnh SELECT so với base và không thấy hàng đợi kết nối trong 160 mẫu. Trong toàn bộ pha thử tắt và bật lại Redis, cả 7.208 lượt đọc đều thành công.

**TV2 cần bổ sung hai bằng chứng trước khi đề nghị chuyển V2 sang DONE.**

1. **Kết nối DB khi trúng cache.** Lấy 66.169 yêu cầu trừ 11.820 lượt mượn kết nối chưa đủ để kết luận có đúng 54.349 yêu cầu không dùng DB. Một yêu cầu có thể mượn nhiều lần. Đo mức tăng bộ đếm Hikari trước và sau một loạt yêu cầu đã làm nóng cache, cô lập khỏi tải ghi và xác nhận cả dữ liệu món lẫn tồn kho đều trúng cache.
2. **Rollback sau khi phát sự kiện.** [FoodService](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/src/main/java/org/example/service/FoodService.java#L70-L90) từ chối tên trùng trước khi phát sự kiện. Năm lần đọc lại giá kiểm tra cập nhật thành công. Cần đính kèm kết quả chạy [rolledBackWritesLeaveTheCacheUntouched](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/src/test/java/org/example/MenuCacheAndQueryTest.java#L125-L141) trên phiên bản nghiệm thu để xác nhận cache giữ nguyên sau rollback thực sự.

## 3. TN1 — Đạt toàn vẹn dữ liệu, vẫn còn deadlock

[Vòng cuối](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn1/v3_retry/run_result.json#L110-L195) đạt 5/5 bất biến SQL, 1.191 đơn khớp 1.191 phản hồi 201, không lệch kho và không có lỗi 500. MySQL ghi nhận 13 deadlock. Backend ghi nhận 13 lần thử lại và 13 lần thành công, client nhận 0 lỗi deadlock.

**TV1 nên sửa** hai giá trị `exhausted` và `budget_rejected` thành “không có số đo” vì JSON ghi `null`. Để xác nhận [mục 2.2](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/docs/ThiNghiem/phase2-benchmark-metrics-report.md#L91), cần phân loại nguyên nhân deadlock. Bộ đếm tổng chưa đủ chứng minh đã loại bỏ mọi deadlock do khóa đa món.

## 4. TN3 — Đạt mục tiêu bảo vệ thực đơn

[Vòng cuối](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/phase2-benchmark/results/tn3/v3_shedding/run_result.json) ghi nhận p95/p99 danh sách món **170,13/288,27 ms**, không có 503 trên luồng đọc món và đặt hàng. Cả hai bộ đếm tác vụ xác thực đang xử lý đều về 0 sau tải. Trong 65.806 phản hồi 2xx toàn hệ, riêng xác thực có 20 lần đăng nhập và 17 lần đăng ký thành công. Giới hạn tần suất trả 429 cho 23.331 yêu cầu xác thực.

**TV3 nên tách rõ hai cơ chế.** Cả 17 phản hồi `503 AUTH_BUSY` đến từ giới hạn BCrypt. Bộ lọc giảm tải ghi nhận tối đa 9 yêu cầu đồng thời trong các mẫu, dưới ngưỡng 16, và không từ chối yêu cầu nào. Khi trình bày hiệu quả riêng của bộ lọc, cần dẫn kết quả kiểm thử chạm ngưỡng thay vì dùng 17 phản hồi này.

---

**Phạm vi kiểm định.** Rà soát lại 90 tệp JSON của 15 vòng `full`, tổng cộng 889.530 yêu cầu. Cả 15 vòng có mã thoát k6 bằng 0 và `dropped_iterations = 0`. Đối chiếu 148 dòng endpoint, toàn bộ 592 giá trị số lượt, p95, p99 và p99,9 khớp JSON sau làm tròn. Đợt rà soát này sử dụng dữ liệu đã lưu, chưa chạy lại Kaggle hay bộ test Java. [V5](https://github.com/24020196/BTL-KTPM/blob/1542b0b276db981c6e8ed9ca02eb9f7cb4d64d8e/docs/logs/workload-checklist.md#L206) còn yêu cầu kiểm thử đầy đủ backend và Gatekeeper, xác minh bốn container và tổng hợp log trên main.
