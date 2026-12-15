-- Dedicated benchmark seed for TN1 (Concurrency, Lock Ordering & Single-Layer DB Retry).
-- Kept separate from src/main/resources/db/seed.sql (demo data with pre-existing carts).
-- All synthetic accounts use demo password ByteMeDemo!2026 (BCrypt hash).
-- Idempotent reset: safe to run repeatedly before each TN1 round on MySQL 8.4.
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

INSERT INTO `users`
    (`id`, `full_name`, `email`, `phone`, `password_hash`, `role`, `status`, `created_at`, `updated_at`)
VALUES
    (1, 'Quản trị ByteMe', 'admin@byteme.example', '0900000001', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'ADMIN', 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (2, 'Nguyễn Minh Hương', 'huong.employee@byteme.example', '0900000002', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'EMPLOYEE', 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (3, 'Trần Quốc Nam', 'nam.employee@byteme.example', '0900000003', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'EMPLOYEE', 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (4, 'TN1 Customer 01', 'tn1.customer01@byteme.example', '0910000001', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (5, 'TN1 Customer 02', 'tn1.customer02@byteme.example', '0910000002', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (6, 'TN1 Customer 03', 'tn1.customer03@byteme.example', '0910000003', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (7, 'TN1 Customer 04', 'tn1.customer04@byteme.example', '0910000004', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (8, 'TN1 Customer 05', 'tn1.customer05@byteme.example', '0910000005', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (9, 'TN1 Customer 06', 'tn1.customer06@byteme.example', '0910000006', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (10, 'TN1 Customer 07', 'tn1.customer07@byteme.example', '0910000007', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (11, 'TN1 Customer 08', 'tn1.customer08@byteme.example', '0910000008', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (12, 'TN1 Customer 09', 'tn1.customer09@byteme.example', '0910000009', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (13, 'TN1 Customer 10', 'tn1.customer10@byteme.example', '0910000010', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (14, 'TN1 Customer 11', 'tn1.customer11@byteme.example', '0910000011', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (15, 'TN1 Customer 12', 'tn1.customer12@byteme.example', '0910000012', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (16, 'TN1 Customer 13', 'tn1.customer13@byteme.example', '0910000013', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (17, 'TN1 Customer 14', 'tn1.customer14@byteme.example', '0910000014', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (18, 'TN1 Customer 15', 'tn1.customer15@byteme.example', '0910000015', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (19, 'TN1 Customer 16', 'tn1.customer16@byteme.example', '0910000016', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (20, 'TN1 Customer 17', 'tn1.customer17@byteme.example', '0910000017', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (21, 'TN1 Customer 18', 'tn1.customer18@byteme.example', '0910000018', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (22, 'TN1 Customer 19', 'tn1.customer19@byteme.example', '0910000019', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (23, 'TN1 Customer 20', 'tn1.customer20@byteme.example', '0910000020', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (24, 'TN1 Customer 21', 'tn1.customer21@byteme.example', '0910000021', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (25, 'TN1 Customer 22', 'tn1.customer22@byteme.example', '0910000022', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (26, 'TN1 Customer 23', 'tn1.customer23@byteme.example', '0910000023', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (27, 'TN1 Customer 24', 'tn1.customer24@byteme.example', '0910000024', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (28, 'TN1 Customer 25', 'tn1.customer25@byteme.example', '0910000025', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (29, 'TN1 Customer 26', 'tn1.customer26@byteme.example', '0910000026', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (30, 'TN1 Customer 27', 'tn1.customer27@byteme.example', '0910000027', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (31, 'TN1 Customer 28', 'tn1.customer28@byteme.example', '0910000028', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (32, 'TN1 Customer 29', 'tn1.customer29@byteme.example', '0910000029', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (33, 'TN1 Customer 30', 'tn1.customer30@byteme.example', '0910000030', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (34, 'TN1 Customer 31', 'tn1.customer31@byteme.example', '0910000031', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (35, 'TN1 Customer 32', 'tn1.customer32@byteme.example', '0910000032', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (36, 'TN1 Customer 33', 'tn1.customer33@byteme.example', '0910000033', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (37, 'TN1 Customer 34', 'tn1.customer34@byteme.example', '0910000034', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (38, 'TN1 Customer 35', 'tn1.customer35@byteme.example', '0910000035', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (39, 'TN1 Customer 36', 'tn1.customer36@byteme.example', '0910000036', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (40, 'TN1 Customer 37', 'tn1.customer37@byteme.example', '0910000037', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (41, 'TN1 Customer 38', 'tn1.customer38@byteme.example', '0910000038', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (42, 'TN1 Customer 39', 'tn1.customer39@byteme.example', '0910000039', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (43, 'TN1 Customer 40', 'tn1.customer40@byteme.example', '0910000040', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (44, 'TN1 Customer 41', 'tn1.customer41@byteme.example', '0910000041', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (45, 'TN1 Customer 42', 'tn1.customer42@byteme.example', '0910000042', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (46, 'TN1 Customer 43', 'tn1.customer43@byteme.example', '0910000043', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (47, 'TN1 Customer 44', 'tn1.customer44@byteme.example', '0910000044', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (48, 'TN1 Customer 45', 'tn1.customer45@byteme.example', '0910000045', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (49, 'TN1 Customer 46', 'tn1.customer46@byteme.example', '0910000046', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (50, 'TN1 Customer 47', 'tn1.customer47@byteme.example', '0910000047', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (51, 'TN1 Customer 48', 'tn1.customer48@byteme.example', '0910000048', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (52, 'TN1 Customer 49', 'tn1.customer49@byteme.example', '0910000049', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (53, 'TN1 Customer 50', 'tn1.customer50@byteme.example', '0910000050', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (54, 'TN1 Customer 51', 'tn1.customer51@byteme.example', '0910000051', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (55, 'TN1 Customer 52', 'tn1.customer52@byteme.example', '0910000052', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (56, 'TN1 Customer 53', 'tn1.customer53@byteme.example', '0910000053', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (57, 'TN1 Customer 54', 'tn1.customer54@byteme.example', '0910000054', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (58, 'TN1 Customer 55', 'tn1.customer55@byteme.example', '0910000055', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00');

INSERT INTO `categories`
    (`id`, `name`, `description`, `created_at`, `updated_at`)
VALUES
    (1, 'Phở và bún', 'Các món phở, bún nước và bún trộn.', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (2, 'Cơm', 'Các món cơm phần.', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (3, 'Bánh mì', 'Bánh mì với nhiều loại nhân.', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (4, 'Thức uống', 'Trà, cà phê và sữa đậu nành.', '2026-09-01 00:00:00', '2026-09-01 00:00:00');

INSERT INTO `foods`
    (`id`, `category_id`, `name`, `description`, `price`, `image_url`, `stock_quantity`, `status`, `created_at`, `updated_at`)
VALUES
    (1, 1, 'Phở bò tái', 'Món nóng tranh chấp TN1 #1.', 65000.00, NULL, 150, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (2, 1, 'Phở gà', 'Món nóng tranh chấp TN1 #2.', 60000.00, NULL, 150, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (3, 1, 'Bún chả Hà Nội', 'Món nóng tranh chấp TN1 #3.', 70000.00, NULL, 150, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (4, 3, 'Bánh mì bò', 'Món phụ dành riêng cho thao tác bật/tắt trạng thái ADMIN trong TN1.', 35000.00, NULL, 100, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (5, 2, 'Cơm tấm sườn', 'Món nền kiểm thử TN1 #1.', 55000.00, NULL, 200, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (6, 4, 'Trà đào', 'Món nền kiểm thử TN1 #2.', 25000.00, NULL, 200, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00');

-- carts, cart_items, orders, order_items intentionally left empty (0 rows) before each TN1 run.
COMMIT;
