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

## [LOG-TV2-004] Kết quả và nghiệm thu TN2

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `phase2-benchmark/results/tn2/{base,v1_cache,v2_cqrs}/` | `18` JSON của 3 vòng `full` trên Kaggle (`6` file/vòng). |
| `[NEW]` | `phase2-benchmark/results/tn2/nghiemthu.md` | Báo cáo nghiệm thu TN2: `W4.3` xong, `V2` chưa đạt (độ trễ `menu_read` và hit ratio `meta` ở `v2_cqrs`), phân tích nguyên nhân và hướng cải tiến. |
| `[MODIFY]` | `docs/ThiNghiem/tn2-cache-cqrs-spec.md` | Trạng thái "đã đo"; Mục 3 so giả thuyết với số đo thật. |

---

## [LOG-TV2-003] Nhánh/JAR TN2, notebook và script chạy vòng TN2

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[BRANCH]` | `tn2/v0-base` (`ecb996c`) | Từ `be5eb8a`: ánh xạ lỗi `exception.md`, mở `/actuator/metrics`, `0` thay đổi `service/` và `repository/` (chỉ local, không push). |
| `[BRANCH]` | `tn2/v1-cache` (`13fdab0`) | Mã `main` + `@Transactional(readOnly = true)` trên `MenuQueryService.getActiveFoods/getFoodById` (xấp xỉ vòng `+3.1`). |
| `[BRANCH]` | `tn2/v2-cqrs` (`55ca910`) | Mã `main` (`MenuQueryService` không `@Transactional`). |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Thêm `TN2` vào công tắc `BYTEME_EXPERIMENT_ID` (cùng TN1/TN3/TN4), `TN2_ROUND_JARS`, `OUTPUT_DIR` dùng chung, kiểm tra seed TN2, cache chỉ bật ở `v1_cache` và `v2_cqrs`. |
| `[NEW]` | `phase2-benchmark/scripts/run-tn2-round.ps1` | Đẩy notebook TN2 lên Kaggle, chờ, xuất `6` JSON về `phase2-benchmark/results/tn2/<round>/`. |

---

## [LOG-TV2-002] Bộ thu thập TN2 (cache + CQRS): spec, seed, k6, runner

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `phase2-benchmark/seeds/tn2-seed.sql` | Seed kiểm thử riêng cho TN2: `320` khách (mỗi VU một tài khoản), `28` món, tồn kho món nóng `200000`. |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn2/k6_tn2.js` | Kịch bản k6 một luồng cho cả 3 vòng; định nghĩa `menu_read` gộp list/category/detail; profile `full`, `smoke`, `redis`. |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn2/runner_tn2.py` | Runner TN2: setup, k6 + telemetry, hit/miss `byteme.menu.cache`, MySQL status delta, kiểm tra SQL sống, `read_after_write_probe`, pha tắt/bật Redis. |
| `[MODIFY]` | `docs/ThiNghiem/tn2-cache-cqrs-spec.md` | Đồng bộ mã lỗi theo `exception.md`, đổi kết quả thành giả thuyết, cập nhật mô tả luồng tải và dữ liệu. |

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
