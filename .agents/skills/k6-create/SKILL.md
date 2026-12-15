---
name: k6-create
description: >-
  Thiết kế và triển khai bộ kiểm thử backend chạy trên Kaggle Notebook đã thiết lập sẵn,
  sử dụng Python (.py) làm tầng điều phối và kiểm chứng hộp trắng cho Grafana k6 (.js).
  Không mặc định trước loại bài test tải (load test type), loại kiểm thử API (API test type),
  kịch bản kiểm thử, mô hình sinh tải hay chế độ báo cáo; bắt buộc gọi /grill-me để chốt đặc tả trước khi sinh mã.
---

# Xây dựng Bộ Kiểm thử Backend trên Kaggle (Python Orchestrator + Grafana k6)

## 1. Phạm vi và Giả định môi trường
- **Môi trường Kaggle đã thiết lập sẵn:** Hạ tầng chạy dịch vụ backend, cơ sở dữ liệu, bộ nhớ đệm (Redis/Cache) và bộ cài `k6` trong Kaggle Notebook đã tồn tại. Agent **không** viết lại phần cài đặt môi trường hay khởi động lại toàn bộ hạ tầng nếu không được yêu cầu rõ ràng.

---

## 2. Cổng làm rõ bắt buộc — `/grill-me` (HARD STOP)
Loại bài test tải (**Load Test Type**), loại kiểm thử API (**API Test Type**), kịch bản kiểm thử, mô hình sinh tải và chế độ báo cáo **chưa được quyết định trước**.

Trước khi tạo hoặc sửa bất kỳ tệp kịch bản `k6.js` hay `runner.py` nào, Agent **BẮT BUỘC** dừng lại và sử dụng `/grill-me` để chất vấn, làm rõ và chốt một bản **Test Spec** ngắn gọn gồm 5 nhóm quyết định sau:

1. **Load Test Type & Mô hình phát tải:**
   - Loại bài test: `smoke`, `average-load`, `stress`, `spike`, `breakpoint`, hay `soak`.
   - Mô hình tải: **Open model** (`constant-arrival-rate` / `ramping-arrival-rate` theo RPS cố định) hay **Closed model** (`constant-vus` / `ramping-vus` theo số người dùng đồng thời).
   - Quy mô tải phù hợp tài nguyên CPU/RAM của Kaggle Notebook hiện tại (`target`, `duration`, `preAllocatedVUs`, `maxVUs`).
2. **API Test Type & Phạm vi luồng:**
   - Loại kiểm thử: đo hiệu năng đơn endpoint (micro-benchmark), kiểm thử tích hợp chuỗi nhiều endpoint (API integration flow), kiểm thử tranh chấp đồng thời (concurrency/lock/race-condition), hay kiểm thử chịu lỗi (fault/resilience).
   - Điểm vào (`BASE_URL`): gọi trực tiếp vào backend hay đi qua lớp trung gian (Gateway/Gatekeeper/Proxy).
3. **Hợp đồng HTTP & Chế độ báo cáo / nghiệm thu:**
   - Danh sách các endpoint mục tiêu và mối phụ thuộc dữ liệu giữa các bước (nếu là luồng tích hợp).
   - Danh sách mã HTTP hợp lệ (`expectedStatuses`), tách rõ mã thành công (`200`, `201`, `204`) với mã từ chối bảo vệ/nghiệp vụ hợp lệ (`400`, `404`, `409`, `422`, `429`, `503`) và lỗi hạ tầng (`500`, `502`, `504`).
   - **Chế độ báo cáo:**
     - **Thu thập số liệu thuần (`Pure Raw-Metrics Collection` — khuyến nghị cho thí nghiệm lặp nhiều vòng hoặc có công cụ phân tích ngoài):** Bỏ `options.thresholds`, không sinh exit code `99`, không tự chấm `PASS`/`FAIL` hay sinh heuristic đoán vòng (`round_diagnosis`); xuất `http_metrics.json` + `run_result.json`, trả exit `0` khi thu thập hoàn tất (`k6_returncode == 0` và đọc được `http_metrics.json`).
     - **Cổng nghiệm thu CI (`Acceptance Gate`):** Chỉ bật `options.thresholds` (exit `99`) theo từng endpoint và chấm `PASS`/`FAIL`/`INVALID_LOAD_GENERATOR` (`http_acceptance.json` + `final_acceptance.json`) khi người dùng yêu cầu rõ.
