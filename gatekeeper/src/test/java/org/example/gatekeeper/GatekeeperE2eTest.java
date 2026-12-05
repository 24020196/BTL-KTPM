package org.example.gatekeeper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import java.io.ByteArrayInputStream;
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
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.HexFormat;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatekeeperE2eTest {

    private static final String SHARED_SECRET = "e2e-test-gateway-secret";
    private static final String ISSUER = "sa-local-dev";
    private static final String AUDIENCE = "sa-mock-api";
    private static final ObjectMapper JSON = new ObjectMapper();

    private static Path tempDir;
    private static Path publicPemPath;
    private static PrivateKey privateKey;
    private static PrivateKey otherPrivateKey;
    private static HttpServer upstreamServer;
    private static int upstreamPort;

    private static final AtomicInteger upstreamCalls = new AtomicInteger();
    private static final Queue<ScriptedResponse> scriptedResponses = new ConcurrentLinkedQueue<>();
    private static final Queue<RecordedRequest> recordedRequests = new ConcurrentLinkedQueue<>();

    @LocalServerPort
    private int gatekeeperPort;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    @BeforeAll
    static void startFixture() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair primary = kpg.generateKeyPair();
        privateKey = primary.getPrivate();
        otherPrivateKey = kpg.generateKeyPair().getPrivate();

        tempDir = Files.createTempDirectory("gatekeeper-e2e-");
        publicPemPath = tempDir.resolve("public.pem");
        String base64Pub = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
                .encodeToString(primary.getPublic().getEncoded());
        String pem = "-----BEGIN PUBLIC KEY-----\n" + base64Pub + "\n-----END PUBLIC KEY-----\n";
        Files.writeString(publicPemPath, pem, StandardCharsets.UTF_8);

        upstreamServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstreamPort = upstreamServer.getAddress().getPort();
        upstreamServer.createContext("/", GatekeeperE2eTest::handleUpstream);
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
        registry.add("gatekeeper.max-body-bytes", () -> "512");
        registry.add("gatekeeper.shared-secret", () -> SHARED_SECRET);
        registry.add("gatekeeper.jwt.enabled", () -> "true");
        registry.add("gatekeeper.rate-limit.enabled", () -> "true");
        // Point Redis to an unreachable port with short timeout to prove fail-fast fallback to in-memory.
        registry.add("gatekeeper.rate-limit.redis-enabled", () -> "true");
        registry.add("gatekeeper.rate-limit.redis-timeout-ms", () -> "50");
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> "59999");
        registry.add("gatekeeper.rate-limit.login-ip-limit", () -> "100");
        registry.add("gatekeeper.rate-limit.register-ip-limit", () -> "100");
        registry.add("gatekeeper.rate-limit.search-ip-limit", () -> "2");
        registry.add("gatekeeper.rate-limit.search-window-seconds", () -> "60");
    }

    @BeforeEach
    void resetRecorder() {
        upstreamCalls.set(0);
        scriptedResponses.clear();
        recordedRequests.clear();
    }

    @Test
    void rejectsInvalidJwtAtEdgeWithoutCallingUpstreamAndAllowsValidJwt() throws Exception {
        // Missing token on protected routes -> 401 at edge, 0 upstream calls
        for (String[] target : new String[][]{
                {"GET", "/api/orders"},
                {"GET", "/api/cart"},
                {"POST", "/api/foods"},
                {"GET", "/actuator/metrics"}
        }) {
            HttpResponse<String> res = send(target[0], target[1], null, null, null);
            assertEquals(401, res.statusCode(), "Expected 401 for " + target[0] + " " + target[1]);
            assertEquals("no-store", res.headers().firstValue("Cache-Control").orElse(""));
            assertEquals("Bearer", res.headers().firstValue("WWW-Authenticate").orElse(""));
            JsonNode body = JSON.readTree(res.body());
            assertEquals("UNAUTHENTICATED", body.path("code").asText());
        }
        assertEquals(0, upstreamCalls.get());

        // Garbage / wrong key / expired / wrong issuer / wrong audience / invalid role tokens -> 401 at edge
        Instant now = Instant.now();
        List<String> badTokens = List.of(
                "not.a.jwt",
                signJwt(otherPrivateKey, "1", "CUSTOMER", ISSUER, AUDIENCE, now.minusSeconds(10), now.plusSeconds(600)),
                signJwt(privateKey, "1", "CUSTOMER", ISSUER, AUDIENCE, now.minusSeconds(1200), now.minusSeconds(10)),
                signJwt(privateKey, "1", "CUSTOMER", "wrong-issuer", AUDIENCE, now.minusSeconds(10), now.plusSeconds(600)),
                signJwt(privateKey, "1", "CUSTOMER", ISSUER, "wrong-aud", now.minusSeconds(10), now.plusSeconds(600)),
                signJwt(privateKey, "1", "SUPERUSER", ISSUER, AUDIENCE, now.minusSeconds(10), now.plusSeconds(600))
        );
        for (String bad : badTokens) {
            HttpResponse<String> res = send("GET", "/api/orders", bad, null, null);
            assertEquals(401, res.statusCode());
        }
        assertEquals(0, upstreamCalls.get());

        // Valid token passes edge verification and reaches upstream with valid gateway HMAC signature
        String validToken = signJwt(privateKey, "42", "CUSTOMER", ISSUER, AUDIENCE, now.minusSeconds(5), now.plusSeconds(600));
        scriptedResponses.add(new ScriptedResponse(200, "{\"ok\":true}", null));
        HttpResponse<String> ok = send("GET", "/api/orders", validToken, null, null);
        assertEquals(200, ok.statusCode());
        assertEquals(1, upstreamCalls.get());
    }

    @Test
    void rejectsOversizedBodyForBothContentLengthAndChunkedWithoutCallingUpstream() throws Exception {
        String hugePayload = "{\"note\":\"" + "x".repeat(700) + "\"}";
        HttpResponse<String> fixedLengthRes = send("POST", "/api/auth/token", null, hugePayload, null);
        assertEquals(413, fixedLengthRes.statusCode());
        assertEquals("no-store", fixedLengthRes.headers().firstValue("Cache-Control").orElse(""));
        assertEquals("PAYLOAD_TOO_LARGE", JSON.readTree(fixedLengthRes.body()).path("code").asText());
        assertEquals(0, upstreamCalls.get());

        // Chunked request without Content-Length exceeding 512 bytes
        byte[] chunkedBytes = hugePayload.getBytes(StandardCharsets.UTF_8);
        HttpRequest chunkedReq = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + gatekeeperPort + "/api/auth/token"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(chunkedBytes)))
                .build();
        HttpResponse<String> chunkedRes = client.send(chunkedReq, HttpResponse.BodyHandlers.ofString());
        assertEquals(413, chunkedRes.statusCode());
        assertEquals("PAYLOAD_TOO_LARGE", JSON.readTree(chunkedRes.body()).path("code").asText());
        assertEquals(0, upstreamCalls.get());
    }

    @Test
    void stripsSpoofedHeadersAndSignsActualSocketIp() throws Exception {
        scriptedResponses.add(new ScriptedResponse(200, "{\"items\":[]}", null));

        HttpRequest spoofed = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + gatekeeperPort + "/api/foods"))
                .header("X-Forwarded-For", "1.2.3.4")
                .header("X-Real-Client-Ip", "5.6.7.8")
                .header("X-Gateway-Signature", "forged-signature")
                .header("X-Gateway-Timestamp", "1")
                .header("X-Correlation-Id", "forged-corr-id")
                .GET()
                .build();

        HttpResponse<String> res = client.send(spoofed, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode());
        assertEquals(1, upstreamCalls.get());

        RecordedRequest recorded = recordedRequests.poll();
        assertNotNull(recorded);
        assertEquals("127.0.0.1", recorded.realClientIp());
        assertEquals("127.0.0.1", recorded.forwardedFor());
        assertNotEquals("forged-corr-id", recorded.correlationId());
        assertFalse(recorded.correlationId().isBlank());
        assertEquals(recorded.correlationId(), res.headers().firstValue("X-Correlation-Id").orElse(""));
    }

    @Test
    void rateLimitsSearchEndpointAtEdgeWithFailFastInMemoryFallbackWhenRedisDown() throws Exception {
        scriptedResponses.add(new ScriptedResponse(200, "[]", null));
        scriptedResponses.add(new ScriptedResponse(200, "[]", null));

        HttpResponse<String> r1 = send("GET", "/api/foods/search", null, null, null);
        HttpResponse<String> r2 = send("GET", "/api/foods/search", null, null, null);
        HttpResponse<String> r3 = send("GET", "/api/foods/search", null, null, null);

        assertEquals(200, r1.statusCode());
        assertEquals(200, r2.statusCode());
        assertEquals(429, r3.statusCode());
        assertEquals("no-store", r3.headers().firstValue("Cache-Control").orElse(""));
        assertTrue(Long.parseLong(r3.headers().firstValue("Retry-After").orElse("0")) > 0);
        assertEquals("EDGE_RATE_LIMITED", JSON.readTree(r3.body()).path("code").asText());
        assertEquals(2, upstreamCalls.get());
    }

    @Test
    void retriesOnlyGetAndIdempotentCheckoutOn502Or504AndNeverRetries4xxOr429Or503() throws Exception {
        Instant now = Instant.now();
        String customerJwt = signJwt(privateKey, "9", "CUSTOMER", ISSUER, AUDIENCE, now.minusSeconds(5), now.plusSeconds(600));

        // 1) GET /api/foods: 502 -> retry -> 200
        scriptedResponses.add(new ScriptedResponse(502, "{\"error\":\"bad gw\"}", null));
        scriptedResponses.add(new ScriptedResponse(200, "[{\"id\":1}]", null));
        HttpResponse<String> getRes = send("GET", "/api/foods", null, null, null);
        assertEquals(200, getRes.statusCode());
        assertEquals(2, upstreamCalls.get());

        // 2) POST /api/orders WITH Idempotency-Key: 504 -> retry -> 201 and full body preserved!
        resetRecorder();
        String orderBody = "{\"orderType\":\"DINE_IN\",\"tableNumber\":\"B02\",\"paymentMethod\":\"CASH\"}";
        scriptedResponses.add(new ScriptedResponse(504, "{\"error\":\"timeout\"}", null));
        scriptedResponses.add(new ScriptedResponse(201, "{\"id\":77}", null));
        HttpResponse<String> idempotentOrder = send("POST", "/api/orders", customerJwt, orderBody, "idem-key-123");
        assertEquals(201, idempotentOrder.statusCode());
        assertEquals(2, upstreamCalls.get());
        RecordedRequest attempt1 = recordedRequests.poll();
        RecordedRequest attempt2 = recordedRequests.poll();
        assertNotNull(attempt1);
        assertNotNull(attempt2);
        assertEquals(orderBody, attempt1.body());
        assertEquals(orderBody, attempt2.body());

        // 3) POST /api/orders WITHOUT Idempotency-Key: 502 -> NOT retried
        resetRecorder();
        scriptedResponses.add(new ScriptedResponse(502, "{\"error\":\"bad gw\"}", null));
        HttpResponse<String> nonIdempotentOrder = send("POST", "/api/orders", customerJwt, orderBody, null);
        assertEquals(502, nonIdempotentOrder.statusCode());
        assertEquals(1, upstreamCalls.get());

        // 4) POST /api/auth/token: 502 -> NOT retried
        resetRecorder();
        scriptedResponses.add(new ScriptedResponse(502, "{\"error\":\"bad gw\"}", null));
        HttpResponse<String> login502 = send("POST", "/api/auth/token", null, "{\"email\":\"a@b.c\",\"password\":\"12345678\"}", null);
        assertEquals(502, login502.statusCode());
        assertEquals(1, upstreamCalls.get());

        // 5) GET /api/foods returning 429 or 503 or 400 -> NEVER retried; Retry-After preserved
        resetRecorder();
        scriptedResponses.add(new ScriptedResponse(429, "{\"code\":\"LOGIN_RATE_LIMITED\"}", "7"));
        HttpResponse<String> pass429 = send("GET", "/api/foods", null, null, null);
        assertEquals(429, pass429.statusCode());
        assertEquals("7", pass429.headers().firstValue("Retry-After").orElse(""));
        assertEquals(1, upstreamCalls.get());

        resetRecorder();
        scriptedResponses.add(new ScriptedResponse(503, "{\"code\":\"AUTH_BUSY\"}", "2"));
        HttpResponse<String> pass503 = send("GET", "/api/foods", null, null, null);
        assertEquals(503, pass503.statusCode());
        assertEquals("2", pass503.headers().firstValue("Retry-After").orElse(""));
        assertEquals(1, upstreamCalls.get());

        resetRecorder();
        scriptedResponses.add(new ScriptedResponse(400, "{\"code\":\"VALIDATION_ERROR\"}", null));
        HttpResponse<String> pass400 = send("GET", "/api/foods", null, null, null);
        assertEquals(400, pass400.statusCode());
        assertEquals(1, upstreamCalls.get());
    }

    private HttpResponse<String> send(
            String method,
            String path,
            String bearerToken,
            String body,
            String idempotencyKey) throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + gatekeeperPort + path));
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(body));
        } else if ("POST".equals(method) || "PUT".equals(method)) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void handleUpstream(HttpExchange exchange) throws IOException {
        upstreamCalls.incrementAndGet();
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getRawPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

        String realClientIp = exchange.getRequestHeaders().getFirst("X-Real-Client-Ip");
        String forwardedFor = exchange.getRequestHeaders().getFirst("X-Forwarded-For");
        String correlationId = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
        String timestampHeader = exchange.getRequestHeaders().getFirst("X-Gateway-Timestamp");
        String signatureHeader = exchange.getRequestHeaders().getFirst("X-Gateway-Signature");

        recordedRequests.add(new RecordedRequest(method, path, body, realClientIp, forwardedFor, correlationId));

        if (!isValidHmac(timestampHeader, signatureHeader, method, path, realClientIp)) {
            byte[] err = "{\"status\":403,\"code\":\"FORBIDDEN\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(403, err.length);
            exchange.getResponseBody().write(err);
            exchange.close();
            return;
        }

        ScriptedResponse scripted = scriptedResponses.poll();
        if (scripted == null) {
            scripted = new ScriptedResponse(200, "{}", null);
        }
        byte[] responseBytes = scripted.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        if (scripted.retryAfter() != null) {
            exchange.getResponseHeaders().set("Retry-After", scripted.retryAfter());
        }
        exchange.sendResponseHeaders(scripted.status(), responseBytes.length);
        exchange.getResponseBody().write(responseBytes);
        exchange.close();
    }

    private static boolean isValidHmac(
            String timestampHeader, String signatureHeader, String method, String path, String clientIp) {
        if (timestampHeader == null || signatureHeader == null || clientIp == null) {
            return false;
        }
        try {
            long ts = Long.parseLong(timestampHeader);
            if (Math.abs(Instant.now().getEpochSecond() - ts) > 60L) {
                return false;
            }
            String canonical = ts + ":" + method + ":" + path + ":" + clientIp;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SHARED_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    signatureHeader.toLowerCase().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    private static String signJwt(
            PrivateKey key,
            String subject,
            String role,
            String issuer,
            String audience,
            Instant issuedAt,
            Instant expiresAt) {
        return Jwts.builder()
                .issuer(issuer)
                .audience().add(audience).and()
                .subject(subject)
                .claim("role", role)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(key, Jwts.SIG.RS256)
                .compact();
    }

    private record ScriptedResponse(int status, String body, String retryAfter) {
    }

    private record RecordedRequest(
            String method,
            String path,
            String body,
            String realClientIp,
            String forwardedFor,
            String correlationId) {
    }
}
