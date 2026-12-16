# Báo cáo Thí nghiệm ByteMe (Phase 1 → Phase 2)

> Bản tóm tắt thực nghiệm phục vụ trình bày nhanh. Chi tiết đầy đủ `90` file JSON và phụ lục từng bộ thí nghiệm xem tại [phase2-benchmark/BAO_CAO_THI_NGHIEM.md](./phase2-benchmark/BAO_CAO_THI_NGHIEM.md) ([TN1](./phase2-benchmark/results/tn1/nghiemthu.md) · [TN2](./phase2-benchmark/results/tn2/nghiemthu.md) · [TN3](./phase2-benchmark/results/tn3/nghiemthu.md) · [TN4](./phase2-benchmark/results/tn4/nghiemthu.md)).

---

## Phần 1 — Xuất phát từ Phase 1, Câu hỏi đặt ra & Các bộ Thí nghiệm

### 1.3. Lý do xây dựng bộ thí nghiệm lặp
Thay vì sửa ồ ạt tất cả rồi đo một lần (không biết thành phần nào tạo ra hiệu quả hay gây tác dụng phụ), nhóm xây dựng quy trình **thực nghiệm lặp cô lập**:
- **`1 vòng = 1 JAR` độc lập** trên cùng hạ tầng Kaggle (`4 vCPU / 30 GB RAM`, MySQL `8.4`, Redis `7`).
- Chế độ **`Pure Raw-Metrics`**: tắt `thresholds` trong k6 để vòng lỗi chạy trọn vẹn, giữ **`0` HTTP retry** ở client và Gatekeeper để đối soát 1-1.
- Mọi vòng báo cáo đều đạt hợp lệ tuyệt đối: `k6_returncode = 0`, `dropped_iterations = 0`, `setup_warnings = []`.

### 1.4. Giới thiệu nhanh 4 bộ thí nghiệm (`TN1`–`TN4`)

| Bộ TN | Trục bài toán | Tải đo (3 phút) | Chuỗi vòng trình bày | Phụ lục |
| :---: | :--- | :--- | :--- | :--- |
| **TN1** | Toàn vẹn ghi đồng thời & Retry DB | `0 → 55 VUs` (3 món nóng) | `base → v1_lock → v2_order → v3_retry` | [tn1/nghiemthu.md](./phase2-benchmark/results/tn1/nghiemthu.md) |
| **TN2** | Cache-Aside Redis & Logical CQRS | `30 → 120 → 320 VUs` (`200` món) | `base → v1_cache → v2_cqrs` | [tn2/nghiemthu.md](./phase2-benchmark/results/tn2/nghiemthu.md) |
| **TN3** | Chống bão Auth & bảo vệ đường đọc | `20 → 80 → 200 VUs` (`30%` bão Auth) | `base → v1_bulkhead → v2_ratelimit` | [tn3/nghiemthu.md](./phase2-benchmark/results/tn3/nghiemthu.md) |
| **TN4** | Tách Gatekeeper, lọc rác & Parity `500 VUs` | `50 → 200 → 500 VUs` (`15/15` endpoint) | `base → v1_gateway → v2_filters → v3_parity` + ZAP/BOLA | [tn4/nghiemthu.md](./phase2-benchmark/results/tn4/nghiemthu.md) |

---

## Phần 2 — TN1: Toàn vẹn Ghi Đồng thời & Retry DB

### 2.1. Giả thuyết 1 (`base → v1_lock`): Không khóa dòng ghi sẽ gây bán vượt tồn kho, tạo giỏ trùng và lỗi `500`

**Vòng `base` (chưa có Pessimistic Locking):**

| Vòng | Lệch tồn kho (`stock_diff`) | `409` Trùng giỏ | `500` Internal | `InnoDB` Row Lock Waits | `409 DB_DEADLOCK` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `base` | **`1,504`** | **`29`** | **`13`** | `11,701` | `1,219` |

- **Vì sao chứng minh giả thuyết đúng:** Do `reserveStock` đọc-rồi-ghi không khóa, nhiều giao dịch đồng thời ghi đè tồn kho làm lệch tới **`1,504` phần** (oversell), phát sinh **`29`** lỗi trùng khóa duy nhất giỏ hàng và **`13`** lỗi `500`.

