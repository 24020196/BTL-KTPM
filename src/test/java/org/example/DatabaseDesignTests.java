package org.example;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class DatabaseDesignTests {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("byteme_database_design")
            .withInitScript("db/schema.sql");

    private static final Map<String, Long> COUNTS = Map.of(
            "users", 8L, "categories", 6L, "foods", 18L, "carts", 5L,
            "cart_items", 6L, "orders", 8L, "order_items", 16L);
    private static final Map<String, String> SNAPSHOTS = Map.of(
            "foods", "SELECT id, category_id, price, stock_quantity, status FROM foods ORDER BY id",
            "cart_items", "SELECT * FROM cart_items ORDER BY id",
            "order_items", "SELECT * FROM order_items ORDER BY id");
    private static DriverManagerDataSource dataSource;
    private static JdbcTemplate db;
    @BeforeAll
    static void loadSampleData() {
        dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        db = new JdbcTemplate(dataSource);
        runScript("db/seed.sql");
    }

    @Test
    void sampleDataHasExpectedCountsAndHistoricalTotals() {
        Map<Long, BigDecimal> expectedTotals = Map.of(
                1001L, new BigDecimal("180000.00"), 1002L, new BigDecimal("77000.00"),
                1003L, new BigDecimal("126000.00"), 1004L, new BigDecimal("130000.00"),
                1005L, new BigDecimal("152000.00"), 1006L, new BigDecimal("90000.00"),
                1007L, new BigDecimal("110000.00"), 1008L, new BigDecimal("125000.00"));
        expectedTotals.forEach((id, amount) -> assertEquals(0, amount.compareTo(total(id))));
        COUNTS.forEach((table, count) -> assertEquals(count,
                db.queryForObject("SELECT COUNT(*) FROM " + table, Long.class), table));
        assertEquals(Set.of("CUSTOMER", "EMPLOYEE", "ADMIN"), values("SELECT DISTINCT role FROM users"));
        assertEquals(Set.of("PENDING", "CONFIRMED", "PROCESSING", "SHIPPING", "COMPLETED", "CANCELLED"),
                values("SELECT DISTINCT status FROM orders"));
        assertEquals(Set.of("1002:CONFIRMED", "1003:PROCESSING", "1005:COMPLETED", "1006:CANCELLED"),
                values("SELECT CONCAT(id, ':', status) FROM orders WHERE order_type = 'DINE_IN'"));
        assertEquals(Set.of("1001:PENDING", "1004:SHIPPING", "1007:COMPLETED", "1008:PENDING"),
                values("SELECT CONCAT(id, ':', status) FROM orders WHERE order_type = 'DELIVERY'"));
    }

    @Test
    void demoPasswordsAreBcryptHashes() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        for (String hash : db.queryForList("SELECT password_hash FROM users", String.class)) {
            assertEquals(60, hash.length());
            assertTrue(encoder.matches("ByteMeDemo!2026", hash));
            assertFalse(encoder.matches("wrong-password", hash));
        }
    }

    @Test
    void namesAndAccountIdentifiersCannotBeDuplicated() {
        rollback(jdbc -> {
            reject(jdbc, "UPDATE users SET email = UPPER('admin@byteme.example') WHERE id = 2");
            reject(jdbc, "UPDATE users SET phone = '0900000001' WHERE id = 2");
            reject(jdbc, "INSERT INTO categories (name) VALUES ('CƠM')");
            reject(jdbc, "UPDATE categories SET name = 'CƠM' WHERE id = 3");
            reject(jdbc, """
                    INSERT INTO foods (category_id, name, price)
                    SELECT 2, UPPER(name), price FROM foods WHERE id = 1
                    """);
            jdbc.update("INSERT INTO categories (name) VALUES ('Com')");
        });
    }

    @Test
    void cartLinesAndReferencesStayConsistent() {
        rollback(jdbc -> {
            reject(jdbc, "INSERT INTO carts (user_id) VALUES (4)");
            reject(jdbc, "INSERT INTO cart_items (cart_id, food_id, quantity) VALUES (1, 1, 1)");
            reject(jdbc, """
                    INSERT INTO order_items (order_id, food_id, food_name, unit_price, quantity)
                    SELECT order_id, food_id, food_name, unit_price, quantity FROM order_items WHERE id = 1
                    """);
            reject(jdbc, "UPDATE foods SET category_id = 9223372036854775807 WHERE id = 1");
            reject(jdbc, "UPDATE cart_items SET food_id = 9223372036854775807 WHERE id = 1");
            reject(jdbc, "UPDATE orders SET user_id = 9223372036854775807 WHERE id = 1001");
            reject(jdbc, "DELETE FROM foods WHERE id = 1");
            reject(jdbc, "DELETE FROM orders WHERE id = 1001");
            jdbc.update("DELETE FROM carts WHERE id = 1");
            assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM cart_items WHERE cart_id = 1", Long.class));
            assertEquals(3L, jdbc.queryForObject("SELECT COUNT(*) FROM cart_items", Long.class));
            assertEquals(16L, jdbc.queryForObject("SELECT COUNT(*) FROM order_items", Long.class));
        });
    }

    @Test
    void invalidUserEnumsAndMissingOrderTypeAreRejected() {
        rollback(jdbc -> {
            for (String sql : List.of(
                    "UPDATE users SET role = 'customer' WHERE id = 4",
                    "UPDATE users SET role = 'MANAGER' WHERE id = 4",
                    "UPDATE users SET status = 'UNKNOWN' WHERE id = 4",
                    "UPDATE orders SET order_type = NULL WHERE id = 1001")) {
                reject(jdbc, sql);
            }
        });
    }

    @Test
    void orderTypeIsExplicitAndSupportedPaymentsAreAccepted() {
        rollback(jdbc -> {
            reject(jdbc, """
                    INSERT INTO orders (user_id, recipient_name, shipping_phone, shipping_address, payment_method)
                    VALUES (4, 'Demo recipient', '0900000004', 'Demo address', 'COD')
                    """);
            for (String method : List.of("CASH", "BANK_TRANSFER")) {
                jdbc.update("""
                        INSERT INTO orders (user_id, order_type, table_number, payment_method)
                        VALUES (4, 'DINE_IN', 'B01', ?)
                        """, method);
            }
            for (String method : List.of("COD", "BANK_TRANSFER")) {
                jdbc.update("""
                        INSERT INTO orders (user_id, order_type, recipient_name, shipping_phone, shipping_address, payment_method)
                        VALUES (4, 'DELIVERY', 'Demo recipient', '0900000004', 'Demo address', ?)
                        """, method);
            }
            long orderId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            assertEquals(0, total(orderId).signum());
            jdbc.update("""
                    INSERT INTO order_items (order_id, food_id, food_name, unit_price, quantity)
                    VALUES (?, 1, 'Tên lúc đặt', 12345.50, 2)
                    """, orderId);
            assertEquals(0, new BigDecimal("24691.00").compareTo(total(orderId)));
        });
    }

    @Test
    void totalsFollowItemChangesWithoutUpdatingTheHeader() {
        rollback(jdbc -> {
            BigDecimal oldTotal = total(1001);
            jdbc.update("UPDATE order_items SET quantity = quantity + 1 WHERE id = 1");
            assertEquals(0, oldTotal.add(new BigDecimal("65000.00")).compareTo(total(1001)));
            jdbc.update("DELETE FROM order_items WHERE id = 1");
            assertEquals(0, oldTotal.subtract(new BigDecimal("130000.00")).compareTo(total(1001)));
        });
    }

    @Test
    void changingTheMenuPreservesOrderSnapshotsAndTotals() {
        rollback(jdbc -> {
            List<Map<String, Object>> items = jdbc.queryForList("SELECT * FROM order_items ORDER BY id");
            BigDecimal oldTotal = total(1001);
            jdbc.update("UPDATE foods SET name = 'Tên món mới', price = price + 1000 WHERE id = 1");
            assertEquals(items, jdbc.queryForList("SELECT * FROM order_items ORDER BY id"));
            assertEquals(oldTotal, total(1001));
        });
    }

    @Test
    void schemaCanBeRerunWithoutChangingData() {
        var before = snapshots();
        runScript("db/schema.sql");
        assertEquals(before, snapshots());
        assertEquals(0, new BigDecimal("180000.00").compareTo(total(1001)));
    }

    @Test
    void sampleDataCannotBeLoadedTwice() {
        var before = snapshots();
        assertThrows(DataAccessException.class, () -> runScript("db/seed.sql"));
        assertEquals(before, snapshots());
        COUNTS.forEach((table, count) -> assertEquals(count,
                db.queryForObject("SELECT COUNT(*) FROM " + table, Long.class), table));
    }

    @Test
    void phase2SchemaConstraintsAndIndexesAreEnforced() {
        rollback(jdbc -> {
            assertEquals(0L, jdbc.queryForObject("SELECT version FROM foods WHERE id = 1", Long.class));
            assertEquals(0L, jdbc.queryForObject("SELECT cart_revision FROM carts WHERE id = 1", Long.class));
            assertEquals(0L, jdbc.queryForObject("SELECT version FROM orders WHERE id = 1001", Long.class));

            reject(jdbc, "UPDATE foods SET stock_quantity = -1 WHERE id = 1");

            jdbc.update("""
                    INSERT INTO idempotency_keys (user_id, operation, idempotency_key, request_hash, status, expires_at)
                    VALUES (4, 'CHECKOUT', 'key-1', REPEAT('a', 64), 'PROCESSING', NOW(6))
                    """);
            reject(jdbc, """
                    INSERT INTO idempotency_keys (user_id, operation, idempotency_key, request_hash, status, expires_at)
                    VALUES (4, 'CHECKOUT', 'key-1', REPEAT('b', 64), 'PROCESSING', NOW(6))
                    """);
            reject(jdbc, """
                    INSERT INTO idempotency_keys (user_id, operation, idempotency_key, request_hash, status, expires_at)
                    VALUES (4, 'CHECKOUT', 'key-2', REPEAT('a', 64), 'FAILED', NOW(6))
                    """);
        });

        Set<String> indexes = values("""
                SELECT DISTINCT INDEX_NAME
                FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE()
                """);
        assertTrue(indexes.containsAll(Set.of(
                "idx_foods_status_category_id",
                "idx_foods_status_id",
                "idx_orders_status_type_created_id",
                "idx_orders_user_created_id",
                "idx_idempotency_expires_at"
        )));
    }

    @Test
    void phase2UpgradeScriptsApplyCleanlyToPhase1Schema() {
        String rootUrl = String.format("jdbc:mysql://%s:%d/?serverTimezone=UTC",
                MYSQL.getHost(), MYSQL.getFirstMappedPort());
        JdbcTemplate rootJdbc = new JdbcTemplate(new DriverManagerDataSource(rootUrl, "root", MYSQL.getPassword()));
        String tempDb = "byteme_upgrade_check";
        rootJdbc.execute("DROP DATABASE IF EXISTS `" + tempDb + "`");
        rootJdbc.execute("CREATE DATABASE `" + tempDb + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci");

        try {
            String upgradeUrl = String.format("jdbc:mysql://%s:%d/%s?serverTimezone=UTC",
                    MYSQL.getHost(), MYSQL.getFirstMappedPort(), tempDb);
            DriverManagerDataSource upgradeDs = new DriverManagerDataSource(upgradeUrl, "root", MYSQL.getPassword());
            JdbcTemplate upgradeJdbc = new JdbcTemplate(upgradeDs);

            for (String ddl : List.of(
                    """
                    CREATE TABLE `users` (
                        `id` BIGINT NOT NULL AUTO_INCREMENT,
                        `full_name` VARCHAR(150) NOT NULL,
                        `email` VARCHAR(254) NOT NULL,
                        `phone` VARCHAR(20) NOT NULL,
                        `password_hash` VARCHAR(60) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
                        `role` VARCHAR(20) COLLATE utf8mb4_0900_as_cs NOT NULL DEFAULT 'CUSTOMER',
                        `status` VARCHAR(20) COLLATE utf8mb4_0900_as_cs NOT NULL DEFAULT 'ACTIVE',
                        `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
                        PRIMARY KEY (`id`),
                        CONSTRAINT `uq_users_email` UNIQUE (`email`),
                        CONSTRAINT `uq_users_phone` UNIQUE (`phone`)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci
                    """,
                    """
                    CREATE TABLE `categories` (
                        `id` BIGINT NOT NULL AUTO_INCREMENT,
                        `name` VARCHAR(100) NOT NULL,
                        `description` VARCHAR(500) NULL,
                        `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
                        PRIMARY KEY (`id`),
                        CONSTRAINT `uq_categories_name` UNIQUE (`name`)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci
                    """,
                    """
                    CREATE TABLE `foods` (
                        `id` BIGINT NOT NULL AUTO_INCREMENT,
                        `category_id` BIGINT NOT NULL,
                        `name` VARCHAR(150) NOT NULL,
                        `description` TEXT NULL,
                        `price` DECIMAL(15,2) NOT NULL,
                        `image_url` VARCHAR(2048) NULL,
                        `stock_quantity` INT NOT NULL DEFAULT 0,
                        `status` VARCHAR(20) COLLATE utf8mb4_0900_as_cs NOT NULL DEFAULT 'ACTIVE',
                        `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
                        PRIMARY KEY (`id`),
                        CONSTRAINT `uq_foods_name` UNIQUE (`name`),
                        CONSTRAINT `fk_foods_category` FOREIGN KEY (`category_id`) REFERENCES `categories` (`id`)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci
                    """,
                    """
                    CREATE TABLE `carts` (
                        `id` BIGINT NOT NULL AUTO_INCREMENT,
                        `user_id` BIGINT NOT NULL,
                        `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
                        PRIMARY KEY (`id`),
                        CONSTRAINT `uq_carts_user` UNIQUE (`user_id`),
                        CONSTRAINT `fk_carts_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci
                    """,
                    """
                    CREATE TABLE `cart_items` (
                        `id` BIGINT NOT NULL AUTO_INCREMENT,
                        `cart_id` BIGINT NOT NULL,
                        `food_id` BIGINT NOT NULL,
                        `quantity` INT NOT NULL,
                        `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
                        PRIMARY KEY (`id`),
                        CONSTRAINT `uq_cart_items_cart_food` UNIQUE (`cart_id`, `food_id`),
                        CONSTRAINT `fk_cart_items_cart` FOREIGN KEY (`cart_id`) REFERENCES `carts` (`id`) ON DELETE CASCADE,
                        CONSTRAINT `fk_cart_items_food` FOREIGN KEY (`food_id`) REFERENCES `foods` (`id`)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci
                    """,
                    """
                    CREATE TABLE `orders` (
                        `id` BIGINT NOT NULL AUTO_INCREMENT,
                        `user_id` BIGINT NOT NULL,
                        `status` VARCHAR(20) COLLATE utf8mb4_0900_as_cs NOT NULL DEFAULT 'PENDING',
                        `order_type` VARCHAR(20) COLLATE utf8mb4_0900_as_cs NOT NULL,
                        `table_number` VARCHAR(20) NULL,
                        `recipient_name` VARCHAR(150) NULL,
                        `shipping_phone` VARCHAR(20) NULL,
                        `shipping_address` VARCHAR(500) NULL,
                        `payment_method` VARCHAR(20) COLLATE utf8mb4_0900_as_cs NOT NULL,
                        `note` VARCHAR(500) NULL,
                        `confirmed_by` BIGINT NULL,
                        `confirmed_at` DATETIME(6) NULL,
                        `cancelled_at` DATETIME(6) NULL,
                        `completed_at` DATETIME(6) NULL,
                        `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
                        PRIMARY KEY (`id`),
                        CONSTRAINT `fk_orders_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
                        CONSTRAINT `fk_orders_confirmed_by` FOREIGN KEY (`confirmed_by`) REFERENCES `users` (`id`)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci
                    """,
                    """
                    CREATE TABLE `order_items` (
                        `id` BIGINT NOT NULL AUTO_INCREMENT,
                        `order_id` BIGINT NOT NULL,
                        `food_id` BIGINT NOT NULL,
                        `food_name` VARCHAR(150) NOT NULL,
                        `unit_price` DECIMAL(15,2) NOT NULL,
                        `quantity` INT NOT NULL,
                        `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        PRIMARY KEY (`id`),
                        CONSTRAINT `uq_order_items_order_food` UNIQUE (`order_id`, `food_id`),
                        CONSTRAINT `fk_order_items_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`),
                        CONSTRAINT `fk_order_items_food` FOREIGN KEY (`food_id`) REFERENCES `foods` (`id`)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci
                    """
            )) {
                upgradeJdbc.execute(ddl);
            }

            new ResourceDatabasePopulator(
                    new ClassPathResource("db/upgrades/01_p2_order_concurrency_idempotency.sql"),
                    new ClassPathResource("db/upgrades/02_p2_menu_query_indexes.sql")
            ).execute(upgradeDs);

            Set<String> columns = Set.copyOf(upgradeJdbc.queryForList("""
                    SELECT CONCAT(TABLE_NAME, '.', COLUMN_NAME)
                    FROM information_schema.COLUMNS
                    WHERE TABLE_SCHEMA = ?
                    """, String.class, tempDb));
            assertTrue(columns.containsAll(Set.of("foods.version", "carts.cart_revision", "orders.version")));

            Integer idempotencyTableCount = upgradeJdbc.queryForObject("""
                    SELECT COUNT(*) FROM information_schema.TABLES
                    WHERE TABLE_SCHEMA = ? AND TABLE_NAME = 'idempotency_keys'
                    """, Integer.class, tempDb);
            assertEquals(1, idempotencyTableCount);

            Set<String> upgradedIndexes = Set.copyOf(upgradeJdbc.queryForList("""
                    SELECT DISTINCT INDEX_NAME
                    FROM information_schema.STATISTICS
                    WHERE TABLE_SCHEMA = ?
                    """, String.class, tempDb));
            assertTrue(upgradedIndexes.containsAll(Set.of(
                    "idx_foods_status_category_id",
                    "idx_foods_status_id",
                    "idx_orders_status_type_created_id",
                    "idx_orders_user_created_id",
                    "idx_idempotency_expires_at"
            )));
        } finally {
            rootJdbc.execute("DROP DATABASE IF EXISTS `" + tempDb + "`");
        }
    }

    private static void runScript(String path) {
        new ResourceDatabasePopulator(new ClassPathResource(path)).execute(dataSource);
    }

    private static Map<String, List<Map<String, Object>>> snapshots() {
        Map<String, List<Map<String, Object>>> result = new HashMap<>();
        SNAPSHOTS.forEach((table, sql) -> result.put(table, db.queryForList(sql)));
        return result;
    }

    private static Set<String> values(String sql) {
        return Set.copyOf(db.queryForList(sql, String.class));
    }

    private static BigDecimal total(long orderId) {
        return db.queryForObject("SELECT COALESCE(SUM(unit_price * quantity), 0) FROM order_items WHERE order_id = ?",
                BigDecimal.class, orderId);
    }

    private static void rollback(Consumer<JdbcTemplate> action) {
        new TransactionTemplate(new DataSourceTransactionManager(dataSource)).executeWithoutResult(status -> {
            status.setRollbackOnly();
            action.accept(db);
        });
    }

    private static void reject(JdbcTemplate jdbc, String sql, Object... arguments) {
        DataAccessException failure = assertThrows(DataAccessException.class, () -> jdbc.update(sql, arguments), sql);
        SQLException cause = assertInstanceOf(SQLException.class, failure.getMostSpecificCause());
        assertTrue((cause.getSQLState() != null && cause.getSQLState().startsWith("23"))
                || Set.of(3819, 1265, 1364, 1366).contains(cause.getErrorCode()), failure.getMessage());
    }
}
