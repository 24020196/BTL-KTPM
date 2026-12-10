package org.example.gatekeeper;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.example.gatekeeper.filter.EdgeBulkheadFilter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatekeeperBulkheadE2eTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String ISSUER = "sa-local-dev";
    private static final String AUDIENCE = "sa-mock-api";

    private static Path tempDir;
    private static Path publicPemPath;
    private static PrivateKey privateKey;
    private static HttpServer upstreamServer;
    private static int upstreamPort;

    private static volatile CountDownLatch searchEntered = new CountDownLatch(1);
    private static volatile CountDownLatch releaseSearch = new CountDownLatch(1);

    @LocalServerPort
    private int gatekeeperPort;

    @Autowired
    private EdgeBulkheadFilter edgeBulkheadFilter;

    @Autowired
    private MeterRegistry meterRegistry;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    @BeforeAll
    static void startFixture() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair pair = kpg.generateKeyPair();
        privateKey = pair.getPrivate();

        tempDir = Files.createTempDirectory("gatekeeper-bulkhead-e2e-");
        publicPemPath = tempDir.resolve("public.pem");
        String base64Pub = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
                .encodeToString(pair.getPublic().getEncoded());
        String pem = "-----BEGIN PUBLIC KEY-----\n" + base64Pub + "\n-----END PUBLIC KEY-----\n";
        Files.writeString(publicPemPath, pem, StandardCharsets.UTF_8);

        upstreamServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstreamPort = upstreamServer.getAddress().getPort();
        upstreamServer.setExecutor(Executors.newCachedThreadPool());
        upstreamServer.createContext("/", GatekeeperBulkheadE2eTest::handleUpstream);
        upstreamServer.start();
    }

    @AfterAll
    static void stopFixture() throws Exception {
        if (upstreamServer != null) {
            upstreamServer.stop(0);
        }
        if (publicPemPath != null) {
            Files.deleteIfExists(publicPemPath);
        }
        if (tempDir != null) {
            Files.deleteIfExists(tempDir);
        }
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("gatekeeper.public-key-file", () -> publicPemPath.toString());
        registry.add("gatekeeper.backend-uri", () -> "http://127.0.0.1:" + upstreamPort);
        registry.add("BACKEND_URI", () -> "http://127.0.0.1:" + upstreamPort);
        registry.add("gatekeeper.shared-secret", () -> "bulkhead-e2e-secret");
        registry.add("gatekeeper.jwt.enabled", () -> "true");
        registry.add("gatekeeper.rate-limit.enabled", () -> "false");
        registry.add("gatekeeper.rate-limit.redis-enabled", () -> "false");
        registry.add("gatekeeper.bulkhead.enabled", () -> "true");
        registry.add("gatekeeper.bulkhead.auth-max-in-flight", () -> "1");
        registry.add("gatekeeper.bulkhead.search-max-in-flight", () -> "1");
        registry.add("gatekeeper.bulkhead.customer-write-max-in-flight", () -> "1");
        registry.add("gatekeeper.bulkhead.retry-after-seconds", () -> "3");
    }

    @Test
    void edgeBulkheadShedsExcessSearchAtEdgeWhileEmployeeAndAdminPassWithZeroLeak() throws Exception {
        searchEntered = new CountDownLatch(1);
        releaseSearch = new CountDownLatch(1);

        try (var pool = Executors.newFixedThreadPool(1)) {
            Future<HttpResponse<String>> heldSearch = pool.submit(() -> client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + gatekeeperPort + "/api/foods/search?q=hold"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));

            assertTrue(searchEntered.await(5, TimeUnit.SECONDS), "First search must reach upstream");
            assertEquals(1, edgeBulkheadFilter.activeCount(EdgeBulkheadFilter.LANE_SEARCH));

            // Second concurrent search is shed at the edge with 503 SERVICE_OVERLOADED.
            HttpResponse<String> shedSearch = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + gatekeeperPort + "/api/foods/search?q=overflow"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(503, shedSearch.statusCode());
            assertEquals("3", shedSearch.headers().firstValue("Retry-After").orElse(null));
            assertTrue(shedSearch.headers().firstValue("Cache-Control").orElse("").contains("no-store"));
            JsonNode errBody = JSON.readTree(shedSearch.body());
            assertEquals("SERVICE_OVERLOADED", errBody.path("code").asText());

            // Verified EMPLOYEE and ADMIN bypass edge bulkhead caps immediately.
            Instant now = Instant.now();
            String employeeJwt = signJwt("2", "EMPLOYEE", now, now.plusSeconds(300));
            HttpResponse<String> empRes = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + gatekeeperPort + "/api/orders"))
                            .header("Authorization", "Bearer " + employeeJwt)
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, empRes.statusCode());

            String adminJwt = signJwt("1", "ADMIN", now, now.plusSeconds(300));
            HttpResponse<String> adminRes = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + gatekeeperPort + "/api/foods/1"))
                            .header("Authorization", "Bearer " + adminJwt)
                            .PUT(HttpRequest.BodyPublishers.ofString("{}", StandardCharsets.UTF_8))
                            .build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, adminRes.statusCode());

            releaseSearch.countDown();
            assertEquals(200, heldSearch.get(5, TimeUnit.SECONDS).statusCode());
        }

        // Netty doFinally decrements asynchronously just after HTTP response completion.
        long deadline = System.currentTimeMillis() + 2000L;
        while (edgeBulkheadFilter.activeCount(EdgeBulkheadFilter.LANE_SEARCH) != 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        assertEquals(0, edgeBulkheadFilter.activeCount(EdgeBulkheadFilter.LANE_SEARCH));
        assertEquals(0, edgeBulkheadFilter.activeCount(EdgeBulkheadFilter.LANE_OPS));
        assertTrue(
                meterRegistry.get(EdgeBulkheadFilter.METRIC_REJECTED)
                        .tag("lane", EdgeBulkheadFilter.LANE_SEARCH)
                        .counter()
                        .count() >= 1.0);
    }

    private static void handleUpstream(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getRawPath();
        exchange.getRequestBody().readAllBytes();
        if ("/api/foods/search".equals(path)) {
            searchEntered.countDown();
            try {
                releaseSearch.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        byte[] ok = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, ok.length);
        exchange.getResponseBody().write(ok);
        exchange.close();
    }

    private static String signJwt(String subject, String role, Instant issuedAt, Instant expiresAt) {
        return Jwts.builder()
                .issuer(ISSUER)
                .audience().add(AUDIENCE).and()
                .subject(subject)
                .claim("role", role)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
    }
}
