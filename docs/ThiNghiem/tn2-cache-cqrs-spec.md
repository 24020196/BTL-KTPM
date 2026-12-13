# Mô tả Kịch bản Thí nghiệm TN2 — Quy trình Lặp 3 Vòng (`Base → 3.1 → 3.2`)

> [← Quay lại README chính](../../README.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Changelog TV1](../logs/tv1/changelog.md)

**Bản chất thí nghiệm:** TN2 thực hiện **quy trình lặp 3 vòng** trên **cùng 1 bộ kịch bản, cùng dữ liệu đầu vào và cùng tập 10 endpoint bị tác động** bởi mục `3.1`–`3.2`: chạy test → đọc tín hiệu HTTP, Redis & MySQL → chẩn đoán nút thắt → áp dụng đúng 1 mục cải tiến → chạy lại để thấy lỗi đặc trưng của vòng trước giảm về `0` và quan sát đánh đổi kế tiếp.

```mermaid
flowchart LR
    V0["Vòng 0: Base\n(Đọc thẳng MySQL, gộp trong FoodService)"] -->|"Chạy TN2: Com_select cao,\n504 Menu DB Read Timeout"| V1["Vòng 1: +3.1\n(Cache-Aside MenuItemView/Stock + AFTER_COMMIT)"]
    V1 -->|"Chạy lại: 504=0, lộ 503 TX Pool Starvation\nvà mini-stampede trên stock:all"| V2["Vòng 2: +3.2\n(Logical CQRS: MenuQueryService không @Transactional)"]
    V2 -->|"Chạy lại: 503=0, 502=0 khi tắt Redis,\nchỉ còn /search đối chứng đi thẳng DB"| DONE["Chốt kết quả 3.1 → 3.2"]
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

### 1.2. Dữ liệu Khởi đầu, Áp lực Tải & 1 Luồng Thống nhất (Không chia VU theo vai)

- **Dữ liệu khởi đầu trước mỗi vòng:** Reset DB sạch từ [schema.sql](../../src/main/resources/db/schema.sql) + [seed.sql](../../src/main/resources/db/seed.sql), làm sạch Redis; nạp sẵn JWT cho 3 vai trò (`CUSTOMER`, `EMPLOYEE`, `ADMIN`). Dùng `[1, 2, 3]` làm nhóm món nóng cho luồng đọc/đặt đơn, và **món phụ `4`** cho thao tác Admin tạo/sửa/ngừng bán rồi bật lại `ACTIVE` (tránh làm tê liệt đường mua `[1, 2, 3]`).
- **Áp lực tải & Điểm vào:** Gọi trực tiếp Backend `http://localhost:8080` (`0` HTTP retry từ client), chạy 1 kịch bản hỗn hợp duy nhất (`ramping-vus` `30 → 120 → 320 VUs` trong 3 phút trên 4 vCPU, bắt buộc `dropped_iterations == 0` và theo dõi `%iowait`), kèm pha tắt/bật lại Redis ở cuối Vòng 1 & Vòng 2 để kiểm chứng fail-fast fallback.
- **1 luồng hành vi liên hoàn cho mọi VU:**
  1. **Đọc thực đơn hỗn hợp (~70% lượt):** Gọi luân phiên `GET /api/foods`, `GET /api/foods?categoryId=1`, `GET /api/foods/{id}` trên `[1, 2, 3]` để đo `byteme_menu_read_duration` (`p95`/`p99`/`p99.9`), tuyệt đối không dùng `avg`.
  2. **Tìm kiếm đối chứng (~10% lượt):** Gọi `GET /api/foods/search?q=Phở&categoryId=1` đánh thẳng DB để đối chiếu cô lập với luồng đọc có cache.
  3. **Ghi đơn & hủy đơn (~15% lượt):** `POST /api/cart/items` → `POST /api/orders` tranh mua `[1, 2, 3]`, xen kẽ `DELETE /api/orders/{orderId}` (`CUSTOMER`) và `PUT /api/orders/{orderId}/status` chuyển `CANCELLED` (`EMPLOYEE`) nhằm bắn liên tục `StockChangedEvent`.
  4. **Quản trị món (~5% lượt, `ADMIN`):** Tạo món phụ (`POST /api/foods`), sửa giá/mô tả (`PUT /api/foods/4`), gửi 1 lượt `PUT` cố ý trùng tên món `1` để ép rollback (`422 FOOD_NAME_CONFLICT`), và luân phiên `DELETE /api/foods/4` rồi bật lại `ACTIVE` qua `PUT /api/foods/4`.

### 1.3. Quy ước Mã HTTP Tách biệt Hoàn toàn giữa 3 Vòng

