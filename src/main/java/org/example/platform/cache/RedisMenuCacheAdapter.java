package org.example.platform.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.dto.MenuItemView;
import org.example.service.MenuCachePort;
import org.example.shared.api.RedisKeys;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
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
    public static final String NOT_FOUND_SENTINEL = "__NOT_FOUND__";
    private static final Logger log = LoggerFactory.getLogger(RedisMenuCacheAdapter.class);
    private static final TypeReference<List<MenuItemView>> MENU_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<Map<Long, Integer>> STOCK_MAP_TYPE = new TypeReference<>() {};

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final boolean evictStockAllOnChange;

    public RedisMenuCacheAdapter(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper) {
        this(redisTemplate, objectMapper, null, false);
    }

    /** meterRegistry có thể null: khi đó không đếm hit/miss. */
    public RedisMenuCacheAdapter(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper,
            MeterRegistry meterRegistry) {
        this(redisTemplate, objectMapper, meterRegistry, false);
    }

    public RedisMenuCacheAdapter(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper,
            MeterRegistry meterRegistry, boolean evictStockAllOnChange) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
        this.evictStockAllOnChange = evictStockAllOnChange;
    }

    /**
     * Đếm lượt tra cache để tính hit ratio: byteme.menu.cache{kind, result}.
     * kind: meta_list, meta_detail, meta_version, stock_all, stock_one; result: hit, miss, error.
     * Tag cố định, không gắn foodId để không sinh vô số chuỗi số liệu.
     */
    private void count(String kind, String result) {
        if (meterRegistry != null) {
            Counter.builder("byteme.menu.cache").tag("kind", kind).tag("result", result)
                    .register(meterRegistry).increment();
        }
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
            count("meta_version", "error");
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
        return lookupActiveMenuMeta(version, categoryId).valueOptional();
    }

    @Override
    public CacheLookup<List<MenuItemView>> lookupActiveMenuMeta(long version, Long categoryId) {
        if (version < 0) {
            return CacheLookup.miss();
        }
        String key = categoryId == null
                ? RedisKeys.menuMetaAll(version)
                : RedisKeys.menuMetaByCategory(version, categoryId);
        try {
            Object raw = redisTemplate.opsForValue().get(key);
            if (raw == null) {
                count("meta_list", "miss");
                return CacheLookup.miss();
            }
            if (NOT_FOUND_SENTINEL.equals(raw)) {
                count("meta_list", "hit");
                return CacheLookup.notFound();
            }
            var value = List.copyOf(objectMapper.convertValue(raw, MENU_LIST_TYPE));
            count("meta_list", "hit");
            return CacheLookup.hit(value);
        } catch (RuntimeException ex) {
            log.warn("Redis read failed for {}, falling back to MySQL: {}", key, ex.getMessage());
            count("meta_list", "error");
            return CacheLookup.miss();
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
    public void putActiveMenuMetaNotFound(long version, long categoryId, Duration ttl) {
        if (version < 0 || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        String key = RedisKeys.menuMetaByCategory(version, categoryId);
        try {
            redisTemplate.opsForValue().set(key, NOT_FOUND_SENTINEL, ttl);
        } catch (RuntimeException ex) {
            log.warn("Redis negative-cache write failed for {}: {}", key, ex.getMessage());
        }
    }

    @Override
    public Optional<MenuItemView> getMenuMetaDetail(long version, long foodId) {
        return lookupMenuMetaDetail(version, foodId).valueOptional();
    }

    @Override
    public CacheLookup<MenuItemView> lookupMenuMetaDetail(long version, long foodId) {
        if (version < 0) {
            return CacheLookup.miss();
        }
        String key = RedisKeys.menuMetaDetail(version, foodId);
        try {
            Object raw = redisTemplate.opsForValue().get(key);
            if (raw == null) {
                count("meta_detail", "miss");
                return CacheLookup.miss();
            }
            if (NOT_FOUND_SENTINEL.equals(raw)) {
                count("meta_detail", "hit");
                return CacheLookup.notFound();
            }
            var value = objectMapper.convertValue(raw, MenuItemView.class);
            count("meta_detail", "hit");
            return CacheLookup.hit(value);
        } catch (RuntimeException ex) {
            log.warn("Redis read failed for {}, falling back to MySQL: {}", key, ex.getMessage());
            count("meta_detail", "error");
            return CacheLookup.miss();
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
    public void putMenuMetaDetailNotFound(long version, long foodId, Duration ttl) {
        if (version < 0 || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        String key = RedisKeys.menuMetaDetail(version, foodId);
        try {
            redisTemplate.opsForValue().set(key, NOT_FOUND_SENTINEL, ttl);
        } catch (RuntimeException ex) {
            log.warn("Redis negative-cache write failed for {}: {}", key, ex.getMessage());
        }
    }

    @Override
    public Optional<Map<Long, Integer>> getAllStock() {
        try {
            Object raw = redisTemplate.opsForValue().get(RedisKeys.MENU_STOCK_ALL);
            if (raw == null) {
                count("stock_all", "miss");
                return Optional.empty();
            }
            Map<Long, Integer> parsed = objectMapper.convertValue(raw, STOCK_MAP_TYPE);
            var value = Map.copyOf(new LinkedHashMap<>(parsed));
            count("stock_all", "hit");
            return Optional.of(value);
        } catch (RuntimeException ex) {
            log.warn("Redis read failed for {}, falling back to MySQL: {}", RedisKeys.MENU_STOCK_ALL, ex.getMessage());
            count("stock_all", "error");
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
                count("stock_one", "miss");
                return Optional.empty();
            }
            var value = raw instanceof Number number ? number.intValue() : Integer.parseInt(raw.toString());
            count("stock_one", "hit");
            return Optional.of(value);
        } catch (RuntimeException ex) {
            log.warn("Redis read failed for {}, falling back to MySQL: {}", key, ex.getMessage());
            count("stock_one", "error");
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
        if (evictStockAllOnChange) {
            keys.add(RedisKeys.MENU_STOCK_ALL);
        }
        if (foodIds != null) {
            for (Long foodId : foodIds) {
                if (foodId != null) {
                    keys.add(RedisKeys.menuStock(foodId));
                }
            }
        }
        if (keys.isEmpty()) {
            return;
        }
        try {
            redisTemplate.delete(keys);
        } catch (RuntimeException ex) {
            log.warn("Redis stock eviction failed: {}", ex.getMessage());
        }
    }
}