4. **Phạm vi kiểm chứng hộp trắng (White-box DB/Cache):**
   - Cách chuẩn bị dữ liệu sạch trước khi chạy (`schema.sql` + seed tách riêng, xóa cache/reset metrics).
   - Danh sách các kiểm tra SQL sống bắt buộc chạy ngay trước khi DB bị reset (hay bỏ qua bằng `--skip-db-verify`).
5. **Cách gọi & đóng gói trên Kaggle Notebook hiện có:**
   - Vị trí lưu tệp `.py` và `.js` trong Kaggle Dataset (`scripts/...`), đường dẫn xuất artifact dưới `/kaggle/working/`, và giao diện tham số dòng lệnh mong muốn khi gọi từ cell của notebook.

> **Quy tắc cấm đoán:** Tuyệt đối không tự ý suy đoán và viết sẵn kịch bản khi chưa hoàn tất `/grill-me` và nhận xác nhận bản **Test Spec** từ người dùng.

---

## 3. Nguyên tắc kỹ thuật bắt buộc (Hard Constraints)
- **Tách bạch hộp đen / hộp trắng & Tái sử dụng `scripts/common/`:** Cấm mở kết nối Database hoặc Redis trực tiếp trong `k6.js`. Đặt phần dùng chung vào `scripts/common/` (`k6_common.js`, `db.py`, `auth.py`, `telemetry.py`, `k6_runner.py`) để dùng lại cho mọi thí nghiệm và cho cell reset của Notebook; tệp `scripts/<exp>/k6_*.js` & `runner_*.py` chỉ giữ đặc thù của từng thí nghiệm.
- **Một nguồn chân lý cho Reset DB/Cache:** Tái sử dụng chung `scripts/common/db.py` giữa cell reset của Kaggle Notebook và `runner_*.py` (không viết trùng lặp logic nạp SQL/Redis/`INNODB_METRICS`).
- **Chuẩn hóa định danh Endpoint (chống bùng nổ Cardinality):**
  - Mọi URL chứa tham số động (ID, mã đơn, token) bắt buộc bọc bằng tagged template ``http.url`...` ``.
  - Mọi lời gọi `http.*()`, `check()`, và custom metrics phải gắn tường minh nhãn `{ endpoint: "<ten_endpoint>" }`.
- **Thu thập chỉ số từng Endpoint qua `EP_METRICS` (không lệ thuộc `thresholds`):**
  - Khi không bật `options.thresholds`, k6 không tự tạo sub-metric `{endpoint:...}`, và trong `handleSummary(data)` thì `Trend.values` **không có trường `.count`** (đọc `durVals.count` sẽ trả về `0`).
  - Do đó, tạo động `EP_METRICS` cho từng endpoint gồm `new Trend('ep_<ep>_duration', true)`, `new Rate('ep_<ep>_http_fail')`, `new Rate('ep_<ep>_check_ok')`; bật `summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)', 'p(99.9)']`; và tính đúng số request từng endpoint bằng **`count = checkVals.passes + checkVals.fails`** từ `Rate`.
  - **Cấm** gọi `.add(...)` lên `Trend` hoặc `Rate` trong `setup()` (chỉ khởi tạo `.add(0)` cho `Counter`) để tránh làm sai lệch `count` và `min`.
- **Phân tách trạng thái giao dịch gọn bằng `ERROR_MAP`:**
  - Cấu hình `http.setResponseCallback(http.expectedStatuses(...))` đúng theo **Test Spec**.
  - Sinh động `ERROR_COUNTERS` và `by_error_code` từ 1 bảng ánh xạ `ERROR_MAP` duy nhất (`status:code` → `{ metric, key, kind }`), kèm 3 Counter chuẩn (`tx_success_total`, `tx_rejected_expected_total`, `tx_unknown_error_total`).
- **Kiểm soát tính toàn vẹn của bộ phát tải & Không gian lận chỉ số:**
  - Luôn ghi nhận trung thực `dropped_iterations` từ báo cáo của `k6` (ở chế độ Acceptance Gate, `dropped_iterations > 0` đánh dấu `INVALID_LOAD_GENERATOR` và không tắt exit code `99` của `thresholds`).
  - Cấm tự ý nới lỏng điều kiện, bỏ qua `checks` hoặc ẩn số liệu lỗi để làm đẹp kết quả.

