# Kết quả kiểm thử tải Phase 2

Chạy ngày 11/12/2026 trên Kaggle CPU, jar build từ commit `026165e`, kịch bản đầy đủ (`PROFILE=full`).
Đây là **một lượt đo** (`n = 1`).

## Cấu hình

- Kaggle CPU (4 vCPU), bộ nhớ khả dụng 32 GB. MySQL 8.0.46, Redis 7.0.15, k6 2.4.0, Java 21, tất cả trên cùng một máy.
- Hai tiến trình Java: Gatekeeper `:8080` (`-Xms512m -Xmx1g`) chuyển tiếp tới backend `:8081` (`-Xms2g -Xmx6g`).
- Pool kết nối tách đôi: `byteme-public-pool` 20, `byteme-ops-pool` 8.
- Tải: [`k6-mixed-load.js`](../../script/k6-mixed-load.js), nhiều kịch bản chạy đồng thời (đọc thực đơn, tìm kiếm, đặt hàng tranh chấp, gửi lặp đơn, dồn đăng nhập, nhân viên và admin), tăng dần tới khoảng 500 VUs.

## Kết quả

134.381 request, không có lỗi `5xx` ngoài ý muốn.

| Chỉ số | Kết quả | Ngưỡng | Đánh giá |
|---|---|---|---|
| P95 / P99 request hợp lệ (`2xx`) | 442 ms / 613 ms | < 500 ms / < 1.200 ms | Đạt (`V1`) |
| P95 / P99 đọc thực đơn | 437 ms / 598 ms | < 500 ms / < 1.200 ms | Đạt |
| Throughput trung bình (toàn bộ kịch bản) | 638 RPS | Tăng rõ so với ~99 RPS | Xem giới hạn bên dưới |
| Cache hit ratio (`byteme.menu.cache`) | 93,4% (226.836 hit, 16.031 miss, 0 lỗi) | ≥ 80% | Đạt (`V2`) |
| Đọc thực đơn thành công khi dồn đăng nhập | 100% | Ổn định | Đạt (`V4`) |
| Retry amplification / đơn trùng | 0,39% / 0 | ≤ 20% / 0 | Đạt (`V5`) |
| Tồn kho âm trong MySQL | 0 | 0 | Đạt |
| P95 nhân viên và admin | **515 ms** | < 500 ms | **Không đạt** |

Phân bố phản hồi: `2xx` 124.006; `409` (hết hàng, tranh chấp) 3.534; `429` (vượt hạn mức) 190; `503` (cắt tải có chủ đích) 455.

P95 tìm kiếm là 942 ms và P95 đặt hàng là 1.386 ms, cao hơn đọc thực đơn.

Kịch bản retry chạy riêng ([`k6-retry-workload.js`](../../script/k6-retry-workload.js)): 15.167 `2xx`, 0 `5xx`, retry amplification 0,01%, 0 đơn trùng.

![Biểu đồ độ trễ và throughput](load_test_report.png)

Độ trễ có một đỉnh hơn 5 giây trong khoảng 10 giây đầu, khi ứng dụng chưa được làm nóng.

## Đối chiếu Phase 1

| Chỉ số | [Phase 1](../phase1-baseline/README.md) | Phase 2 |
|---|---|---|
| P50 | 1.160 ms | 141 ms |
| P95 | 8.560 ms | 442 ms |
| P99 | 10.020 ms | 613 ms |
| Throughput | ~99 RPS | 638 RPS |

## Giới hạn của phép đo

- **Chưa phải so sánh cùng điều kiện.** Phase 1 dùng kịch bản khác (4 endpoint, đăng nhập trong mỗi vòng lặp), ở commit khác và phiên chạy khác. Không suy ra được hệ số cải thiện từ bảng trên.
- **Chưa tách được đóng góp của cache.** Cần chạy cùng kịch bản với cache tắt và cache bật.
- Hit ratio 93,4% gộp mọi loại khóa cache (thông tin món và tồn kho). Redis tự báo 62,1% trên toàn bộ lệnh đọc khóa của nó; hai con số đo hai thứ khác nhau.
- Chỉ một lượt đo; k6 chạy chung máy với hệ thống được đo.
- Phần dồn đăng nhập chỉ có 133 request và bị giới hạn tần suất chặn trước, nên lượt này không thử được lớp bảo vệ BCrypt (`503 AUTH_BUSY` = 0).

Đối chiếu từng tiêu chí: [`docs/phase2-acceptance.md`](../../../docs/phase2-acceptance.md).

## Bảo mật

- Phân quyền ([`bola-phase2-results.json`](bola-phase2-results.json)): 72/72 tổ hợp API × vai trò, 6/6 truy cập chéo chủ sở hữu, 8/8 kiểm tra ở biên Gatekeeper; 0 finding.
- OWASP ZAP ([báo cáo](../../../zap/phase2/zap-phase2-report.md)): 1 High, 1 Medium, 1 Low, 3 Informational.
  - High: thư viện JavaScript trong Swagger UI (DOMPurify 3.3.2).
  - Medium: Swagger UI thiếu header Content-Security-Policy.
  - Cả hai đã được ghi nhận ở Phase 1 ([`security-report.md`](../../../docs/security-report.md), `SEC-01` và `SEC-02`) và chưa được xử lý. `SEC-01` khi đó được xếp Medium, lần quét này xếp High.

## File

| File | Nội dung |
|---|---|
| `k6-mixed-load-report.md`, `k6-mixed-load-summary.json` | Báo cáo kịch bản tổng hợp |
| `k6-retry-report.txt`, `k6-retry-summary.json` | Kịch bản retry (đã gỡ `setup_data` vì chứa token kiểm thử) |
| `telemetry-snapshot.json` | Số liệu Actuator, Redis, MySQL lấy sau khi chạy |
| `bola-phase2-results.json` | Kết quả kiểm tra phân quyền |
| `load_test_report.png` | Biểu đồ |

Log tiến trình và file thô `k6_results.csv` không lưu trong repo.

## Chạy lại

Xem [hướng dẫn Kaggle](../../script/README.md). Lệnh chạy đầy đủ:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\kaggle-deploy.ps1 -Build -UploadDataset -RunNotebook -Profile full
```
