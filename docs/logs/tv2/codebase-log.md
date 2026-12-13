# Codebase Log (Delta) — TV2 (Dự án ByteMe / KTPM)

> [← Codebase Log tổng (FROZEN)](../codebase-log.md) | [Changelog TV2](./changelog.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận **thay đổi dạng delta** (`[NEW]`, `[MODIFY]`, `[DELETE]`) đối với file, class, method, endpoint, migration/schema, test, script hoặc tài liệu do **TV2** thực hiện **sau mốc đóng băng nền** [`docs/logs/codebase-log.md`](../codebase-log.md).

Khi chốt giai đoạn trên nhánh chính (`main`) theo lệnh tường minh của người dùng, nội dung delta này sẽ được hợp nhất vào [`docs/logs/codebase-log.md`](../codebase-log.md) và đặt lại rỗng cho chu kỳ mới.

## Quy ước Ghi Delta

Mỗi đợt thay đổi dùng tiêu đề `## [LOG-TV2-xxx] <Tóm tắt ngắn>` kèm bảng:

```markdown
| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `path/to/File.java` | Mô tả class, method, endpoint, migration hoặc test mới |
```

---

## [LOG-TV2-001] Thí nghiệm index trên Kaggle (chuyển từ `LOG-024` / PR #57)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `kaggle/index/setup_mysql.sh` | Cài MySQL `8.4.10` bản chính thức trên Kaggle, kiểm tra SHA-256. |
| `[NEW]` | `kaggle/index/data.sql` | Sinh dữ liệu mẫu riêng cỡ `10.000` / `100.000` / `1.000.000` đơn (không dùng `seed.sql`). |
| `[NEW]` | `kaggle/index/run_index.py` | Đo truy vấn Phase 1 trên schema `be5eb8a`, áp dụng `02_p2_menu_query_indexes.sql`, đo lại và đối chiếu kết quả theo ngưỡng đặt trước. |
| `[NEW]` | `kaggle/index/index_experiment.ipynb` | Notebook điều phối chạy thí nghiệm index trên Kaggle CPU. |
| `[NEW]` | `kaggle/index/README.md` | Tài liệu mô tả phương pháp đo, kịch bản và kết quả thí nghiệm index. |
| `[NEW]` | `kaggle/index/results/run1/{plans.txt,results.json,results.md}` | Kết quả lượt đo Kaggle CPU độc lập lần 1 (commit `950fa21`). |
| `[NEW]` | `kaggle/index/results/run2/{plans.txt,results.json,results.md}` | Kết quả lượt đo Kaggle CPU độc lập lần 2 (commit `a59b4c3`). |
| `[MODIFY]` | `docs/phase2-explain.md` | Bổ sung ghi chú trỏ sang kết quả thí nghiệm index mới tại `kaggle/index/`. |
