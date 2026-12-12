-- Dữ liệu cho thí nghiệm index, nạp sau schema Phase 1.
-- Không dùng seed.sql: file đó phục vụ app demo và các test khác.
-- Tham số do run_index.py đặt trước khi chạy file này:
--   @orders        số đơn hàng (10.000 / 100.000 / 1.000.000)
--   @customers     số khách (cố định 2.000: khách quen của một quán)
--   @active_queue  số đơn đang xử lý (cố định 200: hàng đợi của quán không lớn lên theo thời gian)
-- Công thức cố định, không ngẫu nhiên: chạy lại luôn ra cùng dữ liệu.
SET NAMES utf8mb4 COLLATE utf8mb4_0900_as_ci;
SET time_zone = '+00:00';

-- Bảng số 1..1.000.000 để sinh dòng. Dùng bảng thường vì MySQL không cho
-- một bảng TEMPORARY xuất hiện hai lần trong cùng câu lệnh.
CREATE TABLE gen_digits (d INT PRIMARY KEY);
INSERT INTO gen_digits VALUES (0), (1), (2), (3), (4), (5), (6), (7), (8), (9);
CREATE TABLE gen_seq (n INT PRIMARY KEY);
INSERT INTO gen_seq
SELECT 1 + a.d + 10 * b.d + 100 * c.d + 1000 * d.d + 10000 * e.d + 100000 * f.d
FROM gen_digits a, gen_digits b, gen_digits c, gen_digits d, gen_digits e, gen_digits f;

-- Khách hàng. Mật khẩu là chuỗi giả đúng định dạng bcrypt, không đăng nhập được.
INSERT INTO users (id, full_name, email, phone, password_hash, role, status)
SELECT n, CONCAT('Khach ', n), CONCAT('khach', n, '@index.example'), CONCAT('09', LPAD(n, 8, '0')),
       CONCAT('$2b$10$', REPEAT('a', 53)), 'CUSTOMER', 'ACTIVE'
FROM gen_seq WHERE n <= @customers;

-- Thực đơn cỡ quán thật: 6 danh mục, 36 món, cứ 10 món có 1 món ngừng bán.
INSERT INTO categories (id, name)
SELECT n, CONCAT('Danh muc ', n) FROM gen_seq WHERE n <= 6;

INSERT INTO foods (id, category_id, name, description, price, stock_quantity, status)
SELECT n, 1 + n % 6, CONCAT('Mon ', n), REPEAT('mo ta ', 20), 30000 + 1000 * (n % 50), 100,
       IF(n % 10 = 0, 'INACTIVE', 'ACTIVE')
FROM gen_seq WHERE n <= 36;

-- Đơn hàng, id tăng theo thời gian, mỗi đơn cách nhau 5 phút, đơn mới nhất là ngày 01/12/2026.
-- - Khách: chia đều cho 2.000 khách (7 và 2.000 nguyên tố cùng nhau nên mỗi khách nhận như nhau).
-- - Trạng thái: 200 đơn mới nhất đang xử lý, chia đều 4 trạng thái của hàng đợi nhân viên;
--   đơn cũ hơn: 1/20 bị hủy, còn lại đã hoàn tất.
-- - Loại đơn: 60% ăn tại quán (trả tiền mặt), 40% giao hàng (COD).
INSERT INTO orders (id, user_id, status, order_type, table_number, recipient_name, shipping_phone,
                    shipping_address, payment_method, created_at, updated_at)
SELECT n,
       1 + (n * 7) % @customers,
       CASE
           WHEN n > @orders - @active_queue THEN ELT(1 + n % 4, 'PENDING', 'CONFIRMED', 'PROCESSING', 'SHIPPING')
           WHEN n % 20 = 0 THEN 'CANCELLED'
           ELSE 'COMPLETED'
       END,
       IF(n % 5 < 3, 'DINE_IN', 'DELIVERY'),
       IF(n % 5 < 3, CONCAT('B', 1 + n % 20), NULL),
       IF(n % 5 < 3, NULL, CONCAT('Khach ', 1 + (n * 7) % @customers)),
       IF(n % 5 < 3, NULL, CONCAT('09', LPAD(1 + (n * 7) % @customers, 8, '0'))),
       IF(n % 5 < 3, NULL, CONCAT('So ', n % 300, ' duong Xuan Thuy, Cau Giay, Ha Noi')),
       IF(n % 5 < 3, 'CASH', 'COD'),
       TIMESTAMP('2026-12-01') - INTERVAL (@orders - n) * 5 MINUTE,
       TIMESTAMP('2026-12-01') - INTERVAL (@orders - n) * 5 MINUTE
FROM gen_seq WHERE n <= @orders;

DROP TABLE gen_seq;
DROP TABLE gen_digits;

ANALYZE TABLE users, categories, foods, orders;