| Nhóm kết quả | HTTP Code | Mã lỗi đại diện & Ý nghĩa trong TN2 | Dấu hiệu qua các vòng |
| :--- | :---: | :--- | :--- |
| **Thành công (cả 3 vòng)** | **`200` / `201` / `204`** | `200` (đọc/cập nhật/hủy), `201` (tạo đơn/món), `204` (ngừng bán món `4`) | `menu_read p95 < 500ms`, `p99 < 1.200ms` ở Vòng 2 |
| **Từ chối nghiệp vụ hợp lệ (cả 3 vòng)** | **`400` / `404` / `422`** | `400 VALIDATION_ERROR`; `404 FOOD_NOT_FOUND`/`CATEGORY_NOT_FOUND`; `422 INSUFFICIENT_STOCK`/`FOOD_NAME_CONFLICT` | Nhánh rollback `PUT` trùng tên trả `422` & không đổi cache |
| **Lỗi đặc trưng Vòng 0 (`Base`)** | **`504`** | `MENU_DB_READ_TIMEOUT` (hết thời gian chờ đọc thực đơn khi toàn bộ traffic đọc đánh thẳng MySQL) | Vòng 0 `> 0` → sang **Vòng 1 phải `== 0`** |
| **Lỗi đặc trưng Vòng 1 (`+3.1` chưa CQRS)** | **`503`** | `TX_POOL_STARVATION` (cạn kết nối HikariCP / timeout mượn pool vì đường đọc vẫn giữ `@Transactional(readOnly=true)`) | Vòng 1 `> 0` → sang **Vòng 2 giảm về `0`** trên `menu_read` |
| **Lỗi đối chứng Fallback Vòng 2 (`+3.2`)** | **`502`** | `REDIS_FALLBACK_FAILURE` (lỗi khi Redis bị tắt giữa chừng hoặc mất đồng bộ Query/Command Side) | Vòng 2 phải **`== 0`** (tắt Redis vẫn trả `200` mượt) |