**Vòng `v1_lock` (`+2.1`: Bổ sung Pessimistic Locking `User → Cart → Order → Food`):**

| Vòng | Lệch tồn kho (`stock_diff`) | `409` Trùng giỏ | `500` Internal | `InnoDB` Row Lock Waits | `409 DB_DEADLOCK` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `v1_lock` | **`0`** | **`0`** | **`0`** | `13,152` | **`296`** |

- **Vì sao đã giải quyết được:** `SELECT ... FOR UPDATE` tuần tự hóa thực sự trên dòng nóng (`Row Lock Waits` tăng lên `13,152`), triệt tiêu `100%` lệch kho (`1,504 → 0`), trùng giỏ (`29 → 0`) và `500` (`13 → 0`). Tuy nhiên vẫn còn **`296` deadlock** → mở sang Giả thuyết 2.

---

### 2.2. Giả thuyết 2 (`v1_lock → v2_order`): Khóa từng món không theo thứ tự toàn cục gây deadlock chéo đa món và chặn luồng đơn thực

**Vòng `v1_lock` (chưa sắp thứ tự `foodId`):**

| Vòng | `409 DB_DEADLOCK` | Đơn thành công (`db/k6`) | `order_create` `p95 / p99` |
| :--- | :---: | :---: | :---: |
| `v1_lock` | **`296`** | `312` | `270.9 / 398.0 ms` |

- **Vì sao chứng minh giả thuyết đúng:** Giao dịch đặt đơn và hủy đơn khóa nhiều món theo thứ tự khác nhau tạo vòng khóa chéo, khiến **`296`** yêu cầu chết giữa chừng và chỉ hoàn tất được **`312`** đơn.

**Vòng `v2_order` (`+2.2`: Global Lock Ordering theo `foodId` tăng dần):**

| Vòng | `409 DB_DEADLOCK` | Đơn thành công (`db/k6`) | `order_create` `p95 / p99` |
| :--- | :---: | :---: | :---: |
| `v2_order` | **`10`** *(`-96.6%`)* | **`1,239`** *(`3.97×`)* | `792.0 / 947.0 ms` |

- **Vì sao đã giải quyết được:** Ép mọi giao dịch khóa `foodId` cùng chiều tăng dần đã xóa sổ deadlock đa món (`-96.6%`) và khơi thông luân chuyển đơn gấp **`3.97×`** (`312 → 1,239`; `p95` tăng là *Survivorship Bias* vì xử lý thật nhiều đơn hơn gần 4 lần qua pool 10 kết nối). Vẫn còn **`10` deadlock biên `User ↔ Cart`** lúc ramp-up rò ra client → mở sang Giả thuyết 3.

---

### 2.3. Giả thuyết 3 (`v2_order → v3_retry`): Deadlock biên `User ↔ Cart` vẫn rò thẳng ra client dạng `409` nếu không retry tầng DB

**Vòng `v2_order` (chưa có Retry DB):**

| Vòng | `409 DB_DEADLOCK` (HTTP) | `InnoDB` Deadlocks | Retry (`thử / ok / 4xx`) | Đơn khớp & Lệch kho | `order_create` `p95 / p99` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `v2_order` | **`10`** | `10` | `N/A` | `1,239/1,239` & `0` | `792.0 / 947.0 ms` |

- **Vì sao chứng minh giả thuyết đúng:** `10/10` deadlock biên phát sinh ở MySQL đều bị ném thẳng ra HTTP `409` cho client tự chịu lỗi.

**Vòng `v3_retry` (`+2.3`: `TransientRetryExecutor` chuẩn Azure đặt ngoài `@Transactional`):**

| Vòng | `409 DB_DEADLOCK` (HTTP) | `InnoDB` Deadlocks | Retry (`thử / ok / 4xx`) | Đơn khớp & Lệch kho | `order_create` `p95 / p99` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `v3_retry` | **`0`** | `13` | **`13 / 13 / 0`** | **`1,191/1,191` & `0`** | **`663.4 / 813.9 ms`** |

- **Vì sao đã giải quyết được:** `13/13` deadlock biên được tự phục hồi `100%` (`409` trả client giảm về **`0`**), không retry nhầm trên `6,998` lỗi nghiệp vụ `4xx`, `0` đơn trùng, `0` lệch kho và không làm xấu độ trễ đuôi.

---

