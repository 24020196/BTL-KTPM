package org.example;

import static org.example.OrderServiceTest.CUSTOMER;
import static org.example.OrderServiceTest.dineIn;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.example.dto.FoodRequest;
import org.example.service.FoodService;
import org.example.service.OrderService;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Toàn luồng: HTTP đọc thực đơn, nghiệp vụ ghi thật, cache bật, MySQL và Redis thật.
 * TTL đặt dài để một lần đọc ra dữ liệu mới chỉ có thể do evict, không phải do key hết hạn.
 */
@SpringBootTest(properties = {
        "byteme.cache.enabled=true",
        "byteme.cache.meta-ttl-seconds=600",
        "byteme.cache.meta-jitter-seconds=0",
        "byteme.cache.stock-ttl-seconds=600",
        "spring.jpa.properties.hibernate.generate_statistics=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MenuCacheAndQueryTest {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("menu_cache_e2e").withInitScript("db/schema.sql");
    @Container static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource static void containers(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
        properties.add("spring.data.redis.host", REDIS::getHost);
        properties.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        TestAuthKeys.register(properties);
    }

    @Autowired MockMvc http;
    @Autowired JdbcTemplate db;
    @Autowired StringRedisTemplate redis;
    @Autowired OrderService orders;
    @Autowired FoodService foods;
    @Autowired TransactionTemplate transactions;
    @Autowired EntityManagerFactory entityManagers;
    @Autowired io.micrometer.core.instrument.MeterRegistry meters;
    private final ObjectMapper json = new ObjectMapper();

    private void freshData() {
        for (String table : List.of("idempotency_keys", "order_items", "orders", "cart_items", "carts", "foods", "categories", "users"))
            db.update("DELETE FROM " + table);
        new ResourceDatabasePopulator(new ClassPathResource("db/seed.sql"))
                .execute(Objects.requireNonNull(db.getDataSource()));
        redis.execute((org.springframework.data.redis.core.RedisCallback<Object>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
    }

    /** Tổng lượt tra metadata (danh sách + chi tiết) theo kết quả, cộng dồn từ lúc ứng dụng khởi động. */
    private double metaCount(String result) {
        return meters.find("byteme.menu.cache").tag("result", result).counters().stream()
                .filter(c -> "meta_list".equals(c.getId().getTag("kind")) || "meta_detail".equals(c.getId().getTag("kind")))
                .mapToDouble(io.micrometer.core.instrument.Counter::count).sum();
    }

    @Test @Order(1) void secondReadRunsNoSqlAndReturnsTheSameJson() throws Exception {
        freshData();
        long category = db.queryForObject("SELECT category_id FROM foods WHERE id = 1", Long.class);
        List<String> urls = List.of("/api/foods", "/api/foods?categoryId=" + category, "/api/foods/1");
        var statistics = entityManagers.unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        double missBefore = metaCount("miss"), hitBefore = metaCount("hit");
        var cold = List.of(body(urls.get(0)), body(urls.get(1)), body(urls.get(2)));
        assertTrue(statistics.getPrepareStatementCount() > 0, "bộ đếm SQL phải hoạt động");
        // Lần đầu: 2 danh sách và 1 chi tiết đều không có trong cache.
        assertEquals(3.0, metaCount("miss") - missBefore);
        assertEquals(0.0, metaCount("hit") - hitBefore);
        statistics.clear();
        missBefore = metaCount("miss");
        var warm = List.of(body(urls.get(0)), body(urls.get(1)), body(urls.get(2)));

        assertEquals(0, statistics.getPrepareStatementCount());
        // Lần hai: cả 3 đều trúng cache, không thêm lượt miss nào.
        assertEquals(3.0, metaCount("hit") - hitBefore);
        assertEquals(0.0, metaCount("miss") - missBefore);
        assertEquals(cold, warm);
        // Đối chứng cho kịch bản 5: Redis sống thì health là 200.
        assertEquals(200, http.perform(get("/actuator/health")).andReturn().getResponse().getStatus());
    }

    @Test @Order(2) void rolledBackWritesLeaveTheCacheUntouched() throws Exception {
        freshData();
        String before = body("/api/foods");
        String beforeDetail = body("/api/foods/1");
        Set<String> keys = redis.keys("byteme:menu:*");

        transactions.executeWithoutResult(status -> {
            foods.updateFood(1L, request(new BigDecimal("99000.00")));
            orders.create(CUSTOMER, dineIn());
            status.setRollbackOnly();
        });

        assertEquals(keys, redis.keys("byteme:menu:*"));
        assertNull(redis.opsForValue().get("byteme:menu:meta:version"));
        assertEquals(before, body("/api/foods"));
        assertEquals(beforeDetail, body("/api/foods/1"));
    }

    @Test @Order(3) void checkoutAndCancellationShowTheNewStockOnTheNextRead() throws Exception {
        freshData();
        int original = listed(1).get("stockQuantity").asInt();
        assertEquals(original, detail(1).get("stockQuantity").asInt());

        var order = orders.create(CUSTOMER, dineIn());
        int remaining = db.queryForObject("SELECT stock_quantity FROM foods WHERE id = 1", Integer.class);
        assertTrue(remaining < original);
        // Chi tiết món thấy tồn kho mới ngay vì evictStock xóa stock:{foodId}; stock:all được giữ ấm tránh bão xóa.
        assertEquals(remaining, detail(1).get("stockQuantity").asInt());
        assertTrue(Boolean.TRUE.equals(redis.hasKey(org.example.shared.api.RedisKeys.MENU_STOCK_ALL)));
        redis.delete(org.example.shared.api.RedisKeys.MENU_STOCK_ALL);
        assertEquals(remaining, listed(1).get("stockQuantity").asInt());

        orders.cancel(CUSTOMER, order.id());
        assertEquals(original, detail(1).get("stockQuantity").asInt());
        redis.delete(org.example.shared.api.RedisKeys.MENU_STOCK_ALL);
        assertEquals(original, listed(1).get("stockQuantity").asInt());
    }

    @Test @Order(4) void adminPriceChangeAndStopSellingAreVisibleImmediately() throws Exception {
        freshData();
        listed(1);
        detail(1);

        foods.updateFood(1L, request(new BigDecimal("99000.00")));
        assertEquals(0, new BigDecimal("99000").compareTo(listed(1).get("price").decimalValue()));
        assertEquals(0, new BigDecimal("99000").compareTo(detail(1).get("price").decimalValue()));

        foods.deleteFood(1L);
        assertNull(listed(1));
        assertEquals(404, http.perform(get("/api/foods/1")).andReturn().getResponse().getStatus());

        // Penetration protection: lặp lại 404 trúng sentinel ở Redis với 0 SQL.
        var statistics = entityManagers.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        assertEquals(404, http.perform(get("/api/foods/1")).andReturn().getResponse().getStatus());
        assertEquals(0, statistics.getPrepareStatementCount());
    }

    /** Chạy cuối vì tắt hẳn Redis. */
    @Test @Order(5) void menuAndCheckoutKeepWorkingWhenRedisStops() throws Exception {
        freshData();
        String before = body("/api/foods");
        REDIS.stop();

        assertTimeout(Duration.ofSeconds(15), () -> {
            assertEquals(before, body("/api/foods"));
            detail(1);
            var order = orders.create(CUSTOMER, dineIn());
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM orders WHERE id = ?", Integer.class, order.id()));
        });
        int remaining = db.queryForObject("SELECT stock_quantity FROM foods WHERE id = 1", Integer.class);
        assertEquals(remaining, detail(1).get("stockQuantity").asInt());
        // Redis chỉ là cache: Redis chết không được làm ứng dụng bị coi là không khỏe.
        assertEquals(200, http.perform(get("/actuator/health")).andReturn().getResponse().getStatus());
    }

    private FoodRequest request(BigDecimal price) {
        return db.queryForObject("SELECT category_id, name FROM foods WHERE id = 1",
                (row, number) -> new FoodRequest(row.getLong(1), row.getString(2), null, price, null, null, null));
    }

    private String body(String url) throws Exception {
        var response = http.perform(get(url)).andReturn().getResponse();
        assertEquals(200, response.getStatus(), url);
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private JsonNode detail(long id) throws Exception {
        return json.readTree(body("/api/foods/" + id));
    }

    private JsonNode listed(long id) throws Exception {
        for (JsonNode food : json.readTree(body("/api/foods"))) {
            if (food.get("id").asLong() == id) return food;
        }
        return null;
    }
}
