# Mô tả Kịch bản Thí nghiệm TN2 — Quy trình Lặp 3 Vòng (`Base → 3.1 → 3.2`)

> [← Quay lại README chính](../../README.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Ghi chú Thí nghiệm](./note.md) | [Quy ước mã lỗi `exception.md`](./exception.md) | [Changelog TV2](../logs/tv2/changelog.md)

**Bản chất thí nghiệm:** TN2 thực hiện **quy trình lặp 3 vòng** trên **cùng 1 bộ kịch bản, cùng dữ liệu đầu vào và cùng tập 10 endpoint bị tác động** bởi mục `3.1`–`3.2`: chạy test → đọc tín hiệu HTTP, Redis & MySQL → chẩn đoán → áp dụng đúng 1 mục cải tiến → chạy lại để xem tín hiệu của vòng trước có giảm không.

> **Trạng thái:** **đã đo** 3 vòng `full` trên Kaggle (`2026-12-16`, `18` JSON trong `phase2-benchmark/results/tn2/`). Kết quả và phân tích ở [nghiemthu.md](../../phase2-benchmark/results/tn2/nghiemthu.md). Các nhận định ở Mục 2 là giả thuyết ban đầu; Mục 3 đặt giả thuyết cạnh số đo thật, kể cả chỗ không khớp.

```mermaid
flowchart LR
    V0["Vòng 0: base\n(Phase 1: đọc thẳng MySQL qua FoodService, có @Transactional)"] -->|"Quan sát: Com_select, p95/p99,\nhikaricp.connections.pending"| V1["Vòng 1: v1_cache (+3.1)\n(Cache-Aside + AFTER_COMMIT,\nđường đọc vẫn trong @Transactional)"]
    V1 -->|"Quan sát: hit ratio, Com_commit của đường đọc,\nhikaricp.connections.pending"| V2["Vòng 2: v2_cqrs (+3.2)\n(MenuQueryService không @Transactional)"]
    V2 --> DONE["So sánh 3 vòng,\nghi cả điều không như dự kiến"]
```

---

## 1. Bộ Kịch bản TN2 Cố định (Dùng chung cho cả 3 Vòng)

### 1.1. Toàn bộ 10/10 Endpoint bị ảnh hưởng bởi `3.1` → `3.2`

| # | Endpoint | Role | Cơ chế `3.1`–`3.2` tác động |
| :-: | :--- | :---: | :--- |
| 1 | `GET /api/foods` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L27-L30)) | `PUBLIC` | Cache `meta:v{ver}:all` (`60s+jitter`) + `stock:all` (`3s`), Query Side `findAllActive` + `findActiveStock` |
| 2 | `GET /api/foods?categoryId={id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L27-L30)) | `PUBLIC` | Cache `meta:v{ver}:cat:{id}` + đọc `stock:all` (không ghi đè), Query Side `findActiveByCategory` |
| 3 | `GET /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L32-L35)) | `PUBLIC` | Cache `meta:v{ver}:detail:{id}` + `stock:{id}` (`3s`), Query Side `getFoodById` |
| 4 | `GET /api/foods/search?q=...&categoryId=...` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L37-L42)) | `PUBLIC` | Giữ ở `FoodService` (`@Transactional(readOnly=true)`), cố ý không cache (`LIKE`), đối chứng ranh giới CQRS |
| 5 | `POST /api/foods` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L44-L47)) | `ADMIN` | Phát `MenuChangedEvent` (`INCR meta:version`) + `StockChangedEvent` (`AFTER_COMMIT`) |
| 6 | `PUT /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L49-L52)) | `ADMIN` | Luôn phát `MenuChangedEvent`; chỉ phát `StockChangedEvent` khi đổi `stockQuantity` (thử nhánh rollback trùng tên) |
| 7 | `DELETE /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L54-L61)) | `ADMIN` | Ngừng bán `INACTIVE` (`204`), phát `MenuChangedEvent` + `StockChangedEvent` |
| 8 | `POST /api/orders` ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L33-L42)) | `CUSTOMER` | Trừ kho trực tiếp MySQL (không đọc từ cache) & phát `StockChangedEvent` (giữ nguyên `meta:version`) |
| 9 | `DELETE /api/orders/{orderId}` ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L57-L61)) | `CUSTOMER` | Hoàn kho khi hủy đơn & phát `StockChangedEvent` |
| 10 | `PUT /api/orders/{orderId}/status` (`CANCELLED`) ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L69-L75)) | `EMPLOYEE` | Hoàn kho khi nhân viên chuyển `CANCELLED` & phát `StockChangedEvent` |

