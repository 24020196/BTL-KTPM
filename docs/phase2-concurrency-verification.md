# Xác minh đặt hàng đồng thời (`T1.6`, `V3`)

Câu hỏi: khi nhiều người thao tác cùng lúc, cơ chế đang dùng (khóa bi quan, khóa theo thứ tự cố định, khóa chống trùng `Idempotency-Key` và thử lại tự động) có giữ đúng dữ liệu không?

## Kết quả

Chạy 10 kịch bản của [`OrderConcurrencyTest`](../src/test/java/org/example/OrderConcurrencyTest.java) trong **20 vòng độc lập**: **200/200 lượt đạt**.

| Yêu cầu | Số lỗi |
|---|---|
| Bán vượt tồn kho (overselling) | 0 |
| Mất cập nhật (lost update) | 0 |
| Hoàn kho hai lần (double restock) | 0 |
| Đơn trùng (duplicate checkout) | 0 |
| Deadlock lọt tới người dùng sau khi đã thử lại | 0 |

## Mười kịch bản

| # | Tình huống | Điều phải đúng |
|---|---|---|
| 1 | 10 khách cùng mua món chỉ còn 1 phần | Đúng 1 đơn thành công, tồn kho về 0 |
| 2 | 6 khách đặt hai món theo thứ tự ngược nhau | Tất cả thành công, tồn kho khớp |
| 3 | Một giỏ hàng bị đặt nhiều lần cùng lúc (cùng khóa và khác khóa) | Mỗi giỏ chỉ ra đúng 1 đơn |
| 4 | Khách và nhân viên cùng hủy một đơn | Hủy 1 lần, hoàn kho 1 lần |
| 5 | Khách hủy trong lúc nhân viên xác nhận | Đúng một bên thắng, tồn kho khớp |
| 6 | Admin sửa giá hoặc ngừng bán trong lúc khách đặt | Không mất phần trừ kho |
| 7 | Thêm món vào giỏ trong lúc đang đặt hàng | Món vào đơn hoặc còn trong giỏ, không biến mất |
| 8 | Món thứ hai hết hàng giữa chừng | Phần giữ chỗ của món thứ nhất được trả lại |
| 9 | Mạng đứt sau khi đơn đã lưu, khách gửi lại | Trả lại đơn cũ, không trừ kho lần nữa |
| 10 | 6 yêu cầu cùng tạo giỏ hàng cho một người mới | Chỉ có 1 giỏ, đủ số lượng |

## Deadlock có xảy ra, và được xử lý

Trong 20 vòng, MySQL báo **148 lần deadlock**. Cả 148 lần đều được `TransientRetryExecutor` thử lại và thao tác cuối cùng thành công.

| Thao tác | Deadlock ở lần thử 1 | Deadlock tiếp ở lần thử 2 |
|---|---|---|
| `order.create` | 78 | 10 |
| `cart.add` | 60 | 0 |

Không lần nào dùng hết 3 lượt thử. Tuy vậy có 10 lần phải dùng tới lượt cuối, nên dưới tải tranh chấp cao hơn vẫn có khả năng một yêu cầu thất bại. Khóa theo thứ tự cố định không loại bỏ hết deadlock; phần thử lại là cần thiết.

## Giới hạn

- Kiểm tra tính đúng đắn trên laptop (MySQL 8.4 Testcontainers), không phải đo tải. Mỗi kịch bản có tối đa khoảng 10 luồng đồng thời.
- Không đối chiếu với Optimistic Locking hay câu lệnh cập nhật có điều kiện.
- Chỉ chạy một bản ứng dụng; chưa thử nhiều bản cùng ghi vào một database.

## Chạy lại

Cần Docker. Chạy một vòng:

```powershell
./mvnw test "-Dtest=OrderConcurrencyTest"
```
