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