---

## 4. Quy trình thực thi cho Agent

### Giai đoạn 0: Khảo sát Kaggle Notebook và cấu trúc hiện hữu
1. Đọc notebook `.ipynb` và metadata Kaggle hiện có để nắm cách backend/DB/Cache chạy, đường dẫn `/kaggle/input/<dataset>/` và `/kaggle/working/`.
2. **Lưu ý đóng gói Kaggle CLI:** `kaggle kernels push` chỉ tải lên **duy nhất tệp `.ipynb`** (`code_file`), không đóng gói các tệp `.py` nằm cạnh trong thư mục `kernel/`. Vì vậy, đặt **cả `k6_*.js` lẫn `runner_*.py`** trong thư mục `scripts/` của **Kaggle Dataset** để notebook gọi trực tiếp dưới `/kaggle/input/<dataset>/scripts/...`.

### Giai đoạn 1: Chạy `/grill-me` và khóa Test Spec
1. Kích hoạt `/grill-me` để thu thập đầy đủ 5 nhóm quyết định tại Mục 2.
2. Tóm tắt lại **Test Spec** đã thống nhất trước khi chuyển sang viết mã.

### Giai đoạn 2: Triển khai tầng hộp đen (`scripts/<exp>/k6_*.js`)
1. Ánh xạ **Load Test Type** sang `options.scenarios`:

| Lựa chọn từ `/grill-me` | Cấu hình `k6` tương ứng |
| :--- | :--- |
| Smoke / Sanity | `constant-vus` thấp (`1–5 VUs`), thời lượng ngắn (`10–30s`), kiểm tra luồng & hợp đồng |
| Average-Load (Closed model) | `ramping-vus` hình thang 3 chặng (`ramp-up → plateau → ramp-down`) |
| Stress / Spike (Open model) | `constant-arrival-rate` hoặc `ramping-arrival-rate`, cấu hình `preAllocatedVUs` & `maxVUs` tránh `dropped_iterations` |
| Concurrency / Lock Contention | `ramping-vus` / `shared-iterations` kết hợp `http.batch` ép đồng thời trực tiếp vào tài nguyên chung |
| Breakpoint / Soak | `ramping-arrival-rate` tăng dần tới điểm gãy hoặc giữ tải ổn định dài |

2. Ánh xạ **API Test Type** gọn sạch qua `ENDPOINT_DEFS` tập trung trong `k6_common.js`: khai báo 1 lần `{ method, ok, biz, validateOk }` rồi gọi ngắn bằng `api.call(ep, url, payload, token)` / `api.batch([[ep, url, payload, token], ...])` thay cho object spec lặp lại nhiều chỗ; bỏ `group()` thừa và giữ `stdout` tóm tắt ngắn gọn 2–3 dòng.
3. Cài đặt `handleSummary(data)` ghi ra `SUMMARY_PATH` (mặc định `http_metrics.json` cho Raw-Metrics, hoặc `http_acceptance.json` nếu bật Acceptance Gate):
```json
{
  "dropped_iterations": 0,
  "counters": {
    "tx_success_total": 0,
    "tx_rejected_expected_total": 0,
    "tx_unknown_error_total": 0,
    "by_error_code": {}
  },
  "endpoints": {
    "<ten_endpoint>": {
      "count": 0,
      "p95_ms": 0.0,
      "p99_ms": 0.0,
      "p999_ms": 0.0,
      "http_fail_rate": 0.0,
      "check_pass_rate": 1.0
    }
  }
}
```
*(Nếu chọn chế độ `Acceptance Gate`, bổ sung thêm `passed` và `failed_thresholds` / `overall_failed_thresholds`.)*

