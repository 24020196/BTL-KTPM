# Mô tả Kịch bản Thí nghiệm TN2 — Quy trình Lặp 3 Vòng (`Base → 3.1 → 3.2`)

> [← Quay lại README chính](../../README.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Ghi chú Thí nghiệm](./note.md) | [Quy ước mã lỗi `exception.md`](./exception.md) | [Changelog TV2](../logs/tv2/changelog.md)

**Bản chất thí nghiệm:** TN2 thực hiện **quy trình lặp 3 vòng** trên **cùng 1 bộ kịch bản, cùng dữ liệu đầu vào và cùng tập 9 endpoint chịu tác động trực tiếp** bởi mục `3.1`–`3.2` (cộng `POST /api/cart/items` phụ trợ; loại bỏ `GET /api/foods/search` vì không thay đổi qua 3 vòng): chạy test → đọc tín hiệu HTTP, Redis & MySQL → chẩn đoán → áp dụng đúng 1 mục cải tiến → chạy lại để xem tín hiệu của vòng trước có giảm không.

> **Trạng thái:** **Đã đo & nghiệm thu xong Giai đoạn B** cho kịch bản **Nhóm 2** (`200` món, `97.9%` đọc / `2.0%` đặt đơn rải `199` món / `0.1%` admin, bỏ `menu_search`, dựng `tn2/v0-base` từ `tn1/v2-order` có sẵn khóa TV1) trên Kaggle CPU (`4 vCPU`, `3` vòng `full`, `18/18` JSON, `dropped_iterations = 0`, **`PASS 6/6` tiêu chí `V2`**, `2026-12-16`). Chi tiết tại [nghiemthu.md](../../phase2-benchmark/results/tn2/nghiemthu.md) và [Changelog TV1](../logs/tv1/changelog.md).

```mermaid
flowchart LR
    V0["Vòng 0: base\n(Có sẵn khóa TV1, đọc thẳng MySQL\nqua FoodService có @Transactional)"] -->|"Quan sát: Com_select, p95/p99,\nhikaricp.connections.pending"| V1["Vòng 1: v1_cache (+3.1)\n(Cache-Aside + AFTER_COMMIT,\nđường đọc vẫn trong @Transactional)"]
    V1 -->|"Quan sát: hit ratio, Com_commit của đường đọc,\nhikaricp.connections.pending"| V2["Vòng 2: v2_cqrs (+3.2)\n(MenuQueryService không @Transactional)"]
    V2 --> DONE["So sánh 3 vòng (v0 < v1 < v2)"]
```

---

## 1. Bộ Kịch bản TN2 Cố định (Dùng chung cho cả 3 Vòng)

### 1.1. Toàn bộ 9/9 Endpoint bị ảnh hưởng bởi `3.1` → `3.2` (Bỏ `menu_search`)

| # | Endpoint | Role | Cơ chế `3.1`–`3.2` tác động |
| :-: | :--- | :---: | :--- |
| 1 | `GET /api/foods` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L27-L30)) | `PUBLIC` | Cache `meta:v{ver}:all` (`60s+jitter`) + `stock:all` (`3s`), Query Side `findAllActive` + `findActiveStock` |
| 2 | `GET /api/foods?categoryId={id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L27-L30)) | `PUBLIC` | Cache `meta:v{ver}:cat:{id}` + đọc `stock:all` (không ghi đè), Query Side `findActiveByCategory` |
| 3 | `GET /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L32-L35)) | `PUBLIC` | Cache `meta:v{ver}:detail:{id}` + `stock:{id}` (`3s`), Query Side `getFoodById` |
| 4 | `POST /api/foods` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L44-L47)) | `ADMIN` | Phát `MenuChangedEvent` (`INCR meta:version`) + `StockChangedEvent` (`AFTER_COMMIT`) |
| 5 | `PUT /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L49-L52)) | `ADMIN` | Luôn phát `MenuChangedEvent`; chỉ phát `StockChangedEvent` khi đổi `stockQuantity` (thử nhánh rollback trùng tên) |
| 6 | `DELETE /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L54-L61)) | `ADMIN` | Ngừng bán `INACTIVE` (`204`), phát `MenuChangedEvent` + `StockChangedEvent` |
| 7 | `POST /api/orders` ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L33-L42)) | `CUSTOMER` | Trừ kho trực tiếp MySQL (không đọc từ cache) & phát `StockChangedEvent` (giữ nguyên `meta:version`) |
| 8 | `DELETE /api/orders/{orderId}` ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L57-L61)) | `CUSTOMER` | Hoàn kho khi hủy đơn & phát `StockChangedEvent` |
| 9 | `PUT /api/orders/{orderId}/status` (`CANCELLED`) ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L69-L75)) | `EMPLOYEE` | Hoàn kho khi nhân viên chuyển `CANCELLED` & phát `StockChangedEvent` |

