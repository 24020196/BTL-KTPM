package org.example.platform.security;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Thread-safe in-memory fixed-window rate limit store with bounded key count and periodic cleanup.
 */
public final class InMemoryRateLimitStore implements RateLimitStore {
    static final int MAX_BUCKETS = 100_000;

    private record Bucket(long startEpochSecond, int count) {}

    private final Map<String, Bucket> buckets = new HashMap<>();
    private final Clock clock;
    private long nextCleanup;

    public InMemoryRateLimitStore(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public synchronized Decision consume(String key, int limit, long windowSeconds) {
        long now = clock.instant().getEpochSecond();
        if (now >= nextCleanup) {
            buckets.entrySet().removeIf(e -> now >= e.getValue().startEpochSecond() + windowSeconds);
            nextCleanup = now + windowSeconds;
        }
        Bucket old = buckets.get(key);
        if (old != null && now >= old.startEpochSecond() + windowSeconds) {
            old = null;
        }
        if (old != null && old.count() >= limit) {
            return Decision.deny(Math.max(1L, old.startEpochSecond() + windowSeconds - now));
        }
        if (old == null && buckets.size() >= MAX_BUCKETS) {
            return Decision.deny(windowSeconds);
        }
        buckets.put(key, old == null ? new Bucket(now, 1) : new Bucket(old.startEpochSecond(), old.count() + 1));
        return Decision.allow();
    }
}
