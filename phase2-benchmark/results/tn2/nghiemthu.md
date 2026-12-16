# Báo cáo Nghiệm thu Kết quả TN2 — Cache-Aside & Logical CQRS (`Base → +3.1 → +3.2`)

> [← Đặc tả kịch bản TN2](../../../docs/ThiNghiem/tn2-cache-cqrs-spec.md) · [Báo cáo thông số Phase 2](../../../docs/ThiNghiem/phase2-benchmark-metrics-report.md) · [Workload Checklist](../../../docs/logs/workload-checklist.md) · [Changelog TV2](../../../docs/logs/tv2/changelog.md)

## Kết luận Nghiệm thu: `W4.3` ĐẠT · `V2` CHƯA ĐẠT (`4/6` tiêu chí)

- **Phạm vi (Scope):** `Cache / Read Path` — phủ `9/9` endpoint của luồng TN2 (xem thực đơn, tìm kiếm, giỏ hàng, đặt / hủy / chuyển trạng thái đơn, admin tạo / sửa / xóa món), gọi trực tiếp Backend `http://127.0.0.1:8080` trên Kaggle CPU (`4 vCPU`), MySQL `8.4.10`, Redis, `BYTEME_CACHE_ENABLED` bật ở `v1_cache` / `v2_cqrs`, `1 vòng = 1 file .jar` cô lập.
- **Mục tiêu (Objective):** Kiểm chứng `3.1` Cache-Aside (`MenuItemView` + `stock`, làm mới sau commit) và `3.2` Logical CQRS (`MenuQueryService` không `@Transactional`) làm thực đơn nhanh hơn (`menu_read p95 < 500 ms`, `p99 < 1.200 ms`), trúng cache `meta ≥ 95%`, trúng cache không mượn kết nối DB, không đọc dữ liệu đã rollback, và vẫn chạy khi Redis tắt.
- **Mô hình tải (Workload):** Closed model `ramping-vus` 3 phút (`startVUs: 30` → `45s` lên `120 VUs` → `60s` lên `320 VUs` → giữ `75s`), mỗi VU một tài khoản khách, `0` HTTP retry ở k6, chế độ **Pure Raw-Metrics Collection**. Chu kỳ `1000` slot: xem thực đơn `74.9%`, đặt hàng `15%`, tìm kiếm `10%`, admin `0.1%` — xem [k6_tn2.js](../../dataset/scripts/tn2/k6_tn2.js) và [runner_tn2.py](../../dataset/scripts/tn2/runner_tn2.py).
- **Kết quả tổng quát:** Đủ `18/18` JSON, `k6_returncode == 0`, `dropped_iterations == 0`, `tx_unknown_error_total == 0` và `0` lỗi `5xx` ở cả `3/3` vòng. Cache chạy đúng (`v1_cache` trúng `meta` **`96.9% / 97.1%`**), CQRS bỏ được transaction trên đường đọc (`Com_commit`/request **`1.00 → 0.60`**, mượn kết nối/request **`1.00 → 0.81`**), tắt Redis `15 s` vẫn `0` lỗi đọc. **Nhưng** ở tải `320 VUs` cả 3 vòng đều kịch trần hồ kết nối (`10`) và luồng Tomcat (`200`): `v2_cqrs` có `menu_read` **`p95 = 1,830 ms` / `p99 = 2,475 ms`** và trúng `meta` **`85.4% / 86.4%`**, không đạt mục tiêu `V2`; độ trễ tăng theo `base < v1_cache < v2_cqrs`.

---

## 1. Kiểm toán Artifact & Tính hợp lệ Phép đo (`18/18` JSON)

| Vòng | File JSON | JAR thực thi (`env_readiness`) | Seed / số món | `k6_rc` | `dropped_iterations` | `k6 http_reqs` | `Σ 9 endpoints` | Lỗi lạ / `5xx` |
| :--- | :---: | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **`base`** | `6/6` | `tn2/application-v0-base.jar` | `tn2-seed.sql` / `28` | `0` | **`0`** | `67,668` | `67,668` | `0 / 0` |
| **`v1_cache`** | `6/6` | `tn2/application-v1-cache.jar` | `tn2-seed.sql` / `28` | `0` | **`0`** | `49,562` | `49,562` | `0 / 0` |
| **`v2_cqrs`** | `6/6` | `tn2/application-v2-cqrs.jar` | `tn2-seed.sql` / `28` | `0` | **`0`** | `41,304` | `41,304` | `0 / 0` |

