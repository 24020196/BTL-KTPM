# Codebase Log (Delta) — TV4 (Dự án ByteMe / KTPM)

> [← Codebase Log tổng (FROZEN)](../codebase-log.md) | [Changelog TV4](./changelog.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận **thay đổi dạng delta** (`[NEW]`, `[MODIFY]`, `[DELETE]`) đối với file, class, method, endpoint, migration/schema, test, script hoặc tài liệu do **TV4** thực hiện **sau mốc đóng băng nền** [`docs/logs/codebase-log.md`](../codebase-log.md).

Khi chốt giai đoạn trên nhánh chính (`main`) theo lệnh tường minh của người dùng, nội dung delta này sẽ được hợp nhất vào [`docs/logs/codebase-log.md`](../codebase-log.md) và đặt lại rỗng cho chu kỳ mới.

## Quy ước Ghi Delta

Mỗi đợt thay đổi dùng tiêu đề `## [LOG-TV4-xxx] <Tóm tắt ngắn>` kèm bảng:

```markdown
| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `path/to/File.java` | Mô tả class, method, endpoint, migration hoặc test mới |
```

---

## [LOG-TV4-001] Bộ thu thập Thí nghiệm TN4 (`W4.6` — Gatekeeper Edge & Kaggle Parity)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md` | Đồng bộ mã HTTP/JSON `code` theo `exception.md` (RFC 9110), chuẩn hóa 4 tên vòng (`base`, `v1_gateway`, `v2_filters`, `v3_parity`), tách món `4` cho `ADMIN` cập nhật và trỏ về `benchmark_runner.ipynb` |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/common/k6_common.js` | Mở rộng tương thích ngược cho `TN1`/`TN3`: hỗ trợ raw string payload (tránh double-stringify), wildcard `status:*`, `requireRetryAfter: false` cho `kind: 'protect'`, và `kind: 'gateway'` (`502`/`504`) |
| `[NEW]` | `phase2-benchmark/seeds/tn4-seed.sql` | Seed idempotent MySQL `8.4` tách riêng cho TN4 (`78` users: `1 ADMIN`, `2 EMPLOYEE`, `55 CUSTOMER` checkout + `20` login targets; `4` categories; `6` foods `ACTIVE` tồn kho `50,000`/món; carts/orders rỗng) |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn4/k6_tn4.js` | Script k6 Pure Raw-Metrics (`0` thresholds, `0` HTTP retry, ``http.url`...` ``, `{ endpoint }`) phủ 15 endpoints trên 6/6 nhóm route + mũi dò bypass `INTERNAL_BACKEND_URL` + `~700 KB` JSON đệm khoảng trắng + `> 1 MB` + `401`/`429` + 6 header giả |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn4/runner_tn4.py` | Orchestrator 3 pha dùng `scripts/common/` (`--internal-backend-url`, đo `menu_cache_by_tag_delta`, `jvm_gc_pause_count_delta`, `post_jvm_memory_used_bytes`, post-round probe `Transfer-Encoding: chunked > 1 MB` & header sanitization, SQL stock conservation & Redis `byteme:rl:ip:edge-*` TTL checks) |
