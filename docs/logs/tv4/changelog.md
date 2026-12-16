# Nhật ký Thay đổi (Changelog) — TV4 (Dự án ByteMe / KTPM)

> [← Changelog tổng (FROZEN)](../changelog.md) | [Codebase Delta TV4](./codebase-log.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận các tác vụ của **TV4** sau mốc đóng băng log tổng (`LOG-023` nghiệp vụ / `LOG-024` chốt mốc quản trị). Trên nhánh cá nhân/PR của **TV4**, mọi nhật ký thay đổi chỉ được ghi tại file này để tránh xung đột merge.

## Quy ước Entry

- **Mã log:** Tăng dần độc lập cho TV4: `LOG-TV4-001`, `LOG-TV4-002`, ... (entry mới nhất đặt ở trên cùng).
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi ở Bước 4 trước khi sửa code) → `DONE` (cập nhật ở Bước 5 sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## [LOG-TV4-003] Bước `W4.7` & `V4` — Nghiệm thu kết quả 4 vòng TN4 (`24/24` JSON), lập `nghiemthu.md` và đóng `W4.7` & `V4`

- **Timestamp:** 2026-12-16 15:47 → 15:52 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `92dc313` (nhánh `feat/tv4-tn4-benchmark`)
- **Request:** Nghiệm thu bộ `24/24` JSON kết quả 4 vòng TN4 (`base`, `v1_gateway`, `v2_filters`, `v3_parity`), tạo `phase2-benchmark/results/tn4/nghiemthu.md`, cập nhật log/checklist `TV4` (`W4.7` & `V4`), push lên `origin/feat/tv4-tn4-benchmark` rồi fast-forward merge vào `main` và push `origin/main`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV4** trên nhánh `feat/tv4-tn4-benchmark`, chỉ ghi log vào `docs/logs/tv4/` (`LOG-TV4-003`) và chỉ cập nhật 2 dòng `W4.7`, `V4` trong `docs/logs/workload-checklist.md` (không sửa file `FROZEN`, 2 bảng `Progress Summary`, `docs/logs/tv{1,2,3}/`, và không chạy Consolidation `V5`).
  - Đối chiếu chuẩn mẫu `phase2-benchmark/results/tn1/nghiemthu.md` & `tn3/nghiemthu.md`: kiểm toán đủ `24/24` JSON, chứng minh `dropped_iterations == 0` cả `4/4` vòng, đối soát kế toán `backend_biz / k6` đến từng request (`diff = 0` trên cả `3/3` vòng Gatekeeper), lập bảng tiến hóa 4 vòng & độ trễ đuôi `15/15` endpoint, phân tích 4 phát hiện cốt lõi (bao gồm giải trình minh bạch đánh đổi độ trễ nhóm DB-backed ở `500 VUs`), và đối chiếu đủ tiêu chí `W4.7` & `V4` (kể cả OWASP ZAP & BOLA `72/72` từ `zap/phase2/`).
- **Planned / Changed Files:**
  - `[NEW]` `phase2-benchmark/results/tn4/{base,v1_gateway,v2_filters,v3_parity}/{baseline_state,env_readiness,http_metrics,post_state,run_result,telemetry_samples}.json` (24 files)
  - `[NEW]` `phase2-benchmark/results/tn4/nghiemthu.md`
  - `[MODIFY]` `docs/logs/tv4/changelog.md`
  - `[MODIFY]` `docs/logs/tv4/codebase-log.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md` (đóng `- [x]` / `DONE` cho đúng 2 dòng `W4.7` và `V4`)
- **Summary of Changes:**
  - Tiếp nhận & kiểm toán đủ `24/24` file JSON từ 4 vòng `full` TN4 (`50 → 200 → 500 VUs` trên Kaggle 4 vCPU / 30 GB RAM): `base` (`18,859` reqs), `v1_gateway` (`55,283` reqs), `v2_filters` (`79,962` reqs), `v3_parity` (`74,097` reqs), tổng `228,201` requests với `setup_warnings = []`.
  - Tạo báo cáo nghiệm thu `phase2-benchmark/results/tn4/nghiemthu.md` gồm 5 mục: kiểm toán `24/24` JSON & kế toán `backend_biz / k6` (`diff = 0` trên cả 3 vòng Gatekeeper), bảng tiến hóa 4 vòng, 4 phân tích chẩn đoán chênh lệch/nguyên nhân gốc, bảng độ trễ đuôi `p95 / p99 / p99.9` cho `15/15` endpoint, và bảng đối chiếu tiêu chí `W4.7` & `V4`.
  - Cập nhật `docs/logs/tv4/codebase-log.md` (`[LOG-TV4-003]`) và đóng `- [x]` / `DONE` cho `W4.7` & `V4` trong `docs/logs/workload-checklist.md`.
- **Verification:**
  - Kiểm toán JSON tự động trên `24/24` file JSON (`json.loads` hợp lệ, `http_metrics.json == run_result.http_metrics` cả 4 vòng, `k6_returncode = 0`, `dropped_iterations = 0` cả 4/4 vòng): khớp kế toán tuyệt đối ở client (`tx_success + tx_rejected + tx_unknown == http_reqs_total == Σ 15 endpoints`, `Σ by_error_code == tx_rejected + tx_unknown`) và ở Backend trên cả `3/3` vòng Gatekeeper (`diff = 0`, `v3_parity`: `backend_biz / k6 = 0.7135 <= 1.0`, `19,544/19,544` tải rác cắt tại biên, `bypass_403 = 3,371`, `0` `500`/`502`/`504`, `stock_conservation = 0`, `orders_match_k6_201 = 4,726/4,726`, `registered_users = 29/29`, `check_pass = 100%` trên `15/15` endpoint, `411.7 req/s` gấp `4.16×` Baseline Phase 1, endpoint chậm nhất `cart_add p95 = 1,773.7 ms / p99 = 2,529.9 ms`).
  - Kiểm tra liên kết Markdown tương đối (`phase2-benchmark/results/tn4/nghiemthu.md`, `docs/logs/tv4/{changelog,codebase-log}.md`, `docs/logs/workload-checklist.md`): `0` link gãy, `0` `file://`. Kiểm tra `git diff` chỉ chạm file phân vùng `TV4` và 2 dòng `W4.7`, `V4` trong `docs/logs/workload-checklist.md`.

---

## [LOG-TV4-002] Bước `W4.7` — Dựng 4 nhánh/JAR TN4, cập nhật Notebook/Script, đẩy Dataset & hoàn tất OWASP ZAP / BOLA Phase 2 (`W4.7` giữ `IN_PROGRESS` chờ chạy lại Kaggle)

- **Timestamp:** 2026-12-16 14:00 → 14:25 (+07:00)
- **Status:** `DONE` *(hoàn tất phần dựng 4 nhánh/JAR, cập nhật `benchmark_runner.ipynb` + `run-tn4-round.ps1`, đẩy Dataset lên Kaggle, và kiểm thử lại OWASP ZAP / BOLA 72 tổ hợp + `docs/security-report.md`; **bỏ qua chạy 4 vòng Kaggle theo chỉ đạo của người dùng do Kaggle Notebook đang lỗi queue** nên dòng `W4.7` trong `workload-checklist.md` giữ `IN_PROGRESS` chờ xuất đủ 24 JSON)*
- **Baseline Commit:** `968b57d` (nhánh `feat/tv4-tn4-benchmark`)
- **Request:** Thực hiện Chặng 2 (`W4.7` của TV4 theo `docs/logs/workload-checklist.md`), sau đó theo chỉ đạo mới của người dùng ("hiện tại kaggle notebook đang lỗi queue bỏ qua chạy notebook, hoàn thiện công việc khác và push github"): hoàn thiện toàn bộ phần việc cục bộ (4 nhánh/JAR, notebook/script, đẩy Dataset, kiểm chứng cô lập 4 container + OWASP ZAP + BOLA 72 tổ hợp, cập nhật `docs/security-report.md`), giữ trung thực trạng thái `W4.7` (`IN_PROGRESS`), commit và push `feat/tv4-tn4-benchmark` lên GitHub.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV4** trên nhánh `feat/tv4-tn4-benchmark`, ghi log phân vùng vào `docs/logs/tv4/` (`LOG-TV4-002`) và chỉ cập nhật dòng `W4.7` trong `docs/logs/workload-checklist.md`.
  - Dựng 4 nhánh lũy tiến (`tn4/v0-base`, `tn4/v1-gateway`, `tn4/v2-filters`, `tn4/v3-parity`) qua `git worktree` ngoài cây repo (`scratch/worktrees/tn4-*`) rồi gỡ sạch toàn bộ worktree sau khi đóng gói đủ `7` file JAR vào `phase2-benchmark/dataset/jars/tn4/`.
  - Cập nhật `phase2-benchmark/kernel/benchmark_runner.ipynb` hỗ trợ `EXPERIMENT_ID = "TN4"` (giữ tương thích ngược `TN1`/`TN3`), tạo `phase2-benchmark/scripts/run-tn4-round.ps1` và `phase2-benchmark/results/tn4/.gitkeep`, đẩy Dataset mới lên Kaggle (`vnnon123/byteme-phase-2-benchmark-dataset`, `ready`).
  - Do Kaggle Notebook bị lỗi queue khi push vòng `base` (đã hủy polling theo yêu cầu người dùng), **không** tự ý đánh dấu `W4.7`/`V4` `DONE`; hoàn tất kiểm thử bảo mật Phase 2 trên stack 4 container `compose.yaml` (`ghcr.io/zaproxy/zaproxy:stable`, script BOLA 72 tổ hợp + kiểm soát biên) và cập nhật `docs/security-report.md`.
- **Planned / Changed Files:**
  - `[LOCAL BRANCHES]` `tn4/v0-base`, `tn4/v1-gateway`, `tn4/v2-filters`, `tn4/v3-parity`
  - `[STAGED ARTIFACTS (gitignored)]` `phase2-benchmark/dataset/jars/tn4/{application-v0-base,application-v1-gateway,gatekeeper-v1-passthrough,application-v2-filters,gatekeeper-v2-filters,application-v3-parity,gatekeeper-v3-parity}.jar`
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`
  - `[NEW]` `phase2-benchmark/scripts/run-tn4-round.ps1`
  - `[NEW]` `phase2-benchmark/results/tn4/.gitkeep`
  - `[NEW]` `zap/phase2/zap-gatekeeper-api.json`, `zap/phase2/zap-gatekeeper-api.md`, `zap/phase2/bola-edge-audit.json`
  - `[MODIFY]` `docs/security-report.md`
  - `[MODIFY]` `docs/logs/tv4/{changelog.md,codebase-log.md}`
  - `[MODIFY]` `docs/logs/workload-checklist.md` (chỉ dòng `W4.7` → `IN_PROGRESS` kèm bằng chứng trung thực)
- **Summary of Changes:**
  - Dựng 4 nhánh local cô lập qua `git worktree`, verify non-Docker tests & đóng gói đủ 7 JAR vào `phase2-benchmark/dataset/jars/tn4/` (`application-v0-base.jar` `66,984,480` bytes, `application-v1-gateway.jar` `66,984,480` bytes, `gatekeeper-v1-passthrough.jar` `45,781,845` bytes, `application-v2-filters.jar` `66,990,352` bytes, `gatekeeper-v2-filters.jar` `46,455,657` bytes, `application-v3-parity.jar` `76,368,185` bytes, `gatekeeper-v3-parity.jar` `46,455,669` bytes), và gỡ sạch 4 worktree.
  - Cập nhật `phase2-benchmark/kernel/benchmark_runner.ipynb` (`EXPERIMENT_ID = "TN4"`, `TN4_ROUND_JARS` / `TN4_GATEKEEPER_JARS`, `ENFORCE_INTERNAL_AUTH`, `INTERNAL_BACKEND_URL`), tạo `phase2-benchmark/scripts/run-tn4-round.ps1` & `phase2-benchmark/results/tn4/.gitkeep`, và đẩy Dataset lên Kaggle (`DATASET_STATUS=ready`).
  - Dựng stack 4 container `compose.yaml` (`mysql:8.4`, `redis:7-alpine`, `byteme-backend`, `byteme-gatekeeper`), nạp `seed.sql`, chạy **OWASP ZAP** (`zap-api-scan.py`) + kiểm toán **BOLA 72 tổ hợp** & phòng thủ biên, lưu báo cáo tại `zap/phase2/`, dọn sạch stack (`docker compose down -v --remove-orphans`) và bổ sung Mục `9` vào `docs/security-report.md`.
- **Verification:**
  - Worktree builds (`JAVA_HOME` JDK `24.0.2`): `tn4/v0-base` (`git diff --stat be5eb8a -- service repository` rỗng; `mvnw test -Dtest=!*IntegrationTest,!DatabaseDesignTests` & `package` exit `0`), `tn4/v1-gateway` (`GatekeeperApplicationTest` & `package` exit `0`), `tn4/v2-filters` (`service`/`repository` diff rỗng; backend non-Docker tests & gatekeeper `!IntegrationTest` & `package` exit `0`), `tn4/v3-parity` (backend non-Docker tests & gatekeeper `!IntegrationTest` & `package` exit `0`); `git worktree list` chỉ còn `D:/BTL-KTPM`.
  - Notebook & script: `benchmark_runner.ipynb` `ast.parse` pass `9/9` code cells; `run-tn4-round.ps1` `PS1_PARSE_ERRORS=0`; Kaggle dataset upload `DATASET_STATUS=ready`; `PYCACHE_COUNT=0`.
  - Cô lập 4 container `compose.yaml`: `byteme-gatekeeper` `/run/auth/` chỉ có `public.pem` (`0` biến `DB_*`/`AUTH_JWT_PRIVATE_KEY_FILE`), gọi thẳng `http://byteme-backend:8080/api/foods` & `/actuator/health` trên `internal-net` đều trả `403 FORBIDDEN` (`Cache-Control: no-store`).
  - OWASP ZAP (`ghcr.io/zaproxy/zaproxy:stable`, `zap-api-scan.py` vào `http://byteme-gatekeeper:8080/openapi.yaml`): `FAIL-NEW=0`, `PASS=119`, `High=0`, `Medium=0`, `Low=1` (`90004` *Cross-Origin-Resource-Policy* x 2 trên `/openapi.yaml` & `/api/foods/10`), `Informational=3` (`100000`, `10111`, `10049`).
  - Kiểm toán BOLA & Biên (`zap/phase2/bola-edge-audit.json`): RBAC **`72/72` PASS**, BOLA chéo chủ sở hữu **`4/4` PASS** (`403` khi `binh.customer` đọc/hủy đơn của `an.customer`), `/actuator/metrics` (`401`/`403`/`200` ADMIN), `401` JWT rác, `413` (`Content-Length` & `Transfer-Encoding: chunked`), `429 EDGE_RATE_LIMITED` (`19/135`), và `X-Correlation-Id` replacement pass `100%`; `docker compose ps -a` sạch (`0` container).
  - Liên kết Markdown tương đối (`docs/security-report.md`, `docs/logs/workload-checklist.md`): `0` link gãy, `0` `file://`. Không sửa mã nguồn Java trên nhánh `feat/tv4-tn4-benchmark`.

---

## [LOG-TV4-001] Bước `W4.6` — Chuẩn bị bộ thu thập thí nghiệm TN4 (Gatekeeper Edge & Kaggle Parity) & verify `smoke`

- **Timestamp:** 2026-12-16 13:48 → 13:57 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `6fd6bd1` (nhánh `feat/tv4-tn4-benchmark`)
- **Request:** Thực hiện Chặng 1 (`W4.6` của TV4 theo `docs/logs/workload-checklist.md`): cài đặt công cụ cần thiết (`pymysql`, `redis`, `requests`, `kaggle`, `k6 v0.54.0`), đồng bộ `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md` theo chuẩn RFC 9110 (`exception.md`), mở rộng tương thích ngược `phase2-benchmark/dataset/scripts/common/k6_common.js`, tạo `phase2-benchmark/seeds/tn4-seed.sql`, `phase2-benchmark/dataset/scripts/tn4/{k6_tn4.js,runner_tn4.py}` và verify `smoke`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV4** trên nhánh `feat/tv4-tn4-benchmark`, ghi log phân vùng vào `docs/logs/tv4/` (`LOG-TV4-001`) và chỉ cập nhật dòng `W4.6` trong `docs/logs/workload-checklist.md` (không chạm file `FROZEN`, 2 bảng `Progress Summary` hay `docs/logs/tv{1,2,3}/`).
  - Mô hình tải (`k6-create` Test Spec): Closed model `ramping-vus` 3 phút (`50 → 200 → 500 VUs` khớp Baseline Phase 1) cho `full` và `constant-vus` (`5 VUs / 25s`) cho `smoke`, chế độ **Pure Raw-Metrics Collection** (`0` `options.thresholds`, `0` HTTP retry ở k6 & Gatekeeper), xuất bộ `6` JSON phân tích.
  - Phủ 100% bề mặt 6/6 nhóm route TN4 (`foods_list`, `food_detail`, `openapi_spec`, `health_check`, `foods_search`, `auth_login`, `auth_register`, `cart_add` kèm `~700 KB` JSON hợp lệ đệm khoảng trắng RFC 8259, `order_create`, `orders_list`, `food_update_admin` món `4`, `actuator_metrics`, `edge_attack_401`, `edge_attack_413`, `bypass_probe` vào `INTERNAL_BACKEND_URL` kèm 6 header giả), cộng thêm probe `Transfer-Encoding: chunked > 1 MB` & header sanitization sau khi chụp `post_actuator` trong `runner_tn4.py`.
  - Mở rộng tương thích ngược `common/k6_common.js` (hỗ trợ `payload` dạng raw string, `requireRetryAfter: false` cho `kind: 'protect'` như `413`/`401`/`403`, và `kind: 'gateway'` cho `502`/`504`) giữ nguyên 100% tương thích với `TN1` và `TN3`.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md`
  - `[MODIFY]` `phase2-benchmark/dataset/scripts/common/k6_common.js`
  - `[NEW]` `phase2-benchmark/seeds/tn4-seed.sql`
  - `[NEW]` `phase2-benchmark/dataset/scripts/tn4/k6_tn4.js`
  - `[NEW]` `phase2-benchmark/dataset/scripts/tn4/runner_tn4.py`
  - `[STAGED ARTIFACTS (gitignored)]` `phase2-benchmark/dataset/bin/k6`, `phase2-benchmark/dataset/seed/{schema.sql,tn4-seed.sql}`, `.venv/`
  - `[MODIFY]` `docs/logs/tv4/changelog.md`
  - `[MODIFY]` `docs/logs/tv4/codebase-log.md`
  - `[MODIFY]` `docs/logs/workload-checklist.md` (chỉ dòng `W4.6`)
- **Summary of Changes:**
  - Cài đặt `.venv/` (Python 3.14) với `pymysql`, `redis`, `requests`, `kaggle` (`Kaggle CLI 2.2.5`) + tải `k6 v0.54.0` Linux x64 vào `phase2-benchmark/dataset/bin/k6` qua `prepare-dataset.ps1` (và bản Windows vào thư mục scratch ngoài repo).
  - Đồng bộ `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md` theo RFC 9110 (`exception.md`), chuẩn hóa 4 tên vòng (`base`, `v1_gateway`, `v2_filters`, `v3_parity`), tách món `4` cho `ADMIN` cập nhật và giữ món `{1,2,3,5,6}` cho checkout.
  - Mở rộng tương thích ngược `phase2-benchmark/dataset/scripts/common/k6_common.js` hỗ trợ raw string payload, `requireRetryAfter: false` cho `kind: 'protect'`, wildcard `status:*` và `kind: 'gateway'` (`502`/`504`).
  - Tạo `phase2-benchmark/seeds/tn4-seed.sql` (`78` users, `4` categories, `6` foods tồn kho `50,000`/món, carts/orders rỗng), `phase2-benchmark/dataset/scripts/tn4/k6_tn4.js` (15 endpoints, `0` thresholds, `0` HTTP retry) và `phase2-benchmark/dataset/scripts/tn4/runner_tn4.py` (3 pha + probe `Transfer-Encoding: chunked > 1 MB` & header sanitization + SQL/Redis checks).
- **Verification:**
  - `python -m py_compile` (`common/*.py`, `tn1/runner_tn1.py`, `tn3/runner_tn3.py`, `tn4/runner_tn4.py`) & `node --input-type=module --check` (`common/k6_common.js`, `tn1/k6_tn1.js`, `tn3/k6_tn3.js`, `tn4/k6_tn4.js`): tất cả exit `0`.
  - `k6 v0.54.0 inspect`: pass exit `0` cho `k6_tn4.js` (`smoke` & `full`, `thresholds=null`), đồng thời re-check `k6_tn1.js` & `k6_tn3.js` (`smoke`) pass exit `0`.
  - MySQL `8.4` thực (Docker `mysql:8.4`): nạp `schema.sql` + nạp lặp `tn4-seed.sql` **2 lần liên tiếp** exit `0` (`78` users = `1 ADMIN`, `2 EMPLOYEE`, `75 CUSTOMER`; `4` categories; `6` foods tồn kho `50,000`; `0` carts; `0` orders).
  - Smoke E2E thực (`runner_tn4.py --profile smoke --skip-db-reset --skip-db-verify` + `k6 v0.54.0` bắn HTTP dual-stub Gatekeeper `:18080` + Backend `:18081`): exit `0`, `k6_returncode=0`, `dropped_iterations=0`, `15/15` endpoint `count > 0` & `check_pass_rate=1.0` (`681/681` reqs khớp kế toán `diff=0`, `401_edge=31`, `413_edge=30`, `429_edge=82`, `bypass_403=29`, `large_700kb_200=10`, `corr_present=652`, `corr_missing=0`, `chunked_413_probe=413 PAYLOAD_TOO_LARGE`, `header_sanitization_probe.correlation_id_replaced=True`, `.tokens.tmp.json` tự xóa sạch).
  - Kiểm tra liên kết Markdown tương đối (`tn4-gatekeeper-parity-spec.md`: `Checked=21, Broken=0`; `workload-checklist.md`: `Checked=82, Broken=0`, `0` `file://`), xóa sạch `__pycache__`. Không sửa mã Java nên không chạy `./mvnw test`.
