package org.example.gatekeeper.ratelimit;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import reactor.core.publisher.Mono;

/**
 * Atomic Redis fixed-window rate limiter with fail-fast fallback to in-memory counter.
 */
public final class RedisEdgeRateLimitStore implements EdgeRateLimitStore {
    private static final Logger log = LoggerFactory.getLogger(RedisEdgeRateLimitStore.class);

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> INCREMENT_SCRIPT = RedisScript.of(
            "local count = redis.call('INCR', KEYS[1]) "
                    + "if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end "
                    + "local pttl = redis.call('PTTL', KEYS[1]) "
                    + "return {count, pttl}",
            List.class);

    private final ReactiveStringRedisTemplate redisTemplate;
    private final EdgeRateLimitStore fallback;
    private final Duration timeout;

    public RedisEdgeRateLimitStore(
            ReactiveStringRedisTemplate redisTemplate,
            EdgeRateLimitStore fallback,
            Duration timeout) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate must not be null");
        this.fallback = Objects.requireNonNull(fallback, "fallback must not be null");
        this.timeout = Objects.requireNonNull(timeout, "timeout must not be null");
    }

    @Override
    public Mono<RateLimitDecision> checkAndIncrement(String key, int limit, long windowSeconds) {
        long windowMillis = Math.max(1L, windowSeconds) * 1000L;
        return redisTemplate
                .execute(INCREMENT_SCRIPT, List.of(key), List.of(Long.toString(windowMillis)))
                .next()
                .timeout(timeout)
                .map(result -> toDecision(result, limit, windowSeconds))
                .switchIfEmpty(Mono.defer(() -> {
                    log.warn("Redis edge rate limit returned empty result for key={}, falling back to in-memory", key);
                    return fallback.checkAndIncrement(key, limit, windowSeconds);
                }))
                .onErrorResume(ex -> {
                    log.warn("Redis edge rate limit failed for key={} ({}), falling back to in-memory", key, ex.toString());
                    return fallback.checkAndIncrement(key, limit, windowSeconds);
                });
    }

    private static RateLimitDecision toDecision(List<?> result, int limit, long windowSeconds) {
        if (result == null || result.size() < 2) {
            throw new IllegalStateException("Unexpected Redis Lua script result");
        }
        long count = ((Number) result.get(0)).longValue();
        long pttl = ((Number) result.get(1)).longValue();
        long retryAfter = pttl > 0 ? Math.max(1L, (pttl + 999L) / 1000L) : Math.max(1L, windowSeconds);
        return new RateLimitDecision(count <= limit, retryAfter);
    }
}