## Phần 3 — TN2: Cache-Aside Redis & Logical CQRS

### 3.1. Giả thuyết 1 (`base → v1_cache`): Đọc thực đơn lặp lại gây dư thừa `SELECT`, nhưng thêm Redis mà giữ `@Transactional` sẽ phản tác dụng lên pool DB

**Vòng `base` (đọc thẳng MySQL, chưa có Redis):**

| Vòng | Cache Hit (`list / detail`) | `Com_select / req` | `Com_commit / req` | Hikari Acquire (`lượt / tổng chờ`) | Peak Hikari Pending | `menu_read p95` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `base` | `N/A` | **`1.662`** | **`0.999`** | `63,049 / 390.59 s` | `29` | `494.90 ms` |

- **Vì sao chứng minh giả thuyết đúng:** Mỗi lượt đọc thực đơn tốn trung bình **`1.662` câu `SELECT`** và **`1` giao dịch `COMMIT`**, kéo `63,049` lượt mượn kết nối DB và đẩy hàng đợi HikariCP lên đỉnh `29`.

**Vòng `v1_cache` (`+3.1`: Bật Redis Cache-Aside + `AFTER_COMMIT`, vẫn giữ `@Transactional(readOnly = true)`):**

| Vòng | Cache Hit (`list / detail`) | `Com_select / req` | `Com_commit / req` | Hikari Acquire (`lượt / tổng chờ`) | Peak Hikari Pending | `menu_read p95` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `v1_cache` | **`96.79% / 97.16%`** | **`0.352`** *(`-78.8%`)* | **`0.999`** | **`63,173 / 528.90 s`** *(`+35.4%`)* | **`57`** *(`+96.6%`)* | **`529.65 ms`** *(> 500 ms)* |

- **Vì sao vừa giải quyết được 1 nửa vừa lộ lỗi kiến trúc:** Redis đạt hit `~97%` và cắt **`-78.8%` `Com_select`**, nhưng vì còn `@Transactional(readOnly = true)` bọc ngoài hàm đọc nên mọi request trúng cache vẫn mượn kết nối MySQL và `COMMIT` rỗng (`0.999/req`), làm thời gian chờ pool tăng `+35.4%`, `pending` tăng gần gấp đôi (`29 → 57`) và `p95` trượt qua `500 ms` → mở sang Giả thuyết 2.

---

### 3.2. Giả thuyết 2 (`v1_cache → v2_cqrs`): Tách Logical CQRS (bỏ `@Transactional` ở đường đọc) sẽ giải phóng pool DB và đưa `p95 < 500 ms`

**Vòng `v1_cache` (còn `@Transactional(readOnly = true)`):**

| Vòng | `Com_commit / req` | `Questions / req` | Hikari Acquire (`lượt / tổng chờ`) | Peak Hikari Pending | `menu_read p95` | Tắt Redis 15s (`5xx / p95`) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `v1_cache` | **`0.999`** | **`5.386`** | **`63,173 / 528.90 s`** | **`57`** | **`529.65 ms`** | `0 / 14.75 ms` |

- **Vì sao chứng minh giả thuyết đúng:** Hàng loạt giao dịch rỗng (`5.386` lệnh `Questions/req` chỉ để `SET autocommit` và `COMMIT`) giữ chặt 10 kết nối HikariCP gây nghẽn cổ chai `pending = 57`.

**Vòng `v2_cqrs` (`+3.2`: Tách `MenuQueryService` không `@Transactional`):**

| Vòng | `Com_commit / req` | `Questions / req` | Hikari Acquire (`lượt / tổng chờ`) | Peak Hikari Pending | `menu_read p95` | Tắt Redis 15s (`5xx / p95`) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `v2_cqrs` | **`0.093`** *(`-90.3%`)* | **`0.871`** *(`-83.1%`)* | **`11,820 / 12.85 s`** *(`-81.3% / -97.6%`)* | **`0`** | **`496.88 ms`** *(< 500 ms)* | **`0 / 30.36 ms`** |

- **Vì sao đã giải quyết được:** Request trúng cache không còn chạm MySQL: `Com_commit` giảm `-90.3%`, lượt mượn Hikari giảm `-81.3%` (tổng thời gian chờ giảm **`-97.6%`**), xóa sổ hàng đợi pool (`57 → 0`), đưa `menu_read p95` về dưới chuẩn `< 500 ms` trong khi vẫn thấy giá mới tức thì (`0/5` đọc cũ) và fallback sạch `0` lỗi `5xx` khi tắt Redis.

