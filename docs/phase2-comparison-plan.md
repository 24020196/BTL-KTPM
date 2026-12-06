# Kế hoạch thí nghiệm đối chiếu khóa (`T2.6` chuẩn bị, `T1.6` thực hiện)

Tài liệu này là phần **chuẩn bị** của TV2 cho thí nghiệm Tuần 4 cùng TV1. Nó chỉ mô tả cách làm và cách đo. **Chưa có số liệu nào**, và chưa sửa code. Việc sửa code là của `T1.6`, phải chốt với TV1 trước.

## 1. Câu hỏi cần trả lời

Hướng chính của nhóm là khóa bi quan (`SELECT ... FOR UPDATE`). Thí nghiệm xem hai cách khác có đáng cân nhắc không, trên **cùng bộ test tranh chấp**:

| Tên gọi trong thí nghiệm | Cách trừ kho | Trạng thái |
|---|---|---|
| **P** (mốc so sánh) | Khóa dòng món bằng `FOR UPDATE`, rồi đọc và trừ | Đang chạy trên `main` |
| **O** (Optimistic) | Không khóa; thêm `@Version`, ai đến sau bị lỗi thì thử lại | Chưa có |
| **C** (Conditional) | Một câu `UPDATE ... SET stock = stock - :qty WHERE id = :id AND status = 'ACTIVE' AND stock >= :qty`, xem số dòng bị ảnh hưởng | Chưa có |

## 2. Hiện trạng code (đọc ở `73803ad`)

- `schema.sql` đã có cột `version` ở `foods` và `orders`, nhưng entity `Food` và `Order` **chưa có `@Version`**.
- `FoodService.reserveStock` và `releaseStock` đang dùng `findByIdForUpdate`. Đây là chỗ phải đổi cho O và C.
- `TransientRetryExecutor` (TV1) đã nhận diện `OptimisticLockException`, nên O có sẵn cơ chế thử lại.
- Có sẵn metric `byteme.retry.attempts`, `byteme.retry.succeeded`, `byteme.retry.exhausted`, `byteme.retry.budget_rejected`. Dùng để đếm xung đột và retry.
- `OrderConcurrencyTest` (10 kịch bản) là bộ test chung. Mỗi kịch bản nhắm vào một bất biến.

## 3. Điều kiện để so sánh công bằng

1. Cùng một commit nền, chỉ khác phần trừ kho.
2. Cùng dữ liệu và cùng số luồng đồng thời.
3. **Tắt cache thực đơn** (`BYTEME_CACHE_ENABLED=false`). Thí nghiệm này đo đường ghi, cache chỉ gây nhiễu.
4. Đo hiệu năng **trên Kaggle**, chạy P, O, C trong **cùng một phiên**. Không đo tải trên laptop.
5. Mỗi cấu hình chạy lặp vài lần, báo cả khoảng dao động, không báo một số duy nhất.

## 4. Hai tầng kiểm chứng

**Tầng 1: đúng hay sai** (Testcontainers, chạy được trên laptop)

Chạy lại 10 kịch bản của `OrderConcurrencyTest` cho từng chiến lược. Chiến lược nào không qua đủ 10/10 thì loại, không cần đo tiếp. Các bất biến cần giữ:
- Không bán vượt tồn kho; tồn kho không âm.
- Hủy đơn chỉ hoàn kho một lần.
- Cùng `Idempotency-Key` thì không trùng đơn.
- Lỗi ở món thứ hai thì món thứ nhất được hoàn lại.
- Tổng số món trong đơn khớp với phần tồn kho đã giảm.

**Tầng 2: nhanh hay chậm** (Kaggle)

Hai kiểu tải:

| Kiểu tải | Ý nghĩa | Dự đoán cần kiểm tra |
|---|---|---|
| **Món nóng**: nhiều khách cùng mua một món | Tranh chấp cao | O phải thử lại nhiều; P xếp hàng chờ khóa |
| **Rải đều**: nhiều khách, nhiều món khác nhau | Tranh chấp thấp | Ba cách khác nhau ít |

Các dự đoán trên chỉ là giả thuyết, phải đo mới kết luận.

## 5. Chỉ số cần ghi

