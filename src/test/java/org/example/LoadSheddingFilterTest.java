package org.example;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.platform.security.AuthenticationCapacityExceeded;
import org.example.platform.web.LoadSheddingFilter;
import org.example.shared.api.ErrorCodes;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LoadSheddingFilterTest {

    @Test
    void shedsExcessAuthRequestsWith503WhileMenuAndOrderRequestsPassThrough() throws Exception {
        var mapper = new ObjectMapper();
        var registry = new SimpleMeterRegistry();
        var filter = new LoadSheddingFilter(2, 3L, mapper, registry);

        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var authPassed = new AtomicInteger();

        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> loginTask = pool.submit(() -> {
                var req = new MockHttpServletRequest("POST", "/api/auth/token");
                req.setServletPath("/api/auth/token");
                var res = new MockHttpServletResponse();
                try {
                    filter.doFilter(req, res, (r, s) -> {
                        authPassed.incrementAndGet();
                        entered.countDown();
                        try {
                            assertTrue(release.await(5, TimeUnit.SECONDS));
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    });
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
                assertEquals(200, res.getStatus());
            });

            Future<?> registerTask = pool.submit(() -> {
                var req = new MockHttpServletRequest("POST", "/api/auth/register");
                req.setServletPath("/api/auth/register");
                var res = new MockHttpServletResponse();
                try {
                    filter.doFilter(req, res, (r, s) -> {
                        authPassed.incrementAndGet();
                        entered.countDown();
                        try {
                            assertTrue(release.await(5, TimeUnit.SECONDS));
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    });
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
                assertEquals(200, res.getStatus());
            });

            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertEquals(2, filter.activeCount());
            assertEquals(0, filter.availablePermits());
            assertEquals(2.0, registry.get(LoadSheddingFilter.METRIC_ACTIVE).gauge().value());

            // Third concurrent auth request is shed immediately with 503 AUTH_BUSY.
            var overflowAuth = new MockHttpServletRequest("POST", "/api/auth/token");
            overflowAuth.setServletPath("/api/auth/token");
            var overflowRes = new MockHttpServletResponse();
            filter.doFilter(overflowAuth, overflowRes, (r, s) -> fail("Must not invoke chain when shed"));
            assertEquals(503, overflowRes.getStatus());
            assertEquals("3", overflowRes.getHeader("Retry-After"));
            assertEquals("no-store", overflowRes.getHeader("Cache-Control"));
            var body = mapper.readTree(overflowRes.getContentAsString());
            assertEquals(ErrorCodes.AUTH_BUSY, body.path("code").asText());
            assertEquals(1.0, registry.get(LoadSheddingFilter.METRIC_REJECTED).counter().count());

            // Non-auth routes (menu reads and order creation) bypass LoadSheddingFilter cleanly.
            var menuPassed = new AtomicInteger();
            var menuReq = new MockHttpServletRequest("GET", "/api/foods");
            menuReq.setServletPath("/api/foods");
            var menuRes = new MockHttpServletResponse();
            filter.doFilter(menuReq, menuRes, (r, s) -> menuPassed.incrementAndGet());
            assertEquals(200, menuRes.getStatus());
            assertEquals(1, menuPassed.get());

            var orderPassed = new AtomicInteger();
            var orderReq = new MockHttpServletRequest("POST", "/api/orders");
            orderReq.setServletPath("/api/orders");
            var orderRes = new MockHttpServletResponse();
            filter.doFilter(orderReq, orderRes, (r, s) -> orderPassed.incrementAndGet());
            assertEquals(200, orderRes.getStatus());
            assertEquals(1, orderPassed.get());

            release.countDown();
            loginTask.get(5, TimeUnit.SECONDS);
            registerTask.get(5, TimeUnit.SECONDS);
        }

        assertEquals(2, authPassed.get());
        assertEquals(0, filter.activeCount());
        assertEquals(2, filter.availablePermits());
        assertEquals(0.0, registry.get(LoadSheddingFilter.METRIC_ACTIVE).gauge().value());
    }

    @Test
    void mapsFilterLayerAuthenticationCapacityExceededTo503AuthBusyWithoutLeakingPermits() throws Exception {
        var mapper = new ObjectMapper();
        var filter = new LoadSheddingFilter(1, 2L, mapper);

        var req = new MockHttpServletRequest("POST", "/api/auth/register");
        req.setServletPath("/api/auth/register");
        var res = new MockHttpServletResponse();
        filter.doFilter(req, res, (r, s) -> {
            throw new AuthenticationCapacityExceeded(4L);
        });

        assertEquals(503, res.getStatus());
        assertEquals("4", res.getHeader("Retry-After"));
        assertEquals("no-store", res.getHeader("Cache-Control"));
        assertEquals(ErrorCodes.AUTH_BUSY, mapper.readTree(res.getContentAsString()).path("code").asText());
        assertEquals(0, filter.activeCount());
        assertEquals(1, filter.availablePermits());
    }

    @Test
    void releasesPermitWhenDownstreamThrowsUnexpectedException() {
        var filter = new LoadSheddingFilter(1, 2L, new ObjectMapper());
        var req = new MockHttpServletRequest("POST", "/api/auth/token");
        req.setServletPath("/api/auth/token");
        var res = new MockHttpServletResponse();

        assertThrows(IllegalStateException.class, () ->
                filter.doFilter(req, res, (r, s) -> {
                    throw new IllegalStateException("boom");
                }));
        assertEquals(0, filter.activeCount());
        assertEquals(1, filter.availablePermits());
    }
}
