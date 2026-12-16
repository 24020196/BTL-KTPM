# Benchmark & Thí nghiệm 

## 1. Cấu trúc Thư mục & Trạng thái Hiện tại

```text
phase2-benchmark/
├── README.md                        # Tài liệu tổng quan & hướng dẫn tái lập Kaggle (tài liệu này)
├── .env.example                     # Mẫu biến môi trường Kaggle CLI (không chứa token thật)
├── dataset/                         # Đóng gói đẩy lên Kaggle Datasets -> /kaggle/input/byteme-phase-2-benchmark-dataset/
│   ├── dataset-metadata.json        # Metadata Kaggle Dataset
│   ├── bin/                         # Binary k6 Linux x64 (staging bị .gitignore)
│   ├── jars/                        # application-*.jar & gatekeeper-*.jar theo từng vòng (staging bị .gitignore)
│   ├── seed/                        # Bản stage schema.sql & tn*-seed.sql (bị .gitignore)
│   └── scripts/
│       ├── common/                  # Thư viện dùng chung: k6_common.js, db.py, auth.py, telemetry.py, k6_runner.py
│       ├── tn1/                     # k6_tn1.js & runner_tn1.py (9 endpoint ghi, 5 bất biến SQL)
│       ├── tn2/                     # k6_tn2.js & runner_tn2.py (200 món, hit ratio, Com_*, pha tắt Redis)
│       ├── tn3/                     # k6_tn3.js & runner_tn3.py (bão auth, XFF giả, 0 permit leak)
│       └── tn4/                     # k6_tn4.js & runner_tn4.py (15 endpoint biên + mũi dò bypass :8081)
├── kernel/
│   ├── kernel-metadata.json         # Metadata Kaggle Code (CPU, enable_internet=true, is_private=true)
│   └── benchmark_runner.ipynb       # Notebook điều phối chung cho TN1..TN4 (1 vòng = 1 bộ JAR)
├── results/
│   ├── tn1/                         # nghiemthu.md + 4 vòng x 6 JSON (24/24)
│   ├── tn2/                         # nghiemthu.md + 3 vòng x 6 JSON (18/18)
│   ├── tn3/                         # nghiemthu.md + 4 vòng x 6 JSON (24/24)
│   └── tn4/                         # nghiemthu.md + 4 vòng x 6 JSON (24/24)
├── scripts/
│   ├── prepare-dataset.ps1          # Stage JARs, binary k6 và seed vào dataset/
│   ├── run-tn1-round.ps1            # Chạy/export từng vòng TN1 về results/tn1/<round>/
│   ├── run-tn2-round.ps1            # Chạy/export từng vòng TN2 về results/tn2/<round>/
│   ├── run-tn3-round.ps1            # Chạy/export từng vòng TN3 về results/tn3/<round>/
│   └── run-tn4-round.ps1            # Chạy/export từng vòng TN4 về results/tn4/<round>/
└── seeds/
    ├── tn1-seed.sql                 # Seed cô lập TN1 (55 customer chưa có giỏ, 3 món nóng 150 phần)
    ├── tn2-seed.sql                 # Seed cô lập TN2 (320 customer, 200 món / 4 danh mục)
    ├── tn3-seed.sql                 # Seed cô lập TN3 (pool login/đơn, tồn kho 50,000/món)
    └── tn4-seed.sql                 # Seed cô lập TN4 (78 users, 6 món 50,000/món)
```
## 2. Hướng dẫn Vận hành trên Kaggle 

- **Bước 1 — Stage artifact cục bộ** *(nhớ xóa sạch `__pycache__` trong `dataset/scripts/` trước khi đẩy)*:
  ```powershell
  .\phase2-benchmark\scripts\prepare-dataset.ps1 -DownloadK6 -SeedFile phase2-benchmark\seeds\tn4-seed.sql
  ```
- **Bước 2 — Đẩy Dataset lên Kaggle** *(bắt buộc cờ `-r tar` để giữ đủ thư mục con `bin/`, `jars/`, `scripts/`, `seed/`)*:
  ```powershell
  kaggle datasets version -p phase2-benchmark/dataset -r tar -m "Update Phase 2 benchmark dataset"
  ```
- **Bước 3 — Các lệnh chạy thủ công:**
  ```powershell
  # Ví dụ đẩy chạy & chờ export 6 JSON về results/tn4/v3_parity/ (tương tự cho run-tn1..3-round.ps1)
  .\phase2-benchmark\scripts\run-tn4-round.ps1 -Round v3_parity -Profile full -Push -Wait

  # Hoặc chỉ lọc & copy đúng 6 file JSON phân tích từ thư mục output tải về sẵn
  .\phase2-benchmark\scripts\run-tn2-round.ps1 -Round v2_cqrs -SourceDir .\scratch\kaggle-out
  ```