---

## Phần 4 — TN3: Bảo vệ Luồng Auth khỏi Bão CPU & Spam

### 4.1. Giả thuyết 1 (`base → v1_bulkhead`): Bão băm mật khẩu BCrypt không giới hạn chiếm cạn CPU `4 vCPU` và kéo chậm lây `GET /api/foods`

**Vòng `base` (không giới hạn đồng thời BCrypt):**

| Vòng | Peak BCrypt Active → Post | `503 AUTH_BUSY` (rò sang `/foods`) | `GET /api/foods` `p95 / p99` | `429` Register | User rác tạo mới |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `base` | `N/A` | `0 (0)` | **`587.7 / 881.7 ms`** | **`0`** | **`2,514`** |

- **Vì sao chứng minh giả thuyết đúng:** Không có giới hạn đồng thời, hàng trăm luồng BCrypt tranh giành CPU khiến `GET /api/foods` bị kéo vọt lên **`587.7 ms`** (vượt SLO `500 ms`) đồng thời bị chèn tới `2,514` tài khoản rác.

**Vòng `v1_bulkhead` (`+4.1`: `BulkheadPasswordHasher` dùng `Semaphore(8)`):**

| Vòng | Peak BCrypt Active → Post | `503 AUTH_BUSY` (rò sang `/foods`) | `GET /api/foods` `p95 / p99` | `429` Register | User rác tạo mới |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `v1_bulkhead` | **`8.0 → 0.0`** | **`323 (0)`** | **`505.6 / 731.0 ms`** | **`0`** | **`2,368`** |

- **Vì sao giải quyết được một phần nhưng chưa đủ:** `Semaphore(8)` khóa chặt trần `8` luồng băm (`0` permit leak) và cắt `323` yêu cầu tràn bằng `503` mà không làm rò sang `/foods`. Tuy nhiên vì `/register` vẫn thả nổi (`429 = 0`, chèn `2,368` user rác) nên bão spam vẫn liên tục đốt hết 8 permit và giữ `GET /api/foods` ở `505.6 ms` (vẫn > `500 ms`) → mở sang Giả thuyết 2.

---

### 4.2. Giả thuyết 2 (`v1_bulkhead → v2_ratelimit`): `/register` thả nổi và giả mạo `X-Forwarded-For` vẫn xả spam đốt CPU BCrypt

**Vòng `v1_bulkhead` (Rate limit RAM chỉ có cho `/login`, chưa chặn `/register` & chưa chống giả `XFF`):**

| Vòng | `429` Register / Login | User rác tạo mới | Giả `XFF` → Redis IP keys | `POST /register p95` | `GET /foods` `p95 / p99` | Tổng request |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `v1_bulkhead` | **`0` / `10,214`** | **`2,368`** | `5,247` → `0` *(RAM)* | **`1,057.8 ms`** | **`505.6 / 731.0 ms`** | `63,250` |

- **Vì sao chứng minh giả thuyết đúng:** `0` request `/register` bị chặn dù kẻ tấn công xả `5,247` lần giả `X-Forwarded-For`, khiến `/register` phình lên `1,057.8 ms` và kéo theo `/foods` vượt `500 ms`.

**Vòng `v2_ratelimit` (`+4.2`: Rate Limit Redis Lua cho cả `/register` + `ClientIpResolver` chống giả `XFF`):**

| Vòng | `429` Register / Login | User rác tạo mới | Giả `XFF` → Redis IP keys | `POST /register p95` | `GET /foods` `p95 / p99` | Tổng request |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `v2_ratelimit` | **`7,525` / `15,013`** | **`16`** *(`-99.3%`)* | **`7,767` → `2`** *(`0` rò TTL)* | **`23.0 ms`** *(`-46×`)* | **`154.2 / 250.5 ms`** | **`92,788`** *(`+46.7%`)* |

- **Vì sao đã giải quyết được:** Cắt sớm `22,538` yêu cầu spam ngay tại Redis trước khi chạm BCrypt, bỏ qua `100%` `X-Forwarded-For` giả (`7,767` req gom về đúng `2` IP key), giảm user rác **`-99.3%`**, hạ `/register p95` **`46×`** (`23.0 ms`) và kéo `GET /api/foods` xuống sâu dưới SLO (**`154.2 ms`**) kèm tổng thông lượng tăng `+46.7%`.

