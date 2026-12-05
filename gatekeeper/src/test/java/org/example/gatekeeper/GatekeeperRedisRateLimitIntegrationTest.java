package org.example.gatekeeper;

import java.time.Clock;
import java.time.Duration;
import org.example.gatekeeper.ratelimit.EdgeRateLimitStore;
import org.example.gatekeeper.ratelimit.InMemoryEdgeRateLimitStore;
import org.example.gatekeeper.ratelimit.RedisEdgeRateLimitStore;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.testcontainers.containers.GenericContainer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies Gatekeeper Redis Lua edge rate-limiting on real Redis 7 and fail-fast fallback when Redis stops.
 */
class GatekeeperRedisRateLimitIntegrationTest {

    @Test
    void enforcesEdgeIpQuotaInRedisAndFallsBackWhenRedisStops() {
        try (GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379)) {
            redis.start();
            LettuceConnectionFactory connectionFactory =
                    new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
            connectionFactory.afterPropertiesSet();
            try {
                ReactiveStringRedisTemplate template = new ReactiveStringRedisTemplate(connectionFactory);
                String key = "byteme:rl:ip:edge-login:203.0.113.10";
                var store = new RedisEdgeRateLimitStore(
                        template,
                        new InMemoryEdgeRateLimitStore(Clock.systemUTC()),
                        Duration.ofMillis(500));

                EdgeRateLimitStore.RateLimitDecision d1 = store.checkAndIncrement(key, 2, 120).block();
                EdgeRateLimitStore.RateLimitDecision d2 = store.checkAndIncrement(key, 2, 120).block();
                EdgeRateLimitStore.RateLimitDecision d3 = store.checkAndIncrement(key, 2, 120).block();

                assertNotNull(d1);
                assertNotNull(d2);
                assertNotNull(d3);
                assertTrue(d1.allowed());
                assertTrue(d2.allowed());
                assertFalse(d3.allowed());
                assertTrue(d3.retryAfterSeconds() > 0 && d3.retryAfterSeconds() <= 120);
                assertEquals("3", template.opsForValue().get(key).block());

                // Stopping Redis triggers fail-fast fallback to in-memory counter without throwing
                redis.stop();
                EdgeRateLimitStore.RateLimitDecision fallback = store.checkAndIncrement(key, 2, 120).block();
                assertNotNull(fallback);
                assertTrue(fallback.allowed());
            } finally {
                connectionFactory.destroy();
            }
        }
    }
}
