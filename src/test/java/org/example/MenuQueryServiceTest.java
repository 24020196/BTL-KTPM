package org.example;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.example.common.BusinessException;
import org.example.dto.response.FoodDto;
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
        final Map<String, MenuItemView> details = new HashMap<>();
        final Map<Long, Integer> foodStock = new HashMap<>();
        Map<Long, Integer> allStock;

        public long currentMetaVersion() { return version; }
        public long incrementMetaVersion() { return ++version; }
        public Optional<List<MenuItemView>> getActiveMenuMeta(long v, Long category) {
            return Optional.ofNullable(lists.get(v + ":" + category));
        }
        public void putActiveMenuMeta(long v, Long category, List<MenuItemView> items, Duration ttl) {
            lists.put(v + ":" + category, items);
        }
        public Optional<MenuItemView> getMenuMetaDetail(long v, long id) {
            return Optional.ofNullable(details.get(v + ":" + id));
        }
        public void putMenuMetaDetail(long v, long id, MenuItemView item, Duration ttl) {
            details.put(v + ":" + id, item);
        }
        public Optional<Map<Long, Integer>> getAllStock() { return Optional.ofNullable(allStock); }
        public void putAllStock(Map<Long, Integer> stock, Duration ttl) { allStock = stock; }
        public Optional<Integer> getFoodStock(long id) { return Optional.ofNullable(foodStock.get(id)); }
        public void putFoodStock(long id, int stock, Duration ttl) { foodStock.put(id, stock); }
        public void evictStock(List<Long> ids) {
            allStock = null;
            ids.forEach(foodStock::remove);
        }
    }
}
