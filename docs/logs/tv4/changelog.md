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
