package org.example.platform.resilience;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;
import org.example.common.BusinessException;
import org.example.platform.security.AuthenticationCapacityExceeded;
import org.example.shared.api.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Azure Retry Pattern executor for transient DB lock conflicts outside @Transactional boundaries.
 * Enforces single-layer retry ownership (never retries inside an active transaction or nested executor),
 * Exponential Backoff with Full Jitter, and a sliding-window Retry Budget.
 */
@Component
public class TransientRetryExecutor {
    private static final Logger log = LoggerFactory.getLogger(TransientRetryExecutor.class);
    private static final int MAX_CAUSE_DEPTH = 10;
    private static final ThreadLocal<Boolean> RETRY_IN_PROGRESS = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public enum RetryLane {
        CUSTOMER("customer"),
        OPS("ops");

        private final String tag;

        RetryLane(String tag) {
            this.tag = tag;
        }

        public String tag() {
            return tag;
        }
    }

    private final RetryPolicyProperties properties;
    private final Clock clock;
    private final MeterRegistry meterRegistry;
    private final Sleeper sleeper;
    private final RandomBound randomBound;
    private final SlidingWindowRetryBudget customerBudget;
    private final SlidingWindowRetryBudget opsBudget;

    @FunctionalInterface
    public interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    @FunctionalInterface
    public interface RandomBound {
        long nextLong(long boundExclusive);
    }

    @Autowired
    public TransientRetryExecutor(
            RetryPolicyProperties properties,
            Clock clock,
            ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this(
                properties,
                clock,
                meterRegistryProvider != null ? meterRegistryProvider.getIfAvailable() : null,
                Thread::sleep,
                bound -> ThreadLocalRandom.current().nextLong(bound));
    }

    public TransientRetryExecutor(
            RetryPolicyProperties properties,
            Clock clock,
            MeterRegistry meterRegistry,
            Sleeper sleeper,
            RandomBound randomBound) {
        this.properties = properties;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
        this.sleeper = sleeper;
        this.randomBound = randomBound;
        this.customerBudget = new SlidingWindowRetryBudget(properties::getMinRetriesPerWindow);
        this.opsBudget = new SlidingWindowRetryBudget(properties::getOpsMinRetriesPerWindow);
    }

    public void executeVoid(String operation, Runnable action) {
        execute(operation, () -> {
            action.run();
            return null;
        });
    }

    public void executeOpsVoid(String operation, Runnable action) {
        executeOps(operation, () -> {
            action.run();
            return null;
        });
    }

    public <T> T execute(String operation, Supplier<T> action) {
        return executeInLane(RetryLane.CUSTOMER, operation, action);
    }

    public <T> T executeOps(String operation, Supplier<T> action) {
        return executeInLane(RetryLane.OPS, operation, action);
    }

    private <T> T executeInLane(RetryLane lane, String operation, Supplier<T> action) {
        String op = (operation == null || operation.isBlank()) ? "unknown" : operation;
        // Single-Layer Retry Ownership: never retry inside an active transaction or nested executor.
        if (TransactionSynchronizationManager.isActualTransactionActive()
                || Boolean.TRUE.equals(RETRY_IN_PROGRESS.get())) {
            log.debug("Skipping retry wrapper for operation '{}' to avoid nested retries.", op);
            return action.get();
        }

        RETRY_IN_PROGRESS.set(Boolean.TRUE);
        try {
            return runWithRetry(lane, op, action);
        } finally {
            RETRY_IN_PROGRESS.remove();
        }
    }

