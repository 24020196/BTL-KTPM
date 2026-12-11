# Nghiệm thu Phase 2 (Giai đoạn 4)

Số đo lấy từ lượt chạy đầy đủ trên Kaggle CPU ngày 11/12/2026, commit `026165e`, một lần chạy: [`kaggle/results/phase2/`](../kaggle/results/phase2/README.md).

## Tổng hợp

| Mã | Tiêu chí | Kết quả đo | Kết luận |
|---|---|---|---|
| `T4.6` | Chạy bộ k6 trên Kaggle, đối chiếu Phase 1, kiểm lại bảo mật | Đã chạy; kết quả ở `kaggle/results/phase2/`, `zap/phase2/`; [báo cáo bảo mật mục 9](security-report.md) | Hoàn thành |
| `V1` | P95 < 500 ms, P99 < 1.200 ms trên request hợp lệ | 442 ms / 613 ms | **Đạt** |
| `V2` | Throughput đọc thực đơn tăng rõ, hit ratio ≥ 80%, dùng đúng composite index | ~570 request đọc thực đơn/giây; hit ratio 93,4% | **Đạt**, có lưu ý |
| `V3` | 10/10 kịch bản đặt hàng đồng thời, không sai dữ liệu | 200/200 lượt qua 20 vòng | **Đạt** ([chi tiết](phase2-concurrency-verification.md)) |
| `V4` | Tách `2xx`/`429`/`503`, không rò rỉ permit, đọc thực đơn ổn định khi dồn đăng nhập | Đọc thực đơn thành công 100%, permit về 0 | **Đạt**, bằng chứng tải còn yếu |
| `V5` | Retry amplification ≤ 20%, không trùng đơn, không bão retry | 0,39%; 0 đơn trùng | **Đạt** |

`V6` (cổng kiểm chứng cuối) được thực hiện riêng.

## Lưu ý từng tiêu chí

### `V2`

- Trong 134.381 request của lượt đo, 120.868 là đọc thực đơn. Mốc ~99 RPS của Phase 1 là tổng của một kịch bản khác, nên chỉ nói được là tăng rõ, **không** suy ra hệ số.
- Hit ratio 93,4% gộp cả khóa thông tin món và khóa tồn kho.
- `EXPLAIN ANALYZE` ([`phase2-explain.md`](phase2-explain.md)): index theo danh mục và hai index đơn hàng được dùng; `idx_foods_status_id` không được dùng trong lần đo nào; với thực đơn vài chục món, index gần như không đổi độ trễ.

### `V4`

- Phần dồn đăng nhập trong lượt đo Kaggle rất nhẹ: **133 request** (26 đăng ký thành công, 32 sai mật khẩu, 75 bị giới hạn `429`). Giới hạn tần suất chặn trước, nên lớp bảo vệ BCrypt chưa bao giờ đầy và **không có `503 AUTH_BUSY` nào**.
- Bảng tự động của k6 ghi `429` của luồng đăng nhập là 0; dữ liệu thô và Actuator (`auth.rate_limit.429 = 75`) cho thấy 75.
- Hành vi trả `503 AUTH_BUSY` và trả lại permit được kiểm bằng `AuthResilienceTest` (chạy trong `./mvnw test`), không phải bằng tải trên Kaggle.
- Thí nghiệm `E4` cần ép tải đăng nhập đủ mạnh, với giới hạn tần suất không chặn trước.

### `V5`

- Kịch bản tổng hợp: amplification 0,39%, 583 lần thử lại, 10 lần bị ngân sách retry từ chối.
- Kịch bản retry riêng: amplification 0,01%, 0 đơn trùng.

## Chỗ chưa đạt, ngoài các tiêu chí trên

- P95 của luồng nhân viên và admin là 515 ms, vượt ngưỡng 500 ms mà kịch bản k6 đặt.
- OWASP ZAP còn 1 High và 1 Medium trên Swagger UI, đã có từ Phase 1.
