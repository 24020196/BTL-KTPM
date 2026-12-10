package org.example;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.example.dto.MenuItemView;
import org.example.platform.cache.NoOpMenuCacheAdapter;
import org.example.platform.cache.RedisMenuCacheAdapter;
import org.example.platform.config.RedisCacheConfiguration;
import org.example.service.MenuCachePort;
import org.example.shared.api.RedisKeys;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.serializer.RedisSerializer;

/** Không cần Redis server: kết nối Lettuce chỉ mở khi có lệnh. */
class RedisCacheConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RedisAutoConfiguration.class))
            .withUserConfiguration(RedisCacheConfiguration.class);

    @Test void enabledCacheUsesRedisAdapter() {
        runner.withPropertyValues("byteme.cache.enabled=true").run(context ->
                assertInstanceOf(RedisMenuCacheAdapter.class, context.getBean(MenuCachePort.class)));
    }

    @Test void disabledOrUnsetCacheUsesNoOpAdapter() {
        runner.run(context ->
                assertInstanceOf(NoOpMenuCacheAdapter.class, context.getBean(MenuCachePort.class)));
        runner.withPropertyValues("byteme.cache.enabled=false").run(context ->
                assertInstanceOf(NoOpMenuCacheAdapter.class, context.getBean(MenuCachePort.class)));
    }

    @SuppressWarnings("unchecked")
    @Test void priceKeepsItsScaleAfterRedisSerialization() {
        runner.withPropertyValues("byteme.cache.enabled=true").run(context -> {
            var serializer = (RedisSerializer<Object>) context.getBean("menuRedisTemplate", RedisTemplate.class)
                    .getValueSerializer();
            var item = new MenuItemView(1L, 2L, "Phở", null, new BigDecimal("40000.00"), null, "ACTIVE");

            RedisTemplate<String, Object> template = mock(RedisTemplate.class);
            ValueOperations<String, Object> values = mock(ValueOperations.class);
            when(template.opsForValue()).thenReturn(values);
            when(values.get(RedisKeys.menuMetaDetail(3, 1)))
                    .thenReturn(serializer.deserialize(serializer.serialize(item)));
            when(values.get(RedisKeys.menuMetaAll(3)))
                    .thenReturn(serializer.deserialize(serializer.serialize(List.of(item))));
            var cache = new RedisMenuCacheAdapter(template, new com.fasterxml.jackson.databind.ObjectMapper());

            assertEquals(item, cache.getMenuMetaDetail(3, 1).orElseThrow());
            assertEquals(List.of(item), cache.getActiveMenuMeta(3, null).orElseThrow());
        });
    }

    @SuppressWarnings("unchecked")
    @Test void unreadableVersionBypassesMetadataCache() {
        RedisTemplate<String, Object> template = mock(RedisTemplate.class);
        when(template.opsForValue()).thenThrow(new IllegalStateException("redis down"));
        var cache = new RedisMenuCacheAdapter(template, new com.fasterxml.jackson.databind.ObjectMapper());

        long version = cache.currentMetaVersion();
        assertEquals(-1L, version);
        clearInvocations(template);
        assertTrue(cache.getActiveMenuMeta(version, null).isEmpty());
        assertTrue(cache.getMenuMetaDetail(version, 1).isEmpty());
        cache.putActiveMenuMeta(version, null, List.of(), Duration.ofSeconds(60));
        cache.putMenuMetaDetail(version, 1, null, Duration.ofSeconds(60));
        verifyNoInteractions(template);
    }

    @SuppressWarnings("unchecked")
    @Test void cacheLookupsAreCountedAsHitMissAndError() {
        var registry = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
        RedisTemplate<String, Object> template = mock(RedisTemplate.class);
        ValueOperations<String, Object> values = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(values);
        when(values.get(RedisKeys.menuMetaAll(3))).thenReturn(null);
        when(values.get(RedisKeys.menuMetaDetail(3, 1))).thenReturn(null, java.util.Map.of(
                "id", 1, "categoryId", 2, "name", "Phở", "price", 40000, "status", "ACTIVE"));
        when(values.get(RedisKeys.menuStock(1))).thenReturn(5);
        when(values.get(RedisKeys.MENU_STOCK_ALL)).thenThrow(new IllegalStateException("redis down"));
        var cache = new RedisMenuCacheAdapter(template, new com.fasterxml.jackson.databind.ObjectMapper(), registry);

        cache.getActiveMenuMeta(3, null);
        cache.getMenuMetaDetail(3, 1);
        cache.getMenuMetaDetail(3, 1);
        cache.getFoodStock(1);
        cache.getAllStock();

        assertEquals(1.0, count(registry, "meta_list", "miss"));
        assertEquals(1.0, count(registry, "meta_detail", "miss"));
        assertEquals(1.0, count(registry, "meta_detail", "hit"));
        assertEquals(1.0, count(registry, "stock_one", "hit"));
        assertEquals(1.0, count(registry, "stock_all", "error"));
        assertEquals(0.0, count(registry, "meta_list", "hit"));
    }

    @SuppressWarnings("unchecked")
    @Test void unreadableVersionIsCountedAndAdapterWorksWithoutRegistry() {
        var registry = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
        RedisTemplate<String, Object> template = mock(RedisTemplate.class);
        when(template.opsForValue()).thenThrow(new IllegalStateException("redis down"));

        assertEquals(-1L, new RedisMenuCacheAdapter(template, new com.fasterxml.jackson.databind.ObjectMapper(), registry)
                .currentMetaVersion());
        assertEquals(1.0, count(registry, "meta_version", "error"));
        assertEquals(-1L, new RedisMenuCacheAdapter(template, new com.fasterxml.jackson.databind.ObjectMapper())
                .currentMetaVersion());
    }

    @SuppressWarnings("unchecked")
    @Test void notFoundSentinelReturnsNotFoundLookupAndCountsAsHit() {
        var registry = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
        RedisTemplate<String, Object> template = mock(RedisTemplate.class);
        ValueOperations<String, Object> values = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(values);
        when(values.get(RedisKeys.menuMetaDetail(3, 999))).thenReturn(RedisMenuCacheAdapter.NOT_FOUND_SENTINEL);
        when(values.get(RedisKeys.menuMetaByCategory(3, 999))).thenReturn(RedisMenuCacheAdapter.NOT_FOUND_SENTINEL);

        var cache = new RedisMenuCacheAdapter(template, new com.fasterxml.jackson.databind.ObjectMapper(), registry);
        cache.putMenuMetaDetailNotFound(3, 999, Duration.ofSeconds(15));
        cache.putActiveMenuMetaNotFound(3, 999, Duration.ofSeconds(15));
        verify(values).set(RedisKeys.menuMetaDetail(3, 999), RedisMenuCacheAdapter.NOT_FOUND_SENTINEL, Duration.ofSeconds(15));
        verify(values).set(RedisKeys.menuMetaByCategory(3, 999), RedisMenuCacheAdapter.NOT_FOUND_SENTINEL, Duration.ofSeconds(15));

        var detailLookup = cache.lookupMenuMetaDetail(3, 999);
        var listLookup = cache.lookupActiveMenuMeta(3, 999L);
        assertTrue(detailLookup.isNotFound());
        assertTrue(listLookup.isNotFound());
        assertTrue(cache.getMenuMetaDetail(3, 999).isEmpty());
        assertTrue(cache.getActiveMenuMeta(3, 999L).isEmpty());
        assertEquals(2.0, count(registry, "meta_detail", "hit"));
        assertEquals(2.0, count(registry, "meta_list", "hit"));
    }

    @SuppressWarnings("unchecked")
    @Test void evictStockPreservesStockAllByDefaultAndDeletesWhenConfigured() {
        RedisTemplate<String, Object> template = mock(RedisTemplate.class);
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();

        var defaultCache = new RedisMenuCacheAdapter(template, mapper);
        defaultCache.evictStock(List.of(1L, 2L));
        verify(template).delete(List.of(RedisKeys.menuStock(1), RedisKeys.menuStock(2)));

        clearInvocations(template);
        defaultCache.evictStock(List.of());
        verifyNoInteractions(template);

        var fullEvictCache = new RedisMenuCacheAdapter(template, mapper, null, true);
        fullEvictCache.evictStock(List.of(1L));
        verify(template).delete(List.of(RedisKeys.MENU_STOCK_ALL, RedisKeys.menuStock(1)));
    }

    private static double count(io.micrometer.core.instrument.MeterRegistry registry, String kind, String result) {
        var counter = registry.find("byteme.menu.cache").tag("kind", kind).tag("result", result).counter();
        return counter == null ? 0.0 : counter.count();
    }
}