- Mỗi vòng một phiên Kaggle riêng, chạy lần lượt (`09:28`, `09:39`, `09:50` UTC, `2026-12-16`); `setup_warnings = []` cả 3 vòng.
- **Ba bản code:** `base` = Phase 1 (`be5eb8a`) + ánh xạ lỗi `exception.md` + mở actuator (`0` thay đổi `service/`, `repository/`); `v1_cache` = mã `main` **thêm** `@Transactional(readOnly = true)` trên đường đọc (bản **xấp xỉ** `+3.1`, không phải commit từng tồn tại); `v2_cqrs` = mã `main`.
- **Admin `0.1%` thay vì `5%`** của bản nháp spec: `5%` sẽ tăng version thực đơn hàng chục lần mỗi giây và vô hiệu hóa cache ngay từ thiết kế.

---

## 2. Bảng Đối chiếu Tiến hóa 3 Vòng (`Base → +3.1 → +3.2`)

| Chỉ số / Tín hiệu | Vòng 0: `base` | Vòng 1: `v1_cache` (`+3.1`) | Vòng 2: `v2_cqrs` (`+3.2`) | Nhận định |
| :--- | :---: | :---: | :---: | :--- |
| **Tổng thông lượng (`http_reqs` / 3 phút)** | `67,668` | `49,562` (`-26.8%`) | `41,304` (`-39.0%`) | Giảm dần, xem Mục 3 |
| **`menu_read` `p95` / `p99` / `p99.9` (ms)** | `870 / 1,227 / 1,702` | `1,347 / 1,571 / 2,132` | **`1,830 / 2,475 / 3,283`** *(vượt `500 / 1,200`)* | Không đạt mục tiêu |
| **Đơn tạo thành công (`201`)** | `2,829` | `5,845` | `4,885` | `base` mất đơn vì deadlock |
| **`409 DB_DEADLOCK`** | `6,304` (`9.3%` request) | `0` | `1` | Lỗi Phase 1, TV1 đã sửa trên `main` |
| **Lệch tồn kho (`stock_conservation`)** | `4,438` | **`0`** | **`0`** | Lỗi Phase 1, không liên quan cache |
| **Trúng cache `meta_list` / `meta_detail`** | `N/A` | **`96.9% / 97.1%`** | `85.4% / 86.4%` | `v1` đạt `≥ 95%`, `v2` không |
| **Trúng cache `stock_all` / `stock_one`** | `N/A` | `59.9% / 44.6%` | `51.7% / 38.0%` | `stock` bị xóa sau mỗi đơn |
| **`Com_select` / request** | `2.42` | `1.93` | `2.05` | Cache giảm `15–20%` lệnh đọc |
| **`Com_commit` / request** | `0.91` | `1.00` | **`0.60`** | CQRS bỏ transaction đường đọc |
| **`Questions` / request** | `7.65` | `7.15` | **`5.30`** | Ít câu lệnh SQL nhất |
| **Lần mượn kết nối Hikari / request** | `1.00` | `1.00` | **`0.81`** | `7,829` request không mượn pool |
| **Tổng thời gian chờ khóa dòng InnoDB** | `491 s` | `987 s` | **`1,130 s`** | Tranh chấp dòng tồn kho tăng |
| **Chờ khóa trung bình / đơn thành công** | `174 ms` | `169 ms` | **`231 ms`** | |
| **`peak_tomcat_threads_busy`** *(trần `200`)* | `200` | `200` | `200` | Cả 3 vòng kịch trần |
| **`peak_hikaricp_connections_active` / `pending`** | `10 / 190` | `10 / 190` | `10 / 190` | Hồ kết nối nghẽn cả 3 vòng |
| **`process.cpu.usage` backend (TB / đỉnh)** | `0.43 / 0.82` | `0.44 / 0.80` | `0.45 / 0.78` | k6, MySQL dùng chung `4 vCPU` |

Số `/ request` chia cho tổng request của chính vòng đó, để so được giữa các vòng có thông lượng khác nhau.

---

