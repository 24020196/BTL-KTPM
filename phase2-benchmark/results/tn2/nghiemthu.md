# Báo cáo Nghiệm thu Kết quả TN2 — Cache-Aside + Logical CQRS (`Base → +3.1 → +3.2`)

> Kịch bản: [tn2-cache-cqrs-spec.md](../../../docs/ThiNghiem/tn2-cache-cqrs-spec.md) · Bộ thu thập: `dataset/scripts/tn2/{k6_tn2.js,runner_tn2.py}` · Seed: `seeds/tn2-seed.sql` · Log: `LOG-TV2-003`

## Kết luận Nghiệm thu: `W4.3` hoàn tất — `V2` **CHƯA ĐẠT** (đạt `4/6` tiêu chí)

- **Phép đo hợp lệ:** đủ `18/18` JSON, `3/3` vòng `k6_returncode = 0`, `dropped_iterations = 0`, `tx_unknown_error_total = 0`, `0` lỗi `5xx`, `setup_warnings = []`.
- **Đạt:** cache hoạt động đúng (vòng `v1_cache` trúng `meta` `96.9%` / `97.1%`), CQRS bỏ được transaction trên đường đọc (`Com_commit` mỗi request `1.00 → 0.60`, `19%` request ở `v2_cqrs` không mượn kết nối DB), từ chối đổi tên không làm bẩn cache, tắt Redis `15 s` vẫn trả `200` (`menu_read p95 = 12.9 / 18.9 ms`).
- **Không đạt:** ở tải `full` (`320` VU, hồ kết nối `10` và `200` luồng Tomcat đều kịch trần ở cả 3 vòng), `menu_read` của `v2_cqrs` là `p95 = 1,830 ms` / `p99 = 2,475 ms` (mục tiêu `< 500` / `< 1,200`), và trúng `meta` chỉ `85.4%` / `86.4%` (mục tiêu `≥ 95%`). Độ trễ còn **tăng** theo thứ tự `base < v1_cache < v2_cqrs`.
- **Nguyên nhân chính (có số liệu hỗ trợ, Mục 3):** mỗi lần xem thực đơn cần cả `meta` lẫn `stock`; `stock` bị xóa sau **mỗi** đơn hàng nên chỉ trúng `38–60%`, phần lớn lần xem vẫn xuống DB. Khi pool nghẽn, đọc phải chờ cùng hàng với ghi, nên cache không cải thiện được độ trễ đuôi.
- **Tính tái lập:** một lượt `full` chạy trước đó (không lưu vì môi trường Kaggle lúc đó có nhiều phiên chạy chồng) cho cùng thứ tự `base < v1_cache < v2_cqrs`. Thử thêm ở tải nhẹ `60` VU (không lưu): độ trễ đọc của các vòng ngang nhau (`~70–100 ms`) vì truy vấn thực đơn vốn đã nhanh, không phân biệt được cải tiến, nên chỉ báo cáo `full`.

---

## 1. Kiểm toán Artifact & Tính hợp lệ Phép đo (`18/18` JSON)

| Vòng | File JSON | JAR thực thi (`env_readiness`) | Seed / số món | `k6_rc` | `dropped_iterations` | `k6 http_reqs` | `Σ 9 endpoint` | Lỗi lạ / `5xx` |
| :--- | :---: | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **`base`** | `6/6` | `tn2/application-v0-base.jar` | `tn2-seed.sql` / `28` | `0` | **`0`** | `67,668` | `67,668` | `0 / 0` |
| **`v1_cache`** | `6/6` | `tn2/application-v1-cache.jar` | `tn2-seed.sql` / `28` | `0` | **`0`** | `49,562` | `49,562` | `0 / 0` |
| **`v2_cqrs`** | `6/6` | `tn2/application-v2-cqrs.jar` | `tn2-seed.sql` / `28` | `0` | **`0`** | `41,304` | `41,304` | `0 / 0` |

