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

## [LOG-TV3-001] Bước `W4.4` — Chuẩn bị bộ thu thập thí nghiệm TN3 (`Auth Resilience`) & verify `smoke`

- **Timestamp:** 2026-12-16 09:17 (+07:00)
- **Status:** `IN_PROGRESS`
- **Baseline Commit:** `343ed6d` (nhánh `feat/tv3-tn3-benchmark`)
- **Request:** Thực hiện bước `W4.4` của TV3 theo `docs/logs/workload-checklist.md` (chia thành ~5 commit): đồng bộ `docs/ThiNghiem/tn3-auth-resilience-spec.md` theo chuẩn RFC 9110 (`exception.md`), mở rộng tương thích ngược `scripts/common/`, tạo `phase2-benchmark/seeds/tn3-seed.sql`, `phase2-benchmark/dataset/scripts/tn3/{k6_tn3.js,runner_tn3.py}` và verify `smoke`.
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
- **Summary of Changes:** *(Đang triển khai)*
- **Verification:** *(Chờ chạy kiểm chứng sau khi hoàn tất triển khai)*