## 3. Phân tích Chẩn đoán 4 Phát hiện Cốt lõi (Root-Cause & Guardrails)

1. **Vòng 0 (`base`) → Vòng 1 (`v1_cache`, `+3.1`): cache chạy đúng nhưng độ trễ không giảm, và hai vòng không chỉ khác nhau ở cache:**
   - Cache làm đúng việc: thông tin món trúng **`96.9% / 97.1%`**, `Com_select` mỗi request giảm `2.42 → 1.93` (`-20%`).
   - Nhưng `base` làm ít việc thật hơn: **`6,304`** request (`9.3%`) bị deadlock và trả `409` ngay, chỉ `2,829` đơn thành công. `v1_cache` đã có khóa của TV1 nên hết deadlock, tạo **`5,845`** đơn thật, mỗi đơn giữ khóa dòng tồn kho và kết nối lâu hơn nhiều so với một request bị từ chối. Vì vậy **so độ trễ `base` với `v1_cache` không đo riêng tác dụng của cache**.
   - Đường đọc của `v1_cache` vẫn nằm trong `@Transactional(readOnly = true)`, nên trúng cache vẫn mượn kết nối (`1.00` lần mượn / request, bằng `base`), đúng như giả thuyết ban đầu.

2. **Vòng 1 (`v1_cache`) → Vòng 2 (`v2_cqrs`, `+3.2`): CQRS bỏ được transaction đường đọc như thiết kế, nhưng không làm nhanh hơn:**
   - Cùng mã `main`, chỉ khác transaction trên đường đọc. `v2_cqrs` giảm **`40%`** commit (`1.00 → 0.60` / request), **`26%`** câu lệnh SQL (`7.15 → 5.30` / request) và **`19%`** request không cần mượn kết nối (`7,829 / 41,304`).
   - Nhưng tổng thời gian chờ khóa dòng tăng `987 s → 1,130 s`, chờ khóa mỗi đơn tăng `169 → 231 ms`, và `menu_read p95` tăng `1,347 → 1,830 ms`.
   - **Giả thuyết (khớp số liệu, chưa kiểm chứng riêng):** khi đường đọc không còn giữ kết nối, kết nối được nhường cho giao dịch ghi; nhiều giao dịch cùng tranh `3` dòng tồn kho "nóng" (món `1–3`) hơn, hàng đợi khóa dài hơn và kéo theo hàng đợi luồng Tomcat.

3. **Nguyên nhân chính khiến cache không cải thiện độ trễ ở tải `full`: tồn kho bị xóa sau mỗi đơn, và cả 3 vòng nghẽn cùng một chỗ:**
   - Một lần xem thực đơn cần cả `meta` (tên, giá, danh mục) và `stock`. `stock` có TTL `3 s` và bị xóa bởi `StockChangedEvent` sau **mỗi** đơn hàng (`~27` đơn/giây ở `v2`), nên chỉ trúng **`38–60%`**; phần lớn lần xem vẫn phải xuống DB lấy tồn kho.
   - Cả 3 vòng đều kịch trần: `200/200` luồng Tomcat bận, `10/10` kết nối dùng hết, đỉnh `190` yêu cầu chờ kết nối. Khi mọi luồng đều đang chờ kết nối để ghi đơn, một lần xem trúng cache cũng phải đợi có luồng rảnh, nên `p95` của các endpoint khách gần như bằng nhau trong cùng một vòng (`v2`: `1,830–2,081 ms`).
   - Trúng `meta` của `v2_cqrs` thấp hơn `v1_cache` do nhiều yêu cầu cùng trượt sau mỗi lần đổi thực đơn (cache stampede, chưa có cơ chế gộp yêu cầu): mỗi chu kỳ admin tăng version `3` lần; `v1` có ≈ `8` lần trượt `meta` mỗi lần tăng version (`869 / 108`), `v2` có ≈ `36` (`3,442 / 96`). Phản hồi chậm hơn làm khoảng trống từ lúc key bị bỏ tới lúc nạp lại dài hơn. Đây là giải thích khớp số liệu, chưa đo trực tiếp.

