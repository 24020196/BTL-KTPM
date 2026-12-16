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

## [LOG-TV4-003] Nghiệm thu Kết quả TN4 (`24/24` JSON & `nghiemthu.md`) — Đóng `W4.7` & `V4`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `phase2-benchmark/results/tn4/{base,v1_gateway,v2_filters,v3_parity}/*.json` | Trọn bộ `24` file JSON phân tích kết quả 4 vòng `full` (`50 → 200 → 500 VUs`) trên Kaggle 4 vCPU (`run_result.json`, `http_metrics.json`, `baseline_state.json`, `post_state.json`, `telemetry_samples.json`, `env_readiness.json` mỗi vòng) |
| `[NEW]` | `phase2-benchmark/results/tn4/nghiemthu.md` | Báo cáo nghiệm thu TN4 (`W4.7` & `V4` = `PASS`): kiểm toán `24/24` JSON & kế toán `backend_biz / k6`, bảng tiến hóa 4 vòng (`base → v1_gateway → v2_filters → v3_parity`), phân tích 4 phát hiện cốt lõi, độ trễ đuôi `15/15` endpoint, và đối chiếu tiêu chí `W4.7`/`V4` kèm OWASP ZAP & BOLA `72/72` |

---

## [LOG-TV4-002] Chuẩn bị Notebook/Script 4 vòng TN4 & Kiểm thử lại OWASP ZAP / BOLA Phase 2 (`W4.7`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Bổ sung `EXPERIMENT_ID = "TN4"` (`TN4_ROUND_JARS` / `TN4_GATEKEEPER_JARS`, `ENFORCE_INTERNAL_AUTH`, `INTERNAL_BACKEND_URL`, assertion `tn4-seed.sql`, retry warmup `GET /api/foods`), giữ tương thích ngược `TN1` & `TN3` |
| `[NEW]` | `phase2-benchmark/scripts/run-tn4-round.ps1` | Script PowerShell điều phối từng vòng TN4 (`base`/`v1_gateway`/`v2_filters`/`v3_parity`), tự động tìm `kaggle` CLI (kể cả `.venv`), cập nhật `benchmark_runner.ipynb`, kiểm tra khớp `round` và export 6 JSON phân tích |
| `[NEW]` | `phase2-benchmark/results/tn4/.gitkeep` | Placeholder thư mục kết quả `phase2-benchmark/results/tn4/` |
| `[NEW]` | `zap/phase2/zap-gatekeeper-api.json` | Báo cáo JSON thô từ `zap-api-scan.py` (`ghcr.io/zaproxy/zaproxy:stable`) quét `http://byteme-gatekeeper:8080/openapi.yaml` trên stack 4 container (`0` High/Medium, `1` Low `90004`, `3` Info) |
| `[NEW]` | `zap/phase2/zap-gatekeeper-api.md` | Báo cáo Markdown từ đợt quét OWASP ZAP Phase 2 (`PASS: 119`, `WARN-NEW: 1`, `FAIL-NEW: 0`) |
| `[NEW]` | `zap/phase2/bola-edge-audit.json` | Kết quả kiểm toán RBAC 72 tổ hợp (`72/72` PASS), BOLA chéo chủ sở hữu (`4/4` PASS), cô lập mạng nội bộ (`403` bypass `byteme-backend:8080`) và phòng thủ biên (`401`/`413` chunked/`429`/`X-Correlation-Id`) |
| `[MODIFY]` | `docs/security-report.md` | Bổ sung Mục `9` tổng hợp đợt kiểm thử lại Phase 2 trên stack 4 container + Gatekeeper đối chiếu với Phase 1 |

---

## [LOG-TV4-001] Bộ thu thập Thí nghiệm TN4 (`W4.6` — Gatekeeper Edge & Kaggle Parity)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md` | Đồng bộ mã HTTP/JSON `code` theo `exception.md` (RFC 9110), chuẩn hóa 4 tên vòng (`base`, `v1_gateway`, `v2_filters`, `v3_parity`), tách món `4` cho `ADMIN` cập nhật và trỏ về `benchmark_runner.ipynb` |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/common/k6_common.js` | Mở rộng tương thích ngược cho `TN1`/`TN3`: hỗ trợ raw string payload (tránh double-stringify), wildcard `status:*`, `requireRetryAfter: false` cho `kind: 'protect'`, và `kind: 'gateway'` (`502`/`504`) |
| `[NEW]` | `phase2-benchmark/seeds/tn4-seed.sql` | Seed idempotent MySQL `8.4` tách riêng cho TN4 (`78` users: `1 ADMIN`, `2 EMPLOYEE`, `55 CUSTOMER` checkout + `20` login targets; `4` categories; `6` foods `ACTIVE` tồn kho `50,000`/món; carts/orders rỗng) |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn4/k6_tn4.js` | Script k6 Pure Raw-Metrics (`0` thresholds, `0` HTTP retry, ``http.url`...` ``, `{ endpoint }`) phủ 15 endpoints trên 6/6 nhóm route + mũi dò bypass `INTERNAL_BACKEND_URL` + `~700 KB` JSON đệm khoảng trắng + `> 1 MB` + `401`/`429` + 6 header giả |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn4/runner_tn4.py` | Orchestrator 3 pha dùng `scripts/common/` (`--internal-backend-url`, đo `menu_cache_by_tag_delta`, `jvm_gc_pause_count_delta`, `post_jvm_memory_used_bytes`, post-round probe `Transfer-Encoding: chunked > 1 MB` & header sanitization, SQL stock conservation & Redis `byteme:rl:ip:edge-*` TTL checks) |
