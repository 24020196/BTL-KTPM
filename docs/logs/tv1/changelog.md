# Nhật ký Thay đổi (Changelog) — TV1 (Dự án ByteMe / KTPM)

> [← Changelog tổng (FROZEN)](../changelog.md) | [Codebase Delta TV1](./codebase-log.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận các tác vụ của **TV1** sau mốc đóng băng log tổng (`LOG-023` nghiệp vụ / `LOG-024` chốt mốc quản trị). Trên nhánh cá nhân/PR của **TV1**, mọi nhật ký thay đổi chỉ được ghi tại file này để tránh xung đột merge.

## Quy ước Entry

- **Mã log:** Tăng dần độc lập cho TV1: `LOG-TV1-001`, `LOG-TV1-002`, ... (entry mới nhất đặt ở trên cùng).
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi ở Bước 4 trước khi sửa code) → `DONE` (cập nhật ở Bước 5 sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## [LOG-TV1-035] Nghiệm thu kết quả TN2 Nhóm 2 (3 vòng `full`, `18/18` JSON), tạo `nghiemthu.md` & đồng bộ spec

- **Timestamp:** 2026-12-16 18:43 → 18:48 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `6766604` (nhánh `lam`)
- **Request:** Viết báo cáo nghiệm thu TN2 (`phase2-benchmark/results/tn2/nghiemthu.md`) cho đợt đo Nhóm 2 mới nhất (`18/18` JSON, `200` món, `97.9%` đọc / `2.0%` đặt đơn / `0.1%` admin, bỏ `menu_search`, `v0-base` có sẵn khóa TV1) và cập nhật đồng bộ trạng thái + Mục 3 trong `docs/ThiNghiem/tn2-cache-cqrs-spec.md`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`, đồng bộ với `LOG-TV1-033` & `LOG-TV1-034`): **không** sửa file `FROZEN` (`docs/logs/changelog.md`, `docs/logs/codebase-log.md`), `docs/logs/tv2..4/`, `docs/logs/workload-checklist.md` (vì `W4.3`/`V2` thuộc `Owner: TV2`), `src/` hay 18 file JSON kết quả.
  - Tạo `phase2-benchmark/results/tn2/nghiemthu.md` theo chuẩn 5 mục của `tn1`/`tn3`/`tn4` (`k6-testing-verify` & `phase2-benchmark-playbook`), dùng 100% liên kết Markdown tương đối, kết luận **`PASS` (`W4.3` & `V2` — đạt `6/6` tiêu chí `V2`)**, ghi chú phân vùng rõ ràng việc cập nhật checklist dành cho `Owner: TV2` hoặc Consolidation `V5`.
  - Cập nhật banner `> **Trạng thái:**` và bảng Mục `3` trong `docs/ThiNghiem/tn2-cache-cqrs-spec.md` bằng số liệu thực đo đợt Nhóm 2 mới nhất.
- **Planned / Changed Files:**
  - `[NEW]` `phase2-benchmark/results/tn2/nghiemthu.md`
  - `[MODIFY]` `docs/ThiNghiem/tn2-cache-cqrs-spec.md`
  - `[MODIFY]` `docs/logs/tv1/changelog.md`
  - `[MODIFY]` `docs/logs/tv1/codebase-log.md`
- **Summary of Changes:**
  - Tạo `phase2-benchmark/results/tn2/nghiemthu.md` (`5` mục chuẩn: kiểm toán `18/18` JSON & kế toán `backend_biz / k6 = 1.0000`, bảng đối chiếu tiến hóa `Base → +3.1 → +3.2`, phân tích chẩn đoán 4 phát hiện cốt lõi về anti-pattern `@Transactional` ở `v1_cache` & giải phóng DB/HikariCP ở `v2_cqrs`, bảng độ trễ đuôi `8/8` endpoint, và bảng đối chiếu `6/6` tiêu chí `V2` `ĐẠT`).
  - Cập nhật banner trạng thái và bảng Mục `3` trong `docs/ThiNghiem/tn2-cache-cqrs-spec.md` khớp hoàn toàn số liệu thực đo đợt Nhóm 2 mới nhất.
- **Verification:**
  - Kiểm toán `18/18` JSON nguồn trong `phase2-benchmark/results/tn2/{base,v1_cache,v2_cqrs}/`: `k6_returncode=0`, `dropped_iterations=0`, `setup_warnings=[]`, `http_metrics.json == run_result.http_metrics`, `foods_count=200`, khớp kế toán `diff=0` trên `192,586` requests (`backend_biz / k6 == 1.0000` cả `3/3` vòng).
  - Script đối soát số liệu (`NUMBER_CROSSCHECK_OK`): `3/3` vòng khớp `100%` giữa `nghiemthu.md`, `tn2-cache-cqrs-spec.md` và `18` JSON nguồn.
  - Kiểm tra liên kết Markdown tương đối trên `nghiemthu.md` (`12` links), `tn2-cache-cqrs-spec.md` (`25` links), `docs/logs/tv1/changelog.md` & `docs/logs/tv1/codebase-log.md`: `0` link gãy, `0` `file://`.
  - Kiểm tra phân vùng `git status -s` & `git diff --name-only -- docs/logs/`: chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md`, không sửa `FROZEN`, `docs/logs/tv2..4/`, `workload-checklist.md` hay `src/`. Không sửa mã Java/cấu hình Spring nên không chạy `./mvnw test`.

---

## [LOG-TV1-034] Tạo notebook tạm chạy tự động 3 vòng TN2 (`tn2_manual_3rounds.temp.ipynb`)

- **Timestamp:** 2026-12-16 18:05 → 18:07 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `6766604` (nhánh `lam`)
- **Request:** Tạo file notebook tạm `phase2-benchmark/kernel/tn2_manual_3rounds.temp.ipynb` (nhân bản từ `benchmark_runner.ipynb`, theo đúng mẫu `tn4_manual_4rounds.temp.ipynb`) để import thủ công lên Kaggle Draft, chạy tuần tự 3 vòng TN2 (`base -> v1_cache -> v2_cqrs`) và nén từng vòng + bản gộp `.zip`, giữ nguyên `benchmark_runner.ipynb`.
- **Design Decisions:**
  - Ghi log vào `docs/logs/tv1/` (`LOG-TV1-034`) dưới vai trò `TV1`; không sửa `benchmark_runner.ipynb`, `tn4_manual_4rounds.temp.ipynb`, `.env`, file `FROZEN`, `docs/logs/tv2..4/` hay `workload-checklist.md`.
  - Chỉnh các cell `0`, `2`, `9`, `10`, `12`, `14`: mặc định `EXPERIMENT_ID = "TN2"`, `TN2_ROUND = "base"`, kiểm tra `200` món, bổ sung `_ensure_redis_running()` trước mỗi vòng và nén `tn2_<round>.zip` + `tn2_all_3_rounds.zip`.
- **Planned / Changed Files:**
  - `[NEW (gitignored)]` `phase2-benchmark/kernel/tn2_manual_3rounds.temp.ipynb`
  - `[MODIFY]` `docs/logs/tv1/changelog.md`, `docs/logs/tv1/codebase-log.md`
- **Summary of Changes:**
  - Tạo `phase2-benchmark/kernel/tn2_manual_3rounds.temp.ipynb` (`61,533` bytes, `nbformat 4.5`) từ `benchmark_runner.ipynb`: gắn banner `[TEMP MANUAL DRAFT — GITIGNORED (*.temp.ipynb)]` ở cell `0`, đặt mặc định `EXPERIMENT_ID = "TN2"` / `TN2_ROUND = "base"` ở cell `2`, comment `# sut_pids = start_sut()` ở cell `9`, bọc cell `10` thành `def run_health_parity(sut_pids):` (kiểm tra `200` món & probe `hikaricp.connections.active`, `tomcat.threads.busy`, `byteme.menu.cache`, `jvm.memory.used`), sửa cell `12` lặp tuần tự `TN2_ALL_ROUNDS = ("base", "v1_cache", "v2_cqrs")` kèm `_ensure_redis_running()` và nén `/kaggle/working/tn2_zips/tn2_<round>.zip`, sửa cell `14` in tóm tắt 3 vòng và nén `/kaggle/working/tn2_all_3_rounds.zip`.
- **Verification:**
  - Parse JSON & `ast.parse`: `nbformat=4.5 | ast.parse 9/9 code cells | markers=8/8 | size=61533 bytes` pass exit `0`.
  - `git check-ignore -v phase2-benchmark/kernel/tn2_manual_3rounds.temp.ipynb`: khớp `.gitignore:33:*.temp.ipynb` (exit `0`).
  - `git diff -- phase2-benchmark/kernel/benchmark_runner.ipynb`: chỉ có thay đổi `expected_foods = 200` từ `LOG-TV1-033`, không thay đổi thêm. Không sửa mã Java/cấu hình Spring nên không chạy `./mvnw test`.

---

## [LOG-TV1-033] Cải tiến kịch bản TN2 theo Nhóm 2 (200 món, 97.9% đọc / 2% đơn rải 199 món, bỏ `menu_search`, dựng 3 nhánh/JAR với `v0-base` có khóa TV1)

- **Timestamp:** 2026-12-16 17:50 → 18:04 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `6766604` (nhánh `lam`)
- **Request:** Cải tiến kịch bản thí nghiệm TN2 theo phương án Nhóm 2 và bỏ `menu_search` (endpoint không thay đổi qua 3 vòng) để cô lập biến số cache/CQRS và chứng minh `v0 < v1 < v2` (Giai đoạn A: chuẩn bị seed, k6/runner/notebook, dựng 3 nhánh local & build 3 JAR, stage dataset và cập nhật spec; sẵn sàng chạy Kaggle Giai đoạn B).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`); không sửa file `FROZEN`, `docs/logs/tv2..4/`, `workload-checklist.md` (TV1 không là Owner `W4.3`/`V2`), `src/` trên nhánh `lam`, `common/` hay `nghiemthu.md`.
  - Mở rộng `tn2-seed.sql` lên `200` món (`50` món/danh mục × `4` danh mục; giữ `1..3` tồn kho `200000`, `4` tồn kho `100000`, `5..200` tồn kho `50000`).
  - Cập nhật `k6_tn2.js`: bỏ `menu_search`/`SEARCH_SLOTS`/`SEARCH_KEYWORDS` (còn `8` nhóm endpoint), đặt `ORDER_SLOTS=20` (`2%`) rải đều `199` món đặt được (`[1..3, 5..200]`), giữ `DETAIL_FOODS=[1,2,3]`, `97.9%` `menu_read`, thêm `${PROFILE}` vào tên món phụ ở `adminCycle` để pha Redis đạt `0` lỗi lạ.
  - Cập nhật `runner_tn2.py`: kiểm tra bảo toàn tồn kho trên cả `199` món đặt được, cập nhật `flow_mix` (`menu_read_slots`, `order_slots=20`, bỏ `search_slots`).
  - Cập nhật `benchmark_runner.ipynb`: `expected_foods = 200` cho `TN2` (mặc định `EXPERIMENT_ID = "TN4"` giữ nguyên).
  - Dựng `tn2/v0-base` (`e96ea04`, từ `tn1/v2-order` — đã có khóa TV1), `tn2/v2-cqrs` (`d049f42`, từ `HEAD` `6766604`), `tn2/v1-cache` (`ebfb185`, từ `tn2/v2-cqrs` + `@Transactional(readOnly = true)` trên `MenuQueryService`), build 3 JAR vào `phase2-benchmark/dataset/jars/tn2/`.
- **Planned / Changed Files:**
  - `[MODIFY]` `phase2-benchmark/seeds/tn2-seed.sql`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn2/k6_tn2.js`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn2/runner_tn2.py`
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[MODIFY]` `docs/ThiNghiem/tn2-cache-cqrs-spec.md`
  - `[LOCAL BRANCHES]` `tn2/v0-base` (`e96ea04`), `tn2/v1-cache` (`ebfb185`), `tn2/v2-cqrs` (`d049f42`) — không push
  - `[STAGED ARTIFACTS (gitignored)]` `phase2-benchmark/dataset/jars/tn2/application-v{0-base,1-cache,2-cqrs}.jar`, `phase2-benchmark/dataset/seed/{schema.sql,tn2-seed.sql}`
  - `[MODIFY]` `docs/logs/tv1/changelog.md`, `docs/logs/tv1/codebase-log.md`
- **Summary of Changes:**
  - Mở rộng `phase2-benchmark/seeds/tn2-seed.sql` từ `28` lên `200` món (`50` món/danh mục, tồn kho `50000` cho món `5..200`, giữ `1..3 = 200000`, `4 = 100000`, `323` users).
  - Cập nhật `k6_tn2.js`: bỏ `menu_search` (`8` nhóm endpoint), `97.9%` `menu_read` / `2.0%` `orderCycle` rải đều `199` món / `0.1%` `adminCycle` (`TN2 mon phu ${PROFILE}-${vu}-${iter}`).
  - Cập nhật `runner_tn2.py`: chụp snapshot toàn bộ `200` món (`TN2_SEEDED_FOOD_IDS`), kiểm tra bảo toàn tồn kho trên cả `199` món đặt được (`TN2_ORDERABLE_FOOD_IDS`), cập nhật `flow_mix`.
  - Cập nhật `benchmark_runner.ipynb` cell `code-2-3-health-parity`: `expected_foods = 200` cho `TN2`; chạy `prepare-dataset.ps1 -SkipJars -SeedFile phase2-benchmark\seeds\tn2-seed.sql`.
  - Dựng 3 nhánh cô lập qua `git worktree` (đã `git worktree remove` sạch) và đóng gói 3 JAR:
    - `application-v0-base.jar`: `66,985,435` bytes, SHA-256 `95E7962B3044F3D974C64DB36BEE480BD47063D73D62AE5D0258A52B9273F9FB`
    - `application-v1-cache.jar`: `76,368,237` bytes, SHA-256 `200D35848E63752C151C4B1634D0361705DA9426EF9879C5095CADA7D58D874D`
    - `application-v2-cqrs.jar`: `76,368,195` bytes, SHA-256 `A4CB84BAC9019F3BCDBA9A85C4CB622E241C9C469B2754D55ECE8D4BA37FDD93`
  - Cập nhật `docs/ThiNghiem/tn2-cache-cqrs-spec.md` đồng bộ thiết kế Nhóm 2 và trạng thái chờ chạy Giai đoạn B trên Kaggle.
- **Verification:**
  - `tn2/v0-base` (`e96ea04`): `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` pass `65/65` (gồm `ArchitectureTest` `5/5`).
  - `tn2/v2-cqrs` (`d049f42`): `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` pass `134/134`.
  - `tn2/v1-cache` (`ebfb185`): `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` pass `134/134`.
  - Kiểm tra tĩnh `tn2-seed.sql` khớp `dataset/seed/tn2-seed.sql`: `323` users (`320` CUSTOMER), `200` foods (`{1:50, 2:50, 3:50, 4:50}`), `0` tên trùng, tồn kho `1..3=200000`, `4=100000`, `5..200=50000`.
  - `k6_tn2.js` (`Get-Content ... | node --input-type=module --check`) & `runner_tn2.py` (`python -m py_compile` + unit test giả lập `check_db_integrity` trên `199` món): `0` tham chiếu `menu_search`/`SEARCH_SLOTS`/`search_slots`, `checked_food_count=199`, `total_abs_diff=0`.
  - `benchmark_runner.ipynb`: `ast.parse` `9/9` code cells pass, `expected_foods = 200` cho `TN2`, mặc định `EXPERIMENT_ID = "TN4"`.
  - `git worktree list` chỉ còn repo chính; `git status -s` xác nhận không sửa `src/` trên `lam`, không chạm file `FROZEN`, `tv2..4/` hay `workload-checklist.md`.

---

## [LOG-TV1-032] Tạo notebook tạm chạy tự động 4 vòng TN4 (`tn4_manual_4rounds.temp.ipynb`) & thêm `*.temp.ipynb` vào `.gitignore`

- **Timestamp:** 2026-12-16 14:43 → 14:44 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `92dc313` (nhánh `lam`)
- **Request:** Tạo file notebook tạm chạy thủ công tự động 4 vòng TN4 kèm đóng gói `.zip` từng vòng để import trực tiếp lên Kaggle Draft (do Kaggle CLI lỗi queue), giữ nguyên `benchmark_runner.ipynb` và thêm `*.temp.ipynb` vào `.gitignore`.
- **Design Decisions:**
  - Ghi log vào `docs/logs/tv1/` (`LOG-TV1-032`) theo xác nhận vai trò `TV1` trên nhánh `lam`.
  - Tạo `phase2-benchmark/kernel/tn4_manual_4rounds.temp.ipynb` (nhân bản từ `benchmark_runner.ipynb` với 4 điều chỉnh Mục 2.2/2.3/3/4) và ignore qua `*.temp.ipynb` trong `.gitignore`.
- **Planned / Changed Files:**
  - `[MODIFY]` `.gitignore`
  - `[NEW (gitignored)]` `phase2-benchmark/kernel/tn4_manual_4rounds.temp.ipynb`
  - `[MODIFY]` `docs/logs/tv1/changelog.md`
  - `[MODIFY]` `docs/logs/tv1/codebase-log.md`
- **Summary of Changes:**
  - Bổ sung pattern `*.temp.ipynb` vào `.gitignore`.
  - Tạo `phase2-benchmark/kernel/tn4_manual_4rounds.temp.ipynb` (`58,895` bytes, `nbformat 4.5`) từ `benchmark_runner.ipynb` (giữ nguyên file gốc và các cell Mục `0`, `1.1–1.3`, `2.1`), comment `sut_pids = start_sut()` ở Mục `2.2`, bọc Mục `2.3` thành `run_health_parity(sut_pids)`, sửa Mục `3` chạy tuần tự 4 vòng `TN4` (`base`, `v1_gateway`, `v2_filters`, `v3_parity`) và nén ngay từng vòng vào `/kaggle/working/tn4_zips/tn4_<round>.zip`, sửa Mục `4` kiểm tra 4 vòng và nén bản gộp `/kaggle/working/tn4_all_4_rounds.zip`.
- **Verification:**
  - Parse JSON & `ast.parse`: `nbformat=4.5 | ast.parse 9/9 code cells | markers=6/6` pass exit `0`.
  - `git check-ignore -v phase2-benchmark/kernel/tn4_manual_4rounds.temp.ipynb`: khớp `.gitignore:33:*.temp.ipynb` (exit `0`).
  - `git status -s` & `git diff --name-only`: `benchmark_runner.ipynb` nguyên vẹn, file `.temp.ipynb` bị ignore sạch. Không sửa mã Java/cấu hình Spring nên không chạy `./mvnw test`.

---

## [LOG-TV1-031] Nghiệm thu kết quả TN1 (4 vòng `full`), lập `phase2-benchmark/results/tn1/nghiemthu.md` và chốt `DONE` `W4.1` & `V1`

- **Timestamp:** 2026-12-16 04:32 → 04:34 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `c64127e` (nhánh `lam`)
- **Request:** Nghiệm thu kết quả 4 vòng `full` TN1 (`base`, `v1_lock`, `v2_order`, `v3_retry`), tạo báo cáo `phase2-benchmark/results/tn1/nghiemthu.md`, đồng thời chốt `LOG-TV1-026` → `DONE`, cập nhật `docs/logs/tv1/codebase-log.md` và cập nhật `DONE` cho `W4.1`, `V1` trong `docs/logs/workload-checklist.md`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không chỉnh sửa mã nguồn Java, không chạm file `FROZEN` (`docs/logs/changelog.md`, `docs/logs/codebase-log.md`), không sửa `docs/logs/tv2..4/` và tuyệt đối không sửa 2 bảng `Progress Summary` hoặc dòng TV khác trong `docs/logs/workload-checklist.md`.
  - Lập báo cáo `phase2-benchmark/results/tn1/nghiemthu.md` theo chuẩn `k6-testing-verify` & `phase2-benchmark-playbook`, dùng 100% liên kết Markdown tương đối, kiểm toán đủ `24/24` JSON, bất biến SQL, `(HTTP, code)`, chuỗi thời gian `telemetry_samples.json` và độ trễ đuôi `p95`/`p99`/`p99.9` cho 9/9 endpoint.
- **Planned / Changed Files:**
  - `[NEW]` `phase2-benchmark/results/tn1/nghiemthu.md`
  - `[MODIFY]` `docs/logs/tv1/changelog.md`
  - `[MODIFY]` `docs/logs/tv1/codebase-log.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md` (chỉ dòng `W4.1` và `V1`)
- **Summary of Changes:**
  - Tạo `phase2-benchmark/results/tn1/nghiemthu.md` ghi nhận kết luận nghiệm thu `PASS` (`W4.1` & `V1`), kiểm toán `24/24` JSON (`dropped_iterations == 0`, `backend_biz / k6 == 1.0000`), bảng đối chiếu 4 vòng, phân tích chuỗi thời gian `13/13` deadlock biên `User ↔ Cart` (`t = 14.9s → 34.4s`) và độ trễ đuôi `p95`/`p99`/`p99.9` cho `9/9` endpoint.
  - Chuyển `LOG-TV1-026` và `LOG-TV1-031` sang `DONE` trong `docs/logs/tv1/changelog.md`, ghi delta vào `docs/logs/tv1/codebase-log.md`, và chốt `- [x]` `DONE` + `Evidence` chỉ trên đúng 2 dòng `W4.1` và `V1` trong `docs/logs/workload-checklist.md`.
- **Verification:**
  - Kiểm tra liên kết Markdown tương đối: `phase2-benchmark/results/tn1/nghiemthu.md` (`Checked=14, Broken=0, FileScheme=False, LocalPath=False`) và `docs/logs/workload-checklist.md` (`Checked=80, Broken=0, FileScheme=False, LocalPath=False`).
  - Kiểm tra artifact: `TN1 JSON count: 24, nghiemthu.md exists: True`.
  - `git status --short docs/logs/ phase2-benchmark/results/tn1/` và `git diff docs/logs/workload-checklist.md`: chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md`, `phase2-benchmark/results/tn1/nghiemthu.md`, và đúng 2 dòng `W4.1`, `V1` trong `docs/logs/workload-checklist.md` (`0` thay đổi `Progress Summary`, `FROZEN`, `tv2..4/`, hay mã Java). Không sửa mã Java nên không chạy `./mvnw test`.

---

## [LOG-TV1-030] Commit toàn bộ thay đổi trên nhánh `lam` & push lên `origin/lam`

- **Timestamp:** 2026-12-16 03:47 → 03:48 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Commit toàn bộ thay đổi hiện có trên working tree nhánh `lam` (gồm phần triển khai `LOG-TV1-013..029`: `phase2-benchmark/`, `.agents/skills/`, `docs/ThiNghiem/`, `GlobalErrors`/`TransientRetryExecutor`/`application.yml` & test, dọn `kaggle/`, cập nhật `workload-checklist.md` & `docs/logs/tv1/`) thành 1 commit và push lên `origin/lam` (bỏ qua chạy test theo xác nhận người dùng).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không chạm file `FROZEN` hay bảng `Progress Summary`.
  - Kiểm tra `git status -uall --short` trước khi `git add -A` để bảo đảm không đưa file nhạy cảm (`.env`, `.local/`, `*.jar`) vào commit.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/changelog.md`
- **Summary of Changes:**
  - Đóng gói toàn bộ thay đổi đã triển khai ở `LOG-TV1-013..029` và log `LOG-TV1-030` vào 1 commit trên nhánh `lam` và push lên `origin/lam`.
- **Verification:**
  - `git status -uall --short`: xác nhận không có `.env`, `.local/`, `*.jar` hay file nhạy cảm trong phạm vi staging.
  - Bỏ qua chạy `./mvnw test` theo xác nhận trực tiếp của người dùng; kiểm tra `git status` sạch và `git log -n 2 --oneline` khớp `origin/lam` sau `git push origin lam`.

---

## [LOG-TV1-029] Đưa `k6-create` & `k6-testing-verify` vào `.agents/skills/` và gắn link trực tiếp trên `workload-checklist.md`

- **Timestamp:** 2026-12-16 03:18 → 03:20 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Sao chép 2 skill `k6-create` và `k6-testing-verify` từ cấu hình global cá nhân vào thư mục `.agents/skills/` của dự án và gắn liên kết trực tiếp trong `docs/logs/workload-checklist.md` để `TV1`–`TV4` dùng chung.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không chạm file `FROZEN`, `docs/logs/tv2..4/` hay mã nguồn Java.
  - Sao chép nguyên vẹn `k6-create/SKILL.md` và `k6-testing-verify/SKILL.md` vào `.agents/skills/` (xác nhận không chứa đường dẫn cục bộ máy cá nhân `C:\Users\` hay `file://` và có frontmatter hợp lệ).
  - Gắn liên kết tương đối trực tiếp tới `k6-create` (`W4.2`, `W4.4`, `W4.6`) và `k6-testing-verify` (`V1`–`V4`) cùng bảng hướng dẫn gọi nhanh trong `docs/logs/workload-checklist.md`.
- **Planned / Changed Files:**
  - `[NEW]` `.agents/skills/k6-create/SKILL.md`
  - `[NEW]` `.agents/skills/k6-testing-verify/SKILL.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tạo `.agents/skills/k6-create/SKILL.md` (`131` dòng) và `.agents/skills/k6-testing-verify/SKILL.md` (`177` dòng) từ bộ skill chuẩn trong dự án, sẵn sàng commit lên Git cho `TV1`–`TV4`.
  - Cập nhật `docs/logs/workload-checklist.md`: thay các ghi chú `tùy chọn ... nếu có` trên `W4.2`, `W4.4`, `W4.6` (`k6-create`) và `V1`–`V4` (`k6-testing-verify`) cùng bảng hướng dẫn gọi nhanh bằng liên kết tương đối trực tiếp tới `.agents/skills/{k6-create,k6-testing-verify}/SKILL.md`.
- **Verification:**
  - Kiểm tra 3 skill dưới `.agents/skills/` (`phase2-benchmark-playbook`, `k6-create`, `k6-testing-verify`): tất cả có `FM=True`, `LocalPath=False` (`0` tham chiếu `C:\Users\` hay `file://`), `IGNORED_COUNT=0` (không bị `.gitignore` chặn).
  - Kiểm tra liên kết Markdown tương đối trong `docs/logs/workload-checklist.md`: `Checked=78`, `Broken=0`, `FileScheme=False`; số checkbox thực tế giữ nguyên `Done=27`, `Todo=12`, `Total=39`.
  - `git status --short docs/logs/ .agents/`: chỉ chạm `docs/logs/workload-checklist.md`, `docs/logs/tv1/{changelog,codebase-log}.md` và `.agents/`; không sửa mã Java nên không chạy `./mvnw test`.

---

## [LOG-TV1-028] Bổ sung liên kết Skill cho từng phần việc Tuần 4 (`W4.1`–`W4.7`, `V1`–`V5`) trong `workload-checklist.md`

- **Timestamp:** 2026-12-16 03:15 → 03:17 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Bổ sung liên kết Skill sử dụng tương ứng vào từng phần việc Tuần 4 trong `docs/logs/workload-checklist.md` cùng hướng dẫn gọi nhanh để các thành viên `TV1`–`TV4` chỉ cần prompt thực hiện công việc của mình.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không chạm file `FROZEN`, `docs/logs/tv2..4/` hay mã nguồn Java.
  - Thêm bảng "Hướng dẫn gọi nhanh cho AI Agent từng TV" và bổ sung dòng `- **Skill & Đầu vào:**` vào cả 12 mục (`W4.1`–`W4.7`, `V1`–`V5`) dùng đường dẫn tương đối trong repo tới `.agents/skills/phase2-benchmark-playbook/SKILL.md`, `AGENTS.md`, `docs/ThiNghiem/*` và `phase2-benchmark/*`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Bổ sung bảng "Hướng dẫn gọi nhanh cho AI Agent từng TV" ngay dưới cổng hoàn tất Giai đoạn 4 trong `docs/logs/workload-checklist.md` với mẫu prompt gợi ý cho `TV1`, `TV2`, `TV3`, `TV4` và `All (main)`.
  - Bổ sung dòng `- **Skill & Đầu vào:**` gắn liên kết tương đối trực tiếp tới [`phase2-benchmark-playbook`](../../.agents/skills/phase2-benchmark-playbook/SKILL.md) (theo từng bước `1–3`, `4–6`, `5–6`, `6`), [`AGENTS.md`](../../AGENTS.md) (`V5`), các đặc tả `docs/ThiNghiem/tn{1..4}-*-spec.md`, `exception.md`, `phase2-benchmark-metrics-report.md` và script/notebook trong `phase2-benchmark/` cho toàn bộ 12 mục `W4.1`–`W4.7`, `V1`–`V5`.
- **Verification:**
  - Kiểm tra toàn bộ liên kết Markdown tương đối trong `docs/logs/workload-checklist.md`: `Checked=64`, `Broken=0`, `FileScheme=False`.
  - Đếm checkbox thực tế trong `docs/logs/workload-checklist.md` (loại trừ khối ví dụ): `Done=27`, `Todo=12`, `Total=39`, khớp với 2 bảng `Progress Summary`.
  - `git status --short docs/logs/ .agents/`: chỉ chạm `docs/logs/workload-checklist.md`, `docs/logs/tv1/{changelog,codebase-log}.md` và `.agents/`; không sửa mã Java nên không chạy `./mvnw test`.

---

## [LOG-TV1-027] Tạo Workspace Skill `phase2-benchmark-playbook` & cập nhật kế hoạch Tuần 4 (`workload-checklist.md`) cho TV1–TV4

- **Timestamp:** 2026-12-16 03:11 → 03:13 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Từ kinh nghiệm triển khai TN1 trong `docs/logs/tv1/changelog.md`, đúc kết `/learn` thành Workspace Skill dùng chung và cập nhật Giai đoạn 4 — Tuần 4 trong `docs/logs/workload-checklist.md` (kèm đồng bộ `Progress Summary`) cho các thành viên TV1–TV4.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), giữ nguyên `LOG-TV1-026` đang `IN_PROGRESS`, không sửa file `FROZEN` (`docs/logs/changelog.md`, `docs/logs/codebase-log.md`), `docs/logs/tv2..4/` hay mã nguồn Java.
  - Tạo Workspace Skill mới `.agents/skills/phase2-benchmark-playbook/SKILL.md` theo chuẩn `agy-customizations` để chia sẻ quy trình benchmark lặp 6 bước (`TN1`–`TN4`) tái sử dụng `phase2-benchmark/dataset/scripts/common/`, thu thập số liệu thuần và export `6` file JSON phân tích.
  - Cập nhật Giai đoạn 4 — Tuần 4 trong `docs/logs/workload-checklist.md` gồm 12 mục (`W4.1`–`W4.7`, `V1`–`V5`) chia theo Track `TV1`–`TV4` + cổng nghiệm thu cuối, đồng thời đồng bộ 2 bảng `Progress Summary` về `27 / 39` (`69%`) theo ủy quyền của người dùng.
- **Planned / Changed Files:**
  - `[NEW]` `.agents/skills/phase2-benchmark-playbook/SKILL.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tạo `.agents/skills/phase2-benchmark-playbook/SKILL.md` (`89` dòng, frontmatter `name: phase2-benchmark-playbook`), tổng hợp nguyên tắc tái sử dụng `scripts/common/`, thu thập số liệu thuần không `thresholds`, quy trình 6 bước từ đồng bộ đặc tả RFC 9110 → seed riêng → module mỏng `k6_tn{N}.js`/`runner_tn{N}.py` → `git worktree` dựng nhánh `1 vòng = 1 JAR` → đẩy Kaggle (`-r tar`, xóa `__pycache__`, `/tmp/byteme-p2-*`) & export `6` JSON → đối chiếu, kèm bảng 7 pitfalls thực tế từ TV1.
  - Cập nhật `docs/logs/workload-checklist.md`: viết mới toàn bộ Giai đoạn 4 — Tuần 4 gồm `12` mục (`W4.1` cho TV1 ở trạng thái `IN_PROGRESS` `LOG-TV1-026`, `W4.2`–`W4.3` cho TV2, `W4.4`–`W4.5` cho TV3, `W4.6`–`W4.7` cho TV4 kèm OWASP ZAP/BOLA, và cổng nghiệm thu `V1`–`V5`), đồng bộ 2 bảng `Progress Summary` (`27 / 39`, `69%`).
- **Verification:**
  - Kiểm tra YAML frontmatter & cấu trúc `.agents/skills/phase2-benchmark-playbook/SKILL.md`: `SKILL_FRONTMATTER=True`, `SKILL_LINES=89`.
  - Kiểm tra toàn bộ liên kết Markdown tương đối: `SKILL.md` (`Checked=16`, `Broken=0`, `FileScheme=False`) và `docs/logs/workload-checklist.md` (`Checked=22`, `Broken=0`, `FileScheme=False`).
  - Đếm checkbox thực tế trong `docs/logs/workload-checklist.md` (loại trừ khối ví dụ fenced code): `Done=27`, `Todo=12`, `Total=39`, khớp tuyệt đối 2 bảng `Progress Summary` (`27 / 39`, `69%`).
  - `git status --short docs/logs/ .agents/`: chỉ chạm `docs/logs/workload-checklist.md`, `docs/logs/tv1/{changelog,codebase-log}.md` và `.agents/` (không chạm file `FROZEN` hay `tv2..4/`); không sửa mã Java nên không chạy `./mvnw test`.

---

## [LOG-TV1-026] Đẩy Dataset TN1 & chạy thu thập kết quả 4 vòng `full` trên Kaggle (`phase2-benchmark/results/tn1/`)

- **Timestamp:** 2026-12-16 03:05 → 04:32 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Đồng bộ đường dẫn `jars/tn1/`, đẩy Dataset lên Kaggle và chạy lần lượt 4 vòng TN1 (`base`, `v1_lock`, `v2_order`, `v3_retry`) ở profile `full`, export toàn bộ `4 × 6 = 24` file JSON phân tích về `phase2-benchmark/results/tn1/<round>/`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không chạm file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, hay mã nguồn Java.
  - Sửa `TN1_ROUND_JARS` trong `benchmark_runner.ipynb` và `$roundJarMap` trong `run-tn1-round.ps1` sang `tn1/application-v*.jar` khớp với thư mục staging `phase2-benchmark/dataset/jars/tn1/`.
  - Bổ sung `_resolve_dataset_dir()` và stage JAR về `/tmp/byteme-p2-jars` kèm `HOME`/`TMPDIR` trong `benchmark_runner.ipynb` để chạy ổn định trên mount `/kaggle/input/...`.
  - Xóa `__pycache__` trước khi đẩy Dataset (`kaggle datasets version -r tar`), sau đó chạy tuần tự 4 vòng `full` qua `run-tn1-round.ps1 -Push -Wait`.
- **Planned / Changed Files:**
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[MODIFY]` `phase2-benchmark/scripts/run-tn1-round.ps1`
  - `[NEW]` `phase2-benchmark/results/tn1/{base,v1_lock,v2_order,v3_retry}/{run_result,http_metrics,baseline_state,post_state,telemetry_samples,env_readiness}.json` (`24` file)
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật `phase2-benchmark/kernel/benchmark_runner.ipynb`: bổ sung `_resolve_dataset_dir()`, `JARS_DIR = /tmp/byteme-p2-jars`, `_stage_local_jar()`, và truyền `HOME`/`TMPDIR` vào tiến trình Java SUT.
  - Chạy đủ `4` vòng `full` (`base`, `v1_lock`, `v2_order`, `v3_retry`) trên Kaggle CPU với `1 vòng = 1 file .jar` và export đủ `4 × 6 = 24` file JSON phân tích về `phase2-benchmark/results/tn1/<round>/`.
- **Verification:**
  - Kiểm toán `24/24` JSON trên `phase2-benchmark/results/tn1/{base,v1_lock,v2_order,v3_retry}/`: mỗi vòng có đúng `6/6` file, `env_readiness.json.backend_jar` khớp 1-1 `tn1/application-v0-base.jar`..`application-v3-retry.jar`, `k6_returncode == 0`, `dropped_iterations == 0`, `setup_warnings == []`, tổng `157,021` request khớp `backend_biz_reqs / k6 == 1.0000` (`diff=+0`).

---

## [LOG-TV1-025] Chạy TN1 theo từng vòng (1 vòng = 1 JAR) & script export kết quả về `phase2-benchmark/results/tn1/`

- **Timestamp:** 2026-12-16 02:58 → 03:02 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Sửa quy trình kiểm thử TN1 để mỗi lần chạy tương ứng 1 vòng (`1 vòng = 1 file .jar`) và export 6 file JSON số liệu phân tích về `phase2-benchmark/results/tn1/<round>/`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không chạm file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, hay mã nguồn Java.
  - Thêm ánh xạ `TN1_ROUND_JARS` (`base → application-v0-base.jar`, `v1_lock → application-v1-lock.jar`, `v2_order → application-v2-order.jar`, `v3_retry → application-v3-retry.jar`) tại Mục `0` của `benchmark_runner.ipynb`, đặt `TN1_PROFILE` mặc định `"full"`, chuyển `KEYS_DIR`/`BIN_DIR`/`LOGS_DIR` sang `/tmp/byteme-p2-*`, ghi `env_readiness.json` vào `/kaggle/working/artifacts/tn1/<round>/`, và gọi `stop_sut()` ở Mục `4`.
  - Tạo `phase2-benchmark/scripts/run-tn1-round.ps1` hỗ trợ đổi vòng, `-Push`/`-Wait` (tùy chọn) và export đúng 6 file JSON phân tích về `phase2-benchmark/results/tn1/<round>/` kèm kiểm tra khớp `round`.
- **Planned / Changed Files:**
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[NEW]` `phase2-benchmark/scripts/run-tn1-round.ps1`
  - `[NEW]` `phase2-benchmark/results/tn1/.gitkeep`
  - `[MODIFY]` `phase2-benchmark/README.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật `phase2-benchmark/kernel/benchmark_runner.ipynb`: thêm `TN1_ROUND_JARS`, `TN1_ROUND` (mặc định `"base"`), `TN1_PROFILE` (mặc định `"full"`), tự suy ra `BACKEND_JAR_NAME` theo vòng, chuyển `KEYS_DIR`/`BIN_DIR`/`LOGS_DIR` sang `/tmp/byteme-p2-*`, ghi `env_readiness.json` vào `TN1_OUTPUT_DIR`, dùng nguồn chân lý duy nhất `CONFIG["TN1_ROUND"]`/`CONFIG["TN1_PROFILE"]` tại Mục `3`, gọi `stop_sut()` và kiểm tra đủ 6 file JSON phân tích tại Mục `4`.
  - Tạo `phase2-benchmark/scripts/run-tn1-round.ps1` (hỗ trợ `-Round`, `-Profile`, `-Push`, `-Wait`, `-ExportOnly`, `-SourceDir`, `-ResultsRoot`), đối chiếu `run_result.json.round == $Round` và chỉ copy đúng 6 file JSON phân tích về `phase2-benchmark/results/tn1/<round>/`.
  - Tạo `phase2-benchmark/results/tn1/.gitkeep` và cập nhật hướng dẫn tương ứng trong `phase2-benchmark/README.md`.
- **Verification:**
  - Audit `phase2-benchmark/kernel/benchmark_runner.ipynb` (`nbformat 4.5`, `ast.parse`): `NOTEBOOK_1ROUND_1JAR_AUDIT_OK cells=15` (xác nhận đủ 4 ánh xạ `TN1_ROUND_JARS`, `TN1_PROFILE="full"`, `/tmp/byteme-p2-*`, `stop_sut()`, 6 file JSON phân tích).
  - PowerShell `Language.Parser::ParseFile` trên `phase2-benchmark/scripts/run-tn1-round.ps1`: `PS1_PARSER_OK` (`0` lỗi cú pháp).
  - Dry-run `run-tn1-round.ps1` trên mock output cục bộ: `DRYRUN_EXPORT_6_JSON_OK` (chỉ copy đúng 6 file JSON phân tích, bỏ qua `k6_stdout.log` & `private.pem`) và `DRYRUN_ROUND_MISMATCH_BLOCKED_OK` (chặn lỗi khi `run_result.json.round` không khớp `-Round`).
  - `git status --short docs/logs/`: chỉ chạm `docs/logs/tv1/changelog.md` và `docs/logs/tv1/codebase-log.md`. Không sửa mã Java nên không chạy `./mvnw test`; chưa push/chạy Kaggle.

---

## [LOG-TV1-024] Gỡ kịch bản tiêm lỗi lock-timeout (`v2_timeout`/`v3_timeout`) khỏi bộ TN1

- **Timestamp:** 2026-12-16 02:48 → 02:51 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Gỡ bỏ kịch bản tiêm lỗi lock-timeout (`v2_timeout`, `v3_timeout` và hướng dẫn hạ `innodb_lock_wait_timeout = 1–2s`) khỏi bộ TN1 vì phạm vi dự án không thực hiện các kịch bản tiêm lỗi.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không chạm các file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, `common/db.py` hay mã nguồn Java.
  - Thu hẹp `ROUND_CHOICES` trong `runner_tn1.py` về 4 vòng chuẩn `("base", "v1_lock", "v2_order", "v3_retry")`.
  - Giữ nguyên tham số hạ tầng `INNODB_LOCK_WAIT_TIMEOUT` (`50s` cố định) trong `benchmark_runner.ipynb` và `common/db.py`, chỉ bỏ nhãn `v2_timeout`/`v3_timeout` và hướng dẫn hạ timeout `1–2s`.
  - Đồng bộ lại `tn1-concurrency-retry-spec.md`, `note.md` (Mục `4.2`) và `phase2-benchmark-metrics-report.md` (Mục `2.3`).
- **Planned / Changed Files:**
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py`
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[MODIFY]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/ThiNghiem/note.md`
  - `[MODIFY]` `docs/ThiNghiem/phase2-benchmark-metrics-report.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật `ROUND_CHOICES = ("base", "v1_lock", "v2_order", "v3_retry")` trong `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py`.
  - Gỡ câu hướng dẫn hạ `INNODB_LOCK_WAIT_TIMEOUT` xuống `1–2s` ở cell `sec-0-config` và bỏ `v2_timeout | v3_timeout` khỏi comment `# Supported TN1 rounds` ở cell `code-3-1-run-tn1` trong `phase2-benchmark/kernel/benchmark_runner.ipynb` (giữ nguyên cấu hình `INNODB_LOCK_WAIT_TIMEOUT=50` và `common/db.py`).
  - Cập nhật `docs/ThiNghiem/tn1-concurrency-retry-spec.md` (Mục `1.2` và `2`), `docs/ThiNghiem/note.md` (Mục `4.2` chốt phạm vi không tiêm lỗi lock-timeout) và `docs/ThiNghiem/phase2-benchmark-metrics-report.md` (Mục `2.3`).
- **Verification:**
  - `python -m py_compile phase2-benchmark\dataset\scripts\tn1\runner_tn1.py`: exit `0`.
  - Dry-run CLI `runner_tn1.parse_args` (stub `pymysql`, `redis`, `requests` trong `sys.modules` vì môi trường cục bộ không cài `pymysql`): `RUNNER_TN1_CHOICES_OK` (`ROUND_CHOICES == ('base', 'v1_lock', 'v2_order', 'v3_retry')`, nhận đủ 4 vòng, từ chối `v2_timeout` & `v3_timeout`).
  - Notebook JSON & AST check (`benchmark_runner.ipynb`): `NOTEBOOK_AST_OK cells= 15` (`nbformat 4.5`).
  - `Select-String` (`v2_timeout|v3_timeout|tiêm lỗi`) trên 4 file `runner_tn1.py`, `benchmark_runner.ipynb`, `tn1-concurrency-retry-spec.md`, `phase2-benchmark-metrics-report.md`: `GREP_4_FILES_CLEAN_OK` (`0` kết quả; riêng `docs/ThiNghiem/note.md` chủ đích ghi nhận phạm vi không thực hiện kịch bản tiêm lỗi).
  - `git status --short docs/logs/`: chỉ chạm `docs/logs/tv1/changelog.md` và `docs/logs/tv1/codebase-log.md`. Không sửa mã Java/cấu hình ứng dụng nên không chạy `./mvnw test`.

---

## [LOG-TV1-023] Tạo 4 nhánh code (`tn1/v0-base`, `tn1/v1-lock`, `tn1/v2-order`, `tn1/v3-retry`) & build 4 file JAR cho thí nghiệm TN1

- **Timestamp:** 2026-12-16 02:35 → 02:44 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`) & `be5eb8a` (nhánh `phase1-baseline`)
- **Request:** Tạo 4 nhánh Git local tương ứng 4 vòng của thí nghiệm TN1 (`Base → +2.1 → +2.2 → +2.3` trong `docs/ThiNghiem/tn1-concurrency-retry-spec.md`), loại bỏ file không liên quan (kaggle/phase2-benchmark/docs/...) và build 4 file JAR phục vụ kiểm thử.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa `docs/logs/changelog.md`, `docs/logs/codebase-log.md`, `docs/logs/workload-checklist.md`, hoặc `docs/logs/tv2..4/`.
  - Dùng `git worktree` tạm ngoài repo (`scratch/worktrees/`) để giữ nguyên working tree nhánh `lam` đang mở; không push 4 nhánh lên `origin`.
  - Xây dựng lũy tiến từ `phase1-baseline`: `tn1/v0-base` (gắn `exception.md` RFC 9110 `GlobalErrors`/`ErrorCodes` + mở `/actuator/metrics` cho `ADMIN` + bật `server.tomcat.mbeanregistry.enabled`, 0 sửa `service/`/`repository/`) → `tn1/v1-lock` (`+2.1` Pessimistic Locking `User → Cart`, `Food`, `Order`, chưa sort `foodId`) → `tn1/v2-order` (`+2.2` Global Lock Ordering `foodId ASC`) → `tn1/v3-retry` (mã nguồn backend hiện tại trên `lam`, bỏ file không liên quan, giữ `gatekeeper/src/main/resources/application.yml` cho `RetryPolicyTest`).
  - Đóng gói 4 JAR vào `phase2-benchmark/dataset/jars/` (`application-v0-base.jar`, `application-v1-lock.jar`, `application-v2-order.jar`, `application-v3-retry.jar`), giữ nguyên `application.jar` và `gatekeeper.jar` hiện có.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[LOCAL BRANCHES]` `tn1/v0-base` (`55dcbf1`), `tn1/v1-lock` (`0dc2432`), `tn1/v2-order` (`e96ea04`), `tn1/v3-retry` (`5ff70da`)
  - `[STAGED ARTIFACTS (gitignored)]` `phase2-benchmark/dataset/jars/application-v{0-base,1-lock,2-order,3-retry}.jar`
- **Summary of Changes:**
  - **`tn1/v0-base` (`55dcbf1`, từ `be5eb8a`):** Xóa `kaggle/`, `docs/`, `scripts/`, `Dockerfile`, `compose.yaml`, `.dockerignore`, `.env.example`, `README.md`, `package-lock.json`; thêm `ErrorCodes.java`, cập nhật `GlobalErrors.java` theo `docs/ThiNghiem/exception.md`, mở `/actuator/metrics/**` (`ADMIN`) trong `SecurityConfiguration.java`, bật `tomcat.mbeanregistry` + `health,metrics` trong `application.yml`, và thêm `GlobalErrorsTest.java` (`0` thay đổi ở `service/` và `repository/`).
  - **`tn1/v1-lock` (`0dc2432`, từ `55dcbf1`):** Bổ sung `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`findByIdForUpdate` / `findByUserIdForUpdate`) cho `UserRepository`, `CartRepository`, `FoodRepository`, `OrderRepository`; cập nhật `CartService` (`User → Cart` ở `addToCart`, khóa ghi giỏ hàng & checkout), `FoodService` (`findFoodForUpdate`), `OrderService` (`findByIdForUpdate` ở `cancel`/`updateStatus`/`confirm`, giữ nguyên thứ tự chưa sort `foodId`), và đồng bộ stub mock trong `FoodServiceTest`, `OrderServiceTest`.
  - **`tn1/v2-order` (`e96ea04`, từ `0dc2432`):** Chuẩn hóa khóa món theo `foodId` tăng dần trong `OrderService.create` (khóa trước `orders.save`) và `OrderService.moveTo` (nhánh `CANCELLED`), cập nhật 2 bài test thứ tự tăng dần trong `OrderServiceTest`.
  - **`tn1/v3-retry` (`5ff70da`, từ `lam` `d1b8e7d` + working tree):** Đồng bộ toàn bộ thay đổi mã nguồn/cấu hình/test hiện tại trên `lam`, xóa `kaggle/`, `docs/`, `scripts/`, `zap/`, `Dockerfile`, `compose.yaml`, `.dockerignore`, `.env.example`, `README.md`, `AGENTS.md`, `GEMINI.md`, `package-lock.json` và mã/test `gatekeeper/` (chỉ giữ `gatekeeper/src/main/resources/application.yml` để `RetryPolicyTest` xác minh cấu hình tắt edge retry).
- **Verification:**
  - **`tn1/v0-base` (`55dcbf1`):** `git diff --stat phase1-baseline -- src/main/java/org/example/service src/main/java/org/example/repository` rỗng; `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` pass **`65/65`** (`ArchitectureTest` `5/5`, `GlobalErrorsTest` `7/7`, `OrderServiceTest` `10/10`, `FoodServiceTest` `11/11`, `OrderWebTest` `10/10`, `FoodCartSecurityTest` `9/9`, `AuthWebAndServiceTest` `8/8`, `AdaptersTest` `2/2`, `RateLimiterTest` `2/2`, `LoginIpFilterTest` `1/1`); `.\mvnw.cmd -DskipTests clean package` tạo `application-v0-base.jar` (`66,984,486` bytes, SHA-256 `6DD7EBA06D5D6130...`).
  - **`tn1/v1-lock` (`0dc2432`):** `git diff --stat tn1/v0-base` chỉ chạm 4 repo + 3 service + 2 test; `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` pass **`65/65`** (`ArchitectureTest` `5/5`); `.\mvnw.cmd -DskipTests clean package` tạo `application-v1-lock.jar` (`66,985,229` bytes, SHA-256 `64A3DBB7D7301007...`).
  - **`tn1/v2-order` (`e96ea04`):** `git diff --stat tn1/v1-lock` chỉ chạm `OrderService.java` & `OrderServiceTest.java`; `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` pass **`65/65`** (`ArchitectureTest` `5/5`); `.\mvnw.cmd -DskipTests clean package` tạo `application-v2-order.jar` (`66,985,435` bytes, SHA-256 `4C724BCF01CD9933...`).
  - **`tn1/v3-retry` (`5ff70da`):** `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuCacheRedisTest,!OrderConcurrencyTest"` pass **`115/115`** (`ArchitectureTest` `5/5`, `GlobalErrorsTest` `7/7`, `Phase2ContractsTest` `6/6`, `RetryPolicyTest` `9/9`, ...); `.\mvnw.cmd -DskipTests clean package` tạo `application-v3-retry.jar` (`76,368,195` bytes, SHA-256 `4BA4D412223A9A7D...`).
  - *Ghi chú phạm vi:* Docker Desktop đang tắt tại máy cục bộ nên các bài test Testcontainers (`*IntegrationTest`, `DatabaseDesignTests`, `AuthResilienceTest`, `MenuCacheAndQueryTest`, `MenuCacheRedisTest`, `OrderConcurrencyTest`) được loại trừ theo quy tắc `AGENTS.md`. Đã gỡ worktree tạm (`git worktree list` chỉ còn repo chính `lam`), và `git status -s docs/logs/` chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md`.

---

## [LOG-TV1-022] Chạy kiểm thử thực tế TN1 (`v3_retry`, `smoke`) trên Kaggle với JAR build từ nhánh `lam` (chưa lưu kết quả)

- **Timestamp:** 2026-12-16 02:11 (+07:00)
- **Status:** `IN_PROGRESS`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Build lại JAR từ mã nguồn hiện tại trên nhánh `lam`, đóng gói dataset Phase 2 và chạy kiểm thử thực tế `TN1` (`v3_retry`, `smoke` `5 VUs / 25s`) trên Kaggle, tải output về thư mục tạm để phân tích (không lưu báo cáo kết quả vào repo).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`).
  - Đặt tạm mặc định `TN1_PROFILE = os.environ.get("BYTEME_TN1_PROFILE", "smoke")` trong `benchmark_runner.ipynb` (`code-3-1-run-tn1`) cho lượt chạy kiểm thử trên Kaggle.
  - Đóng gói `application.jar`, `gatekeeper.jar`, `k6 v0.54.0`, `schema.sql`, `tn1-seed.sql`, `scripts/` bằng `prepare-dataset.ps1`, đẩy lên Kaggle Dataset & Kernel, tải output về `scratch/` để phân tích, không lưu kết quả vào `kaggle/results/` hay `phase2-benchmark/results/`.
