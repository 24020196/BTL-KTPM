package org.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import org.example.common.BusinessException;
import org.example.common.GlobalErrors;
import org.example.controller.OrderController;
import org.example.dto.response.OrderDto;
import org.example.entity.OrderStatus;
import org.example.entity.OrderType;
import org.example.platform.resilience.RetryPolicyProperties;
import org.example.platform.resilience.TransientRetryExecutor;
import org.example.platform.security.AuthenticationCapacityExceeded;
import org.example.service.OrderService;
import org.example.shared.api.AuthenticatedUser;
import org.example.shared.api.ErrorCodes;
import org.example.shared.api.Role;
import org.example.shared.api.ServiceUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.MethodParameter;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RetryPolicyTest {

    @Test
    void succeedsOnFirstAttemptWithoutRecordingRetries() {
        RetryPolicyProperties props = defaultProps();
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        List<Long> sleeps = new ArrayList<>();
        TransientRetryExecutor executor = new TransientRetryExecutor(
                props,
                Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC),
                metrics,
                sleeps::add,
                bound -> bound - 1);

        String result = executor.execute("order.create", () -> "ok");

        assertEquals("ok", result);
        assertTrue(sleeps.isEmpty());
        assertEquals(0.0d, count(metrics, "byteme.retry.attempts", "order.create"));
        assertEquals(0.0d, count(metrics, "byteme.retry.succeeded", "order.create"));
        assertEquals(0.0d, count(metrics, "byteme.retry.exhausted", "order.create"));
    }

    @Test
    void retriesTransientLockFailuresWithExponentialBackoffAndFullJitterThenSucceeds() {
        RetryPolicyProperties jitterProps = defaultProps();
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        List<Long> jitterSleeps = new ArrayList<>();
        TransientRetryExecutor jitterExecutor = new TransientRetryExecutor(
                jitterProps,
                Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC),
                metrics,
                jitterSleeps::add,
                bound -> bound - 1);

        AtomicInteger attempts = new AtomicInteger();
        String result = jitterExecutor.execute("order.create", () -> {
            int n = attempts.incrementAndGet();
            if (n == 1) throw new CannotAcquireLockException("Deadlock");
            if (n == 2) throw new PessimisticLockingFailureException("Lock wait timeout");
            return "created";
        });

        assertEquals("created", result);
        assertEquals(3, attempts.get());
        assertEquals(List.of(50L, 100L), jitterSleeps);
        assertEquals(2.0d, count(metrics, "byteme.retry.attempts", "order.create"));
        assertEquals(1.0d, count(metrics, "byteme.retry.succeeded", "order.create"));
        assertEquals(0.0d, count(metrics, "byteme.retry.exhausted", "order.create"));

        // Verify deterministic backoff cap and zero-jitter behavior too.
        RetryPolicyProperties fixedProps = defaultProps();
        fixedProps.setJitterEnabled(false);
        fixedProps.setBaseDelayMs(200L);
        fixedProps.setMaxDelayMs(300L);
        List<Long> fixedSleeps = new ArrayList<>();
        TransientRetryExecutor fixedExecutor = new TransientRetryExecutor(
                fixedProps,
                Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC),
                null,
                fixedSleeps::add,
                bound -> {
                    fail("RandomBound must not be used when jitter is disabled");
                    return 0L;
                });
        AtomicInteger fixedAttempts = new AtomicInteger();
        assertThrows(QueryTimeoutException.class, () -> fixedExecutor.execute("cart.add", () -> {
            fixedAttempts.incrementAndGet();
            throw new QueryTimeoutException("timeout");
        }));
        assertEquals(3, fixedAttempts.get());
        assertEquals(List.of(200L, 300L), fixedSleeps);
    }

    @Test
    void cancelsImmediatelyOn4xxBusinessAndDataIntegrityErrors() {
        RetryPolicyProperties props = defaultProps();
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        List<Long> sleeps = new ArrayList<>();
        TransientRetryExecutor executor = new TransientRetryExecutor(
                props,
                Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC),
                metrics,
                sleeps::add,
                bound -> bound - 1);

        List<RuntimeException> nonRetryable = List.of(
                BusinessException.invalid("EMPTY_CART", "empty"),
                BusinessException.forbidden("FORBIDDEN", "forbidden"),
                BusinessException.notFound("ORDER_NOT_FOUND", "missing"),
                BusinessException.conflict(ErrorCodes.INSUFFICIENT_STOCK, "no stock"),
                BusinessException.conflict(ErrorCodes.FOOD_UNAVAILABLE, "inactive"),
                new OptimisticLockingFailureException("optimistic lock removed"),
                new RuntimeException("outer", new OptimisticLockException("optimistic lock removed")),
                new DataIntegrityViolationException("duplicate"),
                new ServiceUnavailableException(ErrorCodes.AUTH_BUSY, 2, "busy"),
                new AuthenticationCapacityExceeded());

        for (RuntimeException error : nonRetryable) {
            AtomicInteger calls = new AtomicInteger();
            RuntimeException thrown = assertThrows(RuntimeException.class, () -> executor.execute("op", () -> {
                calls.incrementAndGet();
                throw error;
            }));
            assertSame(error, thrown);
            assertEquals(1, calls.get(), "Non-retryable error must cancel immediately: " + error.getClass());
        }
        assertTrue(sleeps.isEmpty());
        assertEquals(0.0d, count(metrics, "byteme.retry.attempts", "op"));
    }

    @Test
    void exhaustsAfterMaxAttemptsAndRecordsExhaustedMetric() {
        RetryPolicyProperties props = defaultProps();
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        List<Long> sleeps = new ArrayList<>();
        TransientRetryExecutor executor = new TransientRetryExecutor(
                props,
                Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC),
                metrics,
                sleeps::add,
                bound -> bound - 1);

        AtomicInteger calls = new AtomicInteger();
        assertThrows(PessimisticLockingFailureException.class, () -> executor.execute("order.cancel", () -> {
            calls.incrementAndGet();
            throw new PessimisticLockingFailureException("lock wait timeout");
        }));

        assertEquals(3, calls.get());
        assertEquals(2, sleeps.size());
        assertEquals(2.0d, count(metrics, "byteme.retry.attempts", "order.cancel"));
        assertEquals(1.0d, count(metrics, "byteme.retry.exhausted", "order.cancel"));
        assertEquals(0.0d, count(metrics, "byteme.retry.succeeded", "order.cancel"));

        // Verify wrapped JPA pessimistic lock and query timeout exceptions are also treated as transient.
        AtomicInteger wrappedCalls = new AtomicInteger();
        assertThrows(RuntimeException.class, () -> executor.execute("jpa.wrap", () -> {
            int n = wrappedCalls.incrementAndGet();
            if (n == 1) throw new RuntimeException("outer", new PessimisticLockException("lock"));
            if (n == 2) throw new RuntimeException("outer", new LockTimeoutException("timeout"));
            throw new RuntimeException("outer", new QueryTimeoutException("query timeout"));
        }));
        assertEquals(3, wrappedCalls.get());

        AtomicInteger jpaQueryTimeoutCalls = new AtomicInteger();
        assertThrows(jakarta.persistence.QueryTimeoutException.class, () -> executor.execute("jpa.qt", () -> {
            jpaQueryTimeoutCalls.incrementAndGet();
            throw new jakarta.persistence.QueryTimeoutException("jpa query timeout");
        }));
        assertEquals(3, jpaQueryTimeoutCalls.get());
    }

    @Test
    void enforcesSlidingWindowRetryBudgetAndRecoversAfterWindowExpires() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-06T10:00:00Z"));
        RetryPolicyProperties props = new RetryPolicyProperties();
        props.setMaxAttempts(3);
        props.setBaseDelayMs(0L);
        props.setMaxDelayMs(0L);
        props.setJitterEnabled(false);
        props.setBudgetWindowMs(10_000L);
        props.setMinRetriesPerWindow(2);
        props.setRetryBudgetRatio(0.20d);

        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        TransientRetryExecutor executor = new TransientRetryExecutor(props, clock, metrics, ms -> {}, bound -> 0L);

        // First failing call consumes the 2 retries allowed in the 10s window (minRetriesPerWindow = 2).
        AtomicInteger call1 = new AtomicInteger();
        assertThrows(CannotAcquireLockException.class, () -> executor.execute("order.create", () -> {
            call1.incrementAndGet();
            throw new CannotAcquireLockException("deadlock");
        }));
        assertEquals(3, call1.get());

        // Second call in the same window must be stopped by retry budget on its first retry attempt.
        AtomicInteger call2 = new AtomicInteger();
        assertThrows(CannotAcquireLockException.class, () -> executor.execute("order.create", () -> {
            call2.incrementAndGet();
            throw new CannotAcquireLockException("deadlock");
        }));
        assertEquals(1, call2.get());
        assertEquals(1.0d, count(metrics, "byteme.retry.budget_rejected", "order.create"));

        // Advancing past the 10s sliding window clears old retries so recovery succeeds.
        clock.advance(Duration.ofSeconds(11));
        AtomicInteger call3 = new AtomicInteger();
        String recovered = executor.execute("order.create", () -> {
            if (call3.incrementAndGet() == 1) throw new CannotAcquireLockException("transient");
            return "recovered";
        });
        assertEquals("recovered", recovered);
        assertEquals(2, call3.get());
    }

    @Test
    void preventsNestedRetriesInsideActiveTransactionAndNestedExecutorCalls() {
        RetryPolicyProperties props = defaultProps();
        props.setBaseDelayMs(0L);
        props.setMaxDelayMs(0L);
        TransientRetryExecutor executor = new TransientRetryExecutor(
                props,
                Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC),
                new SimpleMeterRegistry(),
                ms -> {},
                bound -> 0L);

        // 1. Inside an active @Transactional boundary: never retry.
        AtomicInteger txCalls = new AtomicInteger();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThrows(CannotAcquireLockException.class, () -> executor.execute("tx.inner", () -> {
                txCalls.incrementAndGet();
                throw new CannotAcquireLockException("deadlock");
            }));
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
        assertEquals(1, txCalls.get());

        // 2. Nested TransientRetryExecutor calls: outer runs 3 attempts, inner executes 1 time each (total 3, never 9).
        AtomicInteger totalInnerCalls = new AtomicInteger();
        assertThrows(CannotAcquireLockException.class, () -> executor.execute("outer", () ->
                executor.execute("inner", () -> {
                    totalInnerCalls.incrementAndGet();
                    throw new CannotAcquireLockException("deadlock");
                })));
        assertEquals(3, totalInnerCalls.get());
    }

    @Test
    void orderControllerRetriesTransientLockOutsideTransactionAndMapsExhaustedTo409() throws Exception {
        OrderService orderService = mock(OrderService.class);
        RetryPolicyProperties props = defaultProps();
        props.setBaseDelayMs(0L);
        props.setMaxDelayMs(0L);
        TransientRetryExecutor executor = new TransientRetryExecutor(
                props,
                Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC),
                new SimpleMeterRegistry(),
                ms -> {},
                bound -> 0L);

        OrderController controller = new OrderController(orderService, singleProvider(executor));
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalErrors())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .setCustomArgumentResolvers(new AuthenticatedCustomerResolver(4L))
                .build();

        OrderDto created = OrderDto.fromEntity(OrderServiceTest.order(OrderType.DINE_IN, OrderStatus.PENDING));
        when(orderService.create(eq(4L), any()))
                .thenThrow(new CannotAcquireLockException("Deadlock on attempt 1"))
                .thenReturn(created);

        String body = "{\"orderType\":\"DINE_IN\",\"tableNumber\":\"B05\",\"paymentMethod\":\"CASH\"}";
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1001));
        verify(orderService, times(2)).create(eq(4L), any());

        reset(orderService);
        when(orderService.create(eq(4L), any()))
                .thenThrow(new PessimisticLockingFailureException("always conflicting"));
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ErrorCodes.CONCURRENT_UPDATE));
        verify(orderService, times(3)).create(eq(4L), any());

        reset(orderService);
        when(orderService.create(eq(4L), any()))
                .thenThrow(BusinessException.conflict(ErrorCodes.INSUFFICIENT_STOCK, "Hết hàng"));
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ErrorCodes.INSUFFICIENT_STOCK));
        verify(orderService, times(1)).create(eq(4L), any());
    }

    @Test
    void orderControllerMapsExhaustedDeadlockTimeoutAndTransientErrorsByRootCause() throws Exception {
        OrderService orderService = mock(OrderService.class);
        RetryPolicyProperties props = defaultProps();
        props.setBaseDelayMs(0L);
        props.setMaxDelayMs(0L);
        TransientRetryExecutor executor = new TransientRetryExecutor(
                props,
                Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC),
                new SimpleMeterRegistry(),
                ms -> {},
                bound -> 0L);

        OrderController controller = new OrderController(orderService, singleProvider(executor));
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalErrors())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .setCustomArgumentResolvers(new AuthenticatedCustomerResolver(4L))
                .build();

        String body = "{\"orderType\":\"DINE_IN\",\"tableNumber\":\"B05\",\"paymentMethod\":\"CASH\"}";

        when(orderService.create(eq(4L), any()))
                .thenThrow(new DeadlockLoserDataAccessException("deadlock", null));
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(header().doesNotExist("Retry-After"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.code").value(ErrorCodes.DB_DEADLOCK));
        verify(orderService, times(3)).create(eq(4L), any());

        reset(orderService);
        when(orderService.create(eq(4L), any()))
                .thenThrow(new QueryTimeoutException("statement timeout"));
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.code").value(ErrorCodes.DB_QUERY_TIMEOUT));
        verify(orderService, times(3)).create(eq(4L), any());

        reset(orderService);
        when(orderService.create(eq(4L), any()))
                .thenThrow(new TransientDataAccessResourceException("transient failure"));
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.code").value(ErrorCodes.DB_TRANSIENT_FAILURE));
        verify(orderService, times(3)).create(eq(4L), any());
    }

    @Test
    void gatekeeperConfigDisablesEdgeRetriesSoOnlyBackendDbRetries() throws Exception {
        String yaml = Files.readString(Path.of("gatekeeper/src/main/resources/application.yml"));

        assertFalse(yaml.contains("name: Retry"), "Gatekeeper must NOT configure Retry filter");
        assertFalse(yaml.contains("retries:"), "Gatekeeper must NOT configure edge retries");
        assertFalse(yaml.contains("Header=Idempotency-Key"), "Gatekeeper must NOT match Idempotency-Key");
        assertFalse(yaml.contains("BAD_GATEWAY"), "Gatekeeper must NOT retry 502");
        assertFalse(yaml.contains("GATEWAY_TIMEOUT"), "Gatekeeper must NOT retry 504");
        assertFalse(yaml.contains("TOO_MANY_REQUESTS"), "Gatekeeper must NOT retry 429");
        assertFalse(yaml.contains("SERVICE_UNAVAILABLE"), "Gatekeeper must NOT retry 503");
        assertFalse(yaml.contains("CONFLICT"), "Gatekeeper must NOT retry 409");
    }

    private static RetryPolicyProperties defaultProps() {
        RetryPolicyProperties props = new RetryPolicyProperties();
        props.setMaxAttempts(3);
        props.setBaseDelayMs(50L);
        props.setMaxDelayMs(500L);
        props.setRetryBudgetRatio(0.20d);
        props.setJitterEnabled(true);
        props.setBudgetWindowMs(10_000L);
        props.setMinRetriesPerWindow(10);
        return props;
    }

    private static double count(SimpleMeterRegistry metrics, String name, String operation) {
        var counter = metrics.find(name).tag("operation", operation).counter();
        return counter != null ? counter.count() : 0.0d;
    }

    private static <T> ObjectProvider<T> singleProvider(T instance) {
        return new ObjectProvider<>() {
            @Override
            public T getObject() {
                return instance;
            }

            @Override
            public T getObject(Object... args) {
                return instance;
            }

            @Override
            public T getIfAvailable() {
                return instance;
            }

            @Override
            public T getIfUnique() {
                return instance;
            }

            @Override
            public Iterator<T> iterator() {
                return List.of(instance).iterator();
            }

            @Override
            public Stream<T> stream() {
                return Stream.of(instance);
            }
        };
    }

    private static final class AuthenticatedCustomerResolver implements HandlerMethodArgumentResolver {
        private final long userId;

        private AuthenticatedCustomerResolver(long userId) {
            this.userId = userId;
        }

        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return AuthenticatedUser.class.isAssignableFrom(parameter.getParameterType());
        }

        @Override
        public Object resolveArgument(
                MethodParameter parameter,
                ModelAndViewContainer mavContainer,
                NativeWebRequest webRequest,
                WebDataBinderFactory binderFactory) {
            return new AuthenticatedUser(Long.toString(userId), Role.CUSTOMER);
        }
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> current;

        private MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advance(Duration duration) {
            current.updateAndGet(t -> t.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