---

## Phần 5 — TN4: Gatekeeper Biên & Parity Toàn Hệ (`500 VUs`)

### 5.1. Giả thuyết 1 (`base → v1_gateway`): Mở thẳng Monolith ở `:8080` vừa đặt chung bí mật tại cổng công khai vừa làm Tomcat nghẽn nặng khi gánh tải rác `> 1 MB`

**Vòng `base` (Monolith mở trực tiếp `:8080`):**

| Vòng | Bí mật trên cổng `:8080` | Thông lượng (`RPS`) | `foods_list` / `attack_413` `p95` | Peak RAM Backend | `504` Timeout | Bypass `:8081` (`200`) |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| `base` | **`private.pem` + `DB_*`** | **`104.8`** | **`5,598.5 / 15,179.9 ms`** | **`2,273.4 MB`** | `0` | `805` |

- **Vì sao chứng minh giả thuyết đúng:** Tiến trình lộ ra ngoài vừa giữ khóa ký JWT lẫn mật khẩu DB (blast radius lớn), vừa phải dùng thread Tomcat gánh trực tiếp payload `> 1 MB` làm `attack_413 p95` lên tới **`15.18 s`**, kéo `foods_list` lên `5.60 s`, ngốn `2.27 GB` RAM và tụt xuống `104.8 RPS`.

**Vòng `v1_gateway` (`+5.1`: Tách `gatekeeper.jar :8080` → `application.jar :8081` dạng Pass-Through):**

| Vòng | Bí mật trên cổng `:8080` | Thông lượng (`RPS`) | `foods_list` / `attack_413` `p95` | Peak RAM Backend | `504` Timeout | Bypass `:8081` (`200`) |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| `v1_gateway` | **Chỉ `public.pem` (`0` `DB_*`)** | **`307.1`** *(`2.93×`)* | **`2,124.1 / 704.1 ms`** | `1,753.5 MB` | **`24`** | **`2,519`** |

- **Vì sao cần bước tách này nhưng chưa đủ:** Tách Gatekeeper đã loại bỏ `private.pem` và `DB_*` khỏi cổng công khai (xác minh trên `compose.yaml`) và giải phóng I/O sang Netty tăng tốc `2.93×`. Tuy nhiên vì proxy còn rỗng (chưa lọc rác, chưa khóa `:8081`), tải rác vẫn xuyên vào Backend gây **`24` lỗi `504`**, `bypass_200 = 2,519` và RAM Backend vẫn cao `1.75 GB` → mở sang Giả thuyết 2.

---

### 5.2. Giả thuyết 2 (`v1_gateway → v2_filters`): Thêm `5 GlobalFilter` tại biên và khóa `:8081` sẽ cắt sạch tải rác trước Backend và hạ mạnh RAM

**Vòng `v1_gateway` (Proxy rỗng chưa lọc rác & hở `:8081`):**

| Vòng | Cắt rác biên (`401/413/429`) | `backend_biz / k6` | Bypass `:8081` (`200 / 403`) | `504` Timeout | Peak RAM Backend | Lỗi lõi (`stock / 409_DL / 500`) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `v1_gateway` | **`0`** | `0.9772` | **`2,519 / 0`** | **`24`** | **`1,753.5 MB`** | `2,050 / 2,071 / 84` |

- **Vì sao chứng minh giả thuyết đúng:** `97.7%` tải (gồm cả token lỗi, body `> 1 MB`, spam search) đi thẳng vào Backend, cửa hậu `:8081` hoàn toàn hở (`2,519` lần `200`), gây `24` timeout biên và giữ RAM Backend ở `1,753.5 MB`.

**Vòng `v2_filters` (`+5.2`: Bật `5 GlobalFilter` + `InternalGatewayFilter` khóa `:8081`):**

| Vòng | Cắt rác biên (`401/413/429`) | `backend_biz / k6` | Bypass `:8081` (`200 / 403`) | `504` Timeout | Peak RAM Backend | Lỗi lõi (`stock / 409_DL / 500`) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `v2_filters` | **`21,231`** *(`100%`)* | **`0.7119`** | **`0 / 3,654`** | **`0`** | **`613.7 MB`** *(`-65%`)* | **`3,251 / 3,744 / 89`** |

