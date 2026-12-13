# Mô tả Kịch bản Thí nghiệm TN4 — Quy trình Lặp 4 Vòng (`Base → 5.1 → 5.2 → 5.3`)

> [← Quay lại README chính](../../README.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Changelog TV1](../logs/tv1/changelog.md)

**Bản chất thí nghiệm:** TN4 thực hiện **quy trình lặp 4 vòng** trên **cùng 1 bộ kịch bản, cùng dữ liệu đầu vào và cùng 6 nhóm route (100% bề mặt định tuyến Gatekeeper & mũi dò bypass)** cho mục `5.1`–`5.3`: chạy test → đọc tín hiệu HTTP, container/tiến trình & `%iowait` → chẩn đoán rủi ro biên/tài nguyên → áp dụng đúng 1 mục cải tiến → chạy lại để thấy lỗi vòng trước về `0` và chốt hiệu năng trên Kaggle 4 vCPU.

```mermaid
flowchart LR
    V0["Vòng 0: Base\n(Backend lộ thẳng ngoài, 1 JVM giữ private.pem/DB)"] -->|"Chạy TN4: lộ port lõi,\n500 Backend Exposed Overload"| V1["Vòng 1: +5.1\n(Tách Container Gatekeeper + internal-net)"]
    V1 -->|"Chạy lại: 500=0, mạng lõi kín,\nlộ 502/504 khi rác lọt xuống Backend"| V2["Vòng 2: +5.2\n(5 GlobalFilter -500→-100 + InternalGatewayFilter)"]
    V2 -->|"Chạy lại: 502/504=0, rác bị cắt 413/429/401/403,\nkiểm chứng 0 chạm Backend"| V3["Vòng 3: +5.3\n(Đồng bộ 4 tiến trình trên Kaggle 4 vCPU)"]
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
| 6 | Mũi dò gọi thẳng Backend `:8080` (`internal-net`) / `:8081` (Kaggle) ([InternalGatewayFilter](../../src/main/java/org/example/platform/security/InternalGatewayFilter.java#L31-L50)) | `BYPASS_PROBE` | Thử gọi thẳng `/api/foods` & `/actuator/health` bỏ qua Gatekeeper để kiểm tra cô lập mạng & chữ ký HMAC |

### 1.2. Dữ liệu Khởi đầu, Áp lực Tải & 1 Luồng Thống nhất (Không chia VU theo vai)

- **Dữ liệu khởi đầu trước mỗi vòng:** Reset DB sạch từ `schema.sql` + `seed.sql`, xóa sạch Redis; chuẩn bị sẵn JWT `CUSTOMER` / `EMPLOYEE` / `ADMIN` hợp lệ, cùng **JWT rác/hết hạn/`alg != RS256`** và payload **`> 1 MB`** (cả `Content-Length` và `chunked`).
- **Áp lực tải & Điểm vào:** Vòng 0 gọi trực tiếp Backend `:8080`; Vòng 1–3 gọi qua Gatekeeper `:8080` (`0` HTTP retry ở Gatekeeper & k6), chạy 1 kịch bản hỗn hợp duy nhất mức toàn tải **`50 → 200 → 500 VUs`** trong 3 phút trên hạ tầng **4 vCPU / 30 GB RAM** (đối chiếu Baseline Phase 1: `P95 = 8,56s`, `P99 = 10,02s`, `~99 RPS`). Bắt buộc **`dropped_iterations == 0`**, đánh giá `p95`/`p99`/`p99.9` (không dùng `avg`), và ghi CPU `%usr`/`%sys`/`%iowait` + RAM từng tiến trình (`k6`, `gatekeeper`, `backend`, `mysql`, `redis`).
- **1 luồng hành vi liên hoàn cho mọi VU:**
  1. **Lưu lượng hợp lệ (~75% lượt):** Trộn đọc `GET /api/foods`, `/{id}`, `/search`, đặt đơn (`POST /api/cart/items` → `POST /api/orders`), đăng nhập `POST /api/auth/token`, cập nhật món phụ `4` (`ADMIN`) và đọc `/actuator/metrics/*`; xen kẽ ~2% lượt `POST` hợp lệ cỡ **`~700 KB`** để thử áp lực Heap Gatekeeper.
  2. **Lưu lượng tấn công biên (~20% lượt):** Gửi JWT rác/hết hạn vào `/api/orders`, payload `> 1 MB` (kể cả `chunked`), spam `GET /api/foods/search` vượt `120/60s`, và chèn 6 header giả (`X-Gateway-Signature`, `X-Forwarded-For`, `X-Real-Client-Ip`, ...).
  3. **Mũi dò bypass (~5% lượt):** Bắn thẳng vào cổng nội bộ Backend (không qua `:8080` của Gatekeeper) để kiểm chứng từ chối bypass.

### 1.3. Quy ước Mã HTTP Tách biệt Hoàn toàn giữa 4 Vòng

| Nhóm kết quả | HTTP Code | Mã lỗi đại diện & Ý nghĩa trong TN4 | Dấu hiệu qua các vòng |
| :--- | :---: | :--- | :--- |
| **Thành công (cả 4 vòng)** | **`200` / `201` / `204`** | Hợp lệ mọi nhóm route; từ Vòng 2 luôn kèm `X-Correlation-Id` mới | Toàn luồng giữ `p95 < 500ms`, `p99 < 1.200ms` ở Vòng 3 |
| **Nghiệp vụ Backend (cả 4 vòng)** | **`400` / `404` / `409` / `422`** | Từ chối nghiệp vụ hợp lệ từ Backend (hết kho, rỗng giỏ, sai payload) | Gatekeeper pass-through nguyên trạng |
| **Lỗi đặc trưng Vòng 0 (`Base`)** | **`500`** | `BACKEND_EXPOSED_OVERLOAD` (tải rác lọt thẳng khiến Backend quá tải/vỡ lỗi nội bộ) | Vòng 0 `> 0` → sang **Vòng 1–2 giảm về `0`** |
| **Lỗi đặc trưng Vòng 1 (`+5.1`)** | **`502` / `504`** | `GATEWAY_UPSTREAM_SATURATED` (chạm `response-timeout: 5s` Netty vì proxy pass-through chưa lọc rác) | Vòng 1 `> 0` → sang **Vòng 2–3 phải `== 0`** |
| **Phòng thủ biên Vòng 2 (`+5.2`)** | **`413` / `429` / `401` / `403`** | `413 PAYLOAD_TOO_LARGE`; `429 EDGE_RATE_LIMITED`; `401 UNAUTHENTICATED` (tại biên); `403` (bypass Backend) | Cắt 100% tải rác tại biên (`0` chạm Backend) |
| **Chuyển tiếp Vòng 3 (`+5.3`)** | **`503`** | `AUTH_BUSY` từ Backend đi qua Gatekeeper nguyên vẹn (kèm `Retry-After`, `0` edge retry) | `backend_reqs / k6_reqs <= 1.0`, `dropped_iterations == 0` |

> **Lưu ý đối chiếu mã nguồn ([compose.yaml](../../compose.yaml#L33-L92), [gatekeeper/application.yml](../../gatekeeper/src/main/resources/application.yml#L18-L46), [byteme_kaggle_benchmark.ipynb](../../kaggle/script/byteme_kaggle_benchmark.ipynb)):** Notebook Kaggle hiện tại mới dựng kiến trúc Phase 1 (`application.jar` đứng trực tiếp, chưa có `gatekeeper.jar` & `redis-server`); bảng trên dùng cho quy trình 4 build thí nghiệm của TN4.

---

## 2. Diễn biến 4 Vòng Thí nghiệm (`Chạy → Chẩn đoán → Cải tiến → Chạy lại`)

### Vòng 0 — `Base` (Không có Gatekeeper, Backend lộ thẳng ra ngoài)
- **Hiện trạng:** Chỉ có 1 container/tiến trình `backend` nhận toàn bộ request trực tiếp và giữ cả `private.pem` lẫn `DB_PASSWORD`.
- **Kết quả chạy TN4 & Chẩn đoán:** Có thể truy cập thẳng bề mặt Backend; token rác, payload khổng lồ và spam search đánh thẳng vào Tomcat/MySQL khiến Backend vỡ tải sinh **`500` (`BACKEND_EXPOSED_OVERLOAD`)** và `p99` vượt `10s`.
- **Quyết định cải tiến:** Đưa lớp cổng riêng ra trước và cô lập mạng lõi ⇒ áp dụng **Mục `5.1` (Tách Container `byteme-gatekeeper` & `internal-net`)**.

### Vòng 1 — Cải tiến `5.1` (Tách `byteme-gatekeeper` Proxy Pass-Through & `internal-net`)
- **Cải tiến áp dụng:** Dựng 4 container trong [compose.yaml](../../compose.yaml#L33-L92): chỉ `byteme-gatekeeper` (Netty WebFlux) mở host `:8080` và chỉ mount `public.pem:ro` (**`0` `private.pem`, `0` `DB_*`**), đẩy `byteme-backend`, `mysql`, `redis` vào `internal-net: internal: true` (chưa bật 5 filter biên).
- **Kết quả chạy lại TN4 & Chẩn đoán mới:**
  - **Đã giải quyết:** **`500` giảm về `0`**, bề mặt `mysql`/`redis`/`backend` ẩn khỏi host (`0` port mở).
  - **Vấn đề MỚI lộ ra:** Vì chưa có filter chặn rác ở biên, toàn bộ JWT giả, body `> 1 MB` và spam search vẫn dội qua Netty vào Backend làm Backend trễ `> 5s`, kích hoạt `response-timeout` tại Gatekeeper sinh **`502` / `504` (`GATEWAY_UPSTREAM_SATURATED`)**.
- **Quyết định cải tiến:** Chặn tải độc hại ngay tại tầng WebFlux ⇒ áp dụng **Mục `5.2` (Chuỗi 5 Filter Biên & Chống Bypass)**.

### Vòng 2 — Cải tiến `5.2` (5 `GlobalFilter` Biên `-500 → -100` + `InternalGatewayFilter`)
- **Cải tiến áp dụng:** Kích hoạt chuỗi `HeaderSanitizationFilter` → `RequestBodySizeLimitFilter` → `EdgeRateLimitFilter` → `EdgeJwtVerificationFilter` → `TrustedForwardingFilter` cùng `InternalGatewayFilter` tại Backend (`enforce-internal-auth=true`).
- **Ba cơ chế & đánh đổi cần soi kỹ từ mã nguồn:**
  1. **Buffer body trong Heap ([RequestBodySizeLimitFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/RequestBodySizeLimitFilter.java#L52-L89)):** Chặn `413` cho cả `chunked` nhưng các request `POST`/`PUT` hợp lệ (`~700 KB`) bị copy qua `ByteArrayOutputStream` trên Heap Gatekeeper → phải theo dõi `jvm.gc.pause` & RSS Gatekeeper.
  2. **RS256 đồng bộ trên Netty Event Loop ([PublicKeyJwtVerifier](../../gatekeeper/src/main/java/org/example/gatekeeper/security/PublicKeyJwtVerifier.java#L52-L102)):** Lọc `401` với `0` clock skew trước khi chạm Backend, nhưng JWT hợp lệ bị verify RS256 2 lần (tại Gatekeeper và Backend) → phải kiểm tra CPU `%usr` Gatekeeper khi flood `401` không làm nghẽn `GET /api/foods`.
  3. **Strip 6 header + HMAC + `0` edge retry ([HeaderSanitizationFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/HeaderSanitizationFilter.java#L34-L43), [TrustedForwardingFilter](../../gatekeeper/src/main/java/org/example/gatekeeper/filter/TrustedForwardingFilter.java#L31-L52)):** Xóa header giả mạo, ký HMAC mới (`timestamp:method:path:clientIp`), chặn bypass trực tiếp `403`, giữ **`0` edge retry** bảo toàn `POST /api/orders`.
- **Kết quả chạy lại TN4:** **`502` / `504` giảm về `0`**, 100% tải rác trả nhanh **`413` / `429` / `401`** tại biên (**`0` request rác chạm `http.server.requests` của Backend**), mũi dò bypass nhận **`403`**. Chuyển sang **Mục `5.3`** để kiểm chứng toàn hệ trên cấu hình Kaggle CPU thật.

### Vòng 3 — Cải tiến `5.3` (Đồng bộ 4 Tiến trình & Đo Kiểm soát trên Kaggle 4 vCPU / 30 GB RAM)
- **Cải tiến áp dụng:** Đóng gói đủ 4 file (`application.jar`, `gatekeeper.jar :8080`, `schema.sql`, `seed.sql`) + `redis-server :6379` + `mysql :3306` chạy song song cùng `k6` (tổng 5 tiến trình trên cùng 4 vCPU, `enforce-internal-auth=true`, gọi thẳng `:8081` trả `403`).
- **Kết quả chạy lại TN4 & Kỷ luật phép đo:** **`dropped_iterations == 0`** (tránh *Coordinated Omission* khi 5 tiến trình tranh 4 vCPU), `%iowait < 10%`, `0` swap/OOM; Gatekeeper pass-through **`503`** nguyên vẹn (`0` edge retry, `backend_reqs / k6_reqs <= 1.0`), toàn luồng đạt **`p95 < 500ms`, `p99 < 1.200ms`** vượt xa Baseline Phase 1 (`8,56s` / `10,02s`), tồn kho lệch `== 0`.

---

## 3. Bảng Tóm tắt Tiến hóa qua 4 Vòng (`Base | +5.1 | +5.2 | +5.3`)

| Tín hiệu quan sát | Vòng 0: `Base` | Vòng 1: `+5.1` (`Gatekeeper` + `internal-net`) | Vòng 2: `+5.2` (+ 5 Filter Biên) | Vòng 3: `+5.3` (+ Kaggle Parity 4 vCPU) |
| :--- | :---: | :---: | :---: | :---: |
| **Cô lập bí mật & mạng lõi** | Lộ trực tiếp (`1` JVM) | Kín host (`0` `private.pem`/`DB_*`) | Kín + **`403`** chặn bypass `:8081` | Kín + **`403`** bypass trên Kaggle |
| **Vỡ tải Backend lộ ngoài — `500`** (`BACKEND_EXPOSED_OVERLOAD`) | **`> 0`** *(lộ lỗi)* | **`0`** | **`0`** | **`0`** |
| **Nghẽn proxy biên — `502` / `504`** (`GATEWAY_UPSTREAM_SATURATED`) | Không áp dụng | **`> 0`** *(lộ lỗi chưa lọc rác)* | **`0`** *(đã xử lý)* | **`0`** |
| **Cắt rác tại biên — `413` / `429` / `401`** (`0` chạm Backend) | Chạm thẳng Backend | Chạm thẳng Backend | **`100%` cắt tại biên** (`0` Backend) | **`100%` cắt tại biên** (`0` Backend) |
| **Pass-through `503` & `0` edge retry** (`backend_reqs / k6_reqs <= 1.0`) | Không có Gatekeeper | Pass-through | `0` edge retry + `X-Correlation-Id` | **`0` edge retry**, giữ nguyên `Retry-After` |
| **SLO toàn hệ (`4 vCPU`) & Hợp lệ phép đo** | `p95=8,56s`, `p99=10,02s` | Đo `Δp95`/`Δp99` Netty hop | Theo dõi Heap GC & RS256 CPU | **`dropped_iterations=0`**, `p95<500ms`, `p99<1.200ms` |
| **Kết luận chẩn đoán chuyển vòng** | Cần tách cổng biên ⇒ **`+5.1`** | Cần filter cắt rác biên ⇒ **`+5.2`** | Cần đo đồng vị Kaggle ⇒ **`+5.3`** | **Hoàn tất Phase 2**, đối chiếu Baseline Phase 1 |
