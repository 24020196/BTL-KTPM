-- ByteMe Phase 2 (TV1): Order concurrency, optimistic version columns, stock check & idempotency_keys.
-- Target: existing MySQL 8.4 databases created from Phase 1 schema.sql. Times are UTC.
SET NAMES utf8mb4 COLLATE utf8mb4_0900_as_ci;
SET time_zone = '+00:00';

ALTER TABLE `foods`
    ADD COLUMN `version` BIGINT NOT NULL DEFAULT 0 AFTER `status`,
    ADD CONSTRAINT `ck_foods_stock_non_negative` CHECK (`stock_quantity` >= 0);

ALTER TABLE `carts`
    ADD COLUMN `cart_revision` BIGINT NOT NULL DEFAULT 0 AFTER `user_id`;

ALTER TABLE `orders`
    ADD COLUMN `version` BIGINT NOT NULL DEFAULT 0 AFTER `completed_at`;

CREATE TABLE IF NOT EXISTS `idempotency_keys` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT NOT NULL,
    `operation` VARCHAR(40) COLLATE utf8mb4_0900_as_cs NOT NULL,
    `idempotency_key` VARCHAR(128) COLLATE utf8mb4_0900_as_cs NOT NULL,
    `request_hash` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    `status` VARCHAR(20) COLLATE utf8mb4_0900_as_cs NOT NULL DEFAULT 'PROCESSING',
    `order_id` BIGINT NULL,
    `response_status` INT NULL,
    `response_body` JSON NULL,
    `expires_at` DATETIME(6) NOT NULL,
    `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`id`),
    CONSTRAINT `uq_idempotency_user_op_key` UNIQUE (`user_id`, `operation`, `idempotency_key`),
    CONSTRAINT `ck_idempotency_status` CHECK (`status` IN ('PROCESSING', 'COMPLETED')),
    CONSTRAINT `fk_idempotency_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_idempotency_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX `idx_idempotency_expires_at` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;