- **Vì sao đã giải quyết được phần biên:** `100%` tải rác (`21,231` req) bị chặn ngay tại Netty biên (`0` chạm Backend), khóa tuyệt đối cửa hậu `:8081` (`0` lần `200`, `3,654` lần `403`), triệt tiêu `504` (`24 → 0`), và hạ RAM Backend xuống **`613.7 MB`** (`-73%` so với `base`, `-65%` so với `v1_gateway`). Phần lõi cố ý giữ nền Phase 1 vẫn bộc lộ `3,251` lệch kho, `3,744` deadlock và `89` lỗi `500` → mở sang Giả thuyết 3.

---

### 5.3. Giả thuyết 3 (`v2_filters → v3_parity`): Hợp nhất toàn bộ lõi Phase 2 sau Gatekeeper sẽ xóa sạch lỗi toàn vẹn, thắng đậm Phase 1 ở `500 VUs` và sạch bảo mật

**Vòng `v2_filters` (Biên đã cứng, lõi Backend còn ở Phase 1):**

| Vòng | Lỗi lõi (`stock / 409_DL / 500`) | Đơn khớp & Payload `700 KB` | Cắt rác biên & Bypass `403` | `RPS` & `p95` chậm nhất (vs Phase 1) | Bảo mật `ZAP` / `BOLA` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `v2_filters` | **`3,251 / 3,744 / 89`** | `2,643/2,643` (`98.2%`) | `21,231` & `3,654` | `444.2 RPS` *(nhưng còn lỗi lõi)* | `N/A` |

- **Vì sao chứng minh giả thuyết đúng:** Dù Gatekeeper đã lọc sạch rác ở biên, lõi Backend chưa có khóa/retry/cache/auth-resilience vẫn làm sai lệch tồn kho nghiêm trọng và rò `500` khi chạy tải thật `500 VUs`.

**Vòng `v3_parity` (`+5.3`: Phiên bản Hợp nhất Full Phase 2 + Quét `OWASP ZAP` & `BOLA`):**

| Vòng | Lỗi lõi (`stock / 409_DL / 500`) | Đơn khớp & Payload `700 KB` | Cắt rác biên & Bypass `403` | `RPS` & `p95` chậm nhất (vs Phase 1) | Bảo mật `ZAP` / `BOLA` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `v3_parity` | **`0 / 0 / 0`** *(`272/272` retry)* | **`4,726/4,726` (`100%`)** | **`19,544` (`100%`) & `3,371`** | **`411.7 RPS` (`4.16×` Ph1)**; chậm nhất `cart_add` **`1.77 s`** (`-4.8×` Ph1) | **`FAIL-NEW=0` (`H=0, M=0`)**, **`72/72` RBAC & `4/4` cross-owner PASS** |

- **Vì sao đã giải quyết triệt để:**
  - **Toàn vẹn tuyệt đối:** `0` lệch kho, `0` deadlock lộ ra client (`272/272` deadlock InnoDB tự phục hồi), `0` lỗi `500`, `4,726/4,726` đơn khớp (`5.8×` `base`) và `100%` gói `700 KB` đi qua ổn định.
  - **Hiệu năng vượt trội Phase 1:** Thông lượng đạt **`411.7 RPS`** (**`4.16×`** Baseline Phase 1 `~99 RPS`), các nhánh biên/search/auth đạt **`75.4–441.1 ms`** (`< 500 ms`), ngay cả endpoint DB-backed chậm nhất ở đỉnh `500 VUs` (`cart_add`: `p95 = 1.77 s`, `p99 = 2.53 s`) vẫn nhanh hơn **`4.8×` ở `p95`** và **`4.0×` ở `p99`** so với Phase 1 (`8.56 s / 10.02 s`).
  - **Bảo mật xác nhận thực tế:** Duy trì `100%` cắt rác tại biên, `0` bypass `:8081`, vượt qua [OWASP ZAP](./zap/phase2/zap-gatekeeper-api.md) (`High=0, Medium=0`) và kiểm toán [BOLA/RBAC](./zap/phase2/bola-edge-audit.json) (`72/72` + `4/4` PASS).