Endpoint phụ trợ (không thuộc `3.1`–`3.2` nhưng cần để tạo đơn): `POST /api/cart/items` (`8` nhóm metric trong `k6_tn2.js`). Riêng `GET /api/foods/search` được loại khỏi tải TN2 vì không được cải tiến trong 3 vòng (`FoodService`, không cache) — loại bỏ để tránh `10%` truy vấn `LIKE` thẳng DB gây nhiễu phép đo `v1_cache ↔ v2_cqrs`.

### 1.2. Dữ liệu Khởi đầu, Áp lực Tải & 1 Luồng Thống nhất

- **Dữ liệu khởi đầu trước mỗi vòng:** Reset DB sạch từ [schema.sql](../../src/main/resources/db/schema.sql) + **[tn2-seed.sql](../../phase2-benchmark/seeds/tn2-seed.sql)** (tách riêng, không dùng `seed.sql` demo), làm sạch Redis. Seed gồm `1` ADMIN, `2` EMPLOYEE, **`320` CUSTOMER** (mỗi người dùng ảo một tài khoản riêng ở đỉnh `320` VU) và **`200` món** thuộc `4` danh mục (`50` món/danh mục). Món `[1, 2, 3]` (dùng cho `menu_detail`) có tồn kho `200000`; món `4` (`100000`) dành riêng cho thao tác ADMIN; các món `5..200` có tồn kho `50000` để đặt đơn rải đều không hết hàng giữa vòng.
- **Áp lực tải & Điểm vào:** Gọi trực tiếp Backend `http://127.0.0.1:8080` (`0` HTTP retry từ client). `ramping-vus` `30 → 120 → 320 VUs` trong `3` phút (`45s → 120`, `60s → 320`, giữ `75s`), có thời gian nghỉ giữa các lượt như TN1. Không đặt `thresholds`; kiểm tra `dropped_iterations == 0` và theo dõi `%iowait`.
- **Timeout:** dùng mức mặc định cho cả 3 vòng. Nếu phải đổi vì kết quả không đủ dữ liệu phân tích thì **áp dụng cùng một giá trị cho cả 3 vòng và chạy lại toàn bộ**, không đổi riêng một vòng.
- **1 luồng hành vi cho mọi VU** (mỗi VU đi hết một chu kỳ `1000` ô, xác định theo `VU` và số lượt nên giống nhau giữa các vòng):
  1. **Đọc thực đơn (`97,9%` lượt, `979` ô):** luân phiên `GET /api/foods`, `GET /api/foods?categoryId=1..4`, `GET /api/foods/{1,2,3}`. Gọi chung một định nghĩa `menu_read` để `p95`/`p99`/`p99.9` là độ trễ gộp của đường đọc (không dùng `avg`).
  2. **Đặt đơn (`2,0%` lượt, tham số `ORDER_SLOTS=20`):** `POST /api/cart/items` (`1–2` món khác nhau rải đều trên toàn bộ **`199` món đặt được `[1..3, 5..200]`**) → `POST /api/orders`, sau đó tùy nhánh: khách hủy (`DELETE /api/orders/{id}`), nhân viên hủy (`PUT /api/orders/{id}/status` `CANCELLED`) hoặc để nguyên. Mỗi đơn thành công bắn `StockChangedEvent`.
  3. **Quản trị món (`0,1%` lượt ở `full`, tham số `ADMIN_SLOTS=1`):** một chu kỳ gồm tạo món phụ (`TN2 mon phu ${PROFILE}-${vu}-${iter}` để pha Redis không trùng tên với vòng chính), sửa món `4` cố ý trùng tên món `1` (phải bị từ chối `409 FOOD_NAME_CONFLICT` và rollback), sửa món phụ vừa tạo, rồi ngừng bán món phụ (`DELETE`).
