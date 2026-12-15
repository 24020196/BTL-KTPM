package org.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.example.platform.security.BulkheadPasswordHasher;
import org.example.platform.security.ClientIpResolver;
import org.example.platform.security.LoginRateLimiter;
import org.example.platform.web.LoadSheddingFilter;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end resilience tests for Mục 4 (T3.6 / V4) running on a real Tomcat servlet server
 * and MySQL 8.4 Testcontainers: verifies auth floods shed cleanly with 503 AUTH_BUSY,
 * 429 rate limits stay distinct from 503 overload, GET /api/foods stays healthy under flood,
 * and Semaphore permits never leak (verified via /actuator/metrics).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
class AuthResilienceTest {
    private static final String GATEWAY_SECRET = "tv3-resilience-test-secret";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("auth_resilience")
            .withInitScript("db/schema.sql");

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("auth.bcrypt.max-concurrent", () -> "2");
        registry.add("auth.bcrypt.retry-after-seconds", () -> "2");
        registry.add("byteme.load-shedding.auth-max-in-flight", () -> "4");
        registry.add("byteme.load-shedding.retry-after-seconds", () -> "2");
        registry.add("auth.login.ip-limit", () -> "4");
        registry.add("auth.login.email-limit", () -> "4");
        registry.add("auth.register.ip-limit", () -> "3");
        registry.add("byteme.gateway.enforce-internal-auth", () -> "false");
        registry.add("byteme.gateway.trust-forwarded-headers", () -> "true");
        registry.add("byteme.gateway.shared-secret", () -> GATEWAY_SECRET);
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

    private record CallOutcome(int status, String body, String retryAfter, String cacheControl, long durationMs) {}

