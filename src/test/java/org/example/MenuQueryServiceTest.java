package org.example;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.common.BusinessException;
import org.example.dto.FoodDto;
import org.example.dto.MenuItemView;
import org.example.entity.Food;
import org.example.repository.CategoryRepository;
import org.example.repository.FoodRepository;
import org.example.service.MenuCachePort;
import org.example.service.MenuQueryService;
import org.junit.jupiter.api.Test;

class MenuQueryServiceTest {
    private final FoodRepository foods = mock(FoodRepository.class);
    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final FakeCache cache = new FakeCache();
    private final MenuQueryService service = new MenuQueryService(foods, categories, cache, 60, 10, 3);

    private static Food food(long id, String status) {
        return Food.builder().id(id).categoryId(1L).name("Phở").price(new BigDecimal("40000.00"))
                .stockQuantity(5).status(status).build();
    }

    private static FoodRepository.StockRow row(long id, int stock) {
        return new FoodRepository.StockRow() {
            public Long getId() { return id; }
            public Integer getStockQuantity() { return stock; }
        };
    }

    private static void assertNotFound(String code, org.junit.jupiter.api.function.Executable action) {
        var error = assertThrows(BusinessException.class, action);
        assertEquals(BusinessException.Type.NOT_FOUND, error.type());
        assertEquals(code, error.code());
    }

    @Test void readsKeepTheFoodDtoContract() {
        var food = food(1, "ACTIVE");
        when(foods.findAllActive()).thenReturn(List.of(food));
        when(foods.findById(1L)).thenReturn(Optional.of(food));

        assertEquals(List.of(FoodDto.fromEntity(food)), service.getActiveFoods(null));
        assertEquals(FoodDto.fromEntity(food), service.getFoodById(1L));
    }

    @Test void unknownCategoryMissingOrInactiveFoodIsNotFound() {
        when(foods.findById(8L)).thenReturn(Optional.of(food(8, "INACTIVE")));

        assertNotFound("CATEGORY_NOT_FOUND", () -> service.getActiveFoods(9L));
        assertNotFound("FOOD_NOT_FOUND", () -> service.getFoodById(9L));
        assertNotFound("FOOD_NOT_FOUND", () -> service.getFoodById(8L));
        assertTrue(cache.details.isEmpty());
        assertTrue(cache.lists.isEmpty());

        // Second lookup is served from versioned NOT_FOUND sentinel without touching DB.
        clearInvocations(foods, categories);
        assertNotFound("CATEGORY_NOT_FOUND", () -> service.getActiveFoods(9L));
        assertNotFound("FOOD_NOT_FOUND", () -> service.getFoodById(9L));
        assertNotFound("FOOD_NOT_FOUND", () -> service.getFoodById(8L));
        verifyNoInteractions(foods, categories);

        // Admin menu change increments meta:version and invalidates NOT_FOUND sentinels.
        cache.incrementMetaVersion();
        when(categories.existsById(9L)).thenReturn(true);
        when(foods.findActiveByCategory(9L)).thenReturn(List.of(food(90, "ACTIVE")));
        when(foods.findById(9L)).thenReturn(Optional.of(food(9, "ACTIVE")));
        assertEquals(1, service.getActiveFoods(9L).size());
        assertEquals(9L, service.getFoodById(9L).id());
    }

