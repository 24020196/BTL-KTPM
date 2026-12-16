# Nhật ký Thay đổi (Changelog) — TV2 (Dự án ByteMe / KTPM)

> [← Changelog tổng (FROZEN)](../changelog.md) | [Codebase Delta TV2](./codebase-log.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận các tác vụ của **TV2** sau mốc đóng băng log tổng (`LOG-023` nghiệp vụ / `LOG-024` chốt mốc quản trị). Trên nhánh cá nhân/PR của **TV2**, mọi nhật ký thay đổi chỉ được ghi tại file này để tránh xung đột merge.

## Quy ước Entry

- **Mã log:** Tăng dần độc lập cho TV2: `LOG-TV2-001`, `LOG-TV2-002`, ... (entry mới nhất đặt ở trên cùng).
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi ở Bước 4 trước khi sửa code) → `DONE` (cập nhật ở Bước 5 sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## [LOG-TV2-010] Công bố báo cáo rà soát TN1–TN4

- **Timestamp:** 2026-12-16 19:16 (+07:00)
- **Status:** `DONE`
- **Verification:** `git diff --cached --check` đạt. Commit `b309dfe` gồm đúng ba file. Sau khi push, `git ls-remote` khớp HEAD ở `b309dfe`.
- **Baseline Commit:** `1542b0b`
- **Request:** Commit và push nhánh `docs/tv2-review-tn1-tn4` lên origin.
- **Design Decisions:** Chỉ đưa báo cáo và hai log TV2 lên nhánh riêng, giữ nguyên main.
- **Planned / Changed Files:** `[NEW]` `phase2-benchmark/results/review-tn1-tn4.md`, `[MODIFY]` `docs/logs/tv2/changelog.md`, `docs/logs/tv2/codebase-log.md`.

---

## [LOG-TV2-009] Viết báo cáo rà soát nghiệm thu TN1–TN4 cho trưởng nhóm

- **Timestamp:** 2026-12-16 19:06 → 19:09 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1542b0b` (main), tạo nhánh `docs/tv2-review-tn1-tn4` cho TV2. Giữ nguyên nội dung LOG-TV2-008 đang có trong thư mục làm việc.
- **Request:** Tạo một file Markdown độc lập để trưởng nhóm xem kết quả và quyết định nghiệm thu.
- **Design Decisions:** Đối chiếu bốn báo cáo với JSON gốc, checklist và mục tiêu kỹ thuật. Dẫn nguồn bằng liên kết GitHub cố định theo commit. Giữ nguyên báo cáo gốc, mã nguồn và checklist.
- **Planned / Changed Files:** `[NEW]` `phase2-benchmark/results/review-tn1-tn4.md`, `[MODIFY]` `docs/logs/tv2/changelog.md` và `docs/logs/tv2/codebase-log.md`.
- **Summary of Changes:** [Báo cáo cho trưởng nhóm](../../../phase2-benchmark/results/review-tn1-tn4.md) phân biệt trạng thái checklist với đề xuất nghiệm thu, nêu phạm vi đo TN2 mới và độ trễ TN4, kèm việc cần xác minh cho mỗi TV.
- **Verification:** Đối chiếu 90 JSON của 15 vòng, 592 giá trị trong bảng endpoint khớp sau làm tròn. Kiểm tra lại số liệu trong báo cáo, 20 liên kết và phạm vi dòng tại commit `1542b0b`, cấu trúc bảng và khoảng trắng Markdown. `git diff --check` đạt. Không chạy lại benchmark hoặc sửa checklist.

---

## [LOG-TV2-008] Cập nhật main cục bộ và kiểm định lại TN1–TN4

- **Timestamp:** 2026-12-16 19:01 → 19:03 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `main` tại `6766604`, nhánh TV2 `test/tv2-swagger-endpoints` tại `b041ff3`.
- **Request:** Lấy bản mới nhất từ GitHub để đánh giá nghiệm thu bốn thí nghiệm.
- **Design Decisions:** Chỉ cập nhật fast-forward cho main. Giữ nhánh Swagger riêng, đọc trực tiếp cây Git của main để kiểm tra dữ liệu và đối chiếu tiêu chí.
- **Planned / Changed Files:** `[MODIFY]` `docs/logs/tv2/changelog.md` và `docs/logs/tv2/codebase-log.md` trên nhánh TV2. Không sửa checklist, báo cáo hoặc dữ liệu thí nghiệm.
- **Verification:** `git fetch --no-tags origin main:main` cập nhật fast-forward tới `1542b0b`, khớp `git ls-remote`. Đọc 90 JSON của 15 vòng full từ cây Git main, đối chiếu 889.530 request, 592 giá trị count/p95/p99/p99.9 khớp sau làm tròn. `git diff --check` đạt.
- **Kết quả:** Chỉ TN2 thay bộ đo. Với 200 món và 2% lượt đặt hàng, `v2_cqrs` đạt p95/p99 đọc 496,878/695,816 ms, meta list/detail 95,98%/96,30%. Báo cáo mới ghi PASS, checklist V2 còn BLOCKED theo đợt cũ. Tổng lượt mượn Hikari chưa định danh từng warm hit. Lỗi trùng tên xảy ra trước khi phát sự kiện, chưa thử rollback sau khi phát sự kiện. Không chạy lại tải.

---

## [LOG-TV2-007] Đưa báo cáo Swagger UI lên GitHub

- **Timestamp:** 2026-12-16 17:58 → 17:59 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `6766604` trên `test/tv2-swagger-endpoints`
- **Request:** TV2 công bố báo cáo kèm 33 ảnh trên nhánh kiểm thử.
- **Design Decisions:** Dùng README và liên kết tương đối để đọc trên GitHub. Chỉ đưa ảnh đã che thông tin xác thực và trang tổng hợp vào tài liệu.
- **Planned / Changed Files:** `[NEW]` `docs/swagger-tv2/` (README, HTML, 33 PNG). `[MODIFY]` hai log trong `docs/logs/tv2/`.
- **Verification:** [Báo cáo](../../swagger-tv2/README.md) có đủ 30 lượt gọi. Kiểm tra 102 tham chiếu trong README và HTML, 33/33 ảnh khớp SHA-256 với ảnh đã kiểm tra trên Chrome. `git diff --check` đạt.

---

## [LOG-TV2-006] Kiểm thử trực quan Swagger UI trên Google Chrome

- **Timestamp:** 2026-12-16 17:50 → 17:56 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `6766604` (`test/tv2-swagger-endpoints`, TV2)
- **Request:** Kiểm thử 18 thao tác trong cửa sổ Chrome hiển thị trực tiếp để người dùng theo dõi.
- **Design Decisions:** Playwright điều khiển Chrome với hồ sơ tạm, Gatekeeper và dữ liệu Docker riêng. Kiểm tra bố cục, tiếng Việt, biểu mẫu và phản hồi. Che thông tin xác thực trong ảnh, dọn stack sau khi chạy.
- **Changed Files:** `[MODIFY]` `docs/logs/tv2/changelog.md`, `docs/logs/tv2/codebase-log.md`. Playwright tạm trong `target/swagger-tv2-chrome/`. Ảnh và trang tổng hợp tại `.local/swagger-chrome-tv2/` và `target/swagger-tv2-chrome/proof/` (gitignored). Phiên Chrome trên Windows không đọc được bản trong `.local/`, đã xác minh bản trong `target/`. Không sửa mã nguồn, cấu hình hay checklist.
- **Kiểm chứng:** Chạy Playwright với Google Chrome 159.0.8154.59 trên Windows, cửa sổ hiển thị trực tiếp ở 1536 × 730 CSS px. Lượt đầu dừng do cách chọn nút Authorize. Sau khi điều chỉnh bộ chọn trong bài test, lượt đầy đủ đạt 18/18 thao tác với 30 request qua Gatekeeper, gồm 401 khi thiếu token, 403 khi CUSTOMER tạo món và 404 sau khi ngừng bán. Đơn 1009 hủy thành công, tồn kho 10 → 8 → 10. Đơn 1010 chuyển CONFIRMED → PROCESSING → COMPLETED.
- **Trực quan:** Đã xem giao diện, hộp thoại Authorize, biểu mẫu tạo món và phản hồi. Tiếng Việt hiển thị đúng, không ghi nhận tràn ngang toàn trang hoặc ngoại lệ JavaScript chưa xử lý. Chrome mở được `target/swagger-tv2-chrome/proof/index.html` với 33/33 ảnh. Đã che dữ liệu đăng nhập trong ảnh. Dọn xong container, mạng và volume của lượt thử. `git diff --check` đạt.

---

## [LOG-TV2-005] Kiểm thử lại Swagger UI và các endpoint ByteMe

- **Timestamp:** 2026-12-16 17:37 → 17:48 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `6766604` (tạo nhánh `test/tv2-swagger-endpoints` từ `main` trước khi gửi request kiểm thử)
- **Request:** TV2 kiểm thử toàn bộ endpoint, gồm 18 thao tác Swagger UI và luồng đăng nhập, quản lý món, giỏ hàng, đặt/hủy và xử lý đơn.
- **Design Decisions:** Dùng môi trường riêng, ưu tiên Compose qua Gatekeeper, dữ liệu mẫu và dữ liệu thử riêng. Kiểm tra HTTP, nội dung phản hồi, phân quyền và hoàn kho. Dọn môi trường thử sau khi chạy. Ngoài checklist, giữ nguyên mã nguồn và cấu hình.
- **Changed Files:** `[MODIFY]` `docs/logs/tv2/changelog.md`, `docs/logs/tv2/codebase-log.md`. Hai script chuẩn bị khóa của dự án đã tạo tệp trong `.local/` (gitignored).
- **Môi trường:** Docker Compose riêng `byteme-swagger-tv2` gồm MySQL 8.4, Redis 7, backend và Gatekeeper. Docker không mount được thư mục khóa Windows nên dùng hai volume tạm với khóa thử riêng. Gatekeeper chỉ nhận khóa công khai. Đã dọn các container, network và volume của lần chạy.
- **Kiểm chứng:**
  - Swagger UI chạy bằng jsdom 26.1 trên Node 22 trong container tạm, tải tài nguyên thực từ Gatekeeper. Dùng `Try it out`, `Authorize`, `Execute` và kiểm tra mã hiển thị. Lượt cuối có 30 request, đủ **18/18** thao tác thành công (Auth 2, Food 6, Cart 4, Order 6), gồm cả kiểm tra bổ sung 401 khi thiếu JWT, 403 khi CUSTOMER tạo món và 404 sau khi ngừng bán. Không kiểm tra được bố cục trình duyệt Windows vì mất kết nối công cụ.
  - Đối chiếu MySQL với API. Đơn 1018 chuyển từ PENDING sang CANCELLED, tồn kho 10 → 8 → 10. Đơn 1019 qua CONFIRMED, PROCESSING rồi COMPLETED, tồn cuối 8. Mỗi đơn 50.000 VND. Món 34 chuyển INACTIVE sau HTTP 204.
  - `scripts/test-endpoints.py` chạy qua `runpy` với kết quả trong bộ nhớ do Windows chặn ghi báo cáo JSON. **196 đạt, 0 lỗi**, `cleanup=True`, `fatal=None`. Giữ nguyên logic kiểm thử.
  - `/swagger-ui.html` dẫn tới `/swagger-ui/index.html`. Tài nguyên UI, `/v3/api-docs/swagger-config` và `/openapi.yaml` trả 200. Springdoc `/v3/api-docs` với JWT khớp đặc tả viết tay ở 18 cặp phương thức và đường dẫn trên 12 đường dẫn. `/v3/api-docs.yaml` trả 404 qua Gatekeeper, nằm ngoài route đã cấu hình. UI dùng `/openapi.yaml`.
  - `/actuator/health` trả UP. `/actuator/metrics` trả 401 khi thiếu JWT, 403 với EMPLOYEE, 200 với ADMIN. `/actuator/metrics/jvm.memory.used` trả 200 với ADMIN. `git diff --check` đạt.

---

## [LOG-TV2-004] Nghiệm thu TN2: 3 vòng `full` trên Kaggle, `nghiemthu.md`, đóng `W4.3`, ghi kết quả `V2`

- **Timestamp:** 2026-12-16 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `96f5da2` (nhánh `feat/tv2-tn2-collector`, đã merge `main` `36edb63` có TN4)
- **Request:** Nhận kết quả 3 vòng `full` do TV2 chạy tay trên Kaggle, xuất `18` JSON, phân tích `Base → +3.1 → +3.2`, viết báo cáo nghiệm thu như TV1/TV3/TV4, cập nhật spec và checklist.
- **Design Decisions:**
  - Chỉ lưu lượt `full` sạch (mỗi lần một phiên Kaggle, chạy lần lượt `base`, `v1_cache`, `v2_cqrs`). Lượt `full` trước đó bị bỏ vì có nhiều phiên Kaggle chạy chồng nhau; lượt thử tải nhẹ `60` VU cũng bỏ vì không phân biệt được các vòng. Code profile tải nhẹ đã gỡ, không commit.
  - `V2` **không tick `DONE`**: tiêu chí độ trễ và hit ratio `meta` ở `v2_cqrs` không đạt. Ghi đúng số đo, không đổi tải để "ép" kết quả. Đặt `BLOCKED` kèm Evidence để nhóm biết trước `V5`.
- **Planned / Changed Files:** `[NEW]` `phase2-benchmark/results/tn2/{base,v1_cache,v2_cqrs}/*.json` (`18` file), `[NEW]` `phase2-benchmark/results/tn2/nghiemthu.md`, `[MODIFY]` `docs/ThiNghiem/tn2-cache-cqrs-spec.md`, `docs/logs/tv2/{changelog,codebase-log}.md`, dòng `W4.3` và `V2` trong checklist.
- **Summary of Changes:**
  - `[NEW]` `18` JSON xuất bằng `run-tn2-round.ps1 -SourceDir` (kiểm tra `round` trong `run_result.json` khớp thư mục).
  - `[NEW]` `nghiemthu.md`: kiểm toán artifact, bảng 3 vòng (số liệu chia theo request), phân tích nguyên nhân, `p95/p99/p99.9` của `9/9` endpoint, pha tắt Redis, đối chiếu tiêu chí `W4.3`/`V2`, giới hạn và hướng cải tiến.
  - `[MODIFY]` spec TN2: trạng thái "đã đo", Mục 3 đặt giả thuyết cạnh số đo thật và đánh dấu chỗ không khớp.
- **Verification:**
  - `18/18` JSON, `3/3` vòng `k6_returncode=0`, `dropped_iterations=0`, `tx_unknown_error_total=0`, `0` lỗi `5xx`, `setup_warnings=[]`, `Σ 9 endpoint = http_reqs` ở cả 3 vòng.
  - `v2_cqrs` `menu_read p95/p99 = 1,830 / 2,475 ms` (mục tiêu `< 500 / < 1,200`): **không đạt**; `meta` hit `v1_cache` `96.9% / 97.1%`, `v2_cqrs` `85.4% / 86.4%` (mục tiêu `≥ 95%`): **không đạt ở `v2`**.
  - Đạt: `Com_commit`/request `1.00 → 0.60`, mượn Hikari/request `1.00 → 0.81` (`v1 → v2`); `0/5` đọc giá cũ, tên món `4` giữ nguyên, `0` nhóm trùng tên; tắt Redis `15 s` → `menu_read` `0` lỗi (`p95 12.9 / 18.9 ms`); `v1`/`v2` lệch tồn kho `0`, đơn DB khớp `100%` số `201`.
  - Lệch tồn kho `4,438` và `6,304` lỗi `409 DB_DEADLOCK` ở `base` là lỗi tranh chấp Phase 1 (TN1), không do cache.
- **Chưa làm:** chưa kiểm chứng riêng giả thuyết tranh chấp dòng tồn kho và cache stampede (Mục 3 `nghiemthu.md`); `food_create` trong pha Redis trùng tên với vòng chính (hạn chế bộ thu thập, `5` lỗi lạ/vòng, không ảnh hưởng vòng chính); Testcontainers trên các nhánh `tn2/*` chưa chạy.

---

## [LOG-TV2-003] Dựng 3 nhánh TN2 (`tn2/v0-base`, `tn2/v1-cache`, `tn2/v2-cqrs`), build 3 JAR và chuẩn bị chạy Kaggle (`W4.3`)

- **Timestamp:** 2026-12-16 (+07:00), bắt đầu
- **Status:** `DONE` (phần chạy Kaggle và nghiệm thu ghi ở `LOG-TV2-004`)
- **Baseline Commit:** `f1bd0f6` (nhánh `feat/tv2-tn2-collector`, trên `main` `343ed6d`); mốc Phase 1 `be5eb8a`
- **Request:** Thực hiện `W4.3` phần chuẩn bị chạy được ngay trên máy: 3 nhánh local qua `git worktree`, 3 JAR vào `phase2-benchmark/dataset/jars/tn2/`, notebook và script đẩy/chạy cho TN2. Phần chạy 3 vòng `full` trên Kaggle và xuất `18` JSON do TV2 tự chạy sau đó.
- **Design Decisions:**
  - Nhánh chỉ để build JAR, **không push** (giống `tn1/*` của TV1). `git worktree` đặt ngoài repo và gỡ sau khi build.
  - `tn2/v0-base` = `be5eb8a` + ánh xạ lỗi theo `exception.md` + mở `/actuator/metrics` cho `ADMIN` + `tomcat.mbeanregistry`; `0` thay đổi ở `service/` và `repository/`.
  - `tn2/v1-cache` = mã `main` nhưng đường đọc thực đơn còn nằm trong `@Transactional(readOnly = true)` (tách tác dụng của cache khỏi tác dụng của CQRS). Đây là **xấp xỉ** vòng `+3.1`, không phải mã đã từng tồn tại, nên ghi rõ khi phân tích.
  - `tn2/v2-cqrs` = mã `main` hiện hành.
  - Không sửa mã `main` và không sửa `benchmark_runner.ipynb` dùng chung của TN1.
- **Planned / Changed Files:** `[LOCAL BRANCHES]` `tn2/*`; `[STAGED ARTIFACTS (gitignored)]` `phase2-benchmark/dataset/jars/tn2/application-v{0-base,1-cache,2-cqrs}.jar`; notebook/script TN2 (chốt sau); `docs/logs/tv2/{changelog,codebase-log}.md`; dòng `W4.3` trong checklist.
- **Summary of Changes (đã làm, `W4.3` chưa đóng):**
  - `[LOCAL BRANCHES]` `tn2/v0-base` (`ecb996c`, từ `be5eb8a`: bỏ `kaggle/`, `docs/`, `scripts/`, Docker/README; thêm `ErrorCodes`, `ServiceUnavailableException`, `GlobalErrors` từ `main`, mở `/actuator/metrics` cho `ADMIN`, `tomcat.mbeanregistry` + `health,metrics`, `GlobalErrorsTest`; `0` thay đổi `service/` và `repository/`), `tn2/v2-cqrs` (`55ca910`, mã `main` đã bỏ file không dùng để build), `tn2/v1-cache` (`13fdab0`, từ `tn2/v2-cqrs` + `@Transactional(readOnly = true)` trên `getActiveFoods`/`getFoodById`). Không push.
  - `[STAGED ARTIFACTS (gitignored)]` `phase2-benchmark/dataset/jars/tn2/application-v{0-base,1-cache,2-cqrs}.jar` (SHA-256 đầu: `91E3E06D`, `B92116B9`, `2760C21E`); đã `git worktree remove` cả 3 worktree tạm.
  - `[MODIFY]` `phase2-benchmark/kernel/benchmark_runner.ipynb`: thêm `TN2` vào công tắc `BYTEME_EXPERIMENT_ID` của TV3 (sau khi merge `main` `6fd6bd1`; `TN1`/`TN3` giữ nguyên), `TN2_ROUND_JARS`, seed `tn2-seed.sql`, `BYTEME_CACHE_ENABLED` bật ở `v1_cache`/`v2_cqrs` và tắt ở `base`, kiểm tra seed `323` user / `28` món, thư mục xuất `OUTPUT_DIR`, cell Mục 3/4 chạy `runner_tn2.py`/`k6_tn2.js` khi `EXPERIMENT=TN2`.
  - `[NEW]` `phase2-benchmark/scripts/run-tn2-round.ps1`: sao từ `run-tn1-round.ps1`, đổi sang `base|v1_cache|v2_cqrs`, đặt `EXPERIMENT_ID=TN2` khi push và trả về mặc định trong cây `main` sau khi push (`TN3`, rồi `TN4` sau khi merge TN4 của TV4 ở `96f5da2`), xuất `6` JSON về `results/tn2/<round>/`.
- **Verification (đã chạy trên máy):**
  - `tn2/v0-base`: `./mvnw test "-Dtest=!*IntegrationTest,!DatabaseDesignTests"` đạt `65/65`; `git diff --stat be5eb8a -- service repository` rỗng.
  - `tn2/v2-cqrs`: bộ test không cần Testcontainers đạt `115/115` (`ArchitectureTest` `5/5`, `MenuQueryServiceTest` `7/7`, `FoodCartSecurityTest` `10/10`).
  - `tn2/v1-cache`: `ArchitectureTest` `5/5`, `MenuQueryServiceTest` `7/7`, `FoodCartSecurityTest` `10/10`, `FoodServiceTest` `11/11`.
  - Smoke `runner_tn2.py --profile smoke` với từng JAR thật + MySQL `8.4` + Redis `7` (Docker): cả `3` vòng `k6_returncode=0`, `dropped_iterations=0`, `tx_unknown_error_total=0`. `base` không có `byteme.menu.cache` (`available=false`); `v1_cache`/`v2_cqrs` đọc được hit ratio. Chỉ là smoke trên laptop (admin `2%`): `Com_commit` `base=479`, `v1_cache=448`, `v2_cqrs=263` cùng lúc `Com_select` `1128 / 784 / 867` — hướng đúng như giả thuyết nhưng chưa có giá trị kết luận.
  - `base`: kiểm tra bảo toàn tồn kho lệch `4` đơn vị (món `1`: `+1`, món `2`: `-3`) và có `1` lỗi `409 DB_DEADLOCK`. Đây là lỗi tranh chấp đã biết của Phase 1 (không khóa dòng, xem TN1), không phải lỗi bộ thu thập; `v1_cache`/`v2_cqrs` sạch vì main đã có khóa. Cần nhắc khi phân tích TN2 để không đổ lỗi này cho cache.
  - `prepare-dataset.ps1 -SkipJars -SeedFile seeds\tn2-seed.sql` đã đưa `schema.sql` và `tn2-seed.sql` vào `dataset/seed/`. Cả `3` vòng dùng chung `schema.sql` của `main` (có index) để công bằng.
  - Thử mô phỏng ô cấu hình notebook cho `TN1` mặc định, `TN2/base`, `TN2/v1_cache smoke` đúng JAR/seed/cache; vòng sai tên bị từ chối; mọi cell code của notebook biên dịch được; script `run-tn2-round.ps1` qua kiểm tra cú pháp PowerShell và hàm chuyển/khôi phục `EXPERIMENT` chạy đúng trên bản sao.
- **Đã làm thêm sau khi chuẩn bị:** đưa dataset (`bin/k6`, `jars/tn2/*`, `scripts/`, `seed/`) lên Kaggle (dataset riêng của TV2), chạy cả 3 notebook trên Kaggle; pha tắt/bật Redis chạy được thật (`redis-cli shutdown nosave` / `redis-server --daemonize yes`, `PING` sau khi bật lại). Hai lần merge `main` (`6fd6bd1` TN3, `36edb63` TN4) chỉ xung đột ở notebook, đã giữ cấu trúc của TV3/TV4 và thêm `TN2`; mô phỏng ô cấu hình cho `TN1 base`, `TN2 base/v1_cache/v2_cqrs`, `TN3 v2_ratelimit`, `TN4 base/v3_parity` ra đúng JAR, seed, cờ cache/rate-limit.
- **Chưa verify:** Testcontainers (`MenuCacheRedisTest`, v.v.) chưa chạy trên các nhánh `tn2/*`.
- **Ghi chú:** thư mục rỗng `D:\kaggle\working\artifacts\...` do ô mô phỏng notebook vô tình tạo ngoài repo; cần xóa tay.

---

## [LOG-TV2-002] Bộ thu thập TN2 (cache + CQRS): spec, seed, k6, runner (`W4.2`)

- **Timestamp:** 2026-12-16 (+07:00), bắt đầu
- **Status:** `DONE`
- **Baseline Commit:** `343ed6d` (nhánh `feat/tv2-tn2-collector`, tách từ `main`)
- **Request:** Thực hiện `W4.2`: chuẩn bị bộ thu thập TN2 tái sử dụng `phase2-benchmark/dataset/scripts/common/`; đồng bộ spec TN2 theo `exception.md`; tạo seed kiểm thử riêng; viết `k6_tn2.js` và `runner_tn2.py`; kiểm chứng `smoke`. Chưa đụng `W4.3` (dựng 3 nhánh, build JAR, chạy Kaggle).
- **Design Decisions:**
  - Mỗi người dùng ảo một tài khoản khách riêng, tồn kho đủ lớn để không hết hàng giữa vòng, nạp bằng seed tách khỏi `seed.sql`.
  - Số liệu thuần: không đặt `thresholds`, không sinh PASS/FAIL trong runner (theo playbook).
  - Mã lỗi dùng theo `exception.md` (RFC 9110): 503 `DB_POOL_EXHAUSTED` / `DB_QUERY_TIMEOUT`, 409 cho từ chối nghiệp vụ, không dùng 504/502/422.
  - `Com_select`, `Com_begin`, `Com_commit` của MySQL đọc trong `runner_tn2.py` (không sửa `common/db.py` để không ảnh hưởng TN1).
  - Không sửa mã sản phẩm trong `src/`.
- **Planned / Changed Files:** `[MODIFY]` `docs/ThiNghiem/tn2-cache-cqrs-spec.md`; `[NEW]` `phase2-benchmark/seeds/tn2-seed.sql`, `phase2-benchmark/dataset/scripts/tn2/k6_tn2.js`, `phase2-benchmark/dataset/scripts/tn2/runner_tn2.py`; `[MODIFY]` `docs/logs/tv2/{changelog,codebase-log}.md`, dòng `W4.2` trong `docs/logs/workload-checklist.md`.
- **Summary of Changes (đã làm, chưa đóng `W4.2`):**
  - `[NEW]` `phase2-benchmark/seeds/tn2-seed.sql`: `1` ADMIN, `2` EMPLOYEE, `320` CUSTOMER, `28` món / `4` danh mục; món `[1,2,3]` tồn kho `200000`, món `4` dành cho ADMIN.
  - `[NEW]` `phase2-benchmark/dataset/scripts/tn2/k6_tn2.js`: một luồng thống nhất theo chu kỳ `1000` ô (đọc thực đơn / tìm kiếm / đặt đơn / admin), `ramping-vus` `30 → 120 → 320`, các profile `smoke` và `redis`, không đặt `thresholds`.
  - `[NEW]` `phase2-benchmark/dataset/scripts/tn2/runner_tn2.py`: tái sử dụng `common/`, thêm đọc `byteme.menu.cache{kind,result}`, `Com_select/Com_begin/Com_commit/...` của MySQL, các kiểm tra SQL sống, thăm dò đọc-sau-ghi, pha tắt/bật Redis (chỉ vòng có cache).
  - `[MODIFY]` `docs/ThiNghiem/tn2-cache-cqrs-spec.md`: đồng bộ theo `exception.md` (bỏ `504`/`502`/`422`, dùng `503 DB_POOL_EXHAUSTED` ... và `409`), đổi kết quả sang "giả thuyết, chưa đo", ghi quyết định tải admin `0,1%`.
- **Quyết định cần nhóm biết:** spec cũ đặt `5%` lượt là admin sửa món. Mỗi lần sửa tăng version nên với hàng trăm lượt/giây, version đổi vài chục lần/giây và cache thông tin món không kịp ấm. Bộ thu thập mặc định `0,1%` (`ADMIN_SLOTS=1` trên `1000` ô), chỉnh được bằng biến môi trường.
- **Verification (đã chạy):** `python -m py_compile runner_tn2.py` OK; `node --input-type=module --check k6_tn2.js` OK; gọi thử các hàm thuần của runner với `pymysql`/`redis` giả (`build_accounts`, `cache_counter_delta`, `mysql_status_delta`, `redis_commands`, `parse_args`) cho kết quả đúng; kiểm tra tĩnh seed: `323` email và `323` số điện thoại không trùng, mật khẩu băm khớp `ck_users_password_hash`.
- **Verify bổ sung (16/12, Docker bật):** nạp `tn2-seed.sql` hai lần liên tiếp trên `mysql:8.4` sau `schema.sql`: không lỗi, đúng `323` users (`320` CUSTOMER), `28` món, `4` danh mục, tồn kho món `1–3` = `200000`. `k6 inspect -e PROFILE=smoke` (image `grafana/k6`) đạt. Chạy `smoke` (`5` VU, `25s`) vào một HTTP stub giả: `dropped_iterations=0`, `502` request đạt, `5` lượt bị từ chối đúng kỳ vọng (`FOOD_NAME_CONFLICT`), `unknown=0`, `http_metrics.json` đủ `9` định nghĩa endpoint (`menu_read` gộp list/category/detail). Stub chỉ kiểm cấu trúc k6, không có ý nghĩa về hiệu năng.
- **Verify runner smoke với hệ thống thật (16/12):** dựng `mysql:8.4` + `redis:7` bằng Docker, backend `main` (JAR build lại, `BYTEME_CACHE_ENABLED=true`) chạy trên máy; runner chạy trong container có k6, vòng `v2_cqrs`, profile `smoke` (`5` VU, `25s`). Kết quả: `k6_returncode=0`, `dropped_iterations=0`, `tx_unknown_error_total=0`, `500=0`; `9` endpoint có số liệu; kiểm tra SQL đều sạch (tồn kho âm `0`, bảo toàn tồn kho `diff=0`, đơn trong DB `51` = k6 `201` `51`, tên món `4` không đổi sau `5` lần sửa bị từ chối `409`, vòng đời đơn sạch); `byteme.menu.cache` đọc được (hit `meta_list` `0,85`, `meta_detail` `0,90`, `stock_all` `0,85`, `stock_one` `0,68` — chỉ là smoke, admin `2%`); `Com_select=850`, `Com_commit=256`, `Com_rollback=5`, `Com_begin=0` (đúng dự đoán: JDBC không gửi `BEGIN`); `read_after_write_probe` `0/5` lệch; file `.tokens.tmp.json` đã tự xóa. Đã dọn container/ảnh/tiến trình tạm.
- **Chưa verify:** pha tắt/bật Redis (chỉ chạy ở profile `full` vòng có cache); vòng `base` và `v1_cache` (cần JAR từ `W4.3`); `meta_version` luôn `0` là đúng thiết kế vì adapter chỉ đếm lỗi cho loại này. Smoke chạy trên laptop nên số `ms` không dùng làm kết quả.

---

## [LOG-TV2-001] Thí nghiệm index trên Kaggle: từ Phase 1, đề xuất và nghiệm thu bằng cùng bài đo (`T2.5`)

- **Timestamp:** 2026-12-13 01:40 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `a9eba5c` (nhánh `feat/tv2-index-experiment`)
- **Migrated From:** `LOG-024` (PR #57, commit `c2a0cfb`) — di dời sang `docs/logs/tv2/` khi đóng băng log tổng ở mốc `LOG-023`.
- **Request:** Nhóm yêu cầu làm lại thí nghiệm index theo ba bước: đo Phase 1 để chứng minh vấn đề, đề xuất index kèm lý do, nghiệm thu bằng đúng bài đo đó. Lưu ở `kaggle/index/`.
- **Design Decisions:**
  - Dùng schema Phase 1 thật (`be5eb8a`), giữ index MySQL tự tạo cho khóa ngoại; bài đo cũ (`MenuQueryExplainTest`) tắt index trên schema Phase 2 nên mất cả index này, so sánh chưa công bằng.
  - Câu SQL giống câu app Phase 1 sinh ra (giá trị điền thẳng, giá trị trạng thái đúng enum). Nghiệm thu bằng file nâng cấp thật `02_p2_menu_query_indexes.sql` trên cùng database, chạy lại y hệt bài đo và so kết quả trả về.
  - MySQL 8.4 bản chính thức, ghim phiên bản; ba cỡ 10.000 / 100.000 / 1.000.000 đơn; dữ liệu riêng, không đụng `seed.sql`; ngưỡng đặt trước trong `run_index.py`.
- **Planned / Changed Files:** `[NEW]` `kaggle/index/{README.md,index_experiment.ipynb,run_index.py,data.sql,setup_mysql.sh}`, `kaggle/index/results/` (sau khi chạy); `[MODIFY]` `docs/phase2-explain.md` (ghi chú trỏ sang kết quả mới), `docs/logs/{changelog,codebase-log,workload-checklist}.md`. Không sửa mã sản phẩm.
- **Summary of Changes:** Thêm thí nghiệm ở `kaggle/index/` và kết quả hai lượt ở `results/run1`, `results/run2`. Ở 1.000.000 đơn: hàng đợi nhân viên 2.000.006 → 408 dòng đọc (khoảng 2–3 giây → 4 ms), lọc đơn chờ tại bàn 2.000.006 → 51 dòng. Lọc đơn đã hoàn tất không đạt (thời gian tăng khoảng gấp đôi). Ghi 2.000 đơn chậm hơn khoảng 3 lần, index phụ của `orders` 51 → 92 MB. Đề xuất giữ hai index đơn hàng, có thể bỏ hai index thực đơn (chưa xóa).
- **Verification:** Hai lượt Kaggle CPU độc lập (commit `950fa21` và `a59b4c3`, khác nhau chỉ ở notebook): 144 giá trị đếm giống nhau, kết quả trả về trước/sau giống nhau ở mọi cỡ, kết luận trùng nhau; thời gian lệch tới khoảng 50% ở các câu quét cả bảng. Không chạy lại `./mvnw test` vì không sửa mã sản phẩm.