4. **Tính đúng đắn và khả năng chịu lỗi Redis đạt yêu cầu:**
   - Không có dữ liệu sai: `0` âm kho, lệch tồn kho `0` ở `v1`/`v2`, số đơn trong DB khớp **`100%`** số `201` của k6, `0/5` lần đọc giá cũ ngay sau khi sửa giá (`read_after_write_probe`), tên món `4` giữ nguyên sau `32–57` lần đổi tên bị từ chối (`409 FOOD_NAME_CONFLICT`), `0` nhóm tên trùng.
   - **Pha tắt / bật Redis** (chạy sau vòng chính, trên cùng DB: `50 VUs` trong `45 s`, `redis-cli shutdown nosave` ở giây `15`, khởi động lại ở giây `30`, `PING` thành công):

     | Chỉ số | `v1_cache` | `v2_cqrs` |
     | :--- | :---: | :---: |
     | `menu_read` (`n` \| `p95 / p99`) | `5,432` \| `12.9 / 31.0 ms` | `5,277` \| `18.9 / 53.7 ms` |
     | `http_fail_rate` / `check_pass` của `menu_read` | `0` / `100%` | `0` / `100%` |
     | Lỗi `5xx` | `0` | `0` |
     | `tx_unknown_error_total` | `5` *(xem Ghi chú 3)* | `5` *(xem Ghi chú 3)* |

---

## 4. Độ trễ Đuôi (`p95 / p99 / p99.9 ms`) trên `9/9` Endpoint

| Endpoint | `base` (`n` \| `p95 / p99 / p99.9`) | `v1_cache` (`n` \| `p95 / p99 / p99.9`) | `v2_cqrs` (`n` \| `p95 / p99 / p99.9`) | `check_pass` |
| :--- | :---: | :---: | :---: | :---: |
| `menu_read` (list / category / detail) | `41,278` \| `870 / 1,227 / 1,702` | `29,060` \| `1,347 / 1,571 / 2,132` | `24,201` \| `1,830 / 2,475 / 3,283` | **`100%`** |
| `menu_search` | `5,467` \| `869 / 1,210 / 1,583` | `3,803` \| `1,351 / 1,526 / 2,054` | `3,136` \| `1,939 / 2,360 / 3,172` | **`100%`** |
| `cart_add` | `11,032` \| `898 / 1,262 / 1,658` | `7,793` \| `1,405 / 1,681 / 2,150` | `6,515` \| `2,018 / 2,453 / 3,302` | **`100%`** |
| `order_create` | `8,273` \| `935 / 1,307 / 1,761` | `5,845` \| `1,432 / 1,695 / 2,237` | `4,886` \| `2,002 / 2,494 / 3,446` | **`100%`** |
| `order_cancel` | `672` \| `937 / 1,230 / 1,368` | `1,442` \| `1,452 / 1,657 / 2,170` | `1,206` \| `2,081 / 2,516 / 2,957` | **`100%`** |
| `order_update_status` | `718` \| `960 / 1,335 / 1,775` | `1,475` \| `1,407 / 1,677 / 2,117` | `1,232` \| `2,047 / 2,529 / 3,091` | **`100%`** |
| `food_create` | `57` \| `886 / 1,222 / 1,251` | `36` \| `1,060 / 1,388 / 1,406` | `32` \| `1,634 / 2,095 / 2,161` | **`100%`** |
| `food_update` | `114` \| `789 / 1,156 / 1,280` | `72` \| `1,423 / 1,632 / 1,839` | `64` \| `1,702 / 2,278 / 2,303` | **`100%`** |
| `food_delete` | `57` \| `764 / 836 / 844` | `36` \| `1,417 / 1,884 / 1,898` | `32` \| `1,918 / 2,272 / 2,377` | **`100%`** |

`http_fail_rate = 0` ở mọi endpoint của cả 3 vòng.

---

## 5. Đối chiếu Tiêu chí `W4.3` / `V2` & Ghi chú Minh bạch