### Giai đoạn 3: Triển khai tầng điều phối & thu thập hộp trắng (`scripts/<exp>/runner_*.py`)
1. **CLI tối giản & `os.getenv` fallback:** Import trực tiếp các thư viện có sẵn trên Kaggle (`pymysql`, `redis`, `requests`; không cần wrapper lazy-import). Chỉ giữ các cờ CLI cốt lõi (`--base-url`, `--round`, `--profile`, `--output-dir`, `--skip-db-reset`, `--skip-db-verify`); đọc cấu hình hạ tầng (`K6_*`, `SCHEMA_SQL`, `SEED_SQL`, `DB_*`, `MYSQL_SOCKET`, `REDIS_*`, `ACCOUNT_PASSWORD`) qua `os.getenv(...)` kèm mặc định Kaggle.
2. Thực thi đúng 3 pha tuần tự:
   - **Pha 1 (White-box Setup):** Dọn DB/Cache, nạp seed, chụp `baseline_state.json`, và chuẩn bị token xác thực ra file tạm quyền `0600` (xóa trong `finally`, không ghi token vào log/JSON).
   - **Pha 2 (Black-box Execution & Delta Telemetry):**
     - **Chụp các Counter cộng dồn của Runtime/Actuator (như `retry.*`, `http.server.requests`) ngay trước (`pre`) và sau (`post`) khi `k6` chạy để tính hiệu số `post - pre`** (tránh cộng nhầm khi chạy nhiều vòng trên cùng 1 tiến trình Backend; trả `None` an toàn khi bản baseline không có Actuator).
     - Chạy nền `TelemetrySampler` (trong `common/telemetry.py`) poll Actuator và ghi file log OS thô (`os_vmstat.log`, `os_pidstat.log` nếu có; không viết regex parse log OS); gọi `k6 run` bằng `subprocess.run`.
   - **Pha 3 (Live SQL Checks — bỏ qua khi bật `--skip-db-verify`):** Chạy **`check_db_integrity`** chỉ gồm các truy vấn SQL sống bắt buộc đối chiếu ngay trước khi DB bị reset (tồn kho âm, bảo toàn tồn kho, khớp số bản ghi với k6, tính duy nhất/vòng đời dữ liệu); không lặp lại các điều kiện đã có sẵn trong `http_metrics.json` (như `500 == 0`).
3. Xuất `run_result.json` vào `/kaggle/working/artifacts/...` và trả exit `0` khi `k6_returncode == 0` và đọc được `http_metrics.json` (`1` khi lỗi thực thi/runtime). *(Nếu bật Acceptance Gate, xuất `final_acceptance.json` và trả `0` chỉ khi `load_valid && http_passed && (skip_db_verify || db_invariants_passed)`.)*

### Giai đoạn 4: Gắn kết gọn vào Kaggle Notebook hiện hữu
1. Không chỉnh sửa các cell thiết lập hạ tầng sẵn có của notebook trừ khi có xung đột trực tiếp.
2. Cell chạy từ notebook chỉ truyền các cờ CLI cốt lõi cho `runner_*.py` và truyền cấu hình hạ tầng qua `env={**os.environ, ...}`; cell sau chạy chỉ kiểm tra sự tồn tại của `run_result.json` / bộ artifact và in tóm tắt nhanh.

---

## 5. Tiêu chí hoàn thành (Definition of Done)
- [ ] Đã thực hiện `/grill-me` và chốt rõ **Load Test Type**, **API Test Type**, chế độ báo cáo (`Pure Raw-Metrics` vs `Acceptance Gate`), danh sách endpoint và phạm vi kiểm tra SQL sống trước khi sinh mã.
- [ ] Đã tách framework dùng chung vào `scripts/common/` (`k6_common.js`, `db.py`, `auth.py`, `telemetry.py`, `k6_runner.py`), notebook dùng chung `common/db.py`, toàn bộ `.js`/`.py` nằm trong Kaggle Dataset (`scripts/`) và mọi artifact ghi vào `/kaggle/working/`.
- [ ] `k6_*.js` dùng `ENDPOINT_DEFS` + `api.call`/`api.batch`, ``http.url`...` ``, `{ endpoint }`, `ERROR_MAP`, `EP_METRICS` (`count = passes + fails`, không `.add()` vào `Trend`/`Rate` trong `setup()`).
- [ ] `runner_*.py` đọc cấu hình hạ tầng qua `os.getenv`, tính hiệu số `post - pre` cho counter cộng dồn, ghi log OS thô không regex parse, chạy kiểm tra SQL sống trước khi reset DB và hỗ trợ `--skip-db-verify`.
- [ ] Đã kiểm tra cú pháp (`py_compile`, `node --input-type=module --check`), dry-run unit test và chạy nghiệm thu thực tế profile `smoke` (khi môi trường cục bộ có Docker/SUT).