Endpoint phụ trợ (không thuộc `3.1`–`3.2` nhưng cần để tạo đơn): `POST /api/cart/items`.

### 1.2. Dữ liệu Khởi đầu, Áp lực Tải & 1 Luồng Thống nhất

- **Dữ liệu khởi đầu trước mỗi vòng:** Reset DB sạch từ [schema.sql](../../src/main/resources/db/schema.sql) + **[tn2-seed.sql](../../phase2-benchmark/seeds/tn2-seed.sql)** (tách riêng, không dùng `seed.sql` demo), làm sạch Redis. Seed gồm `1` ADMIN, `2` EMPLOYEE, **`320` CUSTOMER** (mỗi người dùng ảo một tài khoản riêng ở đỉnh `320` VU) và `28` món thuộc `4` danh mục. Món nóng `[1, 2, 3]` có tồn kho `200000` để không hết hàng giữa vòng; món `4` dành riêng cho thao tác ADMIN.
- **Áp lực tải & Điểm vào:** Gọi trực tiếp Backend `http://127.0.0.1:8080` (`0` HTTP retry từ client). `ramping-vus` `30 → 120 → 320 VUs` trong `3` phút (`45s → 120`, `60s → 320`, giữ `75s`), có thời gian nghỉ giữa các lượt như TN1. Không đặt `thresholds`; kiểm tra `dropped_iterations == 0` và theo dõi `%iowait`.
- **Timeout:** dùng mức mặc định cho cả 3 vòng. Nếu phải đổi vì kết quả không đủ dữ liệu phân tích thì **áp dụng cùng một giá trị cho cả 3 vòng và chạy lại toàn bộ**, không đổi riêng một vòng.
- **1 luồng hành vi cho mọi VU** (mỗi VU đi hết một chu kỳ `1000` ô, xác định theo `VU` và số lượt nên giống nhau giữa các vòng):
  1. **Đọc thực đơn (khoảng `75%` lượt):** luân phiên `GET /api/foods`, `GET /api/foods?categoryId=1..4`, `GET /api/foods/{1,2,3}`. Gọi chung một định nghĩa `menu_read` để `p95`/`p99`/`p99.9` là độ trễ gộp của đường đọc (không dùng `avg`).
  2. **Tìm kiếm đối chứng (`10%` lượt):** `GET /api/foods/search?q=<từ khóa>&categoryId=<id>`, đi thẳng DB ở cả 3 vòng.
  3. **Đặt đơn (`15%` lượt):** `POST /api/cart/items` (1–2 món nóng) → `POST /api/orders`, sau đó tùy nhánh: khách hủy (`DELETE /api/orders/{id}`), nhân viên hủy (`PUT /api/orders/{id}/status` `CANCELLED`) hoặc để nguyên. Mỗi đơn thành công bắn `StockChangedEvent`.
  4. **Quản trị món (mặc định `0,1%` lượt, tham số `ADMIN_SLOTS`):** một chu kỳ gồm tạo món phụ (`POST /api/foods`), sửa món `4` cố ý trùng tên món `1` (phải bị từ chối `409 FOOD_NAME_CONFLICT` và rollback), sửa món phụ vừa tạo, rồi ngừng bán món phụ (`DELETE`).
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

