# Khung Chuẩn bị Benchmark Phase 2 trên Kaggle (`phase2-benchmark/`)

> Tài liệu đối chiếu: [Báo cáo Thông số Benchmark Phase 2](../docs/ThiNghiem/phase2-benchmark-metrics-report.md) · [Ghi chú Thí nghiệm đã làm rõ](../docs/ThiNghiem/note.md) · Các đặc tả vòng lặp: [TN1](../docs/ThiNghiem/tn1-concurrency-retry-spec.md) · [TN2](../docs/ThiNghiem/tn2-cache-cqrs-spec.md) · [TN3](../docs/ThiNghiem/tn3-auth-resilience-spec.md) · [TN4](../docs/ThiNghiem/tn4-gatekeeper-parity-spec.md)

Thư mục này thiết lập **cấu trúc đóng gói Kaggle Dataset & Kaggle Kernel** tách biệt hoàn toàn tại gốc repo cho Phase 2 (`2.1` → `5.3`), tách khỏi thư mục `kaggle/` hiện hữu (`kaggle/results/phase1-baseline/`, `kaggle/script/`, `kaggle/dataset/`).

---

## 1. Cây thư mục & Trạng thái hiện tại

```text
phase2-benchmark/
├── dataset/                         # Đẩy lên Kaggle Datasets -> mount tại /kaggle/input/byteme-phase-2-benchmark-dataset/
│   ├── dataset-metadata.json        # Metadata Kaggle Dataset (vnnon123/byteme-phase-2-benchmark-dataset)
│   ├── bin/                         # Chứa binary k6 Linux x64 tải sẵn (staging bị .gitignore)
│   ├── jars/                        # Chứa application.jar & gatekeeper.jar (staging bị .gitignore)
│   ├── scripts/
│   │   ├── common/
│   │   │   ├── __init__.py          # Package marker thư viện dùng chung TN1..TN4
│   │   │   ├── k6_common.js         # Collector k6 dùng chung (EP_METRICS, ERROR_MAP, ENDPOINT_DEFS, api.call/batch, summary)
│   │   │   ├── db.py                # Reset DB/Redis & INNODB_METRICS dùng chung giữa Notebook (Mục 2) và runner_*.py
│   │   │   ├── auth.py              # Đăng nhập & xuất file token tạm quyền 0600
│   │   │   ├── telemetry.py         # Poll Actuator + delta post-pre & ghi log OS thô (vmstat/pidstat)
│   │   │   └── k6_runner.py         # Runtime config env-fallback, 6 CLI flag cốt lõi, chạy k6 & build run_result.json
│   │   └── tn1/
│   │       ├── k6_tn1.js            # Kịch bản k6 mỏng đặc thù TN1 (Average-Load 55 VUs, 9/9 endpoint)
│   │       └── runner_tn1.py        # Orchestrator TN1 mỏng (cấu hình TN1 + 5 kiểm tra SQL sống)
│   └── seed/                        # Chứa schema.sql & seed kiểm thử copy vào staging (bị .gitignore)
├── kernel/                          # Đẩy lên Kaggle Code qua `kaggle kernels push`
│   ├── kernel-metadata.json         # Metadata Kaggle Kernel (CPU, enable_internet=true, is_private=true)
│   └── benchmark_runner.ipynb       # Mục 0–4 cho TN1 (1 vòng = 1 .jar qua TN1_ROUND, Mục 2 tái sử dụng `common/db.py`, Mục 4 kiểm 6 file JSON)
├── results/
│   └── tn1/                         # Kết quả JSON số liệu phân tích từng vòng TN1 (<round>/{run_result,http_metrics,...}.json)
├── scripts/
│   ├── prepare-dataset.ps1          # Script PowerShell đóng gói artifact cục bộ vào dataset/
│   └── run-tn1-round.ps1            # Script PowerShell đổi vòng (1 vòng = 1 JAR), push/chờ Kaggle & export 6 JSON về results/tn1/<round>/
├── seeds/
│   └── tn1-seed.sql                 # File SQL seed kiểm thử tách riêng cho TN1 (55 customer, chưa có carts, tồn kho sạch)
├── .env.example                     # Mẫu biến môi trường Kaggle CLI (không chứa token thật)
└── README.md                        # Tài liệu hướng dẫn này
```

