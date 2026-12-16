-- Dedicated benchmark seed for TN3 (Auth Resilience: Bulkhead, Rate Limiting & Load Shedding).
-- Kept separate from src/main/resources/db/seed.sql (demo data) and tn1-seed.sql.
-- All synthetic accounts use demo password ByteMeDemo!2026 (BCrypt hash).
-- Idempotent reset: safe to run repeatedly before each TN3 round on MySQL 8.4.
SET NAMES utf8mb4 COLLATE utf8mb4_0900_as_ci;
SET time_zone = '+00:00';

-- TRUNCATE triggers implicit commit in MySQL, so run table cleanup before START TRANSACTION.
SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE `order_items`;
TRUNCATE TABLE `orders`;
TRUNCATE TABLE `cart_items`;
TRUNCATE TABLE `carts`;
TRUNCATE TABLE `foods`;
TRUNCATE TABLE `categories`;
TRUNCATE TABLE `users`;
SET FOREIGN_KEY_CHECKS = 1;

START TRANSACTION;

-- 1 ADMIN + 2 EMPLOYEE + 15 background CUSTOMERs (orders & 403 metrics check) + 20 login-test CUSTOMERs = 38 users.
-- Dynamic k6 registrations use 098xxxxxxx phones to avoid colliding with seeded 090*/093* numbers.
INSERT INTO `users`
    (`id`, `full_name`, `email`, `phone`, `password_hash`, `role`, `status`, `created_at`, `updated_at`)
VALUES
    (1, 'Quản trị ByteMe', 'admin@byteme.example', '0900000001', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'ADMIN', 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (2, 'Nguyễn Minh Hương', 'huong.employee@byteme.example', '0900000002', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'EMPLOYEE', 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (3, 'Trần Quốc Nam', 'nam.employee@byteme.example', '0900000003', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'EMPLOYEE', 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (4, 'TN3 Customer 01', 'tn3.customer01@byteme.example', '0930000001', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (5, 'TN3 Customer 02', 'tn3.customer02@byteme.example', '0930000002', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (6, 'TN3 Customer 03', 'tn3.customer03@byteme.example', '0930000003', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (7, 'TN3 Customer 04', 'tn3.customer04@byteme.example', '0930000004', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (8, 'TN3 Customer 05', 'tn3.customer05@byteme.example', '0930000005', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (9, 'TN3 Customer 06', 'tn3.customer06@byteme.example', '0930000006', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (10, 'TN3 Customer 07', 'tn3.customer07@byteme.example', '0930000007', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (11, 'TN3 Customer 08', 'tn3.customer08@byteme.example', '0930000008', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (12, 'TN3 Customer 09', 'tn3.customer09@byteme.example', '0930000009', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (13, 'TN3 Customer 10', 'tn3.customer10@byteme.example', '0930000010', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (14, 'TN3 Customer 11', 'tn3.customer11@byteme.example', '0930000011', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (15, 'TN3 Customer 12', 'tn3.customer12@byteme.example', '0930000012', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (16, 'TN3 Customer 13', 'tn3.customer13@byteme.example', '0930000013', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (17, 'TN3 Customer 14', 'tn3.customer14@byteme.example', '0930000014', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (18, 'TN3 Customer 15', 'tn3.customer15@byteme.example', '0930000015', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (19, 'TN3 Login Target 01', 'tn3.login01@byteme.example', '0931000001', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (20, 'TN3 Login Target 02', 'tn3.login02@byteme.example', '0931000002', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (21, 'TN3 Login Target 03', 'tn3.login03@byteme.example', '0931000003', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (22, 'TN3 Login Target 04', 'tn3.login04@byteme.example', '0931000004', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (23, 'TN3 Login Target 05', 'tn3.login05@byteme.example', '0931000005', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (24, 'TN3 Login Target 06', 'tn3.login06@byteme.example', '0931000006', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (25, 'TN3 Login Target 07', 'tn3.login07@byteme.example', '0931000007', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (26, 'TN3 Login Target 08', 'tn3.login08@byteme.example', '0931000008', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (27, 'TN3 Login Target 09', 'tn3.login09@byteme.example', '0931000009', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (28, 'TN3 Login Target 10', 'tn3.login10@byteme.example', '0931000010', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (29, 'TN3 Login Target 11', 'tn3.login11@byteme.example', '0931000011', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (30, 'TN3 Login Target 12', 'tn3.login12@byteme.example', '0931000012', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (31, 'TN3 Login Target 13', 'tn3.login13@byteme.example', '0931000013', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (32, 'TN3 Login Target 14', 'tn3.login14@byteme.example', '0931000014', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (33, 'TN3 Login Target 15', 'tn3.login15@byteme.example', '0931000015', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (34, 'TN3 Login Target 16', 'tn3.login16@byteme.example', '0931000016', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (35, 'TN3 Login Target 17', 'tn3.login17@byteme.example', '0931000017', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (36, 'TN3 Login Target 18', 'tn3.login18@byteme.example', '0931000018', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (37, 'TN3 Login Target 19', 'tn3.login19@byteme.example', '0931000019', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (38, 'TN3 Login Target 20', 'tn3.login20@byteme.example', '0931000020', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00');

INSERT INTO `categories`
    (`id`, `name`, `description`, `created_at`, `updated_at`)
VALUES
    (1, 'Phở và bún', 'Các món phở, bún nước và bún trộn.', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (2, 'Cơm', 'Các món cơm phần.', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (3, 'Bánh mì', 'Bánh mì với nhiều loại nhân.', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (4, 'Thức uống', 'Trà, cà phê và sữa đậu nành.', '2026-09-01 00:00:00', '2026-09-01 00:00:00');

-- High stock (50,000 each) ensures background POST /api/orders isolates auth-storm effects instead of running out of stock.
INSERT INTO `foods`
    (`id`, `category_id`, `name`, `description`, `price`, `image_url`, `stock_quantity`, `status`, `created_at`, `updated_at`)
VALUES
    (1, 1, 'Phở bò tái', 'Món nền kiểm thử TN3 #1.', 65000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (2, 1, 'Phở gà', 'Món nền kiểm thử TN3 #2.', 60000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (3, 1, 'Bún chả Hà Nội', 'Món nền kiểm thử TN3 #3.', 70000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (4, 3, 'Bánh mì bò', 'Món nền kiểm thử TN3 #4.', 35000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (5, 2, 'Cơm tấm sườn', 'Món nền kiểm thử TN3 #5.', 55000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (6, 4, 'Trà đào', 'Món nền kiểm thử TN3 #6.', 25000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00');

-- carts, cart_items, orders, order_items intentionally left empty (0 rows) before each TN3 run.
COMMIT;