- Kaggle CPU `4` vCPU, MySQL `8.4.10`, Redis, k6 `0.54.0` chạy chung máy; mỗi vòng một phiên Kaggle riêng, chạy lần lượt (`09:28`, `09:39`, `09:50` UTC, `2026-12-16`).
- Tải `full`: `ramping-vus` `30 → 120 → 320` VU trong `3` phút, mỗi VU một tài khoản khách. Chu kỳ `1000` slot: admin `1` (`0.1%`), đặt hàng `150`, tìm kiếm `100`, còn lại xem thực đơn. Admin `0.1%` thay vì `5%` của bản nháp spec vì `5%` sẽ tăng version thực đơn hàng chục lần mỗi giây và vô hiệu hóa cache ngay từ thiết kế.
- `base` = Phase 1 (`be5eb8a`) + ánh xạ lỗi `exception.md` + mở actuator; `v1_cache` = mã `main` **có thêm** `@Transactional(readOnly = true)` trên đường đọc (bản **xấp xỉ** `+3.1`, không phải commit từng tồn tại); `v2_cqrs` = mã `main`.

## 2. Bảng Đối chiếu 3 Vòng (`Base → +3.1 → +3.2`)

| Chỉ số | `base` | `v1_cache` (`+3.1`) | `v2_cqrs` (`+3.2`) | Nhận định |
| :--- | :---: | :---: | :---: | :--- |
| **Tổng request / 3 phút** | `67,668` | `49,562` (`-26.8%`) | `41,304` (`-39.0%`) | Giảm dần, xem Mục 3 |
| **`menu_read` `p95` / `p99` / `p99.9` (ms)** | `870 / 1,227 / 1,702` | `1,347 / 1,571 / 2,132` | **`1,830 / 2,475 / 3,283`** | Không đạt `< 500 / < 1,200` |
| **Đơn tạo thành công (`201`)** | `2,829` | `5,845` | `4,885` | `base` mất đơn vì deadlock |
| **`409 DB_DEADLOCK`** | `6,304` (`9.3%` request) | `0` | `1` | Lỗi Phase 1, TV1 đã sửa trên `main` |
| **Lệch tồn kho (`stock_conservation`)** | `4,438` | `0` | `0` | Lỗi Phase 1, không liên quan cache |
| **Trúng cache `meta_list` / `meta_detail`** | không có cache | **`96.9%` / `97.1%`** | `85.4%` / `86.4%` | `v1` đạt `≥ 95%`, `v2` không |
| **Trúng cache `stock_all` / `stock_one`** | không có cache | `59.9%` / `44.6%` | `51.7%` / `38.0%` | `stock` bị xóa mỗi đơn hàng |
| **`Com_select` / request** | `2.42` | `1.93` | `2.05` | Cache giảm `15–20%` lệnh đọc |
| **`Com_commit` / request** | `0.91` | `1.00` | **`0.60`** | CQRS bỏ transaction trên đường đọc |
| **`Questions` / request** | `7.65` | `7.15` | **`5.30`** | Ít câu lệnh SQL nhất |
| **Lần mượn kết nối Hikari / request** | `1.00` | `1.00` | **`0.81`** | `7,829` request không mượn pool |
| **Tổng thời gian chờ khóa dòng InnoDB** | `491 s` | `987 s` | **`1,130 s`** | Tranh chấp dòng tồn kho tăng |
| **Chờ khóa trung bình / đơn thành công** | `174 ms` | `169 ms` | **`231 ms`** | |
| **Đỉnh Tomcat bận / Hikari active / pending** | `200 / 10 / 190` | `200 / 10 / 190` | `200 / 10 / 190` | Cả 3 vòng kịch trần |
| **CPU tiến trình backend (TB / đỉnh)** | `0.43 / 0.82` | `0.44 / 0.80` | `0.45 / 0.78` | Máy 4 vCPU dùng chung với k6, MySQL |

