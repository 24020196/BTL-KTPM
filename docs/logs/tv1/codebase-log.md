# Codebase Log (Delta) — TV1 (Dự án ByteMe / KTPM)

> [← Codebase Log tổng (FROZEN)](../codebase-log.md) | [Changelog TV1](./changelog.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận **thay đổi dạng delta** (`[NEW]`, `[MODIFY]`, `[DELETE]`) đối với file, class, method, endpoint, migration/schema, test, script hoặc tài liệu do **TV1** thực hiện **sau mốc đóng băng nền** [`docs/logs/codebase-log.md`](../codebase-log.md).

Khi chốt giai đoạn trên nhánh chính (`main`) theo lệnh tường minh của người dùng, nội dung delta này sẽ được hợp nhất vào [`docs/logs/codebase-log.md`](../codebase-log.md) và đặt lại rỗng cho chu kỳ mới.

## Quy ước Ghi Delta

Mỗi đợt thay đổi dùng tiêu đề `## [LOG-TV1-xxx] <Tóm tắt ngắn>` kèm bảng:

```markdown
| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `path/to/File.java` | Mô tả class, method, endpoint, migration hoặc test mới |
```

---

## [LOG-TV1-035] Báo cáo nghiệm thu TN2 Nhóm 2 (`nghiemthu.md`) & đồng bộ spec TN2

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `phase2-benchmark/results/tn2/nghiemthu.md` | Báo cáo nghiệm thu TN2 đợt đo Nhóm 2 (`PASS 6/6` tiêu chí `V2`): kiểm toán `18/18` JSON (`dropped_iterations == 0`, `backend_biz / k6 == 1.0000` trên `192,586` reqs), bảng tiến hóa `Base → +3.1 → +3.2` (`Com_commit -90.3%`, `hikari acquire -81.3%` / chờ `-97.6%`, `peak_pending = 0`, `menu_read p95 = 496.88 ms / p99 = 695.82 ms`, `meta` hit `95.98% / 96.30%`), chẩn đoán 4 phát hiện cốt lõi, độ trễ đuôi `8/8` endpoint và đối chiếu tiêu chí `W4.3` / `V2`. |
| `[MODIFY]` | `docs/ThiNghiem/tn2-cache-cqrs-spec.md` | Cập nhật banner trạng thái sang đã đo & nghiệm thu Nhóm 2 (`PASS 6/6` tiêu chí `V2`) và thay bảng Mục `3` bằng số liệu thực đo đợt Nhóm 2 mới nhất. |

## [LOG-TV1-034] Notebook tạm chạy 3 vòng TN2 trên Kaggle Draft (`tn2_manual_3rounds.temp.ipynb`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW (gitignored)]` | `phase2-benchmark/kernel/tn2_manual_3rounds.temp.ipynb` | Notebook tạm (`61,533` bytes, `nbformat 4.5`, nhân bản từ `benchmark_runner.ipynb`) tự động chạy 3 vòng TN2 (`base -> v1_cache -> v2_cqrs`, kịch bản Nhóm 2 `200` món) kèm `_ensure_redis_running()` và nén `/kaggle/working/tn2_zips/tn2_<round>.zip` + `/kaggle/working/tn2_all_3_rounds.zip`. |

## [LOG-TV1-033] Cải tiến kịch bản TN2 theo Nhóm 2 (`200` món, bỏ `menu_search`, `3` nhánh/JAR với `v0-base` có khóa TV1)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `phase2-benchmark/seeds/tn2-seed.sql` | Mở rộng từ `28` lên `200` món (`50` món/danh mục × `4` danh mục), giữ `1..3` tồn kho `200000`, `4` (`100000`), nâng/đặt `5..200` tồn kho `50000`. |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn2/k6_tn2.js` | Bỏ `menu_search`/`SEARCH_SLOTS`/`SEARCH_KEYWORDS` (còn `8` nhóm endpoint), `97.9%` `menu_read` (`DETAIL_FOODS=[1,2,3]`), `2.0%` `orderCycle` (`ORDER_SLOTS=20`) rải đều `199` `ORDERABLE_FOOD_IDS`, thêm `${PROFILE}` vào tên món phụ ở `adminCycle`. |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn2/runner_tn2.py` | Thêm `TN2_SEEDED_FOOD_IDS` (`200`) & `TN2_ORDERABLE_FOOD_IDS` (`199`), mở rộng `check_db_integrity` kiểm tra bảo toàn tồn kho cả `199` món, cập nhật `flow_mix` (`menu_read_slots`, `order_slots=20`, bỏ `search_slots`). |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Cập nhật `expected_foods = 200` cho `TN2` trong cell `code-2-3-health-parity`. |
| `[MODIFY]` | `docs/ThiNghiem/tn2-cache-cqrs-spec.md` | Đồng bộ mô tả kịch bản Nhóm 2 (`9/9` endpoint bị tác động `3.1`–`3.2`, bỏ `menu_search`, `200` món, `v0-base` có khóa TV1) và ghi rõ trạng thái chờ chạy Giai đoạn B trên Kaggle. |
| `[BRANCH]` | `tn2/v0-base` (`e96ea04`), `tn2/v1-cache` (`ebfb185`), `tn2/v2-cqrs` (`d049f42`) | 3 nhánh local cô lập qua `git worktree` (đã gỡ worktree, không push): `v0-base` từ `tn1/v2-order` (có khóa TV1), `v2-cqrs` từ `6766604`, `v1-cache` thêm `@Transactional(readOnly = true)` trên `MenuQueryService`. |
| `[NEW]` *(gitignored)* | `phase2-benchmark/dataset/jars/tn2/application-v{0-base,1-cache,2-cqrs}.jar` | 3 JAR đóng gói cho TN2 Nhóm 2 (SHA-256: `95E7962B...`, `200D3584...`, `A4CB84BA...`); `dataset/seed/{schema.sql,tn2-seed.sql}` đã stage qua `prepare-dataset.ps1`. |

## [LOG-TV1-032] Notebook tạm chạy 4 vòng TN4 trên Kaggle Draft & quy tắc ignore `*.temp.ipynb`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `.gitignore` | Thêm pattern `*.temp.ipynb` dưới nhóm Phase 2 Kaggle benchmark để bỏ qua notebook tạm chạy thủ công. |
| `[NEW (gitignored)]` | `phase2-benchmark/kernel/tn4_manual_4rounds.temp.ipynb` | Notebook tạm (`nbformat 4.5`, nhân bản từ `benchmark_runner.ipynb` không sửa bản gốc) tự động chạy 4 vòng TN4 (`base -> v1_gateway -> v2_filters -> v3_parity`) và nén `/kaggle/working/tn4_zips/tn4_<round>.zip` + `/kaggle/working/tn4_all_4_rounds.zip`. |

## [LOG-TV1-031] Nghiệm thu kết quả TN1 (`phase2-benchmark/results/tn1/nghiemthu.md`) & chốt `DONE` `W4.1` / `V1`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `phase2-benchmark/results/tn1/nghiemthu.md` | Báo cáo nghiệm thu TN1 (`PASS` cho `W4.1` & `V1`): kiểm toán `24/24` JSON (`dropped_iterations == 0`, `backend_biz / k6 == 1.0000`), bảng đối chiếu 4 vòng (`5/5` bất biến SQL, `(HTTP, code)`, `db_delta`, `retry_delta`), phân tích chuỗi thời gian `telemetry_samples.json` và độ trễ đuôi `p95`/`p99`/`p99.9` cho `9/9` endpoint. |
| `[MODIFY]` | `docs/logs/workload-checklist.md` | Chốt `- [x]` `DONE` + `Evidence` chỉ trên 2 dòng `W4.1` và `V1` (`Owner: TV1`), giữ nguyên 2 bảng `Progress Summary` và dòng của thành viên khác. |

## [LOG-TV1-026] Chạy thu thập 4 vòng `full` TN1 trên Kaggle & xuất `24` JSON kết quả

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Bổ sung `_resolve_dataset_dir()`, `JARS_DIR` tại `/tmp/byteme-p2-jars`, `_stage_local_jar()` và biến `HOME`/`TMPDIR` cho tiến trình Java SUT trên Kaggle. |
| `[NEW]` | `phase2-benchmark/results/tn1/{base,v1_lock,v2_order,v3_retry}/*.json` | `24` file JSON kết quả thực đo 4 vòng `full` (`run_result.json`, `http_metrics.json`, `baseline_state.json`, `post_state.json`, `telemetry_samples.json`, `env_readiness.json` cho mỗi vòng). |

## [LOG-TV1-029] Đưa `k6-create` & `k6-testing-verify` vào `.agents/skills/` và gắn link trực tiếp trên `workload-checklist.md`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `.agents/skills/k6-create/SKILL.md` | Sao chép Workspace Skill `k6-create` (131 dòng) vào repo để `TV2`–`TV4` dùng chung cho `W4.2`, `W4.4`, `W4.6`. |
| `[NEW]` | `.agents/skills/k6-testing-verify/SKILL.md` | Sao chép Workspace Skill `k6-testing-verify` (177 dòng) vào repo để `TV1`–`TV4` dùng chung cho `V1`–`V4`. |
| `[MODIFY]` | `docs/logs/workload-checklist.md` | Thay ghi chú tùy chọn bằng liên kết tương đối trực tiếp tới `.agents/skills/{k6-create,k6-testing-verify}/SKILL.md` trên bảng gọi nhanh, `W4.2`/`W4.4`/`W4.6` và `V1`–`V4`. |

## [LOG-TV1-028] Bổ sung liên kết Skill cho từng phần việc Tuần 4 (`W4.1`–`W4.7`, `V1`–`V5`) trong `workload-checklist.md`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/logs/workload-checklist.md` | Thêm bảng "Hướng dẫn gọi nhanh cho AI Agent từng TV" (`TV1`–`TV4`, `All`) và dòng `- **Skill & Đầu vào:**` cho đủ 12 mục `W4.1`–`W4.7`, `V1`–`V5` trỏ tới `.agents/skills/phase2-benchmark-playbook/SKILL.md`, `AGENTS.md`, đặc tả `docs/ThiNghiem/*` và `phase2-benchmark/*`. |

## [LOG-TV1-027] Tạo Workspace Skill `phase2-benchmark-playbook` & cập nhật kế hoạch Tuần 4 (`workload-checklist.md`) cho TV1–TV4

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `.agents/skills/phase2-benchmark-playbook/SKILL.md` | Workspace Skill (`name: phase2-benchmark-playbook`, 89 dòng) đúc kết quy trình 6 bước chuẩn cho `TN1`–`TN4`: tái sử dụng `scripts/common/`, thu thập số liệu thuần không `thresholds`, seed riêng, `git worktree` dựng nhánh `1 vòng = 1 JAR`, đẩy Kaggle `-r tar` + export `6` JSON và 7 pitfalls thực tế từ TV1. |
| `[MODIFY]` | `docs/logs/workload-checklist.md` | Cập nhật Giai đoạn 4 — Tuần 4 thành 12 mục (`W4.1` TV1 `IN_PROGRESS`, `W4.2`–`W4.3` TV2, `W4.4`–`W4.5` TV3, `W4.6`–`W4.7` TV4 + ZAP/BOLA, và `V1`–`V5` cổng nghiệm thu/Consolidation); đồng bộ 2 bảng `Progress Summary` (`27 / 39`, `69%`). |

## [LOG-TV1-025] Chạy TN1 theo từng vòng (1 vòng = 1 JAR) & script export kết quả về `phase2-benchmark/results/tn1/`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Thêm `TN1_ROUND_JARS` ánh xạ 1-1 `base..v3_retry` → `application-v0-base..v3-retry.jar`, mặc định `TN1_PROFILE="full"`, tách `KEYS_DIR`/`BIN_DIR`/`LOGS_DIR` sang `/tmp/byteme-p2-*`, ghi `env_readiness.json` vào `TN1_OUTPUT_DIR`, gọi `stop_sut()` và kiểm tra 6 file JSON phân tích ở Mục `4`. |
| `[NEW]` | `phase2-benchmark/scripts/run-tn1-round.ps1` | Script PowerShell điều phối vòng TN1 (`-Round`, `-Profile`, `-Push`, `-Wait`, `-ExportOnly`, `-SourceDir`, `-ResultsRoot`), đối chiếu khớp `round` và export đúng 6 file JSON phân tích về `phase2-benchmark/results/tn1/<round>/`. |
| `[NEW]` | `phase2-benchmark/results/tn1/.gitkeep` | Khởi tạo thư mục lưu kết quả số liệu phân tích từng vòng TN1. |
| `[MODIFY]` | `phase2-benchmark/README.md` | Cập nhật cây thư mục, bảng ánh xạ 1 vòng = 1 JAR và ví dụ chạy/export `run-tn1-round.ps1`. |

## [LOG-TV1-024] Gỡ kịch bản tiêm lỗi lock-timeout (`v2_timeout`/`v3_timeout`) khỏi bộ TN1

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py` | Thu hẹp `ROUND_CHOICES` còn 4 vòng chuẩn `("base", "v1_lock", "v2_order", "v3_retry")`. |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Bỏ câu hướng dẫn hạ `INNODB_LOCK_WAIT_TIMEOUT` xuống `1–2s` ở `sec-0-config` và bỏ `v2_timeout \| v3_timeout` ở comment `code-3-1-run-tn1` (giữ `INNODB_LOCK_WAIT_TIMEOUT=50` và `common/db.py`). |
| `[MODIFY]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Bỏ mô tả lượt tiêm lỗi phụ `Vòng 2 vs Vòng 3` (`innodb_lock_wait_timeout = 1–2s`) ở Mục `1.2` và cụm ngưỡng `1–2s` ở Mục `2`. |
| `[MODIFY]` | `docs/ThiNghiem/note.md` | Cập nhật Mục `4.2` chốt phạm vi không thực hiện kịch bản tiêm lỗi lock-timeout (`v2_timeout`/`v3_timeout`, `--lock-wait-timeout`). |
| `[MODIFY]` | `docs/ThiNghiem/phase2-benchmark-metrics-report.md` | Bỏ cụm kết hợp giảm `innodb_lock_wait_timeout` trong bài test tiêm lỗi ở Mục `2.3`. |

## [LOG-TV1-023] Tạo 4 nhánh code (`tn1/v0-base`, `tn1/v1-lock`, `tn1/v2-order`, `tn1/v3-retry`) & build 4 file JAR cho thí nghiệm TN1

| Thao tác | Đường dẫn / Ref | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[BRANCH]` | `tn1/v0-base` (`55dcbf1`) | Từ `phase1-baseline` (`be5eb8a`), bỏ file không liên quan (`kaggle/`, `docs/`, `scripts/`, Docker/README), thêm `ErrorCodes.java` + `GlobalErrors.java` (`exception.md`) + `GlobalErrorsTest.java`, mở `/actuator/metrics/**` (`ADMIN`) và bật `server.tomcat.mbeanregistry.enabled` (`0` sửa `service/`/`repository/`). |
| `[BRANCH]` | `tn1/v1-lock` (`0dc2432`) | Từ `tn1/v0-base`, thêm `@Lock(PESSIMISTIC_WRITE)` trên `UserRepository`, `CartRepository`, `FoodRepository`, `OrderRepository` + `CartService` (`User → Cart`), `FoodService`, `OrderService` (chưa sort `foodId`, chưa retry), cập nhật mock ở `FoodServiceTest` & `OrderServiceTest`. |
| `[BRANCH]` | `tn1/v2-order` (`e96ea04`) | Từ `tn1/v1-lock`, chuẩn hóa thứ tự khóa `foodId` tăng dần ở `OrderService.create` & `OrderService.moveTo` (`CANCELLED`) và cập nhật 2 test tương ứng trong `OrderServiceTest`. |
| `[BRANCH]` | `tn1/v3-retry` (`5ff70da`) | Từ `lam` (`d1b8e7d` + thay đổi backend/config/test trên working tree), bỏ file không liên quan (`kaggle/`, `docs/`, `scripts/`, `zap/`, Docker/README/root docs, code `gatekeeper/` trừ `gatekeeper/src/main/resources/application.yml` cho `RetryPolicyTest`). |
| `[NEW]` *(gitignored)* | `phase2-benchmark/dataset/jars/application-v0-base.jar` | JAR đóng gói từ `tn1/v0-base` (`66,984,486` bytes, SHA-256 `6DD7EBA06D5D6130...`). |
| `[NEW]` *(gitignored)* | `phase2-benchmark/dataset/jars/application-v1-lock.jar` | JAR đóng gói từ `tn1/v1-lock` (`66,985,229` bytes, SHA-256 `64A3DBB7D7301007...`). |
| `[NEW]` *(gitignored)* | `phase2-benchmark/dataset/jars/application-v2-order.jar` | JAR đóng gói từ `tn1/v2-order` (`66,985,435` bytes, SHA-256 `4C724BCF01CD9933...`). |
| `[NEW]` *(gitignored)* | `phase2-benchmark/dataset/jars/application-v3-retry.jar` | JAR đóng gói từ `tn1/v3-retry` (`76,368,195` bytes, SHA-256 `4BA4D412223A9A7D...`). |

## [LOG-TV1-021] Tách thư viện dùng chung `scripts/common/` cho `TN1..TN4`, tái sử dụng reset DB/Redis với Notebook & gọn Telemetry/k6

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `phase2-benchmark/dataset/scripts/common/__init__.py` | Package marker cho thư viện benchmark Phase 2 dùng chung (`common.*`). |
| `[NEW]` | `phase2-benchmark/dataset/scripts/common/k6_common.js` | Module ES dùng chung cho `k6`: `loadTokens`, `SUMMARY_TREND_STATS`, `createCollector` (quản lý `EP_METRICS`, `ERROR_COUNTERS`, `tx_*`, `ENDPOINT_DEFS`, `api.call`, `api.batch`, `api.initCounters`, `api.inc`, `api.buildSummary`). |
| `[NEW]` | `phase2-benchmark/dataset/scripts/common/db.py` | Tách `connect_app_db`, `connect_root_socket`, `execute_sql_file`, `reset_db_and_redis`, `capture_db_snapshot`, `compute_db_delta` làm nguồn chân lý duy nhất cho cả Notebook và `runner_*.py`. |
| `[NEW]` | `phase2-benchmark/dataset/scripts/common/auth.py` | `login_single`, `authenticate_accounts` đăng nhập theo `accounts_spec` và xuất file token tạm quyền `0600`. |
| `[NEW]` | `phase2-benchmark/dataset/scripts/common/telemetry.py` | `CORE_ACTUATOR_METRICS`, `fetch_actuator_snapshot`, `compute_actuator_delta`, `TelemetrySampler` (poll Actuator + ghi log OS thô `os_vmstat.log`/`os_pidstat.log`, không regex parse `vmstat`, trả `os_logs`). |
| `[NEW]` | `phase2-benchmark/dataset/scripts/common/k6_runner.py` | `load_runtime_config`, `resolve_round_output_dir`, `build_base_arg_parser`, `run_k6`, `build_run_result` dùng chung cho `TN1..TN4`. |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js` | Rút gọn `444 -> 249` dòng; import `../common/k6_common.js`, chỉ giữ `FOOD_METADATA`, `ERROR_MAP`, `ENDPOINT_DEFS`, cấu hình `Average-Load`/`smoke` và luồng VU gọi `api.call`/`api.batch`. |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py` | Rút gọn `644 -> 269` dòng; thêm `scripts/` vào `sys.path`, import `common.{auth,db,telemetry,k6_runner}`, chỉ giữ `TN1_ACCOUNTS`, `RETRY_METRIC_NAMES`, 5 kiểm tra SQL sống `check_db_integrity` và `main()`. |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Refactor cell `code-2-1-reset-db` (`+29/-70` dòng) gọi `common.db.{reset_db_and_redis, capture_db_snapshot}` thay vì lặp code reset DB/Redis/`INNODB_METRICS`, đồng bộ mô tả `sec-3-orchestration`; giữ nguyên các cell còn lại. |
| `[MODIFY]` | `phase2-benchmark/README.md` | Cập nhật cây thư mục và mô tả cho `dataset/scripts/common/`, `dataset/scripts/tn1/` và `benchmark_runner.ipynb` (Mục 2 tái sử dụng `common/db.py`). |

## [LOG-TV1-020] Chuyển bộ TN1 sang thu thập số liệu thuần (bỏ `thresholds`/`PASS-FAIL`, thêm `EP_METRICS` sửa `count`, rút gọn 5 kiểm tra SQL sống & xuất `run_result.json`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js` | Bỏ `buildThresholds()`, `options.thresholds`, `collectFailedThresholds()`, `passed`, `overall_failed_thresholds`, `failed_thresholds`; thêm động `EP_METRICS` (`Trend` + `Rate`) cho 9/9 endpoint (tính đúng `count = checkPasses + checkFails`) và xuất số liệu thô ra `http_metrics.json`. |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py` | Bỏ `evaluate_final_acceptance` & mọi phán quyết `PASS`/`FAIL`; đổi `verify_db_invariants` thành `check_db_integrity` (5 kiểm tra SQL sống), thêm `build_run_result` xuất `run_result.json` + `http_metrics.json`, trả exit `0` khi thu thập hoàn tất (`k6_returncode == 0` và đọc được `http_metrics.json`). |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Giữ nguyên Mục `0–2`; rút gọn Mục `4` (`sec-4-telemetry`, `code-4-1-report-tn1`) chỉ kiểm tra tồn tại `run_result.json` / các artifact thô và in tóm tắt không chấm `PASS`/`FAIL`, đồng bộ `sec-3-orchestration` (`5 kiểm tra SQL sống`). |
| `[MODIFY]` | `phase2-benchmark/README.md` | Đồng bộ tên file xuất (`run_result.json`, `http_metrics.json`) và mô tả vai trò thu thập số liệu thuần + 5 kiểm tra SQL sống. |

## [LOG-TV1-018] Refactor rút gọn `k6_tn1.js` & `runner_tn1.py` (`ERROR_MAP`, `callApi`, env-fallback CLI, bỏ `build_round_diagnosis`, delta `byteme.retry.*`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js` | Sinh `ERROR_COUNTERS` & `by_error_code` động từ `ERROR_MAP`, thay thế các khối lặp bằng `callApi`/`batchApi`, bỏ `group(...)` và rút gọn `stdout`; giữ nguyên 9/9 endpoint, `http.url`, `expectedStatuses`, `thresholds` V3, `http_acceptance.json` và exit code `99`. |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py` | Import trực tiếp `pymysql`/`redis`/`requests`, rút gọn còn 6 cờ CLI + `load_runtime_config()` đọc `os.getenv(...)`, bỏ `build_round_diagnosis`, và bổ sung `compute_actuator_delta(pre, post)` xuất `retry_delta` (`byteme.retry.*`) + `http_server_requests_delta` theo hiệu số `post - pre`. |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Giữ nguyên Mục `0–2`; cập nhật `code-3-1-run-tn1` truyền 6 cờ CLI + biến môi trường `env`, và bỏ `round_diagnosis` trong `sec-4-telemetry` / `code-4-1-report-tn1`. |
| `[MODIFY]` | `phase2-benchmark/README.md` | Cập nhật ghi chú 6 cờ CLI + env fallback và thông số `retry_delta` (`post - pre`). |

## [LOG-TV1-017] Tạo bộ kiểm thử k6 & trình điều phối hộp trắng cho TN1 (Average-Load 55 VUs, 9/9 endpoint)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js` | Kịch bản `k6` Average-Load 3 chặng (`0→55→55→0 VUs`, `3m`) + `smoke` (`5 VUs`, `25s`), phủ 9/9 endpoint trong 1 luồng thống nhất, chuẩn hóa ``http.url`...` ``, tag `{ endpoint }`, tách Counter chuẩn `/k6-create` + `(status, body.code)` RFC 9110, `thresholds` V3 và `handleSummary` xuất `http_acceptance.json`. |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py` | Orchestrator Python 3 pha: reset DB/Redis + nạp 58 JWT (`.tokens.tmp.json` `0600`), chạy `k6` + `TelemetrySampler` (`Actuator` 1s, `vmstat`, `pidstat`), kiểm chứng 6 bất biến SQL/Runtime + `INNODB_METRICS` delta + `round_diagnosis`, xuất `final_acceptance.json` và trả exit `0`/`1`. |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Giữ nguyên Mục `0–2`; cập nhật Mục `3–4` bổ sung `code-3-1-run-tn1` (gọi CLI `runner_tn1.py`) và `code-4-1-report-tn1` (đọc & tóm tắt `final_acceptance.json` / `http_acceptance.json`). |
| `[MODIFY]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Đồng bộ mô tả mô hình tải Mục `1.2` sang `Average-Load` hình thang 3 chặng `0 → 55 → 55 → 0 VUs` (`3m`) + `smoke` (`5 VUs`, `25s`). |
| `[MODIFY]` | `docs/ThiNghiem/note.md` | Bổ sung Mục `4` ghi nhận quyết định cho TN1 (`Average-Load 55 VUs` và tạm hoãn cờ `--lock-wait-timeout` cho pha sau). |
| `[MODIFY]` | `phase2-benchmark/README.md` | Cập nhật cây thư mục `dataset/scripts/tn1/`, trạng thái hoàn thiện Mục `0–4` cho TN1 và ví dụ chạy CLI `runner_tn1.py`. |

## [LOG-TV1-016] Chuẩn bị tiền điều kiện trước khi tạo bài test TN1 (Tomcat metric, đồng bộ đặc tả RFC 9110, SQL seed riêng và cell hạ tầng Kaggle)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `src/main/resources/application.yml` | Bật `server.tomcat.mbeanregistry.enabled: ${SERVER_TOMCAT_MBEANREGISTRY_ENABLED:true}` để Actuator xuất `tomcat.threads.busy`. |
| `[MODIFY]` | `src/test/java/org/example/AuthResilienceTest.java` | Bổ sung test `actuatorExposesTomcatAndHikariMetricsForBenchmark()` xác minh `/actuator/metrics/tomcat.threads.busy` và `hikaricp.connections.active` trả `200` cho `ADMIN` trên Tomcat thật. |
| `[MODIFY]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Đồng bộ quy ước cặp `(HTTP Status, JSON code)` theo RFC 9110 (`LOG-TV1-015`), pool `55` customer chưa có giỏ, cấu hình `AUTH_LOGIN_IP_LIMIT`/`SERVER_TOMCAT_MBEANREGISTRY_ENABLED`, và trỏ tới `phase2-benchmark/seeds/tn1-seed.sql` + `docs/ThiNghiem/exception.md`. |
| `[NEW]` | `phase2-benchmark/seeds/tn1-seed.sql` | Script SQL seed kiểm thử tách riêng idempotent cho TN1 (`58` users `ACTIVE` gồm `55 CUSTOMER`, `4` categories, `6` foods `[1,2,3]=150`, `4=100 ACTIVE`, `[5,6]=200`; `0` carts/orders). |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Triển khai `7` code cell thực thi thuộc Mục `0–2` (`CONFIG`, cài Java 21 / MySQL `8.4.10` / Redis 7 / `sysstat` / khóa RSA, `reset_database_and_redis`, `start_sut`/`stop_sut` hỗ trợ `direct`/`gatekeeper`, Healthcheck Parity & ghi `env_readiness.json`). |
| `[MODIFY]` | `phase2-benchmark/README.md` | Cập nhật cây thư mục, phạm vi đã hoàn thiện (`seeds/tn1-seed.sql`, Mục `0–2` notebook) và lệnh mẫu `-SeedFile phase2-benchmark\seeds\tn1-seed.sql`. |

## [LOG-TV1-015] Bổ sung phân loại exception DB Transient & Quá tải Pool (chuẩn RFC 9110 + JSON code tách nguyên nhân) và hướng dẫn cập nhật Phase 1

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `src/main/java/org/example/shared/api/ErrorCodes.java` | Bổ sung 6 mã lỗi tách nguyên nhân gốc: `CONFLICT`, `DB_DEADLOCK` (`409`), `DB_LOCK_TIMEOUT`, `DB_QUERY_TIMEOUT`, `DB_POOL_EXHAUSTED`, `DB_TRANSIENT_FAILURE` (`503`). |
| `[MODIFY]` | `src/main/java/org/example/common/GlobalErrors.java` | Chuẩn hóa `integrity` dùng `ErrorCodes.CONFLICT`; gộp `databaseTransientOrOverload` và kiểm tra `classifyDbError` (duyệt cause chain ≤ 10 tầng) ngay trong `internal` để bắt cả ngoại lệ bọc (`AccountPersistenceException`, `JpaSystemException`), trả `409` / `503` (`Retry-After: 1`, `no-store`) theo đúng nguyên nhân gốc. |
| `[MODIFY]` | `src/main/java/org/example/platform/resilience/TransientRetryExecutor.java` | Bổ sung `jakarta.persistence.QueryTimeoutException` vào `isTransient(...)` đồng bộ với `GlobalErrors`. |
| `[NEW]` | `src/test/java/org/example/GlobalErrorsTest.java` | 7 bài test MockMvc kiểm chứng toàn bộ ma trận ánh xạ trực tiếp, bọc cause chain (`1213`, `1205`, HikariCP `SQLTransientConnectionException` qua `AccountPersistenceException`) và đối chứng `500 INTERNAL_ERROR`. |
| `[MODIFY]` | `src/test/java/org/example/Phase2ContractsTest.java` | Bổ sung assertion cho 6 hằng số mới trong `ErrorCodes`. |
| `[MODIFY]` | `src/test/java/org/example/RetryPolicyTest.java` | Kiểm chứng `jakarta.persistence.QueryTimeoutException` trong `isTransient` và thêm test MockMvc `orderControllerMapsExhaustedDeadlockTimeoutAndTransientErrorsByRootCause`. |
| `[MODIFY]` | `docs/ThiNghiem/phase2-benchmark-metrics-report.md` | Đồng bộ ghi chú `GlobalErrors` & danh sách JSON `code` cần tách trong `k6` tại Mục `2.3` và Điểm nóng `4`, kèm link sang `docs/ThiNghiem/exception.md`. |
| `[NEW]` | `docs/ThiNghiem/exception.md` | Hướng dẫn từng bước cập nhật `ErrorCodes` + `GlobalErrors` + `GlobalErrorsTest` trên nhánh Phase 1 (`be5eb8a`) mà không sửa tầng service/repository, kèm lệnh verify & mẫu phân loại `k6`. |

## [LOG-TV1-014] Tách `phase2-benchmark/` ra khỏi `kaggle/` lên thư mục gốc

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MOVE]` | `kaggle/phase2-benchmark/` → `phase2-benchmark/` | Di chuyển toàn bộ 10 file cấu trúc/metadata (`dataset/`, `kernel/`, `scripts/`, `.env.example`, `README.md`) lên cấp gốc repo. |
| `[MODIFY]` | `.gitignore` | Cập nhật 7 dòng rule từ `kaggle/phase2-benchmark/...` sang `phase2-benchmark/.env` và `phase2-benchmark/dataset/{bin,jars,seed}/*`. |
| `[MODIFY]` | `phase2-benchmark/scripts/prepare-dataset.ps1` | Sửa `$repoRoot` sang `Join-Path $phase2Dir ".."` và cập nhật đường dẫn lệnh Kaggle CLI `phase2-benchmark/...`. |
| `[MODIFY]` | `phase2-benchmark/README.md` | Cập nhật cây thư mục, các link tương đối `../docs/`, `../compose.yaml`, `../src/`, tham chiếu văn bản `kaggle/index/setup_mysql.sh` và lệnh chạy. |
| `[MODIFY]` | `docs/ThiNghiem/note.md` | Cập nhật liên kết khung Kaggle sang `../../phase2-benchmark/README.md`. |

## [LOG-TV1-013] Tạo khung thư mục & cấu hình chuẩn bị Kaggle (`kaggle/phase2-benchmark/`) và lưu ghi chú thí nghiệm (`docs/ThiNghiem/note.md`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `.gitignore` | Loại trừ `kaggle/phase2-benchmark/.env` và artifact staging trong `kaggle/phase2-benchmark/dataset/{bin,jars,seed}/*` (giữ `**/.gitkeep` và metadata). |
| `[NEW]` | `kaggle/phase2-benchmark/dataset/dataset-metadata.json` | Metadata Kaggle Dataset (`vnnon123/byteme-phase-2-benchmark-dataset`, `CC0-1.0`). |
| `[NEW]` | `kaggle/phase2-benchmark/dataset/{bin,jars,scripts,seed}/.gitkeep` | 4 thư mục con giữ cấu trúc staging cho `k6` Linux x64, JARs, `k6/*.js` (chưa tạo), và `schema.sql` + seed kiểm thử tách riêng. |
| `[NEW]` | `kaggle/phase2-benchmark/kernel/kernel-metadata.json` | Metadata Kaggle Kernel (`vnnon123/byteme-phase-2-benchmark-runner`, CPU, `enable_internet: true`, `is_private: true`, gắn `dataset_sources`). |
| `[NEW]` | `kaggle/phase2-benchmark/kernel/benchmark_runner.ipynb` | Khung notebook `nbformat 4.5` gồm 6 cell Markdown mục lục chuẩn bị (chưa chứa code setup môi trường, `k6.js` hay `.py` điều phối). |
| `[NEW]` | `kaggle/phase2-benchmark/scripts/prepare-dataset.ps1` | Script PowerShell đóng gói artifact cục bộ vào `dataset/` (hỗ trợ `-BuildJars`, `-SkipJars`, `-SeedFile`, `-DownloadK6`). |
| `[NEW]` | `kaggle/phase2-benchmark/.env.example` | Mẫu biến cấu hình Kaggle CLI (`KAGGLE_USERNAME`, `KAGGLE_API_TOKEN`, `KAGGLE_DATASET_SLUG`, `KAGGLE_KERNEL_SLUG`). |
| `[NEW]` | `kaggle/phase2-benchmark/README.md` | Hướng dẫn cấu trúc, xác thực Kaggle CLI `2.2.5`, quy ước MySQL 8.4 & seed kiểm thử, lệnh đóng gói và push (`-r tar`, `--no-run`). |
| `[NEW]` | `docs/ThiNghiem/note.md` | Tổng hợp các vấn đề thí nghiệm đã làm rõ (vai trò thí nghiệm, nguồn gốc HTTP code, quy trình Phase 1 → Phase 2, TN2 timeout/VU/seed, TN3 Rate Limiting vs Load Shedding / Semaphore 1:2 / Throughput vs Goodput). |

## [LOG-TV1-012] Kiểm thử xác minh, đồng bộ thay đổi và push nhánh `lam`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `src/main/java/org/example/repository/OrderRepository.java` | Chuẩn hóa thụt lề 2 space cho `findByIdForUpdate`, `FILTER`, `search`, `countMatching`, `findPage`. |
| `[MODIFY]` | `src/main/java/org/example/service/CartService.java` | Cập nhật comment giải thích khóa `User` tại `addToCart` và định dạng lại `getItemsForCheckout`. |
| `[MODIFY]` | `docs/phase2-improvements.md` | Gộp mục `2.3. Unit of Work & Transaction Boundary` và đánh số lại `2.3. Retry Pattern chuẩn Azure`. |

## [LOG-TV1-011] Tinh chỉnh 4 chi tiết kỹ thuật trong kịch bản TN1 sau kiểm chứng mã nguồn

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Giữ nguyên `110` dòng, tinh chỉnh 4 chi tiết sau đối chiếu code thật: tách rõ cấu hình `innodb_lock_wait_timeout` cố định vs lượt tiêm lỗi phụ `V2 vs V3`, làm rõ biên khóa chéo `User ↔ Cart` (`fk_orders_user`), ràng buộc chuyển `PROCESSING` sau `confirm 200` (`OrderService.canMove`), và đối chiếu `TransientRetryExecutor` với quy ước `503` + `Retry-After`. |

## [LOG-TV1-010] Tạo 3 tài liệu mô tả kịch bản TN2, TN3, TN4 (Mục 3, 4, 5)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `docs/ThiNghiem/tn2-cache-cqrs-spec.md` | Mô tả kịch bản thí nghiệm **TN2** (`91` dòng, 3 vòng `Base → +3.1 → +3.2`, phủ `10/10` endpoint, `1` luồng thống nhất, tách mã HTTP `504 → 503 → 502`, giải thích `currentMetaVersion()` trước DB, `stock:all`, `AFTER_COMMIT` và bỏ `@Transactional`). |
| `[NEW]` | `docs/ThiNghiem/tn3-auth-resilience-spec.md` | Mô tả kịch bản thí nghiệm **TN3** (`96` dòng, 4 vòng `Base → +4.1 → +4.2 → +4.3`, phủ `6/6` endpoint, `1` luồng thống nhất, tách mã HTTP `504 → 423 → 429/500 → 503`, giải thích `dummyHash`, HMAC `ClientIpResolver` và thứ tự `LoadSheddingFilter(16)` trước `LoginIpFilter`). |
| `[NEW]` | `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md` | Mô tả kịch bản thí nghiệm **TN4** (`92` dòng, 4 vòng `Base → +5.1 → +5.2 → +5.3`, phủ `6/6` nhóm route Gatekeeper + mũi dò bypass, `1` luồng thống nhất, tách mã HTTP `500 → 502/504 → 413/429/401/403 → 503`, giải thích Heap buffer `RequestBodySizeLimitFilter`, RS256 trên Netty, `0` edge retry và kỷ luật `5` tiến trình trên `4 vCPU`). |

## [LOG-TV1-009] Tách mã HTTP không trùng giữa 4 vòng & phủ đủ 9 endpoint trong kịch bản TN1

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Cập nhật lên 110 dòng: bổ sung đủ `9/9` endpoint bị ảnh hưởng bởi `2.1`–`2.3` (`CartController` 3, `OrderController` 4, `FoodController` 2) vào cùng 1 luồng thống nhất và tách mã HTTP không trùng lặp qua 4 vòng (`400`/`404`/`422` nghiệp vụ, `409` Vòng 0, `500` Vòng 1 Deadlock, `504` Vòng 2 Lock Timeout, `503` Vòng 3 van xả Retry Budget). |

## [LOG-TV1-008] Viết lại ngắn gọn kịch bản TN1 theo quy trình lặp 4 vòng (`Base → 2.1 → 2.2 → 2.3`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Rút gọn còn 88 dòng theo dạng mô tả kịch bản thí nghiệm lặp 4 vòng (`Vòng 0: Base` → `Vòng 1: +2.1` → `Vòng 2: +2.2` → `Vòng 3: +2.3`), lược bỏ kế hoạch triển khai code, giữ 1 luồng hỗn hợp thống nhất (không chia nhóm VU), phân tích `UserRepository.findByIdForUpdate(userId)` trước `cartRepository` khi khách chưa có giỏ và bảng tiến hóa 4 vòng. |

## [LOG-TV1-007] Tạo đặc tả kịch bản kiểm thử TN1 (`2.1` → `2.3`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Tài liệu đặc tả Test Spec **TN1** (`/k6-create`) chứng minh mục `2.1` → `2.3`: 1 luồng hỗn hợp thống nhất (`ramping-vus` `10→30→55 VUs`, không chia nhóm VU) gọi trực tiếp Backend `:8080`, bổ sung phân tích & kịch bản kiểm chứng khóa `UserRepository.findByIdForUpdate(userId)` trước `cartRepository` khi khách chưa có giỏ (chống Gap-Lock Deadlock & Stale Snapshot `REPEATABLE READ`), hợp đồng HTTP & `thresholds`, điều phối hộp trắng 3 pha (`runner_tn1.py`), khung đối chiếu Baseline vs Phase 2 và giao diện Kaggle Notebook. |

## [LOG-TV1-006] Tạo báo cáo phân tích thông số benchmark Phase 2 (`2.1` → `5.3`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `docs/logs/phase2-benchmark-metrics-report.md` | Báo cáo phân tích thông số benchmark (`code-to-benchmark-metrics-analyzer`) cho 11 mục `2.1` → `5.3` của `docs/phase2-improvements.md` tại mốc `95a36b8`: ma trận 3 vai trò × 3 tầng, tiêu chí Chấp nhận/Bác bỏ, instrumentation checklist và 4 điểm nóng từ mã nguồn. |

## [LOG-TV1-005] Đồng bộ `docs/phase2-improvements.md` & `README.md` theo hiện trạng sau `LOG-TV1-001`..`004`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/phase2-improvements.md` | Viết lại sạch sẽ Phần 1–8 theo kiến trúc hiện hành (Pessimistic Locking, Single-Layer Retry tại Backend DB, 0 HTTP retry ở Gatekeeper & k6, Cache-Aside + Logical CQRS, Bulkhead/Load Shedding, Gatekeeper 4 container, `schema.sql` 7 bảng gốc, 9 kịch bản concurrency, 4 kịch bản `k6-mixed-load.js`). |
| `[MODIFY]` | `README.md` | Đồng bộ từ Phase 1 lên hiện trạng Phase 2: bổ sung `byteme-gatekeeper`, Redis Cache-Aside, Bulkhead/Load Shedding, Backend DB Retry, cây thư mục `dto/{request,response}`, lệnh test backend & gatekeeper, sửa các link tài liệu thực tế. |

## [LOG-TV1-004] Loại bỏ Tối ưu Index MySQL (`schema.sql`, `02_p2_menu_query_indexes.sql`, `MenuQueryExplainTest`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `src/main/resources/db/schema.sql` | Gỡ 4 composite indexes (`idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_status_type_created_id`, `idx_orders_user_created_id`). |
| `[DELETE]` | `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql` | Xóa script upgrade tạo 4 composite indexes. |
| `[DELETE]` | `src/test/java/org/example/MenuQueryExplainTest.java` | Xóa bài test `EXPLAIN ANALYZE` cho 4 composite indexes. |
| `[MODIFY]` | `src/test/java/org/example/DatabaseDesignTests.java` | Đổi assertion sang khẳng định 4 index đã gỡ không tồn tại và bỏ `phase2UpgradeScriptsApplyCleanlyToPhase1Schema`. |

## [LOG-TV1-003] Gỡ `ck_foods_stock_non_negative` & xóa `01_p2_order_concurrency.sql`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[DELETE]` | `src/main/resources/db/upgrades/01_p2_order_concurrency.sql` | Xóa file upgrade script sau khi loại bỏ `ck_foods_stock_non_negative` (chỉ còn `02_p2_menu_query_indexes.sql`). |
| `[MODIFY]` | `src/main/resources/db/schema.sql` | Gỡ `CONSTRAINT ck_foods_stock_non_negative CHECK (stock_quantity >= 0)` khỏi bảng `foods`. |
| `[MODIFY]` | `src/test/java/org/example/DatabaseDesignTests.java` | Bỏ kiểm tra `stock_quantity = -1`, chỉ chạy `02_p2_menu_query_indexes.sql` trong test upgrade và khẳng định `ck_foods_stock_non_negative` không tồn tại. |

## [LOG-TV1-002] Gỡ Khóa lạc quan (`version`/`T1.6`), gỡ Idempotency & giới hạn Retry tại Backend DB

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `src/main/resources/db/schema.sql` | Bỏ `foods.version`, `orders.version`, `carts.cart_revision` và bảng `idempotency_keys` (giữ 7 bảng nghiệp vụ, `ck_foods_stock_non_negative` và 4 composite indexes). |
| `[NEW]` | `src/main/resources/db/upgrades/01_p2_order_concurrency.sql` | Script upgrade tinh gọn chỉ giữ `ck_foods_stock_non_negative` (thay thế `01_p2_order_concurrency_idempotency.sql`). |
| `[DELETE]` | `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` | Gỡ script upgrade có cột `version`, `cart_revision` và bảng `idempotency_keys`. |
| `[DELETE]` | `src/main/java/org/example/entity/{IdempotencyKey,IdempotencyStatus}.java`, `repository/IdempotencyKeyRepository.java`, `service/{IdempotencyService,OrderResponseCodec}.java`, `platform/config/JacksonOrderResponseCodec.java` | Gỡ bỏ toàn bộ 6 lớp của cơ chế Idempotency checkout. |
| `[MODIFY]` | `src/main/java/org/example/entity/Cart.java`, `service/CartService.java` | Xóa `cartRevision`, `incrementRevision()` và `getCartRevision(...)`. |
| `[MODIFY]` | `src/main/java/org/example/service/OrderService.java`, `controller/OrderController.java` | Xóa tham số/header `Idempotency-Key` và overload `create(..., idempotencyKey)`; giữ Lock Ordering & `@Transactional`. |
| `[MODIFY]` | `src/main/java/org/example/shared/api/ErrorCodes.java`, `src/main/resources/application.yml` | Xóa `ErrorCodes.IDEMPOTENCY_CONFLICT` và khối cấu hình `byteme.idempotency.*`. |
| `[MODIFY]` | `src/main/java/org/example/platform/resilience/TransientRetryExecutor.java`, `common/GlobalErrors.java` | Thu hẹp retry & `409 CONCURRENT_UPDATE` sang `PessimisticLockingFailureException` (bỏ `OptimisticLockException` / `ConcurrencyFailureException`). |
| `[MODIFY]` | `gatekeeper/src/main/resources/application.yml`, `RequestBodySizeLimitFilter.java`, `GatekeeperE2eTest.java` | Tắt hoàn toàn `Retry` filter ở Gatekeeper (1 route pass-through `byteme-backend`), cập nhật javadoc và test E2E `upstreamCalls == 1`. |
| `[MODIFY]` | `src/test/java/org/example/{DatabaseDesignTests,Phase2ContractsTest,OrderServiceTest,OrderWebTest,RetryPolicyTest,OrderIntegrationTest,OrderConcurrencyTest,MenuCacheAndQueryTest}.java` | Khôi phục 3 test gốc trong `DatabaseDesignTests`; cập nhật test bỏ idempotency, bỏ optimistic lock, kiểm tra Gatekeeper không retry, và rút gọn `OrderConcurrencyTest` còn 9 kịch bản. |
| `[DELETE]` | `kaggle/script/k6-retry-workload.js` | Xóa kịch bản client-side retry & idempotent replay. |
| `[MODIFY]` | `kaggle/script/{k6-mixed-load.js,k6-report-template.md,README.md}` | Gỡ client retry & `Idempotency-Key`; giữ 4 scenarios gọi HTTP trực tiếp (`menu_read`, `menu_search`, `checkout_contention`, `auth_flood`) và metric `byteme.retry.*` phía backend. |
| `[DELETE]` | `docs/phase2-comparison-plan.md` | Xóa kế hoạch thí nghiệm đối chiếu Optimistic Locking (`T1.6`). |
| `[MODIFY]` | `docs/logs/workload-checklist.md` | Chỉ cập nhật ghi chú phạm vi trên các dòng thuộc TV1 (`T1.3`, `T1.5`, `T1.6`, `T1.7`, `V3`) kèm `LOG-TV1-002`. |

## [LOG-TV1-001] Refactor `org.example.dto` thành `request` và `response`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `src/main/java/org/example/dto/request/{AddToCartRequest,CreateOrderRequest,FoodRequest,LoginRequest,RegisterRequest,StatusRequest,UpdateCartItemRequest}.java` | Chuyển 7 HTTP Request DTO sang package `org.example.dto.request` (giữ nguyên tên record và validation). |
| `[NEW]` | `src/main/java/org/example/dto/response/{AccountRecord,CartDto,CartItemDto,FoodDto,OrderDto,OrderItemDto,OrderPage,TokenResponse}.java` | Chuyển 8 API Response DTO sang package `org.example.dto.response` (giữ nguyên tên record và mapper). |
| `[DELETE]` | `src/main/java/org/example/dto/{AccountRecord,AddToCartRequest,CartDto,CartItemDto,CreateOrderRequest,FoodDto,FoodRequest,LoginRequest,OrderDto,OrderItemDto,OrderPage,RegisterRequest,StatusRequest,TokenResponse,UpdateCartItemRequest}.java` | Gỡ 15 file bản cũ ở package gốc `org.example.dto` sau khi di chuyển sang `request/` và `response/`. |
| `[MODIFY]` | `src/main/java/org/example/dto/{AccountCredential,LoginResult,MenuItemView}.java` | Giữ 7 DTO nội bộ ở `org.example.dto`; bổ sung `import org.example.dto.response.{AccountRecord,FoodDto}`. |
| `[MODIFY]` | `src/main/java/org/example/controller/{Auth,Cart,Food,Order}Controller.java` | Cập nhật `import` sang `org.example.dto.request.*` và `org.example.dto.response.*`. |
| `[MODIFY]` | `src/main/java/org/example/service/{Cart,Food,Idempotency,Login,MenuQuery,Order,Register}Service.java`, `OrderResponseCodec.java` | Cập nhật `import` sang `org.example.dto.request.*` và `org.example.dto.response.*`. |
| `[MODIFY]` | `src/main/java/org/example/repository/{AccountRepository,MySqlAccountRepository}.java`, `platform/config/JacksonOrderResponseCodec.java` | Cập nhật `import` sang `org.example.dto.response.{AccountRecord,OrderDto}`. |
| `[MODIFY]` | `src/test/java/org/example/{AuthWebAndService,FoodService,MenuCacheAndQuery,MenuCacheRedis,MenuQueryService,OrderConcurrency,OrderIntegration,OrderService,OrderWeb,Phase2Contracts,RetryPolicy}Test.java` | Cập nhật `import` và FQN `org.example.dto.request.CreateOrderRequest` trong bài test. |
