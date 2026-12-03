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
}
