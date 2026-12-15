---
name: phase2-benchmark-playbook
description: >-
  Use this skill when any member (TV1-TV4) designs, packages, runs, or exports
  iterative Phase 2 Kaggle benchmarks (TN1-TN4) under phase2-benchmark/,
  reusing scripts/common/, 1-round-1-JAR isolated branches, and raw 6-JSON
  analysis output.
---

# Phase 2 Kaggle Benchmark Playbook (`TN1`–`TN4`)

Quy trình chuẩn đúc kết từ thực tế triển khai `TN1` (`LOG-TV1-006` → `LOG-TV1-026`) để `TV1`–`TV4` thực thi đồng bộ trong [phase2-benchmark/](../../../phase2-benchmark/README.md) mà không lặp lại các lỗi cấu hình, đóng gói hay sai lệch phép đo.

---

## 1. Nguyên tắc Lõi & Tái sử dụng Framework

1. **Tái sử dụng 100% thư viện dùng chung [`scripts/common/`](../../../phase2-benchmark/dataset/scripts/common/k6_common.js):**
   - `k6_common.js`: dùng chung `EP_METRICS` (`Trend` + `http_fail` + `check_ok`, tự tính `count = checkPasses + checkFails`), `ERROR_MAP`, `ENDPOINT_DEFS` (`api.call`/`api.batch`), `tx_*`, `handleSummary` xuất `http_metrics.json`.
   - `db.py`: dùng chung `reset_db_and_redis`, `capture_db_snapshot` (kể cả `INNODB_METRICS`) giữa Mục `2` của [`benchmark_runner.ipynb`](../../../phase2-benchmark/kernel/benchmark_runner.ipynb) và các `runner_tn{N}.py`.
   - `auth.py`, `telemetry.py`, `k6_runner.py`: cấp token tạm `0600` (tự xóa trong `finally`), poll Actuator nền + tính `post - pre` delta + ghi log OS thô (`os_vmstat.log`/`os_pidstat.log`, **không** regex parse `vmstat`), đọc `os.getenv(...)` fallback và xuất `run_result.json`.
2. **Thu thập số liệu thuần — không phán quyết tự động & không tiêm lỗi ngoài phạm vi:**
   - **Không** đặt `options.thresholds` trong `k6_tn{N}.js` (để vòng `base` và các vòng trung gian không thoát mã `99` làm gián đoạn thu thập).
   - **Không** sinh trường `PASS`/`FAIL` hay logic chẩn đoán cứng trong `runner_tn{N}.py`; xuất số liệu thô thuần để đối chiếu giữa các vòng.
   - **Không** thêm các kịch bản tiêm lỗi hạ tầng ngoài phạm vi thiết kế (ví dụ không hạ `innodb_lock_wait_timeout` để tạo vòng `*timeout`).
3. **Chuẩn hóa mã HTTP & Hợp đồng đo lường:**
   - Đối chiếu mã HTTP/JSON `code` theo [exception.md](../../../docs/ThiNghiem/exception.md) (RFC 9110 tách nguyên nhân gốc: `409`, `503` kèm `Retry-After` & `no-store`, giữ `500 INTERNAL_ERROR` sạch).
   - Giữ **`0` HTTP retry** ở client/k6 và Gatekeeper; dùng ``http.url`...` `` + tag `{ endpoint }` trên mọi request/`check()`.
   - Điều kiện hợp lệ bắt buộc theo [phase2-benchmark-metrics-report.md](../../../docs/ThiNghiem/phase2-benchmark-metrics-report.md): `dropped_iterations == 0`, không dùng `avg` để kết luận (dùng `p95`, `p99`, `p99.9` và Knee Point), theo dõi `%iowait`.

---

## 2. Quy trình 6 Bước Chuẩn cho mỗi Thí nghiệm `TN{N}`

### Bước 1 — Đồng bộ Đặc tả & Tiền điều kiện Metric
- Đối chiếu đặc tả vòng lặp (`tn1`..`tn4` trong [docs/ThiNghiem/](../../../docs/ThiNghiem/phase2-benchmark-metrics-report.md)) với mã nguồn hiện tại và [exception.md](../../../docs/ThiNghiem/exception.md).
- Xác nhận backend đã mở đủ `/actuator/metrics/**` cần quan sát (ví dụ `server.tomcat.mbeanregistry.enabled=true` cho `tomcat.threads.busy`, `hikaricp.connections.*`, `byteme.menu.cache`, `auth.*`) và không ảnh hưởng `ArchitectureTest`.

