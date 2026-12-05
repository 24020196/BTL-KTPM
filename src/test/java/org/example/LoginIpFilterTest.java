package org.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.platform.security.ClientIpResolver;
import org.example.platform.security.InMemoryRateLimitStore;
import org.example.platform.security.LoginIpFilter;
import org.example.platform.security.LoginRateLimiter;
import org.example.shared.api.ErrorCodes;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class LoginIpFilterTest {

    @Test
    void countsMalformedBodiesBeforeControllerAndDoesNotTrustForwardedIp() throws Exception {
        var filter = new LoginIpFilter(new LoginRateLimiter(Clock.systemUTC(), 10, 100, 900), new ObjectMapper());
        var calls = new AtomicInteger();
        for (int i = 0; i < 101; i++) {
            var request = new MockHttpServletRequest("POST", "/api/auth/token");
            request.setServletPath("/api/auth/token");
            request.setRemoteAddr("127.0.0.9");
            request.addHeader("X-Forwarded-For", "192.0.2." + i);
            request.setContent("{bad".getBytes(StandardCharsets.UTF_8));
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (r, s) -> calls.incrementAndGet());
            assertEquals(i < 100 ? 200 : 429, response.getStatus());
            if (i == 100) {
                assertTrue(Long.parseLong(response.getHeader("Retry-After")) > 0);
                assertEquals("no-store", response.getHeader("Cache-Control"));
            }
        }
        assertEquals(100, calls.get());
    }

    @Test
    void rateLimitsRegisterEndpointWithRegisterRateLimitedCode() throws Exception {
        var mapper = new ObjectMapper();
        var limiter = new LoginRateLimiter(new InMemoryRateLimitStore(Clock.systemUTC()), 10, 100, 3, 900);
        var filter = new LoginIpFilter(limiter, mapper);
        var calls = new AtomicInteger();

        for (int i = 0; i < 4; i++) {
            var request = new MockHttpServletRequest("POST", "/api/auth/register");
            request.setServletPath("/api/auth/register");
            request.setRemoteAddr("10.0.0.5");
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (r, s) -> calls.incrementAndGet());
            assertEquals(i < 3 ? 200 : 429, response.getStatus());
            if (i == 3) {
                assertTrue(Long.parseLong(response.getHeader("Retry-After")) > 0);
                assertEquals("no-store", response.getHeader("Cache-Control"));
                var body = mapper.readTree(response.getContentAsString());
                assertEquals(ErrorCodes.REGISTER_RATE_LIMITED, body.path("code").asText());
                assertEquals("/api/auth/register", body.path("path").asText());
            }
        }
        assertEquals(3, calls.get());
    }

    @Test
    void trustsForwardedIpOnlyWithValidGatewayHmacSignatureAndFreshTimestamp() throws Exception {
        Instant now = Instant.parse("2026-12-05T07:00:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);
        String secret = "test-gateway-shared-secret";
        var resolver = new ClientIpResolver(true, secret, 60L, fixedClock);
        var limiter = new LoginRateLimiter(new InMemoryRateLimitStore(fixedClock), 10, 1, 1, 900);
        var filter = new LoginIpFilter(limiter, new ObjectMapper(), resolver);

        // Two different clients behind the same gateway remoteAddr succeed when properly signed.
        for (String clientIp : new String[]{"203.0.113.10", "203.0.113.11"}) {
            var req = new MockHttpServletRequest("POST", "/api/auth/token");
            req.setServletPath("/api/auth/token");
            req.setRemoteAddr("172.18.0.2");
            req.addHeader(ClientIpResolver.HEADER_FORWARDED_FOR, clientIp + ", 172.18.0.2");
            long ts = now.getEpochSecond();
            req.addHeader(ClientIpResolver.HEADER_GATEWAY_TIMESTAMP, Long.toString(ts));
            req.addHeader(ClientIpResolver.HEADER_GATEWAY_SIGNATURE,
                    ClientIpResolver.sign(secret, ts, "POST", "/api/auth/token", clientIp));
            var res = new MockHttpServletResponse();
            filter.doFilter(req, res, (r, s) -> {});
            assertEquals(200, res.getStatus());
        }

        // Second request for 203.0.113.10 with valid signature is rate-limited.
        var repeatReq = new MockHttpServletRequest("POST", "/api/auth/token");
        repeatReq.setServletPath("/api/auth/token");
        repeatReq.setRemoteAddr("172.18.0.2");
        repeatReq.addHeader(ClientIpResolver.HEADER_REAL_CLIENT_IP, "203.0.113.10");
        long ts = now.getEpochSecond();
        repeatReq.addHeader(ClientIpResolver.HEADER_GATEWAY_TIMESTAMP, Long.toString(ts));
        repeatReq.addHeader(ClientIpResolver.HEADER_GATEWAY_SIGNATURE,
                ClientIpResolver.sign(secret, ts, "POST", "/api/auth/token", "203.0.113.10"));
        var repeatRes = new MockHttpServletResponse();
        filter.doFilter(repeatReq, repeatRes, (r, s) -> {});
        assertEquals(429, repeatRes.getStatus());

        // Spoofed signature or stale timestamp falls back to remoteAddr (172.18.0.2), so 2nd spoofed call hits 429.
        var spoof1 = new MockHttpServletRequest("POST", "/api/auth/token");
        spoof1.setServletPath("/api/auth/token");
        spoof1.setRemoteAddr("172.18.0.2");
        spoof1.addHeader(ClientIpResolver.HEADER_FORWARDED_FOR, "198.51.100.1");
        spoof1.addHeader(ClientIpResolver.HEADER_GATEWAY_TIMESTAMP, Long.toString(ts));
        spoof1.addHeader(ClientIpResolver.HEADER_GATEWAY_SIGNATURE, "deadbeef");
        var spoofRes1 = new MockHttpServletResponse();
        filter.doFilter(spoof1, spoofRes1, (r, s) -> {});
        assertEquals(200, spoofRes1.getStatus());

        var spoof2 = new MockHttpServletRequest("POST", "/api/auth/token");
        spoof2.setServletPath("/api/auth/token");
        spoof2.setRemoteAddr("172.18.0.2");
        spoof2.addHeader(ClientIpResolver.HEADER_FORWARDED_FOR, "198.51.100.2");
        long staleTs = now.getEpochSecond() - 120;
        spoof2.addHeader(ClientIpResolver.HEADER_GATEWAY_TIMESTAMP, Long.toString(staleTs));
        spoof2.addHeader(ClientIpResolver.HEADER_GATEWAY_SIGNATURE,
                ClientIpResolver.sign(secret, staleTs, "POST", "/api/auth/token", "198.51.100.2"));
        var spoofRes2 = new MockHttpServletResponse();
        filter.doFilter(spoof2, spoofRes2, (r, s) -> {});
        assertEquals(429, spoofRes2.getStatus());
    }
}
