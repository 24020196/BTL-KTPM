package org.example;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.platform.web.TrafficLaneBulkheadFilter;
import org.example.shared.api.ErrorCodes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class TrafficLaneBulkheadFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shedsExcessSearchAndCustomerWriteWith503WhileExemptingEmployeeAndAdmin() throws Exception {
        var mapper = new ObjectMapper();
        var registry = new SimpleMeterRegistry();
        var filter = new TrafficLaneBulkheadFilter(true, 1, 1, 3L, mapper, registry);

        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);

        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> searchHold = pool.submit(() -> {
                setRole("ROLE_CUSTOMER");
                try {
                    var req = new MockHttpServletRequest("GET", "/api/foods/search");
                    req.setServletPath("/api/foods/search");
                    var res = new MockHttpServletResponse();
                    filter.doFilter(req, res, (r, s) -> {
                        entered.countDown();
                        await(release);
                    });
                    assertEquals(200, res.getStatus());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });

            Future<?> writeHold = pool.submit(() -> {
                setRole("ROLE_CUSTOMER");
                try {
                    var req = new MockHttpServletRequest("POST", "/api/orders");
                    req.setServletPath("/api/orders");
                    var res = new MockHttpServletResponse();
                    filter.doFilter(req, res, (r, s) -> {
                        entered.countDown();
                        await(release);
                    });
                    assertEquals(200, res.getStatus());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });

            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertEquals(1, filter.activeCount(TrafficLaneBulkheadFilter.LANE_SEARCH));
            assertEquals(0, filter.availablePermits(TrafficLaneBulkheadFilter.LANE_SEARCH));
            assertEquals(1, filter.activeCount(TrafficLaneBulkheadFilter.LANE_CUSTOMER_WRITE));
            assertEquals(0, filter.availablePermits(TrafficLaneBulkheadFilter.LANE_CUSTOMER_WRITE));

            // Customer overflow on search and customer_write is shed immediately with 503 SERVICE_OVERLOADED.
            setRole("ROLE_CUSTOMER");
            var overflowSearchReq = new MockHttpServletRequest("GET", "/api/foods/search");
            overflowSearchReq.setServletPath("/api/foods/search");
            var overflowSearchRes = new MockHttpServletResponse();
            filter.doFilter(overflowSearchReq, overflowSearchRes, (r, s) -> fail("Must not invoke chain when search shed"));
            assertEquals(503, overflowSearchRes.getStatus());
            assertEquals("3", overflowSearchRes.getHeader("Retry-After"));
            assertEquals("no-store", overflowSearchRes.getHeader("Cache-Control"));
            assertEquals(
                    ErrorCodes.SERVICE_OVERLOADED,
                    mapper.readTree(overflowSearchRes.getContentAsString()).path("code").asText());

            var overflowWriteReq = new MockHttpServletRequest("POST", "/api/cart/items");
            overflowWriteReq.setServletPath("/api/cart/items");
            var overflowWriteRes = new MockHttpServletResponse();
            filter.doFilter(overflowWriteReq, overflowWriteRes, (r, s) -> fail("Must not invoke chain when write shed"));
            assertEquals(503, overflowWriteRes.getStatus());
            assertEquals(
                    ErrorCodes.SERVICE_OVERLOADED,
                    mapper.readTree(overflowWriteRes.getContentAsString()).path("code").asText());

            // EMPLOYEE and ADMIN are exempt even when customer lanes are full.
            var opsPassed = new AtomicInteger();
            setRole("ROLE_EMPLOYEE");
            var empReq = new MockHttpServletRequest("GET", "/api/orders");
            empReq.setServletPath("/api/orders");
            var empRes = new MockHttpServletResponse();
            filter.doFilter(empReq, empRes, (r, s) -> opsPassed.incrementAndGet());
            assertEquals(200, empRes.getStatus());

            setRole("ROLE_ADMIN");
            var adminReq = new MockHttpServletRequest("PUT", "/api/foods/1");
            adminReq.setServletPath("/api/foods/1");
            var adminRes = new MockHttpServletResponse();
            filter.doFilter(adminReq, adminRes, (r, s) -> opsPassed.incrementAndGet());
            assertEquals(200, adminRes.getStatus());
            assertEquals(2, opsPassed.get());

            release.countDown();
            searchHold.get(5, TimeUnit.SECONDS);
            writeHold.get(5, TimeUnit.SECONDS);
        }

        assertEquals(0, filter.activeCount(TrafficLaneBulkheadFilter.LANE_SEARCH));
        assertEquals(1, filter.availablePermits(TrafficLaneBulkheadFilter.LANE_SEARCH));
        assertEquals(0, filter.activeCount(TrafficLaneBulkheadFilter.LANE_CUSTOMER_WRITE));
        assertEquals(1, filter.availablePermits(TrafficLaneBulkheadFilter.LANE_CUSTOMER_WRITE));
        assertEquals(0, filter.activeCount(TrafficLaneBulkheadFilter.LANE_OPS));
        assertEquals(
                1.0,
                registry.get(TrafficLaneBulkheadFilter.METRIC_REJECTED)
                        .tag("lane", TrafficLaneBulkheadFilter.LANE_SEARCH)
                        .counter()
                        .count());
        assertEquals(
                1.0,
                registry.get(TrafficLaneBulkheadFilter.METRIC_REJECTED)
                        .tag("lane", TrafficLaneBulkheadFilter.LANE_CUSTOMER_WRITE)
                        .counter()
                        .count());
    }

    @Test
    void releasesPermitWhenDownstreamThrows() throws Exception {
        var filter = new TrafficLaneBulkheadFilter(true, 1, 1, 2L, new ObjectMapper(), null);
        setRole("ROLE_CUSTOMER");
        var req = new MockHttpServletRequest("POST", "/api/orders");
        req.setServletPath("/api/orders");
        var res = new MockHttpServletResponse();

        assertThrows(
                IllegalStateException.class,
                () -> filter.doFilter(req, res, (r, s) -> {
                    throw new IllegalStateException("Simulated downstream failure");
                }));

        assertEquals(0, filter.activeCount(TrafficLaneBulkheadFilter.LANE_CUSTOMER_WRITE));
        assertEquals(1, filter.availablePermits(TrafficLaneBulkheadFilter.LANE_CUSTOMER_WRITE));
    }

    private static void setRole(String role) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        "user-1", "", List.of(new SimpleGrantedAuthority(role))));
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