### Bước 2 — Tạo File Seed Kiểm thử Tách biệt (`seeds/tn{N}-seed.sql`)
- Tạo file idempotent cho MySQL `8.4` tại `phase2-benchmark/seeds/tn{N}-seed.sql`, tách khỏi [src/main/resources/db/seed.sql](../../../src/main/resources/db/seed.sql) demo (tham chiếu mẫu [tn1-seed.sql](../../../phase2-benchmark/seeds/tn1-seed.sql)).
- Cấp đủ pool tài khoản riêng cho VU (tránh tranh chấp session/cart ngoài ý muốn) và tồn kho sạch phù hợp bài đo; kiểm chứng nạp lặp **2 lần liên tiếp** trên MySQL `8.4` không lỗi.

### Bước 3 — Viết Module Mỏng `dataset/scripts/tn{N}/{k6_tn{N}.js, runner_tn{N}.py}`
- Tham chiếu cặp mẫu [k6_tn1.js](../../../phase2-benchmark/dataset/scripts/tn1/k6_tn1.js) và [runner_tn1.py](../../../phase2-benchmark/dataset/scripts/tn1/runner_tn1.py):
  - `k6_tn{N}.js` chỉ định nghĩa dữ liệu, `ERROR_MAP`, `ENDPOINT_DEFS`, `options.scenarios` (`smoke` + `full`) và luồng VU thống nhất phủ 100% endpoint bị tác động.
  - `runner_tn{N}.py` chỉ giữ 6 cờ CLI cốt lõi từ `k6_runner.py` (`--base-url`, `--round`, `--profile`, `--output-dir`, `--skip-db-reset`, `--skip-db-verify`) + hàm `check_db_integrity` đặc thù của `TN{N}`.
- **Kiểm chứng trước khi đóng gói:**
  1. `python -m py_compile` cho mọi file `.py`.
  2. `node --input-type=module --check` cho `k6_tn{N}.js`.
  3. `k6 inspect -e PROFILE=smoke ...` đạt exit `0`.
  4. Chạy `runner_tn{N}.py --profile smoke --skip-db-reset --skip-db-verify` qua HTTP stub/local: xác nhận `dropped_iterations == 0`, mọi endpoint đều có `count > 0`, `RETRY_DELTA` tính đúng `post - pre`, và `.tokens.tmp.json` tự xóa sạch.

### Bước 4 — Dựng Nhánh Lũy tiến & Build `1 Vòng = 1 JAR`
- Dùng `git worktree` tạm bên ngoài cây working chính (ví dụ thư mục scratch ngoài repo) để giữ sạch nhánh đang làm việc; nhớ `git worktree remove` sau khi đóng gói xong.
- Dựng lũy tiến từ `phase1-baseline` (`be5eb8a`):
  1. `tn{N}/v0-base`: bỏ thư mục không liên quan (`kaggle/`, `docs/`, `scripts/`, ...), gắn [exception.md](../../../docs/ThiNghiem/exception.md) + mở `/actuator/metrics` (`ADMIN`), **`0` thay đổi `service/` và `repository/`**.
  2. `tn{N}/v1-*`, `v2-*`, ...: mỗi vòng cộng dồn đúng **1 mục cải tiến** theo đặc tả `TN{N}`.
  3. Vòng cuối đồng bộ mã nguồn hiện hành trên nhánh chính thức (chú ý giữ `gatekeeper/` hoặc cấu hình cần cho unit test).
- Chạy unit/contract test (tối thiểu `ArchitectureTest` + test liên quan) trên từng worktree rồi đóng gói JAR vào `phase2-benchmark/dataset/jars/tn{N}/` (`application-v0-base.jar`, `application-v1-*.jar`, ...).

