# Mô tả Kịch bản Thí nghiệm TN1 — Quy trình Lặp 4 Vòng (`Base → 2.1 → 2.2 → 2.3`)

> [← Quay lại README chính](../../README.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Kế hoạch Phase 2](../phase2-improvements.md) | [Changelog TV1](../logs/tv1/changelog.md)

**Bản chất thí nghiệm:** TN1 thực hiện **quy trình lặp 4 vòng** trên **cùng 1 bộ kịch bản, cùng dữ liệu đầu vào và cùng tập 9 endpoint bị tác động** bởi mục `2.1`–`2.3`: chạy test → đọc tín hiệu HTTP & dữ liệu → chẩn đoán nguyên nhân gốc → áp dụng đúng 1 mục cải tiến → chạy lại để thấy lỗi đặc trưng của vòng trước biến mất về `0` và phát hiện (hoặc xác nhận xử lý xong) vấn đề kế tiếp.

```mermaid
flowchart LR
    V0["Vòng 0: Base\n(Chưa khóa, chưa sort, chưa retry)"] -->|"Chạy TN1: lệch kho,\nhủy/confirm đúp, lỗi 409 tạo giỏ"| V1["Vòng 1: +2.1\n(Pessimistic Locking + User → Cart)"]
    V1 -->|"Chạy lại: 409=0, hết lệch kho,\nlộ 500 Deadlock đa món"| V2["Vòng 2: +2.2\n(Global Lock Ordering)"]
    V2 -->|"Chạy lại: 500=0 Deadlock,\nlộ 504 Lock-Wait Timeout"| V3["Vòng 3: +2.3\n(Single-Layer Azure Retry)"]
    V3 -->|"Chạy lại: 504→0,\nchỉ còn 503 van xả Budget"| DONE["Chốt kết quả 2.1 → 2.3"]
```

---

## 1. Bộ Kịch bản TN1 Cố định (Dùng chung cho cả 4 Vòng)

### 1.1. Toàn bộ 9/9 Endpoint bị ảnh hưởng bởi `2.1` → `2.3`

