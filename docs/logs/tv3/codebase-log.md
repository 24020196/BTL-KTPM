# Codebase Log (Delta) — TV3 (Dự án ByteMe / KTPM)

> [← Codebase Log tổng (FROZEN)](../codebase-log.md) | [Changelog TV3](./changelog.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận **thay đổi dạng delta** (`[NEW]`, `[MODIFY]`, `[DELETE]`) đối với file, class, method, endpoint, migration/schema, test, script hoặc tài liệu do **TV3** thực hiện **sau mốc đóng băng nền** [`docs/logs/codebase-log.md`](../codebase-log.md).

Khi chốt giai đoạn trên nhánh chính (`main`) theo lệnh tường minh của người dùng, nội dung delta này sẽ được hợp nhất vào [`docs/logs/codebase-log.md`](../codebase-log.md) và đặt lại rỗng cho chu kỳ mới.

## Quy ước Ghi Delta

Mỗi đợt thay đổi dùng tiêu đề `## [LOG-TV3-xxx] <Tóm tắt ngắn>` kèm bảng:

```markdown
| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `path/to/File.java` | Mô tả class, method, endpoint, migration hoặc test mới |
```

---

## [LOG-TV3-007] Báo cáo tổng hợp thí nghiệm Phase 2 (`baocaothinghiem.md`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `baocaothinghiem.md` | Báo cáo tổng hợp 4 thí nghiệm `TN1`–`TN4` (`14` vòng chính, `802,862` HTTP reqs) kèm kết quả OWASP ZAP/BOLA, thử nghiệm chỉ mục MySQL và hướng kiểm chứng tiếp theo. |

---

## [LOG-TV3-006] Viết lại `README.md` tổng hợp thành quả Phase 2 & kết quả `TN1`–`TN4` (Humanizer v4.0.0)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `README.md` | Viết lại 7 mục tổng quan: 4 nhóm cải tiến Phase 2, bảng tóm tắt số liệu & giới hạn thực tế của `TN1`–`TN4` (`84` JSON) cùng OWASP ZAP/BOLA, cập nhật cấu trúc mã nguồn sau khi gỡ `LoadSheddingFilter`/`platform/web/`, sửa 2 liên kết gãy cũ tới `kaggle/`, áp dụng bộ quy tắc Humanizer v4.0.0. |

---

## [LOG-TV3-005] Gỡ bỏ `LoadSheddingFilter` (`4.3`) khỏi `src/` & đồng bộ test/tài liệu TN3

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[DELETE]` | `src/main/java/org/example/platform/web/LoadSheddingFilter.java` | Xóa filter load shedding `4.3` cùng thư mục rỗng `platform/web/`. |
| `[DELETE]` | `src/test/java/org/example/LoadSheddingFilterTest.java` | Xóa unit test của `LoadSheddingFilter`. |
| `[MODIFY]` | `src/main/java/org/example/config/SecurityConfiguration.java` | Gỡ import/wiring `LoadSheddingFilter` và tham số `byteme.load-shedding.*` khỏi `publicAuth`; nối `LoginIpFilter` trực tiếp sau `InternalGatewayFilter`. |
| `[MODIFY]` | `src/main/resources/application.yml` | Xóa khối cấu hình `byteme.load-shedding` (`auth-max-in-flight`, `retry-after-seconds`). |
| `[MODIFY]` | `src/main/java/org/example/shared/api/ErrorCodes.java` | Cập nhật Javadoc đầu file (giữ nguyên toàn bộ hằng số `ErrorCodes.*` thuộc `C3`). |
| `[MODIFY]` | `src/test/java/org/example/AuthResilienceTest.java` | Gỡ import, dynamic properties và assertions `LoadSheddingFilter.METRIC_*`; giữ nguyên `3/3` test E2E Tomcat thật cho `BulkheadPasswordHasher` (`503 AUTH_BUSY`) & `LoginRateLimiter` (`429`). |
| `[MODIFY]` | `docs/ThiNghiem/tn3-auth-resilience-spec.md` | Đồng bộ ghi chú phạm vi đã tinh gọn gỡ bỏ `4.3 LoadSheddingFilter` khỏi `src/`. |
| `[MODIFY]` | `phase2-benchmark/results/tn3/nghiemthu.md` | Đồng bộ ghi chú mục `4.3` và tiêu chí #8 (`.\mvnw.cmd test` pass `168/168`). |

---

## [LOG-TV3-004] Tinh gọn TN3 về 3 vòng sạch trên nền DB có khóa, bổ sung đối soát tồn kho & đo lại Kaggle (`18` JSON)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn3-auth-resilience-spec.md` | Rút gọn đặc tả TN3 về 3 vòng sạch (`base → v1_bulkhead → v2_ratelimit`) cố định chung nền DB có khóa/Retry (`main`), bổ sung bất biến bảo toàn tồn kho và ghi chú `4.3 LoadSheddingFilter` được kiểm chứng qua `AuthResilienceTest`. |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn3/k6_tn3.js` | Cập nhật `ROUND` mặc định sang `v2_ratelimit` (khớp phạm vi 3 vòng TN3). |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/tn3/runner_tn3.py` | Rút gọn `ROUND_CHOICES` về `("base", "v1_bulkhead", "v2_ratelimit")`, bỏ `auth.load_shedding.*` khỏi tập metric TN3 (`8` metric poll/mẫu), bổ sung đối soát SQL sống `no_negative_stock` & `stock_conservation` (6 món) vào `check_db_and_redis_integrity`. |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Rút gọn `TN3_ROUND_JARS`, `DEFAULT_REDIS_RL` (`v2_ratelimit`), health probe (`auth.bcrypt.active`) và bảng mô tả TN3 về 3 vòng (giữ nguyên `TN1`/`TN2`/`TN4`). |
| `[MODIFY]` | `phase2-benchmark/scripts/run-tn3-round.ps1` | Rút gọn `ValidateSet` và `$roundJarMap` về 3 vòng `base`, `v1_bulkhead`, `v2_ratelimit`. |
| `[DELETE]` | `phase2-benchmark/results/tn3/v3_shedding/*.json` | Xóa `6` file JSON cũ của vòng `v3_shedding`. |
| `[MODIFY]` | `phase2-benchmark/results/tn3/{base,v1_bulkhead,v2_ratelimit}/*.json` | Cập nhật `18/18` file JSON kết quả mới từ 3 vòng `full` chạy trên nền DB có khóa/Retry sạch (`500=0`, `stock_conservation=0`, Actuator `diff=0`). |
| `[MODIFY]` | `phase2-benchmark/results/tn3/nghiemthu.md` | Viết lại báo cáo nghiệm thu `PASS` (`V3`) cho 3 vòng sạch kèm phân tích chuỗi thời gian `telemetry_samples.json` và cơ chế nhân quả `Base → +4.1 → +4.2`. |

---

## [LOG-TV3-003] Kết quả Benchmark TN3 trên Kaggle (`24` JSON) & Báo cáo Nghiệm thu (`W4.5`, `V3`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `phase2-benchmark/results/tn3/{base,v1_bulkhead,v2_ratelimit,v3_shedding}/*.json` | Trọn bộ `24` file JSON phân tích (`6` file/vòng: `run_result`, `http_metrics`, `baseline_state`, `post_state`, `telemetry_samples`, `env_readiness`) từ 4 vòng `full` chạy trên Kaggle 4 vCPU (`1 vòng = 1 JAR`). |
| `[NEW]` | `phase2-benchmark/results/tn3/nghiemthu.md` | Báo cáo nghiệm thu `PASS` cho `W4.5` & `V3`: kiểm toán `24/24` JSON (`311,722` reqs, `diff=0`, `0` HTTP retry), bảng tiến hóa `Base → +4.1 → +4.2 → +4.3`, chẩn đoán 3 phát hiện cốt lõi, độ trễ đuôi `p95`/`p99`/`p99.9` trên `7/7` endpoint và bảng tiêu chí nghiệm thu. |

---

## [LOG-TV3-002] Chuẩn bị 4 nhánh/JAR TN3, Notebook hỗ trợ `TN1|TN3` & script `run-tn3-round.ps1` (`W4.5` — phần chuẩn bị)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `phase2-benchmark/kernel/benchmark_runner.ipynb` | Bổ sung bộ chọn `EXPERIMENT_ID = "TN1" \| "TN3"`, `TN3_ROUND_JARS` (`base`/`v1_bulkhead`/`v2_ratelimit`/`v3_shedding`), tự cấu hình `tn3-seed.sql`, `BYTEME_RATE_LIMIT_REDIS_ENABLED`, `AUTH_*` env, assert seed `tn3-seed.sql` (`38` users, `6` foods `50,000`), gọi `runner_tn3.py` và kiểm tra đủ `6` file JSON phân tích. |
| `[NEW]` | `phase2-benchmark/scripts/run-tn3-round.ps1` | Script PowerShell điều phối 4 vòng TN3 (`-Push -Wait` qua Kaggle CLI và `-SourceDir` lọc/export đúng `6` file JSON từ Kaggle Web UI, kiểm tra khớp `round`). |
| `[NEW]` | `phase2-benchmark/results/tn3/.gitkeep` | Khởi tạo thư mục đích chứa `4 × 6 = 24` JSON kết quả TN3. |

---

## [LOG-TV3-001] Bộ thu thập thí nghiệm TN3 (`Auth Resilience`) & đồng bộ đặc tả RFC 9110 (`W4.4`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn3-auth-resilience-spec.md` | Đồng bộ đặc tả TN3 (`base → v1_bulkhead → v2_ratelimit → v3_shedding`) theo chuẩn RFC 9110 (`exception.md`) và mã nguồn thật (`503 AUTH_BUSY` + Micrometer `auth.*`, `429 LOGIN/REGISTER_RATE_LIMITED`, seed riêng `tn3-seed.sql`, chế độ Pure Raw-Metrics). |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/common/k6_common.js` | Mở rộng tương thích ngược `authParams` (hỗ trợ public endpoint không token & `extraHeaders`), hỗ trợ `kind: 'protect'` + `def.protect` kiểm tra bắt buộc `Retry-After` & `Cache-Control: no-store` chỉ trên endpoint được phép. |
| `[MODIFY]` | `phase2-benchmark/dataset/scripts/common/telemetry.py` | Thêm `fetch_actuator_metric` (hỗ trợ `?tag=k:v`), `fetch_tagged_counters`, `compute_tagged_delta` và tùy chọn `extra_peak_metrics` trên `TelemetrySampler` (giữ nguyên tương thích TN1). |
| `[NEW]` | `phase2-benchmark/seeds/tn3-seed.sql` | File SQL seed idempotent cho MySQL `8.4`: `38` users (`1 ADMIN`, `2 EMPLOYEE`, `15` background `CUSTOMER`, `20` login-target `CUSTOMER`), `4` categories, `6` foods `ACTIVE` tồn kho `50,000`/món, giỏ/đơn rỗng. |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn3/k6_tn3.js` | Kịch bản k6 mỏng TN3 (`smoke`: `5 VUs/25s`; `full`: `ramping-vus` `20→80→200→0` trong 3 phút, `0` HTTP retry, không `thresholds`), phủ `6/6` endpoint TN3 + `cart_add`, tách `2xx`/`4xx`/`429`/`503 AUTH_BUSY`, `dummyHash`, giả `X-Forwarded-For` và đếm rò `503` sang `/api/foods` & `/api/orders`. |
| `[NEW]` | `phase2-benchmark/dataset/scripts/tn3/runner_tn3.py` | Orchestrator 3 pha TN3 tái sử dụng `scripts/common/`: reset DB/Redis + dọn `byteme:rl:*` sau pre-auth, poll Micrometer `auth.*` & tính `auth_delta`/`auth_rate_limit_429_by_tag_delta`/`post_active_permits`, kiểm tra live SQL + Redis TTL và cờ `--verify-redis-fallback`. |