### Bước 5 — Đóng gói Dataset, Chạy Kaggle (`1 Vòng = 1 JAR`) & Export 6 File JSON
- Trước khi đẩy Dataset lên Kaggle:
  - Chạy [prepare-dataset.ps1](../../../phase2-benchmark/scripts/prepare-dataset.ps1) với `-SeedFile` tương ứng.
  - **Xóa sạch `__pycache__`** trong `phase2-benchmark/dataset/scripts/` trước khi chạy `kaggle datasets version -p phase2-benchmark/dataset -r tar` (**bắt buộc `-r tar` hoặc `-r zip`**).
- Trong [`benchmark_runner.ipynb`](../../../phase2-benchmark/kernel/benchmark_runner.ipynb) & script chạy vòng (tham chiếu [run-tn1-round.ps1](../../../phase2-benchmark/scripts/run-tn1-round.ps1)):
  - Khai báo bảng ánh xạ `TN{N}_ROUND_JARS` (`round -> tn{N}/application-v*.jar`). Với `TN4`, cấu hình `ENTRY_MODE="gatekeeper"` (`gatekeeper.jar :8080` → `application.jar :8081` bật `enforce-internal-auth`).
  - Đặt `KEYS_DIR`, `BIN_DIR`, `LOGS_DIR` ở `/tmp/byteme-p2-*` (tuyệt đối không để `private.pem` hay log lẫn trong `/kaggle/working/artifacts/`).
  - Nạp im lặng `phase2-benchmark/.env` vào tiến trình (tuyệt đối không in nội dung `.env`/token).
  - Gọi `stop_sut()` ở Mục `4` và đối chiếu `run_result.json.round == $Round`.
  - Chỉ export đúng **6 file JSON phân tích** về `phase2-benchmark/results/tn{N}/<round>/`:
    `run_result.json`, `http_metrics.json`, `baseline_state.json`, `post_state.json`, `telemetry_samples.json`, `env_readiness.json`.

### Bước 6 — Phân tích Đối chiếu & Cập nhật Log
- Đối chiếu kết quả giữa các vòng theo bảng tiến hóa của `TN{N}` (`dropped_iterations == 0`, `p95`/`p99`/`p99.9`, lỗi đặc trưng vòng trước giảm về `0`, kiểm tra đánh đổi guardrail).
- Cập nhật `Evidence` vào đúng dòng mã việc thuộc sở hữu của mình trong [workload-checklist.md](../../../docs/logs/workload-checklist.md) và hoàn tất `DONE` trong `docs/logs/tv{x}/{changelog,codebase-log}.md`.

---

## 3. Pitfalls Cần Tránh (Bài học Thực tế từ TV1)

| Bẫy đã gặp | Hệ quả | Cách phòng tránh |
| :--- | :--- | :--- |
| Quên cờ `-r tar` khi đẩy Kaggle Dataset | Thư mục con `bin/`, `jars/`, `scripts/`, `seed/` bị bỏ qua sạch | Luôn dùng `kaggle datasets version -p phase2-benchmark/dataset -r tar` |
| Để sót `__pycache__` trong `dataset/scripts/` | Dataset mang bytecode rác, gây lệch/nhiễu version | Xóa mọi `__pycache__` trước khi đóng gói/push Dataset |
| Lệch đường dẫn `jars/` vs `jars/tn{N}/` | Notebook không tìm thấy JAR của vòng đang chọn | Kiểm tra khớp `TN{N}_ROUND_JARS` với thư mục con `jars/tn{N}/` |
| Giữ `options.thresholds` trong `k6_tn{N}.js` | Vòng `base` thoát mã `99`, runner tưởng lỗi thực thi và dừng thu thập | Xóa toàn bộ `thresholds`; để runner xuất số liệu thô thuần |
| Quên ``http.url`...` `` khi có path param | `http_req_duration` tạo cardinality bùng nổ, khó gom theo endpoint | Dùng ``http.url`...` `` + tag `{ endpoint }` qua `ENDPOINT_DEFS` |
| Đặt `KEYS_DIR`/`LOGS_DIR` trong `/kaggle/working/` | Rò `private.pem` hoặc file rác vào output Kaggle | Ép sang `/tmp/byteme-p2-*`; script export chỉ copy đúng 6 file JSON |
| Quên gỡ `git worktree` tạm sau khi build JAR | Dư nhánh/thư mục khóa checkout sau này | Luôn chạy `git worktree remove` & kiểm tra `git worktree list` |
