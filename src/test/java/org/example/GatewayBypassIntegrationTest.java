package org.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import org.example.platform.security.ClientIpResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.*;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class GatewayBypassIntegrationTest {

    private static final String GATEWAY_SECRET = "integration-test-gateway-secret";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("gateway_bypass")
            .withInitScript("db/schema.sql");

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);
        r.add("spring.datasource.username", MYSQL::getUsername);
        r.add("spring.datasource.password", MYSQL::getPassword);
        r.add("byteme.gateway.enforce-internal-auth", () -> "true");
        r.add("byteme.gateway.trust-forwarded-headers", () -> "true");
        r.add("byteme.gateway.shared-secret", () -> GATEWAY_SECRET);
        TestAuthKeys.register(r);
    }

    @Autowired TestRestTemplate rest;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;

    static boolean seeded;

    @BeforeEach
    void seed() {
        if (!seeded) {
            new ResourceDatabasePopulator(new ClassPathResource("db/seed.sql"))
                    .execute(Objects.requireNonNull(db.getDataSource()));
            seeded = true;
        }
    }

    @Test
    void blocksDirectBypassCallsAndAllowsValidGatewaySignedCalls() throws Exception {
        // 1) Unsigned direct calls are rejected with 403 FORBIDDEN (including /actuator/health)
        for (String[] target : new String[][]{
                {"GET", "/actuator/health"},
                {"GET", "/api/foods"},
                {"POST", "/api/auth/token"},
                {"POST", "/api/orders"}
        }) {
            HttpHeaders spoofed = new HttpHeaders();
            spoofed.set(ClientIpResolver.HEADER_FORWARDED_FOR, "203.0.113.9");
            spoofed.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<String> entity = "POST".equals(target[0]) ? new HttpEntity<>("{}", spoofed) : new HttpEntity<>(spoofed);
            ResponseEntity<String> res = rest.exchange(
                    target[1], HttpMethod.valueOf(target[0]), entity, String.class);
            assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode(), "Expected 403 for " + target[0] + " " + target[1]);
            assertEquals("no-store", res.getHeaders().getFirst("Cache-Control"));
            JsonNode err = json.readTree(res.getBody());
            assertEquals("FORBIDDEN", err.path("code").asText());
        }

        // 2) Signed calls pass InternalGatewayFilter and reach real endpoints
        long ts = Instant.now().getEpochSecond();
        String clientIp = "203.0.113.44";

        ResponseEntity<String> healthRes = rest.exchange(
                "/actuator/health",
                HttpMethod.GET,
                new HttpEntity<>(signedHeaders("GET", "/actuator/health", clientIp, ts)),
                String.class);
        assertEquals(HttpStatus.OK, healthRes.getStatusCode());

        ResponseEntity<String> foodsRes = rest.exchange(
                "/api/foods",
                HttpMethod.GET,
                new HttpEntity<>(signedHeaders("GET", "/api/foods", clientIp, ts)),
                String.class);
        assertEquals(HttpStatus.OK, foodsRes.getStatusCode());

        HttpHeaders loginHeaders = signedHeaders("POST", "/api/auth/token", clientIp, ts);
        loginHeaders.setContentType(MediaType.APPLICATION_JSON);
        String loginPayload = json.writeValueAsString(Map.of(
                "email", "an.customer@byteme.example",
                "password", "ByteMeDemo!2026"));
        ResponseEntity<String> loginRes = rest.exchange(
                "/api/auth/token",
                HttpMethod.POST,
                new HttpEntity<>(loginPayload, loginHeaders),
                String.class);
        assertEquals(HttpStatus.OK, loginRes.getStatusCode());
    }

    private static HttpHeaders signedHeaders(String method, String path, String clientIp, long ts) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(ClientIpResolver.HEADER_REAL_CLIENT_IP, clientIp);
        headers.set(ClientIpResolver.HEADER_FORWARDED_FOR, clientIp);
        headers.set(ClientIpResolver.HEADER_GATEWAY_TIMESTAMP, Long.toString(ts));
        headers.set(ClientIpResolver.HEADER_GATEWAY_SIGNATURE,
                ClientIpResolver.sign(GATEWAY_SECRET, ts, method, path, clientIp));
        return headers;
    }
}