- **Vì sao admin chỉ `0,1%` thay vì `5%`:** mỗi lần ADMIN tạo/sửa/ngừng bán món là một `MenuChangedEvent` làm **tăng version**, khiến toàn bộ key thông tin món của version cũ không còn ai đọc. Với hàng trăm lượt mỗi giây, `5%` admin nghĩa là version đổi vài chục lần mỗi giây và cache thông tin món gần như không kịp ấm lại. Đó là hệ quả của thiết kế tải, không phải của cache. Thực tế quán hiếm khi sửa món liên tục. Có thể chỉnh bằng `ADMIN_SLOTS` (số ô admin trên `1000`) nếu muốn khảo sát riêng ảnh hưởng của việc sửa món.
- **Pha tắt/bật Redis (chỉ vòng `v1_cache` và `v2_cqrs`):** sau lượt chạy chính, chạy thêm `45s` tải vừa (`50` VU) rồi dừng Redis ở giây `15` và bật lại ở giây `30`. Redis bật lại ở trạng thái **trống** (không lưu đĩa), nên trường hợp "Redis rớt mạng nhưng giữ dữ liệu cũ" **không** được khảo sát ở đây.

### 1.3. Quy ước Mã HTTP (theo [exception.md](./exception.md), RFC 9110)

Backend **không trả `504` hay `502`** (hai mã này chỉ dành cho proxy/gateway, và TN2 gọi thẳng Backend). Các mã dưới đây là mã thật trong code hiện tại:

| Nhóm kết quả | HTTP Code | Mã lỗi (`code`) | Ghi chú |
| :--- | :---: | :--- | :--- |
| **Thành công** | `200` / `201` / `204` | — | `201` tạo đơn/món, `204` ngừng bán món |
| **Từ chối nghiệp vụ hợp lệ** | `400` | `EMPTY_CART` | Giỏ rỗng |
| | `404` | `FOOD_NOT_FOUND` | Món không tồn tại hoặc đã ngừng bán |
| | `409` | `INSUFFICIENT_STOCK`, `FOOD_UNAVAILABLE`, `FOOD_NAME_CONFLICT`, `INVALID_ORDER_TRANSITION` | `FOOD_NAME_CONFLICT` là nhánh cố ý ép rollback khi ADMIN sửa món |
| **Lỗi kỹ thuật DB** | `409` | `DB_DEADLOCK`, `CONCURRENT_UPDATE`, `CONFLICT` | Tranh chấp khóa / ràng buộc |
| | `503` (+ `Retry-After: 1`) | `DB_LOCK_TIMEOUT`, `DB_QUERY_TIMEOUT`, **`DB_POOL_EXHAUSTED`**, `DB_TRANSIENT_FAILURE` | `DB_POOL_EXHAUSTED` là tín hiệu cạn kết nối HikariCP |
| **Lỗi ứng dụng** | `500` | `INTERNAL_ERROR` | Phải bằng `0` |

Redis tắt **không** tạo mã lỗi riêng: đường đọc fallback về MySQL nên kỳ vọng vẫn trả `200`; mọi `5xx` trong pha tắt Redis là tín hiệu fallback chưa đạt.

---

## 2. Diễn biến 3 Vòng Thí nghiệm (`Chạy → Chẩn đoán → Cải tiến → Chạy lại`)

Các vòng được dựng bằng `git worktree` (xem bước 4 trong [phase2-benchmark-playbook](../../.agents/skills/phase2-benchmark-playbook/SKILL.md)), mỗi vòng một file JAR. Mọi nhận định về kết quả dưới đây là **giả thuyết viết trước khi đo**; số đo đợt cũ (`28` món) nằm ở Mục 3.

### Vòng 0 — `base` (Đọc thẳng MySQL qua `FoodService`, đã có khóa TV1 từ `tn1/v2-order`)
- **Hiện trạng:** Dựng từ nhánh `tn1/v2-order` (`e96ea04` — đã có sẵn `PESSIMISTIC_WRITE` + `Lock Ordering` của TV1, ánh xạ lỗi `exception.md` và mở `/actuator/metrics`), `GET /api/foods`, `?categoryId=`, `/{id}` đi qua `FoodService` (`@Transactional(readOnly=true)`), không có Redis Cache-Aside hay Logical CQRS. Mục đích của việc giữ khóa TV1 ở `v0-base` là **cô lập 100% biến số cache và CQRS** (`0` deadlock ở cả 3 vòng).
- **Tín hiệu cần đọc:** `Com_select`, `menu_read p95/p99/p99.9`, `hikaricp.connections.active/pending`, số `503 DB_POOL_EXHAUSTED`/`DB_QUERY_TIMEOUT` nếu có.
- **Giả thuyết:** với `200` món và `97.9%` đọc, mọi lượt xem thực đơn đều chạy truy vấn `50–200` dòng và mượn kết nối DB, nên `Com_select`, `hikaricp.connections.pending` và độ trễ đuôi `menu_read` cao nhất trong 3 vòng.

