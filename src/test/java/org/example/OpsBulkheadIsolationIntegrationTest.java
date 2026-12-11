package org.example;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.example.platform.config.BulkheadDataSourceConfiguration.DualPoolRegistry;
import org.example.platform.web.TrafficLaneBulkheadFilter;
import org.example.service.TokenIssuer;
import org.example.shared.api.AuthenticatedUser;
import org.example.shared.api.ErrorCodes;
import org.example.shared.api.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * E2E verification on real Tomcat + Testcontainers MySQL 8.4 proving that:
 * 1) Dual HikariCP pools (byteme-public-pool & byteme-ops-pool) and staff JWT TTL are active.
 * 2) Even when public-pool & customer search/write lanes are saturated with 503 SERVICE_OVERLOADED,
 *    EMPLOYEE and ADMIN operations continue returning 200 OK with 0 permit leaks.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
class OpsBulkheadIsolationIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ops_bulkhead_isolation")
            .withInitScript("db/schema.sql");

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("byteme.bulkhead.lanes.enabled", () -> "true");
        registry.add("byteme.bulkhead.lanes.search-max-in-flight", () -> "2");
        registry.add("byteme.bulkhead.lanes.customer-write-max-in-flight", () -> "2");
        registry.add("byteme.bulkhead.lanes.retry-after-seconds", () -> "2");
        registry.add("byteme.bulkhead.datasource.dual-pool-enabled", () -> "true");
        registry.add("byteme.bulkhead.datasource.public-max-pool-size", () -> "2");
        registry.add("byteme.bulkhead.datasource.ops-max-pool-size", () -> "2");
        registry.add("byteme.bulkhead.datasource.connection-timeout-ms", () -> "1200");
        registry.add("auth.ttl-seconds", () -> "5400");
        registry.add("auth.staff-ttl-seconds", () -> "28800");
        registry.add("byteme.gateway.enforce-internal-auth", () -> "false");
        TestAuthKeys.register(registry);
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate db;

    @Autowired
    ObjectMapper json;

    @Autowired
    TokenIssuer tokens;

    @Autowired
    DualPoolRegistry dualPoolRegistry;

    @Autowired
    MeterRegistry meters;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private static boolean seeded;

    @BeforeEach
    void seedOnce() {
        if (!seeded) {
            new ResourceDatabasePopulator(new ClassPathResource("db/seed.sql"))
                    .execute(Objects.requireNonNull(db.getDataSource()));
            seeded = true;
        }
    }

    @Test
    void dualPoolsAndStaffTtlAreConfiguredAndExposedViaActuator() throws Exception {
        assertEquals("byteme-public-pool", dualPoolRegistry.publicPool().getPoolName());
        assertEquals(2, dualPoolRegistry.publicPool().getMaximumPoolSize());
        assertEquals("byteme-ops-pool", dualPoolRegistry.opsPool().getPoolName());
        assertEquals(2, dualPoolRegistry.opsPool().getMaximumPoolSize());

        // Real login verifies staff gets 28800s (8h) while customer gets 5400s (90m).
        HttpResponse<String> empLogin = postJson(
                "/api/auth/token",
                null,
                json.writeValueAsString(Map.of(
                        "email", "huong.employee@byteme.example",
                        "password", "ByteMeDemo!2026")));
        assertEquals(200, empLogin.statusCode());
        assertEquals(28800L, json.readTree(empLogin.body()).path("expiresIn").asLong());

        HttpResponse<String> custLogin = postJson(
                "/api/auth/token",
                null,
                json.writeValueAsString(Map.of(
                        "email", "an.customer@byteme.example",
                        "password", "ByteMeDemo!2026")));
        assertEquals(200, custLogin.statusCode());
        assertEquals(5400L, json.readTree(custLogin.body()).path("expiresIn").asLong());

        String adminToken = tokens.issue(new AuthenticatedUser("1", Role.ADMIN)).value();
        assertEquals(
                2.0,
                readMetric("hikaricp.connections.max", "pool:byteme-public-pool", adminToken),
                0.0001);
        assertEquals(
                2.0,
                readMetric("hikaricp.connections.max", "pool:byteme-ops-pool", adminToken),
                0.0001);
    }

    @Test
    void employeeAndAdminStayHealthyWhenPublicPoolAndCustomerLanesAreSaturated() throws Exception {
        String customerToken = tokens.issue(new AuthenticatedUser("4", Role.CUSTOMER)).value();
        String employeeToken = tokens.issue(new AuthenticatedUser("2", Role.EMPLOYEE)).value();
        String adminToken = tokens.issue(new AuthenticatedUser("1", Role.ADMIN)).value();

        // Phase A: Saturate byteme-public-pool completely (2/2 connections held) and verify EMPLOYEE/ADMIN stay 200 OK.
        try (Connection held1 = dualPoolRegistry.publicPool().getConnection();
             Connection held2 = dualPoolRegistry.publicPool().getConnection()) {
            assertNotNull(held1);
            assertNotNull(held2);

            HttpResponse<String> empRes = get("/api/orders?status=PENDING&page=0&size=20", employeeToken);
            assertEquals(200, empRes.statusCode(), "EMPLOYEE order list must use byteme-ops-pool and stay 200");

            HttpResponse<String> adminUpdate = putJson(
                    "/api/foods/2",
                    adminToken,
                    json.writeValueAsString(Map.of(
                            "categoryId", 1,
                            "name", "Phở gà",
                            "description", "Phở gà ta với hành lá và lá chanh.",
                            "price", 60000.00,
                            "stockQuantity", 45,
                            "status", "ACTIVE")));
            assertEquals(200, adminUpdate.statusCode(), "ADMIN food update must use byteme-ops-pool and stay 200");
        }

        // Phase B: Concurrent customer search + cart burst triggering 503 SERVICE_OVERLOADED while EMPLOYEE/ADMIN run concurrently.
        int searchWorkers = 12;
        int writeWorkers = 10;
        int empWorkers = 6;
        int adminWorkers = 4;
        var barrier = new CyclicBarrier(searchWorkers + writeWorkers + empWorkers + adminWorkers);

        List<HttpResponse<String>> customerResponses = new ArrayList<>();
        List<HttpResponse<String>> opsResponses = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(searchWorkers + writeWorkers + empWorkers + adminWorkers)) {
            List<Future<HttpResponse<String>>> custFutures = new ArrayList<>();
            for (int i = 0; i < searchWorkers; i++) {
                custFutures.add(pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return get("/api/foods/search?q=pho", null);
                }));
            }
            for (int i = 0; i < writeWorkers; i++) {
                custFutures.add(pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return postJson(
                            "/api/cart/items",
                            customerToken,
                            json.writeValueAsString(Map.of("foodId", 1, "quantity", 1)));
                }));
            }

            List<Future<HttpResponse<String>>> opsFutures = new ArrayList<>();
            for (int i = 0; i < empWorkers; i++) {
                opsFutures.add(pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return get("/api/orders?page=0&size=20", employeeToken);
                }));
            }
            for (int i = 0; i < adminWorkers; i++) {
                opsFutures.add(pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return get("/actuator/metrics/" + TrafficLaneBulkheadFilter.METRIC_ACTIVE, adminToken);
                }));
            }

            for (Future<HttpResponse<String>> f : custFutures) {
                customerResponses.add(f.get(30, TimeUnit.SECONDS));
            }
            for (Future<HttpResponse<String>> f : opsFutures) {
                opsResponses.add(f.get(30, TimeUnit.SECONDS));
            }
        }

        for (HttpResponse<String> ops : opsResponses) {
            assertEquals(200, ops.statusCode(), "Ops traffic must remain 200 OK under customer burst: " + ops.body());
        }

        int count503 = 0;
        for (HttpResponse<String> res : customerResponses) {
            assertNotEquals(500, res.statusCode(), "Customer burst must not return 500: " + res.body());
            if (res.statusCode() == 503) {
                count503++;
                assertNotNull(res.headers().firstValue("Retry-After").orElse(null));
                assertTrue(res.headers().firstValue("Cache-Control").orElse("").contains("no-store"));
                assertEquals(ErrorCodes.SERVICE_OVERLOADED, json.readTree(res.body()).path("code").asText());
            }
        }
        assertTrue(count503 > 0, "Expected customer lane bulkhead to shed excess burst with 503 SERVICE_OVERLOADED");

        assertEquals(
                0.0,
                readMetric(
                        TrafficLaneBulkheadFilter.METRIC_ACTIVE,
                        "lane:" + TrafficLaneBulkheadFilter.LANE_SEARCH,
                        adminToken),
                0.0001);
        assertEquals(
                0.0,
                readMetric(
                        TrafficLaneBulkheadFilter.METRIC_ACTIVE,
                        "lane:" + TrafficLaneBulkheadFilter.LANE_CUSTOMER_WRITE,
                        adminToken),
                0.0001);
        // Làn ops phải đọc thẳng từ registry: gọi /actuator/metrics bằng token ADMIN
        // thì chính request đó đang nằm trong làn ops, gauge sẽ không bao giờ về 0.
        assertEquals(0.0, awaitIdleLane(TrafficLaneBulkheadFilter.LANE_OPS), 0.0001);
        double totalRejected = readMetric(
                TrafficLaneBulkheadFilter.METRIC_REJECTED,
                "lane:" + TrafficLaneBulkheadFilter.LANE_SEARCH,
                adminToken)
                + readMetric(
                TrafficLaneBulkheadFilter.METRIC_REJECTED,
                "lane:" + TrafficLaneBulkheadFilter.LANE_CUSTOMER_WRITE,
                adminToken);
        assertTrue(totalRejected >= count503);
    }

    private HttpResponse<String> get(String path, String bearerToken) throws Exception {
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .GET();
        if (bearerToken != null) {
            req.header("Authorization", "Bearer " + bearerToken);
        }
        return http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> postJson(String path, String bearerToken, String body) throws Exception {
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (bearerToken != null) {
            req.header("Authorization", "Bearer " + bearerToken);
        }
        return http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> putJson(String path, String bearerToken, String body) throws Exception {
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (bearerToken != null) {
            req.header("Authorization", "Bearer " + bearerToken);
        }
        return http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    /** Chờ tối đa 5 giây vì filter giảm bộ đếm sau khi client đã nhận response. */
    private double awaitIdleLane(String lane) throws InterruptedException {
        var gauge = meters.get(TrafficLaneBulkheadFilter.METRIC_ACTIVE).tag("lane", lane).gauge();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (gauge.value() > 0 && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
        return gauge.value();
    }

    private double readMetric(String metricName, String tagFilter, String adminToken) throws Exception {
        String path = "/actuator/metrics/" + metricName
                + (tagFilter != null ? "?tag=" + tagFilter : "");
        HttpResponse<String> res = get(path, adminToken);
        assertEquals(200, res.statusCode(), "Failed reading metric " + path + ": " + res.body());
        JsonNode root = json.readTree(res.body());
        return root.path("measurements").get(0).path("value").asDouble();
    }
}
