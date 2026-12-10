package org.example.platform.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.common.ApiError;
import org.example.shared.api.ErrorCodes;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Role-aware in-flight lane bulkhead inside {@code protectedApi}.
 * Caps heavy {@code search} and {@code customer_write} paths with fail-fast {@code 503 SERVICE_OVERLOADED}
 * while exempting {@code EMPLOYEE}/{@code ADMIN} traffic to preserve operational headroom.
 */
public final class TrafficLaneBulkheadFilter extends OncePerRequestFilter {
    public static final String METRIC_ACTIVE = "byteme.bulkhead.lane.active";
    public static final String METRIC_REJECTED = "byteme.bulkhead.lane.rejected.503";
    public static final String LANE_SEARCH = "search";
    public static final String LANE_CUSTOMER_WRITE = "customer_write";
    public static final String LANE_OPS = "ops";

    private static final String OVERLOAD_MESSAGE = "Hệ thống đang quá tải ở luồng khách hàng, vui lòng thử lại sau.";

    private final boolean enabled;
    private final long retryAfterSeconds;
    private final ObjectMapper json;

    private final Semaphore searchPermits;
    private final Semaphore customerWritePermits;
    private final AtomicInteger searchActive = new AtomicInteger();
    private final AtomicInteger customerWriteActive = new AtomicInteger();
    private final AtomicInteger opsActive = new AtomicInteger();
    private final Counter searchRejected;
    private final Counter customerWriteRejected;

    public TrafficLaneBulkheadFilter(
            boolean enabled,
            int searchMaxInFlight,
            int customerWriteMaxInFlight,
            long retryAfterSeconds,
            ObjectMapper json,
            MeterRegistry meterRegistry) {
        if (searchMaxInFlight < 1 || customerWriteMaxInFlight < 1) {
            throw new IllegalArgumentException("Lane bulkhead permits phải >= 1");
        }
        this.enabled = enabled;
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
        this.json = Objects.requireNonNull(json, "json must not be null");
        this.searchPermits = new Semaphore(searchMaxInFlight);
        this.customerWritePermits = new Semaphore(customerWriteMaxInFlight);

        if (meterRegistry != null) {
            Gauge.builder(METRIC_ACTIVE, searchActive, AtomicInteger::get)
                    .tag("lane", LANE_SEARCH)
                    .description("Current in-flight requests admitted to traffic lane")
                    .register(meterRegistry);
            Gauge.builder(METRIC_ACTIVE, customerWriteActive, AtomicInteger::get)
                    .tag("lane", LANE_CUSTOMER_WRITE)
                    .description("Current in-flight requests admitted to traffic lane")
                    .register(meterRegistry);
            Gauge.builder(METRIC_ACTIVE, opsActive, AtomicInteger::get)
                    .tag("lane", LANE_OPS)
                    .description("Current in-flight requests admitted to traffic lane")
                    .register(meterRegistry);
            this.searchRejected = Counter.builder(METRIC_REJECTED)
                    .tag("lane", LANE_SEARCH)
                    .description("Requests rejected with 503 due to traffic lane saturation")
                    .register(meterRegistry);
            this.customerWriteRejected = Counter.builder(METRIC_REJECTED)
                    .tag("lane", LANE_CUSTOMER_WRITE)
                    .description("Requests rejected with 503 due to traffic lane saturation")
                    .register(meterRegistry);
        } else {
            this.searchRejected = null;
            this.customerWriteRejected = null;
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isOpsAuthenticated()) {
            opsActive.incrementAndGet();
            try {
                chain.doFilter(request, response);
            } finally {
                opsActive.decrementAndGet();
            }
            return;
        }

        String lane = classifyNonOpsLane(request.getMethod(), resolvePath(request));
        if (lane == null) {
            chain.doFilter(request, response);
            return;
        }

        Semaphore permits = LANE_SEARCH.equals(lane) ? searchPermits : customerWritePermits;
        AtomicInteger active = LANE_SEARCH.equals(lane) ? searchActive : customerWriteActive;
        Counter rejected = LANE_SEARCH.equals(lane) ? searchRejected : customerWriteRejected;

        if (!permits.tryAcquire()) {
            if (rejected != null) {
                rejected.increment();
            }
            writeOverloaded(request, response);
            return;
        }
        active.incrementAndGet();
        try {
            chain.doFilter(request, response);
        } finally {
            active.decrementAndGet();
            permits.release();
        }
    }

    public int activeCount(String lane) {
        return switch (lane) {
            case LANE_SEARCH -> searchActive.get();
            case LANE_CUSTOMER_WRITE -> customerWriteActive.get();
            case LANE_OPS -> opsActive.get();
            default -> 0;
        };
    }

    public int availablePermits(String lane) {
        return switch (lane) {
            case LANE_SEARCH -> searchPermits.availablePermits();
            case LANE_CUSTOMER_WRITE -> customerWritePermits.availablePermits();
            default -> 0;
        };
    }

    private static boolean isOpsAuthenticated() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getAuthorities() == null) {
            return false;
        }
        for (GrantedAuthority authority : auth.getAuthorities()) {
            String role = authority.getAuthority();
            if ("ROLE_EMPLOYEE".equals(role) || "ROLE_ADMIN".equals(role)) {
                return true;
            }
        }
        return false;
    }

    private static String classifyNonOpsLane(String method, String path) {
        if (method == null || path == null) {
            return null;
        }
        if ("GET".equals(method) && "/api/foods/search".equals(path)) {
            return LANE_SEARCH;
        }
        if (("/api/cart".equals(path) || path.startsWith("/api/cart/"))
                && ("POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method))) {
            return LANE_CUSTOMER_WRITE;
        }
        if ("POST".equals(method) && "/api/orders".equals(path)) {
            return LANE_CUSTOMER_WRITE;
        }
        if ("DELETE".equals(method) && path.startsWith("/api/orders/")) {
            return LANE_CUSTOMER_WRITE;
        }
        return null;
    }

    private static String resolvePath(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        return path != null ? path : "";
    }

    private void writeOverloaded(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setStatus(503);
        response.setContentType("application/json");
        response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        response.setHeader("Cache-Control", "no-store");
        json.writeValue(
                response.getOutputStream(),
                new ApiError(503, ErrorCodes.SERVICE_OVERLOADED, OVERLOAD_MESSAGE, request.getRequestURI()));
    }
}