| Nhóm | Chỉ số |
|---|---|
| Đúng | Số kịch bản pass; tồn kho cuối; số đơn trùng; số đơn lệch tồn kho |
| Tranh chấp | Số lần thử lại (`byteme.retry.attempts`); số lần hết lượt (`exhausted`); số lỗi `409 CONCURRENT_UPDATE` |
| Hiệu năng | Đơn thành công mỗi giây; độ trễ P95, P99 của `POST /api/orders` |
| Phụ | Số lần deadlock; thời gian chờ khóa |

## 6. Rủi ro cần để ý khi làm `T1.6`

- **Admin sửa món** (`updateFood`) cũng tranh chấp với đặt hàng. Với O, hai bên cùng thấy `@Version` đổi.
- **Hủy đơn (C):** chỉ cộng lại kho sau khi đã giành được quyền đổi `orders.status` sang `CANCELLED`, nếu không có thể hoàn kho hai lần.
- **Hibernate (C):** câu `UPDATE` viết tay đi qua bộ nhớ đệm của JPA, nên đọc lại món trong cùng transaction có thể thấy số cũ. Cần xóa hoặc làm mới entity.
- **Sự kiện cache:** `StockChangedEvent` vẫn phải được phát sau commit ở cả ba cách, để phần cache của TV2 không bị lệch khi bật lại.
- **Thứ tự khóa** (`Idempotency → User → Cart → Order → Food`): C không khóa dòng món, nhưng khi trừ nhiều món trong một đơn vẫn nên trừ theo `id` tăng dần để tránh deadlock.

## 7. Việc cần chốt với TV1 trước `T1.6`

| Câu hỏi | Đề xuất của TV2 |
|---|---|
| Ai viết phần đổi code? | TV1 viết (code của TV1), TV2 viết kịch bản đo và đọc số liệu |
| Chọn chiến lược bằng cách nào? | Một cấu hình duy nhất (ví dụ `byteme.order.stock-strategy`), mặc định là P để `main` không đổi hành vi |
| Test chạy cho cả ba chiến lược thế nào? | Tham số hóa `OrderConcurrencyTest` theo chiến lược, giữ nguyên 10 kịch bản |
| Nhánh làm việc? | Nhánh riêng, **không** merge vào `main` nếu chiến lược mới không thắng rõ ràng |
| Kịch bản tải Kaggle | Thêm vào `kaggle/script/`, chạy cùng phiên với mốc P (phối hợp TV4 ở `T4.5`/`T4.6`) |

## 8. Cách trình bày với thầy

- Hướng chính vẫn là P vì nó đơn giản và đúng. O và C là phép đối chiếu để **giải thích vì sao chọn P**, không phải để thay thế.
- Kết luận chỉ dựa trên số đo ở Tầng 2 trên Kaggle. Nếu số đo chưa đủ thì nói thẳng là chưa đủ.

## 9. Phụ lục: đo hit ratio cache thực đơn (`V2`)

Không liên quan đến thí nghiệm khóa, để ở đây vì cùng là việc chuẩn bị cho lượt đo Kaggle của Tuần 4.

- **Metric:** `byteme.menu.cache`, tag `kind` (`meta_list`, `meta_detail`, `meta_version`, `stock_all`, `stock_one`) và `result` (`hit`, `miss`, `error`). Chỉ có khi `BYTEME_CACHE_ENABLED=true`.
- **Hit ratio của `V2`** = `hit / (hit + miss)` cộng gộp `meta_list` và `meta_detail`. Tồn kho (`stock_*`) tính riêng vì chỉ sống 3 giây, nên tỷ lệ thấp hơn là bình thường.
- **Đọc ở đâu:** `GET /actuator/metrics/byteme.menu.cache?tag=kind:meta_list&tag=result:hit`. Endpoint này **yêu cầu tài khoản ADMIN**.
- **Counter cộng dồn từ lúc ứng dụng khởi động.** Phải đọc trước và sau lượt chạy k6, lấy hiệu hai lần đọc.
- **Làm nóng cache trước** khi bắt đầu tính, để lượt đầu không kéo tỷ lệ xuống.
- `result=error` (Redis lỗi hoặc không đọc được version) cần bằng `0` trong lượt đo; nếu khác `0` thì kết quả không đại diện.
- Chưa có số đo thật; con số 80% chỉ kiểm chứng được sau khi chạy trên Kaggle.
