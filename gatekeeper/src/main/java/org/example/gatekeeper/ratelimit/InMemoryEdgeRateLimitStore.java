package org.example.gatekeeper.ratelimit;

import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.publisher.Mono;

/**
 * Thread-safe in-memory fixed-window rate limit fallback for the edge gatekeeper.
 */
public final class InMemoryEdgeRateLimitStore implements EdgeRateLimitStore {
    private final Clock clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public InMemoryEdgeRateLimitStore(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public Mono<RateLimitDecision> checkAndIncrement(String key, int limit, long windowSeconds) {
        return Mono.fromSupplier(() -> checkSync(key, limit, windowSeconds));
    }

    private RateLimitDecision checkSync(String key, int limit, long windowSeconds) {
        long nowMillis = clock.instant().toEpochMilli();
        long windowMillis = Math.max(1L, windowSeconds) * 1000L;
        if (windows.size() > 20_000) {
            windows.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= nowMillis);
        }
        final boolean[] allowed = new boolean[1];
        final long[] retryAfterSeconds = new long[1];
        windows.compute(key, (k, existing) -> {
            if (existing == null || existing.expiresAtMillis <= nowMillis) {
                Window created = new Window(nowMillis + windowMillis, 1);
                allowed[0] = limit >= 1;
                retryAfterSeconds[0] = Math.max(1L, windowSeconds);
                return created;
            }
            existing.count++;
            allowed[0] = existing.count <= limit;
            long remainingMs = Math.max(1L, existing.expiresAtMillis - nowMillis);
            retryAfterSeconds[0] = Math.max(1L, (remainingMs + 999L) / 1000L);
            return existing;
        });
        return new RateLimitDecision(allowed[0], retryAfterSeconds[0]);
    }

    private static final class Window {
        final long expiresAtMillis;
        int count;

        Window(long expiresAtMillis, int count) {
            this.expiresAtMillis = expiresAtMillis;
            this.count = count;
        }
    }
}