    @Test
    void authFloodShedsWith503WhileMenuReadsStayHealthyAndZeroPermitsLeak() throws Exception {
        int authWorkers = 24;
        int menuWorkers = 8;
        int menuCallsPerWorker = 3;
        var barrier = new CyclicBarrier(authWorkers + menuWorkers);

        List<CallOutcome> authOutcomes = new ArrayList<>();
        List<CallOutcome> menuOutcomes = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(authWorkers + menuWorkers)) {
            List<Future<CallOutcome>> authFutures = new ArrayList<>();
            for (int i = 0; i < authWorkers; i++) {
                final int idx = i;
                authFutures.add(pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    String clientIp = "198.51.100." + (idx + 1);
                    String payload = json.writeValueAsString(Map.of(
                            "email", "flood-" + idx + "@resilience.example",
                            "password", "Wrong-Password-123"));
                    return postSigned("/api/auth/token", clientIp, payload);
                }));
            }

            List<Future<List<CallOutcome>>> menuFutures = new ArrayList<>();
            for (int i = 0; i < menuWorkers; i++) {
                menuFutures.add(pool.submit((Callable<List<CallOutcome>>) () -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    List<CallOutcome> local = new ArrayList<>();
                    for (int k = 0; k < menuCallsPerWorker; k++) {
                        local.add(get("/api/foods", null));
                    }
                    return local;
                }));
            }

            for (Future<CallOutcome> f : authFutures) {
                authOutcomes.add(f.get(30, TimeUnit.SECONDS));
            }
            for (Future<List<CallOutcome>> f : menuFutures) {
                menuOutcomes.addAll(f.get(30, TimeUnit.SECONDS));
            }
        }

        // Menu reads remain 100% healthy during the auth flood.
        assertEquals(menuWorkers * menuCallsPerWorker, menuOutcomes.size());
        for (CallOutcome menu : menuOutcomes) {
            assertEquals(200, menu.status(), "GET /api/foods must remain 200 under auth flood");
            assertTrue(json.readTree(menu.body()).isArray() && json.readTree(menu.body()).size() > 0);
        }

        // Auth flood sheds excess work with 503 AUTH_BUSY and never falls into 500.
        int count503 = 0;
        int count401 = 0;
        for (CallOutcome auth : authOutcomes) {
            assertNotEquals(500, auth.status(), "Auth flood must never produce 500: " + auth.body());
            if (auth.status() == 503) {
                count503++;
                assertNotNull(auth.retryAfter(), "503 AUTH_BUSY must include Retry-After");
                assertTrue(Long.parseLong(auth.retryAfter()) >= 1L);
                assertNotNull(auth.cacheControl());
                assertTrue(auth.cacheControl().contains("no-store"));
                JsonNode err = json.readTree(auth.body());
                assertEquals(ErrorCodes.AUTH_BUSY, err.path("code").asText());
            } else if (auth.status() == 401) {
                count401++;
            } else {
                fail("Unexpected status during distinct-IP auth flood: " + auth.status() + " body=" + auth.body());
            }
        }
        assertTrue(count503 > 0, "Expected 503 AUTH_BUSY under 24 concurrent BCrypt requests (got 401=" + count401 + ")");
        assertTrue(count401 > 0, "Expected admitted auth requests to complete normally");

        // Zero permit leak verified through real Actuator metrics (ADMIN token).
        String adminToken = adminToken();
        assertEquals(0.0, readMetricValue(BulkheadPasswordHasher.METRIC_ACTIVE, adminToken), 0.0001);
        assertEquals(0.0, readMetricValue(LoadSheddingFilter.METRIC_ACTIVE, adminToken), 0.0001);
        double rejected503 = readMetricValue(BulkheadPasswordHasher.METRIC_REJECTED, adminToken)
                + readMetricValue(LoadSheddingFilter.METRIC_REJECTED, adminToken);
        assertTrue(rejected503 >= count503,
                "Actuator 503 counters (" + rejected503 + ") must record shed requests (" + count503 + ")");

        // Recovery immediately after flood: valid login succeeds with 200 OK.
        CallOutcome recovery = postSigned(
                "/api/auth/token",
                "198.51.100.200",
                json.writeValueAsString(Map.of(
                        "email", "an.customer@byteme.example",
                        "password", "ByteMeDemo!2026")));
        assertEquals(200, recovery.status(), "Valid login must recover immediately after flood");
        assertFalse(json.readTree(recovery.body()).path("accessToken").asText().isBlank());
    }

    @Test
    void registerFloodAndMalformedPayloadsNeverLeakPermitsOrBlockMenuReads() throws Exception {
        int registerWorkers = 18;
        int menuWorkers = 6;
        int menuCallsPerWorker = 3;
        var barrier = new CyclicBarrier(registerWorkers + menuWorkers);

        List<CallOutcome> registerOutcomes = new ArrayList<>();
        List<CallOutcome> menuOutcomes = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(registerWorkers + menuWorkers)) {
            List<Future<CallOutcome>> regFutures = new ArrayList<>();
            for (int i = 0; i < registerWorkers; i++) {
                final int idx = i;
                regFutures.add(pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    String clientIp = "198.51.101." + (idx + 1);
                    String payload;
                    if (idx % 6 == 0) {
                        // Password mismatch -> 400
                        payload = json.writeValueAsString(Map.of(
                                "fullName", "Invalid User " + idx,
                                "email", "bad-" + idx + "@resilience.example",
                                "phone", String.format("0977000%03d", idx),
                                "password", "ValidPass123!",
                                "confirmPassword", "Mismatch123!"));
                    } else if (idx % 6 == 1) {
                        // Duplicate seeded email -> 409
                        payload = json.writeValueAsString(Map.of(
                                "fullName", "Dup User " + idx,
                                "email", "an.customer@byteme.example",
                                "phone", String.format("0977100%03d", idx),
                                "password", "ValidPass123!",
                                "confirmPassword", "ValidPass123!"));
                    } else {
                        // Fresh valid registration -> 201 or 503 AUTH_BUSY
                        payload = json.writeValueAsString(Map.of(
                                "fullName", "Resilience Customer " + idx,
                                "email", "reg-flood-" + idx + "@resilience.example",
                                "phone", String.format("0977200%03d", idx),
                                "password", "ValidPass123!",
                                "confirmPassword", "ValidPass123!"));
                    }
                    return postSigned("/api/auth/register", clientIp, payload);
                }));
            }

            List<Future<List<CallOutcome>>> menuFutures = new ArrayList<>();
            for (int i = 0; i < menuWorkers; i++) {
                menuFutures.add(pool.submit((Callable<List<CallOutcome>>) () -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    List<CallOutcome> local = new ArrayList<>();
                    for (int k = 0; k < menuCallsPerWorker; k++) {
                        local.add(get("/api/foods?categoryId=1", null));
                    }
                    return local;
                }));
            }

            for (Future<CallOutcome> f : regFutures) {
                registerOutcomes.add(f.get(30, TimeUnit.SECONDS));
            }
            for (Future<List<CallOutcome>> f : menuFutures) {
                menuOutcomes.addAll(f.get(30, TimeUnit.SECONDS));
            }
        }

        assertEquals(menuWorkers * menuCallsPerWorker, menuOutcomes.size());
        for (CallOutcome menu : menuOutcomes) {
            assertEquals(200, menu.status(), "GET /api/foods?categoryId=1 must remain 200 during register flood");
        }

        for (CallOutcome reg : registerOutcomes) {
            assertTrue(
                    reg.status() == 201 || reg.status() == 400 || reg.status() == 409 || reg.status() == 503,
                    "Unexpected register status: " + reg.status() + " body=" + reg.body());
            if (reg.status() == 503) {
                assertEquals(ErrorCodes.AUTH_BUSY, json.readTree(reg.body()).path("code").asText());
                assertNotNull(reg.retryAfter());
                assertTrue(reg.cacheControl() != null && reg.cacheControl().contains("no-store"));
            }
        }

        String adminToken = adminToken();
        assertEquals(0.0, readMetricValue(BulkheadPasswordHasher.METRIC_ACTIVE, adminToken), 0.0001);
        assertEquals(0.0, readMetricValue(LoadSheddingFilter.METRIC_ACTIVE, adminToken), 0.0001);
    }

    @Test
    void rateLimit429IsSeparatedFrom503OverloadAndRecordedInActuatorMetrics() throws Exception {
        String abusiveIp = "203.0.113.77";

        // Exhaust login IP quota (limit=4) sequentially using unique emails so IP quota triggers cleanly.
        for (int i = 0; i < 4; i++) {
            CallOutcome res = postSigned(
                    "/api/auth/token",
                    abusiveIp,
                    json.writeValueAsString(Map.of(
                            "email", "quota-ip-" + i + "@resilience.example",
                            "password", "wrong")));
            assertEquals(401, res.status());
        }
        CallOutcome loginLimited = postSigned(
                "/api/auth/token",
                abusiveIp,
                json.writeValueAsString(Map.of(
                        "email", "quota-ip-overflow@resilience.example",
                        "password", "wrong")));
        assertEquals(429, loginLimited.status());
        assertEquals(ErrorCodes.LOGIN_RATE_LIMITED, json.readTree(loginLimited.body()).path("code").asText());
        assertTrue(Long.parseLong(loginLimited.retryAfter()) > 0);
        assertTrue(loginLimited.cacheControl() != null && loginLimited.cacheControl().contains("no-store"));

        // Exhaust register IP quota (limit=3) sequentially using malformed payload (counted before controller).
        for (int i = 0; i < 3; i++) {
            CallOutcome res = postSigned("/api/auth/register", abusiveIp, "{bad");
            assertEquals(400, res.status());
        }
        CallOutcome registerLimited = postSigned("/api/auth/register", abusiveIp, "{bad");
        assertEquals(429, registerLimited.status());
        assertEquals(ErrorCodes.REGISTER_RATE_LIMITED, json.readTree(registerLimited.body()).path("code").asText());
        assertTrue(Long.parseLong(registerLimited.retryAfter()) > 0);
        assertTrue(registerLimited.cacheControl() != null && registerLimited.cacheControl().contains("no-store"));

        double rateLimitedCount = readMetricValue(LoginRateLimiter.METRIC_RATE_LIMITED, adminToken());
        assertTrue(rateLimitedCount >= 2.0,
                "Expected auth.rate_limit.429 >= 2.0, got " + rateLimitedCount);
    }

    @Test
    void actuatorExposesTomcatAndHikariMetricsForBenchmark() throws Exception {
        String adminToken = adminToken();
        assertTrue(readMetricValue("tomcat.threads.busy", adminToken) >= 0.0,
                "Expected tomcat.threads.busy >= 0.0");
        assertTrue(readMetricValue("hikaricp.connections.active", adminToken) >= 0.0,
                "Expected hikaricp.connections.active >= 0.0");
    }

    private String adminToken() {
        return tokens.issue(new AuthenticatedUser("1", Role.ADMIN)).value();
    }

    private double readMetricValue(String metricName, String adminToken) throws Exception {
        CallOutcome res = get("/actuator/metrics/" + metricName, adminToken);
        assertEquals(200, res.status(), "Metric endpoint must return 200 for ADMIN: " + metricName);
        JsonNode measurements = json.readTree(res.body()).path("measurements");
        assertTrue(measurements.isArray() && measurements.size() > 0, "Metric has no measurements: " + metricName);
        return measurements.get(0).path("value").asDouble();
    }

    private CallOutcome get(String path, String bearerToken) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .GET();
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        long start = System.nanoTime();
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        return new CallOutcome(
                response.statusCode(),
                response.body(),
                response.headers().firstValue("Retry-After").orElse(null),
                response.headers().firstValue("Cache-Control").orElse(null),
                elapsedMs);
    }

    private CallOutcome postSigned(String path, String clientIp, String body) throws Exception {
        long timestamp = Instant.now().getEpochSecond();
        String signature = ClientIpResolver.sign(GATEWAY_SECRET, timestamp, "POST", path, clientIp);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header(ClientIpResolver.HEADER_REAL_CLIENT_IP, clientIp)
                .header(ClientIpResolver.HEADER_GATEWAY_TIMESTAMP, Long.toString(timestamp))
                .header(ClientIpResolver.HEADER_GATEWAY_SIGNATURE, signature)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        long start = System.nanoTime();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        return new CallOutcome(
                response.statusCode(),
                response.body(),
                response.headers().firstValue("Retry-After").orElse(null),
                response.headers().firstValue("Cache-Control").orElse(null),
                elapsedMs);
    }
}
