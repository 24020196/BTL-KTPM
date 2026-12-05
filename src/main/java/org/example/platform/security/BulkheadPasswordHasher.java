package org.example.platform.security;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.example.service.PasswordHasher;

/**
 * GoF Decorator around {@link PasswordHasher} implementing a fail-fast Semaphore Bulkhead
 * so CPU-bound BCrypt operations cannot saturate all servlet threads.
 */
public final class BulkheadPasswordHasher implements PasswordHasher {
    public static final String METRIC_ACTIVE = "auth.bcrypt.active";
    public static final String METRIC_REJECTED = "auth.bcrypt.rejected.503";

    private final PasswordHasher delegate;
    private final Semaphore permits;
    private final int maxConcurrent;
    private final long retryAfterSeconds;
    private final AtomicInteger activeCount = new AtomicInteger();
    private final Counter rejectedCounter;

    public BulkheadPasswordHasher(PasswordHasher delegate, int maxConcurrent) {
        this(delegate, maxConcurrent, AuthenticationCapacityExceeded.DEFAULT_RETRY_AFTER_SECONDS, null);
    }

    public BulkheadPasswordHasher(PasswordHasher delegate, int maxConcurrent, long retryAfterSeconds) {
        this(delegate, maxConcurrent, retryAfterSeconds, null);
    }

    public BulkheadPasswordHasher(
            PasswordHasher delegate,
            int maxConcurrent,
            long retryAfterSeconds,
            MeterRegistry meterRegistry) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        if (maxConcurrent < 1) {
            throw new IllegalArgumentException("maxConcurrent phải >= 1");
        }
        this.maxConcurrent = maxConcurrent;
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
        this.permits = new Semaphore(maxConcurrent);
        if (meterRegistry != null) {
            Gauge.builder(METRIC_ACTIVE, activeCount, AtomicInteger::get)
                    .description("Current concurrent BCrypt hashing/verification operations")
                    .register(meterRegistry);
            this.rejectedCounter = Counter.builder(METRIC_REJECTED)
                    .description("Auth requests rejected with 503 due to BCrypt bulkhead saturation")
                    .register(meterRegistry);
        } else {
            this.rejectedCounter = null;
        }
    }

    @Override
    public String hash(String rawPassword) {
        return guarded(() -> delegate.hash(rawPassword));
    }

    @Override
    public boolean matches(String rawPassword, String storedHash) {
        return guarded(() -> delegate.matches(rawPassword, storedHash));
    }

    public int activeCount() {
        return activeCount.get();
    }

    public int availablePermits() {
        return permits.availablePermits();
    }

    public int maxConcurrent() {
        return maxConcurrent;
    }

    private <T> T guarded(Supplier<T> action) {
        if (!permits.tryAcquire()) {
            if (rejectedCounter != null) {
                rejectedCounter.increment();
            }
            throw new AuthenticationCapacityExceeded(retryAfterSeconds);
        }
        activeCount.incrementAndGet();
        try {
            return action.get();
        } finally {
            activeCount.decrementAndGet();
            permits.release();
        }
    }
}