| Hạng mục Nghiệm thu (`W4.3` & `V2`) | Ngưỡng Yêu cầu | Kết quả Thực đo | Trạng thái |
| :--- | :---: | :--- | :---: |
| `W4.3`: `3` nhánh, `3` JAR, `3` vòng `full`, phân tích | Đủ và có phân tích | `tn2/v0-base`, `tn2/v1-cache`, `tn2/v2-cqrs` (local), `18/18` JSON, Mục 2–4 | **ĐẠT** |
| Đủ `18` JSON phân tích (`3` vòng × `6` file) | `18/18` | `18/18` JSON sạch tại `phase2-benchmark/results/tn2/` | **ĐẠT** |
| Tính hợp lệ bộ phát tải (`dropped_iterations`) | `0` trên `3/3` vòng | `0` (`base`, `v1_cache`, `v2_cqrs`) | **ĐẠT** |
| `v2_cqrs`: `menu_read` `p95` / `p99` | `< 500 ms` / `< 1.200 ms` | `1,830 ms` / `2,475 ms` | **KHÔNG ĐẠT** |
| Trúng cache `meta` | `≥ 95%` | `v1_cache`: `96.9% / 97.1%`; `v2_cqrs`: `85.4% / 86.4%` | **KHÔNG ĐẠT** (ở `v2`) |
| Trúng cache không mượn pool DB | Trúng cache không mượn kết nối | `v2`: `0.81` lần mượn / request (`v1`: `1.00`), `7,829` request không mượn; `Com_commit` / request `1.00 → 0.60` | **ĐẠT** (đo gián tiếp) |
| Rollback không bẩn cache | Không đọc dữ liệu đã bị từ chối | Tên món `4` giữ nguyên, `0` nhóm trùng tên, `0/5` lần đọc giá cũ | **ĐẠT** |
| Tắt Redis, đọc vẫn trả `200` | `200`, `0` lỗi `5xx` | `menu_read` `0` lỗi, `p95 = 12.9 / 18.9 ms`, `0` `5xx` | **ĐẠT** |

### Ghi chú Minh bạch & Đề xuất sau Phase 2
1. **Tính tái lập và lượt đo đã bỏ:** Mỗi vòng chỉ lưu `1` lượt hợp lệ. Một lượt `full` chạy trước đó (không lưu vì lúc đó có nhiều phiên Kaggle chạy chồng nhau) cho cùng thứ tự `base < v1_cache < v2_cqrs`. Một lượt thử tải nhẹ `60 VUs` (không lưu) cho độ trễ đọc của các vòng ngang nhau (`~70–100 ms`) vì truy vấn thực đơn (`28` món) vốn đã nhanh, không phân biệt được cải tiến, nên chỉ báo cáo tải `full`.
2. **Giới hạn của phép đo:** k6, backend, MySQL và Redis chạy chung `4 vCPU`; Kaggle không cho máy cố định giữa các phiên. `v1_cache` là bản xấp xỉ và `base` khác `v1_cache` cả ở phần khóa đặt hàng của TV1, nên chỉ cặp `v1_cache` ↔ `v2_cqrs` so riêng một thay đổi. Giả thuyết ở Mục 3 (điểm 2 và ý cuối điểm 3) chưa có thí nghiệm riêng để chứng minh.
3. **`5` lỗi lạ trong pha tắt Redis là hạn chế của bộ thu thập, không phải lỗi backend:** cả `5` đều là `food_create` của chu kỳ admin. Tên món phụ k6 sinh là `TN2 mon phu {vu}-{iter}`, nên tiến trình k6 thứ hai (pha Redis) trên cùng DB lặp lại tên của vòng chính và bị từ chối trùng tên. Vòng chính không bị ảnh hưởng (`tx_unknown_error_total = 0`); nên thêm hậu tố riêng cho pha Redis.
4. **Hướng tối ưu kế tiếp (ngoài phạm vi Phase 2, chưa thực hiện):**
   - Tách tồn kho khỏi trang thực đơn: chỉ trả "còn / hết hàng" thô cho trang danh sách, đọc tồn kho chính xác ở bước giỏ hàng / đặt hàng, để gần như mọi lần xem trúng cache.
   - Gộp yêu cầu khi trượt cache (single-flight) để một lần tăng version chỉ gây một lần đọc DB.
   - Không để đọc và ghi tranh chung tài nguyên: tách hồ luồng / hồ kết nối cho đọc và ghi (Bulkhead, như TN3), hoặc tăng HikariCP `maximumPoolSize` có kiểm soát.
   - Đo thêm ở mức tải trung bình (`~120 VUs`) để tìm ngưỡng mà cache bắt đầu có tác dụng.