Các vòng được dựng bằng `git worktree` từ `be5eb8a` (Phase 1), mỗi vòng một file JAR (xem bước 4 trong [phase2-benchmark-playbook](../../.agents/skills/phase2-benchmark-playbook/SKILL.md)). Mọi nhận định về kết quả dưới đây là **giả thuyết viết trước khi đo**; số đo thật ở Mục 3.

### Vòng 0 — `base` (Phase 1: đọc thẳng MySQL, nằm trong `FoodService`)
- **Hiện trạng:** `GET /api/foods`, `?categoryId=`, `/{id}` đi qua `FoodService` (`@Transactional(readOnly=true)`), không có Redis Cache-Aside. Cộng ánh xạ lỗi theo `exception.md` và mở `/actuator/metrics`, **không đổi `service/` và `repository/`**.
- **Tín hiệu cần đọc:** `Com_select`, `menu_read p95/p99/p99.9`, `hikaricp.connections.active/pending`, số `503 DB_POOL_EXHAUSTED`/`DB_QUERY_TIMEOUT` nếu có.
- **Giả thuyết:** mọi lượt xem thực đơn đều chạy truy vấn và mượn một kết nối DB, nên `Com_select` và `hikaricp.connections.pending` tăng theo tải. Nếu timeout mặc định đủ dài thì có thể **không** xuất hiện `503` mà chỉ thấy chậm; khi đó bằng chứng là độ trễ đuôi và `pending`.

### Vòng 1 — `v1_cache` (+3.1: Cache-Aside với Redis + `MenuItemView` / `Stock` + `AFTER_COMMIT`)
- **Cải tiến áp dụng:** Cache-Aside đọc `MenuItemView` (`60s + jitter 10s`) và `Stock` (`3s`), xóa qua `@TransactionalEventListener(phase = AFTER_COMMIT)` trong [MenuCacheInvalidationListener](../../src/main/java/org/example/platform/cache/MenuCacheInvalidationListener.java). Đường đọc **vẫn nằm trong `@Transactional(readOnly=true)`**, để tách riêng tác dụng của cache khỏi tác dụng của CQRS.
- **Hai điểm tinh vi trong [MenuQueryService](../../src/main/java/org/example/service/MenuQueryService.java):**
  1. Đọc `currentMetaVersion()` **trước** khi truy vấn DB, và chỉ ghi `stock:all` khi `categoryId == null`, để request chậm không cất dữ liệu cũ vào key của version mới và danh sách theo danh mục không ghi đè bản đồ tồn kho thiếu món.
  2. `AFTER_COMMIT` giúp giao dịch rollback (ví dụ `PUT` trùng tên) không làm đổi cache. Ngược lại mỗi đơn thành công xóa `stock:all` (`TTL 3s`) nên `stock_all` có thể trượt nhiều (mini-stampede), khác với `meta_list`.
- **Tín hiệu cần đọc:** hit ratio theo `byteme.menu.cache{kind,result}` (tách `meta_list`, `meta_detail`, `stock_all`, `stock_one`), `Com_select`, **`Com_commit`** (mỗi lượt đọc còn nằm trong giao dịch có thể vẫn tạo một `COMMIT`), `hikaricp.connections.pending`.
- **Giả thuyết:** `Com_select` giảm mạnh nhờ trúng cache, nhưng vì đường đọc còn `@Transactional` nên mỗi lượt đọc vẫn mượn kết nối và `Com_commit` vẫn tăng theo số lượt đọc. Chưa chắc nó đủ để gây `503`.