- **Planned / Changed Files:**
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb` (`code-3-1-run-tn1`: mặc định `TN1_PROFILE = "smoke"`)
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`

---

## [LOG-TV1-021] Tách thư viện dùng chung `scripts/common/` cho `TN1..TN4`, tái sử dụng reset DB/Redis với Notebook & gọn Telemetry/k6

- **Timestamp:** 2026-12-16 01:06 → 01:59 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Tách phần framework dùng chung ra `phase2-benchmark/dataset/scripts/common/` (`k6_common.js`, `db.py`, `auth.py`, `telemetry.py`, `k6_runner.py`, `__init__.py`), loại bỏ trùng lặp reset DB/Redis & `INNODB_METRICS` giữa `benchmark_runner.ipynb` (Mục 2) và `runner_tn1.py` bằng `common/db.py`, bỏ regex parse `vmstat` trong `TelemetrySampler` (giữ poll Actuator + delta `post - pre` + ghi log OS thô), dùng `ENDPOINT_DEFS` gọn trong `k6_tn1.js`, và cập nhật skill `k6-create/SKILL.md`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, hay mã nguồn Java.
  - Tách 6 module vào `phase2-benchmark/dataset/scripts/common/`: `__init__.py`, `k6_common.js`, `db.py`, `auth.py`, `telemetry.py`, `k6_runner.py` để `TN1..TN4` và Kaggle Notebook cùng dùng chung.
  - `code-2-1-reset-db` trong `benchmark_runner.ipynb` và `runner_tn1.py` cùng import `reset_db_and_redis` & `capture_db_snapshot` từ `common.db` (giữ nguyên hàm `reset_database_and_redis(lock_wait_timeout=None)` trong notebook và vẫn chạy CLI độc lập).
  - `TelemetrySampler` giữ poll Actuator nền + `compute_actuator_delta` (`post - pre`) + ghi file log thô (`os_vmstat.log`, `os_pidstat.log` nếu có), bỏ `_parse_vmstat_iowait` và trường `os_vmstat`, thay bằng `os_logs`.