Số `per request` chia cho tổng request của chính vòng đó, để so được giữa các vòng có thông lượng khác nhau.

## 3. Phân tích Nguyên nhân

### 3.1. Vì sao cache không làm `menu_read` nhanh hơn ở tải `full`

1. **Cả 3 vòng đều nghẽn ở cùng chỗ.** Hồ kết nối chỉ có `10`, đỉnh `190` yêu cầu chờ kết nối và `200/200` luồng Tomcat bận. Khi mọi luồng đều đang chờ kết nối để ghi đơn, một lần xem thực đơn dù trúng cache cũng phải đợi có luồng rảnh. Vì vậy `p95` của các endpoint khách gần như bằng nhau trong cùng một vòng (`v2`: `1,830–2,081 ms`), kể cả endpoint chỉ đọc.
2. **Một lần xem thực đơn cần cả `meta` và `stock`.** `meta` (tên, giá, danh mục) trúng tốt, nhưng `stock` có TTL `3 s` và bị xóa bởi `StockChangedEvent` sau **mỗi** đơn hàng (`15%` lượt là đặt hàng, hàng chục đơn mỗi giây). Trúng `stock` chỉ `38–60%`, nên phần lớn lần xem vẫn phải xuống DB lấy tồn kho. Bằng chứng: ở `v2_cqrs`, chỉ `7,829 / 41,304` request (`19%`) không mượn kết nối, trong khi `24,201` request là xem thực đơn.
3. **`v2_cqrs` có tỉ lệ trúng `meta` thấp hơn `v1_cache` do nhiều yêu cầu cùng trượt sau mỗi lần đổi thực đơn.** Mỗi chu kỳ admin tăng version `3` lần. `v1`: `36` chu kỳ, `869` lần trượt `meta` (≈ `8` lần trượt mỗi lần tăng version). `v2`: `32` chu kỳ, `3,442` lần trượt (≈ `36` mỗi lần). Khi phản hồi chậm, khoảng thời gian từ lúc key bị bỏ tới lúc được nạp lại dài hơn, nên nhiều VU cùng trượt (cache stampede, chưa có cơ chế gộp yêu cầu). Đây là giải thích phù hợp với số liệu, chưa được đo trực tiếp.

### 3.2. Vì sao độ trễ tăng theo `base < v1_cache < v2_cqrs`

- **`base` làm ít việc thật hơn.** `6,304` request (`9.3%`) bị deadlock và trả `409` ngay, chỉ `2,829` đơn thành công. `v1`/`v2` đã có khóa của TV1 nên hết deadlock và tạo `4,885–5,845` đơn thật, mỗi đơn giữ khóa dòng tồn kho và kết nối lâu hơn nhiều so với một request bị từ chối. Do đó **so độ trễ `base` với `v1` không đo riêng tác dụng của cache**: hai vòng khác nhau cả ở phần khóa đặt hàng.
- **`v1_cache` → `v2_cqrs` (cùng mã `main`, chỉ khác transaction đường đọc):** `v2` giảm được `40%` commit và `26%` câu lệnh SQL mỗi request, nhưng tổng thời gian chờ khóa dòng tăng `987 s → 1,130 s` và chờ khóa mỗi đơn tăng `169 → 231 ms`. Giả thuyết: khi đường đọc không còn giữ kết nối, kết nối được nhường cho các yêu cầu ghi, khiến nhiều giao dịch cùng tranh `3` dòng tồn kho "nóng" (món `1–3`) hơn, hàng đợi khóa dài hơn và kéo theo cả hàng đợi luồng. Giả thuyết này khớp với số liệu khóa dòng nhưng **chưa được kiểm chứng riêng**.

### 3.3. Phần đúng như thiết kế