### Vòng 1 — `v1_cache` (+3.1: Cache-Aside với Redis + `MenuItemView` / `Stock` + `AFTER_COMMIT`)
- **Cải tiến áp dụng:** Cache-Aside đọc `MenuItemView` (`60s + jitter 10s`) và `Stock` (`3s`), xóa qua `@TransactionalEventListener(phase = AFTER_COMMIT)` trong [MenuCacheInvalidationListener](../../src/main/java/org/example/platform/cache/MenuCacheInvalidationListener.java). Đường đọc **vẫn nằm trong `@Transactional(readOnly=true)`**, để tách riêng tác dụng của cache khỏi tác dụng của CQRS.
- **Hai điểm tinh vi trong [MenuQueryService](../../src/main/java/org/example/service/MenuQueryService.java):**
  1. Đọc `currentMetaVersion()` **trước** khi truy vấn DB, và chỉ ghi `stock:all` khi `categoryId == null`, để request chậm không cất dữ liệu cũ vào key của version mới và danh sách theo danh mục không ghi đè bản đồ tồn kho thiếu món.
  2. `AFTER_COMMIT` giúp giao dịch rollback (ví dụ `PUT` trùng tên) không làm đổi cache. Ngược lại mỗi đơn thành công xóa `stock:all` (`TTL 3s`) nên `stock_all` có thể trượt nhiều (mini-stampede), khác với `meta_list`.
- **Tín hiệu cần đọc:** hit ratio theo `byteme.menu.cache{kind,result}` (tách `meta_list`, `meta_detail`, `stock_all`, `stock_one`), `Com_select`, **`Com_commit`** (mỗi lượt đọc còn nằm trong giao dịch có thể vẫn tạo một `COMMIT`), `hikaricp.connections.pending`.
- **Giả thuyết:** `Com_select` giảm mạnh nhờ trúng cache, nhưng vì đường đọc còn `@Transactional` nên mỗi lượt đọc vẫn mượn kết nối và `Com_commit` vẫn tăng theo số lượt đọc. Chưa chắc nó đủ để gây `503`.

### Vòng 2 — `v2_cqrs` (+3.2: Logical CQRS)
- **Cải tiến áp dụng:** `GET /api/foods` và `GET /api/foods/{id}` đi qua `MenuQueryService` (**không `@Transactional`**) gọi cổng `MenuCachePort` (đạt `ArchitectureTest`); tách `findAllActive()`, `findActiveByCategory(categoryId)` và `findActiveStock()`.
- **Tín hiệu cần đọc:** `Com_commit` của đường đọc, `hikaricp.connections.active/pending`, `menu_read p95/p99/p99.9`, hit ratio, kết quả pha tắt Redis.
- **Giả thuyết:** khi cache trúng thì không mượn kết nối và không còn `menu_search` hay tranh chấp khóa ghi 3 món nóng, nên `Com_commit` đường đọc gần như về `0`, `pending` thấp nhất và `menu_read p95/p99` thấp hơn rõ rệt so với `v1_cache` (`v0 < v1 < v2`). Khi tắt Redis, đường đọc fallback về MySQL và vẫn trả `200`.
- **Đánh đổi cần theo dõi:** `jvm.gc.pause` (do nhiều lệnh Redis và tuần tự hóa JSON danh sách `50–200` món).

### Việc kiểm tra ngoài tải
- **Kiểm tra đọc ngay sau khi ghi:** sau lượt chạy chính, runner cập nhật giá món `4` rồi đọc lại ngay `5` lần và ghi số lần đọc ra giá cũ (`read_after_write_probe`). Chỉ là số liệu thô, không có PASS/FAIL tự động.
- **Kiểm tra SQL sống** (số liệu thô): tồn kho âm, bảo toàn tồn kho trên **toàn bộ `199` món đặt được (`id <= 200 AND id <> 4`)**, số đơn trong DB so với số `201` của k6, tên món `4` không bị đổi bởi lần sửa bị từ chối, và vòng đời đơn.

---

## 3. Bảng Tóm tắt Tiến hóa qua 3 Vòng (`Base | +3.1 | +3.2`) — Thực đo Nhóm 2 (`200` món)

