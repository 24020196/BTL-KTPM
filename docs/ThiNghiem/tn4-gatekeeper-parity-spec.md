# Mô tả Kịch bản Thí nghiệm TN4 — Quy trình Lặp 4 Vòng (`Base → 5.1 → 5.2 → 5.3`)

> [← Quay lại README chính](../../README.md) | [Chuẩn Exception (`exception.md`)](./exception.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Changelog TV4](../logs/tv4/changelog.md)

**Bản chất thí nghiệm:** TN4 thực hiện **quy trình lặp 4 vòng** (`base` → `v1_gateway` → `v2_filters` → `v3_parity`) trên **cùng 1 bộ kịch bản (`k6_tn4.js` + `runner_tn4.py`), cùng dữ liệu đầu vào (`tn4-seed.sql`) và cùng 6/6 nhóm route (100% bề mặt định tuyến Gatekeeper & mũi dò bypass `:8081`)** cho mục `5.1`–`5.3`: chạy test → đọc tín hiệu HTTP RFC 9110, `telemetry_samples.json` & `%iowait` → chẩn đoán rủi ro biên/tài nguyên → áp dụng đúng 1 mục cải tiến → chạy lại để thấy lỗi đặc trưng vòng trước giảm về `0` và chốt hiệu năng trên Kaggle 4 vCPU.

```mermaid
flowchart LR
    V0["Vòng 0: base\n(Direct Backend :8080, giữ private.pem/DB)"] -->|"Chạy TN4: lộ port lõi,\n409/503 DB & 500 trên tải rác"| V1["Vòng 1: v1_gateway (+5.1)\n(Tách Gatekeeper :8080 -> Backend :8081)"]
    V1 -->|"Chạy lại: lộ 502/504 khi rác\nvượt response-timeout 5s tại Backend"| V2["Vòng 2: v2_filters (+5.2)\n(5 GlobalFilter -500→-100 + InternalGatewayFilter)"]
    V2 -->|"Chạy lại: 502/504=0, rác cắt 413/429/401/403,\n0 chạm Backend"| V3["Vòng 3: v3_parity (+5.3)\n(Full Phase 2 + Redis Cache + Gatekeeper 4 tiến trình Kaggle)"]
    V3 -->|"Chạy lại: dropped_iterations=0, 0 edge retry,\np95<500ms & p99<1.200ms thắng Baseline"| DONE["Chốt kết quả 5.1 → 5.3"]
```

---

## 1. Bộ Kịch bản TN4 Cố định (Dùng chung cho cả 4 Vòng)

### 1.1. Toàn bộ 6/6 Nhóm Route bị ảnh hưởng bởi `5.1` → `5.3` (100% Bề mặt Gatekeeper)

