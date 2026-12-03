package org.example.platform.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.dto.MenuItemView;
import org.example.service.MenuCachePort;
import org.example.shared.api.RedisKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Redis implementation of MenuCachePort with fail-fast fallback (never runs retry loops).
 */
public class RedisMenuCacheAdapter implements MenuCachePort {
    private static final Logger log = LoggerFactory.getLogger(RedisMenuCacheAdapter.class);
    private static final TypeReference<List<MenuItemView>> MENU_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<Map<Long, Integer>> STOCK_MAP_TYPE = new TypeReference<>() {};

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisMenuCacheAdapter(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public long currentMetaVersion() {
        try {
            Object raw = redisTemplate.opsForValue().get(RedisKeys.MENU_META_VERSION);
            if (raw == null) {
                return 0L;
            }
            if (raw instanceof Number number) {
                return number.longValue();
            }
            return Long.parseLong(raw.toString());
        } catch (RuntimeException ex) {
            log.warn("Redis read failed for {}, bypassing metadata cache: {}",
                    RedisKeys.MENU_META_VERSION, ex.getMessage());
            return -1L;
        }
    }

    @Override
    public long incrementMetaVersion() {
        try {
            Long next = redisTemplate.opsForValue().increment(RedisKeys.MENU_META_VERSION);
            return next != null ? next : 0L;
        } catch (RuntimeException ex) {
            log.warn("Redis increment failed for {}: {}", RedisKeys.MENU_META_VERSION, ex.getMessage());
            return 0L;
        }
    }

    @Override
    public Optional<List<MenuItemView>> getActiveMenuMeta(long version, Long categoryId) {
        if (version < 0) {
            return Optional.empty();
        }
        String key = categoryId == null
                ? RedisKeys.menuMetaAll(version)
                : RedisKeys.menuMetaByCategory(version, categoryId);
        try {
            Object raw = redisTemplate.opsForValue().get(key);
            if (raw == null) {
                return Optional.empty();
            }
            return Optional.of(List.copyOf(objectMapper.convertValue(raw, MENU_LIST_TYPE)));
        } catch (RuntimeException ex) {
            log.warn("Redis read failed for {}, falling back to MySQL: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void putActiveMenuMeta(long version, Long categoryId, List<MenuItemView> items, Duration ttl) {
        if (version < 0) {
            return;
        }
        String key = categoryId == null
                ? RedisKeys.menuMetaAll(version)
                : RedisKeys.menuMetaByCategory(version, categoryId);
        try {
            redisTemplate.opsForValue().set(key, List.copyOf(items), ttl);
        } catch (RuntimeException ex) {
            log.warn("Redis write failed for {}: {}", key, ex.getMessage());
        }
    }

    @Override
    public Optional<MenuItemView> getMenuMetaDetail(long version, long foodId) {
        if (version < 0) {
            return Optional.empty();
        }
        String key = RedisKeys.menuMetaDetail(version, foodId);
        try {
            Object raw = redisTemplate.opsForValue().get(key);
            if (raw == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.convertValue(raw, MenuItemView.class));
        } catch (RuntimeException ex) {
            log.warn("Redis read failed for {}, falling back to MySQL: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void putMenuMetaDetail(long version, long foodId, MenuItemView item, Duration ttl) {
        if (version < 0) {
            return;
        }
        String key = RedisKeys.menuMetaDetail(version, foodId);
        try {
            redisTemplate.opsForValue().set(key, item, ttl);
        } catch (RuntimeException ex) {
            log.warn("Redis write failed for {}: {}", key, ex.getMessage());
        }
    }

    @Override
    public Optional<Map<Long, Integer>> getAllStock() {
        try {
            Object raw = redisTemplate.opsForValue().get(RedisKeys.MENU_STOCK_ALL);
            if (raw == null) {
                return Optional.empty();
            }
            Map<Long, Integer> parsed = objectMapper.convertValue(raw, STOCK_MAP_TYPE);
            return Optional.of(Map.copyOf(new LinkedHashMap<>(parsed)));
        } catch (RuntimeException ex) {
            log.warn("Redis read failed for {}, falling back to MySQL: {}", RedisKeys.MENU_STOCK_ALL, ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void putAllStock(Map<Long, Integer> stockByFoodId, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(RedisKeys.MENU_STOCK_ALL, Map.copyOf(stockByFoodId), ttl);
        } catch (RuntimeException ex) {
            log.warn("Redis write failed for {}: {}", RedisKeys.MENU_STOCK_ALL, ex.getMessage());
        }
    }

    @Override
    public Optional<Integer> getFoodStock(long foodId) {
        String key = RedisKeys.menuStock(foodId);
        try {
            Object raw = redisTemplate.opsForValue().get(key);
            if (raw == null) {
                return Optional.empty();
            }
            if (raw instanceof Number number) {
                return Optional.of(number.intValue());
            }
            return Optional.of(Integer.parseInt(raw.toString()));
        } catch (RuntimeException ex) {
            log.warn("Redis read failed for {}, falling back to MySQL: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void putFoodStock(long foodId, int stockQuantity, Duration ttl) {
        String key = RedisKeys.menuStock(foodId);
        try {
            redisTemplate.opsForValue().set(key, stockQuantity, ttl);
        } catch (RuntimeException ex) {
            log.warn("Redis write failed for {}: {}", key, ex.getMessage());
        }
    }

    @Override
    public void evictStock(List<Long> foodIds) {
        List<String> keys = new ArrayList<>();
        keys.add(RedisKeys.MENU_STOCK_ALL);
        if (foodIds != null) {
            for (Long foodId : foodIds) {
                if (foodId != null) {
                    keys.add(RedisKeys.menuStock(foodId));
                }
            }
        }
        try {
            redisTemplate.delete(keys);
        } catch (RuntimeException ex) {
            log.warn("Redis stock eviction failed: {}", ex.getMessage());
        }
    }
}
