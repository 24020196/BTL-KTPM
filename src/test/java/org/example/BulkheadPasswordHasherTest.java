package org.example;

import static org.junit.jupiter.api.Assertions.*;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.platform.security.AuthenticationCapacityExceeded;
import org.example.platform.security.BulkheadPasswordHasher;
import org.example.service.PasswordHasher;
import org.example.shared.api.ErrorCodes;
import org.junit.jupiter.api.Test;

class BulkheadPasswordHasherTest {

    @Test
    void rejectsInvalidMaxConcurrent() {
        PasswordHasher delegate = new PasswordHasher() {
            @Override public String hash(String rawPassword) { return rawPassword; }
            @Override public boolean matches(String rawPassword, String storedHash) { return rawPassword.equals(storedHash); }
        };
        assertThrows(IllegalArgumentException.class, () -> new BulkheadPasswordHasher(delegate, 0));
        assertThrows(IllegalArgumentException.class, () -> new BulkheadPasswordHasher(delegate, -2));
    }

    @Test
    void enforcesConcurrencyLimitAndFailsFastWhenSaturated() throws Exception {
        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var maxObserved = new AtomicInteger();
        var current = new AtomicInteger();

        PasswordHasher slowDelegate = new PasswordHasher() {
            @Override public String hash(String rawPassword) {
                int now = current.incrementAndGet();
                maxObserved.accumulateAndGet(now, Math::max);
                entered.countDown();
                try {
                    assertTrue(release.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                } finally {
                    current.decrementAndGet();
                }
                return "hashed:" + rawPassword;
            }

            @Override public boolean matches(String rawPassword, String storedHash) {
                return hash(rawPassword).equals(storedHash);
            }
        };

        var registry = new SimpleMeterRegistry();
        var bulkhead = new BulkheadPasswordHasher(slowDelegate, 2, 3L, registry);
        try (var pool = Executors.newFixedThreadPool(3)) {
            Future<String> f1 = pool.submit(() -> bulkhead.hash("p1"));
            Future<Boolean> f2 = pool.submit(() -> bulkhead.matches("p2", "hashed:p2"));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertEquals(2, bulkhead.activeCount());
            assertEquals(0, bulkhead.availablePermits());
            assertEquals(2.0, registry.get(BulkheadPasswordHasher.METRIC_ACTIVE).gauge().value());

            AuthenticationCapacityExceeded ex = assertThrows(
                    AuthenticationCapacityExceeded.class,
                    () -> bulkhead.matches("p3", "hashed:p3"));
            assertEquals(ErrorCodes.AUTH_BUSY, ex.code());
            assertEquals(3L, ex.retryAfterSeconds());
            assertEquals(1.0, registry.get(BulkheadPasswordHasher.METRIC_REJECTED).counter().count());

            release.countDown();
            assertEquals("hashed:p1", f1.get(5, TimeUnit.SECONDS));
            assertTrue(f2.get(5, TimeUnit.SECONDS));
        }

        assertEquals(2, maxObserved.get());
        assertEquals(0, bulkhead.activeCount());
        assertEquals(2, bulkhead.availablePermits());
        assertEquals(0.0, registry.get(BulkheadPasswordHasher.METRIC_ACTIVE).gauge().value());
    }

    @Test
    void releasesPermitWhenDelegateThrowsException() {
        PasswordHasher failingDelegate = new PasswordHasher() {
            @Override public String hash(String rawPassword) {
                throw new IllegalArgumentException("too long");
            }
            @Override public boolean matches(String rawPassword, String storedHash) {
                throw new IllegalStateException("corrupt hash");
            }
        };

        var bulkhead = new BulkheadPasswordHasher(failingDelegate, 1);
        assertThrows(IllegalArgumentException.class, () -> bulkhead.hash("bad"));
        assertEquals(0, bulkhead.activeCount());
        assertEquals(1, bulkhead.availablePermits());

        assertThrows(IllegalStateException.class, () -> bulkhead.matches("bad", "hash"));
        assertEquals(0, bulkhead.activeCount());
        assertEquals(1, bulkhead.availablePermits());
    }
}
