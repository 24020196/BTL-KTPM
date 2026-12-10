package org.example.gatekeeper.filter;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.gatekeeper.config.GatekeeperProperties;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Edge WebFlux lane bulkhead running after JWT verification.
 * Caps {@code auth}, {@code search}, and {@code customer_write} in-flight requests with fail-fast 503
 * while exempting verified {@code EMPLOYEE} and {@code ADMIN} traffic.
 */
public final class EdgeBulkheadFilter implements GlobalFilter, Ordered {
    public static final int ORDER = -150;
    public static final String METRIC_ACTIVE = "gatekeeper.bulkhead.active";
    public static final String METRIC_REJECTED = "gatekeeper.bulkhead.rejected.503";
    public static final String LANE_AUTH = "auth";
    public static final String LANE_SEARCH = "search";
    public static final String LANE_CUSTOMER_WRITE = "customer_write";
    public static final String LANE_OPS = "ops";

    private static final String CODE_AUTH_BUSY = "AUTH_BUSY";
    private static final String CODE_SERVICE_OVERLOADED = "SERVICE_OVERLOADED";

    private final GatekeeperProperties.Bulkhead config;
    private final GatekeeperErrorWriter errorWriter;

    private final AtomicInteger authActive = new AtomicInteger();
    private final AtomicInteger searchActive = new AtomicInteger();
    private final AtomicInteger customerWriteActive = new AtomicInteger();
    private final AtomicInteger opsActive = new AtomicInteger();

    private final Counter authRejected;
    private final Counter searchRejected;
    private final Counter customerWriteRejected;

