package org.example;

import org.example.common.BusinessException;
import org.example.dto.AddToCartRequest;
import org.example.dto.FoodRequest;
import org.example.dto.OrderDto;
import org.example.dto.OrderItemDto;
import org.example.entity.OrderStatus;
import org.example.entity.OrderType;
import org.example.platform.resilience.TransientRetryExecutor;
import org.example.service.CartService;
import org.example.service.FoodService;
import org.example.service.OrderService;
import org.example.shared.api.ErrorCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.example.OrderServiceTest.CUSTOMER;
import static org.example.OrderServiceTest.EMPLOYEE;
import static org.example.OrderServiceTest.dineIn;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class OrderConcurrencyTest {
    private static final String BCRYPT_HASH = "$2b$10$G62Lilvg88zuj9uaBhyVS.6353AW89LP/D3PEnYridbRObApk.MfW";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("order_concurrency")
            .withInitScript("db/schema.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
        properties.add("spring.datasource.hikari.maximum-pool-size", () -> "20");
        TestAuthKeys.register(properties);
    }

    @Autowired JdbcTemplate db;
    @Autowired OrderService orderService;
    @Autowired CartService cartService;
    @Autowired FoodService foodService;
    @Autowired TransientRetryExecutor retryExecutor;

    @BeforeEach
    void seed() {
        for (String table : List.of(
                "idempotency_keys", "order_items", "orders", "cart_items", "carts", "foods", "categories", "users")) {
            db.update("DELETE FROM " + table);
        }
        new ResourceDatabasePopulator(new ClassPathResource("db/seed.sql"))
                .execute(Objects.requireNonNull(db.getDataSource()));
    }

    @Test
    void scenario01_manyCustomersBuyLastStockItem() throws Exception {
        List<Long> customerIds = new ArrayList<>(List.of(4L, 5L, 6L));
        for (long extraId = 101L; extraId <= 107L; extraId++) {
            insertCustomer(extraId);
            customerIds.add(extraId);
        }
        db.update("DELETE FROM cart_items");
        for (Long customerId : customerIds) {
            cartService.addToCart(customerId, new AddToCartRequest(1L, 1));
        }
        db.update("UPDATE foods SET stock_quantity = 1 WHERE id = 1");
        int ordersBefore = countOrders();

        List<Outcome<OrderDto>> outcomes = runConcurrently(customerIds.stream()
                .map(id -> (Callable<OrderDto>) () ->
                        retryExecutor.execute("order.create", () -> orderService.create(id, dineIn())))
                .toList());

        long successes = outcomes.stream().filter(Outcome::isSuccess).count();
        long insufficient = outcomes.stream()
                .filter(o -> o.hasBusinessCode(ErrorCodes.INSUFFICIENT_STOCK))
                .count();

        assertEquals(1, successes, "Only one customer may buy the final unit in stock");
        assertEquals(customerIds.size() - 1, insufficient);
        assertUnexpectedFailuresZero(outcomes);
        assertEquals(0, stock(1));
        assertEquals(ordersBefore + 1, countOrders());
        assertEquals(1, sumOrderedQtySince(1008L, 1L));
    }

    @Test
    void scenario02_reverseFoodOrderCheckoutsAvoidDeadlock() throws Exception {
        List<Long> customerIds = List.of(4L, 5L, 6L, 101L, 102L, 103L);
        insertCustomer(101L);
        insertCustomer(102L);
        insertCustomer(103L);
        db.update("DELETE FROM cart_items");

        for (int i = 0; i < customerIds.size(); i++) {
            long uid = customerIds.get(i);
            if (i % 2 == 0) {
                cartService.addToCart(uid, new AddToCartRequest(1L, 2));
                cartService.addToCart(uid, new AddToCartRequest(2L, 1));
            } else {
                cartService.addToCart(uid, new AddToCartRequest(2L, 1));
                cartService.addToCart(uid, new AddToCartRequest(1L, 2));
            }
        }
        db.update("UPDATE foods SET stock_quantity = 100 WHERE id IN (1, 2)");
        int ordersBefore = countOrders();

        List<Outcome<OrderDto>> outcomes = runConcurrently(customerIds.stream()
                .map(id -> (Callable<OrderDto>) () ->
                        retryExecutor.execute("order.create", () -> orderService.create(id, dineIn())))
                .toList());

        assertUnexpectedFailuresZero(outcomes);
        List<OrderDto> created = outcomes.stream().filter(Outcome::isSuccess).map(Outcome::value).toList();
        assertEquals(customerIds.size(), created.size());
        for (OrderDto order : created) {
            assertEquals(List.of(1L, 2L), order.items().stream().map(OrderItemDto::foodId).toList());
        }
        assertEquals(ordersBefore + customerIds.size(), countOrders());
        assertEquals(100 - sumOrderedQtySince(1008L, 1L), stock(1));
        assertEquals(100 - sumOrderedQtySince(1008L, 2L), stock(2));
    }

    @Test
    void scenario03_concurrentCheckoutsSameCartWithSameAndDifferentKeys() throws Exception {
        // 3A: Same customer, same cart, SAME Idempotency-Key -> exactly 1 order, replayed to all callers.
        int stock1Before = stock(1);
        int stock2Before = stock(2);
        int stock14Before = stock(14);
        int ordersBefore = countOrders();

        List<Callable<OrderDto>> sameKeyTasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            sameKeyTasks.add(() -> retryExecutor.execute("order.create",
                    () -> orderService.create(CUSTOMER, dineIn(), "idem-concurrent-3a")));
        }
        List<Outcome<OrderDto>> sameKeyOutcomes = runConcurrently(sameKeyTasks);

        assertUnexpectedFailuresZero(sameKeyOutcomes);
        List<OrderDto> replayedOrders = sameKeyOutcomes.stream()
                .filter(Outcome::isSuccess)
                .map(Outcome::value)
                .toList();
        assertEquals(4, replayedOrders.size());
        assertEquals(1, replayedOrders.stream().map(OrderDto::id).distinct().count());
        assertEquals(ordersBefore + 1, countOrders());
        assertEquals(stock1Before - 2, stock(1));
        assertEquals(stock2Before - 1, stock(2));
        assertEquals(stock14Before - 2, stock(14));

        // 3B: Same customer (user 5), same cart, DIFFERENT Idempotency-Keys -> exactly 1 order, 3 EMPTY_CART.
        int stock7Before = stock(7);
        int stock10Before = stock(10);
        int stock11Before = stock(11);
        List<Callable<OrderDto>> diffKeyTasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            final String key = "idem-diff-3b-" + i;
            diffKeyTasks.add(() -> retryExecutor.execute("order.create",
                    () -> orderService.create(5L, dineIn(), key)));
        }
        List<Outcome<OrderDto>> diffKeyOutcomes = runConcurrently(diffKeyTasks);

        assertUnexpectedFailuresZero(diffKeyOutcomes);
        assertEquals(1, diffKeyOutcomes.stream().filter(Outcome::isSuccess).count());
        assertEquals(3, diffKeyOutcomes.stream().filter(o -> o.hasBusinessCode("EMPTY_CART")).count());
        assertEquals(ordersBefore + 2, countOrders());
        assertEquals(stock7Before - 1, stock(7));
        assertEquals(stock11Before - 2, stock(11));
        assertEquals(stock10Before - 1, stock(10));
    }

    @Test
    void scenario04_concurrentCancelSameOrderRestoresStockOnce() throws Exception {
        // Order 1001 in seed.sql is PENDING with food 1 (qty 2) and food 5 (qty 2).
        int stock1Before = stock(1);
        int stock5Before = stock(5);

        List<Callable<OrderDto>> cancelTasks = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            cancelTasks.add(() -> retryExecutor.execute("order.cancel",
                    () -> orderService.cancel(CUSTOMER, 1001L)));
            cancelTasks.add(() -> retryExecutor.execute("order.updateStatus",
                    () -> orderService.updateStatus(EMPLOYEE, 1001L, OrderStatus.CANCELLED)));
        }

        List<Outcome<OrderDto>> outcomes = runConcurrently(cancelTasks);
        assertUnexpectedFailuresZero(outcomes);
        assertEquals(1, outcomes.stream().filter(Outcome::isSuccess).count());
        assertEquals(5, outcomes.stream().filter(o -> o.hasBusinessCode("INVALID_ORDER_TRANSITION")).count());
        assertEquals("CANCELLED", db.queryForObject("SELECT status FROM orders WHERE id = 1001", String.class));
        assertEquals(stock1Before + 2, stock(1));
        assertEquals(stock5Before + 2, stock(5));
    }

    @Test
    void scenario05_concurrentCancelAndConfirmSamePendingOrder() throws Exception {
        for (int round = 0; round < 4; round++) {
            db.update("DELETE FROM cart_items WHERE cart_id = 1");
            cartService.addToCart(CUSTOMER, new AddToCartRequest(1L, 1));
            int stockBeforeCheckout = stock(1);
            OrderDto pending = orderService.create(CUSTOMER, dineIn());
            assertEquals(stockBeforeCheckout - 1, stock(1));

            List<Outcome<OrderDto>> outcomes = runConcurrently(List.of(
                    () -> retryExecutor.execute("order.cancel", () -> orderService.cancel(CUSTOMER, pending.id())),
                    () -> retryExecutor.execute("order.confirm", () -> orderService.confirm(EMPLOYEE, pending.id()))));

            Outcome<OrderDto> cancelOutcome = outcomes.get(0);
            Outcome<OrderDto> confirmOutcome = outcomes.get(1);
            assertUnexpectedFailuresZero(outcomes);
            assertTrue(cancelOutcome.isSuccess() ^ confirmOutcome.isSuccess(),
                    "Exactly one of cancel or confirm must win");

            if (cancelOutcome.isSuccess()) {
                assertTrue(confirmOutcome.hasBusinessCode("INVALID_ORDER_TRANSITION"));
                assertEquals(OrderStatus.CANCELLED, cancelOutcome.value().status());
                assertEquals(stockBeforeCheckout, stock(1));
            } else {
                assertTrue(cancelOutcome.hasBusinessCode("INVALID_ORDER_TRANSITION"));
                assertEquals(OrderStatus.CONFIRMED, confirmOutcome.value().status());
                assertEquals(stockBeforeCheckout - 1, stock(1));

                // Employee can still cancel after CONFIRMED and restore stock exactly once.
                OrderDto laterCancelled = orderService.updateStatus(EMPLOYEE, pending.id(), OrderStatus.CANCELLED);
                assertEquals(OrderStatus.CANCELLED, laterCancelled.status());
                assertEquals(stockBeforeCheckout, stock(1));
            }
        }
    }

    @Test
    void scenario06_concurrentAdminUpdateFoodAndCheckout() throws Exception {
        for (int round = 0; round < 3; round++) {
            db.update("UPDATE foods SET name = 'Phở bò tái', price = 65000.00, stock_quantity = 50, status = 'ACTIVE' WHERE id = 1");
            db.update("DELETE FROM cart_items WHERE cart_id = 1");
            cartService.addToCart(CUSTOMER, new AddToCartRequest(1L, 2));

            FoodRequest priceOnlyUpdate = new FoodRequest(
                    1L, "Phở bò tái", "Cập nhật giá không đụng tồn kho",
                    new BigDecimal("75000.00"), null, null, "ACTIVE");

            List<Outcome<Object>> outcomes = runConcurrently(List.of(
                    () -> retryExecutor.execute("food.update", () -> foodService.updateFood(1L, priceOnlyUpdate)),
                    () -> retryExecutor.execute("order.create", () -> orderService.create(CUSTOMER, dineIn()))));

            assertUnexpectedFailuresZero(outcomes);
            assertTrue(outcomes.get(0).isSuccess());
            assertTrue(outcomes.get(1).isSuccess());

            assertEquals(48, stock(1), "Admin metadata/price update must never lose checkout stock deduction");
            OrderDto created = (OrderDto) outcomes.get(1).value();
            BigDecimal snapshotPrice = created.items().getFirst().unitPrice();
            assertTrue(snapshotPrice.compareTo(new BigDecimal("65000.00")) == 0
                    || snapshotPrice.compareTo(new BigDecimal("75000.00")) == 0);
        }

        // Also race admin soft-delete (status = INACTIVE) vs checkout.
        db.update("UPDATE foods SET name = 'Phở bò tái', price = 65000.00, stock_quantity = 50, status = 'ACTIVE' WHERE id = 1");
        db.update("DELETE FROM cart_items WHERE cart_id = 1");
        cartService.addToCart(CUSTOMER, new AddToCartRequest(1L, 2));

        List<Outcome<Object>> deactivateOutcomes = runConcurrently(List.of(
                () -> retryExecutor.execute("food.delete", () -> {
                    foodService.deleteFood(1L);
                    return "DELETED";
                }),
                () -> retryExecutor.execute("order.create", () -> orderService.create(CUSTOMER, dineIn()))));

        assertUnexpectedFailuresZero(deactivateOutcomes);
        assertTrue(deactivateOutcomes.get(0).isSuccess());
        Outcome<Object> checkoutOutcome = deactivateOutcomes.get(1);
        if (checkoutOutcome.isSuccess()) {
            assertEquals(48, stock(1));
        } else {
            assertTrue(checkoutOutcome.hasBusinessCode(ErrorCodes.FOOD_UNAVAILABLE));
            assertEquals(50, stock(1));
        }
    }

    @Test
    void scenario07_concurrentCartMutationAndCheckout() throws Exception {
        for (int round = 0; round < 3; round++) {
            db.update("UPDATE foods SET stock_quantity = 40 WHERE id IN (1, 2)");
            db.update("DELETE FROM cart_items WHERE cart_id = 1");
            cartService.addToCart(CUSTOMER, new AddToCartRequest(1L, 1));
            int stock1Before = stock(1);
            int stock2Before = stock(2);

            List<Outcome<Object>> outcomes = runConcurrently(List.of(
                    () -> retryExecutor.execute("cart.add",
                            () -> cartService.addToCart(CUSTOMER, new AddToCartRequest(2L, 3))),
                    () -> retryExecutor.execute("order.create",
                            () -> orderService.create(CUSTOMER, dineIn()))));

            assertUnexpectedFailuresZero(outcomes);
            assertTrue(outcomes.get(0).isSuccess());
            assertTrue(outcomes.get(1).isSuccess());

            OrderDto order = (OrderDto) outcomes.get(1).value();
            int qtyFood1InOrder = order.items().stream()
                    .filter(i -> i.foodId().equals(1L)).mapToInt(OrderItemDto::quantity).sum();
            int qtyFood2InOrder = order.items().stream()
                    .filter(i -> i.foodId().equals(2L)).mapToInt(OrderItemDto::quantity).sum();
            int qtyFood2InCart = cartService.getCart(CUSTOMER).items().stream()
                    .filter(i -> i.food().id().equals(2L)).mapToInt(i -> i.quantity()).sum();

            assertEquals(1, qtyFood1InOrder);
            assertEquals(stock1Before - 1, stock(1));
            assertEquals(3, qtyFood2InOrder + qtyFood2InCart,
                    "Concurrent cart add must either enter the order or stay in cart without silent loss");
            assertTrue(qtyFood2InOrder == 0 || qtyFood2InOrder == 3);
            assertEquals(stock2Before - qtyFood2InOrder, stock(2));
        }
    }

    @Test
    void scenario08_secondFoodFailureRollsBackFirstReservationUnderConcurrency() throws Exception {
        List<Long> customers = List.of(4L, 5L, 6L);
        db.update("DELETE FROM cart_items");
        for (Long uid : customers) {
            cartService.addToCart(uid, new AddToCartRequest(1L, 4));
            cartService.addToCart(uid, new AddToCartRequest(2L, 1));
        }
        db.update("UPDATE foods SET stock_quantity = 20 WHERE id = 1");
        db.update("UPDATE foods SET stock_quantity = 1 WHERE id = 2");
        int ordersBefore = countOrders();

        List<Outcome<OrderDto>> outcomes = runConcurrently(customers.stream()
                .map(uid -> (Callable<OrderDto>) () ->
                        retryExecutor.execute("order.create", () -> orderService.create(uid, dineIn())))
                .toList());

        assertUnexpectedFailuresZero(outcomes);
        assertEquals(1, outcomes.stream().filter(Outcome::isSuccess).count());
        assertEquals(2, outcomes.stream().filter(o -> o.hasBusinessCode(ErrorCodes.INSUFFICIENT_STOCK)).count());
        assertEquals(16, stock(1), "Failed checkouts on food 2 must roll back reservations of food 1");
        assertEquals(0, stock(2));
        assertEquals(ordersBefore + 1, countOrders());

        // Count remaining carts with untouched 2 items.
        long untouchedCarts = customers.stream()
                .filter(uid -> cartService.getCart(uid).items().size() == 2)
                .count();
        assertEquals(2, untouchedCarts);
    }

    @Test
    void scenario09_timeoutAfterCommitReplaysOrderWithoutDuplicateStockDeduction() throws Exception {
        int stock1Before = stock(1);
        int stock2Before = stock(2);
        int stock14Before = stock(14);
        int ordersBefore = countOrders();

        OrderDto committed = orderService.create(CUSTOMER, dineIn(), "idem-timeout-9");
        // Client timed out reading response and sends sequential + concurrent retries with the same key.
        OrderDto sequentialRetry = retryExecutor.execute("order.create",
                () -> orderService.create(CUSTOMER, dineIn(), "idem-timeout-9"));

        List<Callable<OrderDto>> retryWave = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            retryWave.add(() -> retryExecutor.execute("order.create",
                    () -> orderService.create(CUSTOMER, dineIn(), "idem-timeout-9")));
        }
        List<Outcome<OrderDto>> outcomes = runConcurrently(retryWave);

        assertUnexpectedFailuresZero(outcomes);
        assertEquals(committed.id(), sequentialRetry.id());
        assertEquals(0, committed.totalAmount().compareTo(sequentialRetry.totalAmount()));
        for (Outcome<OrderDto> outcome : outcomes) {
            assertTrue(outcome.isSuccess());
            assertEquals(committed.id(), outcome.value().id());
            assertEquals(0, committed.totalAmount().compareTo(outcome.value().totalAmount()));
            assertSameOrderItems(committed.items(), outcome.value().items());
        }
        assertSameOrderItems(committed.items(), sequentialRetry.items());
        assertEquals(ordersBefore + 1, countOrders());
        assertEquals(stock1Before - 2, stock(1));
        assertEquals(stock2Before - 1, stock(2));
        assertEquals(stock14Before - 2, stock(14));
    }

    @Test
    void scenario10_concurrentCartCreationForNewUserCreatesSingleCart() throws Exception {
        db.update("DELETE FROM carts WHERE user_id = 6");
        int stock5Before = stock(5);

        List<Callable<Object>> addTasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            addTasks.add(() -> retryExecutor.execute("cart.add",
                    () -> cartService.addToCart(6L, new AddToCartRequest(5L, 1))));
        }

        List<Outcome<Object>> outcomes = runConcurrently(addTasks);
        assertUnexpectedFailuresZero(outcomes);
        assertEquals(6, outcomes.stream().filter(Outcome::isSuccess).count());

        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM carts WHERE user_id = 6", Integer.class));
        assertEquals(6L, db.queryForObject("SELECT cart_revision FROM carts WHERE user_id = 6", Long.class));
        var cart = cartService.getCart(6L);
        assertEquals(1, cart.items().size());
        assertEquals(6, cart.items().getFirst().quantity());
        assertEquals(stock5Before, stock(5));
    }

    private void insertCustomer(long id) {
        db.update("""
                INSERT INTO users (id, full_name, email, phone, password_hash, role, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', '2026-09-02 00:00:00', '2026-09-02 00:00:00')
                """,
                id,
                "Khách Hàng " + id,
                "customer" + id + "@byteme.example",
                String.format("091%07d", id),
                BCRYPT_HASH);
    }

    private int stock(long foodId) {
        return Objects.requireNonNull(
                db.queryForObject("SELECT stock_quantity FROM foods WHERE id = ?", Integer.class, foodId));
    }

    private int countOrders() {
        return Objects.requireNonNull(db.queryForObject("SELECT COUNT(*) FROM orders", Integer.class));
    }

    private int sumOrderedQtySince(long minExclusiveOrderId, long foodId) {
        Integer total = db.queryForObject(
                "SELECT COALESCE(SUM(quantity), 0) FROM order_items WHERE order_id > ? AND food_id = ?",
                Integer.class, minExclusiveOrderId, foodId);
        return total != null ? total : 0;
    }

    private static void assertSameOrderItems(List<OrderItemDto> expected, List<OrderItemDto> actual) {
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            OrderItemDto e = expected.get(i);
            OrderItemDto a = actual.get(i);
            assertEquals(e.foodId(), a.foodId());
            assertEquals(e.foodName(), a.foodName());
            assertEquals(e.quantity(), a.quantity());
            assertEquals(0, e.unitPrice().compareTo(a.unitPrice()));
            assertEquals(0, e.lineTotal().compareTo(a.lineTotal()));
        }
    }

    private static <T> void assertUnexpectedFailuresZero(List<Outcome<T>> outcomes) {
        List<Throwable> unexpected = outcomes.stream()
                .filter(o -> o.error != null && !(o.error instanceof BusinessException))
                .map(o -> o.error)
                .toList();
        if (!unexpected.isEmpty()) {
            fail("Unexpected non-business failures under concurrency: " + unexpected, unexpected.getFirst());
        }
    }

    private static <T> List<Outcome<T>> runConcurrently(List<Callable<T>> tasks) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(tasks.size());
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<Outcome<T>>> futures = new ArrayList<>(tasks.size());
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    barrier.await(15, TimeUnit.SECONDS);
                    try {
                        return Outcome.success(task.call());
                    } catch (Throwable error) {
                        return Outcome.failure(error);
                    }
                }));
            }
            List<Outcome<T>> results = new ArrayList<>(futures.size());
            for (Future<Outcome<T>> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private record Outcome<T>(T value, Throwable error) {
        static <T> Outcome<T> success(T value) {
            return new Outcome<>(value, null);
        }

        static <T> Outcome<T> failure(Throwable error) {
            return new Outcome<>(null, error);
        }

        boolean isSuccess() {
            return error == null;
        }

        boolean hasBusinessCode(String code) {
            return error instanceof BusinessException be && code.equals(be.code());
        }
    }
}
