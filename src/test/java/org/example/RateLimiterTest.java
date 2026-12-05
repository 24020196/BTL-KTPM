package org.example;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.platform.security.InMemoryRateLimitStore;
import org.example.platform.security.LoginRateLimiter;
import org.example.platform.security.RateLimitStore;
import org.example.shared.api.ErrorCodes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RateLimiterTest {
    static final class MutableClock extends Clock {
        Instant time = Instant.parse("2026-10-07T00:00:00Z");
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId z) { return this; }
        public Instant instant() { return time; }
    }

    @Test
    void fixedWindowAndIndependentBuckets() {
        var clock = new MutableClock();
        var quota = new LoginRateLimiter(clock, 10, 100, 900);
        for (int i = 0; i < 10; i++) quota.email("a@example.test");
        var emailEx = assertThrows(LoginRateLimiter.LimitExceeded.class, () -> quota.email("a@example.test"));
        assertEquals(900, emailEx.retryAfter());
        assertEquals(ErrorCodes.LOGIN_RATE_LIMITED, emailEx.code());
        quota.email("b@example.test");
        for (int i = 0; i < 100; i++) quota.ip("127.0.0.1");
        assertThrows(LoginRateLimiter.LimitExceeded.class, () -> quota.ip("127.0.0.1"));
        clock.time = clock.time.plusSeconds(900);
        quota.email("a@example.test");
        quota.ip("127.0.0.1");
    }

    @Test
    void concurrentRequestsCannotOverrunQuota() throws Exception {
        var quota = new LoginRateLimiter(new MutableClock(), 10, 100, 900);
        var accepted = new AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var work = new ArrayList<Future<?>>();
            for (int i = 0; i < 40; i++) {
                work.add(pool.submit(() -> {
                    try {
                        quota.email("same@example.test");
                        accepted.incrementAndGet();
                    } catch (LoginRateLimiter.LimitExceeded ignored) {}
                }));
            }
            for (var f : work) f.get(5, TimeUnit.SECONDS);
        }
        assertEquals(10, accepted.get());
    }

    @Test
    void registerIpUsesDedicatedQuotaAndSharedRedisKeyContract() {
        var keysSeen = new ArrayList<String>();
        var clock = new MutableClock();
        var delegate = new InMemoryRateLimitStore(clock);
        RateLimitStore recordingStore = (key, limit, window) -> {
            keysSeen.add(key);
            return delegate.consume(key, limit, window);
        };
        var quota = new LoginRateLimiter(recordingStore, 5, 10, 2, 600);

        quota.registerIp("10.1.1.1");
        quota.registerIp("10.1.1.1");
        var registerEx = assertThrows(LoginRateLimiter.LimitExceeded.class, () -> quota.registerIp("10.1.1.1"));
        assertEquals(ErrorCodes.REGISTER_RATE_LIMITED, registerEx.code());
        assertEquals(600, registerEx.retryAfter());

        // Login IP bucket for the same IP remains independent.
        quota.ip("10.1.1.1");
        quota.email("USER@Example.Test");

        assertTrue(keysSeen.contains("byteme:rl:ip:register:10.1.1.1"));
        assertTrue(keysSeen.contains("byteme:rl:ip:login:10.1.1.1"));
        assertTrue(keysSeen.stream().anyMatch(k -> k.startsWith("byteme:rl:email:") && k.length() == "byteme:rl:email:".length() + 64));
    }

    @Test
    void recordsMicrometerRateLimitMetricsByRouteAndDimension() {
        var registry = new SimpleMeterRegistry();
        var clock = new MutableClock();
        var quota = new LoginRateLimiter(new InMemoryRateLimitStore(clock), 1, 1, 1, 600, registry);

        quota.email("m@example.test");
        assertThrows(LoginRateLimiter.LimitExceeded.class, () -> quota.email("m@example.test"));

        quota.ip("10.0.0.1");
        assertThrows(LoginRateLimiter.LimitExceeded.class, () -> quota.ip("10.0.0.1"));

        quota.registerIp("10.0.0.1");
        assertThrows(LoginRateLimiter.LimitExceeded.class, () -> quota.registerIp("10.0.0.1"));

        assertEquals(1.0, registry.get(LoginRateLimiter.METRIC_RATE_LIMITED)
                .tag("route", "login").tag("dimension", "email").counter().count());
        assertEquals(1.0, registry.get(LoginRateLimiter.METRIC_RATE_LIMITED)
                .tag("route", "login").tag("dimension", "ip").counter().count());
        assertEquals(1.0, registry.get(LoginRateLimiter.METRIC_RATE_LIMITED)
                .tag("route", "register").tag("dimension", "ip").counter().count());
    }
}
