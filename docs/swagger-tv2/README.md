# ByteMe · Kiểm thử Swagger UI trên Google Chrome

**18/18 thao tác đạt** trên 12 đường dẫn. Trong 30 yêu cầu gửi từ Swagger UI, 27 yêu cầu thành công và 3 yêu cầu trả đúng lỗi dự kiến.

TV2 thực hiện ngày 16/12/2026 trên mã nguồn `6766604`. Playwright mở Chrome 159 trên Windows ở kích thước 1536 × 730 CSS px. Swagger UI tải [đặc tả OpenAPI](../../src/main/resources/static/openapi.yaml) qua Gatekeeper, kết nối backend, MySQL 8.4 và Redis 7 trong môi trường Docker riêng.

## Kết quả

| Nhóm | Đạt | Nội dung đã kiểm tra |
| --- | ---: | --- |
| Auth | 2/2 | Đăng ký và cấp JWT cho các vai trò thử nghiệm |
| Food | 6/6 | Danh sách, tìm kiếm, xem chi tiết, tạo, cập nhật và ngừng bán |
| Cart | 4/4 | Xem giỏ, thêm món, đổi số lượng và xóa dòng |
| Order | 6/6 | Đặt, xem, lọc, hủy, xác nhận và cập nhật trạng thái |

- Đơn 1009 làm tồn kho giảm từ 10 xuống 8. Giỏ trống sau khi đặt và tồn kho trở lại 10 sau khi hủy.
- Nhân viên xác nhận đơn 1010, chuyển sang `PROCESSING` rồi `COMPLETED`.
- Ba tình huống lỗi gồm thiếu JWT khi xem giỏ (401), khách hàng tạo món (403) và truy vấn món đã ngừng bán (404).
- Giao diện hiển thị đúng tiếng Việt. Không ghi nhận tràn ngang toàn trang hay ngoại lệ JavaScript chưa xử lý ở kích thước đã thử.

Bộ kiểm thử API [test-endpoints.py](../../scripts/test-endpoints.py) chạy riêng đạt 196/196 kiểm tra, gồm cả dọn dữ liệu thử. Xem [nhật ký TV2](../logs/tv2/changelog.md) để phân biệt các lượt chạy.

## Ảnh minh chứng

[Toàn trang](00-overview.png) · [Hộp thoại Authorize](00-authorize.png) · [Biểu mẫu tạo món](00-food-form.png)

Chọn tên thao tác để xem ảnh. Các vùng che bảo vệ thông tin xác thực. Để xem dạng thư viện, mở `index.html` bằng trình duyệt sau khi tải cả thư mục.

| Lượt | Thao tác | HTTP |
| ---: | --- | ---: |
| 1 | [Đăng ký khách hàng](01-registerCustomer-201.png) | 201 |
| 2 | [Truy cập giỏ khi chưa đăng nhập](02-getCurrentCart-401.png) | 401 |
| 3 | [Đăng nhập quản trị viên](03-issueAccessToken-200.png) | 200 |
| 4 | [Tạo món](04-createFood-201.png) | 201 |
| 5 | [Sửa giá và tồn kho](05-updateFood-200.png) | 200 |
| 6 | [Xem món sau khi sửa](06-getActiveFood-200.png) | 200 |
| 7 | [Liệt kê món theo danh mục](07-listActiveFoods-200.png) | 200 |
| 8 | [Tìm món theo từ khóa](08-searchActiveFoods-200.png) | 200 |
| 9 | [Đăng nhập khách hàng](09-issueAccessToken-200.png) | 200 |
| 10 | [Khách hàng thử tạo món](10-createFood-403.png) | 403 |
| 11 | [Kiểm tra giỏ ban đầu](11-getCurrentCart-200.png) | 200 |
| 12 | [Thêm món](12-addCartItem-200.png) | 200 |
| 13 | [Sửa số lượng](13-updateCartItem-200.png) | 200 |
| 14 | [Xóa dòng giỏ hàng](14-removeCartItem-200.png) | 200 |
| 15 | [Thêm hai phần để đặt đơn](15-addCartItem-200.png) | 200 |
| 16 | [Đặt đơn thứ nhất](16-createOrder-201.png) | 201 |
| 17 | [Kiểm tra còn 8 phần](17-getActiveFood-200.png) | 200 |
| 18 | [Xem đơn vừa tạo](18-getOrder-200.png) | 200 |
| 19 | [Kiểm tra giỏ trống sau đặt đơn](19-getCurrentCart-200.png) | 200 |
| 20 | [Hủy đơn thứ nhất](20-cancelOrder-200.png) | 200 |
| 21 | [Kiểm tra đã hoàn đủ 10 phần](21-getActiveFood-200.png) | 200 |
| 22 | [Thêm món cho đơn tiếp theo](22-addCartItem-200.png) | 200 |
| 23 | [Đặt đơn thứ hai](23-createOrder-201.png) | 201 |
| 24 | [Đăng nhập nhân viên](24-issueAccessToken-200.png) | 200 |
| 25 | [Lọc danh sách đơn chờ xác nhận](25-listOrders-200.png) | 200 |
| 26 | [Xác nhận đơn](26-confirmOrder-200.png) | 200 |
| 27 | [Chuyển sang PROCESSING](27-updateOrderStatus-200.png) | 200 |
| 28 | [Chuyển sang COMPLETED](28-updateOrderStatus-200.png) | 200 |
| 29 | [Ngừng bán món](29-deactivateFood-204.png) | 204 |
| 30 | [Tra cứu món đã ngừng bán](30-getActiveFood-404.png) | 404 |
