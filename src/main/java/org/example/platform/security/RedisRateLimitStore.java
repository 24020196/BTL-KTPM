package org.example.platform.security;

import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

/**
 * Redis-backed fixed-window rate limit store using an atomic Lua script.
 * Fails fast to the local in-memory store (no retry loop) when Redis is unavailable.
 */
public final class RedisRateLimitStore implements RateLimitStore {
    private static final Logger log = LoggerFactory.getLogger(RedisRateLimitStore.class);

    static final String LUA_FIXED_WINDOW = """
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
                redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
            end
            local ttl = redis.call('TTL', KEYS[1])
            if ttl < 0 then
                redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
                ttl = tonumber(ARGV[1])
            end
            return {count, ttl}
            """;

    private static final DefaultRedisScript<List> SCRIPT = createScript();

    private final StringRedisTemplate redisTemplate;
    private final RateLimitStore fallback;

    public RedisRateLimitStore(StringRedisTemplate redisTemplate, RateLimitStore fallback) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate must not be null");
        this.fallback = Objects.requireNonNull(fallback, "fallback must not be null");
    }

    @Override
    public Decision consume(String key, int limit, long windowSeconds) {
        try {
            List<?> result = redisTemplate.execute(SCRIPT, List.of(key), Long.toString(windowSeconds));
            if (result == null || result.size() < 2) {
                log.warn("Redis rate-limit trả kết quả rỗng cho key {}, chuyển sang bộ đếm in-memory.", key);
                return fallback.consume(key, limit, windowSeconds);
            }
            long count = toLong(result.get(0));
            long ttl = toLong(result.get(1));
            if (count > limit) {
                return Decision.deny(ttl > 0 ? ttl : windowSeconds);
            }
            return Decision.allow();
        } catch (RuntimeException e) {
            log.warn("Redis rate-limit lỗi tại key {}, chuyển sang bộ đếm in-memory: {}", key, e.getMessage());
            return fallback.consume(key, limit, windowSeconds);
        }
    }

    private static long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    @SuppressWarnings("rawtypes")
    private static DefaultRedisScript<List> createScript() {
        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setScriptText(LUA_FIXED_WINDOW);
        script.setResultType(List.class);
        return script;
    }
}
