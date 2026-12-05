package org.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.platform.security.ClientIpResolver;
import org.example.platform.security.InternalGatewayFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class InternalGatewayFilterTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final String SECRET = "unit-test-gateway-secret";

    @Test
    void passesThroughWhenInternalAuthDisabled() throws Exception {
        var filter = new InternalGatewayFilter(false, ClientIpResolver.untrusted(), new ObjectMapper());
        var req = new MockHttpServletRequest("GET", "/api/foods");
        req.setServletPath("/api/foods");
        var res = new MockHttpServletResponse();
        var calls = new AtomicInteger();

        filter.doFilter(req, res, (r, s) -> calls.incrementAndGet());

        assertEquals(200, res.getStatus());
        assertEquals(1, calls.get());
    }

    @Test
    void rejectsDirectBypassRequestsAcrossAllPathsIncludingActuatorHealth() throws Exception {
        var resolver = new ClientIpResolver(true, SECRET, 60L, FIXED_CLOCK);
        var mapper = new ObjectMapper();
        var filter = new InternalGatewayFilter(true, resolver, mapper);

        for (String[] target : new String[][]{
                {"GET", "/actuator/health"},
                {"GET", "/actuator/health/liveness"},
                {"GET", "/api/foods"},
                {"POST", "/api/auth/token"},
                {"POST", "/api/orders"}
        }) {
            var req = new MockHttpServletRequest(target[0], target[1]);
            req.setServletPath(target[1]);
            var res = new MockHttpServletResponse();
            var calls = new AtomicInteger();

            filter.doFilter(req, res, (r, s) -> calls.incrementAndGet());

            assertEquals(403, res.getStatus(), "Expected 403 for " + target[0] + " " + target[1]);
            assertEquals("no-store", res.getHeader("Cache-Control"));
            assertEquals("FORBIDDEN", mapper.readTree(res.getContentAsString()).path("code").asText());
            assertEquals(0, calls.get());
        }
    }

    @Test
    void rejectsForgedStaleMethodMismatchPathMismatchAndMissingSecret() throws Exception {
        var resolver = new ClientIpResolver(true, SECRET, 60L, FIXED_CLOCK);
        var filter = new InternalGatewayFilter(true, resolver, new ObjectMapper());
        long nowSec = FIXED_NOW.getEpochSecond();

        // Forged signature
        var forged = signedRequest("GET", "/api/foods", "203.0.113.10", nowSec, "deadbeef");
        var forgedRes = new MockHttpServletResponse();
        filter.doFilter(forged, forgedRes, (r, s) -> fail("Must not pass forged signature"));
        assertEquals(403, forgedRes.getStatus());

        // Stale timestamp (> 60s skew)
        long staleSec = nowSec - 61;
        var stale = signedRequest("GET", "/api/foods", "203.0.113.10", staleSec,
                ClientIpResolver.sign(SECRET, staleSec, "GET", "/api/foods", "203.0.113.10"));
        var staleRes = new MockHttpServletResponse();
        filter.doFilter(stale, staleRes, (r, s) -> fail("Must not pass stale timestamp"));
        assertEquals(403, staleRes.getStatus());

        // Signed for GET /api/foods but sent as POST /api/foods
        var wrongMethod = signedRequest("POST", "/api/foods", "203.0.113.10", nowSec,
                ClientIpResolver.sign(SECRET, nowSec, "GET", "/api/foods", "203.0.113.10"));
        var wrongMethodRes = new MockHttpServletResponse();
        filter.doFilter(wrongMethod, wrongMethodRes, (r, s) -> fail("Must not pass method mismatch"));
        assertEquals(403, wrongMethodRes.getStatus());

        // Signed for /api/foods but sent to /api/orders
        var wrongPath = signedRequest("GET", "/api/orders", "203.0.113.10", nowSec,
                ClientIpResolver.sign(SECRET, nowSec, "GET", "/api/foods", "203.0.113.10"));
        var wrongPathRes = new MockHttpServletResponse();
        filter.doFilter(wrongPath, wrongPathRes, (r, s) -> fail("Must not pass path mismatch"));
        assertEquals(403, wrongPathRes.getStatus());

        // Empty secret fails closed
        var failClosedFilter = new InternalGatewayFilter(
                true, new ClientIpResolver(true, "", 60L, FIXED_CLOCK), new ObjectMapper());
        var validSigReq = signedRequest("GET", "/api/foods", "203.0.113.10", nowSec,
                ClientIpResolver.sign(SECRET, nowSec, "GET", "/api/foods", "203.0.113.10"));
        var failClosedRes = new MockHttpServletResponse();
        failClosedFilter.doFilter(validSigReq, failClosedRes, (r, s) -> fail("Must fail closed without secret"));
        assertEquals(403, failClosedRes.getStatus());
    }

    @Test
    void allowsValidGatewaySignedRequests() throws Exception {
        var resolver = new ClientIpResolver(true, SECRET, 60L, FIXED_CLOCK);
        var filter = new InternalGatewayFilter(true, resolver, new ObjectMapper());
        long nowSec = FIXED_NOW.getEpochSecond();

        var req = signedRequest("GET", "/actuator/health", "198.51.100.7", nowSec,
                ClientIpResolver.sign(SECRET, nowSec, "GET", "/actuator/health", "198.51.100.7"));
        var res = new MockHttpServletResponse();
        var calls = new AtomicInteger();

        filter.doFilter(req, res, (r, s) -> calls.incrementAndGet());

        assertEquals(200, res.getStatus());
        assertEquals(1, calls.get());
    }

    private static MockHttpServletRequest signedRequest(
            String method, String path, String clientIp, long timestamp, String signature) {
        var req = new MockHttpServletRequest(method, path);
        req.setServletPath(path);
        req.addHeader(ClientIpResolver.HEADER_REAL_CLIENT_IP, clientIp);
        req.addHeader(ClientIpResolver.HEADER_FORWARDED_FOR, clientIp);
        req.addHeader(ClientIpResolver.HEADER_GATEWAY_TIMESTAMP, Long.toString(timestamp));
        req.addHeader(ClientIpResolver.HEADER_GATEWAY_SIGNATURE, signature);
        return req;
    }
}
