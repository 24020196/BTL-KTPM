package org.example;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.example.dto.FoodDto;
import org.example.entity.Food;
import org.example.platform.cache.MenuCacheInvalidationListener;
import org.example.platform.config.RedisCacheConfiguration;
import org.example.repository.CategoryRepository;
import org.example.repository.FoodRepository;
import org.example.service.MenuCachePort;
import org.example.service.MenuQueryService;
import org.example.shared.api.MenuChangedEvent;
import org.example.shared.api.RedisKeys;
import org.example.shared.api.StockChangedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;

/** Cache-Aside trên Redis thật; repository được mock để đếm số lần chạm DB. */
class MenuCacheRedisTest {

    @Test void realRedisServesRepeatReadsAndFallsBackWhenItStops() {
        FoodRepository foods = mock(FoodRepository.class);
        CategoryRepository categories = mock(CategoryRepository.class);
        Food food = Food.builder().id(1L).categoryId(1L).name("Phở").price(new BigDecimal("40000.00"))
                .stockQuantity(5).status("ACTIVE").build();
        when(categories.existsById(1L)).thenReturn(true);
        when(foods.findAllActive()).thenReturn(List.of(food));
        when(foods.findActiveByCategory(1L)).thenReturn(List.of(food));
        when(foods.findById(1L)).thenReturn(Optional.of(food));

        try (GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379)) {
            redis.start();
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(RedisAutoConfiguration.class))
                    .withUserConfiguration(RedisCacheConfiguration.class)
                    .withPropertyValues("byteme.cache.enabled=true", "spring.data.redis.timeout=500ms",
                            "spring.data.redis.host=" + redis.getHost(),
                            "spring.data.redis.port=" + redis.getMappedPort(6379))
                    .run(context -> {
                        var cache = context.getBean(MenuCachePort.class);
                        awaitConnection(cache);
                        // TTL tồn kho dài ở đây để phép đo cache hit không phụ thuộc máy nhanh hay chậm.
                        var service = new MenuQueryService(foods, categories, cache, 60, 10, 60);
                        var all = service.getActiveFoods(null);
                        var byCategory = service.getActiveFoods(1L);
                        var detail = service.getFoodById(1L);
                        clearInvocations(foods, categories);

                        assertEquals(all, service.getActiveFoods(null));
                        assertEquals(byCategory, service.getActiveFoods(1L));
                        assertEquals(detail, service.getFoodById(1L));
                        verifyNoInteractions(foods, categories);

                        var keys = context.getBean(StringRedisTemplate.class);
                        for (String key : List.of(RedisKeys.menuMetaAll(0), RedisKeys.menuMetaByCategory(0, 1),
                                RedisKeys.menuMetaDetail(0, 1))) {
                            long ttl = keys.getExpire(key, TimeUnit.MILLISECONDS);
                            assertTrue(ttl > 50_000 && ttl <= 70_000, key + " ttl=" + ttl);
                        }
                        // TTL tồn kho thật (3s): xóa key rồi để service ghi lại, đọc TTL thay vì sleep.
                        cache.evictStock(List.of(1L));
                        keys.delete(RedisKeys.MENU_STOCK_ALL);
                        var shortStock = new MenuQueryService(foods, categories, cache, 60, 10, 3);
                        when(foods.findActiveStock()).thenReturn(List.of(stockRow()));
                        shortStock.getActiveFoods(null);
                        shortStock.getFoodById(1L);
                        for (String key : List.of(RedisKeys.MENU_STOCK_ALL, RedisKeys.menuStock(1))) {
                            long ttl = keys.getExpire(key, TimeUnit.MILLISECONDS);
                            assertTrue(ttl > 0 && ttl <= 3_000, key + " ttl=" + ttl);
                        }

                        // Sentinel NOT_FOUND cho ID/danh mục không tồn tại có TTL 15s và tự vô hiệu khi đổi meta:version.
                        assertThrows(org.example.common.BusinessException.class, () -> shortStock.getFoodById(999L));
                        long nfTtl = keys.getExpire(RedisKeys.menuMetaDetail(0, 999), TimeUnit.MILLISECONDS);
                        assertTrue(nfTtl > 0 && nfTtl <= 15_000, "not-found ttl=" + nfTtl);
                        clearInvocations(foods);
                        assertThrows(org.example.common.BusinessException.class, () -> shortStock.getFoodById(999L));
                        verifyNoInteractions(foods);

                        // Admin đổi giá: sau khi listener chạy, detail xóa ngay stock:1 còn stock:all giữ nguyên tới khi hết TTL.
                        var listener = new MenuCacheInvalidationListener(cache);
                        food.setPrice(new BigDecimal("45000.00"));
                        food.setStockQuantity(2);
                        listener.onMenuChanged(new MenuChangedEvent(1L));
                        listener.onStockChanged(new StockChangedEvent(List.of(1L)));
                        // INCR của Redis phải đọc lại được bằng chính serializer của adapter.
                        assertEquals(1L, cache.currentMetaVersion());
                        assertTrue(Boolean.TRUE.equals(keys.hasKey(RedisKeys.MENU_STOCK_ALL)));
                        assertFalse(keys.hasKey(RedisKeys.menuStock(1)));
                        keys.delete(RedisKeys.MENU_STOCK_ALL);
                        var expected = List.of(FoodDto.fromEntity(food));
                        assertEquals(expected, service.getActiveFoods(null));
                        assertEquals(expected.get(0), service.getFoodById(1L));

                        clearInvocations(foods);
                        redis.stop();
                        assertTimeout(Duration.ofSeconds(3), () -> {
                            assertEquals(expected, service.getActiveFoods(null));
                            assertEquals(expected.get(0), service.getFoodById(1L));
                        });
                        verify(foods).findAllActive();
                        verify(foods).findById(1L);
                    });
        }
    }

    /** Lần kết nối đầu có thể quá 500ms trên máy chậm; đợi Redis trả lời rồi mới đo. */
    private static void awaitConnection(MenuCachePort cache) throws InterruptedException {
        for (int attempt = 0; attempt < 50 && cache.currentMetaVersion() < 0; attempt++) {
            Thread.sleep(100);
        }
        assertEquals(0L, cache.currentMetaVersion());
    }

    private static FoodRepository.StockRow stockRow() {
        return new FoodRepository.StockRow() {
            public Long getId() { return 1L; }
            public Integer getStockQuantity() { return 5; }
        };
    }
}