Số đo bên dưới là kết quả `full` chính thức của đợt đo **Nhóm 2** (`200` món, `97.9%` đọc / `2.0%` đặt đơn rải `199` món / `0.1%` admin, `v0-base` đã có khóa TV1, `18/18` JSON hợp lệ, `dropped_iterations = 0`). Đợt đo cũ (`28` món, `LOG-TV2-004`) được ghi chú đối chiếu tại Mục 5 của [nghiemthu.md](../../phase2-benchmark/results/tn2/nghiemthu.md).

| Tín hiệu quan sát | Giả thuyết ban đầu | `base` | `v1_cache` | `v2_cqrs` | Khớp giả thuyết? |
| :--- | :--- | :---: | :---: | :---: | :---: |
| **Tổng thông lượng (`http_reqs` \| `req/s`)** | `v2` cao nhất | `63,246` \| `351.4` | `63,171` \| `350.9` | **`66,169` \| `367.6`** | **Có** |
| **`menu_read` `p95` / `p99` (ms)** | `v2` đạt `< 500 / < 1.200` | `494.90 / 714.58` | `529.65 / 730.31` | **`496.88 / 695.82`** | **Có** (`v1` chậm hơn vì `@Transactional`, `v2` đạt ngưỡng) |
| **`server_req_avg_ms`** *(trên Backend)* | `v2` giảm rõ | `23.27 ms` | `25.91 ms` | **`16.01 ms`** (`-31.2%`) | **Có** |
| **`Com_select` / request** | Giảm mạnh khi có cache | `1.662` (`105,107`) | **`0.352`** (`22,263`) | **`0.369`** (`24,430`) | **Có** (`-76.8%` đến `-78.8%`) |
| **`Com_commit` / request** | `v2` giảm về gần `0` | `0.999` (`63,182`) | `0.999` (`63,108`) | **`0.093`** (`6,124`) | **Có** (`-90.3%` khi bỏ `@Transactional`) |
| **`Questions` / request** | `v2` giảm mạnh | `6.696` (`423,484`) | `5.386` (`340,248`) | **`0.871`** (`57,615`) | **Có** (`-86.4%`) |
| **`hikari acquire` / request (`total_s`)** | `v2` không mượn pool khi hit | `0.997` (`390.59s`) | `1.000` (`528.90s`) | **`0.179`** (`12.85s`) | **Có** (`54,349` req không mượn pool, chờ `-97.6%`) |
| **`hikaricp.connections.pending` (đỉnh)** | `v2` thấp nhất | `29` (`40/159` mẫu) | `57` (`41/160` mẫu) | **`0`** (`0/160` mẫu) | **Có** (`0` hàng đợi pool ở `v2`) |
| **`503 DB_POOL_EXHAUSTED` / `DB_QUERY_TIMEOUT`** | `v2` bằng `0` | `0 / 0` | `0 / 0` | **`0 / 0`** | **Có** |
| **Hit ratio `meta_list` / `meta_detail`** | `>= 95%` | `N/A` | `96.79% / 97.16%` | **`95.98% / 96.30%`** | **Có** |
| **Hit ratio `stock_all` / `stock_one`** | Thấp hơn `meta` nhẹ | `N/A` | `89.66% / 99.41%` | **`89.07% / 99.22%`** | **Có** |
| **Pha tắt Redis `15s`** | `200`, `0` lỗi `5xx` | `N/A` | `0` lỗi, `p95 = 14.75 ms` | **`0` lỗi, `p95 = 30.36 ms`** | **Có** |
| **`read_after_write_probe` (đọc giá cũ)** | `0/5` | `0/5` | `0/5` | **`0/5`** | **Có** |

Kết quả Nhóm 2 xác nhận trọn vẹn cả hai giả thuyết thiết kế: (1) giữ `@Transactional(readOnly = true)` quanh Redis Cache-Aside ở `v1_cache` gây nghẽn ngược do vẫn mở giao dịch và giữ kết nối DB lâu hơn (`menu_read p95 = 529.65 ms`, `pending = 57`); (2) tách Logical CQRS ở `v2_cqrs` giải phóng `82.1%` request khỏi pool HikariCP (`Com_commit` giảm `-90.3%`, `pending = 0`, `server_req_avg_ms = 16.01 ms`, `menu_read p95 = 496.88 ms < 500 ms` / `p99 = 695.82 ms < 1.200 ms`, `meta` hit `>= 95.98%`). Chi tiết phân tích và bảng `p95/p99/p99.9` cho `8/8` nhóm endpoint xem tại [nghiemthu.md](../../phase2-benchmark/results/tn2/nghiemthu.md).