    @Test void singleFlightCoalescesConcurrentStockMetaAndNotFoundLoads() throws Exception {
        int workers = 12;

        // 1) Concurrent stock:all misses trigger only ONE findActiveStock() DB call.
        var menuFood = food(1, "ACTIVE");
        when(foods.findAllActive()).thenReturn(List.of(menuFood));
        service.getActiveFoods(null);
        cache.allStock = null;

        var stockEntered = new CountDownLatch(1);
        var stockRelease = new CountDownLatch(1);
        var stockCalls = new AtomicInteger();
        when(foods.findActiveStock()).thenAnswer(inv -> {
            stockCalls.incrementAndGet();
            stockEntered.countDown();
            assertTrue(stockRelease.await(5, TimeUnit.SECONDS));
            return List.of(row(1, 11));
        });

        try (var pool = Executors.newFixedThreadPool(workers)) {
            var barrier = new CyclicBarrier(workers);
            List<Future<List<FoodDto>>> futures = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return service.getActiveFoods(null);
                }));
            }
            assertTrue(stockEntered.await(5, TimeUnit.SECONDS));
            Thread.sleep(40L);
            stockRelease.countDown();
            for (var f : futures) {
                assertEquals(11, f.get(5, TimeUnit.SECONDS).get(0).stockQuantity());
            }
        }
        assertEquals(1, stockCalls.get());
        assertEquals(0, service.inFlightCount());

        // 2) Cold meta list misses coalesce to ONE findAllActive() DB call.
        cache.lists.clear();
        cache.allStock = null;
        var listEntered = new CountDownLatch(1);
        var listRelease = new CountDownLatch(1);
        var listCalls = new AtomicInteger();
        when(foods.findAllActive()).thenAnswer(inv -> {
            listCalls.incrementAndGet();
            listEntered.countDown();
            assertTrue(listRelease.await(5, TimeUnit.SECONDS));
            return List.of(food(1, "ACTIVE"));
        });

        try (var pool = Executors.newFixedThreadPool(workers)) {
            var barrier = new CyclicBarrier(workers);
            List<Future<List<FoodDto>>> futures = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return service.getActiveFoods(null);
                }));
            }
            assertTrue(listEntered.await(5, TimeUnit.SECONDS));
            Thread.sleep(40L);
            listRelease.countDown();
            for (var f : futures) {
                assertEquals(1, f.get(5, TimeUnit.SECONDS).size());
            }
        }
        assertEquals(1, listCalls.get());
        assertEquals(0, service.inFlightCount());

        // 3) Missing food detail misses coalesce to ONE findById() call and propagate FOOD_NOT_FOUND to all waiters.
        var detailEntered = new CountDownLatch(1);
        var detailRelease = new CountDownLatch(1);
        var detailCalls = new AtomicInteger();
        when(foods.findById(999L)).thenAnswer(inv -> {
            detailCalls.incrementAndGet();
            detailEntered.countDown();
            assertTrue(detailRelease.await(5, TimeUnit.SECONDS));
            return Optional.empty();
        });

        try (var pool = Executors.newFixedThreadPool(workers)) {
            var barrier = new CyclicBarrier(workers);
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    try {
                        service.getFoodById(999L);
                        return "OK";
                    } catch (BusinessException ex) {
                        return ex.code();
                    }
                }));
            }
            assertTrue(detailEntered.await(5, TimeUnit.SECONDS));
            Thread.sleep(40L);
            detailRelease.countDown();
            for (var f : futures) {
                assertEquals("FOOD_NOT_FOUND", f.get(5, TimeUnit.SECONDS));
            }
        }
        assertEquals(1, detailCalls.get());
        assertEquals(0, service.inFlightCount());
    }

    @Test void secondReadIsServedFromCacheWithoutTouchingTheDatabase() {
        var food = food(1, "ACTIVE");
        when(categories.existsById(1L)).thenReturn(true);
        when(foods.findAllActive()).thenReturn(List.of(food));
        when(foods.findActiveByCategory(1L)).thenReturn(List.of(food));
        when(foods.findById(1L)).thenReturn(Optional.of(food));
        var all = service.getActiveFoods(null);
        var byCategory = service.getActiveFoods(1L);
        var detail = service.getFoodById(1L);
        clearInvocations(foods, categories);

        assertEquals(all, service.getActiveFoods(null));
        assertEquals(byCategory, service.getActiveFoods(1L));
        assertEquals(detail, service.getFoodById(1L));
        verifyNoInteractions(foods, categories);
    }

    @Test void categoryListNeverOverwritesTheFullStockMap() {
        when(categories.existsById(1L)).thenReturn(true);
        when(foods.findActiveByCategory(1L)).thenReturn(List.of(food(1, "ACTIVE")));
        service.getActiveFoods(1L);
        assertNull(cache.allStock);

        when(foods.findActiveStock()).thenReturn(List.of(row(1, 4), row(2, 9)));
        assertEquals(4, service.getActiveFoods(1L).get(0).stockQuantity());
        assertEquals(Map.of(1L, 4, 2L, 9), cache.allStock);
    }

    @Test void stockMapMissingAnItemIsReloadedAndStoppedItemsAreDropped() {
        when(foods.findAllActive()).thenReturn(List.of(food(1, "ACTIVE"), food(2, "ACTIVE")));
        service.getActiveFoods(null);
        cache.allStock = Map.of(1L, 5);
        when(foods.findActiveStock()).thenReturn(List.of(row(1, 5), row(2, 7)));
        assertEquals(List.of(5, 7), service.getActiveFoods(null).stream().map(FoodDto::stockQuantity).toList());

        cache.allStock = null;
        when(foods.findActiveStock()).thenReturn(List.of(row(1, 5)));
        assertEquals(List.of(1L), service.getActiveFoods(null).stream().map(FoodDto::id).toList());
    }

    @Test void expiredStockIsReadAgainWhileMetadataStaysCached() {
        var food = food(1, "ACTIVE");
        when(foods.findById(1L)).thenReturn(Optional.of(food));
        service.getFoodById(1L);
        cache.foodStock.clear();
        food.setStockQuantity(2);
        food.setName("Tên mới chưa evict");

        var result = service.getFoodById(1L);
        assertEquals(2, result.stockQuantity());
        assertEquals("Phở", result.name());
    }

    @Test void unreadableVersionSkipsTheCacheCompletely() {
        cache.version = -1;
        var food = food(1, "ACTIVE");
        when(foods.findAllActive()).thenReturn(List.of(food));
        when(foods.findById(1L)).thenReturn(Optional.of(food));

        service.getActiveFoods(null);
        service.getFoodById(1L);
        assertTrue(cache.lists.isEmpty() && cache.details.isEmpty() && cache.foodStock.isEmpty());
        assertNull(cache.allStock);
    }

    /** Cache trong bộ nhớ, không tự hết hạn; test tự xóa để giả lập TTL. */
    private static class FakeCache implements MenuCachePort {
        long version = 0;
        final Map<String, List<MenuItemView>> lists = new HashMap<>();
        final Set<String> notFoundLists = new HashSet<>();
        final Map<String, MenuItemView> details = new HashMap<>();
        final Set<String> notFoundDetails = new HashSet<>();
        final Map<Long, Integer> foodStock = new HashMap<>();
        Map<Long, Integer> allStock;

        public long currentMetaVersion() { return version; }
        public long incrementMetaVersion() { return ++version; }
        public Optional<List<MenuItemView>> getActiveMenuMeta(long v, Long category) {
            return Optional.ofNullable(lists.get(v + ":" + category));
        }
        public CacheLookup<List<MenuItemView>> lookupActiveMenuMeta(long v, Long category) {
            String key = v + ":" + category;
            if (notFoundLists.contains(key)) return CacheLookup.notFound();
            var val = lists.get(key);
            return val != null ? CacheLookup.hit(val) : CacheLookup.miss();
        }
        public void putActiveMenuMeta(long v, Long category, List<MenuItemView> items, Duration ttl) {
            String key = v + ":" + category;
            notFoundLists.remove(key);
            lists.put(key, items);
        }
        public void putActiveMenuMetaNotFound(long v, long category, Duration ttl) {
            notFoundLists.add(v + ":" + category);
        }
        public Optional<MenuItemView> getMenuMetaDetail(long v, long id) {
            return Optional.ofNullable(details.get(v + ":" + id));
        }
        public CacheLookup<MenuItemView> lookupMenuMetaDetail(long v, long id) {
            String key = v + ":" + id;
            if (notFoundDetails.contains(key)) return CacheLookup.notFound();
            var val = details.get(key);
            return val != null ? CacheLookup.hit(val) : CacheLookup.miss();
        }
        public void putMenuMetaDetail(long v, long id, MenuItemView item, Duration ttl) {
            String key = v + ":" + id;
            notFoundDetails.remove(key);
            details.put(key, item);
        }
        public void putMenuMetaDetailNotFound(long v, long id, Duration ttl) {
            notFoundDetails.add(v + ":" + id);
        }
        public Optional<Map<Long, Integer>> getAllStock() { return Optional.ofNullable(allStock); }
        public void putAllStock(Map<Long, Integer> stock, Duration ttl) { allStock = stock; }
        public Optional<Integer> getFoodStock(long id) { return Optional.ofNullable(foodStock.get(id)); }
        public void putFoodStock(long id, int stock, Duration ttl) { foodStock.put(id, stock); }
        public void evictStock(List<Long> ids) {
            ids.forEach(foodStock::remove);
        }
    }
}