### Ranh giới phạm vi của đợt chuẩn bị này
- **Đã có:** Cấu trúc thư mục, `.gitignore` bảo vệ `.env` và artifact staging lớn (`bin/`, `jars/`, `seed/`), metadata Kaggle CLI `2.2.5`, script đóng gói `prepare-dataset.ps1`, script chạy/export theo vòng [`run-tn1-round.ps1`](./scripts/run-tn1-round.ps1), thư mục đích [`results/tn1/`](./results/tn1/), `.env.example`, **file seed kiểm thử tách riêng [`seeds/tn1-seed.sql`](./seeds/tn1-seed.sql)** (`58` users gồm `55 CUSTOMER` chưa có giỏ, món `[1,2,3]=150`, món `4=100`, món `[5,6]=200`), **thư viện dùng chung `dataset/scripts/common/`** ([`k6_common.js`](./dataset/scripts/common/k6_common.js), [`db.py`](./dataset/scripts/common/db.py), [`auth.py`](./dataset/scripts/common/auth.py), [`telemetry.py`](./dataset/scripts/common/telemetry.py), [`k6_runner.py`](./dataset/scripts/common/k6_runner.py)), **bộ thu thập mỏng TN1 tại `dataset/scripts/tn1/`** ([`k6_tn1.js`](./dataset/scripts/tn1/k6_tn1.js) & [`runner_tn1.py`](./dataset/scripts/tn1/runner_tn1.py)), và **Mục `0–4` cho TN1 trong [`kernel/benchmark_runner.ipynb`](./kernel/benchmark_runner.ipynb)** (`1 vòng = 1 file .jar`, xuất 6 file JSON phân tích).
- **Chưa tạo (cho các thí nghiệm tiếp theo):**
  - Chưa tạo kịch bản `k6` và trình điều phối `.py` cho `TN2`, `TN3`, `TN4`.
  - Chưa build JAR, chưa tải binary `k6` và chưa push lên Kaggle.

### Ví dụ chạy CLI `runner_tn1.py` (tại Kaggle hoặc môi trường có MySQL/Redis/Backend)
```bash
python3 /kaggle/input/byteme-phase-2-benchmark-dataset/scripts/tn1/runner_tn1.py \
  --base-url http://127.0.0.1:8080 \
  --round v3_retry \
  --profile full \
  --output-dir /kaggle/working/artifacts/tn1
```
*(Hỗ trợ 6 cờ CLI cốt lõi gồm `--base-url`, `--round`, `--profile`, `--output-dir`, `--skip-db-reset`, `--skip-db-verify`; cấu hình hạ tầng `K6_*`, `SCHEMA_SQL`, `SEED_SQL`, `DB_*`, `MYSQL_SOCKET`, `REDIS_*`, `ACCOUNT_PASSWORD` đọc qua biến môi trường với mặc định Kaggle. Bộ thu thập xuất số liệu thuần + 5 kiểm tra SQL sống tức thì vào `<output-dir>/<round>/run_result.json` và `http_metrics.json`, trong đó `byteme.retry.*` đo theo hiệu số `post - pre` `retry_delta`.)*

---

## 2. Quy ước Môi trường & Dữ liệu

1. **MySQL 8.4 chính thức:** Kaggle CPU dùng Ubuntu không có sẵn MySQL `8.4` qua `apt`, vì vậy pha cài đặt môi trường sau này sẽ dùng **MySQL 8.4 bản chính thức** (tham chiếu `kaggle/index/setup_mysql.sh` từ mốc `LOG-TV2-001`) để khớp tuyệt đối với [compose.yaml](../compose.yaml).
2. **2 chế độ điểm vào (`BASE_URL`):**
   - **Direct Backend (`:8080`):** Dùng cho `TN1`, `TN2`, `TN3` nhằm cô lập các cơ chế lõi backend (Concurrency/Retry, Cache/CQRS, Bulkhead/Rate Limit/Load Shedding).
   - **Gatekeeper Parity (`:8080 -> :8081`):** Dùng cho `TN4` với đủ 4 tiến trình SUT (`gatekeeper.jar :8080`, `application.jar :8081` bật `BYTEME_GATEWAY_ENFORCE_INTERNAL_AUTH=true`, `mysql :3306`, `redis-server :6379`) chạy cùng `k6` trên 4 vCPU / 30 GB RAM.