- Cache chạy đúng và có ích cho DB: `Com_select` mỗi request giảm `2.42 → 1.93` (`v1`), `Com_commit` mỗi request giảm `1.00 → 0.60` (`v2`), `Questions` mỗi request thấp nhất ở `v2` (`5.30`).
- Không có dữ liệu sai: `0` âm kho, lệch tồn kho `0` ở `v1`/`v2`, số đơn trong DB khớp `100%` số `201` của k6, `0/5` lần đọc giá cũ ngay sau khi sửa giá (`read_after_write_probe`), tên món `4` giữ nguyên sau `32–57` lần đổi tên bị từ chối (`409 FOOD_NAME_CONFLICT`), `0` nhóm tên trùng.

## 4. Độ trễ Đuôi (`p95 / p99 / p99.9 ms`) trên `9/9` Endpoint

| Endpoint | `base` (`n` \| `p95 / p99 / p99.9`) | `v1_cache` (`n` \| `p95 / p99 / p99.9`) | `v2_cqrs` (`n` \| `p95 / p99 / p99.9`) | `check_pass` |
| :--- | :---: | :---: | :---: | :---: |
| `menu_read` (list / category / detail) | `41,278` \| `870 / 1,227 / 1,702` | `29,060` \| `1,347 / 1,571 / 2,132` | `24,201` \| `1,830 / 2,475 / 3,283` | `100%` |
| `menu_search` | `5,467` \| `869 / 1,210 / 1,583` | `3,803` \| `1,351 / 1,526 / 2,054` | `3,136` \| `1,939 / 2,360 / 3,172` | `100%` |
| `cart_add` | `11,032` \| `898 / 1,262 / 1,658` | `7,793` \| `1,405 / 1,681 / 2,150` | `6,515` \| `2,018 / 2,453 / 3,302` | `100%` |
| `order_create` | `8,273` \| `935 / 1,307 / 1,761` | `5,845` \| `1,432 / 1,695 / 2,237` | `4,886` \| `2,002 / 2,494 / 3,446` | `100%` |
| `order_cancel` | `672` \| `937 / 1,230 / 1,368` | `1,442` \| `1,452 / 1,657 / 2,170` | `1,206` \| `2,081 / 2,516 / 2,957` | `100%` |
| `order_update_status` | `718` \| `960 / 1,335 / 1,775` | `1,475` \| `1,407 / 1,677 / 2,117` | `1,232` \| `2,047 / 2,529 / 3,091` | `100%` |
| `food_create` | `57` \| `886 / 1,222 / 1,251` | `36` \| `1,060 / 1,388 / 1,406` | `32` \| `1,634 / 2,095 / 2,161` | `100%` |
| `food_update` | `114` \| `789 / 1,156 / 1,280` | `72` \| `1,423 / 1,632 / 1,839` | `64` \| `1,702 / 2,278 / 2,303` | `100%` |
| `food_delete` | `57` \| `764 / 836 / 844` | `36` \| `1,417 / 1,884 / 1,898` | `32` \| `1,918 / 2,272 / 2,377` | `100%` |

`http_fail_rate = 0` ở mọi endpoint của cả 3 vòng.

## 5. Pha Tắt / Bật Redis (`v1_cache`, `v2_cqrs`)

Chạy sau vòng chính, trên cùng DB: `50` VU trong `45 s`, `redis-cli shutdown nosave` ở giây `15`, khởi động lại ở giây `30` (`PING` thành công).

| Chỉ số | `v1_cache` | `v2_cqrs` |
| :--- | :---: | :---: |
| `menu_read` (`n` \| `p95 / p99`) | `5,432` \| `12.9 / 31.0 ms` | `5,277` \| `18.9 / 53.7 ms` |
| `http_fail_rate` / `check_pass` của `menu_read` | `0` / `100%` | `0` / `100%` |
| Lỗi `5xx` | `0` | `0` |
| `tx_unknown_error_total` | `5` | `5` |

