# Bộ chạy so sánh trên Kaggle (`E1`)

Công cụ dùng chung cho các thí nghiệm đối chiếu: chạy hai hay nhiều **biến thể** của ByteMe trong cùng một máy Kaggle, cùng dữ liệu và cùng tải.

## Quy trình mỗi lượt đo

1. Xóa database, nạp lại schema và dữ liệu mẫu, `FLUSHALL` Redis.
2. Khởi động đúng biến thể (jar, cấu hình, có hoặc không có Gatekeeper).
3. Warm-up 60 giây bằng các API đọc công khai; kết quả không tính.
4. Chạy k6, đồng thời ghi %CPU và RAM của máy mỗi giây.
5. Tắt ứng dụng.

Với `REPS = 3`, thứ tự chạy là A, B, A, B, A, B. Kết quả lấy **trung vị**, kèm giá trị nhỏ nhất và lớn nhất.

## Điều kiện giữ giống nhau

| Yếu tố | Cách giữ |
|---|---|
| Máy | Mọi biến thể chạy trong cùng một phiên Kaggle |
| Heap backend | `-Xms2g -Xmx6g` |
| Dữ liệu | Cùng `seed.sql`; mỗi biến thể dùng schema của chính nó |
| Tải | Cùng một kịch bản k6 |

## File

| File | Vai trò |
|---|---|
| `harness.py` | Chuẩn bị máy, chạy từng lượt, tổng hợp số liệu |
| `compare.ipynb` | Chọn thí nghiệm, khởi chạy `run.py` và theo dõi tiến độ |
| `run.py` | Chạy thí nghiệm thành tiến trình riêng, không phụ thuộc kernel của notebook |
| `k6-phase1.js` | Kịch bản tải gốc của Phase 1, chép nguyên từ commit `be5eb8a` |
| `k6-phase1-run.js` | Chạy kịch bản trên, thêm số liệu theo mã trạng thái và theo API |
| `k6-warmup.js` | Warm-up |
| `e3.py`, `k6-e3-cache.js` | Thí nghiệm `E3`: cache bật/tắt và Redis sập giữa chừng |
| `e5.py`, `k6-e5-step.js` | Thí nghiệm `E5`: Phase 1 và Phase 2, kèm tải bậc thang |
| `deploy.ps1` | Build hai bản, tải lên dataset riêng tư, chạy notebook, tải kết quả |

## Cách chạy

Cần JDK 21, Kaggle CLI và `KAGGLE_API_TOKEN` trong `.env` (xem `.env.example`).

Chạy thử ngắn (kiểm tra công cụ, không dùng số liệu để kết luận):

```powershell
powershell -ExecutionPolicy Bypass -File kaggle\compare\deploy.ps1 -Build -Upload -Run -LoadProfile smoke -Reps 1
```

Chạy đầy đủ, 3 lượt mỗi biến thể:

```powershell
powershell -ExecutionPolicy Bypass -File kaggle\compare\deploy.ps1 -Run -Experiment e1 -LoadProfile full -Reps 3
```

Kết quả tải về ở `.local/compare-output/<thí nghiệm>-<profile>/`: `results.md` (bảng so sánh), `results.json` (mọi lượt đo và thông tin môi trường), log từng lượt.

Nếu lượt chạy nền đứng mãi ở trạng thái `QUEUED`, mở notebook `byteme-compare-run` trên web, bấm **Edit** rồi **Run All** (giữ tab mở). Nếu kernel chết giữa chừng, bấm **Run All** lần nữa để nối lại.

## Lưu ý khi đọc kết quả

Kịch bản Phase 1 gửi mọi request từ một IP, nên giới hạn tần suất theo IP chặn bớt: Phase 1 giới hạn đăng nhập; Phase 2 giới hạn cả đăng nhập và tìm kiếm (`120` request/phút ở Gatekeeper). So sức chịu tải giữa hai bản phải tắt giới hạn này ở cả hai.

## Thí nghiệm `E3`: cache

```powershell
powershell -ExecutionPolicy Bypass -File kaggle\compare\deploy.ps1 -Build -Upload -Run -Experiment e3 -LoadProfile full -Reps 3
```

1. So `cache-off` với `cache-on`, cùng 400 request đọc thực đơn mỗi giây, xen kẽ ghi giá/tồn kho và hỏi lặp một món không tồn tại. Giới hạn tần suất ở Gatekeeper được tắt vì mọi request đến từ một IP.
2. Chạy `cache-on`, tắt Redis giữa lúc đang tải rồi bật lại.

Ngưỡng đạt (khai báo trong `e3.py` trước khi đo): hit ratio ≥ 80%; cache làm giảm số SQL và P95 đọc thực đơn; hỏi lại 100 lần một món không tồn tại không phát sinh SQL; Redis tắt không gây lỗi 5xx; phục hồi trong 30 giây.

## Thí nghiệm `E5`: Phase 1 và Phase 2

```powershell
powershell -ExecutionPolicy Bypass -File kaggle\compare\deploy.ps1 -Build -Upload -Run -Experiment e5 -LoadProfile full -Reps 3
```

1. Kịch bản tải gốc của Phase 1 (`50 → 200 → 500` VU, 4 API) ở hai chế độ: `raw` nới giới hạn tần suất ở cả hai bản; `protected` giữ cấu hình mặc định.
2. Tải bậc thang ở chế độ `raw` để tìm mức tải cao nhất còn đạt SLO.

Ngưỡng đạt khai báo ở đầu file `e5.py`. Lượt đầy đủ mất khoảng 70 phút.

## Thêm một thí nghiệm

Khai báo thêm danh sách biến thể trong `variants` của `run.py`. Ví dụ bật/tắt Gatekeeper:

```python
"e6": [
    harness.variant(harness.PHASE2, "direct", gatekeeper=False),
    harness.variant(harness.PHASE2, "gatekeeper"),
],
```

Thí nghiệm cần kịch bản tải khác thì thêm file k6 vào danh sách trong `deploy.ps1`, rồi truyền `script=` cho `run_experiment`. File k6 đó phải ghi báo cáo JSON ra `__ENV.SUMMARY_PATH` như `k6-phase1-run.js`.

## Giới hạn

- k6, MySQL, Redis và ứng dụng chạy chung một máy nên tranh CPU với nhau; số đo dùng để so tương đối giữa các biến thể, không phải năng lực tối đa của hệ thống.
- %CPU và RAM tính cho cả máy, gồm cả k6.
- Chỉ chạy trên Kaggle; chưa hỗ trợ chạy trên máy cá nhân.
