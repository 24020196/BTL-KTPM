package org.example;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.example.platform.config.RedisCacheConfiguration;
import org.example.platform.security.InMemoryRateLimitStore;
import org.example.platform.security.LoginRateLimiter;
import org.example.platform.security.RedisRateLimitStore;
import org.example.shared.api.ErrorCodes;
import org.example.shared.api.RedisKeys;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;

/**
 * Verifies shared Redis Lua fixed-window rate limiting across multiple instances and fail-fast fallback.
 */
class RedisRateLimitIntegrationTest {

    @Test
    void sharedQuotaAcrossNodesAndFailFastFallbackWhenRedisStops() {
        try (GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379)) {
            redis.start();
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(RedisAutoConfiguration.class))
                    .withUserConfiguration(RedisCacheConfiguration.class)
                    .withPropertyValues(
                            "byteme.cache.enabled=false",
                            "byteme.rate-limit.redis-enabled=true",
                            "spring.data.redis.timeout=500ms",
                            "spring.data.redis.host=" + redis.getHost(),
                            "spring.data.redis.port=" + redis.getMappedPort(6379))
                    .run(context -> {
                        StringRedisTemplate template = context.getBean(StringRedisTemplate.class);
                        awaitRedis(template);

                        var node1 = new LoginRateLimiter(
                                new RedisRateLimitStore(template, new InMemoryRateLimitStore(Clock.systemUTC())),
                                2, 2, 2, 120);
                        var node2 = new LoginRateLimiter(
                                new RedisRateLimitStore(template, new InMemoryRateLimitStore(Clock.systemUTC())),
                                2, 2, 2, 120);

                        node1.registerIp("198.51.100.7");
                        node2.registerIp("198.51.100.7");
                        var ex = assertThrows(LoginRateLimiter.LimitExceeded.class,
                                () -> node1.registerIp("198.51.100.7"));
                        assertEquals(ErrorCodes.REGISTER_RATE_LIMITED, ex.code());
                        assertTrue(ex.retryAfter() > 0 && ex.retryAfter() <= 120);

                        String key = RedisKeys.rateLimitIp("register", "198.51.100.7");
                        Long ttl = template.getExpire(key, TimeUnit.SECONDS);
                        assertNotNull(ttl);
                        assertTrue(ttl > 0 && ttl <= 120);

                        // Stop Redis: node1 must fail fast to local in-memory fallback without hanging.
                        redis.stop();
                        assertTimeout(Duration.ofSeconds(3), () -> {
                            node1.ip("198.51.100.8");
                            node1.ip("198.51.100.8");
                            assertThrows(LoginRateLimiter.LimitExceeded.class, () -> node1.ip("198.51.100.8"));
                        });
                    });
        }
    }

    private static void awaitRedis(StringRedisTemplate template) throws InterruptedException {
        for (int attempt = 0; attempt < 50; attempt++) {
            try {
                template.hasKey("byteme:rl:ping");
                return;
            } catch (RuntimeException ignored) {
                Thread.sleep(100);
            }
        }
        fail("Redis container did not become ready in time");
    }
}
