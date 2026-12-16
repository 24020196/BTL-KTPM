-- Dedicated benchmark seed for TN4 (Gatekeeper Edge Isolation, 5 GlobalFilters & Kaggle Parity).
-- Kept separate from src/main/resources/db/seed.sql (demo data), tn1-seed.sql, and tn3-seed.sql.
-- All synthetic accounts use demo password ByteMeDemo!2026 (BCrypt hash).
-- Idempotent reset: safe to run repeatedly before each TN4 round on MySQL 8.4.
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

-- 1 ADMIN + 2 EMPLOYEE + 55 checkout CUSTOMERs (50..500 VUs) + 20 login-target CUSTOMERs = 78 users.
-- Dynamic k6 registrations use 099xxxxxxx phones to avoid colliding with seeded 090*/094* numbers.
INSERT INTO `users`
    (`id`, `full_name`, `email`, `phone`, `password_hash`, `role`, `status`, `created_at`, `updated_at`)
VALUES
    (1, 'Quản trị ByteMe', 'admin@byteme.example', '0900000001', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'ADMIN', 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (2, 'Nguyễn Minh Hương', 'huong.employee@byteme.example', '0900000002', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'EMPLOYEE', 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (3, 'Trần Quốc Nam', 'nam.employee@byteme.example', '0900000003', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'EMPLOYEE', 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (4, 'TN4 Customer 01', 'tn4.customer01@byteme.example', '0940000001', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (5, 'TN4 Customer 02', 'tn4.customer02@byteme.example', '0940000002', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (6, 'TN4 Customer 03', 'tn4.customer03@byteme.example', '0940000003', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (7, 'TN4 Customer 04', 'tn4.customer04@byteme.example', '0940000004', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (8, 'TN4 Customer 05', 'tn4.customer05@byteme.example', '0940000005', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (9, 'TN4 Customer 06', 'tn4.customer06@byteme.example', '0940000006', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (10, 'TN4 Customer 07', 'tn4.customer07@byteme.example', '0940000007', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (11, 'TN4 Customer 08', 'tn4.customer08@byteme.example', '0940000008', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (12, 'TN4 Customer 09', 'tn4.customer09@byteme.example', '0940000009', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (13, 'TN4 Customer 10', 'tn4.customer10@byteme.example', '0940000010', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (14, 'TN4 Customer 11', 'tn4.customer11@byteme.example', '0940000011', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (15, 'TN4 Customer 12', 'tn4.customer12@byteme.example', '0940000012', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (16, 'TN4 Customer 13', 'tn4.customer13@byteme.example', '0940000013', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (17, 'TN4 Customer 14', 'tn4.customer14@byteme.example', '0940000014', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (18, 'TN4 Customer 15', 'tn4.customer15@byteme.example', '0940000015', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (19, 'TN4 Customer 16', 'tn4.customer16@byteme.example', '0940000016', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (20, 'TN4 Customer 17', 'tn4.customer17@byteme.example', '0940000017', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (21, 'TN4 Customer 18', 'tn4.customer18@byteme.example', '0940000018', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (22, 'TN4 Customer 19', 'tn4.customer19@byteme.example', '0940000019', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (23, 'TN4 Customer 20', 'tn4.customer20@byteme.example', '0940000020', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (24, 'TN4 Customer 21', 'tn4.customer21@byteme.example', '0940000021', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (25, 'TN4 Customer 22', 'tn4.customer22@byteme.example', '0940000022', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (26, 'TN4 Customer 23', 'tn4.customer23@byteme.example', '0940000023', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (27, 'TN4 Customer 24', 'tn4.customer24@byteme.example', '0940000024', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (28, 'TN4 Customer 25', 'tn4.customer25@byteme.example', '0940000025', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (29, 'TN4 Customer 26', 'tn4.customer26@byteme.example', '0940000026', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (30, 'TN4 Customer 27', 'tn4.customer27@byteme.example', '0940000027', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (31, 'TN4 Customer 28', 'tn4.customer28@byteme.example', '0940000028', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (32, 'TN4 Customer 29', 'tn4.customer29@byteme.example', '0940000029', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (33, 'TN4 Customer 30', 'tn4.customer30@byteme.example', '0940000030', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (34, 'TN4 Customer 31', 'tn4.customer31@byteme.example', '0940000031', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (35, 'TN4 Customer 32', 'tn4.customer32@byteme.example', '0940000032', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (36, 'TN4 Customer 33', 'tn4.customer33@byteme.example', '0940000033', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (37, 'TN4 Customer 34', 'tn4.customer34@byteme.example', '0940000034', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (38, 'TN4 Customer 35', 'tn4.customer35@byteme.example', '0940000035', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (39, 'TN4 Customer 36', 'tn4.customer36@byteme.example', '0940000036', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (40, 'TN4 Customer 37', 'tn4.customer37@byteme.example', '0940000037', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (41, 'TN4 Customer 38', 'tn4.customer38@byteme.example', '0940000038', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (42, 'TN4 Customer 39', 'tn4.customer39@byteme.example', '0940000039', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (43, 'TN4 Customer 40', 'tn4.customer40@byteme.example', '0940000040', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (44, 'TN4 Customer 41', 'tn4.customer41@byteme.example', '0940000041', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (45, 'TN4 Customer 42', 'tn4.customer42@byteme.example', '0940000042', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (46, 'TN4 Customer 43', 'tn4.customer43@byteme.example', '0940000043', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (47, 'TN4 Customer 44', 'tn4.customer44@byteme.example', '0940000044', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (48, 'TN4 Customer 45', 'tn4.customer45@byteme.example', '0940000045', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (49, 'TN4 Customer 46', 'tn4.customer46@byteme.example', '0940000046', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (50, 'TN4 Customer 47', 'tn4.customer47@byteme.example', '0940000047', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (51, 'TN4 Customer 48', 'tn4.customer48@byteme.example', '0940000048', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (52, 'TN4 Customer 49', 'tn4.customer49@byteme.example', '0940000049', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (53, 'TN4 Customer 50', 'tn4.customer50@byteme.example', '0940000050', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (54, 'TN4 Customer 51', 'tn4.customer51@byteme.example', '0940000051', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (55, 'TN4 Customer 52', 'tn4.customer52@byteme.example', '0940000052', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (56, 'TN4 Customer 53', 'tn4.customer53@byteme.example', '0940000053', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (57, 'TN4 Customer 54', 'tn4.customer54@byteme.example', '0940000054', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (58, 'TN4 Customer 55', 'tn4.customer55@byteme.example', '0940000055', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (59, 'TN4 Login Target 01', 'tn4.login01@byteme.example', '0941000001', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (60, 'TN4 Login Target 02', 'tn4.login02@byteme.example', '0941000002', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (61, 'TN4 Login Target 03', 'tn4.login03@byteme.example', '0941000003', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (62, 'TN4 Login Target 04', 'tn4.login04@byteme.example', '0941000004', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (63, 'TN4 Login Target 05', 'tn4.login05@byteme.example', '0941000005', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (64, 'TN4 Login Target 06', 'tn4.login06@byteme.example', '0941000006', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (65, 'TN4 Login Target 07', 'tn4.login07@byteme.example', '0941000007', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (66, 'TN4 Login Target 08', 'tn4.login08@byteme.example', '0941000008', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (67, 'TN4 Login Target 09', 'tn4.login09@byteme.example', '0941000009', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (68, 'TN4 Login Target 10', 'tn4.login10@byteme.example', '0941000010', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (69, 'TN4 Login Target 11', 'tn4.login11@byteme.example', '0941000011', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (70, 'TN4 Login Target 12', 'tn4.login12@byteme.example', '0941000012', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (71, 'TN4 Login Target 13', 'tn4.login13@byteme.example', '0941000013', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (72, 'TN4 Login Target 14', 'tn4.login14@byteme.example', '0941000014', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (73, 'TN4 Login Target 15', 'tn4.login15@byteme.example', '0941000015', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (74, 'TN4 Login Target 16', 'tn4.login16@byteme.example', '0941000016', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (75, 'TN4 Login Target 17', 'tn4.login17@byteme.example', '0941000017', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (76, 'TN4 Login Target 18', 'tn4.login18@byteme.example', '0941000018', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (77, 'TN4 Login Target 19', 'tn4.login19@byteme.example', '0941000019', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00'),
    (78, 'TN4 Login Target 20', 'tn4.login20@byteme.example', '0941000020', '$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW', 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00');

INSERT INTO `categories`
    (`id`, `name`, `description`, `created_at`, `updated_at`)
VALUES
    (1, 'Phở và bún', 'Các món phở, bún nước và bún trộn.', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (2, 'Cơm', 'Các món cơm phần.', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (3, 'Bánh mì', 'Bánh mì với nhiều loại nhân.', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (4, 'Thức uống', 'Trà, cà phê và sữa đậu nành.', '2026-09-01 00:00:00', '2026-09-01 00:00:00');

-- High stock (50,000 each) ensures 500 VU / 3m full run never runs out of stock; food 4 is reserved for ADMIN PUT updates.
INSERT INTO `foods`
    (`id`, `category_id`, `name`, `description`, `price`, `image_url`, `stock_quantity`, `status`, `created_at`, `updated_at`)
VALUES
    (1, 1, 'Phở bò tái', 'Món nền kiểm thử TN4 #1.', 65000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (2, 1, 'Phở gà', 'Món nền kiểm thử TN4 #2.', 60000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (3, 1, 'Bún chả Hà Nội', 'Món nền kiểm thử TN4 #3.', 70000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (4, 3, 'Bánh mì bò', 'Món phụ dành riêng cho thao tác PUT /api/foods/4 của ADMIN trong TN4.', 35000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (5, 2, 'Cơm tấm sườn', 'Món nền kiểm thử TN4 #5.', 55000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00'),
    (6, 4, 'Trà đào', 'Món nền kiểm thử TN4 #6.', 25000.00, NULL, 50000, 'ACTIVE', '2026-09-01 00:00:00', '2026-09-01 00:00:00');

-- carts, cart_items, orders, order_items intentionally left empty (0 rows) before each TN4 run.
COMMIT;
