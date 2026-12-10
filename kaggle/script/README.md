# 📦 Cấu Trúc Kiểm Thử Tải ByteMe Trên Kaggle CPU (Phase 2)

Dự án được tổ chức thành 2 thư mục cho kiểm thử Kaggle CPU (4 vCPU, 30 GB RAM):

```text
kaggle/
├── dataset/             <--- Thư mục upload tạo Kaggle Dataset (git-ignored, tạo bằng scripts/kaggle-deploy.ps1 -Build)
│   ├── application.jar        (byteme-backend, lắng nghe :8081)
│   ├── gatekeeper.jar         (byteme-gatekeeper, lắng nghe :8080, chỉ đọc public.pem)
│   ├── schema.sql             (bản sao src/main/resources/db/schema.sql)
│   ├── seed.sql               (bản sao src/main/resources/db/seed.sql)
│   ├── k6-mixed-load.js       (bản sao kaggle/script/k6-mixed-load.js)
│   ├── k6-retry-workload.js   (bản sao kaggle/script/k6-retry-workload.js)
│   └── bola-phase2-check.py   (bản sao scripts/bola-phase2-check.py — BOLA 72 tổ hợp + biên Gatekeeper)
│
└── script/              <--- Kịch bản k6 & notebook
    ├── byteme_kaggle_benchmark.ipynb  (Cài Java 21/MySQL/Redis/k6/ZAP, chạy 2 JAR :8080 -> :8081, k6 mixed + retry, BOLA 72 + ZAP, telemetry & biểu đồ)
    ├── k6-retry-workload.js           (Module Azure Retry Pattern & kịch bản retry của TV1 — T1.7/V5)
    ├── k6-mixed-load.js               (Kịch bản k6 mixed-load 8 scenarios + báo cáo tách 2xx/409/429/503 — T3.6/V1/V4/V5)
    ├── k6-report-template.md          (Khung báo cáo chuẩn hóa kết quả Phase 2 cho kaggle/results/phase2/)
    └── README.md                      (Tài liệu hướng dẫn này)
```

---

## ⚡ Chạy Kịch bản k6 Mixed-Load (Phase 2 — `T3.6`)

`k6-mixed-load.js` tích hợp trực tiếp các helper chuẩn Azure Retry trong `k6-retry-workload.js` và chạy đồng thời 8 kịch bản (`menu_read`, `menu_search`, `checkout_contention`, `idempotent_replay`, `auth_flood`, `non_retryable_4xx`, `employee_ops`, `admin_ops`), đồng thời tự động xuất báo cáo phân tách `2xx` / `409` / `429` / `503 AUTH_BUSY` & `SERVICE_OVERLOADED` / `5xx`, độ trễ `menu_read`, `ops` (`EMPLOYEE`/`ADMIN`) & `valid_requests` (`P50`/`P95`/`P99`) và `byteme_retry_amplification`.

- **Smoke test nhanh (~25s, local Docker Compose):**
  ```sh
  k6 run -e BASE_URL=http://localhost:8080 -e PROFILE=smoke -e WRITE_REPORT=true kaggle/script/k6-mixed-load.js
  ```
- **Chạy đầy đủ trên Kaggle CPU (50 → 200 → 500 VUs, đối chiếu Baseline Phase 1):**
  ```sh
  k6 run -e BASE_URL=http://127.0.0.1:8080 -e PROFILE=full -e WRITE_REPORT=true \
    -e REPORT_MD_PATH=k6-mixed-load-report.md \
    -e REPORT_JSON_PATH=k6-mixed-load-summary.json \
    kaggle/script/k6-mixed-load.js
  ```
- **Kiểm tra cú pháp ES module không cần k6:**
  ```sh
  node --input-type=module --check < kaggle/script/k6-mixed-load.js
  ```
- Xem mẫu báo cáo tổng hợp tại [`k6-report-template.md`](./k6-report-template.md).

---

## 🚀 Cách 1 (Khuyến nghị): Tự động hóa bằng Kaggle CLI (`scripts/kaggle-deploy.ps1`)

1. Điền `KAGGLE_API_TOKEN` thật vào file `.env` ở thư mục gốc (tạo token tại `https://www.kaggle.com/settings/api`). File `.env` đã bị `.gitignore` chặn, không bao giờ commit.
2. Chạy script PowerShell từ thư mục gốc dự án:
   - **Chỉ build & đóng gói 7 file vào `kaggle/dataset/`:**
     ```powershell
     powershell -NoProfile -ExecutionPolicy Bypass -File scripts\kaggle-deploy.ps1 -Build
     ```
   - **Build + đẩy dataset private (`byteme-dataset`) + chạy smoke test trên Kaggle CPU và tải kết quả về `.local/kaggle-output/`:**
     ```powershell
     powershell -NoProfile -ExecutionPolicy Bypass -File scripts\kaggle-deploy.ps1 -Build -UploadDataset -RunNotebook -Profile smoke
     ```
   - **Chạy full benchmark (`PROFILE=full`, 50 → 200 → 500 VUs) cho `T4.6`:**
     ```powershell
     powershell -NoProfile -ExecutionPolicy Bypass -File scripts\kaggle-deploy.ps1 -Build -UploadDataset -RunNotebook -Profile full
     ```

---

## 🖱️ Cách 2: Thao tác thủ công qua Kaggle Web UI

### 0. Đóng gói thư mục `kaggle/dataset/`
```sh
./mvnw -DskipTests package
./mvnw -f gatekeeper/pom.xml -DskipTests package
mkdir -p kaggle/dataset
cp target/application.jar gatekeeper/target/gatekeeper.jar \
   src/main/resources/db/schema.sql src/main/resources/db/seed.sql \
   kaggle/script/k6-mixed-load.js kaggle/script/k6-retry-workload.js \
   scripts/bola-phase2-check.py \
   kaggle/dataset/
```
> **Lưu ý:** Mỗi lần sửa mã nguồn hoặc `schema.sql`, phải build lại cả `application.jar` lẫn `gatekeeper.jar` và cập nhật **New Version** cho Dataset `byteme-dataset` để JAR và schema luôn đồng bộ.

### 1. Upload Dataset lên Kaggle
1. Vào [Kaggle Datasets](https://www.kaggle.com/datasets) ➔ Nhấn **New Dataset** (hoặc **New Version** nếu đã có `byteme-dataset`).
2. Đặt tên Dataset: `byteme-dataset`, upload đủ 7 file trong `kaggle/dataset/` (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`, `k6-mixed-load.js`, `k6-retry-workload.js`, `bola-phase2-check.py`).

### 2. Tạo Notebook và Chạy
1. Vào Kaggle Notebooks ➔ **File ➔ Import Notebook** và chọn `kaggle/script/byteme_kaggle_benchmark.ipynb`.
2. Ở cột **Notebook Settings** (bên phải):
   * **Accelerator**: **None** (CPU 4 vCPUs, 30 GB RAM).
   * **Internet**: **ON** (bắt buộc).
3. Nhấn **+ Add Input** ➔ **Your Datasets** ➔ chọn `byteme-dataset`.
4. Bấm **Run All** để khởi chạy `MySQL` + `Redis` + `application.jar (:8081)` + `gatekeeper.jar (:8080)`, chạy `k6-mixed-load.js`, thu thập telemetry và xuất biểu đồ `/kaggle/working/load_test_report.png`.