    public EdgeBulkheadFilter(
            GatekeeperProperties.Bulkhead config,
            GatekeeperErrorWriter errorWriter,
            MeterRegistry meterRegistry) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.errorWriter = Objects.requireNonNull(errorWriter, "errorWriter must not be null");
        if (meterRegistry != null) {
            registerActiveGauge(meterRegistry, LANE_AUTH, authActive);
            registerActiveGauge(meterRegistry, LANE_SEARCH, searchActive);
            registerActiveGauge(meterRegistry, LANE_CUSTOMER_WRITE, customerWriteActive);
            registerActiveGauge(meterRegistry, LANE_OPS, opsActive);
            this.authRejected = registerRejectedCounter(meterRegistry, LANE_AUTH);
            this.searchRejected = registerRejectedCounter(meterRegistry, LANE_SEARCH);
            this.customerWriteRejected = registerRejectedCounter(meterRegistry, LANE_CUSTOMER_WRITE);
        } else {
            this.authRejected = null;
            this.searchRejected = null;
            this.customerWriteRejected = null;
        }
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!config.enabled()) {
            return chain.filter(exchange);
        }

        String role = exchange.getAttribute(GatekeeperHeaders.ATTR_USER_ROLE);
        if ("EMPLOYEE".equals(role) || "ADMIN".equals(role)) {
            opsActive.incrementAndGet();
            return executeWithRelease(exchange, chain, opsActive);
        }

        HttpMethod method = exchange.getRequest().getMethod();
        String path = exchange.getRequest().getURI().getRawPath();
        String lane = classifyNonOpsLane(method, path);
        if (lane == null) {
            return chain.filter(exchange);
        }

        AtomicInteger counter = activeCounter(lane);
        int limit = maxInFlightFor(lane);
        if (!tryAcquire(counter, limit)) {
            Counter rejected = rejectedCounter(lane);
            if (rejected != null) {
                rejected.increment();
            }
            String code = LANE_AUTH.equals(lane) ? CODE_AUTH_BUSY : CODE_SERVICE_OVERLOADED;
            String message = LANE_AUTH.equals(lane)
                    ? "Hệ thống xác thực đang quá tải, vui lòng thử lại sau."
                    : "Hệ thống đang quá tải ở luồng khách hàng, vui lòng thử lại sau.";
            HttpHeaders extra = new HttpHeaders();
            extra.set(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1L, config.retryAfterSeconds())));
            return errorWriter.write(exchange, HttpStatus.SERVICE_UNAVAILABLE, code, message, extra);
        }

        return executeWithRelease(exchange, chain, counter);
    }

    public int activeCount(String lane) {
        return switch (lane) {
            case LANE_AUTH -> authActive.get();
            case LANE_SEARCH -> searchActive.get();
            case LANE_CUSTOMER_WRITE -> customerWriteActive.get();
            case LANE_OPS -> opsActive.get();
            default -> 0;
        };
    }

    private static Mono<Void> executeWithRelease(
            ServerWebExchange exchange,
            GatewayFilterChain chain,
            AtomicInteger activeCounter) {
        AtomicBoolean released = new AtomicBoolean(false);
        Runnable releaseOnce = () -> {
            if (released.compareAndSet(false, true)) {
                activeCounter.decrementAndGet();
            }
        };
        try {
            return chain.filter(exchange).doFinally(signal -> releaseOnce.run());
        } catch (Throwable ex) {
            releaseOnce.run();
            throw ex;
        }
    }

    private static boolean tryAcquire(AtomicInteger counter, int limit) {
        while (true) {
            int current = counter.get();
            if (current >= limit) {
                return false;
            }
            if (counter.compareAndSet(current, current + 1)) {
                return true;
            }
        }
    }

    private AtomicInteger activeCounter(String lane) {
        return switch (lane) {
            case LANE_AUTH -> authActive;
            case LANE_SEARCH -> searchActive;
            case LANE_CUSTOMER_WRITE -> customerWriteActive;
            default -> opsActive;
        };
    }

    private int maxInFlightFor(String lane) {
        return switch (lane) {
            case LANE_AUTH -> config.authMaxInFlight();
            case LANE_SEARCH -> config.searchMaxInFlight();
            case LANE_CUSTOMER_WRITE -> config.customerWriteMaxInFlight();
            default -> Integer.MAX_VALUE;
        };
    }

    private Counter rejectedCounter(String lane) {
        return switch (lane) {
            case LANE_AUTH -> authRejected;
            case LANE_SEARCH -> searchRejected;
            case LANE_CUSTOMER_WRITE -> customerWriteRejected;
            default -> null;
        };
    }

    private static String classifyNonOpsLane(HttpMethod method, String path) {
        if (method == null || path == null) {
            return null;
        }
        if (HttpMethod.POST.equals(method)
                && ("/api/auth/token".equals(path) || "/api/auth/register".equals(path))) {
            return LANE_AUTH;
        }
        if (HttpMethod.GET.equals(method) && "/api/foods/search".equals(path)) {
            return LANE_SEARCH;
        }
        if (("/api/cart".equals(path) || path.startsWith("/api/cart/"))
                && (HttpMethod.POST.equals(method)
                || HttpMethod.PUT.equals(method)
                || HttpMethod.DELETE.equals(method))) {
            return LANE_CUSTOMER_WRITE;
        }
        if (HttpMethod.POST.equals(method) && "/api/orders".equals(path)) {
            return LANE_CUSTOMER_WRITE;
        }
        if (HttpMethod.DELETE.equals(method) && path.startsWith("/api/orders/")) {
            return LANE_CUSTOMER_WRITE;
        }
        return null;
    }

    private static void registerActiveGauge(MeterRegistry registry, String lane, AtomicInteger counter) {
        Gauge.builder(METRIC_ACTIVE, counter, AtomicInteger::get)
                .tag("lane", lane)
                .description("Current in-flight requests admitted by Gatekeeper lane bulkhead")
                .register(registry);
    }

    private static Counter registerRejectedCounter(MeterRegistry registry, String lane) {
        return Counter.builder(METRIC_REJECTED)
                .tag("lane", lane)
                .description("Requests shed at the edge with 503 due to lane bulkhead saturation")
                .register(registry);
    }
}
