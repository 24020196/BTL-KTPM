# Nhật ký Thay đổi (Changelog) — TV3 (Dự án ByteMe / KTPM)

> [← Changelog tổng (FROZEN)](../changelog.md) | [Codebase Delta TV3](./codebase-log.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận các tác vụ của **TV3** sau mốc đóng băng log tổng (`LOG-023` nghiệp vụ / `LOG-024` chốt mốc quản trị). Trên nhánh cá nhân/PR của **TV3**, mọi nhật ký thay đổi chỉ được ghi tại file này để tránh xung đột merge.

## Quy ước Entry

- **Mã log:** Tăng dần độc lập cho TV3: `LOG-TV3-001`, `LOG-TV3-002`, ... (entry mới nhất đặt ở trên cùng).
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi ở Bước 4 trước khi sửa code) → `DONE` (cập nhật ở Bước 5 sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## [LOG-TV3-007] Tổng hợp kết quả thí nghiệm Phase 2 trong `baocaothinghiem.md`

- **Timestamp:** 2026-12-16 21:33 → 21:40 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `914ff2d` (nhánh `feat/tv3-tn3-3rounds`)
- **Request:** Viết báo cáo tổng hợp các thí nghiệm đã thực hiện trong Phase 2.
- **Design Decisions:**
  - TV3 viết báo cáo tại thư mục gốc, đối chiếu TN1 đến TN4 theo từng vòng với dữ liệu JSON và biên bản nghiệm thu. Tách kết quả bảo mật khỏi số liệu tải.
  - Phân biệt kết quả đo lại TN2 với trạng thái V2 trên checklist. Giữ nguyên checklist, log tổng, log của thành viên khác, dữ liệu đo và bản review có sẵn.
- **Planned / Changed Files:**
  - `[NEW]` `baocaothinghiem.md`
  - `[MODIFY]` `docs/logs/tv3/changelog.md`, `docs/logs/tv3/codebase-log.md`
- **Summary of Changes:**
  - Tạo [baocaothinghiem.md](../../../baocaothinghiem.md) tổng hợp kết quả đo của cả 4 thí nghiệm `TN1`–`TN4` (`14` vòng tải chính, `802,862` yêu cầu HTTP), tách riêng phần OWASP ZAP/BOLA (`72/72` RBAC, `4/4` cross-owner) và thử nghiệm chỉ mục MySQL (`LOG-TV2-001`), đối chiếu rõ trạng thái `V2` trên checklist với kết quả đo lại, và đề xuất 3 hướng kiểm chứng tiếp theo.
- **Verification:**
  - Kiểm tra `40/40` liên kết Markdown tương đối trong `baocaothinghiem.md`: `0` link gãy, `0` `file://`.
  - Không thay đổi mã nguồn Java/config nên không cần chạy lại `./mvnw test`. Commit & push nhánh `feat/tv3-tn3-3rounds` lên `origin`.

---

## [LOG-TV3-006] Viết lại `README.md` tổng hợp thành quả Phase 2, cải tiến và kết quả `TN1`–`TN4` (áp dụng Humanizer v4.0.0)

- **Timestamp:** 2026-12-16 21:18 → 21:21 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `0d0afbc` (nhánh `feat/tv3-tn3-3rounds`)
- **Request:** Viết lại `README.md` làm rõ các phần nhóm đã làm được trong Phase 2, các điểm cải tiến kiến trúc và các thí nghiệm đã thực hiện (`TN1`–`TN4`), áp dụng quy tắc tránh văn phong AI (Humanizer v4.0.0).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV3** trên nhánh `feat/tv3-tn3-3rounds`, ghi log vào `docs/logs/tv3/` (`LOG-TV3-006`), không chạm `docs/logs/workload-checklist.md`, file `FROZEN`, `Progress Summary`, `docs/logs/tv{1,2,4}/` hay `phase2-benchmark/results/review-tn1-tn4.md`.
  - Cập nhật đồng bộ theo trạng thái mã nguồn sau `LOG-TV3-005` (không còn `LoadSheddingFilter` hay `platform/web/`), trích dẫn số liệu thực đo trực tiếp từ `phase2-benchmark/results/tn{1..4}/nghiemthu.md` kèm hạn chế thực tế, giữ nguyên lệnh cài đặt/chạy test/API chính xác và rà soát toàn bộ 26 mẫu Humanizer v4.0.0.
- **Planned / Changed Files:**
  - `[MODIFY]` `README.md`
  - `[MODIFY]` `docs/logs/tv3/{changelog.md,codebase-log.md}`
- **Summary of Changes:**
  - Viết lại toàn bộ `README.md` (7 mục) làm rõ 4 nhóm cải tiến Phase 2 (đồng thời & DB Retry, Redis Cache-Aside & Logical CQRS, Auth Bulkhead & Rate Limit, Gatekeeper & OWASP ZAP/BOLA), tổng hợp bảng kết quả & giới hạn thực tế của cả 4 thí nghiệm `TN1`–`TN4` (`84` file JSON), cập nhật cây mã nguồn không còn `platform/web/`, cập nhật số lượng test (`168` backend + `7` gatekeeper) và sửa 2 liên kết gãy cũ từng trỏ tới `kaggle/`.
  - Áp dụng đầy đủ 26 mẫu Humanizer v4.0.0: văn phong trung tính trực diện, không dùng dấu gạch ngang nối mệnh đề (`0` em/en dash), không dùng đường kẻ `---` giữa mọi mục, không in đậm trang trí mọi đầu dòng, tiêu đề dạng câu thường, giữ nguyên toàn bộ định danh/lệnh/số liệu thực đo.
- **Verification:**
  - Chạy `audit_readme.py`: `22/22` liên kết Markdown tương đối hợp lệ (`0` gãy, `0` `file://`), `0` em-dash/en-dash, `0` đường kẻ `---`, `platform/web` không còn xuất hiện, đối khớp `84` file JSON thực tế trong `phase2-benchmark/results/tn{1..4}/`.
  - Không thay đổi mã nguồn Java/config nên không cần chạy lại `./mvnw test`. Kiểm tra phân quyền `git status --short` chỉ chạm `README.md` và `docs/logs/tv3/{changelog,codebase-log}.md`.

---

## [LOG-TV3-005] Gỡ bỏ `LoadSheddingFilter` (`4.3`) khỏi `src/` & đồng bộ test/tài liệu TN3

- **Timestamp:** 2026-12-16 20:58 → 21:05 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `b604bf3` (nhánh `feat/tv3-tn3-3rounds`)
- **Request:** Gỡ bỏ toàn bộ code, cấu hình và unit test liên quan đến `LoadSheddingFilter` (`4.3`) trong `src/`, giữ nguyên các hợp đồng dùng chung `C3` (`ErrorCodes`) và đồng bộ ghi chú tài liệu TN3 + checklist TV3.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV3** trên nhánh `feat/tv3-tn3-3rounds`, ghi log vào `docs/logs/tv3/` (`LOG-TV3-005`), chỉ cập nhật đúng dòng thuộc `Owner: TV3` (`T3.5`, `W4.5`, `V3`) trong `docs/logs/workload-checklist.md`; không chạm file `FROZEN`, 2 bảng `Progress Summary`, `docs/logs/tv{1,2,4}/` hay `phase2-benchmark/results/review-tn1-tn4.md`.
  - Xóa `LoadSheddingFilter.java`, `LoadSheddingFilterTest.java`; gỡ wiring `LoadSheddingFilter` khỏi `SecurityConfiguration.publicAuth(...)`, gỡ `byteme.load-shedding.*` khỏi `application.yml`, gỡ assertions `LoadSheddingFilter` khỏi `AuthResilienceTest.java` (giữ trọn 3 kịch bản E2E Tomcat thật cho `4.1 Bulkhead` & `4.2 Rate Limit`), giữ nguyên toàn bộ hằng số trong `ErrorCodes.java` (`C3`).
  - Xác minh bằng full `.\mvnw.cmd test` trên Docker Testcontainers.
- **Planned / Changed Files:**
  - `[DELETE]` `src/main/java/org/example/platform/web/LoadSheddingFilter.java`
  - `[DELETE]` `src/test/java/org/example/LoadSheddingFilterTest.java`
  - `[MODIFY]` `src/main/java/org/example/config/SecurityConfiguration.java`
  - `[MODIFY]` `src/main/resources/application.yml`
  - `[MODIFY]` `src/main/java/org/example/shared/api/ErrorCodes.java`
  - `[MODIFY]` `src/test/java/org/example/AuthResilienceTest.java`
  - `[MODIFY]` `docs/ThiNghiem/tn3-auth-resilience-spec.md`
  - `[MODIFY]` `phase2-benchmark/results/tn3/nghiemthu.md`
  - `[MODIFY]` `docs/logs/tv3/{changelog.md,codebase-log.md}`
  - `[MODIFY]` `docs/logs/workload-checklist.md` (chỉ dòng `T3.5`, `W4.5`, `V3`)
- **Summary of Changes:**
  - Xóa `LoadSheddingFilter.java` (và thư mục rỗng `src/main/java/org/example/platform/web/`) cùng `LoadSheddingFilterTest.java`.
  - Gỡ wiring `LoadSheddingFilter` và các tham số `byteme.load-shedding.*` khỏi `SecurityConfiguration.publicAuth(...)` (`LoginIpFilter` gắn trực tiếp sau `InternalGatewayFilter`), xóa khối `byteme.load-shedding` khỏi `src/main/resources/application.yml`, cập nhật dòng Javadoc đầu file `ErrorCodes.java` (giữ nguyên 100% hằng số `C3`), và cập nhật `AuthResilienceTest.java` giữ nguyên 3 kịch bản E2E cho `4.1 BulkheadPasswordHasher` + `4.2 Rate Limit`.
  - Đồng bộ ghi chú phạm vi mục `4.3` trong `docs/ThiNghiem/tn3-auth-resilience-spec.md`, `phase2-benchmark/results/tn3/nghiemthu.md` và các dòng `T3.5`, `W4.5`, `V3` (thuộc TV3) trong `docs/logs/workload-checklist.md`.
- **Verification:**
  - Quét toàn bộ `src/` theo regex `shedding|LoadShedding|MAX_IN_FLIGHT|max-in-flight`: **`0` kết quả còn sót**.
  - Chạy full **`.\mvnw.cmd test`** trên Docker `29.8.0` Testcontainers (MySQL `8.4` + Redis `7`): **`Tests run: 168, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`** (`ArchitectureTest` `5/5`, `Phase2ContractsTest` `6/6`, `BulkheadPasswordHasherTest` `3/3`, `LoginIpFilterTest` `3/3`, `AuthWebAndServiceTest`, `AuthResilienceTest` `3/3`, `AuthIntegrationTest`, `OrderConcurrencyTest`, `RetryPolicyTest` `9/9`, ...).
  - Kiểm tra liên kết Markdown tương đối (`0` link gãy, `0` `file://`) và `git diff main -- docs/logs/` (chỉ chạm `docs/logs/tv3/*` và đúng dòng `T3.5`, `W4.5`, `V3` trong `workload-checklist.md`; không chạm `FROZEN`, `Progress Summary`, `tv{1,2,4}/`, hay `review-tn1-tn4.md`).

---

## [LOG-TV3-004] Tinh gọn TN3 về 3 vòng sạch (`base → v1_bulkhead → v2_ratelimit`) trên cùng nền DB có khóa, bổ sung đối soát tồn kho & đo lại trên Kaggle CLI

- **Timestamp:** 2026-12-16 20:16 → 20:55 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1542b0b` (nhánh `feat/tv3-tn3-3rounds` từ `main`)
- **Request:** Thực hiện Lựa chọn 2 theo phản biện `review-tn1-tn4.md`: bỏ vòng `v3_shedding` (`LoadSheddingFilter`) khỏi phạm vi benchmark TN3 trên Kaggle đơn IP (giữ nguyên code Java `LoadSheddingFilter` và `AuthResilienceTest` trên nhánh chính), cố định chung nền DB có khóa/retry của `main` cho cả 3 vòng `base → v1_bulkhead → v2_ratelimit`, bổ sung kiểm tra đối soát kho (`no_negative_stock` & `stock_conservation`) vào `runner_tn3.py`, build lại 3 JAR sạch, chạy lại 3 vòng `full` trên Kaggle CLI và cập nhật báo cáo `nghiemthu.md` (`18/18` JSON).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV3** trên nhánh `feat/tv3-tn3-3rounds`, ghi log vào `docs/logs/tv3/` (`LOG-TV3-004`), chỉ cập nhật đúng các dòng thuộc TV3 (`W4.5`, `V3`) trong `docs/logs/workload-checklist.md`; không chạm file `FROZEN`, 2 bảng `Progress Summary`, `docs/logs/tv{1,2,4}/` hay file untracked `phase2-benchmark/results/review-tn1-tn4.md`.
  - Dựng 3 nhánh local cô lập qua `git worktree` từ `main` (`1542b0b`, giữ nguyên 100% lớp DB/Lock/Retry của TV1 và tắt `BYTEME_CACHE_ENABLED=false`, không gắn `LoadSheddingFilter`): `tn3/v0-base` (`3eeb1f3`) → `tn3/v1-bulkhead` (`cf99738`, `+4.1` `BulkheadPasswordHasher` `Semaphore(8)`) → `tn3/v2-ratelimit` (`be80051`, `+4.2` Redis Rate Limit + `/register` + HMAC `ClientIpResolver`).
  - Bổ sung `no_negative_stock` & `stock_conservation` (6 món) vào `runner_tn3.py` và rút gọn `ROUND_CHOICES` / `TN3_ROUND_JARS` / `run-tn3-round.ps1` / `tn3-auth-resilience-spec.md` về 3 vòng (`18` JSON), xóa thư mục cũ `phase2-benchmark/results/tn3/v3_shedding/`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/ThiNghiem/tn3-auth-resilience-spec.md`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/tn3/{k6_tn3.js,runner_tn3.py}`
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[MODIFY]` `phase2-benchmark/scripts/run-tn3-round.ps1`
  - `[DELETE]` `phase2-benchmark/results/tn3/v3_shedding/*` (`6` file JSON)
  - `[MODIFY]` `phase2-benchmark/results/tn3/{base,v1_bulkhead,v2_ratelimit}/*.json` (`18` file JSON mới)
  - `[MODIFY]` `phase2-benchmark/results/tn3/nghiemthu.md`
  - `[MODIFY]` `docs/logs/tv3/{changelog.md,codebase-log.md}`
  - `[MODIFY]` `docs/logs/workload-checklist.md` (chỉ dòng `W4.5` và `V3`)
- **Summary of Changes:**
  - Rút gọn bộ benchmark TN3 (`k6_tn3.js`, `runner_tn3.py`, `benchmark_runner.ipynb`, `run-tn3-round.ps1`, `tn3-auth-resilience-spec.md`) về đúng 3 vòng sạch `base → v1_bulkhead → v2_ratelimit`, bỏ `auth.load_shedding.*` khỏi tập metric TN3 (giữ nguyên cho `TN4` và giữ nguyên mã nguồn Java `LoadSheddingFilter` trong `src/`), đồng thời bổ sung đối soát SQL sống `no_negative_stock` & `stock_conservation` (6 món) vào `runner_tn3.py`.
  - Dựng lại 3 nhánh cô lập từ `main` (`1542b0b`) trên cùng nền DB có khóa/Retry, test & build 3 JAR sạch vào `phase2-benchmark/dataset/jars/tn3/`: `application-v0-base.jar` (`3eeb1f3`, `112/112` tests, `76,367,343` B), `application-v1-bulkhead.jar` (`cf99738`, `112/112` tests, `76,367,506` B), `application-v2-ratelimit.jar` (`be80051`, `115/115` tests, `76,367,914` B, `git diff 1542b0b` chỉ gỡ `LoadSheddingFilter` tại `SecurityConfiguration.java`), gỡ sạch 3 worktree.
  - Cập nhật Dataset `cuongpluss/byteme-phase-2-benchmark-dataset` (`-r tar`), chạy tuần tự 3 vòng `full` trên Kaggle CPU (versions 5–7), export `18/18` JSON mới về `phase2-benchmark/results/tn3/{base,v1_bulkhead,v2_ratelimit}/`, xóa thư mục cũ `results/tn3/v3_shedding/`, khôi phục `dataset-metadata.json`, `kernel-metadata.json` & `benchmark_runner.ipynb` về mặc định repo, viết lại báo cáo `phase2-benchmark/results/tn3/nghiemthu.md` và chốt `DONE` cho `W4.5` & `V3`.
- **Verification:**
  - Kiểm tra cú pháp: `py_compile` (`runner_tn3.py`), `ast.parse` (`9/9` code cells `benchmark_runner.ipynb`), `node --input-type=module --check` (`k6_tn3.js`), PowerShell `Language.Parser::ParseFile` (`run-tn3-round.ps1`), và `grafana/k6:0.54.0 inspect` (`full`) đều pass exit `0`.
  - Kiểm thử trên 3 worktree build JAR: `tn3/v0-base` `112/112`, `tn3/v1-bulkhead` `112/112`, `tn3/v2-ratelimit` `115/115` (gồm `ArchitectureTest` `5/5`, `BulkheadPasswordHasherTest`, `LoginIpFilterTest`, `RetryPolicyTest` `9/9`, `GlobalErrorsTest`). Nhánh `feat/tv3-tn3-3rounds` không sửa mã Java trong `src/`.
  - Kiểm toán `18/18` JSON (`audit_tn3_3rounds.py` pass 100%): `k6_returncode=0`, `dropped_iterations=0`, `setup_warnings=[]`, `500_INTERNAL_ERROR=0`, `no_negative_stock=0`, `stock_conservation.total_abs_diff=0`, `orders_match_k6_201.diff=0`, `registered_users_integrity.diff=0`, `foods_503_leak=0`, `orders_503_leak=0`, `post_auth_bcrypt_active=0.0`, `keys_without_ttl=0`, và đối soát Actuator khớp tuyệt đối `diff=0` (`delta == k6 + 8*N + 11`: `65,040`, `76,303`, `87,592`) trên cả `3/3` vòng. Tiến hóa đơn điệu `base → v1_bulkhead → v2_ratelimit`: `http_reqs` `63,813 → 74,980 → 86,261` (`+35.2%`), `order_create 201` `3,873 → 4,612 → 5,303` (`+36.9%`), `foods_list p95` `519.0 → 366.0 → 259.9 ms` (`-49.9%`, `p99=423.8 ms`), `auth_register p95` `1,113.3 → 669.0 → 16.2 ms` (`-98.5%`), tài khoản rác `/register` `2,692 → 3,070 → 16` (`-99.4%`, chỉ `2` khóa IP Redis dù `7,264` XFF giả).
  - Kiểm tra liên kết Markdown tương đối (`0` link gãy, `0` `file://`) và `git diff main -- docs/logs/` (chỉ chạm `docs/logs/tv3/*` và đúng dòng `W4.5`, `V3` trong `workload-checklist.md`; không chạm `FROZEN`, `Progress Summary`, `tv{1,2,4}/`, hay `review-tn1-tn4.md`).

---

## [LOG-TV3-003] Bước `W4.5` & `V3` — Đẩy Dataset, chạy đủ 4 vòng `full` TN3 trên Kaggle, export 24 JSON & lập báo cáo nghiệm thu `nghiemthu.md`

- **Timestamp:** 2026-12-16 09:54 → 10:21 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `8bef0fc` (nhánh `feat/tv3-tn3-benchmark`)
- **Request:** Đẩy bộ Dataset TN3 (`4` JAR + `k6 v0.54.0` + `schema.sql` + `tn3-seed.sql` + `scripts/`) lên Kaggle dưới tài khoản `cuongpluss`, chạy đủ 4 vòng `full` (`base`, `v1_bulkhead`, `v2_ratelimit`, `v3_shedding`) theo cơ chế `1 vòng = 1 JAR` bằng `run-tn3-round.ps1 -Push -Wait`, export đủ `4 × 6 = 24` file JSON phân tích về `phase2-benchmark/results/tn3/<round>/`, lập báo cáo nghiệm thu `phase2-benchmark/results/tn3/nghiemthu.md` và chốt `DONE` cả `W4.5` & `V3`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV3** (`docs/logs/tv3/`), tạm cấu hình `dataset-metadata.json` & `kernel-metadata.json` sang `cuongpluss/byteme-phase-2-benchmark-{dataset,runner}` trong suốt phiên chạy Kaggle và khôi phục về trạng thái gốc trước khi commit để tránh xung đột với metadata của TV1.
  - Đẩy Dataset bằng `kaggle datasets create -p phase2-benchmark/dataset -r tar` sau khi xóa sạch `__pycache__`; chạy tuần tự 4 vòng `full` (`ramping-vus` 3 phút `20 → 80 → 200 → 0 VUs`), kiểm toán kế toán `diff=0` trên toàn bộ `311,722` request trước khi chốt `W4.5` & `V3` (`DONE`).
  - Lập báo cáo `phase2-benchmark/results/tn3/nghiemthu.md` theo chuẩn `k6-testing-verify` & `phase2-benchmark-playbook` dùng 100% liên kết Markdown tương đối, phân tích trung thực cả điểm mạnh lẫn ghi chú minh bạch về `auth.load_shedding.rejected.503 = 0.0` (đỉnh `9.0 <= 16` do đơn IP loopback bị `LoginIpFilter` Redis Lua cắt nhanh trong `~11ms`).
- **Planned / Changed Files:**
  - `[NEW]` `phase2-benchmark/results/tn3/{base,v1_bulkhead,v2_ratelimit,v3_shedding}/{run_result,http_metrics,baseline_state,post_state,telemetry_samples,env_readiness}.json` (`24` file)
  - `[NEW]` `phase2-benchmark/results/tn3/nghiemthu.md`
  - `[MODIFY]` `docs/logs/tv3/{changelog.md,codebase-log.md}`
  - `[MODIFY]` `docs/logs/workload-checklist.md` (chỉ dòng `W4.5` và `V3`)
- **Summary of Changes:**
  - Đẩy Dataset `cuongpluss/byteme-phase-2-benchmark-dataset` (`-r tar`) và chạy hoàn tất cả 4 vòng `full` (`1 vòng = 1 JAR`) trên Kaggle CPU (`4 vCPU / 30 GB RAM`), export đủ `24/24` JSON về `phase2-benchmark/results/tn3/{base,v1_bulkhead,v2_ratelimit,v3_shedding}/`.
  - Lập báo cáo nghiệm thu `phase2-benchmark/results/tn3/nghiemthu.md` đối chiếu tiến hóa `Base → +4.1 → +4.2 → +4.3`: thông lượng tăng `+60.6%` (`59,739 → 95,945` reqs), `GET /api/foods p95` giảm `3.5×` (`587.7 → 170.1 ms`, `p99 = 288.3 ms`, `0` lần `503`), user rác `/register` giảm `99.3%` (`2,514 → 17` user bất chấp `8,014` header `X-Forwarded-For` giả), `0` lỗi `500`, `0` permit leak, `0` key Redis thiếu TTL.
  - Khôi phục `dataset-metadata.json`, `kernel-metadata.json` và `benchmark_runner.ipynb` về mặc định sạch; chốt `DONE` cho `W4.5` & `V3` trong `docs/logs/workload-checklist.md`.
- **Verification:**
  - Kiểm toán `24/24` JSON (`audit_tn3.py`): cả `4/4` vòng đạt `k6_returncode=0`, `dropped_iterations=0`, `setup_warnings=[]`, khớp kế toán tuyệt đối `diff=0` trên `311,722` reqs (`backend_biz / k6 == 1.0000` sau khi trừ `sample_count*10 + 13` lệnh poll Actuator), `v3_shedding` đạt `check_pass_rate=100%` trên `7/7` endpoint, `foods_503_leak=0`, `orders_503_leak=0`, `500=0`, `post_active_permits={bcrypt: 0.0, load_shedding: 0.0}`, `keys_without_ttl=0`.
  - Kiểm tra liên kết Markdown tương đối trong `phase2-benchmark/results/tn3/nghiemthu.md` và `docs/logs/workload-checklist.md` (`0` link gãy, `0` `file://`).
  - Kiểm tra phân quyền `git diff main -- docs/logs/`: chỉ chạm `docs/logs/tv3/{changelog,codebase-log}.md` và đúng 3 dòng `W4.4`, `W4.5`, `V3` trong `docs/logs/workload-checklist.md` (`0` sửa `Progress Summary`, `FROZEN`, `tv{1,2,4}/` hay mã Java). Không sửa mã Java nên không chạy `./mvnw test`.

---

## [LOG-TV3-002] Bước `W4.5` (Phần chuẩn bị) — Dựng 4 nhánh lũy tiến TN3, build 4 JAR, cập nhật Notebook/Script & đóng gói Dataset cho Kaggle Web UI

- **Timestamp:** 2026-12-16 09:33 → 09:46 (+07:00)
- **Status:** `DONE` *(phần chuẩn bị & đóng gói; dòng `W4.5` trong `workload-checklist.md` giữ `IN_PROGRESS` chờ chạy đủ 4 vòng `full` trên Kaggle & export 24 JSON)*
- **Baseline Commit:** `7159231` (nhánh `feat/tv3-tn3-benchmark`) & `be5eb8a` (`phase1-baseline`)
- **Request:** Thực hiện phần chuẩn bị của bước `W4.5` (Track TV3): dựng 4 nhánh local lũy tiến (`tn3/v0-base`, `tn3/v1-bulkhead`, `tn3/v2-ratelimit`, `tn3/v3-shedding`) qua `git worktree`, chạy unit test không cần Docker & build 4 JAR vào `phase2-benchmark/dataset/jars/tn3/`, cập nhật `benchmark_runner.ipynb` hỗ trợ `EXPERIMENT_ID = "TN1" | "TN3"`, tạo `run-tn3-round.ps1`, đóng gói Dataset (kèm `k6 v0.54.0` + zip cho Kaggle Web UI) và cung cấp hướng dẫn chạy 4 vòng `full` trên Kaggle.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV3** trên nhánh `feat/tv3-tn3-benchmark`, ghi log vào `docs/logs/tv3/` (`LOG-TV3-002`); chỉ chuyển dòng `W4.5` trong `docs/logs/workload-checklist.md` sang `IN_PROGRESS` (chỉ tick `DONE` sau khi chạy xong đủ 4 vòng `full` trên Kaggle và export đủ `24` JSON).
  - Dùng `git worktree` tạm ngoài cây repo (`scratch/worktrees/`) cho 4 nhánh cô lập `tn3/v0-base` (từ `be5eb8a` + `exception.md` + `/actuator/metrics`, `0` sửa `service/`/`repository/`) → `tn3/v1-bulkhead` (`+4.1` `BulkheadPasswordHasher` `Semaphore(8)` + `503 AUTH_BUSY`) → `tn3/v2-ratelimit` (`+4.2` Redis Rate Limit + `/register` + `ClientIpResolver`) → `tn3/v3-shedding` (`+4.3` `LoadSheddingFilter(16)`, đồng bộ backend hiện hành); gỡ toàn bộ worktree sau khi build xong.
  - Cập nhật `phase2-benchmark/kernel/benchmark_runner.ipynb` chọn `EXPERIMENT_ID = "TN1" | "TN3"` (giữ 100% tương thích TN1), bổ sung `TN3_ROUND_JARS`, cấu hình `BYTEME_CACHE_ENABLED=False`, `BYTEME_RATE_LIMIT_REDIS_ENABLED=(round in ("v2_ratelimit", "v3_shedding"))`, `AUTH_LOGIN_IP_LIMIT=100` và tạo `phase2-benchmark/scripts/run-tn3-round.ps1`.
  - Đóng gói `phase2-benchmark/dataset/` (4 JAR + `k6` + `schema.sql` + `tn3-seed.sql` + `scripts/`, xóa sạch `__pycache__`) và tạo `byteme-tn3-dataset.zip` trong `scratch/` cho quy trình upload Kaggle Web UI.
- **Planned / Changed Files:**
  - `[LOCAL BRANCHES]` `tn3/v0-base` (`8219ab9`), `tn3/v1-bulkhead` (`e31922f`), `tn3/v2-ratelimit` (`73eaa6f`), `tn3/v3-shedding` (`e53163b`)
  - `[STAGED ARTIFACTS (gitignored)]` `phase2-benchmark/dataset/jars/tn3/application-v{0-base,1-bulkhead,2-ratelimit,3-shedding}.jar`, `phase2-benchmark/dataset/bin/k6`, `phase2-benchmark/dataset/seed/{schema.sql,tn3-seed.sql}`
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[NEW]` `phase2-benchmark/scripts/run-tn3-round.ps1`
  - `[NEW]` `phase2-benchmark/results/tn3/.gitkeep`
  - `[MODIFY]` `docs/logs/tv3/{changelog.md,codebase-log.md}`
  - `[MODIFY]` `docs/logs/workload-checklist.md` (chỉ dòng `W4.5` → `IN_PROGRESS`)
- **Summary of Changes:**
  - Dựng 4 nhánh local cô lập qua `git worktree`, chạy unit test không cần Docker & build 4 file JAR vào `phase2-benchmark/dataset/jars/tn3/`:
    - `tn3/v0-base` (`8219ab9`): `application-v0-base.jar` (`66,984,486` bytes, SHA-256 `99B9EB7561E492B9...`).
    - `tn3/v1-bulkhead` (`e31922f`): `application-v1-bulkhead.jar` (`66,989,472` bytes, SHA-256 `0B93EF6673DEFBA7...`).
    - `tn3/v2-ratelimit` (`73eaa6f`): `application-v2-ratelimit.jar` (`76,325,512` bytes, SHA-256 `21AFD46E137ACBF4...`).
    - `tn3/v3-shedding` (`e53163b`): `application-v3-shedding.jar` (`76,368,195` bytes, SHA-256 `F93F9867105B7A85...`).
  - Gỡ sạch toàn bộ 4 worktree tạm (`git worktree list` chỉ còn repo chính).
  - Cập nhật `phase2-benchmark/kernel/benchmark_runner.ipynb` hỗ trợ `EXPERIMENT_ID = "TN1" | "TN3"`, tạo `phase2-benchmark/scripts/run-tn3-round.ps1` & `phase2-benchmark/results/tn3/.gitkeep`.
  - Chạy `prepare-dataset.ps1 -SkipJars -DownloadK6 -SeedFile phase2-benchmark\seeds\tn3-seed.sql` stage `bin/k6` (`64,159,964` bytes), `seed/schema.sql`, `seed/tn3-seed.sql` và nén `byteme-tn3-dataset.zip` (ngoài repo) phục vụ upload lên Kaggle Web UI.
- **Verification:**
  - `tn3/v0-base` (`8219ab9`): `git diff --stat be5eb8a -- src/main/java/org/example/service src/main/java/org/example/repository` rỗng; `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` pass **`65/65`** (`ArchitectureTest 5/5`, `GlobalErrorsTest 7/7`).
  - `tn3/v1-bulkhead` (`e31922f`): `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` pass **`68/68`** (`ArchitectureTest 5/5`, `BulkheadPasswordHasherTest 3/3`).
  - `tn3/v2-ratelimit` (`73eaa6f`): `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` pass **`74/74`** (`ArchitectureTest 5/5`, `LoginIpFilterTest 3/3`, `RateLimiterTest 4/4`, `RedisRateLimitStoreTest 2/2`).
  - `tn3/v3-shedding` (`e53163b`): `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuCacheRedisTest,!OrderConcurrencyTest"` pass **`115/115`** (`ArchitectureTest 5/5`, `LoadSheddingFilterTest 3/3`, `RetryPolicyTest 9/9`, ...).
  - Notebook `benchmark_runner.ipynb`: `NOTEBOOK_TN3_UPDATED_OK total_cells=15 code_cells=9` (`ast.parse` pass `9/9`).
  - Script `run-tn3-round.ps1`: `PS1_PARSE_ERRORS=0`, dry-run `-SourceDir` lọc xuất đúng 6 file JSON phân tích (bỏ qua `k6_stdout.log` & `private.pem`) và chặn lỗi lệch `round` (`DRYRUN_MISMATCH_BLOCKED_OK`).
  - Dataset staging: đủ `4` JAR + `bin/k6` + `seed/{schema,tn3-seed}.sql` + `scripts/{common,tn1,tn3}/`, `0` `__pycache__`. Chưa chỉnh sửa mã nguồn Java trên nhánh chính `feat/tv3-tn3-benchmark`.

---

## [LOG-TV3-001] Bước `W4.4` — Chuẩn bị bộ thu thập thí nghiệm TN3 (`Auth Resilience`) & verify `smoke`

- **Timestamp:** 2026-12-16 09:17 → 09:27 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `343ed6d` (nhánh `feat/tv3-tn3-benchmark`)
- **Request:** Thực hiện bước `W4.4` của TV3 theo `docs/logs/workload-checklist.md` (chia thành 5 commit): đồng bộ `docs/ThiNghiem/tn3-auth-resilience-spec.md` theo chuẩn RFC 9110 (`exception.md`), mở rộng tương thích ngược `scripts/common/`, tạo `phase2-benchmark/seeds/tn3-seed.sql`, `phase2-benchmark/dataset/scripts/tn3/{k6_tn3.js,runner_tn3.py}` và verify `smoke`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV3** trên nhánh `feat/tv3-tn3-benchmark`, ghi log phân vùng vào `docs/logs/tv3/` (`LOG-TV3-001`) và chỉ cập nhật dòng `W4.4` trong `docs/logs/workload-checklist.md` (không chạm file `FROZEN`, 2 bảng `Progress Summary` hay `docs/logs/tv{1,2,4}/`).
  - Mô hình tải (`k6-create` Test Spec): Closed model `ramping-vus` 3 phút cho `full` (`20 → 80 → 200 → 0 VUs`) và `constant-vus` (`5 VUs / 25s`) cho `smoke`, gọi trực tiếp Backend `:8080` (`0` HTTP retry, `BYTEME_CACHE_ENABLED=false`), chế độ **Pure Raw-Metrics Collection** (không đặt `options.thresholds`, không hardcode `PASS`/`FAIL`).
  - Đồng bộ hợp đồng HTTP trong `docs/ThiNghiem/tn3-auth-resilience-spec.md` theo `exception.md` (RFC 9110) và mã nguồn thật: `503 AUTH_BUSY` (`Retry-After` + `Cache-Control: no-store`) cho cả `BulkheadPasswordHasher` & `LoadSheddingFilter` (phân tách qua Micrometer `auth.bcrypt.rejected.503` vs `auth.load_shedding.rejected.503`), `429 LOGIN_RATE_LIMITED` / `REGISTER_RATE_LIMITED`, loại bỏ mã giả định cũ `423`/`504`/`500 AUTH_QUEUE_OVERFLOW`.
  - Mở rộng tương thích ngược `common/k6_common.js` (public endpoints không gửi `Authorization`, `extraHeaders` cho `X-Forwarded-For` giả, kiểm tra `kind: 'protect'` + `Retry-After` & `Cache-Control: no-store`) và `common/telemetry.py` (`extra_peak_metrics` & đọc tagged counter `auth.rate_limit.429`), giữ nguyên 100% tương thích với TN1.
  - Giữ 4 vòng benchmark chính (`base`, `v1_bulkhead`, `v2_ratelimit`, `v3_shedding`) chạy thuần đồng nhất không dừng Redis giữa chừng; tách kiểm chứng fallback `InMemoryRateLimitStore` thành cờ tùy chọn `--verify-redis-fallback` trong `runner_tn3.py`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/ThiNghiem/tn3-auth-resilience-spec.md`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/common/k6_common.js`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/common/telemetry.py`
  - `[NEW]` `phase2-benchmark/seeds/tn3-seed.sql`
  - `[NEW]` `phase2-benchmark/dataset/scripts/tn3/k6_tn3.js`
  - `[NEW]` `phase2-benchmark/dataset/scripts/tn3/runner_tn3.py`
  - `[MODIFY]` `docs/logs/tv3/changelog.md`
  - `[MODIFY]` `docs/logs/tv3/codebase-log.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md` (chỉ dòng `W4.4`)
- **Summary of Changes:**
  - **Commit 1 (`fb8a29a`):** Ghi `LOG-TV3-001` (`IN_PROGRESS`) và đồng bộ toàn bộ `docs/ThiNghiem/tn3-auth-resilience-spec.md` theo chuẩn RFC 9110 (`exception.md`) và mã nguồn thật (`503 AUTH_BUSY` + Micrometer `auth.*`, `429 LOGIN/REGISTER_RATE_LIMITED`, 4 vòng `base`/`v1_bulkhead`/`v2_ratelimit`/`v3_shedding`).
  - **Commit 2 (`0683726`):** Mở rộng tương thích ngược `common/k6_common.js` (bỏ `Authorization` khi `token` rỗng, thêm `extraHeaders`, hỗ trợ phân loại `kind: 'protect'` xác minh `Retry-After` & `Cache-Control: no-store` chỉ trên endpoint được phép) và `common/telemetry.py` (`fetch_actuator_metric` hỗ trợ tag filter, `fetch_tagged_counters`/`compute_tagged_delta`, `extra_peak_metrics` cho `TelemetrySampler`).
  - **Commit 3 (`965353b`):** Tạo `phase2-benchmark/seeds/tn3-seed.sql` idempotent cho MySQL `8.4` (`38` users gồm `1 ADMIN`, `2 EMPLOYEE`, `15` background `CUSTOMER`, `20` login-target `CUSTOMER`; `4` categories; `6` foods `ACTIVE` tồn kho `50,000`/món; carts/orders rỗng).
  - **Commit 4 (`d41f0dd`):** Tạo `phase2-benchmark/dataset/scripts/tn3/k6_tn3.js` (phủ `6/6` endpoint TN3 + `cart_add`, `0` HTTP retry, không `thresholds`, ``http.url`...` ``, tách `2xx`/`4xx`/`429`/`503 AUTH_BUSY`, `dummyHash`, giả `X-Forwarded-For`, đếm rò `foods_503_leak_total`/`orders_503_leak_total`) và `phase2-benchmark/dataset/scripts/tn3/runner_tn3.py` (3 pha thu thập số liệu thuần, dọn `byteme:rl:*` sau setup, tính `auth_delta` + `auth_rate_limit_429_by_tag_delta`, kiểm tra `post_active_permits == 0`, SQL/Redis TTL check và cờ `--verify-redis-fallback`).
  - **Commit 5:** Chốt `LOG-TV3-001` (`DONE`), ghi delta vào `docs/logs/tv3/codebase-log.md` và cập nhật `W4.4` → `DONE` kèm `Evidence` trong `docs/logs/workload-checklist.md`.
- **Verification:**
  - Cú pháp Python & ES module: `python -m py_compile` (`common/telemetry.py`, `tn1/runner_tn1.py`, `tn3/runner_tn3.py`) và `node --input-type=module --check` (`common/k6_common.js`, `tn1/k6_tn1.js`, `tn3/k6_tn3.js`) đều exit `0`.
  - MySQL `8.4` thực (Docker `mysql:8.4`): nạp `schema.sql` + nạp lặp `tn3-seed.sql` **2 lần liên tiếp** exit `0`, xác nhận đúng `38` users (`1 ADMIN`, `2 EMPLOYEE`, `35 CUSTOMER`), `4` categories, `6` foods (`min_stock=50000`, `max_stock=50000`).
  - `grafana/k6:0.54.0 inspect`: pass exit `0` cho `k6_tn3.js` (`PROFILE=smoke` & `PROFILE=full`, `thresholds=null`) và `k6_tn1.js` (`PROFILE=smoke`, xác nhận tương thích ngược TN1).
  - Smoke E2E thực (`runner_tn3.py --profile smoke --skip-db-reset --skip-db-verify` + `grafana/k6:0.54.0` thật bắn HTTP stub 7 endpoint + Actuator): exit `0`, `k6_returncode=0`, `dropped_iterations=0`, `bearer_null_seen=0`, `.tokens.tmp.json` tự xóa sạch, `7/7` endpoint `count > 0` & `check_pass_rate=1.0` (`408/408` reqs khớp kế toán `diff=0`: `297` ok + `111` expected rej + `0` unknown; `auth_login_200=13`, `auth_register_201=5`, `dummyHash=17`, `spoofed_xff=33`, `foods_503_leak=0`, `orders_503_leak=0`), `auth_delta` khớp `post - pre` (`bcrypt.rejected=5`, `load_shedding.rejected=9`, `rate_limit.429=19` = `login_email 9` + `register_ip 10`), `post_active_permits={bcrypt: 0.0, load_shedding: 0.0}`.
  - Kiểm tra liên kết Markdown tương đối: `docs/ThiNghiem/tn3-auth-resilience-spec.md` (`Checked=28, Broken=0, FileScheme=False`), `docs/logs/workload-checklist.md` (`Checked=80, Broken=0, FileScheme=False`); đã xóa sạch `__pycache__` dưới `phase2-benchmark/dataset/scripts/`. Không sửa mã Java nên không chạy `./mvnw test`.