- **Planned / Changed Files:**
  - `[NEW]` `phase2-benchmark/dataset/scripts/common/__init__.py` (`1` dòng)
  - `[NEW]` `phase2-benchmark/dataset/scripts/common/k6_common.js` (`262` dòng)
  - `[NEW]` `phase2-benchmark/dataset/scripts/common/db.py` (`187` dòng)
  - `[NEW]` `phase2-benchmark/dataset/scripts/common/auth.py` (`45` dòng)
  - `[NEW]` `phase2-benchmark/dataset/scripts/common/telemetry.py` (`169` dòng)
  - `[NEW]` `phase2-benchmark/dataset/scripts/common/k6_runner.py` (`118` dòng)
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js` (`444 -> 249` dòng)
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py` (`644 -> 269` dòng)
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb` (`code-2-1-reset-db` `+29/-70` dòng & `sec-3-orchestration`)
  - `[MODIFY]` `phase2-benchmark/README.md`
  - `[MODIFY]` `C:\Users\tuanl\.gemini\config\skills\k6-create\SKILL.md` (`131` dòng)
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tạo 6 module dùng chung dưới `phase2-benchmark/dataset/scripts/common/` (`__init__.py`, `k6_common.js`, `db.py`, `auth.py`, `telemetry.py`, `k6_runner.py`), tập trung `EP_METRICS`, `ERROR_MAP`, `ENDPOINT_DEFS` (`api.call`/`api.batch`), kết nối/reset DB & Redis + `INNODB_METRICS`, đăng nhập JWT `0600`, `TelemetrySampler` (chỉ poll Actuator + delta `post - pre` + log OS thô không regex parse) và runner `k6`.
  - Rút gọn `k6_tn1.js` (`444 -> 249` dòng) và `runner_tn1.py` (`644 -> 269` dòng) thành mô-đun mỏng đặc thù `TN1` (`FOOD_METADATA`, `ERROR_MAP`, `ENDPOINT_DEFS`, `Average-Load`/`smoke` và 5 kiểm tra SQL sống `check_db_integrity`).
  - Refactor cell `code-2-1-reset-db` trong `benchmark_runner.ipynb` tái sử dụng trực tiếp `reset_db_and_redis` và `capture_db_snapshot` từ `common.db` (xóa code SQL/monitor reset trùng lặp, giữ nguyên các cell Mục `0`, `1`, `2.2`, `2.3`, `3.1`, `4`), đồng bộ `phase2-benchmark/README.md` và cập nhật `k6-create/SKILL.md`.
- **Verification:**
  - `python -m py_compile` pass `6/6` file `.py`; `node --input-type=module --check` pass `2/2` file `.js` (`PY_MODULAR_AUDIT_OK`, `K6_JS_MODULAR_OK`).
  - Dry-run unit tests với mock `pymysql`/`redis`/`requests` (`RUNNER_MODULAR_UNIT_OK`), audit `benchmark_runner.ipynb` (`NOTEBOOK_MODULAR_OK`: `nbformat 4.5`, `15` cells, AST pass, `code-2-1-reset-db` import `common.db`), và audit `README.md` + `SKILL.md` (`README_AND_SKILL_OK links=20 broken=0 skill_lines=131`).
  - `k6.exe v0.54.0 inspect -e TOKENS_FILE=... -e PROFILE=smoke k6_tn1.js` trả `k6_inspect_rc=0` (xác nhận resolve `../common/k6_common.js`, `loadTokens`, `createCollector`, `tn1_smoke`, `"thresholds": null`).
  - Chạy thực tế `runner_tn1.py` + `k6.exe` (`smoke` `5 VUs / 25s`) trên HTTP stub cục bộ (`--skip-db-reset --skip-db-verify`): `exit_code=0`, `k6_returncode=0`, `dropped_iterations=0`, `http_reqs_total=2711`, `order_create_201_total=377`, cả `9/9` endpoint đều có `count > 0` (`cart_add=1116`, `cart_update=43`, `cart_remove=84`, `order_create=418`, `order_cancel=277`, `order_confirm=383`, `order_update_status=258`, `food_update=88`, `food_delete=44`), `http_fail_rate=0.0`, `check_pass_rate=1.0`, `tx_unknown_error_total=0`, `retry_delta.byteme.retry.attempts=5.0`, `os_logs=[]`, `.tokens.tmp.json` tự xóa sạch (`LIVE_K6_STUB_SMOKE_OK`).
  - *Ghi chú phạm vi:* Docker Desktop đang tắt tại máy cục bộ nên không chạy lại MySQL/Redis/JVM live `smoke` (hạ tầng & `check_db_integrity` DB thật trên nhánh `lam` đã nghiệm thu ở `LOG-TV1-019`); không sửa mã Java nên không chạy lại `./mvnw test`.

---

## [LOG-TV1-020] Chuyển bộ TN1 sang thu thập số liệu thuần (bỏ `thresholds`/`PASS-FAIL`, thêm `EP_METRICS` sửa `count`, rút gọn 5 kiểm tra SQL sống & xuất `run_result.json`)

- **Timestamp:** 2026-12-16 00:50 → 00:53 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Chuyển `k6_tn1.js`, `runner_tn1.py`, `benchmark_runner.ipynb` (Mục 4) và `phase2-benchmark/README.md` sang mô hình thu thập số liệu thô thuần túy không phán quyết `PASS`/`FAIL`, không `thresholds` k6, bổ sung `EP_METRICS` cho 9/9 endpoint (sửa đúng `count`), rút gọn còn 5 kiểm tra SQL sống trong `check_db_integrity`, và xuất `run_result.json` + `http_metrics.json`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, Mục `0–2` của `benchmark_runner.ipynb`, hay mã nguồn Java.
  - `k6_tn1.js`: bỏ `buildThresholds()`, `options.thresholds`, `collectFailedThresholds()`, `passed`, `overall_failed_thresholds`, `failed_thresholds`; thêm động `EP_METRICS` (`Trend` duration + `Rate` `http_fail` + `Rate` `check_ok`) cho 9/9 endpoint (lấy `count = passes + fails`, không ghi fake sample ở `setup()`), xuất `http_metrics.json` và giữ nguyên 100% mô hình tải `Average-Load` + `smoke`, ``http.url`...` ``, tag `{ endpoint }`, `ERROR_MAP`, `by_error_code`, `tx_*`, `order_create_201_total`, `dropped_iterations`.
  - `runner_tn1.py`: bỏ `evaluate_final_acceptance` và mọi phán quyết `PASS`/`FAIL`/`INVALID_LOAD_GENERATOR`; rút gọn `verify_db_invariants` → `check_db_integrity` chỉ giữ 5 kiểm tra SQL sống (`no_negative_stock`, `stock_conservation`, `orders_match_k6_201`, `unique_cart_per_user`, `order_lifecycle_integrity`); xuất `run_result.json` + `http_metrics.json`, chỉ trả exit `0` khi `k6_returncode == 0` và đọc được `http_metrics.json`.
  - Đồng bộ Mục `4` (`sec-4-telemetry` & `code-4-1-report-tn1`) trong `benchmark_runner.ipynb` và `phase2-benchmark/README.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py`
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[MODIFY]` `phase2-benchmark/README.md`
- **Summary of Changes:**
  - Cập nhật `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js`: bỏ toàn bộ `thresholds` và trường phán quyết `passed`, tạo động `EP_METRICS` (`Trend` + 2 `Rate`) ghi trực tiếp trong `classifyAndCheck`, tính `count = checkPasses + checkFails`, xuất `http_metrics.json` qua `handleSummary(data)` và giữ nguyên 100% mô hình tải + 9/9 endpoint + `ERROR_MAP`.
  - Cập nhật `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py`: bỏ `evaluate_final_acceptance` và `zero_internal_server_error`, đổi `verify_db_invariants` thành `check_db_integrity` (5 kiểm tra SQL sống thuần số liệu), thêm `build_run_result` xuất `run_result.json` + `http_metrics.json`, trả exit `0` khi thu thập hoàn tất (`k6_returncode == 0` và đọc được `http_metrics.json`).
  - Rút gọn nhẹ Mục `4` (`sec-4-telemetry`, `code-4-1-report-tn1`) và cập nhật mô tả tại `sec-3-orchestration` trong `phase2-benchmark/kernel/benchmark_runner.ipynb` (giữ nguyên Mục `0–2`); đồng bộ `phase2-benchmark/README.md` sang `run_result.json` & `http_metrics.json`.
