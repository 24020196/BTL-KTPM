package org.example;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.example.platform.security.InMemoryRateLimitStore;
import org.example.platform.security.RateLimitStore;
import org.example.platform.security.RedisRateLimitStore;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisRateLimitStoreTest {

    @Test
    @SuppressWarnings("unchecked")
    void allowsAndDeniesBasedOnAtomicLuaScriptResponse() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RateLimitStore fallback = new InMemoryRateLimitStore(Clock.fixed(Instant.parse("2026-12-05T07:00:00Z"), ZoneOffset.UTC));
        var store = new RedisRateLimitStore(redis, fallback);

        when(redis.execute(any(RedisScript.class), eq(List.of("byteme:rl:ip:login:1.2.3.4")), eq("900")))
                .thenReturn(List.of(1L, 900L))
                .thenReturn(List.of(2L, 880L))
                .thenReturn(List.of(3L, 875L));

        assertTrue(store.consume("byteme:rl:ip:login:1.2.3.4", 2, 900).allowed());
        assertTrue(store.consume("byteme:rl:ip:login:1.2.3.4", 2, 900).allowed());
        RateLimitStore.Decision denied = store.consume("byteme:rl:ip:login:1.2.3.4", 2, 900);
        assertFalse(denied.allowed());
        assertEquals(875L, denied.retryAfterSeconds());
    }

    @Test
    @SuppressWarnings("unchecked")
    void failsFastToInMemoryFallbackWhenRedisThrows() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new RedisConnectionFailureException("Connection refused"));

        var fallback = new InMemoryRateLimitStore(Clock.fixed(Instant.parse("2026-12-05T07:00:00Z"), ZoneOffset.UTC));
        var store = new RedisRateLimitStore(redis, fallback);

        assertTrue(store.consume("byteme:rl:ip:register:9.9.9.9", 2, 300).allowed());
        assertTrue(store.consume("byteme:rl:ip:register:9.9.9.9", 2, 300).allowed());
        RateLimitStore.Decision denied = store.consume("byteme:rl:ip:register:9.9.9.9", 2, 300);
        assertFalse(denied.allowed());
        assertEquals(300L, denied.retryAfterSeconds());
    }
}