    private <T> T runWithRetry(RetryLane lane, String operation, Supplier<T> action) {
        int maxAttempts = Math.max(1, properties.getMaxAttempts());
        SlidingWindowRetryBudget activeBudget = lane == RetryLane.OPS ? opsBudget : customerBudget;
        activeBudget.recordCall(clock.millis());

        for (int attempt = 1; ; attempt++) {
            try {
                T result = action.get();
                if (attempt > 1) {
                    incrementMetric("byteme.retry.succeeded", operation, lane);
                }
                return result;
            } catch (RuntimeException ex) {
                if (!isTransient(ex)) {
                    throw ex;
                }
                if (attempt >= maxAttempts) {
                    incrementMetric("byteme.retry.exhausted", operation, lane);
                    log.error("Retry exhausted for operation '{}' (lane={}) after {} attempts: {}",
                            operation, lane.tag(), attempt, ex.getClass().getSimpleName());
                    throw ex;
                }
                if (!activeBudget.tryConsumeRetry(clock.millis())) {
                    incrementMetric("byteme.retry.budget_rejected", operation, lane);
                    log.error("Retry budget exceeded for operation '{}' (lane={}) on attempt {}: {}",
                            operation, lane.tag(), attempt, ex.getClass().getSimpleName());
                    throw ex;
                }

                long delayMs = computeDelayMs(attempt);
                incrementMetric("byteme.retry.attempts", operation, lane);
                log.warn("Transient failure for operation '{}' (lane={}) on attempt {}/{} ({}); retrying in {} ms",
                        operation, lane.tag(), attempt, maxAttempts, ex.getClass().getSimpleName(), delayMs);

                if (delayMs > 0L) {
                    try {
                        sleeper.sleep(delayMs);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw ex;
                    }
                }
            }
        }
    }

    long computeDelayMs(int retryNumber) {
        long base = Math.max(0L, properties.getBaseDelayMs());
        long cap = Math.max(base, properties.getMaxDelayMs());
        long exp = base * (1L << Math.min(Math.max(0, retryNumber - 1), 20));
        long bounded = Math.min(cap, Math.max(0L, exp));
        if (bounded == 0L) {
            return 0L;
        }
        return properties.isJitterEnabled() ? randomBound.nextLong(bounded + 1L) : bounded;
    }

    static boolean isTransient(Throwable throwable) {
        if (throwable == null) {
            return false;
        }
        if (isNonRetryable(throwable)) {
            return false;
        }
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = throwable;
        for (int depth = 0; current != null && depth < MAX_CAUSE_DEPTH && visited.add(current); depth++) {
            if (isNonRetryable(current)) {
                return false;
            }
            if (current instanceof ConcurrencyFailureException
                    || current instanceof QueryTimeoutException
                    || current instanceof TransientDataAccessResourceException
                    || current instanceof PessimisticLockException
                    || current instanceof LockTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean isNonRetryable(Throwable throwable) {
        return throwable instanceof BusinessException
                || throwable instanceof DataIntegrityViolationException
                || throwable instanceof ServiceUnavailableException
                || throwable instanceof AuthenticationCapacityExceeded
                || throwable instanceof IllegalArgumentException;
    }

    private void incrementMetric(String metricName, String operation, RetryLane lane) {
        if (meterRegistry != null) {
            Counter.builder(metricName)
                    .tag("operation", operation)
                    .tag("lane", lane.tag())
                    .register(meterRegistry)
                    .increment();
        }
    }

    private final class SlidingWindowRetryBudget {
        private final IntSupplier minRetriesSupplier;
        private final ArrayDeque<Long> callTimestamps = new ArrayDeque<>();
        private final ArrayDeque<Long> retryTimestamps = new ArrayDeque<>();

        private SlidingWindowRetryBudget(IntSupplier minRetriesSupplier) {
            this.minRetriesSupplier = minRetriesSupplier;
        }

        synchronized void recordCall(long nowMs) {
            prune(nowMs);
            callTimestamps.addLast(nowMs);
        }

        synchronized boolean tryConsumeRetry(long nowMs) {
            prune(nowMs);
            double ratio = Math.max(0.0d, properties.getRetryBudgetRatio());
            int minRetries = Math.max(0, minRetriesSupplier.getAsInt());
            long ratioLimit = (long) Math.floor(callTimestamps.size() * ratio);
            long allowed = Math.max(minRetries, ratioLimit);
            if (retryTimestamps.size() >= allowed) {
                return false;
            }
            retryTimestamps.addLast(nowMs);
            return true;
        }

        private void prune(long nowMs) {
            long windowMs = Math.max(1L, properties.getBudgetWindowMs());
            long cutoff = nowMs - windowMs;
            while (!callTimestamps.isEmpty() && callTimestamps.peekFirst() < cutoff) {
                callTimestamps.removeFirst();
            }
            while (!retryTimestamps.isEmpty() && retryTimestamps.peekFirst() < cutoff) {
                retryTimestamps.removeFirst();
            }
        }
    }
}
