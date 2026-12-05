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
import org.example.platform.security.AuthenticationCapacityExceeded;
import org.example.shared.api.ErrorCodes;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Auth-specific in-flight admission filter that sheds excess {@code /api/auth/*} traffic early
 * with HTTP {@code 503 AUTH_BUSY} so menu reads and order checkout stay responsive during auth storms.
 */
public final class LoadSheddingFilter extends OncePerRequestFilter {
    public static final String METRIC_ACTIVE = "auth.load_shedding.active";
    public static final String METRIC_REJECTED = "auth.load_shedding.rejected.503";

    private static final String LOGIN_PATH = "/api/auth/token";
    private static final String REGISTER_PATH = "/api/auth/register";
    private static final String DEFAULT_MESSAGE = "Hệ thống xác thực đang quá tải, vui lòng thử lại sau.";

    private final Semaphore permits;
    private final int maxInFlight;
    private final long retryAfterSeconds;
    private final ObjectMapper json;
    private final AtomicInteger activeCount = new AtomicInteger();
    private final Counter rejectedCounter;

    public LoadSheddingFilter(int maxInFlight, long retryAfterSeconds, ObjectMapper json) {
        this(maxInFlight, retryAfterSeconds, json, null);
    }

    public LoadSheddingFilter(int maxInFlight, long retryAfterSeconds, ObjectMapper json, MeterRegistry meterRegistry) {
        if (maxInFlight < 1) {
            throw new IllegalArgumentException("maxInFlight phải >= 1");
        }
        this.maxInFlight = maxInFlight;
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
        this.json = Objects.requireNonNull(json, "json must not be null");
        this.permits = new Semaphore(maxInFlight);
        if (meterRegistry != null) {
            Gauge.builder(METRIC_ACTIVE, activeCount, AtomicInteger::get)
                    .description("Current in-flight authentication requests admitted by LoadSheddingFilter")
                    .register(meterRegistry);
            this.rejectedCounter = Counter.builder(METRIC_REJECTED)
                    .description("Auth requests shed with 503 by LoadSheddingFilter")
                    .register(meterRegistry);
        } else {
            this.rejectedCounter = null;
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) {
            return true;
        }
        String path = request.getServletPath();
        return !LOGIN_PATH.equals(path) && !REGISTER_PATH.equals(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!permits.tryAcquire()) {
            if (rejectedCounter != null) {
                rejectedCounter.increment();
            }
            writeAuthBusy(request, response, retryAfterSeconds, DEFAULT_MESSAGE);
            return;
        }
        activeCount.incrementAndGet();
        try {
            chain.doFilter(request, response);
        } catch (AuthenticationCapacityExceeded e) {
            if (!response.isCommitted()) {
                writeAuthBusy(request, response, e.retryAfterSeconds(), e.getMessage());
            }
        } finally {
            activeCount.decrementAndGet();
            permits.release();
        }
    }

    public int activeCount() {
        return activeCount.get();
    }

    public int availablePermits() {
        return permits.availablePermits();
    }

    public int maxInFlight() {
        return maxInFlight;
    }

    private void writeAuthBusy(HttpServletRequest request, HttpServletResponse response, long retryAfter, String message)
            throws IOException {
        response.setStatus(503);
        response.setContentType("application/json");
        response.setHeader("Retry-After", Long.toString(Math.max(1L, retryAfter)));
        response.setHeader("Cache-Control", "no-store");
        json.writeValue(
                response.getOutputStream(),
                new ApiError(503, ErrorCodes.AUTH_BUSY, message, request.getRequestURI()));
    }
}