### Vòng 2 — `v2_cqrs` (+3.2: Logical CQRS)
- **Cải tiến áp dụng:** `GET /api/foods` và `GET /api/foods/{id}` đi qua `MenuQueryService` (**không `@Transactional`**) gọi cổng `MenuCachePort` (đạt `ArchitectureTest`); tách `findAllActive()`, `findActiveByCategory(categoryId)` và `findActiveStock()`; giữ `GET /api/foods/search` ở `FoodService` làm đối chứng.
- **Tín hiệu cần đọc:** `Com_commit` của đường đọc, `hikaricp.connections.active/pending`, `menu_read p95/p99/p99.9`, hit ratio, kết quả pha tắt Redis.
- **Giả thuyết:** khi cache trúng thì không mượn kết nối, nên `Com_commit` do đường đọc gần như về `0` và `pending` thấp hơn vòng 1. Khi tắt Redis, đường đọc fallback về MySQL và vẫn trả `200`.
- **Đánh đổi cần theo dõi:** `jvm.gc.pause` (do nhiều lệnh Redis và chuyển JSON) và `menu_search p99` (quét `LIKE '%...%'` thẳng MySQL).

### Việc kiểm tra ngoài tải
- **Kiểm tra đọc ngay sau khi ghi:** sau lượt chạy chính, runner cập nhật giá món `4` rồi đọc lại ngay `5` lần và ghi số lần đọc ra giá cũ (`read_after_write_probe`). Chỉ là số liệu thô, không có PASS/FAIL tự động.
- **Kiểm tra SQL sống** (số liệu thô): tồn kho âm, bảo toàn tồn kho món `[1,2,3]`, số đơn trong DB so với số `201` của k6, tên món `4` không bị đổi bởi lần sửa bị từ chối, và vòng đời đơn.

---

## 3. Bảng Tóm tắt Tiến hóa qua 3 Vòng (`Base | +3.1 | +3.2`) — giả thuyết và số đo thật

Số đo của lượt `full` (`320` VU, `3` phút). Chi tiết ở [nghiemthu.md](../../phase2-benchmark/results/tn2/nghiemthu.md).

| Tín hiệu quan sát | Giả thuyết ban đầu | `base` | `v1_cache` | `v2_cqrs` | Khớp giả thuyết? |
| :--- | :--- | :---: | :---: | :---: | :---: |
| **`menu_read` `p95` / `p99` (ms)** | Giảm dần, `v2` thấp nhất | `870 / 1,227` | `1,347 / 1,571` | `1,830 / 2,475` | **Không** |
| **`Com_select` / request** | Giảm mạnh khi có cache | `2.42` | `1.93` | `2.05` | Một phần (`-15–20%`) |
| **`Com_commit` / request** | `v2` giảm rõ | `0.91` | `1.00` | `0.60` | **Có** |
| **Lần mượn kết nối Hikari / request** | `v2` thấp hơn | `1.00` | `1.00` | `0.81` | **Có** |
| **`hikaricp.connections.pending` (đỉnh)** | `v2` thấp hơn | `190` | `190` | `190` | **Không** (cả 3 kịch trần) |
| **`503 DB_POOL_EXHAUSTED` / `DB_QUERY_TIMEOUT`** | `v2` bằng `0` | `0` | `0` | `0` | Có (không vòng nào có) |
| **Hit ratio `meta_list` / `meta_detail`** | Cao | không có | `96.9% / 97.1%` | `85.4% / 86.4%` | Có ở `v1`, không ở `v2` |
| **Hit ratio `stock_all` / `stock_one`** | Thấp hơn `meta` | không có | `59.9% / 44.6%` | `51.7% / 38.0%` | **Có**, và là nguyên nhân chính |
| **Pha tắt Redis** | `200` | không áp dụng | `0` lỗi đọc, `p95 12.9 ms` | `0` lỗi đọc, `p95 18.9 ms` | **Có** |
| **`read_after_write_probe` (đọc ra giá cũ)** | `0` | `0/5` | `0/5` | `0/5` | **Có** |

Điều không dự đoán trước: ở tải bão hòa, cache không làm giảm độ trễ và `v2_cqrs` còn chậm nhất. Nguyên nhân chính là `stock` bị xóa sau mỗi đơn hàng nên phần lớn lần xem thực đơn vẫn xuống DB, trong khi hồ kết nối và luồng Tomcat đã kịch trần ở cả 3 vòng. Giải thích đầy đủ và các giả thuyết chưa kiểm chứng ở Mục 3 của báo cáo nghiệm thu.