`5` lỗi lạ ở mỗi vòng đều là `food_create` của chu kỳ admin, không phải lỗi đọc thực đơn. Tên món phụ do k6 sinh là `TN2 mon phu {vu}-{iter}`, nên tiến trình k6 thứ hai (pha Redis) chạy trên cùng DB lặp lại tên của vòng chính và bị từ chối trùng tên. Đây là hạn chế của bộ thu thập (nên thêm hậu tố cho pha Redis), không ảnh hưởng vòng chính (`tx_unknown_error_total = 0`).

## 6. Đối chiếu Tiêu chí Nghiệm thu `W4.3` & `V2`

| Hạng mục | Ngưỡng yêu cầu | Kết quả thực đo | Trạng thái |
| :--- | :--- | :--- | :---: |
| `W4.3`: 3 nhánh, 3 JAR, 3 vòng `full`, `18` JSON, phân tích | Đủ và có phân tích | `tn2/v0-base`, `tn2/v1-cache`, `tn2/v2-cqrs` (local), `18/18` JSON, Mục 2–5 | **Đạt** |
| `V2`: đủ `18` JSON, `dropped_iterations == 0` | `18` JSON, `0` | `18/18`, `0` ở `3/3` vòng | **Đạt** |
| `V2`: `v2_cqrs` `menu_read p95 < 500 ms` / `p99 < 1,200 ms` | `< 500` / `< 1,200` | `1,830` / `2,475` | **Không đạt** |
| `V2`: `meta` hit ratio `≥ 95%` | `≥ 95%` | `v1_cache`: `96.9% / 97.1%`; `v2_cqrs`: `85.4% / 86.4%` | **Không đạt** (ở `v2`) |
| `V2`: warm hit không mượn pool DB | Trúng cache không mượn kết nối | `v2`: `0.81` lần mượn / request (`v1`: `1.00`), `7,829` request không mượn; `Com_commit` / request `1.00 → 0.60` | **Đạt** (đo gián tiếp) |
| `V2`: rollback không bẩn cache | Không đọc dữ liệu đã bị từ chối | Tên món `4` giữ nguyên, `0` nhóm trùng tên, `0/5` lần đọc giá cũ | **Đạt** |
| `V2`: tắt Redis, đọc vẫn trả `200` | `200`, không `5xx` | `menu_read` `0` lỗi, `p95 12.9 / 18.9 ms`, `0` `5xx` | **Đạt** |

## 7. Giới hạn của Phép đo

- Mỗi vòng chỉ có `1` lượt hợp lệ được lưu; Kaggle không cho máy cố định giữa các phiên.
- k6, backend, MySQL và Redis chạy chung `4` vCPU, nên k6 cũng tranh CPU với hệ thống được đo.
- `v1_cache` là bản xấp xỉ, và `base` khác `v1_cache` cả ở phần khóa đặt hàng của TV1, nên chỉ cặp `v1_cache` ↔ `v2_cqrs` so sánh riêng một thay đổi.
- Giả thuyết ở Mục 3.1 (điểm 3) và 3.2 khớp số liệu nhưng chưa có thí nghiệm riêng để chứng minh.

## 8. Hướng Cải tiến Đề xuất (chưa thực hiện)

1. **Tách tồn kho khỏi trang thực đơn:** chỉ trả trạng thái "còn / hết hàng" thô cho trang danh sách (ít thay đổi hơn), đọc tồn kho chính xác ở bước giỏ hàng / đặt hàng. Khi đó gần như mọi lần xem thực đơn trúng cache.
2. **Gộp yêu cầu khi trượt cache (single-flight)** để một lần tăng version chỉ gây một lần đọc DB.
3. **Ngăn đọc và ghi tranh chung tài nguyên:** tách hồ luồng / hồ kết nối cho đọc và ghi (Bulkhead, giống ý tưởng TN3), hoặc tăng hồ kết nối có kiểm soát.
4. **Đo thêm ở mức tải trung bình** (khoảng `120` VU) để xác định ngưỡng mà cache bắt đầu có tác dụng.