| # | Nhóm Route & Endpoint | Role | Cơ chế `5.1`–`5.3` tác động |
| :-: | :--- | :---: | :--- |
| 1 | `POST /api/auth/token`, `POST /api/auth/register` ([EdgeRateLimitFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeRateLimitFilter.java#L73-L78)) | `PUBLIC` | Sanitize (`-500`) → Body Limit `<= 1MB` (`-400`) → Edge RL (`120`/`40` per `900s`, `-300`) → HMAC Forward (`-100`) |
| 2 | `GET /api/foods/search` ([EdgeRateLimitFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeRateLimitFilter.java#L79-L81)) | `PUBLIC` | Sanitize → Edge RL (`120/60s` chống spam SQL `LIKE`) → HMAC Forward (không verify JWT) |
| 3 | `GET /api/foods`, `/{id}`, `/openapi.yaml`, `/actuator/health` ([EdgeJwtVerificationFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeJwtVerificationFilter.java#L74-L87)) | `PUBLIC` | Tuyến đọc công khai qua Gatekeeper (`0` edge retry); đo overhead hop Netty → Tomcat |
| 4 | `GET/POST/PUT/DELETE /api/cart/**`, `/api/orders/**` ([gatekeeper/application.yml](../../gatekeeper/src/main/resources/application.yml#L21-L26)) | `CUSTOMER` / `EMPLOYEE` | Đủ cả 5 filter biên (kể cả Edge JWT RS256 `-200`), giữ nguyên trạng thái `0` edge retry khi tạo/hủy đơn |
| 5 | `POST/PUT/DELETE /api/foods/**`, `GET /actuator/metrics/**` ([EdgeJwtVerificationFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/EdgeJwtVerificationFilter.java#L44-L52)) | `ADMIN` | Gatekeeper lọc token RS256 (`401`); Backend kiểm tra tiếp quyền `ADMIN` (`403` nếu sai role) |
| 6 | Mũi dò gọi thẳng Backend `:8080` (`base`) / `:8081` (`v1_gateway`–`v3_parity`, `INTERNAL_BACKEND_URL`) ([InternalGatewayFilter](../../src/main/java/org/example/platform/security/InternalGatewayFilter.java#L31-L50)) | `BYPASS_PROBE` | Thử gọi thẳng `/api/foods` & `/actuator/health` kèm 6 header giả bỏ qua Gatekeeper để kiểm tra cô lập mạng & chữ ký HMAC |

### 1.2. Dữ liệu Khởi đầu, Áp lực Tải & 1 Luồng Thống nhất (Không chia VU theo vai)

- **Dữ liệu khởi đầu trước mỗi vòng:** Reset DB sạch từ `schema.sql` + [`phase2-benchmark/seeds/tn4-seed.sql`](../../phase2-benchmark/seeds/tn4-seed.sql) (`78 users`: `1 ADMIN`, `2 EMPLOYEE`, `55 CUSTOMER` đặt đơn + `20` tài khoản login riêng; `4 categories`; `6 foods ACTIVE` tồn kho `50,000`/món; `carts`/`orders` rỗng), xóa sạch Redis; chuẩn bị sẵn JWT `ADMIN` / `EMPLOYEE` / `CUSTOMER` hợp lệ, cùng **JWT rác/hết hạn/`alg != RS256`**, payload **`~700 KB`** hợp lệ (JSON đệm khoảng trắng RFC 8259 cho `POST /api/cart/items`), và payload **`> 1 MB`** (~1.1 MB `Content-Length` trong `k6_tn4.js` + probe `Transfer-Encoding: chunked > 1 MB` trong `runner_tn4.py`).
- **Tách dữ liệu ghi tránh nhiễu kiểm toán:** Khách chỉ mua `foodId ∈ {1, 2, 3, 5, 6}`; `ADMIN` chỉ cập nhật giá món `4` (`PUT /api/foods/4`, giữ nguyên `stockQuantity = 50000`) để bảo toàn đối soát tồn kho tuyệt đối.
- **Áp lực tải & Điểm vào:** Vòng `base` gọi trực tiếp Backend `:8080`; Vòng `v1_gateway`–`v3_parity` gọi qua Gatekeeper `:8080` → Backend `:8081` (`0` HTTP retry ở Gatekeeper & k6), chạy kịch bản `ramping-vus` mức toàn tải **`50 → 200 → 500 VUs`** trong 3 phút (và `smoke` `5 VUs / 25s`) trên hạ tầng **4 vCPU / 30 GB RAM** (đối chiếu Baseline Phase 1: `P95 = 8,56s`, `P99 = 10,02s`, `~99 RPS`). Chế độ **Pure Raw-Metrics Collection** (không đặt `options.thresholds`), bắt buộc **`dropped_iterations == 0`**, đánh giá `p95`/`p99`/`p99.9` (không dùng `avg`), và ghi telemetry runtime + OS thô (`vmstat`/`pidstat`).
- **1 luồng hành vi liên hoàn cho mọi VU (`20` slot luân phiên):**
  1. **Lưu lượng hợp lệ (~75% lượt, slot `0..14`):** Trộn đọc `GET /api/foods`, `/{id}`, `/openapi.yaml`, `/actuator/health`, `/api/foods/search`, đặt đơn (`POST /api/cart/items` → `POST /api/orders`), đăng nhập `POST /api/auth/token` / đăng ký `POST /api/auth/register`, xem đơn `GET /api/orders` (`EMPLOYEE`), cập nhật món `4` (`ADMIN`) và đọc `/actuator/metrics/{name}` (`ADMIN` → `200`, `CUSTOMER` → `403`); xen kẽ ~2% lượt `POST /api/cart/items` hợp lệ cỡ **`~700 KB`** để thử áp lực Heap Gatekeeper (`RequestBodySizeLimitFilter`).
  2. **Lưu lượng tấn công biên (~20% lượt, slot `15..18`):** Gửi JWT rác/hết hạn/`alg=HS256` vào `GET /api/orders` & `GET /api/cart`, payload `> 1 MB` vào `POST /api/orders`, spam `GET /api/foods/search` vượt `120/60s`, và chèn đủ 6 header giả (`X-Gateway-Signature`, `X-Gateway-Timestamp`, `X-Correlation-Id`, `X-Real-Client-Ip`, `X-Forwarded-For`, `Forwarded`).
  3. **Mũi dò bypass (~5% lượt, slot `19`):** Bắn thẳng vào `INTERNAL_BACKEND_URL` (`/api/foods` & `/actuator/health` kèm 6 header giả, bỏ qua Gatekeeper `:8080`) để kiểm chứng từ chối bypass.

### 1.3. Quy ước Mã HTTP RFC 9110 Tách biệt Hoàn toàn giữa 4 Vòng

> Toàn bộ 4 vòng dùng chung chuẩn `(HTTP Status RFC 9110, JSON code)` theo [exception.md](./exception.md) — không dùng mã tự đặt.

| Nhóm kết quả | HTTP Code | Mã lỗi đại diện & Ý nghĩa trong TN4 | Dấu hiệu qua các vòng |
| :--- | :---: | :--- | :--- |
| **Thành công (cả 4 vòng)** | **`200` / `201` / `204`** | Hợp lệ mọi nhóm route; từ `v2_filters` luôn trả kèm `X-Correlation-Id` mới | Toàn luồng giữ `p95 < 500ms`, `p99 < 1.200ms` ở `v3_parity` |
| **Nghiệp vụ Backend (cả 4 vòng)** | **`400` / `401` / `403` / `404` / `409`** | `VALIDATION_ERROR`, `EMPTY_CART`, `INVALID_CREDENTIALS`, `FORBIDDEN` (sai role), `NOT_FOUND`, `ACCOUNT_CONFLICT`, `INSUFFICIENT_STOCK` | Gatekeeper pass-through nguyên trạng |
| **Quá tải DB ở Backend (`base`, theo `exception.md`)** | **`409` / `503` / `500`** | `409 CONFLICT` / `DB_DEADLOCK` / `CONCURRENT_UPDATE`; `503 DB_LOCK_TIMEOUT` / `DB_QUERY_TIMEOUT` / `DB_POOL_EXHAUSTED` / `DB_TRANSIENT_FAILURE`; `500 INTERNAL_ERROR` | `base` `> 0` do tải rác đánh thẳng DB/Tomcat → giảm mạnh khi tách biên & tối ưu Phase 2 |
| **Nghẽn proxy biên (`v1_gateway`, `+5.1`)** | **`502` / `504`** | Lỗi upstream Netty (`502_BAD_GATEWAY`, `504_GATEWAY_TIMEOUT` khi chạm `response-timeout: 5s` vì chưa có filter lọc rác) | `v1_gateway` `> 0` → sang **`v2_filters` & `v3_parity` phải `== 0`** |
| **Phòng thủ biên (`v2_filters`, `+5.2`)** | **`413` / `429` / `401` / `403`** | `413 PAYLOAD_TOO_LARGE`; `429 EDGE_RATE_LIMITED` (`Retry-After`); `401 UNAUTHENTICATED` (tại biên); `403 FORBIDDEN` (bypass `:8081`) | Cắt 100% tải rác tại biên (`0` chạm Backend) |
| **Chuyển tiếp (`v3_parity`, `+5.3`)** | **`503` / `429`** | `503 AUTH_BUSY` & `429 LOGIN_RATE_LIMITED` / `REGISTER_RATE_LIMITED` từ Backend đi qua Gatekeeper nguyên vẹn (`Retry-After`, `0` edge retry) | `backend_reqs / k6_reqs <= 1.0`, `dropped_iterations == 0` |

> **Lưu ý đồng bộ môi trường ([compose.yaml](../../compose.yaml#L33-L92), [gatekeeper/application.yml](../../gatekeeper/src/main/resources/application.yml#L18-L46), [benchmark_runner.ipynb](../../phase2-benchmark/kernel/benchmark_runner.ipynb)):** Bộ thu thập TN4 (`k6_tn4.js` + `runner_tn4.py`) chạy thống nhất qua [`benchmark_runner.ipynb`](../../phase2-benchmark/kernel/benchmark_runner.ipynb) ở chế độ `TOPOLOGY_MODE="gatekeeper"` (`gatekeeper.jar :8080` → `application.jar :8081` + `redis-server :6379` + `mysql 8.4 :3306`) cho `v1_gateway`, `v2_filters`, `v3_parity`, và `TOPOLOGY_MODE="direct"` cho `base`.

---

## 2. Diễn biến 4 Vòng Thí nghiệm (`Chạy → Chẩn đoán → Cải tiến → Chạy lại`)

### Vòng 0 — `base` (Không có Gatekeeper, Backend lộ thẳng `:8080`)
- **Hiện trạng:** Chỉ có 1 tiến trình `application.jar` (`be5eb8a` + `exception.md` + `/actuator/metrics`) nhận toàn bộ request trực tiếp và giữ cả `private.pem` lẫn `DB_PASSWORD`.
- **Kết quả chạy TN4 & Chẩn đoán:** Có thể truy cập thẳng bề mặt Backend; token rác, payload khổng lồ và spam search đánh thẳng vào Tomcat/MySQL khiến Backend nghẽn pool/trễ cao (phát sinh `409`/`503` DB hoặc `500 INTERNAL_ERROR` khi vỡ tải) và `p99` vượt `10s`.
- **Quyết định cải tiến:** Đưa lớp cổng riêng ra trước và cô lập mạng lõi ⇒ áp dụng **Mục `5.1` (Tách `byteme-gatekeeper` & `internal-net`)**.

### Vòng 1 — `v1_gateway` (`+5.1`: Tách `byteme-gatekeeper` Proxy Pass-Through)
- **Cải tiến áp dụng:** Chạy `gatekeeper.jar :8080` (chỉ có `public.pem`, `0` `private.pem`, `0` `DB_*`) chuyển tiếp về `application.jar :8081` (chưa bật 5 filter biên và chưa bật `InternalGatewayFilter`).
- **Kết quả chạy lại TN4 & Chẩn đoán mới:**
  - **Đã giải quyết:** Cô lập bí mật (`private.pem`/`DB_*`) khỏi tiến trình biên.
  - **Vấn đề MỚI lộ ra:** Vì chưa có filter chặn rác ở biên, toàn bộ JWT giả, body `> 1 MB` và spam search vẫn dội qua Netty vào Backend làm Backend trễ `> 5s`, kích hoạt `response-timeout` tại Gatekeeper sinh **`502` / `504`** (`GATEWAY_UPSTREAM_SATURATED`), đồng thời mũi dò bypass `:8081` vẫn nhận `200 OK`.
- **Quyết định cải tiến:** Chặn tải độc hại ngay tại tầng WebFlux & khóa cửa hậu `:8081` ⇒ áp dụng **Mục `5.2` (Chuỗi 5 Filter Biên & `InternalGatewayFilter`)**.

### Vòng 2 — `v2_filters` (`+5.2`: 5 `GlobalFilter` Biên `-500 → -100` + `InternalGatewayFilter`)
- **Cải tiến áp dụng:** Kích hoạt chuỗi `HeaderSanitizationFilter` → `RequestBodySizeLimitFilter` → `EdgeRateLimitFilter` → `EdgeJwtVerificationFilter` → `TrustedForwardingFilter` cùng `InternalGatewayFilter` tại Backend (`enforce-internal-auth=true`).
- **Ba cơ chế & đánh đổi cần soi kỹ từ mã nguồn:**
  1. **Buffer body trong Heap ([RequestBodySizeLimitFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/RequestBodySizeLimitFilter.java#L52-L89)):** Chặn `413` cho cả `chunked` nhưng các request `POST`/`PUT` hợp lệ (`~700 KB`) bị copy qua `ByteArrayOutputStream` trên Heap Gatekeeper → theo dõi `jvm.gc.pause` & `jvm.memory.used`.
  2. **RS256 đồng bộ trên Netty Event Loop ([PublicKeyJwtVerifier](../../gatekeeper/src/main/java/org/example/gatekeeper/security/PublicKeyJwtVerifier.java#L52-L102)):** Lọc `401` với `0` clock skew trước khi chạm Backend, nhưng JWT hợp lệ bị verify RS256 2 lần (tại Gatekeeper và Backend) → theo dõi CPU `%usr` Gatekeeper khi flood `401` không làm nghẽn `GET /api/foods`.
  3. **Strip 6 header + HMAC + `0` edge retry ([HeaderSanitizationFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/HeaderSanitizationFilter.java#L34-L43), [TrustedForwardingFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/TrustedForwardingFilter.java#L31-L52)):** Xóa header giả mạo, ký HMAC mới (`timestamp:method:path:clientIp`), chặn bypass trực tiếp `403`, giữ **`0` edge retry** bảo toàn `POST /api/orders`.
- **Kết quả chạy lại TN4:** **`502` / `504` giảm về `0`**, 100% tải rác trả nhanh **`413` / `429` / `401`** tại biên, mũi dò bypass `:8081` nhận **`403`**. Chuyển sang **Mục `5.3`** để đồng bộ toàn bộ Phase 2 (Redis Cache + Auth Resilience + Pessimistic Lock/Retry) và kiểm chứng trên Kaggle 4 vCPU.

### Vòng 3 — `v3_parity` (`+5.3`: Full Phase 2 + Đồng bộ 4 Tiến trình trên Kaggle 4 vCPU / 30 GB RAM)
- **Cải tiến áp dụng:** Kết hợp đầy đủ Phase 2 Backend (`application.jar :8081`, bật `BYTEME_CACHE_ENABLED=true`, `BYTEME_RATE_LIMIT_REDIS_ENABLED=true`, `BYTEME_GATEWAY_ENFORCE_INTERNAL_AUTH=true`) + `gatekeeper.jar :8080` + `redis-server :6379` + `mysql :3306` chạy song song cùng `k6` trên 4 vCPU.
- **Kết quả chạy lại TN4 & Kỷ luật phép đo:** **`dropped_iterations == 0`**, `%iowait < 10%`, `0` swap/OOM; Gatekeeper pass-through `503`/`429` nguyên vẹn (`0` edge retry, `backend_reqs / k6_reqs <= 1.0`), toàn luồng đạt **`p95 < 500ms`, `p99 < 1.200ms`** vượt xa Baseline Phase 1 (`8,56s` / `10,02s`), tồn kho lệch `== 0`.

---

## 3. Bảng Tóm tắt Tiến hóa qua 4 Vòng (`base | v1_gateway | v2_filters | v3_parity`)

| Tín hiệu quan sát | Vòng 0: `base` | Vòng 1: `v1_gateway` (`+5.1`) | Vòng 2: `v2_filters` (`+5.2`) | Vòng 3: `v3_parity` (`+5.3`) |
| :--- | :---: | :---: | :---: | :---: |
| **Cô lập bí mật & cửa hậu** | Lộ trực tiếp `:8080` (`1` JVM) | Tách `:8080 → :8081` (`0` `private.pem`/`DB_*`) | **`403`** chặn bypass `:8081` | **`403`** chặn bypass trên Kaggle |
| **Quá tải Backend lộ ngoài (`409`/`503` DB / `500`)** | **`> 0`** *(lộ tải rác chạm DB)* | Giảm dần / chuyển sang timeout | **`0`** từ tải rác | **`0`** lỗi `500` |
| **Nghẽn proxy biên (`502` / `504`)** | Không áp dụng | **`> 0`** *(lộ lỗi chưa lọc rác)* | **`0`** *(đã xử lý)* | **`0`** |
| **Cắt rác tại biên — `413` / `429` / `401`** | Chạm thẳng Backend | Chạm thẳng Backend | **`100%` cắt tại biên** (`0` Backend) | **`100%` cắt tại biên** (`0` Backend) |
| **Pass-through & `0` edge retry** (`backend_reqs / k6_reqs <= 1.0`) | Không có Gatekeeper | Pass-through | `0` edge retry + `X-Correlation-Id` | **`0` edge retry**, giữ nguyên `Retry-After` |
| **SLO toàn hệ (`4 vCPU`) & Hợp lệ phép đo** | `p95=8,56s`, `p99=10,02s` | Đo `Δp95`/`Δp99` Netty hop | Theo dõi Heap GC & RS256 CPU | **`dropped_iterations=0`**, `p95<500ms`, `p99<1.200ms` |
| **Kết luận chẩn đoán chuyển vòng** | Cần tách cổng biên ⇒ **`v1_gateway`** | Cần filter cắt rác biên ⇒ **`v2_filters`** | Cần đo đồng vị Full Phase 2 ⇒ **`v3_parity`** | **Hoàn tất Phase 2**, đối chiếu Baseline Phase 1 |