- **Verification:**
  - `python -m py_compile phase2-benchmark/dataset/scripts/tn1/runner_tn1.py` & audit ký hiệu (`PY_COLLECTOR_AUDIT_OK`: không còn `evaluate_final_acceptance`, `verify_db_invariants`, `zero_internal_server_error`, `INVALID_LOAD_GENERATOR`, `final_acceptance.json`, `http_acceptance.json`).
  - `node --input-type=module --check` trên `k6_tn1.js` (`rc=0`) & audit (`K6_JS_RAW_METRICS_OK`: có `EP_METRICS`, `Trend`, `Rate`, `count = checkPasses + checkFails`, `http_metrics.json`, 9/9 endpoint, `http.url`, Average-Load `0→55→55→0`; `0` `thresholds`/`buildThresholds`/`group(`).
  - Dry-run unit tests với mock `pymysql`/`redis` (`RUNNER_PURE_COLLECTOR_OK`): `check_db_integrity` trả đúng 5 key SQL sống, `build_run_result` trả đủ schema `run_result.json` + exit `0`/`1`, mock `main()` xuất `run_result.json` + `http_metrics.json` với `retry_delta` và xóa `.tokens.tmp.json`.
  - `benchmark_runner.ipynb`: `nbformat 4.5`, `15` cells, AST pass (`NOTEBOOK_PURE_COLLECTOR_OK`); `README.md` `15/15` link hợp lệ (`README_LINKS_OK`); `git status -s docs/logs/` chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md`. Không sửa mã Java/cấu hình ứng dụng nên không chạy lại `./mvnw test`.

---

## [LOG-TV1-019] Nghiệm thu thực tế bộ kiểm thử TN1 (`smoke` 5 VUs/25s & `full` Average-Load 55 VUs/3m) trên nhánh `lam`

- **Timestamp:** 2026-12-16 00:35 → 00:41 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Nghiệm thu thực tế bằng cách chạy bộ kiểm thử TN1 (`runner_tn1.py` + `k6_tn1.js`) với mã nguồn đang chạy trên nhánh `lam` hiện tại (`smoke` 5 VUs/25s rồi `full` Average-Load 55 VUs/3m).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`.
  - Dựng hạ tầng tạm tách biệt trong Docker (`byteme-tn1-mysql` MySQL `8.4` cổng `13306` bật `INNODB_METRICS`, `byteme-tn1-redis` Redis `7-alpine` cổng `16379`) và build `target/application.jar` mới nhất từ nhánh `lam` chạy `direct` trên `:18080` (`BYTEME_CACHE_ENABLED=false`, `BYTEME_RATE_LIMIT_REDIS_ENABLED=false`, `AUTH_LOGIN_IP_LIMIT=10000`, `SERVER_TOMCAT_MBEANREGISTRY_ENABLED=true`).
  - Cài `venv` (`pymysql`, `redis`, `requests`) và `k6 v0.54.0` Windows + lưu toàn bộ artifact chạy vào thư mục scratch ngoài repo, sau đó dọn sạch tiến trình JVM và container tạm.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/changelog.md`
- **Summary of Changes:**
  - Build `target/application.jar` (`.\mvnw.cmd -DskipTests package`, JDK `temurin-21.0.12.1`) từ nhánh `lam`, dựng Docker `mysql:8.4` + `redis:7-alpine` tạm, chạy trọn vẹn 2 lượt nghiệm thu thực tế (`smoke` rồi `full`), thu thập `final_acceptance.json` & `http_acceptance.json`, và dọn sạch JVM daemon + 2 container Docker tạm.
- **Verification:**
  - **Lượt 1 (`smoke` — `5 VUs`, `25s`):** `status=PASS`, `exit_code=0`, `k6_rc=0`, `dropped_iterations=0`, `http_reqs_total=1224` (`tx_success=1041`, `tx_rejected_expected=183` gồm `400_EMPTY_CART=3`, `404_CART_ITEM_NOT_FOUND=10`, `409_INVALID_ORDER_TRANSITION=170`; `500_INTERNAL_ERROR=0`, `tx_unknown_error_total=0`), `orders_match_k6_201`: `181 == 181`, `6/6` bất biến DB `passed=true`, `9/9` endpoint pass (`http_fail_rate=0`, `check_pass_rate=1.0`), `db_delta.lock_deadlocks=1` được phục hồi trọn vẹn (`retry_delta`: `attempts=1.0`, `succeeded=1.0`, `409_DB_DEADLOCK=0`).
  - **Lượt 2 (`full` Average-Load — `0→55→55→0 VUs`, `3m`):** `status=PASS`, `exit_code=0`, `k6_rc=0`, `dropped_iterations=0`, `http_reqs_total=22300` (`tx_success=18531`, `tx_rejected_expected=3769` gồm `400_EMPTY_CART=10`, `404_CART_ITEM_NOT_FOUND=90`, `409_INSUFFICIENT_STOCK=2269`, `409_INVALID_ORDER_TRANSITION=1400`; mọi lỗi kỹ thuật `409_CONFLICT`/`409_DB_DEADLOCK`/`503_DB_*`/`500_INTERNAL_ERROR` đều bằng `0`), `orders_match_k6_201`: `1578 == 1578`, `6/6` bất biến DB `passed=true` (tồn kho món `1`: `150→8` đã đặt `142`; món `2`: `150→0` đã đặt `150`; món `3`: `150→5` đã đặt `145`; món `4`: `100→100`; món `5,6`: `200→200`; `diff=0` mọi món), `9/9` endpoint đạt SLA (`order_create p95=935.286ms / p99=1061.483ms`, `order_update_status p95=947.751ms / p99=1111.355ms`, tất cả `< 1500ms / < 3000ms`, `http_fail_rate=0`, `check_pass_rate=1.0`), `db_delta`: `Innodb_row_lock_waits=14013`, `lock_deadlocks=15`, `lock_timeouts=0`, `retry_delta`: `attempts=15.0`, `succeeded=15.0`, `peak_tomcat_threads_busy=74.0`, `peak_hikaricp_connections_active=10.0`, `peak_hikaricp_connections_pending=64.0`, `http_server_requests_delta=23821.0`.
  - **Dọn dẹp & Phân vùng Log:** Đã dừng JVM daemon và xóa `byteme-tn1-mysql` + `byteme-tn1-redis` (`docker ps` sạch); `git status -s docs/logs/` chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md`.