| # | Endpoint | Role | Cơ chế `2.1`–`2.3` tác động |
| :-: | :--- | :---: | :--- |
| 1 | `POST /api/cart/items` ([CartController](../../src/main/java/org/example/controller/CartController.java#L33-L39)) | `CUSTOMER` | Khóa `User → Cart`, retry `cart.add` |
| 2 | `PUT /api/cart/items/{cartItemId}` ([CartController](../../src/main/java/org/example/controller/CartController.java#L41-L49)) | `CUSTOMER` | Khóa `Cart`, retry `cart.update` |
| 3 | `DELETE /api/cart/items/{cartItemId}` ([CartController](../../src/main/java/org/example/controller/CartController.java#L51-L57)) | `CUSTOMER` | Khóa `Cart`, retry `cart.remove` |
| 4 | `POST /api/orders` ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L33-L42)) | `CUSTOMER` | Khóa `Cart → Food (id ASC)` trước `INSERT order_items`, retry `order.create` |
| 5 | `DELETE /api/orders/{orderId}` ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L57-L61)) | `CUSTOMER` | Khóa `Order → Food (id ASC)`, retry `order.cancel` |
| 6 | `POST /api/orders/{orderId}/confirm` ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L63-L67)) | `EMPLOYEE` | Khóa `Order`, retry `order.confirm` |
| 7 | `PUT /api/orders/{orderId}/status` ([OrderController](../../src/main/java/org/example/controller/OrderController.java#L69-L75)) | `EMPLOYEE` | Khóa `Order` (và `Food id ASC` nếu chuyển `CANCELLED`), retry `order.updateStatus` |
| 8 | `PUT /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L49-L52)) | `ADMIN` | Khóa `Food`, retry `food.update` |
| 9 | `DELETE /api/foods/{id}` ([FoodController](../../src/main/java/org/example/controller/FoodController.java#L54-L61)) | `ADMIN` | Khóa `Food` (ngừng bán `INACTIVE`, trả `204`), retry `food.delete` |

*(Ghi chú: `POST /api/foods` tạo mới chưa có dòng để khóa, còn các endpoint `GET` thuộc phạm vi Cache/CQRS ở Mục 3 nên không nằm trong nhóm ghi tranh chấp `2.1`–`2.3`.)*

### 1.2. Dữ liệu Khởi đầu, Áp lực Tải & 1 Luồng Thống nhất (Không chia VU theo vai)

- **Dữ liệu khởi đầu trước mỗi vòng:** Reset DB sạch từ [schema.sql](../../src/main/resources/db/schema.sql) + [seed.sql](../../src/main/resources/db/seed.sql); thêm pool **50 customer chưa có dòng nào trong bảng `carts`**; chuẩn bị sẵn JWT cho cả 3 vai trò (**50 `CUSTOMER`**, **2 `EMPLOYEE`** `huong.employee`/`nam.employee`, **1 `ADMIN`**). Đặt tồn kho hữu hạn cho **3 món nóng `[1, 2, 3]`** (ví dụ `150` phần/món) và dùng riêng **món phụ `4`** cho thao tác bật/tắt trạng thái bán (`DELETE /api/foods/4` rồi `PUT /api/foods/4` trả về `ACTIVE` với `stockQuantity: null`) để không làm tê liệt đường mua `[1, 2, 3]`.
- **Áp lực tải & Điểm vào:** Gọi trực tiếp Backend `http://localhost:8080` (`0` HTTP retry từ client), chạy 1 kịch bản hỗn hợp duy nhất (`ramping-vus` `10 → 30 → 55 VUs` trong 3 phút trên Kaggle 4 vCPU với cấu hình `innodb_lock_wait_timeout` cố định chuẩn cho cả 4 vòng, bắt buộc `dropped_iterations == 0` và theo dõi `%iowait`). Ngoài ra, chạy thêm **1 lượt tiêm lỗi phụ riêng cho cặp đối chứng `Vòng 2 vs Vòng 3`** (hạ `innodb_lock_wait_timeout = 1–2s`) để ép kích hoạt lock-wait timeout (`504`) và tự phục hồi retry (`+2.3`).
- **1 luồng hành vi liên hoàn cho mọi VU:**
  1. **Tạo giỏ & thêm món đảo chiều (`POST /api/cart/items`):** Vòng đầu ép `55 VUs` dồn về 25 customer đầu chưa có giỏ (gửi song song 2 request cùng customer), các vòng sau trộn đều cả 50 customer; mỗi lượt thêm 2–3 món `[1, 2, 3]` theo chiều thuận (`1→2→3`) hoặc nghịch (`3→2→1`).
  2. **Sửa/xóa giỏ xen kẽ (`PUT` / `DELETE /api/cart/items/{cartItemId}`):** Với xác suất ~20% sau khi thêm giỏ, đổi số lượng hoặc xóa 1 món; khi cần bắn chồng cùng lúc với `POST /api/orders` trên cùng customer để kiểm chứng `lock_deadlocks == 0`, tập trung bắn chồng `PUT`/`DELETE /api/cart/items/{cartItemId}` (chỉ khóa `Cart`), tách khỏi `POST /api/cart/items` cùng `userId`.
  3. **Đặt đơn tranh kho (`POST /api/orders`):** Đặt đơn `DINE_IN` + `CASH` tranh mua `[1, 2, 3]`.
  4. **Tranh chấp trạng thái đơn hàng (`DELETE /api/orders/{orderId}`, `POST .../confirm`, `PUT .../status`):** Khi tạo đơn `201` (`PENDING`), xen kẽ hủy đơn (kể cả bắn song song 2 lệnh `DELETE` trùng `orderId`), hoặc bắn `confirm` cạnh tranh với `cancel` / `PUT .../status` (`CANCELLED`); riêng nhánh `PUT /api/orders/{orderId}/status` chuyển `PROCESSING` chỉ gọi **sau khi `confirm` trả `200`** (`PENDING → CONFIRMED → PROCESSING` theo [OrderService.canMove](../../src/main/java/org/example/service/OrderService.java#L131-L140)).
  5. **Quản trị món ăn (`PUT` / `DELETE /api/foods/{id}`):** Với xác suất ~10% dùng quyền `ADMIN`, sửa mô tả món trong `[1, 2, 3]` với **`stockQuantity: null`** (lấy `X-lock` trên `foods` nhưng không làm lệch tồn kho đối soát) và luân phiên gọi `DELETE /api/foods/4` rồi bật lại `ACTIVE` qua `PUT /api/foods/4` (`stockQuantity: null`) để kiểm chứng tranh chấp khóa `Food`.

### 1.3. Quy ước Mã HTTP Tách biệt Hoàn toàn giữa 4 Vòng

Để nhìn vào báo cáo là khẳng định ngay lỗi của vòng trước đã triệt tiêu hay chưa, TN1 quy ước **mỗi nhóm lỗi kỹ thuật qua 4 vòng mang một mã HTTP duy nhất, không trùng với lỗi nghiệp vụ hợp lệ**:

| Nhóm kết quả | HTTP Code | Mã lỗi đại diện & Ý nghĩa trong TN1 | Dấu hiệu qua các vòng |
| :--- | :---: | :--- | :--- |
| **Thành công (cả 4 vòng)** | **`200` / `201` / `204`** | `200` (cart/cancel/confirm/status/food update), `201` (tạo đơn), `204` (ngừng bán món) | Khớp 100% số dòng ghi trong MySQL |
| **Từ chối nghiệp vụ hợp lệ (cả 4 vòng)** | **`400` / `404` / `422`** | `400 EMPTY_CART`; `404 CART_ITEM_NOT_FOUND`; `422 INSUFFICIENT_STOCK`, `FOOD_UNAVAILABLE`, `INVALID_ORDER_TRANSITION` | Tách hẳn khỏi `409`/`5xx`; `2.3` không được retry nhóm này |
| **Lỗi đặc trưng Vòng 0 (`Base`)** | **`409`** | `CART_DUPLICATE_CONFLICT` (`DataIntegrityViolationException` trùng `uq_carts_user` khi nhiều VU tạo giỏ lần đầu) | Vòng 0 `> 0` → sang **Vòng 1 phải `== 0`** |
| **Lỗi đặc trưng Vòng 1 (`+2.1`)** | **`500`** | `DB_DEADLOCK` (`InnoDB Error 1213` khi các đường ghi khóa chéo nhau chưa có Lock Ordering) | Vòng 1 `> 0` → sang **Vòng 2 phải `== 0`** |
| **Lỗi đặc trưng Vòng 2 (`+2.2`)** | **`504`** | `DB_LOCK_TIMEOUT` (`InnoDB Error 1205` / lock-wait timeout khi chưa có Retry) | Vòng 2 `> 0` → sang **Vòng 3 giảm về `0`** |
| **Van xả đặc trưng Vòng 3 (`+2.3`)** | **`503`** | `CONCURRENT_UPDATE` / `RETRY_BUDGET_EXCEEDED` (kèm `Retry-After` khi hết `maxAttempts=3` hoặc vượt budget `<= 20%`) | Chỉ xuất hiện ở Vòng 3 khi quá tải kéo dài |

> **Lưu ý đối chiếu mã nguồn ([GlobalErrors.java](../../src/main/java/org/example/common/GlobalErrors.java#L25-L90) & [TransientRetryExecutor.java](../../src/main/java/org/example/platform/resilience/TransientRetryExecutor.java#L122-L133)):** Mã nguồn hiện tại đang map cả lỗi nghiệp vụ (`INSUFFICIENT_STOCK`, `INVALID_ORDER_TRANSITION`) lẫn `PessimisticLockingFailureException` (`CONCURRENT_UPDATE`) và `DataIntegrityViolationException` (`CONFLICT`) về `409`, còn `QueryTimeoutException` rơi về `500`; đồng thời `TransientRetryExecutor` ném lại nguyên ngoại lệ gốc `ex` khi cạn `maxAttempts=3` hoặc vượt budget (chưa ném `ServiceUnavailableException`, chưa tách mã `RETRY_BUDGET_EXCEEDED` hay gắn `Retry-After`). Bảng trên là quy ước **tách mã HTTP cho 4 build thí nghiệm của TN1** (đánh giá độ trễ luôn dùng `p95`/`p99`/`p99.9`, không dùng `avg`).

---

## 2. Diễn biến 4 Vòng Thí nghiệm (`Chạy → Chẩn đoán → Cải tiến → Chạy lại`)

### Vòng 0 — `Base` (Chưa khóa, chưa sắp xếp thứ tự khóa, chưa retry)
- **Hiện trạng:** Đường ghi đọc `findById` không khóa, duyệt giỏ chưa sort `foodId`, chưa có tầng retry.
- **Kết quả chạy TN1 & Chẩn đoán:**
  - Bán vượt tồn kho (`stock_quantity < 0` / tổng tồn kho lệch), hủy đúp & chuyển `CANCELLED` song song hoàn kho 2 lần, `confirm` đúp, sửa/xóa giỏ mất cập nhật khi checkout đồng thời, Admin `PUT`/`DELETE /api/foods/{id}` ghi đè trạng thái/tồn kho khi đang đặt đơn.
  - Nhiều VU cùng gọi `POST /api/cart/items` cho customer chưa có giỏ làm phát sinh mã **`409` (`CART_DUPLICATE_CONFLICT`)** do đụng `uq_carts_user` hoặc thất lạc món.
- **Quyết định cải tiến:** Tuần tự hóa toàn bộ đường ghi ⇒ áp dụng **Mục `2.1` (Pessimistic Locking)**.

### Vòng 1 — Cải tiến `2.1` (Thêm Pessimistic Locking — `SELECT ... FOR UPDATE`)
- **Cải tiến áp dụng:** Gắn `PESSIMISTIC_WRITE` cho cả 9 endpoint ghi qua `FoodRepository`, `CartRepository`, `OrderRepository` (kể cả `PUT`/`DELETE /api/foods/{id}`, `PUT`/`DELETE /api/cart/items/{cartItemId}`, `confirm`, `updateStatus`), và trong [CartService.addToCart](../../src/main/java/org/example/service/CartService.java#L37-L44) luôn khóa **`UserRepository.findByIdForUpdate(userId)` trước `cartRepository.findByUserIdForUpdate(userId)`**.
- **Tình huống & Giải thích chuyên sâu: Vì sao khi khách chưa có giỏ bắt buộc phải khóa `User` trước `Cart`?**
  - **Tình huống kích hoạt trong TN1:** 50 customer khởi đầu chưa có dòng nào trong `carts`; ở vòng đầu nhiều VU đồng loạt bắn `POST /api/cart/items` vào cùng `userId`.
  - **Hai lỗi của MySQL 8.4 InnoDB (`REPEATABLE READ`) nếu chỉ khóa `carts` (bỏ qua `UserRepository.findByIdForUpdate`):**
    1. *Gap-Lock Deadlock (`InnoDB Error 1213`):* Khi dòng `carts(user_id = U)` chưa tồn tại ([schema.sql](../../src/main/resources/db/schema.sql#L60-L68)), cả `T1` và `T2` chạy `SELECT ... FROM carts WHERE user_id = U FOR UPDATE` đều nhận kết quả rỗng và được InnoDB cấp **Gap Lock** trên `uq_carts_user`. Hai Gap Lock tương thích nhau nên không chặn nhau; ngay sau đó cả hai chạy `INSERT INTO carts(user_id) VALUES (U)` xin **Insert Intention Lock** trong gap → khóa chéo nhau gây **deadlock tức thì**.
    2. *Stale Snapshot dưới `REPEATABLE READ` & Duplicate Key (`Error 1062` → `409`):* Nếu không có khóa neo ở dòng cha, giao dịch đến sau dễ đọc theo snapshot cũ hoặc đâm vào `CONSTRAINT uq_carts_user UNIQUE (user_id)`, nổ `DataIntegrityViolationException` (`409` — không được retry) hoặc mất lượt thêm món.
  - **Cơ chế khắc phục:** Dòng `users(id = U)` luôn tồn tại sẵn (`PRIMARY KEY`). `UserRepository.findByIdForUpdate(userId)` cấp **Record X-Lock độc quyền**, buộc `T2` chờ `T1` tạo giỏ và `COMMIT` xong rồi mới chạy **locking read** `cartRepository.findByUserIdForUpdate(U)` (đọc trực tiếp bản ghi mới nhất đã commit, vượt qua snapshot cũ của `REPEATABLE READ`) → cộng dồn món an toàn (**0** gap-lock deadlock, **`409 == 0`**).
- **Kết quả chạy lại TN1 & Chẩn đoán mới:**
  - **Đã giải quyết:** **`409` giảm về `0`**, sai lệch tồn kho về `0`, `stock_quantity < 0` bằng `0`, hết hoàn toàn hủy đúp / `confirm` đúp / mất sửa giỏ / admin ghi đè; `Innodb_row_lock_waits > 0`.
  - **Vấn đề MỚI lộ ra:** Khi nhiều VU đặt đơn theo thứ tự đảo chiều (`[1,2,3]` vs `[3,2,1]`) chạy song song với `DELETE /api/orders/{orderId}` và `PUT /api/orders/{orderId}/status` (`CANCELLED`) mà **chưa chuẩn hóa thứ tự khóa**, InnoDB xuất hiện **`lock_deadlocks > 0`** và API bắn ra mã **`500` (`DB_DEADLOCK`)** kèm gai `p99.9`.
- **Quyết định cải tiến:** Triệt tiêu chu trình chờ khóa ⇒ áp dụng **Mục `2.2` (Global Lock Ordering)**.

### Vòng 2 — Cải tiến `2.2` (Thêm Global Lock Ordering)
- **Cải tiến áp dụng:** Chuẩn hóa thứ tự khóa toàn hệ thống **`User → Cart → Order → Food (id tăng dần)`** ở cả [OrderService.create](../../src/main/java/org/example/service/OrderService.java#L60-L75) và luồng hoàn kho hủy đơn (`DELETE /api/orders/{orderId}` lẫn `PUT /api/orders/{orderId}/status` chuyển `CANCELLED` tại [OrderService.moveTo](../../src/main/java/org/example/service/OrderService.java#L145-L155)), đồng thời lấy `X-lock` `foods` trước khi `INSERT order_items`.
- **Kết quả chạy lại TN1 & Chẩn đoán mới:**
  - **Đã giải quyết:** **`500` (`DB_DEADLOCK`) và `lock_deadlocks` giảm từ `> 0` về `0` tuyệt đối** trên toàn bộ 9 endpoint (`409` giữ nguyên `0`). *(Lưu ý biên thiết kế ẩn từ mã nguồn: nếu chạy song song `POST /api/cart/items` (`User X-lock → Cart X-lock`) với `POST /api/orders` (`Cart X-lock → INSERT orders → User S-lock` qua `fk_orders_user` tại [schema.sql](../../src/main/resources/db/schema.sql#L101)) trên **cùng `userId`**, vẫn có thể phát sinh chu trình khóa chéo `User ↔ Cart` trừ khi `OrderService.create` neo `User` trước `Cart` hoặc kịch bản tách `addToCart` và `create` theo từng `userId` khi đo `lock_deadlocks == 0`.)*
  - **Vấn đề MỚI còn tồn tại:** Dưới tranh chấp nặng trên 3 món nóng hoặc ngưỡng chờ khóa InnoDB ngắn (`1–2s`), các request chạm giới hạn chờ khóa bị **rớt ngay ở lần 1** với mã **`504` (`DB_LOCK_TIMEOUT`)**, làm tụt tỷ lệ `200`/`201`/`204`, trong khi client bị cấm retry vì có thể tạo đơn trùng.
- **Quyết định cải tiến:** Phục hồi lỗi khóa tạm thời ngay tại Backend DB ⇒ áp dụng **Mục `2.3` (Single-Layer Azure Retry)**.

### Vòng 3 — Cải tiến `2.3` (Thêm Single-Layer Retry Pattern chuẩn Azure tại Backend DB)
- **Cải tiến áp dụng:** Bọc [TransientRetryExecutor](../../src/main/java/org/example/platform/resilience/TransientRetryExecutor.java#L90-L237) ngoài `@Transactional` cho đủ **9/9 endpoint** (`maxAttempts = 3`, Exponential Backoff `50..500ms` + Full Jitter, Retry Budget `<= 20%`, hủy ngay `400`/`404`/`422`/`409`, giữ `0` HTTP retry ở client).
- **Kết quả chạy lại TN1 & Chẩn đoán đánh đổi:**
  - **Đã giải quyết:** **`504` giảm mạnh về `0`** nhờ tự phục hồi (`byteme.retry.succeeded > 0`), tỷ lệ `200`/`201`/`204` phục hồi mà số đơn/hủy trong DB khớp chính xác (`0` đơn trùng, `backend_reqs / k6_reqs == 1.0`), nhóm nghiệp vụ `400`/`404`/`422` có `0` retry; khi quá tải kéo dài, Retry Budget `<= 20%` chủ động ngắt bằng mã **`503`** (kèm `Retry-After`) thay vì gây Retry Storm.
  - **Đánh đổi (Guardrails):** Theo dõi `tomcat.threads.busy` (chi phí `Thread.sleep` `50..500ms`), `p99`/`p99.9`, `hikaricp.connections.pending`.

---

## 3. Bảng Tóm tắt Tiến hóa qua 4 Vòng (`Base | +2.1 | +2.2 | +2.3`)

| Tín hiệu quan sát | Vòng 0: `Base` | Vòng 1: `+2.1` (Pessimistic Lock) | Vòng 2: `+2.2` (+ Lock Ordering) | Vòng 3: `+2.3` (+ Azure Retry) |
| :--- | :---: | :---: | :---: | :---: |
| **Toàn vẹn dữ liệu 9 endpoint** (lệch kho, âm kho, hủy/`confirm` đúp, mất sửa giỏ, admin ghi đè) | Lỗi / sai dữ liệu | **`0` sai lệch** | **`0` sai lệch** | **`0` sai lệch** |
| **Từ chối nghiệp vụ (`400` / `404` / `422`)** | Có phát sinh | Có, tách riêng `4xx` | Có, tách riêng `4xx` | Có (`0` retry) |
| **Trùng giỏ lần đầu — `409`** (`CART_DUPLICATE_CONFLICT`) | **`> 0`** *(lộ lỗi)* | **`0`** *(đã xử lý nhờ `User → Cart`)* | **`0`** | **`0`** |
| **Deadlock đa món — `500`** (`DB_DEADLOCK` / `lock_deadlocks`) | Có thể có | **`> 0`** *(lộ lỗi mua/hủy chéo)* | **`0`** *(đã xử lý)* | **`0`** |
| **Hết chờ khóa — `504`** (`DB_LOCK_TIMEOUT`) | Chưa tách biệt | Rớt ngay lần 1 nếu timeout | **`> 0`** *(lộ lỗi không retry)* | **`0`** *(tự phục hồi, `0` đơn trùng)* |
| **Van xả quá tải — `503`** (`CONCURRENT_UPDATE` / Budget `<= 20%`) | `0` | `0` | `0` | **`>= 0`** *(chỉ bật khi cạn retry/budget)* |
| **Kết luận chẩn đoán chuyển vòng** | Cần khóa ghi ⇒ **`+2.1`** | Cần thứ tự khóa ⇒ **`+2.2`** | Cần DB retry ⇒ **`+2.3`** | **Hoàn tất**, giám sát `tomcat.threads.busy` |
