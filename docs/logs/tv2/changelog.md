# Nhật ký Thay đổi — TV2 (Dự án ByteMe / KTPM)

> [← Xem Nhật ký Nền chung (`../changelog.md`)](../changelog.md) | [Workload Checklist TV2](./workload-checklist.md) | [Codebase Delta TV2](./codebase-log.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** Chỉ **TV2** (hoặc AI Agent đang làm việc cho TV2) được phép chỉnh sửa file này trên nhánh cá nhân / PR. Sử dụng dải mã **`LOG-TV2-001`**, `LOG-TV2-002`, ... và **KHÔNG** chỉnh sửa `../changelog.md` hay thư mục của TV1, TV3, TV4.

## Quy ước Entry

Mỗi tác vụ thực thi của TV2 phải chèn một entry mới lên đầu mục **Lịch sử Thay đổi** bên dưới theo cấu trúc:
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi trước khi sửa code) → `DONE` (cập nhật sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## Lịch sử Thay đổi (Từ sau `LOG-023`)

> Lịch sử từ `LOG-001` đến `LOG-023` được lưu cố định tại [docs/logs/changelog.md](../changelog.md). TV2 chèn entry `LOG-TV2-001` ngay dưới dòng này khi bắt đầu tác vụ mới.

## [LOG-TV2-009] Thí nghiệm `E2`, `E4`, `E6` (làm thay TV1, TV3, TV4)

- **Timestamp:** 2026-12-11 18:35 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `961b266` (nhánh `feat/tv2-e2-e4-e6-experiments`)
- **Request:** Viết ba thí nghiệm còn thiếu của Giai đoạn 5.
- **Design Decisions:**
  - `E2` gọi API thật bằng 40 thread xuất phát cùng lúc, đếm lỗi toàn vẹn bằng cách đọc thẳng database.
  - `E4` tắt giới hạn tần suất theo IP ở cả hai bản, để đo đúng tác dụng của bulkhead.
  - `E6` tính độ trễ Gatekeeper cộng thêm từ hai bản Phase 2 chỉ khác đúng Gatekeeper; kiểm tra request xấu không lọt tới backend bằng metric của backend.
  - Ngưỡng đạt viết trong từng file trước khi đo.
- **Planned / Changed Files:** `[NEW]` `kaggle/compare/{e2.py,e4.py,k6-e4-storm.js,e6.py,k6-e6-overhead.js}`; `[MODIFY]` `kaggle/compare/{run.py,deploy.ps1,README.md}`
- **Verification:** Chạy thử profile `smoke` trong container Ubuntu 24.04 trên máy cá nhân (số liệu chỉ để kiểm tra công cụ, không dùng để kết luận):
  - `E2`: Phase 1 có 44 đơn vị lệch kho và 15 lỗi 5xx; Phase 2 có 0 lỗi.
  - `E4`: bản bật bulkhead giữ `auth.bcrypt.active = 8`, phục hồi 6 giây; ngưỡng P95 thực đơn < 500 ms chưa đạt trên máy thử (568 ms và 1028 ms ở hai lần chạy).
  - `E6`: chặn đủ 100% ở cả bốn trường hợp.
  - Sửa trong lúc thử: báo cáo `E4` hiện tỷ lệ thành công 0% do kịch bản k6 chưa khai báo đếm theo mã trạng thái.
- **Kết quả `E2` (Kaggle, `n = 3`, 2026-12-12):** đạt `4/4` ngưỡng. Phase 1: `207` đơn vị lệch kho, `2` đơn trùng, `71` lỗi 5xx mỗi lượt (`629` lỗi toàn vẹn qua 3 lượt); Phase 2: `0`. Đổi lại P50 đặt hàng tranh chấp cao `276 → 581 ms`. Ngưỡng thử lại đạt vì chưa có lần thử lại nào, ghi rõ trong README. Kết quả: `kaggle/results/comparison/e2/`. `E4` (Kaggle, `n = 3`): đạt `3/5` ngưỡng. Lúc có bão, P95 thực đơn `12.345 → 1.545 ms`, thành công `14% → 98%`; nhân viên `6% → 100%`; `auth.bcrypt.active` `33 → 8`; phục hồi `6 s`. Không đạt: P95 thực đơn và nghiệp vụ nhân viên vẫn trên `500 ms` (`1.877` và `1.164 ms` ở lượt xấu nhất). Kết quả: `kaggle/results/comparison/e4/`. `E6` (Kaggle, `n = 3`): chặn đủ `100%` ở cả bốn trường hợp (token rác `401`, thân > 1 MB `413`, spam tìm kiếm `429`, né Gatekeeper `403`), `0` request lọt vào backend; Gatekeeper cộng thêm P50 `1,2 ms` và P95 `2,1 ms` cho đọc thực đơn, CPU `21,4% → 28,8%`. Kết quả: `kaggle/results/comparison/e6/`.

## [LOG-TV2-008] Thí nghiệm `E5`: Phase 1 và Phase 2 (làm thay TV4)

- **Timestamp:** 2026-12-11 15:36 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `78c4146` (nhánh `feat/tv2-e1-compare-harness`)
- **Request:** Viết `E5` trong lúc chờ lượt đầy đủ của `E3`.
- **Design Decisions:**
  - Dùng đúng kịch bản k6 gốc của Phase 1; chế độ `raw` nới giới hạn đăng nhập ở cả hai bản và tắt giới hạn theo IP ở Gatekeeper.
  - Tải bậc thang dùng `constant-arrival-rate` để mức tải gửi tới không phụ thuộc tốc độ phản hồi.
  - Ngưỡng đạt (kể cả định nghĩa "goodput tăng rõ rệt" là gấp ít nhất 1,2 lần) viết trong `e5.py` trước khi có số đo.
- **Planned / Changed Files:** `[NEW]` `kaggle/compare/{e5.py,k6-e5-step.js}`; `[MODIFY]` `kaggle/compare/{harness.py,k6-phase1-run.js,compare.ipynb,deploy.ps1,README.md}`
- **Verification:** Phần tính toán và kết luận đạt/không đạt đã thử trên máy với dữ liệu giả lập; sau đó chạy đầy đủ trên Kaggle (`n = 3`, phase2 tại `16dbd36`): đạt `2/5` ngưỡng. `raw` goodput `101,6 → 384,9` request/giây, P95 thành công `6883 → 877 ms` (vẫn trên `500 ms`); `protected` goodput `1060 → 653` do Gatekeeper giới hạn thêm tìm kiếm; mức tải cao nhất đạt SLO bằng nhau (`80`). Kết quả: `kaggle/results/comparison/e5/`; quét không thấy token hay khóa.

## [LOG-TV2-007] Thí nghiệm `E3`: ablation Cache-Aside và Redis sập

- **Timestamp:** 2026-12-11 14:26 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `16dbd36` (nhánh `feat/tv2-e1-compare-harness`)
- **Request:** Viết sẵn `E3` trong lúc Kaggle kẹt hàng đợi.
- **Design Decisions:**
  - `cache-off` và `cache-on` nhận cùng tải `constant-arrival-rate` (400 request đọc/giây), tắt giới hạn tần suất ở Gatekeeper.
  - Số SQL lấy từ `Com_select` của MySQL; hit ratio lấy mức tăng của `byteme.menu.cache`.
  - Định nghĩa "phục hồi" và các ngưỡng đạt được viết trong `kaggle/compare/e3.py` trước khi có số đo.
- **Planned / Changed Files:** `[NEW]` `kaggle/compare/{e3.py,k6-e3-cache.js}`; `[MODIFY]` `kaggle/compare/{harness.py,compare.ipynb,deploy.ps1,README.md}`
- **Verification:** Phần tính toán và kết luận đạt/không đạt đã thử trên máy với dữ liệu giả lập; chưa chạy thật.
- **Chạy thử `smoke` (11/12, phiên tương tác):** chạy hết cả hai phần. Phát hiện và sửa hai lỗi của công cụ đo trước lượt đầy đủ; ngưỡng đạt giữ nguyên:
  - Số SQL bị dư 1 vì client `mysql` tự chạy một câu `SELECT` mỗi lần đọc bộ đếm (kiểm lại trên MySQL cục bộ: đọc 5 lần liên tiếp tăng đều 1).
  - Phần tắt Redis thiếu warm-up, nên P95 "trước sự cố" cao giả (2.344 ms) và làm ngưỡng phục hồi theo P95 mất ý nghĩa.
- **Lượt đầy đủ (2026-12-11, `n = 3`):** đạt cả 6 ngưỡng. SQL `53.519 → 993`, P95 đọc thực đơn `14,8 → 11,3 ms`, hit ratio `99,05%`, Redis tắt `0` lỗi / `24.624` request, phục hồi `5,9 s`. Kết quả ở `kaggle/results/comparison/e3/`.
- **Sự cố khi chạy:** kernel của phiên tương tác Kaggle chết hai lần giữa chừng; sửa bằng cách chạy phần đo thành tiến trình riêng (`run.py`).

## [LOG-TV2-006] Bộ chạy so sánh dùng chung `E1` (làm thay TV3)

- **Timestamp:** 2026-12-11 12:36 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `16dbd36` (nhánh `feat/tv2-e1-compare-harness`)
- **Request:** Dựng công cụ đo đối chiếu Phase 1 (`be5eb8a`) với Phase 2 cho `E2`–`E6`.
- **Design Decisions:**
  - Mỗi lượt: nạp lại DB, xóa Redis, khởi động đúng biến thể, warm-up, chạy k6, ghi CPU/RAM. Các biến thể chạy xen kẽ A-B-A-B, lấy trung vị.
  - Kịch bản k6 gốc của Phase 1 được chép nguyên; phần đếm theo mã trạng thái và theo API nằm ở file bọc ngoài.
  - Cùng heap backend `-Xms2g -Xmx6g` cho mọi biến thể.
  - Chỉ chạy trên Kaggle, không đo trên máy cá nhân để tránh nhiễu.
- **Planned / Changed Files:** `[NEW]` `kaggle/compare/*`; `[MODIFY]` `docs/logs/tv2/{changelog,codebase-log}.md`
- **Verification:** Chạy thử `smoke` trên Kaggle CPU ngày 11/12 (phiên tương tác): cả Phase 1 (khởi động 14,5 s) và Phase 2 (24 s) đều chạy hết quy trình và ra bảng kết quả. Số của lượt thử không dùng để kết luận.
- **Ghi chú:**
  - Lượt đầu thất bại vì Spring Boot chạy jar thẳng từ `/kaggle/input` khởi động quá 300 giây; sửa bằng cách chép dataset sang đĩa trong và tăng giới hạn chờ lên 900 giây.
  - Chạy nền qua Kaggle CLI bị kẹt `QUEUED` (kể cả một script một dòng), nên lượt thử chạy bằng **Run All** trên web.
  - Với cấu hình mặc định, giới hạn tần suất theo IP chặn đăng nhập (cả hai bản) và tìm kiếm (Phase 2), nên `E5` cần chế độ tắt giới hạn.

## [LOG-TV2-005] Cổng kiểm chứng cuối `V6` (làm thay TV4)

- **Timestamp:** 2026-12-11 12:21 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `26000d2` (nhánh `feat/tv2-v6-final-gate`)
- **Request:** Đợt 4: full test, `docker compose up` đủ 4 container cô lập `internal-net`, và đối chiếu ZAP/BOLA.
- **Design Decisions:**
  - Chạy compose bằng tên project riêng `byteme-v6` và cổng `18080` để không đụng container khác trên máy; gỡ stack và volume của project này sau khi kiểm.
  - Mã sản phẩm và cấu hình triển khai không đổi so với commit đã quét (`026165e`), nên dùng lại kết quả ZAP/BOLA của lượt đó thay vì quét lại.
- **Planned / Changed Files:** `[MODIFY]` `docs/phase2-acceptance.md`, `docs/logs/tv2/{changelog,codebase-log}.md`
- **Summary of Changes:** Ghi kết quả `V6` vào `docs/phase2-acceptance.md`. Đề nghị chốt `V6` khi tổng hợp checklist chung.
- **Verification:** `./mvnw test` `180/180`, gatekeeper `8/8`; `docker compose -p byteme-v6 up --build --wait` đủ 4 container, chỉ Gatekeeper publish cổng, `internal-net` `internal=true`, backend không ra được Internet; đã `down -v` sau khi kiểm.
- **Ghi chú:** `scripts/prepare-docker-keys.py` copy khóa xong thì lỗi `UnicodeEncodeError` khi in thông báo tiếng Việt trên console Windows (cp1252); khóa vẫn được tạo đúng.

## [LOG-TV2-004] Nghiệm thu Giai đoạn 4: `T4.6`, `V1`, `V2`, `V4`, `V5` (làm thay TV1, TV3)

- **Timestamp:** 2026-12-11 12:12 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `24ed192` (nhánh `feat/tv2-phase2-acceptance`)
- **Request:** Đợt 3: đối chiếu số đo với từng tiêu chí và cập nhật báo cáo bảo mật.
- **Design Decisions:**
  - Dùng số của lượt Kaggle `PROFILE=full` đã lưu ở `kaggle/results/phase2/`; không chạy thêm.
  - Mỗi tiêu chí ghi kèm phần bằng chứng còn yếu. Phần dồn đăng nhập của lượt đo chỉ có 133 request nên `V4` phải dựa thêm vào `AuthResilienceTest`.
- **Planned / Changed Files:** `[NEW]` `docs/phase2-acceptance.md`; `[MODIFY]` `docs/security-report.md` (mục 9), `kaggle/results/phase2/README.md`, `docs/logs/tv2/{changelog,workload-checklist,codebase-log}.md`
- **Summary of Changes:** Thêm bảng nghiệm thu và mục 9 của báo cáo bảo mật; đánh dấu `V2` đạt. Đề nghị chốt `T4.6`, `V1`, `V4`, `V5` khi tổng hợp checklist chung.
- **Verification:** Số liệu đối chiếu với `k6-mixed-load-summary.json`, `telemetry-snapshot.json`, `bola-phase2-results.json`, `zap-phase2-report.json`; số request đăng nhập đếm từ `k6_results.csv` của lượt chạy (không lưu trong repo). Chỉ sửa tài liệu.

## [LOG-TV2-003] Xác minh đặt hàng đồng thời lặp nhiều vòng (`T1.6`, `V3`, làm thay TV1)

- **Timestamp:** 2026-12-11 11:37 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `b3bbf10` (nhánh `feat/tv2-concurrency-verification`)
- **Request:** Đợt 2 của Giai đoạn 4: xác minh cơ chế chính (Pessimistic Locking + Lock Ordering + Idempotency + Azure Retry) giữ đúng dữ liệu khi tranh chấp, lặp nhiều vòng.
- **Design Decisions:**
  - Dùng nguyên 10 kịch bản của `OrderConcurrencyTest`, chạy 20 vòng độc lập, mỗi vòng một MySQL 8.4 Testcontainers mới. Không sửa mã nguồn hay test.
  - Đây là kiểm tra tính đúng đắn, không phải đo tải; kết quả không dùng để nói về hiệu năng.
- **Planned / Changed Files:** `[NEW]` `docs/phase2-concurrency-verification.md`; `[MODIFY]` `docs/logs/tv2/{changelog,codebase-log}.md`
- **Summary of Changes:** Thêm báo cáo `docs/phase2-concurrency-verification.md`. Đề nghị chốt `T1.6` và `V3` là đạt khi tổng hợp checklist chung (checklist của TV1 và file tổng chưa sửa trên nhánh này).
- **Verification:** 20 vòng `./mvnw test -Dtest=OrderConcurrencyTest`, `200/200` pass; `148` deadlock MySQL (`1213`) đều được thử lại thành công (`order.create` 88, `cart.add` 60), `0` lần hết lượt; `10` lần phải dùng tới lượt thử thứ 3.

## [LOG-TV2-002] Sửa assertion luôn fail trong `OpsBulkheadIsolationIntegrationTest` (làm thay TV1)

- **Timestamp:** 2026-12-11 11:20 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `123fc9f` (nhánh `fix/tv2-ops-bulkhead-test`)
- **Request:** TV2 được nhóm giao làm toàn bộ Giai đoạn 4–5. Đợt 1: làm `./mvnw test` xanh trở lại (điều kiện của `V6`).
- **Design Decisions:**
  - Nguyên nhân: test đọc gauge `byteme.bulkhead.lane.active{lane=ops}` qua `/actuator/metrics` bằng token ADMIN, nên chính request đó được đếm vào làn `ops` và gauge luôn >= 1.
  - Đọc gauge trực tiếp từ `MeterRegistry` (không tạo request), chờ tối đa vài giây vì bộ đếm giảm sau khi response đã gửi. Giữ nguyên ý nghĩa kiểm tra "không rò rỉ"; không sửa mã sản phẩm.
- **Planned / Changed Files:** `[MODIFY]` `src/test/java/org/example/OpsBulkheadIsolationIntegrationTest.java`, `docs/logs/amendments-log.md` (`AMD-005`), `docs/logs/workload-checklist.md` (dòng Amendment dưới `T3.5`), `docs/logs/tv2/{changelog,codebase-log}.md`
- **Summary of Changes:** Assertion làn `ops` đọc gauge qua `MeterRegistry` bằng helper `awaitIdleLane`. Không đổi mã sản phẩm. Ghi `AMD-005`.
- **Verification:** `./mvnw test` pass `180/180`; `./mvnw -f gatekeeper/pom.xml test` pass `8/8` (có Docker).

## [LOG-TV2-001] Đưa kết quả đo Kaggle Phase 2 (`PROFILE=full`) vào repo & ghi bằng chứng `V2`

- **Timestamp:** 2026-12-11 11:06 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `026165e` (nhánh `feat/tv2-phase2-kaggle-results`)
- **Request:** Lưu kết quả lượt đo Kaggle CPU đầy đủ vào repo một cách gọn gàng, trung thực.
- **Design Decisions:**
  - Chỉ lưu file tổng hợp; không lưu log tiến trình và CSV thô. Gỡ `setup_data` (chứa JWT kiểm thử) khỏi `k6-retry-summary.json` trước khi lưu.
  - Ghi cả hạng mục không đạt (`ops_isolation` P95, cảnh báo ZAP High/Medium) và giới hạn của phép đo.
  - Chỉ cập nhật log trong `docs/logs/tv2/`; không đổi trạng thái việc của thành viên khác. `V2` giữ `IN_PROGRESS` vì còn phụ thuộc `T4.6`.
- **Planned / Changed Files:** `[NEW]` `kaggle/results/phase2/*`, `zap/phase2/*`; `[MODIFY]` `docs/logs/tv2/{changelog,workload-checklist,codebase-log}.md`
- **Summary of Changes:** Thêm kết quả đo và README ghi cả hạng mục không đạt (`ops_isolation` P95 `515 ms`, ZAP 1 High / 1 Medium trên Swagger UI) cùng giới hạn phép đo; cập nhật bằng chứng một phần cho `V2`. Không đổi mã nguồn.
- **Verification:** Notebook `PROFILE=full` hoàn tất trên Kaggle (k6 exit `99` do ngưỡng `ops_isolation`); số trong README đối chiếu với `k6-mixed-load-summary.json` và `telemetry-snapshot.json`; quét các file mới không thấy token hay khóa. Không chạy `./mvnw test` vì không đổi mã.
- **Ghi chú:** Trên Windows PowerShell 5.1, `scripts/kaggle-deploy.ps1` dừng ở bước kiểm tra phiên bản Java và ở lần hỏi trạng thái dataset đầu tiên (`403`); lượt này build thủ công rồi chạy `-RunNotebook` riêng. Chưa sửa script.