> **Lưu ý đối chiếu mã nguồn ([GlobalErrors.java](../../src/main/java/org/example/common/GlobalErrors.java#L25-L90), [RedisMenuCacheAdapter.java](../../src/main/java/org/example/platform/cache/RedisMenuCacheAdapter.java#L50-L110)):** Mã nguồn hiện tại trả `409` cho `FOOD_NAME_CONFLICT`/`INSUFFICIENT_STOCK` và rơi về `500` nếu timeout DB/HikariCP; adapter Redis nuốt `RuntimeException` để fallback `200` về MySQL. Bảng trên là quy ước **tách mã HTTP cho 3 build thí nghiệm của TN2**.

---

## 2. Diễn biến 3 Vòng Thí nghiệm (`Chạy → Chẩn đoán → Cải tiến → Chạy lại`)

### Vòng 0 — `Base` (Đọc thẳng MySQL, gộp chung trong `FoodService`)
- **Hiện trạng:** Mọi `GET /api/foods`, `?categoryId=`, `/{id}` đều đi qua `FoodService` (`@Transactional(readOnly=true)`), không có Redis Cache-Aside.
- **Kết quả chạy TN2 & Chẩn đoán:** `Com_select` trên `foods` tăng vọt theo tải 320 VU, HikariCP giữ kết nối cho cả request đọc, `menu_read p95`/`p99` vượt ngưỡng nhiều giây và phát sinh **`504` (`MENU_DB_READ_TIMEOUT`)**.
- **Quyết định cải tiến:** Đưa đường đọc nóng ra Redis ⇒ áp dụng **Mục `3.1` (Cache-Aside tách `MenuItemView` & `Stock`)**.

### Vòng 1 — Cải tiến `3.1` (Cache-Aside với Redis + `MenuItemView` / `Stock` + `AFTER_COMMIT`)
- **Cải tiến áp dụng:** Bật Cache-Aside đọc `MenuItemView` (`60s + jitter 10s`) và `Stock` (`3s`), evict qua `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` trong [MenuCacheInvalidationListener](../../src/main/java/org/example/platform/cache/MenuCacheInvalidationListener.java#L24-L32).
- **Hai edge-case tinh vi trong mã nguồn [MenuQueryService](../../src/main/java/org/example/service/MenuQueryService.java#L46-L115):**
  1. **Đọc `currentMetaVersion()` trước khi truy vấn DB & chỉ ghi `stock:all` khi `categoryId == null`:** Nếu đọc DB trước rồi mới đọc `version` trong khi `ADMIN` vừa commit `PUT /api/foods/4` và tăng `version`, luồng đọc sẽ ghi dữ liệu cũ vào key version mới (cache poisoning); ngoài ra `stock:all` phải chứa toàn bộ món đang bán nên `GET /api/foods?categoryId=1` bị cấm ghi đè để tránh `withStock()` thấy thiếu món và dội ngược về MySQL.
  2. **`AFTER_COMMIT` chống bẩn cache khi rollback & mini-stampede trên `stock:all`:** Khi `PUT /api/foods/4` lỗi `422 FOOD_NAME_CONFLICT` rollback, `byteme:menu:meta:version` giữ nguyên. Ngược lại, mỗi `POST /api/orders` thành công lại bắn `StockChangedEvent` xóa `byteme:menu:stock:all` khiến `byteme.menu.cache{kind=stock_all}` miss liên tục (*mini-stampede*), khác hẳn `kind=meta_list` giữ Hit Ratio `>= 95%`.
- **Kết quả chạy lại TN2 & Chẩn đoán mới:**
  - **Đã giải quyết:** **`504` giảm về `0`**, MySQL `Com_select` giảm mạnh nhờ `meta` Hit Ratio `>= 95%`.
  - **Vấn đề MỚI lộ ra:** Khi đường đọc vẫn nằm trong `FoodService` còn `@Transactional(readOnly=true)` (hoặc `menu_search` + `checkout` tranh X-lock `foods`), mỗi request đọc vẫn mở giao dịch và mượn pool DB trước khi vào Redis, làm phát sinh **`503` (`TX_POOL_STARVATION`)** kèm `hikaricp.connections.pending > 0`.
- **Quyết định cải tiến:** Tách hẳn đường đọc không giữ transaction DB ⇒ áp dụng **Mục `3.2` (Logical CQRS)**.

### Vòng 2 — Cải tiến `3.2` (Logical CQRS + Tuân thủ `ArchitectureTest`)
- **Cải tiến áp dụng:** Chuyển `GET /api/foods` và `GET /api/foods/{id}` sang `MenuQueryService` (**không gắn `@Transactional`**) gọi qua interface thuần Java `MenuCachePort` (pass `ArchitectureTest` `5/5`); tách rõ JPQL `findAllActive()`, `findActiveByCategory(categoryId)` (dùng `fk_foods_category`) và projection `findActiveStock()`, giữ `GET /api/foods/search` (`LIKE '%...%'`) tại `FoodService` để đối chứng.
- **Kết quả chạy lại TN2 & Chẩn đoán đánh đổi:**
  - **Đã giải quyết:** **`503` trên `menu_read` giảm về `0`**, warm hit không mượn kết nối HikariCP (`Com_begin`/`Com_commit == 0` với hit), `menu_read` giữ phẳng `p95 < 500ms` & `p99 < 1.200ms` ngay cả khi `checkout` khóa X trên `foods`; khi tắt Redis đột ngột, fail-fast fallback trả **`200` (`502 == 0`)**.
  - **Đánh đổi (Guardrails):** Theo dõi `jvm.gc.pause` (do 3 lệnh Redis + double deserialization `GenericJackson2JsonRedisSerializer`) và `menu_search p99` (vẫn quét bảng `LIKE '%...%'` trực tiếp MySQL trên schema 7 bảng gốc).

---

## 3. Bảng Tóm tắt Tiến hóa qua 3 Vòng (`Base | +3.1 | +3.2`)

| Tín hiệu quan sát | Vòng 0: `Base` | Vòng 1: `+3.1` (Cache-Aside + `AFTER_COMMIT`) | Vòng 2: `+3.2` (+ Logical CQRS) |
| :--- | :---: | :---: | :---: |
| **`menu_read` `p95` / `p99` (10 endpoint)** | Quá ngưỡng (`> 5s`) | Giảm mạnh trên hit | **`< 500ms` / `< 1.200ms`** (cô lập khỏi X-lock) |
| **Hết giờ đọc DB — `504`** (`MENU_DB_READ_TIMEOUT`) | **`> 0`** *(lộ lỗi)* | **`0`** *(đã xử lý)* | **`0`** |
| **Nghẽn pool TX khi đọc — `503`** (`TX_POOL_STARVATION`) | Chưa tách biệt | **`> 0`** *(lộ lỗi còn `@Transactional`)* | **`0` trên `menu_read`** (`0` kết nối DB khi hit) |
| **Fallback khi tắt Redis — `502`** (`REDIS_FALLBACK_FAILURE`) | Không áp dụng | Trả `200`, dễ kéo cạn pool | **`0`** (fail-fast `200` ổn định) |
| **Cache Hit & Nhất quán** (`meta` / `stock_all` / rollback) | `0%` | `meta >= 95%`; lộ *mini-stampede* `stock_all` | `meta >= 95%`, rollback không bẩn cache, `0` lệch kho checkout |
| **Kết luận chẩn đoán chuyển vòng** | Cần Cache-Aside ⇒ **`+3.1`** | Cần tách `MenuQueryService` không TX ⇒ **`+3.2`** | **Hoàn tất**, giám sát GC & `/search` `Seq Scan` |