---

## [LOG-TV1-018] Refactor rút gọn `k6_tn1.js` & `runner_tn1.py` (`ERROR_MAP`, `callApi`, env-fallback CLI, bỏ `build_round_diagnosis`, delta `byteme.retry.*`)

- **Timestamp:** 2026-12-16 00:30 → 00:33 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Refactor rút gọn `k6_tn1.js` và `runner_tn1.py` nhưng giữ nguyên 100% toàn bộ chỉ số phân tích, sửa tính `byteme.retry.*` theo hiệu số `post - pre`, bỏ `build_round_diagnosis`, rút gọn cờ CLI kèm `os.getenv` fallback, và đồng bộ `benchmark_runner.ipynb` (Mục `3–4`).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, Mục `0–2` của `benchmark_runner.ipynb`, hay mã nguồn Java.
  - `k6_tn1.js`: sinh Counter động từ `ERROR_MAP`, dùng helper `callApi`/`batchApi`, bỏ toàn bộ `group(...)`, rút gọn `stdout`; giữ nguyên 100% 9/9 endpoint, `http.url`, tag `{ endpoint }`, `expectedStatuses`, `thresholds` V3, `p95`/`p99`/`p99.9`, `by_error_code`, `dropped_iterations` và exit code `99`.
  - `runner_tn1.py`: import trực tiếp `pymysql`/`redis`/`requests` (bỏ wrapper lazy-import), rút gọn còn 6 cờ CLI cốt lõi + `os.getenv(...)` cho cấu hình hạ tầng, bỏ `build_round_diagnosis`, và tính `byteme.retry.*` + `http.server.requests` theo hiệu số `post - pre` (`retry_delta`).
  - Đồng bộ `benchmark_runner.ipynb` (`code-3-1-run-tn1`, `sec-4-telemetry`, `code-4-1-report-tn1`) và `phase2-benchmark/README.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py`
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[MODIFY]` `phase2-benchmark/README.md`
- **Summary of Changes:**
  - Rút gọn `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js`: sinh `ERROR_COUNTERS` & `by_error_code` động từ `ERROR_MAP`, gom lệnh gọi HTTP + kiểm tra hợp đồng vào `callApi`/`batchApi`, bỏ `group(...)` và thu gọn `stdout` về 2–3 dòng; giữ nguyên toàn bộ 9/9 endpoint, ``http.url`...` ``, tag `{ endpoint }`, `http.expectedStatuses`, `thresholds` V3, `http_acceptance.json` và exit code `99`.
  - Rút gọn `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py`: `import pymysql`, `redis`, `requests` trực tiếp; gom tham số hạ tầng vào `load_runtime_config()` đọc `os.getenv(...)` với mặc định Kaggle và giữ 6 cờ CLI cốt lõi (`--base-url`, `--round`, `--profile`, `--output-dir`, `--skip-db-reset`, `--skip-db-verify`); bỏ `build_round_diagnosis`; bổ sung `compute_actuator_delta(pre_actuator, post_actuator)` tính `retry_delta` (`byteme.retry.*`) và `http_server_requests_delta` theo hiệu số `post - pre`.
  - Đồng bộ `code-3-1-run-tn1`, `sec-4-telemetry`, `code-4-1-report-tn1` trong `phase2-benchmark/kernel/benchmark_runner.ipynb` (giữ nguyên Mục `0–2`) và cập nhật hướng dẫn CLI/env trong `phase2-benchmark/README.md`.
- **Verification:**
  - `python -m py_compile phase2-benchmark/dataset/scripts/tn1/runner_tn1.py`, kiểm tra import trực tiếp & `--help` chỉ giữ 6 cờ CLI + `load_runtime_config()` đọc env fallback (`PY_CLI_AND_ENV_OK`).
  - `node --input-type=module --check` trên `k6_tn1.js` (`rc=0`) & audit hợp đồng refactor (`K6_JS_REFACTOR_OK`: `ERROR_MAP`, `ERROR_COUNTERS`, `callApi`, `batchApi`, `0` `group(`, 9/9 endpoint, `http.url`, `expectedStatuses`, `thresholds` V3, Average-Load `0→55→55→0`).
  - Dry-run unit tests (mock `pymysql`/`redis`): kiểm chứng `compute_actuator_delta` (`15-10=5`, đăng ký lần đầu `None→3=3`, Phase 1 `None→None=None`), 6 ca `evaluate_final_acceptance` (không có `round_diagnosis`), và mock `main()` ghi `retry_delta` chính xác + xóa `.tokens.tmp.json` (`RUNNER_REFACTOR_ALL_OK`).
  - `benchmark_runner.ipynb`: `nbformat 4.5`, `15` cells, AST pass (`NOTEBOOK_REFACTOR_OK`), `README.md` `15/15` link hợp lệ (`README_LINKS_OK`), `git status -s docs/logs/` chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md`. Không sửa mã Java/cấu hình ứng dụng nên không chạy lại `./mvnw test`.

---

## [LOG-TV1-017] Tạo bộ kiểm thử k6 & trình điều phối hộp trắng cho TN1 (Average-Load 55 VUs, 9/9 endpoint)

- **Timestamp:** 2026-12-16 00:15 → 00:22 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Tạo bộ kiểm thử hiệu năng & tranh chấp đồng thời cho TN1 (`docs/ThiNghiem/tn1-concurrency-retry-spec.md` & `docs/ThiNghiem/phase2-benchmark-metrics-report.md`) theo chuẩn `/k6-create`, mô hình Average-Load đơn giản hình thang 3 chặng (`55 VUs`).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, mã nguồn Java/cấu hình ứng dụng hay Mục `0–2` của `benchmark_runner.ipynb`.
  - Mô hình tải **Average-Load (Closed model, `ramping-vus`)**: `full` = `0 → 55 VUs` (30s) → giữ `55 VUs` (2m) → `55 → 0 VUs` (30s), tổng `3m` (`gracefulRampDown: 10s`); kèm profile `smoke` = `constant-vus` (`5 VUs`, `25s`). Chưa thiết lập cờ `--lock-wait-timeout` ở bản đầu, lưu ghi chú vào `docs/ThiNghiem/note.md` cho pha tiêm lỗi sau.
  - Phủ đủ **9/9 endpoint** bị ảnh hưởng trong **1 luồng thống nhất** gọi trực tiếp `:8080` (`0` HTTP retry), dùng ``http.url`...` `` và tag `{ endpoint: "..." }` trên mọi request/`check()`, tách Counter chuẩn (`tx_success_total`, `tx_rejected_expected_total`, `tx_unknown_error_total`, `order_create_201_total`) và bộ đếm theo `(HTTP Status, body.code)` chuẩn RFC 9110.
  - Khóa `options.thresholds` nghiêm ngặt chuẩn V3 (`p(95)<1500`, `p99<3000`, `http_req_failed rate==0`, `checks rate==1` cho từng endpoint; `500 == 0`, `CONFLICT == 0`, `DB_DEADLOCK == 0`, `DB_LOCK_TIMEOUT == 0`, `DB_POOL_EXHAUSTED == 0`; giữ exit code `99`), kết hợp `--round base|v1_lock|v2_order|v3_retry|v2_timeout|v3_timeout` để chẩn đoán đối chứng trong `final_acceptance.json`.
  - Lưu `k6_tn1.js` và `runner_tn1.py` tại `phase2-benchmark/dataset/scripts/tn1/` (điều phối trọn vẹn 3 pha, poll nền Actuator/OS, hậu kiểm 6 bất biến DB, hỗ trợ `--skip-db-reset` & `--skip-db-verify`, xuất artifact vào `/kaggle/working/artifacts/tn1/<round>/`), và nối Mục `3–4` vào `phase2-benchmark/kernel/benchmark_runner.ipynb`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[NEW]` `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js`
  - `[NEW]` `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py`
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[MODIFY]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/ThiNghiem/note.md`
  - `[MODIFY]` `phase2-benchmark/README.md`
- **Summary of Changes:**
  - Tạo `phase2-benchmark/dataset/scripts/tn1/k6_tn1.js`: kịch bản `Average-Load` hình thang 3 chặng `0→55→55→0 VUs` (`3m`) + `smoke` (`5 VUs`, `25s`), phủ 9/9 endpoint (`cart_add`, `cart_update`, `cart_remove`, `order_create`, `order_cancel`, `order_confirm`, `order_update_status`, `food_update`, `food_delete`) với ``http.url`...` ``, tag `{ endpoint }`, `http.expectedStatuses(200,201,204,400,404,409,503)`, tách Counter chuẩn `/k6-create` + bộ đếm `(status, body.code)` RFC 9110, `options.thresholds` chuẩn V3, và `handleSummary(data)` xuất `http_acceptance.json`.
  - Tạo `phase2-benchmark/dataset/scripts/tn1/runner_tn1.py`: CLI điều phối 3 pha (reset DB/Redis + snapshot + đăng nhập 58 tài khoản ra `.tokens.tmp.json` quyền `0600` và xóa trong `finally`; chạy `k6` + poll nền 1s `/actuator/metrics/*` + `vmstat`/`pidstat`; kiểm chứng 6 bất biến SQL/Runtime + `INNODB_METRICS` delta + `round_diagnosis`), xuất `final_acceptance.json` và trả exit code `0`/`1`.
  - Nối Mục `3–4` (`code-3-1-run-tn1`, `code-4-1-report-tn1`) vào `phase2-benchmark/kernel/benchmark_runner.ipynb` (giữ nguyên toàn bộ Mục `0–2`).
  - Đồng bộ mô tả Average-Load tại `docs/ThiNghiem/tn1-concurrency-retry-spec.md`, bổ sung Mục `4` tại `docs/ThiNghiem/note.md` (chọn Average-Load 55 VUs & tạm hoãn `--lock-wait-timeout`), và cập nhật `phase2-benchmark/README.md`.
- **Verification:**
  - `python -m py_compile phase2-benchmark/dataset/scripts/tn1/runner_tn1.py` & `runner_tn1.py --help` (`PY_CLI_HELP_OK`; có `--skip-db-verify`, `--skip-db-reset`, `--round`, `--profile`, không có `--lock-wait-timeout`).
  - `node --input-type=module --check` trên `k6_tn1.js` (`rc=0`) & kiểm tra hợp đồng `/k6-create` (`K6_JS_CONTRACT_OK`: 9/9 endpoint, `http.url`, `expectedStatuses`, `tx_*`, `handleSummary`, Average-Load `0→55→55→0`, `0` import DB/Redis).
  - Dry-run unit tests (`RUNNER_DRYRUN_ALL_OK`): pass 8 kịch bản (`PASS` exit `0`, `--skip-db-verify` exit `0`, `INVALID_LOAD_GENERATOR` `dropped_iterations > 0` exit `1`, `k6 rc=99` exit `1`, `EXECUTION_ERROR` `rc=2` exit `1`, DB stock mismatch exit `1`, `round_diagnosis` cho `base`/`v1_lock`/`v2_order`/`v3_retry`, mock `main()` xóa sạch `.tokens.tmp.json` và ghi `final_acceptance.json`).
  - Kiểm tra `benchmark_runner.ipynb`: `nbformat 4.5` (`15` cells, Mục `0–2` giữ nguyên `11` cell đầu, `NOTEBOOK_AST_OK`).
  - Kiểm tra liên kết Markdown (`tn1-concurrency-retry-spec.md`: `31/31` ok; `note.md`: `9/9` ok; `phase2-benchmark/README.md`: `15/15` ok; `0` `file://`) và `git status -s docs/logs/` chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md`. Không sửa mã Java/cấu hình ứng dụng nên không chạy lại `./mvnw test`.

---

## [LOG-TV1-016] Chuẩn bị tiền điều kiện trước khi tạo bài test TN1 (Tomcat metric, đồng bộ đặc tả RFC 9110, SQL seed riêng và cell hạ tầng Kaggle)

- **Timestamp:** 2026-12-15 23:48 → 23:56 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Chuẩn bị các tiền điều kiện trước khi tạo bài test TN1 theo `docs/ThiNghiem/tn1-concurrency-retry-spec.md` và `docs/ThiNghiem/phase2-benchmark-metrics-report.md` (chưa tạo `k6/*.js` hay `runner*.py`, chưa build JAR, chưa tải `k6`, chưa push Kaggle, chưa sửa nhánh `phase1-baseline`).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, giữ nguyên các thay đổi sẵn có ngoài phạm vi trên working tree.
  - Bật `server.tomcat.mbeanregistry.enabled: ${SERVER_TOMCAT_MBEANREGISTRY_ENABLED:true}` trong `application.yml` để Actuator xuất `tomcat.threads.busy`, kiểm chứng trực tiếp trên Tomcat thật trong `AuthResilienceTest`.
  - Đồng bộ toàn bộ `docs/ThiNghiem/tn1-concurrency-retry-spec.md` theo quy chuẩn RFC 9110 & JSON `code` tách nguyên nhân gốc của `LOG-TV1-015` (`409 CONFLICT` / `409 DB_DEADLOCK` / `503 DB_LOCK_TIMEOUT` / `409 CONCURRENT_UPDATE` / `503 DB_*` + `byteme.retry.budget_rejected`, nghiệp vụ `400`/`404`/`409`, `500 INTERNAL_ERROR == 0`), cập nhật pool `55` customer chưa có giỏ và trỏ tới file seed tách riêng.
  - Tạo `phase2-benchmark/seeds/tn1-seed.sql` idempotent cho MySQL `8.4`: `58 users` `ACTIVE` (`1 ADMIN`, `2 EMPLOYEE`, `55 CUSTOMER`), `4 categories`, `6 foods` (món `[1,2,3]=150`, món `4=100` `ACTIVE`, món `[5,6]=200`), bảng `carts`/`cart_items`/`orders`/`order_items` rỗng `100%`.
  - Hoàn thiện Mục `0–2` trong `phase2-benchmark/kernel/benchmark_runner.ipynb` (cấu hình `CONFIG` hỗ trợ `direct`/`gatekeeper`, cài Java 21, MySQL `8.4.10` chính thức kiểm SHA-256 + `INNODB_METRICS`, Redis 7, `sysstat`/`vmstat`, cặp khóa RSA 2048-bit, helper `reset_database_and_redis`, `start_sut`/`stop_sut`, Healthcheck Parity & kiểm tra metric) và đồng bộ `phase2-benchmark/README.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[MODIFY]` `src/main/resources/application.yml`
  - `[MODIFY]` `src/test/java/org/example/AuthResilienceTest.java`
  - `[MODIFY]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[NEW]` `phase2-benchmark/seeds/tn1-seed.sql`
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[MODIFY]` `phase2-benchmark/README.md`
- **Summary of Changes:**
  - Bật `server.tomcat.mbeanregistry.enabled` trong `application.yml` và thêm test `actuatorExposesTomcatAndHikariMetricsForBenchmark()` vào `AuthResilienceTest.java`.
  - Đồng bộ toàn văn `docs/ThiNghiem/tn1-concurrency-retry-spec.md` (sơ đồ Mermaid, Mục `1.2`, Mục `1.3`, Mục `2`, Mục `3`) khớp với `GlobalErrors` (`LOG-TV1-015`), pool `55 CUSTOMER` chưa có giỏ, cấu hình `AUTH_LOGIN_IP_LIMIT=10000` & `SERVER_TOMCAT_MBEANREGISTRY_ENABLED=true`, và liên kết `docs/ThiNghiem/exception.md` + `phase2-benchmark/seeds/tn1-seed.sql`.
  - Tạo `phase2-benchmark/seeds/tn1-seed.sql` idempotent nạp sạch 7 bảng trên MySQL `8.4` (`58` users, `4` categories, `6` foods, `0` carts/orders).
  - Hoàn thiện 7 code cell thực thi thuộc Mục `0–2` trong `phase2-benchmark/kernel/benchmark_runner.ipynb` và cập nhật `phase2-benchmark/README.md`.
- **Verification:**
  - Full backend suite (`.\mvnw.cmd test` với JDK `temurin-21.0.12.1` + Docker Desktop `29.8.1` Testcontainers MySQL `8.4` & Redis `7-alpine`): **`Tests run: 171, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`), gồm `AuthResilienceTest` (`4/4` trên Tomcat thật xác minh `tomcat.threads.busy` & `hikaricp.connections.active` trả `200`), `ArchitectureTest` (`5/5`), `DatabaseDesignTests` (`11/11`), `GlobalErrorsTest` (`7/7`), `RetryPolicyTest` (`9/9`), `OrderConcurrencyTest` (`9/9`).
  - Kiểm chứng MySQL `8.4` thật (Docker `mysql:8.4`): chạy `schema.sql` + nạp `tn1-seed.sql` **2 lần liên tiếp** không lỗi (`58` users, `55` active customers, `2` active employees, `1` active admin, `0` carts/cart_items/orders/order_items, món `[1,2,3]=150`, món `4=100`, món `[5,6]=200`; `lock_deadlocks`/`lock_timeouts`/`lock_row_lock_time_max` trạng thái `enabled`).
  - Kiểm tra JSON & Python AST `phase2-benchmark/kernel/benchmark_runner.ipynb`: `nbformat 4.5` (`13` cells, `7` code cells, `0` lỗi cú pháp AST), `0` file `*.js`/`*.py` trong `phase2-benchmark/`.
  - Kiểm tra liên kết Markdown: `docs/ThiNghiem/tn1-concurrency-retry-spec.md` (`CheckedLinks=31 | Broken=0 | OutOfRange=0 | HasFileScheme=False`) và `phase2-benchmark/README.md` (`CheckedLinks=13 | Broken=0 | OutOfRange=0 | HasFileScheme=False`); `git status -s docs/logs/` chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md`.

---

## [LOG-TV1-015] Bổ sung phân loại exception DB Transient & Quá tải Pool (chuẩn RFC 9110 + JSON code tách nguyên nhân) và hướng dẫn cập nhật Phase 1

- **Timestamp:** 2026-12-15 23:31 → 23:39 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Bổ sung các exception phục vụ kiểm thử theo `docs/ThiNghiem/phase2-benchmark-metrics-report.md` với HTTP status theo quy chuẩn chung (RFC 9110) và chia tách JSON `code` theo nguyên nhân gốc, đồng thời tạo tài liệu hướng dẫn cập nhật code nhánh Phase 1 tại `docs/ThiNghiem/exception.md` để thu nhận bằng chứng đối chứng.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, giữ nguyên các thay đổi sẵn có ngoài phạm vi trên working tree.
  - Chuẩn hóa HTTP status theo RFC 9110 (`409` cho xung đột/ràng buộc/deadlock; `503` kèm `Retry-After: 1` & `Cache-Control: no-store` cho DB lock/query timeout & pool starvation; không dùng `504` ở origin backend) và tách rõ 6 mã lỗi mới trong `ErrorCodes` (`CONFLICT`, `DB_DEADLOCK`, `DB_LOCK_TIMEOUT`, `DB_QUERY_TIMEOUT`, `DB_POOL_EXHAUSTED`, `DB_TRANSIENT_FAILURE`) giữ nguyên 100% tương thích test & hợp đồng Phase 2 hiện có (`CONCURRENT_UPDATE`, `AUTH_BUSY`, `SERVICE_OVERLOADED`).
  - Duyệt toàn bộ cause chain (tối đa 10 tầng, chống vòng lặp `IdentityHashMap`) trong `GlobalErrors` với thứ tự ưu tiên từ cụ thể đến tổng quát (`1213/40001/Deadlock` → `1205/LockTimeout` → `QueryTimeout/SQLTimeout` → `Pool/SQLTransientConnection` → `TransientDataAccessResource` → `PessimisticLock`), bắt trọn wrapper (`AccountPersistenceException`, `JpaSystemException`, `RuntimeException`).
  - Đồng bộ `jakarta.persistence.QueryTimeoutException` vào `TransientRetryExecutor.isTransient`, không retry lỗi cạn pool HikariCP (fail-fast `503 DB_POOL_EXHAUSTED`).
  - Tạo `docs/ThiNghiem/exception.md` hướng dẫn áp dụng đồng bộ sang nhánh Phase 1 (`be5eb8a`) mà không thay đổi tầng service/repository của Base.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[MODIFY]` `src/main/java/org/example/shared/api/ErrorCodes.java`
  - `[MODIFY]` `src/main/java/org/example/common/GlobalErrors.java`
  - `[MODIFY]` `src/main/java/org/example/platform/resilience/TransientRetryExecutor.java`
  - `[NEW]` `src/test/java/org/example/GlobalErrorsTest.java`
  - `[MODIFY]` `src/test/java/org/example/Phase2ContractsTest.java`
  - `[MODIFY]` `src/test/java/org/example/RetryPolicyTest.java`
  - `[MODIFY]` `docs/ThiNghiem/phase2-benchmark-metrics-report.md`
  - `[NEW]` `docs/ThiNghiem/exception.md`
- **Summary of Changes:**
  - Bổ sung `CONFLICT`, `DB_DEADLOCK`, `DB_LOCK_TIMEOUT`, `DB_QUERY_TIMEOUT`, `DB_POOL_EXHAUSTED`, `DB_TRANSIENT_FAILURE` vào `ErrorCodes.java`.
  - Cập nhật `GlobalErrors.java` (`databaseTransientOrOverload`, `internal` fallback cause-chain, `classifyDbError`) phân loại chính xác 6 nhóm lỗi DB/pool trực tiếp lẫn qua wrapper (`AccountPersistenceException`, `JpaSystemException`, `RuntimeException`), trả đúng `409`/`503` + `Retry-After: 1` + `Cache-Control: no-store`, giữ `500 INTERNAL_ERROR` sạch cho lỗi ứng dụng thật.
  - Bổ sung `jakarta.persistence.QueryTimeoutException` vào `TransientRetryExecutor.isTransient`.
  - Tạo `GlobalErrorsTest.java` (`7/7` tests) và mở rộng `Phase2ContractsTest.java` (`6/6`), `RetryPolicyTest.java` (`9/9`).
  - Đồng bộ ghi chú dòng 110, 120, 123, 130, 133, 423 trong `docs/ThiNghiem/phase2-benchmark-metrics-report.md` và tạo hướng dẫn cập nhật Phase 1 tại `docs/ThiNghiem/exception.md`.
- **Verification:**
  - Full backend suite (`.\mvnw.cmd test` với JDK `temurin-21.0.12.1` + Docker Desktop `29.8.1` Testcontainers MySQL `8.4` & Redis `7-alpine`): **`Tests run: 170, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`), gồm `GlobalErrorsTest` (`7/7`), `Phase2ContractsTest` (`6/6`), `RetryPolicyTest` (`9/9`), `ArchitectureTest` (`5/5`), `OrderWebTest` (`10/10`), `FoodCartSecurityTest` (`10/10`), `OrderConcurrencyTest` (`9/9`), `DatabaseDesignTests` (`11/11`), `OrderIntegrationTest` (`15/15`), `AuthIntegrationTest` (`9/9`), `AuthResilienceTest` (`3/3`), `MenuCacheAndQueryTest` (`5/5`), `GatewayBypassIntegrationTest` (`1/1`), `RedisRateLimitIntegrationTest` (`1/1`).
  - Kiểm tra liên kết Markdown & phạm vi dòng: `docs/ThiNghiem/exception.md` (`CheckedLinks: 7 | Broken: 0 | OutOfRange: 0 | HasFileScheme: False`); các link sửa đổi tại `docs/ThiNghiem/phase2-benchmark-metrics-report.md` hợp lệ (`OutOfRange: 0 | HasFileScheme: False`; 3 link `./` sẵn có ở dòng tiêu đề từ lúc di chuyển thư mục giữ nguyên ngoài phạm vi).
  - Kiểm tra `git status -s docs/logs/`: chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md`, không sửa file `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`.

---

## [LOG-TV1-014] Tách `phase2-benchmark/` ra khỏi `kaggle/` lên thư mục gốc

- **Timestamp:** 2026-12-15 23:01 → 23:03 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Tách thư mục `kaggle/phase2-benchmark/` ra khỏi `kaggle/` lên thư mục gốc `phase2-benchmark/`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, và giữ nguyên các thay đổi sẵn có ngoài phạm vi trên working tree (`kaggle/index/`).
  - Di chuyển toàn bộ `kaggle/phase2-benchmark/` sang `phase2-benchmark/` tại gốc repo; cập nhật `.gitignore`, đường dẫn `$repoRoot` và lệnh CLI trong `phase2-benchmark/scripts/prepare-dataset.ps1`, các đường dẫn tương đối trong `phase2-benchmark/README.md` (đổi tham chiếu `kaggle/index/setup_mysql.sh` thành tham chiếu văn bản để không gãy link), và liên kết trong `docs/ThiNghiem/note.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[MOVE]` `kaggle/phase2-benchmark/` → `phase2-benchmark/` (10 file cấu trúc/metadata)
  - `[MODIFY]` `.gitignore`
  - `[MODIFY]` `phase2-benchmark/scripts/prepare-dataset.ps1`
  - `[MODIFY]` `phase2-benchmark/README.md`
  - `[MODIFY]` `docs/ThiNghiem/note.md`
- **Summary of Changes:**
  - Di chuyển toàn bộ `kaggle/phase2-benchmark/` sang `phase2-benchmark/` tại gốc repo (`kaggle/phase2-benchmark/` không còn tồn tại).
  - Cập nhật 7 dòng rule trong `.gitignore` sang `phase2-benchmark/.env` và `phase2-benchmark/dataset/{bin,jars,seed}/*` (giữ `**/.gitkeep` và metadata).
  - Cập nhật `$repoRoot` trong `phase2-benchmark/scripts/prepare-dataset.ps1` từ `..\..` thành `..` cùng các lệnh gợi ý Kaggle CLI.
  - Cập nhật `phase2-benchmark/README.md` (cây thư mục, đường dẫn tương đối `../docs/`, `../compose.yaml`, `../src/`, tham chiếu văn bản `kaggle/index/setup_mysql.sh`, lệnh chạy script & Kaggle CLI) và sửa liên kết trong `docs/ThiNghiem/note.md` sang `../../phase2-benchmark/README.md`.
- **Verification:**
  - Kiểm tra JSON, phạm vi & đường dẫn cũ: `VERIFY_OK` (`ds_id= vnnon123/byteme-phase-2-benchmark-dataset`, `kn_slug= byteme-phase-2-benchmark-runner`, `nb_cells= 6` đều `markdown`, `js_py= 0`, `leftover= 0`, `kaggle/phase2-benchmark` đã xóa).
  - Kiểm tra liên kết Markdown: `phase2-benchmark/README.md` (`11` links, `broken=0`) và `docs/ThiNghiem/note.md` (`9` links, `broken=0`), `0` dùng `file://`.
  - Kiểm tra PowerShell AST & `$repoRoot` (`phase2-benchmark/scripts/prepare-dataset.ps1`): `PS_PARSE_ERRORS: 0`, `REPO_ROOT_MATCH: True (C:\Users\tuanl\Desktop\hoc\SpringBoot\KTPM)`.
  - Kiểm tra `git check-ignore`: 5 đường dẫn `.env`/staging bị ignore (`IGNORED_OK`), 10 file khung/metadata được theo dõi (`TRACKED_OK`). Không sửa mã Java/cấu hình ứng dụng nên không chạy `./mvnw test`.

---

## [LOG-TV1-013] Tạo khung thư mục & cấu hình chuẩn bị Kaggle (`kaggle/phase2-benchmark/`) và lưu ghi chú thí nghiệm (`docs/ThiNghiem/note.md`)

- **Timestamp:** 2026-12-15 21:02 → 21:05 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d1b8e7d` (nhánh `lam`)
- **Request:** Tạo thư mục `kaggle` và cấu hình chuẩn bị cho `docs/ThiNghiem/phase2-benchmark-metrics-report.md` (chưa tạo `k6.js`, `.py` điều phối các bài test k6, hay script cài đặt môi trường Kaggle), đồng thời lưu tổng hợp các vấn đề thí nghiệm đã được làm rõ vào `docs/ThiNghiem/note.md`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/`, `kaggle/{index,results,script}/`, hay mã nguồn Java/Maven/Compose.
  - Tạo thư mục độc lập `kaggle/phase2-benchmark/` gồm `dataset/` (`dataset-metadata.json`, `bin/.gitkeep`, `jars/.gitkeep`, `scripts/.gitkeep`, `seed/.gitkeep`), `kernel/` (`kernel-metadata.json`, `benchmark_runner.ipynb` khung mục lục Markdown), `scripts/prepare-dataset.ps1`, `.env.example`, và `README.md`.
  - Dùng username `vnnon123` với slug/title khớp `slugify` của Kaggle CLI 2.2.5 (`vnnon123/byteme-phase-2-benchmark-dataset` và `vnnon123/byteme-phase-2-benchmark-runner`); quy ước dùng MySQL 8.4 chính thức và tách riêng dữ liệu seed kiểm thử khỏi `src/main/resources/db/seed.sql` demo.
  - Chưa tạo `*.js`, `*.py`, script setup môi trường, không build JAR, không tải `k6`, không tạo `.env` thật, và không push lên Kaggle.
  - Lưu các nội dung đã làm rõ (vai trò thí nghiệm, nguồn gốc HTTP code, quy trình Phase 1 → Phase 2, TN2 timeout/VU/seed, TN3 Rate Limiting vs Load Shedding / Semaphore 1:2 / Throughput vs Goodput) vào `docs/ThiNghiem/note.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[MODIFY]` `.gitignore`
  - `[NEW]` `kaggle/phase2-benchmark/{.env.example,README.md}`
  - `[NEW]` `kaggle/phase2-benchmark/dataset/{dataset-metadata.json,bin/.gitkeep,jars/.gitkeep,scripts/.gitkeep,seed/.gitkeep}`
  - `[NEW]` `kaggle/phase2-benchmark/kernel/{kernel-metadata.json,benchmark_runner.ipynb}`
  - `[NEW]` `kaggle/phase2-benchmark/scripts/prepare-dataset.ps1`
  - `[NEW]` `docs/ThiNghiem/note.md`
- **Summary of Changes:**
  - Cập nhật `.gitignore` loại trừ `kaggle/phase2-benchmark/.env` và artifact staging cục bộ trong `dataset/{bin,jars,seed}/*` (giữ `dataset-metadata.json` và `**/.gitkeep`).
  - Tạo `kaggle/phase2-benchmark/dataset/dataset-metadata.json` (`vnnon123/byteme-phase-2-benchmark-dataset`, `CC0-1.0`) cùng 4 thư mục con (`bin/`, `jars/`, `scripts/`, `seed/`).
  - Tạo `kaggle/phase2-benchmark/kernel/kernel-metadata.json` (`vnnon123/byteme-phase-2-benchmark-runner`, CPU, `enable_internet: true`, `is_private: true`) và `kaggle/phase2-benchmark/kernel/benchmark_runner.ipynb` (`nbformat 4.5`, 6 cell Markdown mục lục chuẩn bị, chưa có code setup môi trường hay k6).
  - Tạo `kaggle/phase2-benchmark/scripts/prepare-dataset.ps1` (hỗ trợ `-BuildJars`, `-SkipJars`, `-SeedFile`, `-DownloadK6`), `.env.example` và `README.md` (hướng dẫn xác thực Kaggle CLI `2.2.5`, quy ước MySQL 8.4, tách seed kiểm thử, lệnh push `-r tar` & `--no-run`).
  - Tạo `docs/ThiNghiem/note.md` tổng hợp đầy đủ các vấn đề thí nghiệm đã được làm rõ.
- **Verification:**
  - Kiểm tra JSON & Kaggle CLI `2.2.5` (`slugify`): `JSON_AND_SCOPE_OK` (`ds_id= vnnon123/byteme-phase-2-benchmark-dataset`, `kn_slug= byteme-phase-2-benchmark-runner`, `nb_cells= 6` đều là `markdown`, `js_py= 0`).
  - Kiểm tra liên kết Markdown: `kaggle/phase2-benchmark/README.md` (`12` links, `broken=0`) và `docs/ThiNghiem/note.md` (`9` links, `broken=0`), `0` dùng `file://`.
  - Kiểm tra PowerShell AST cho `kaggle/phase2-benchmark/scripts/prepare-dataset.ps1`: `PS_PARSE_ERRORS: 0`.
  - Kiểm tra `git check-ignore`: 5 đường dẫn artifact/secret bị ignore (`IGNORED_OK`), 10 file cấu hình/khung được theo dõi (`TRACKED_OK`), `git status -u -s` sạch đúng phạm vi kế hoạch. Không sửa mã Java/cấu hình ứng dụng nên không chạy `./mvnw test`.

---

## [LOG-TV1-012] Kiểm thử xác minh, đồng bộ thay đổi và push nhánh `lam`

- **Timestamp:** 2026-12-14 00:09 → 00:11 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Kiểm thử xác minh các thay đổi hiện có trên working tree (`OrderRepository.java`, `CartService.java`, `docs/phase2-improvements.md`, `docs/ThiNghiem/*`), commit toàn bộ và push lên `origin/lam`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`.
  - Chạy `.\mvnw.cmd test '-Dtest=!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuCacheRedisTest,!OrderConcurrencyTest'` với JDK 21 (`temurin-21.0.12.1`) do Docker Desktop chưa chạy.
- **Planned / Changed Files:**
  - `[MODIFY]` `src/main/java/org/example/repository/OrderRepository.java`
  - `[MODIFY]` `src/main/java/org/example/service/CartService.java`
  - `[MODIFY]` `docs/phase2-improvements.md`
  - `[NEW]` `docs/ThiNghiem/*` (`LOG-TV1-006..011`)
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Xác minh toàn bộ unit tests & `ArchitectureTest`, ghi nhận delta `[LOG-TV1-012]` vào `docs/logs/tv1/codebase-log.md`, commit toàn bộ thay đổi trên `lam` và push lên `origin/lam`.
- **Verification:**
  - `.\mvnw.cmd test '-Dtest=!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuCacheRedisTest,!OrderConcurrencyTest'` (JDK 21): `Tests run: 107, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, gồm `ArchitectureTest` 5/5, `AdaptersTest` 2/2, `AuthWebAndServiceTest` 10/10, `RetryPolicyTest` 8/8). 4 bài Testcontainers (`AuthResilienceTest`, `MenuCacheAndQueryTest`, `MenuCacheRedisTest`, `OrderConcurrencyTest`) không chạy được do Docker Desktop chưa bật.

---

## [LOG-TV1-011] Tinh chỉnh 4 chi tiết kỹ thuật trong kịch bản TN1 sau kiểm chứng mã nguồn

- **Timestamp:** 2026-12-14 00:03 → 00:05 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Cập nhật 4 tinh chỉnh kỹ thuật vào `docs/ThiNghiem/tn1-concurrency-retry-spec.md` sau kiểm chứng `/k6-describe` và mã nguồn thật.
- **Design Decisions:**
  - Giữ cố định cấu hình DB chuẩn cho cả 4 vòng; tách lượt hạ `innodb_lock_wait_timeout` (`1–2s`) thành lượt tiêm lỗi phụ riêng cho cặp đối chứng `Vòng 2 vs Vòng 3`.
  - Làm rõ biên khóa `User ↔ Cart` giữa `CartService.addToCart` (`User → Cart`) và `OrderService.create` (`Cart → INSERT orders → S-lock User` qua `fk_orders_user`), tập trung bắn chồng `PUT`/`DELETE /api/cart/items/{cartItemId}` với `POST /api/orders` khi kiểm chứng `lock_deadlocks == 0`.
  - Sửa điều kiện chuyển `PROCESSING` trên `PUT /api/orders/{orderId}/status` chỉ gọi sau khi `confirm` trả `200` (đúng `OrderService.canMove`), còn `CANCELLED` gọi từ `PENDING` hoặc `CONFIRMED`.
  - Bổ sung đối chiếu `TransientRetryExecutor` vào ghi chú quy ước `503` + `Retry-After` của build thí nghiệm Vòng 3.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật 5 vị trí tại `docs/ThiNghiem/tn1-concurrency-retry-spec.md` (giữ nguyên `110` dòng): chuẩn hóa cấu hình `innodb_lock_wait_timeout` cố định + nhãn lượt tiêm lỗi phụ `V2 vs V3`, làm rõ biên khóa `User ↔ Cart` (`fk_orders_user`), ràng buộc `PENDING → CONFIRMED → PROCESSING` theo `OrderService.canMove`, và bổ sung đối chiếu `TransientRetryExecutor` cho quy ước `503` + `Retry-After`.
  - Cập nhật delta `[LOG-TV1-011]` vào `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm chứng `docs/ThiNghiem/tn1-concurrency-retry-spec.md`: `LineCount: 110`, `MissingRequired: 0`, `FoundForbidden: 0`, `CheckedLinks: 24 | BrokenLinks: 0 | OutOfRangeLines: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md` và `docs/ThiNghiem/`; không đụng `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java. Không chạy `./mvnw test` vì thay đổi thuần tài liệu.

---

## [LOG-TV1-010] Tạo 3 tài liệu mô tả kịch bản TN2, TN3, TN4 (Mục 3, 4, 5)

- **Timestamp:** 2026-12-13 23:54 → 23:57 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Tạo 3 file mô tả kịch bản thí nghiệm `.md` ngắn gọn theo chuẩn `k6-describe` trong `docs/ThiNghiem/` cho `TN2` (Mục `3.1`–`3.2`), `TN3` (Mục `4.1`–`4.3`), `TN4` (Mục `5.1`–`5.3`).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java/k6/Python.
  - Chuẩn `k6-describe` (~80–130 dòng/file, đúng 4 khối chuẩn): `flowchart LR`, bộ kịch bản cố định phủ 100% endpoint bị ảnh hưởng, 1 luồng hành vi thống nhất (không chia nhóm VU), bảng quy ước mã HTTP không trùng lặp giữa các vòng, diễn biến từng vòng kèm giải thích edge-case mã nguồn, và bảng tóm tắt tiến hóa qua các vòng.
- **Planned / Changed Files:**
  - `[NEW]` `docs/ThiNghiem/tn2-cache-cqrs-spec.md`
  - `[NEW]` `docs/ThiNghiem/tn3-auth-resilience-spec.md`
  - `[NEW]` `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tạo `docs/ThiNghiem/tn2-cache-cqrs-spec.md` (91 dòng, 3 vòng `Base → +3.1 → +3.2`, phủ 10/10 endpoint đọc/ghi thực đơn & đơn hàng, tách mã HTTP `504 → 503 → 502`, giải thích `currentMetaVersion()` đọc trước DB, `stock:all` chỉ ghi khi `categoryId == null`, `AFTER_COMMIT` không chạy khi rollback, và tách `MenuQueryService` không `@Transactional`).
  - Tạo `docs/ThiNghiem/tn3-auth-resilience-spec.md` (96 dòng, 4 vòng `Base → +4.1 → +4.2 → +4.3`, phủ 6/6 endpoint auth + thực đơn/đơn hàng + `/actuator/metrics`, tách mã HTTP `504 → 423 → 429/500 → 503`, giải thích `dummyHash` dưới Decorator `BulkheadPasswordHasher`, `ClientIpResolver` chống giả `X-Forwarded-For`, và thứ tự `LoadSheddingFilter(16)` trước `LoginIpFilter`).
  - Tạo `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md` (92 dòng, 4 vòng `Base → +5.1 → +5.2 → +5.3`, phủ 6/6 nhóm route trên bề mặt Gatekeeper + mũi dò bypass, tách mã HTTP `500 → 502/504 → 413/429/401/403 → 503`, giải thích Heap buffer `RequestBodySizeLimitFilter`, verify RS256 trên Netty, strip 6 header + `0` edge retry và kỷ luật đồng vị 5 tiến trình trên 4 vCPU Kaggle).
  - Ghi nhận 3 delta `[NEW]` vào `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra đồng loạt 3 file: `tn2-cache-cqrs-spec.md` (`91` dòng, `20` links, `0` lỗi), `tn3-auth-resilience-spec.md` (`96` dòng, `18` links, `0` lỗi), `tn4-gatekeeper-parity-spec.md` (`92` dòng, `18` links, `0` lỗi); tất cả đạt `MissingRequired: 0`, `FoundForbidden: 0`, `HasFileScheme: False`, `BrokenLinks: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ cập nhật `docs/logs/tv1/{changelog,codebase-log}.md` và thư mục `docs/ThiNghiem/`; không sửa `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java. Không chạy `./mvnw test` theo phạm vi tài liệu thuần túy.

---

## [LOG-TV1-009] Tách mã HTTP không trùng giữa 4 vòng & phủ đủ 9 endpoint trong kịch bản TN1

- **Timestamp:** 2026-12-13 23:40 → 23:41 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Sửa các HTTP code được sử dụng trong `docs/ThiNghiem/tn1-concurrency-retry-spec.md` để giữa các vòng không bị trùng gây khó xác định lỗi đã được xử lý chưa, đồng thời bổ sung toàn bộ endpoint bị ảnh hưởng bởi các mục `2.1` → `2.3` (`9/9` endpoint từ `CartController`, `OrderController`, `FoodController`).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java.
  - Tách rạch ròi mã HTTP giữa 4 vòng: thành công (`200`/`201`/`204`), từ chối nghiệp vụ hợp lệ (`400 EMPTY_CART`, `404 CART_ITEM_NOT_FOUND`, `422 INSUFFICIENT_STOCK`/`FOOD_UNAVAILABLE`/`INVALID_ORDER_TRANSITION`), Vòng 0 `Base` (`409 CART_DUPLICATE_CONFLICT`), Vòng 1 `+2.1` (`500 DB_DEADLOCK`), Vòng 2 `+2.2` (`504 DB_LOCK_TIMEOUT`), Vòng 3 `+2.3` (`503 CONCURRENT_UPDATE`/`RETRY_BUDGET_EXCEEDED`).
  - Phủ đủ 9/9 endpoint bị tác động (`POST/PUT/DELETE /api/cart/items...`, `POST/DELETE /api/orders...`, `POST /api/orders/{orderId}/confirm`, `PUT /api/orders/{orderId}/status`, `PUT/DELETE /api/foods/{id}`) trong cùng 1 luồng thống nhất, giữ nguyên dạng mô tả kịch bản ngắn gọn (không chia nhóm VU, không kế hoạch triển khai code).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật `docs/ThiNghiem/tn1-concurrency-retry-spec.md` (110 dòng): bổ sung bảng 9/9 endpoint bị ảnh hưởng bởi `2.1`–`2.3`, mở rộng 1 luồng thống nhất phủ đủ 9 endpoint (bao gồm sửa/xóa giỏ, nhân viên `confirm` & `updateStatus`, admin `PUT`/`DELETE` món phụ `4`), và chuẩn hóa bảng quy ước mã HTTP không trùng lặp qua 4 vòng (`409` → `500` → `504` → `503`, tách nghiệp vụ sang `400`/`404`/`422`).
  - Ghi nhận delta `[MODIFY] docs/ThiNghiem/tn1-concurrency-retry-spec.md` trong `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra `docs/ThiNghiem/tn1-concurrency-retry-spec.md`: `LineCount: 110`, `MissingEndpoints: 0`, `MissingRequired: 0`, `FoundForbidden: 0`, `HasFileScheme: False`, `CheckedLinks: 13 | BrokenLinks: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ cập nhật `docs/ThiNghiem/tn1-concurrency-retry-spec.md` và `docs/logs/tv1/{changelog,codebase-log}.md`; không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java. Không chạy `./mvnw test` theo phạm vi tài liệu thuần túy.

---

## [LOG-TV1-008] Viết lại ngắn gọn kịch bản TN1 theo quy trình lặp 4 vòng (`Base → 2.1 → 2.2 → 2.3`)

- **Timestamp:** 2026-12-13 23:30 → 23:30 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Viết lại `docs/ThiNghiem/tn1-concurrency-retry-spec.md` ngắn gọn theo đúng dạng mô tả kịch bản thí nghiệm lặp 4 vòng (`Base → +2.1 → +2.2 → +2.3`: chạy → chẩn đoán → cải tiến → chạy lại), lược bỏ phần kế hoạch triển khai code.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`.
  - Rút gọn thành 4 phần ngắn (88 dòng): (1) Quy trình lặp 4 vòng (`flowchart LR`), (2) Bộ kịch bản TN1 cố định (1 luồng hỗn hợp thống nhất `10 → 30 → 55 VUs` gọi trực tiếp `:8080`, không chia nhóm VU), (3) Diễn biến 4 vòng `Base → +2.1 → +2.2 → +2.3` (giữ giải thích & tình huống `UserRepository.findByIdForUpdate(userId)` trước `cartRepository` khi khách chưa có giỏ), (4) Bảng tóm tắt tiến hóa 4 vòng.
  - Bỏ toàn bộ JSON schema, đoạn code SQL chi tiết, cấu trúc file `.py`/`.js` và cờ CLI/cell Kaggle.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Viết lại cô đọng `docs/ThiNghiem/tn1-concurrency-retry-spec.md` (88 dòng) theo quy trình thí nghiệm lặp 4 vòng (`Vòng 0: Base` → `Vòng 1: +2.1` → `Vòng 2: +2.2` → `Vòng 3: +2.3`), giữ nguyên bộ kịch bản hỗn hợp thống nhất, giải thích `User → Cart` (Gap-Lock Deadlock & Stale Snapshot `REPEATABLE READ`), và bảng tóm tắt tiến hóa 4 vòng.
  - Ghi nhận delta `[MODIFY] docs/ThiNghiem/tn1-concurrency-retry-spec.md` trong `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra `docs/ThiNghiem/tn1-concurrency-retry-spec.md`: `LineCount: 88`, `MissingKeywords: 0`, `FoundForbidden: 0`, `HasFileScheme: False`, `CheckedLinks: 11 | BrokenLinks: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ cập nhật `docs/ThiNghiem/tn1-concurrency-retry-spec.md` và `docs/logs/tv1/{changelog,codebase-log}.md`. Không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn; không chạy `./mvnw test` theo phạm vi tài liệu thuần túy.

---

## [LOG-TV1-007] Tạo đặc tả kịch bản kiểm thử TN1 (chứng minh mục `2.1` → `2.3`)

- **Timestamp:** 2026-12-13 23:19 → 23:20 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Tạo 1 file `.md` đặc tả kịch bản kiểm thử TN1 (theo `/k6-create`, lưu trong `docs/ThiNghiem/`) chứng minh mục `2.1` → `2.3` của `docs/ThiNghiem/phase2-benchmark-metrics-report.md`, không chia nhóm VU, bổ sung kịch bản và giải thích cơ chế `CartService.addToCart` khóa `UserRepository.findByIdForUpdate(userId)` trước `cartRepository` khi khách chưa có giỏ (chưa sinh mã `.py`/`.js` và chưa chạy xác thực bằng code hiện tại).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`.
  - 1 kịch bản hỗn hợp duy nhất (`Concurrency Stress`, Closed model `ramping-vus` `10 → 30 → 55 VUs`, 3 phút, `dropped_iterations == 0`), không chia nhóm VU.
  - Điểm vào gọi trực tiếp Backend `http://localhost:8080` (bỏ qua Gatekeeper) với 4 endpoint ghi: `POST /api/cart/items`, `POST /api/orders`, `DELETE /api/orders/{orderId}`, `PUT /api/foods/{id}`.
  - Bổ sung phân tích chuyên sâu & kịch bản kiểm chứng lý do `CartService.addToCart` khóa `UserRepository.findByIdForUpdate(userId)` trước `cartRepository.findByUserIdForUpdate(userId)` khi khách chưa có giỏ (chống Gap-Lock Deadlock `InnoDB Error 1213` trên `uq_carts_user` và Stale Snapshot dưới `REPEATABLE READ` / `Duplicate Key` `Error 1062`).
  - Thiết kế đầy đủ White-box 3 pha (`kaggle/script/tn1/runner_tn1.py` + `k6_tn1.js`), poll Actuator/OS/MySQL, cờ `--skip-db-verify`, artifact `/kaggle/working/artifacts/tn1/` và khung đối chiếu Baseline vs Phase 2.
- **Planned / Changed Files:**
  - `[NEW]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tạo `docs/ThiNghiem/tn1-concurrency-retry-spec.md` với đầy đủ 7 mục: ma trận ánh xạ `2.1`–`2.3`, thiết kế 1 luồng hỗn hợp thống nhất trên `ramping-vus` `10→30→55 VUs`, giải thích chuyên sâu + `sequenceDiagram` + kịch bản kiểm chứng `User → Cart` khi khách chưa có giỏ, hợp đồng HTTP & ngưỡng SLA từng endpoint, điều phối hộp trắng 3 pha + 6 bất biến SQL/Runtime, khung đối chiếu Baseline vs Phase 2, và giao diện tích hợp Kaggle Notebook.
  - Ghi nhận delta `[NEW] docs/ThiNghiem/tn1-concurrency-retry-spec.md` trong `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra `docs/ThiNghiem/tn1-concurrency-retry-spec.md`: `MissingKeywords: 0`, `FoundForbiddenGroups: 0`, `HasFileScheme: False`, `CheckedLinks: 23 | BrokenLinks: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ tạo `docs/ThiNghiem/tn1-concurrency-retry-spec.md` và cập nhật `docs/logs/tv1/{changelog,codebase-log}.md`; không chỉnh sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn. Không chạy `./mvnw test` theo đúng phạm vi yêu cầu (chỉ tạo tài liệu đặc tả `.md`).

---

## [LOG-TV1-006] Tạo báo cáo phân tích thông số benchmark Phase 2 (`2.1` → `5.3`)

- **Timestamp:** 2026-12-13 22:49 → 22:51 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Tạo báo cáo phân tích thông số benchmark (`code-to-benchmark-metrics-analyzer`) cho mục `2.1` → `5.3` của `docs/phase2-improvements.md` trong `docs/logs/`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`).
  - Tạo độc lập `docs/logs/phase2-benchmark-metrics-report.md` (không sửa các file docs khác, không sửa 2 file tổng `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`).
- **Planned / Changed Files:**
  - `[NEW]` `docs/logs/phase2-benchmark-metrics-report.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tạo `docs/logs/phase2-benchmark-metrics-report.md` phân tích trọn bộ 11 mục (`2.1` → `5.3`) bám sát mã nguồn thực tế tại commit `95a36b8` (bao gồm ma trận 3 vai trò × 3 tầng, tổ hợp chẩn đoán Chấp nhận/Bác bỏ, điều kiện hợp lệ `dropped_iterations == 0` & `%iowait`, checklist thu thập tối thiểu và tổng hợp 4 điểm nóng từ code).
  - Ghi nhận delta `[NEW] docs/logs/phase2-benchmark-metrics-report.md` vào `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra `docs/logs/phase2-benchmark-metrics-report.md`: `MissingSections: 0`, `RoleCounts: Primary=23 | Mechanism=21 | Guardrail=12 | DroppedZero=25`, `HasFileScheme: False`, `CheckedLinks: 64 | BrokenLinks: 0`.
  - Không sửa mã Java/cấu hình nên không chạy `./mvnw test`. Không chỉnh sửa `docs/logs/changelog.md`, `docs/logs/codebase-log.md`, `docs/logs/workload-checklist.md` hay `docs/logs/tv2..4/`.

---

## [LOG-TV1-005] Đồng bộ `docs/phase2-improvements.md` & `README.md` theo hiện trạng sau `LOG-TV1-001`..`004`

- **Timestamp:** 2026-12-13 18:06 → 18:10 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Cập nhật `docs/phase2-improvements.md` và `README.md` đồng bộ với kiến trúc hiện hành sau các đợt `LOG-TV1-001`..`004` (tách `dto/request` & `dto/response`, bỏ Idempotency, bỏ Khóa lạc quan/`T1.6`, bỏ `ck_foods_stock_non_negative`, bỏ 4 composite indexes & `db/upgrades/*`, Retry chỉ dừng ở Backend DB `TransientRetryExecutor`, tắt Retry ở Gatekeeper & k6, cập nhật Docker Compose 4 container & test suite).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không đụng `docs/logs/changelog.md` (FROZEN), `docs/logs/codebase-log.md` (FROZEN), `docs/logs/workload-checklist.md` hay `docs/logs/tv2..4/`.
  - Viết lại sạch sẽ `docs/phase2-improvements.md` theo đúng kiến trúc hiện hành (xóa hẳn các mục đã gỡ, giữ ghi chú đánh đổi không retry ngoài mạng và link tham khảo `docs/phase2-explain.md` + `kaggle/index/`).
  - Đồng bộ `README.md` từ Phase 1 lên đúng hiện trạng Phase 2 (`byteme-gatekeeper`, Redis Cache-Aside, Bulkhead/Load Shedding, Pessimistic Locking + `TransientRetryExecutor`, cấu trúc package `dto/request` & `dto/response`, lệnh test & link tài liệu thực tế).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/phase2-improvements.md`, `README.md`, `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật `docs/phase2-improvements.md`: tinh giản Phần 1–8 theo kiến trúc hiện hành (Pessimistic Locking + Lock Ordering `User → Cart → Order → Food ASC`, Single-Layer Retry tại Backend DB `TransientRetryExecutor`, 0 HTTP retry ở Gatekeeper & k6, Cache-Aside + Logical CQRS, Bulkhead/Load Shedding, Gatekeeper pass-through 4 container, `schema.sql` 7 bảng gốc, `OrderConcurrencyTest` 9 kịch bản, `k6-mixed-load.js` 4 kịch bản, quy tắc log phân vùng).
  - Cập nhật `README.md`: đồng bộ tech stack, tính năng Phase 2, cây thư mục (`dto/request`, `dto/response`, `platform/*`, `shared/api`, `gatekeeper/`), hướng dẫn chạy Docker Compose 4 container & Local JVM, lệnh test backend & gatekeeper, và bảng tài liệu chi tiết (bỏ link hỏng `docs/Project KTPM.md` và `file:///src/`).
- **Verification:**
  - Quét `README.md` & `docs/phase2-improvements.md` bằng PowerShell: không còn tham chiếu cũ (`idempotency_keys`, `IDEMPOTENCY_CONFLICT`, `cart_revision`, `01_p2_`, `02_p2_`, `k6-retry-workload`, `Project KTPM.md`, `OptimisticLockingFailureException`, `OptimisticLockException`, `file:///src/`) và 100% liên kết tương đối trỏ tới file tồn tại (`DOCS_VERIFY_OK`, exit `0`).
  - `git status -s docs/logs/`: không sửa `docs/logs/changelog.md`, `docs/logs/codebase-log.md` hay `docs/logs/tv2..4/`. Không sửa mã Java/cấu hình nên không chạy lại `./mvnw test`.

---

## [LOG-TV1-004] Loại bỏ Tối ưu Index MySQL (`schema.sql`, `02_p2_menu_query_indexes.sql`, `MenuQueryExplainTest`)

- **Timestamp:** 2026-12-13 18:01 → 18:02 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Loại bỏ Tối ưu Index MySQL: xóa 4 composite indexes khỏi `schema.sql`, xóa `02_p2_menu_query_indexes.sql` và `MenuQueryExplainTest.java`, cập nhật `DatabaseDesignTests.java` (giữ nguyên `docs/phase2-explain.md`, `kaggle/index/`, `docs/logs/tv2/` và `FoodRepository`).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), giữ nguyên `docs/logs/tv2/` và dòng `T2.5` trong `workload-checklist.md` để chống xung đột merge.
  - Xóa 4 composite indexes (`idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_status_type_created_id`, `idx_orders_user_created_id`) khỏi `schema.sql`, xóa `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql` và `src/test/java/org/example/MenuQueryExplainTest.java`.
  - Cập nhật `DatabaseDesignTests.java`: xác minh 4 index trên không còn tồn tại và bỏ test `phase2UpgradeScriptsApplyCleanlyToPhase1Schema`.
- **Planned / Changed Files:**
  - `[MODIFY]` `src/main/resources/db/schema.sql`, `src/test/java/org/example/DatabaseDesignTests.java`, `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[DELETE]` `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql`, `src/test/java/org/example/MenuQueryExplainTest.java`
- **Summary of Changes:**
  - Xóa 4 composite indexes khỏi bảng `foods` và `orders` trong `src/main/resources/db/schema.sql`.
  - Xóa `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql` và `src/test/java/org/example/MenuQueryExplainTest.java`.
  - Cập nhật `DatabaseDesignTests.java` để khẳng định 4 index không tồn tại và bỏ test upgrade script cũ.
- **Verification:**
  - Quét `src/` xác nhận không còn `02_p2_menu_query_indexes`, `MenuQueryExplainTest` hay định nghĩa 4 index cũ trong `schema.sql` (chỉ còn assertion `assertFalse` trong `DatabaseDesignTests.java`).
  - Backend non-Docker suite (`.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest"` với JDK `temurin-21.0.12.1`): biên dịch sạch 30 file test (gồm `DatabaseDesignTests`), **`Tests run: 107, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, gồm `ArchitectureTest` `5/5`). `DatabaseDesignTests` chưa chạy thực thi do máy cục bộ không có Docker.

---

## [LOG-TV1-003] Gỡ `ck_foods_stock_non_negative` & xóa `01_p2_order_concurrency.sql`

- **Timestamp:** 2026-12-13 17:56 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Loại bỏ `CONSTRAINT ck_foods_stock_non_negative CHECK (stock_quantity >= 0)` khỏi `01_p2_order_concurrency.sql` và `schema.sql`, xóa file `01_p2_order_concurrency.sql` và cập nhật `DatabaseDesignTests.java`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`).
  - Xóa `src/main/resources/db/upgrades/01_p2_order_concurrency.sql` (chỉ giữ `02_p2_menu_query_indexes.sql` cho 4 composite indexes) và bỏ `ck_foods_stock_non_negative` khỏi `schema.sql`.
  - Cập nhật `DatabaseDesignTests.java`: bỏ kiểm tra `ck_foods_stock_non_negative` (`stock_quantity = -1`), chỉ chạy `02_p2_menu_query_indexes.sql` trong test upgrade và khẳng định constraint không còn tồn tại.
- **Planned / Changed Files:**
  - `[DELETE]` `src/main/resources/db/upgrades/01_p2_order_concurrency.sql`
  - `[MODIFY]` `src/main/resources/db/schema.sql`, `src/test/java/org/example/DatabaseDesignTests.java`, `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Xóa `src/main/resources/db/upgrades/01_p2_order_concurrency.sql` và gỡ dòng `CONSTRAINT ck_foods_stock_non_negative CHECK (stock_quantity >= 0)` khỏi `src/main/resources/db/schema.sql`.
  - Cập nhật `DatabaseDesignTests.java` (`phase2SchemaConstraintsAndIndexesAreEnforced` & `phase2UpgradeScriptsApplyCleanlyToPhase1Schema`) xác minh không tồn tại `ck_foods_stock_non_negative` và chỉ áp dụng `02_p2_menu_query_indexes.sql`.
- **Verification:**
  - Quét `src/` xác nhận không còn tham chiếu `01_p2_order_concurrency` hay DDL `ck_foods_stock_non_negative` (chỉ còn 2 assertion `= 0` trong `DatabaseDesignTests.java`).
  - Backend non-Docker suite (`.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuQueryExplainTest"` với JDK `temurin-21.0.12.1`): biên dịch sạch 31 file test (gồm `DatabaseDesignTests`), **`Tests run: 107, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, gồm `ArchitectureTest` `5/5`). `DatabaseDesignTests` chưa chạy thực thi do máy cục bộ không có Docker.

---

## [LOG-TV1-002] Gỡ Khóa lạc quan (`version`/`T1.6`), gỡ Idempotency & giới hạn Retry tại Backend DB

- **Timestamp:** 2026-12-13 17:43 → 17:47 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Gỡ bỏ hoàn toàn Khóa lạc quan (`foods.version`, `orders.version`, `OptimisticLockException`, hạng mục đối chiếu `T1.6`), gỡ bỏ hoàn toàn Idempotency (`idempotency_keys`, `Idempotency-Key`, `carts.cart_revision`), và giới hạn Retry chỉ dừng ở tầng Backend DB (`TransientRetryExecutor`), tắt Retry ở tầng Gatekeeper & k6.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`).
  - Bỏ cột `version` khỏi `foods`/`orders`, bỏ cột `cart_revision` khỏi `carts` và bỏ bảng `idempotency_keys` trong `schema.sql`; đổi tên upgrade script thành `01_p2_order_concurrency.sql` (chỉ giữ `ck_foods_stock_non_negative`).
  - Xóa 6 lớp Idempotency, bỏ header `Idempotency-Key` ở `OrderController.create`, bỏ overload `OrderService.create(..., idempotencyKey)`, xóa `ErrorCodes.IDEMPOTENCY_CONFLICT` và khối `byteme.idempotency` trong `application.yml`.
  - Thu hẹp `TransientRetryExecutor` và `GlobalErrors` sang `PessimisticLockingFailureException` (xóa nhánh `OptimisticLockException`).
  - Tắt toàn bộ `Retry` filter trong `gatekeeper/src/main/resources/application.yml` (1 route pass-through duy nhất); xóa `kaggle/script/k6-retry-workload.js` và gỡ client retry/idempotency khỏi `k6-mixed-load.js` (còn 4 scenario gọi HTTP trực tiếp).
  - Khôi phục 3 bài test gốc bị ghi đè nhầm trong `DatabaseDesignTests.java`, cập nhật bộ test backend & gatekeeper, xóa `docs/phase2-comparison-plan.md`, và ghi chú phạm vi trên các dòng TV1 trong `docs/logs/workload-checklist.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `src/main/resources/db/schema.sql`, `src/main/resources/application.yml`
  - `[DELETE]` `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` & `[NEW]` `src/main/resources/db/upgrades/01_p2_order_concurrency.sql`
  - `[DELETE]` `entity/{IdempotencyKey,IdempotencyStatus}.java`, `repository/IdempotencyKeyRepository.java`, `service/{IdempotencyService,OrderResponseCodec}.java`, `platform/config/JacksonOrderResponseCodec.java`
  - `[MODIFY]` `entity/Cart.java`, `service/{CartService,OrderService}.java`, `controller/OrderController.java`, `shared/api/ErrorCodes.java`, `platform/resilience/TransientRetryExecutor.java`, `common/GlobalErrors.java`
  - `[MODIFY]` `gatekeeper/src/main/resources/application.yml`, `gatekeeper/src/main/java/org/example/gatekeeper/filter/RequestBodySizeLimitFilter.java`, `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperE2eTest.java`
  - `[MODIFY]` `src/test/java/org/example/{DatabaseDesignTests,Phase2ContractsTest,OrderServiceTest,OrderWebTest,RetryPolicyTest,OrderIntegrationTest,OrderConcurrencyTest,MenuCacheAndQueryTest}.java`
  - `[DELETE]` `kaggle/script/k6-retry-workload.js` & `[MODIFY]` `kaggle/script/{k6-mixed-load.js,k6-report-template.md,README.md}`
  - `[DELETE]` `docs/phase2-comparison-plan.md` & `[MODIFY]` `docs/logs/workload-checklist.md`, `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tinh giản schema còn 7 bảng nghiệp vụ (bỏ `foods.version`, `orders.version`, `carts.cart_revision`, bảng `idempotency_keys`) và thay upgrade script thành `01_p2_order_concurrency.sql`.
  - Xóa hoàn toàn tầng Idempotency và thu hẹp `TransientRetryExecutor` + `GlobalErrors` về `PessimisticLockingFailureException` (giữ nguyên `PESSIMISTIC_WRITE` và Lock Ordering `User → Cart → Order → Food id ASC`).
  - Gỡ bỏ `Retry` filter ở Gatekeeper (1 route pass-through) và xóa `k6-retry-workload.js` + client retry trong `k6-mixed-load.js`.
  - Khôi phục `DatabaseDesignTests.java`, cập nhật toàn bộ unit/web/integration/concurrency/e2e tests, xóa `docs/phase2-comparison-plan.md` và cập nhật ghi chú trên các dòng TV1 trong `docs/logs/workload-checklist.md`.
- **Verification:**
  - Backend non-Docker suite (`.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuQueryExplainTest"` trên JDK `temurin-21.0.12.1`): biên dịch sạch 91 file main & 31 file test (gồm tất cả Testcontainers classes); **`Tests run: 107, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, gồm `ArchitectureTest` `5/5`, `RetryPolicyTest` `8/8`, `OrderServiceTest` `10/10`, `OrderWebTest` `10/10`, `Phase2ContractsTest` `6/6`). Các test Testcontainers chưa chạy do máy cục bộ không có Docker.
  - Gatekeeper non-Docker suite (`.\mvnw.cmd -f gatekeeper/pom.xml test "-Dtest=!*IntegrationTest"`): **`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`** (`GatekeeperApplicationTest` `1/1`, `GatekeeperE2eTest` `5/5`).
  - ES module syntax check (`kaggle/script/k6-mixed-load.js` trên Node `v24.21.0`) & dry-run `buildMixedLoadReport`/`handleSummary`: `K6_REPORT_DRY_RUN_OK` (exit code `0`).

---

## [LOG-TV1-001] Refactor `org.example.dto` thành `request` và `response`

- **Timestamp:** 2026-12-13 17:11 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Tách các HTTP Request/Response DTO trong `src/main/java/org/example/dto/` sang 2 subpackage `org.example.dto.request` và `org.example.dto.response`.
- **Design Decisions:**
  - Dùng tên subpackage chuẩn `org.example.dto.request` (7 `*Request` DTO) và `org.example.dto.response` (8 API response DTO: `AccountRecord`, `TokenResponse`, `CartDto`, `CartItemDto`, `FoodDto`, `OrderDto`, `OrderItemDto`, `OrderPage`).
  - Giữ lại 7 DTO nội bộ (`AccessToken`, `AccountCredential`, `LoginCommand`, `LoginResult`, `MenuItemView`, `NewCustomer`, `RegisterCommand`) ở `org.example.dto` gốc.
  - Giữ nguyên tên class/record, annotation và JSON contract; chỉ di chuyển file, đổi `package` và cập nhật toàn bộ `import`/FQN trong `src/main` và `src/test`.
- **Planned / Changed Files:**
  - `[NEW]` `src/main/java/org/example/dto/request/{AddToCartRequest,CreateOrderRequest,FoodRequest,LoginRequest,RegisterRequest,StatusRequest,UpdateCartItemRequest}.java` & `[DELETE]` tương ứng tại `src/main/java/org/example/dto/`.
  - `[NEW]` `src/main/java/org/example/dto/response/{AccountRecord,CartDto,CartItemDto,FoodDto,OrderDto,OrderItemDto,OrderPage,TokenResponse}.java` & `[DELETE]` tương ứng tại `src/main/java/org/example/dto/`.
  - `[MODIFY]` `dto/{AccountCredential,LoginResult,MenuItemView}.java`, `controller/{Auth,Cart,Food,Order}Controller.java`, `service/{Cart,Food,Idempotency,Login,MenuQuery,Order,Register}Service.java`, `service/OrderResponseCodec.java`, `repository/{AccountRepository,MySqlAccountRepository}.java`, `platform/config/JacksonOrderResponseCodec.java`, và 11 file test (`{AuthWebAndService,FoodService,MenuCacheAndQuery,MenuCacheRedis,MenuQueryService,OrderConcurrency,OrderIntegration,OrderService,OrderWeb,Phase2Contracts,RetryPolicy}Test.java`).
- **Summary of Changes:** Di chuyển 15 file DTO vào 2 package con `org.example.dto.request` và `org.example.dto.response`, giữ 7 DTO nội bộ ở `org.example.dto`, bổ sung import chéo ở 3 DTO nội bộ và cập nhật toàn bộ `import`/FQN tại `src/main` và `src/test` (không còn tham chiếu cũ; giữ nguyên chữ ký API và hành vi nghiệp vụ).
- **Verification:** `mvnw.cmd test-compile` (JDK `temurin-21.0.12.1`) biên dịch thành công 97 file main và 31 file test; `mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuQueryExplainTest"` đạt `Tests run: 108, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, gồm `ArchitectureTest` 5/5 pass). Các lớp Testcontainers cần Docker chưa chạy thực thi do máy cục bộ không có Docker.
