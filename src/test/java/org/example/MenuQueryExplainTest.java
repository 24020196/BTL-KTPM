package org.example;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * EXPLAIN ANALYZE cho query thực đơn và danh sách đơn trên MySQL 8.4; báo cáo ghi ra target/phase2-explain.txt.
 * "Không index" dùng IGNORE INDEX trên cùng dữ liệu. Giá trị viết thẳng vào SQL, giống Connector/J mặc định
 * (prepared statement phía client).
 */
@Testcontainers
class MenuQueryExplainTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4").withDatabaseName("menu_explain");

    private static final String NO_FOOD_INDEX = " IGNORE INDEX (idx_foods_status_category_id, idx_foods_status_id)";
    private static final String NO_ORDER_INDEX =
            " IGNORE INDEX (idx_orders_status_type_created_id, idx_orders_user_created_id)";

    private final StringBuilder report = new StringBuilder();
    private JdbcTemplate db;

    @Test void explainMenuAndOrderQueries() throws IOException {
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
        db = new JdbcTemplate(dataSource);
        for (int category = 1; category <= 6; category++) {
            db.update("INSERT INTO categories (id, name) VALUES (?, ?)", category, "Danh muc " + category);
        }

        addFoods(1, 36);
        measureFoods("36 món (cỡ quán thật)");
        addFoods(37, 20_000);
        measureFoods("20.000 món");

        addOrders();
        measureOrders();

        Files.writeString(Path.of("target", "phase2-explain.txt"), report.toString(), StandardCharsets.UTF_8);
    }

    /** 6 danh mục chia đều, 1/10 số món ngừng bán. */
    private void addFoods(int from, int to) {
        for (int start = from; start <= to; start += 1000) {
            db.update("""
                    INSERT INTO foods (id, category_id, name, description, price, stock_quantity, status)
                    WITH RECURSIVE n(i) AS (SELECT ? UNION ALL SELECT i + 1 FROM n WHERE i < ?)
                    SELECT i, 1 + (i % 6), CONCAT('Mon ', i), REPEAT('mo ta ', 20), 30000, 100,
                           IF(i % 10 = 0, 'INACTIVE', 'ACTIVE')
                    FROM n""", start, Math.min(start + 999, to));
        }
        db.execute("ANALYZE TABLE foods");
    }

    private void measureFoods(String size) {
        section("Thực đơn: " + size);
        String oldAll = "SELECT * FROM foods%s WHERE status = 'ACTIVE' AND (NULL IS NULL OR category_id = NULL) ORDER BY id";
        String newAll = "SELECT * FROM foods%s WHERE status = 'ACTIVE' ORDER BY id";
        String oldCategory = "SELECT * FROM foods%s WHERE status = 'ACTIVE' AND (3 IS NULL OR category_id = 3) ORDER BY id";
        String newCategory = "SELECT * FROM foods%s WHERE status = 'ACTIVE' AND category_id = 3 ORDER BY id";
        compare("Tất cả, query cũ", oldAll, NO_FOOD_INDEX);
        compare("Tất cả, query tách", newAll, NO_FOOD_INDEX);
        compare("Theo danh mục, query cũ", oldCategory, NO_FOOD_INDEX);
        compare("Theo danh mục, query tách", newCategory, NO_FOOD_INDEX);
        assertEquals(ids(oldAll.formatted("")), ids(newAll.formatted("")));
        assertEquals(ids(oldCategory.formatted("")), ids(newCategory.formatted("")));
    }

    /** 500 khách, 100.000 đơn; phần lớn đã hoàn tất, ít đơn đang chờ. */
    private void addOrders() {
        db.update("""
                INSERT INTO users (id, full_name, email, phone, password_hash)
                WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 500)
                SELECT i, CONCAT('Khach ', i), CONCAT('k', i, '@explain.example'), CONCAT('09', LPAD(i, 8, '0')),
                       CONCAT('$2b$10$', REPEAT('a', 53))
                FROM n""");
        for (int start = 1; start <= 100_000; start += 1000) {
            db.update("""
                    INSERT INTO orders (user_id, status, order_type, table_number, payment_method, created_at, updated_at)
                    WITH RECURSIVE n(i) AS (SELECT ? UNION ALL SELECT i + 1 FROM n WHERE i < ?)
                    SELECT 1 + (i % 500),
                           CASE WHEN i % 50 = 0 THEN 'PENDING' WHEN i % 20 = 0 THEN 'CANCELLED' ELSE 'COMPLETED' END,
                           'DINE_IN', 'B1', 'CASH',
                           TIMESTAMP('2026-01-01') + INTERVAL i MINUTE, TIMESTAMP('2026-01-01') + INTERVAL i MINUTE
                    FROM n""", start, start + 999);
        }
        db.execute("ANALYZE TABLE orders");
    }

    private void measureOrders() {
        section("Đơn hàng: 100.000 đơn, 500 khách, trang 20 dòng");
        String every = "status IN ('PENDING','CONFIRMED','PREPARING','READY','DELIVERING','COMPLETED','CANCELLED')";
        String page = " ORDER BY created_at DESC, id DESC LIMIT 20";
        compare("Khách xem đơn của mình",
                "SELECT * FROM orders%s WHERE (7 IS NULL OR user_id = 7) AND " + every + page, NO_ORDER_INDEX);
        compare("Nhân viên lọc đơn đang chờ",
                "SELECT * FROM orders%s WHERE status IN ('PENDING')" + page, NO_ORDER_INDEX);
        compare("Nhân viên lọc đơn chờ tại bàn",
                "SELECT * FROM orders%s WHERE order_type = 'DINE_IN' AND status IN ('PENDING')" + page, NO_ORDER_INDEX);
        compare("Nhân viên xem mọi trạng thái", "SELECT * FROM orders%s WHERE " + every + page, NO_ORDER_INDEX);
    }

    /** %s trong query là chỗ đặt IGNORE INDEX. Chạy nháp một lần để dữ liệu đã nằm trong bộ nhớ. */
    private void compare(String title, String query, String ignore) {
        report.append("\n### ").append(title).append('\n');
        for (boolean indexed : new boolean[]{false, true}) {
            String sql = query.formatted(indexed ? "" : ignore);
            db.queryForList(sql);
            report.append(indexed ? "[CÓ index]\n" : "[KHÔNG index]\n")
                    .append(db.queryForObject("EXPLAIN ANALYZE " + sql, String.class)).append('\n');
        }
    }

    private List<Long> ids(String sql) {
        return db.query(sql, (row, number) -> row.getLong("id"));
    }

    private void section(String title) {
        report.append("\n## ").append(title).append('\n');
    }
}