3. **Tách riêng dữ liệu seed kiểm thử:** [schema.sql](../src/main/resources/db/schema.sql) là schema chung; riêng [seed.sql](../src/main/resources/db/seed.sql) chỉ là dữ liệu mẫu trình bày chức năng. Bộ benchmark sẽ dùng file seed kiểm thử tách riêng (truyền qua `-SeedFile` khi đóng gói), trong đó cấp sẵn tài khoản khách riêng cho từng VU và tồn kho phù hợp bài đo.
4. **Kỷ luật phép đo (theo [phase2-benchmark-metrics-report.md](../docs/ThiNghiem/phase2-benchmark-metrics-report.md)):** Bắt buộc `dropped_iterations == 0`, giám sát `%iowait` và không dùng `avg` làm tiêu chí quyết định (`p95`, `p99`, `p99.9`, Knee Point).

---

## 3. Xác thực Kaggle CLI (`2.2.5`)

Kaggle CLI `2.2.5` hỗ trợ 2 cách xác thực (chọn 1):
- **Cách 1 (Khuyến nghị từ Kaggle CLI):** Chạy lệnh đăng nhập OAuth tương tác:
  ```powershell
  kaggle auth login
  ```
- **Cách 2 (Token):** Sao chép [`phase2-benchmark/.env.example`](./.env.example) thành `phase2-benchmark/.env` (đã nằm trong `.gitignore`), điền `KAGGLE_API_TOKEN` hoặc lưu token tại `~/.kaggle/access_token`. Tuyệt đối không commit `.env` hay token lên Git.

---

## 4. Đóng gói Dataset & Đẩy lên Kaggle (Tham khảo cho bước sau)

### Bước 1 — Chuẩn bị file staging cục bộ
Chạy từ gốc repo bằng PowerShell (bổ sung `-BuildJars` nếu chưa build `target/application.jar` và `gatekeeper/target/gatekeeper.jar`, bổ sung `-DownloadK6` để tải binary `k6` Linux x64, và `-SeedFile phase2-benchmark\seeds\tn1-seed.sql` cho bộ kiểm thử TN1):

```powershell
.\phase2-benchmark\scripts\prepare-dataset.ps1 -BuildJars -DownloadK6 -SeedFile phase2-benchmark\seeds\tn1-seed.sql
```

### Bước 2 — Đẩy Dataset lên Kaggle
> **Bắt buộc dùng `-r tar` (hoặc `-r zip`)** vì mặc định `kaggle datasets create/version` bỏ qua (`skip`) các thư mục con như `bin/`, `jars/`, `scripts/`, `seed/`.

```powershell
# Tạo dataset lần đầu
kaggle datasets create -p phase2-benchmark/dataset -r tar

# Cập nhật phiên bản mới sau khi thêm scripts/*.js hoặc seed kiểm thử
kaggle datasets version -p phase2-benchmark/dataset -r tar -m "Update Phase 2 benchmark dataset"
```

### Bước 3 — Chạy từng vòng TN1 (1 vòng = 1 JAR) & Export về `phase2-benchmark/results/tn1/`

Mỗi lần chạy trên Kaggle tương ứng đúng **1 vòng** trong `TN1_ROUND_JARS` (ánh xạ 1-1 ngay tại Mục `0` của [`benchmark_runner.ipynb`](./kernel/benchmark_runner.ipynb)):

| `TN1_ROUND` | File JAR tương ứng | Ý nghĩa vòng thí nghiệm |
| :--- | :--- | :--- |
| `base` | `application-v0-base.jar` | Vòng 0: Base (chưa khóa, chưa sort, chưa retry) |
| `v1_lock` | `application-v1-lock.jar` | Vòng 1: `+2.1` Pessimistic Locking + `User → Cart` |
| `v2_order` | `application-v2-order.jar` | Vòng 2: `+2.2` Global Lock Ordering |
| `v3_retry` | `application-v3-retry.jar` | Vòng 3: `+2.3` Single-Layer Azure DB Retry |

```powershell
# Đẩy khung notebook mà chưa chạy ngay (tùy chọn thủ công)
kaggle kernels push -p phase2-benchmark/kernel --no-run

# Chạy 1 vòng trên Kaggle (tự gán TN1_ROUND/TN1_PROFILE), chờ xong và export 6 JSON phân tích về results/tn1/<round>/
.\phase2-benchmark\scripts\run-tn1-round.ps1 -Round base -Profile full -Push -Wait

# Hoặc chỉ export kết quả từ lượt chạy Kaggle gần nhất về phase2-benchmark/results/tn1/<round>/
.\phase2-benchmark\scripts\run-tn1-round.ps1 -Round base -ExportOnly

# Hoặc lọc & copy 6 JSON phân tích từ thư mục output đã tải sẵn về máy
.\phase2-benchmark\scripts\run-tn1-round.ps1 -Round base -SourceDir .\scratch\kaggle-out
```
