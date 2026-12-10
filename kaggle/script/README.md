# 📦 Cấu Trúc Kiểm Thử Tải ByteMe Trên Kaggle

Dự án đã được phân chia rõ ràng thành 2 thư mục:

```
kaggle/
├── dataset/             <--- Thư mục dùng để upload tạo Kaggle Dataset (không commit, tạo ở bước 0)
│   ├── application.jar  (Spring Boot Java 21 build artifact)
│   ├── schema.sql       (bản sao src/main/resources/db/schema.sql)
│   └── seed.sql         (bản sao src/main/resources/db/seed.sql)
│
└── script/              <--- Các kịch bản test & notebook
    ├── byteme_kaggle_benchmark.ipynb  (Notebook: cài MySQL/Java/k6, chạy server, chạy k6, vẽ biểu đồ)
    ├── k6-retry-workload.js           (Module Azure Retry Pattern & kịch bản retry của TV1 — T1.7/V5)
    ├── k6-mixed-load.js               (Kịch bản k6 mixed-load tích hợp TV1 + báo cáo tách 2xx/429/503 — T3.6/V1/V4/V5)
    ├── k6-report-template.md          (Khung báo cáo chuẩn hóa kết quả Phase 2 cho kaggle/results/phase2/)
    └── README.md                      (File hướng dẫn này)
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
  k6 run -e BASE_URL=http://localhost:8080 -e PROFILE=full -e WRITE_REPORT=true \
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

## 🚀 Hướng Dẫn Sử Dụng Nhanh

### 0. Chuẩn bị thư mục dataset
Các file trong `kaggle/dataset/` không được commit. Build jar từ code hiện tại rồi copy cùng schema/seed:

```sh
./mvnw -DskipTests package
mkdir -p kaggle/dataset
cp target/application.jar src/main/resources/db/schema.sql src/main/resources/db/seed.sql kaggle/dataset/
```

> **Lưu ý:** schema đã được rút gọn cho phase 1 (bỏ cột `version`, CHECK, cột generated,
> view `order_totals` và các index tối ưu). Nếu đã có dataset `byteme-dataset` từ trước,
> phải build lại jar và **upload lại cả ba file** `application.jar`, `schema.sql`, `seed.sql`
> (Kaggle: mở dataset ➔ **New Version**) để jar và schema cùng phiên bản; jar cũ vẫn ánh xạ cột `version` nên lỗi với schema mới.

### 1. Upload Dataset lên Kaggle
1. Vào [Kaggle Datasets](https://www.kaggle.com/datasets) ➔ Nhấn **New Dataset**.
2. Đặt tên Dataset: `byteme-dataset`.
3. Kéo thả toàn bộ các file trong thư mục `kaggle/dataset` (hoặc nén thư mục `kaggle/dataset` lại rồi kéo thả lên).
4. Nhấn **Create**.

### 2. Tạo Notebook và Chạy
1. Vào Kaggle Notebooks ➔ Nhấn **New Notebook** (hoặc chọn **File ➔ Upload Notebook** và chọn file `kaggle/script/byteme_kaggle_benchmark.ipynb`).
2. Ở cột **Notebook Settings** (bên phải):
   * **Accelerator**: Chọn **None** (CPU để có 4 vCPUs và 30 GB RAM).
   * **Internet**: Bật **ON** (bắt buộc).
3. Nhấn **+ Add Input** ở góc trên bên phải ➔ Chọn tab **Your Datasets** ➔ Add dataset `byteme-dataset` vừa tạo.
4. Bấm **Run All** để chạy toàn bộ quá trình kiểm thử tải và xem biểu đồ kết quả.
