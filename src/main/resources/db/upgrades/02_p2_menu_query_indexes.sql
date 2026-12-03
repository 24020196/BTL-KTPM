-- ByteMe Phase 2 (TV2): Composite indexes for menu query & order listing.
-- Target: existing MySQL 8.4 databases created from Phase 1 schema.sql. Times are UTC.
SET NAMES utf8mb4 COLLATE utf8mb4_0900_as_ci;
SET time_zone = '+00:00';

CREATE INDEX `idx_foods_status_category_id` ON `foods` (`status`, `category_id`, `id`);
CREATE INDEX `idx_foods_status_id` ON `foods` (`status`, `id`);

CREATE INDEX `idx_orders_status_type_created_id` ON `orders` (`status`, `order_type`, `created_at`, `id`);
CREATE INDEX `idx_orders_user_created_id` ON `orders` (`user_id`, `created_at`, `id`);
