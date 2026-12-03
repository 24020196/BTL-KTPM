package org.example.platform.cache;

import org.example.dto.MenuItemView;
import org.example.service.MenuCachePort;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * No-op MenuCachePort used when Redis caching is disabled (e.g., unit/WebMvc tests).
 */
public class NoOpMenuCacheAdapter implements MenuCachePort {

    @Override
    public long currentMetaVersion() {
        return 0L;
    }

    @Override
    public long incrementMetaVersion() {
        return 0L;
    }

    @Override
    public Optional<List<MenuItemView>> getActiveMenuMeta(long version, Long categoryId) {
        return Optional.empty();
    }

    @Override
    public void putActiveMenuMeta(long version, Long categoryId, List<MenuItemView> items, Duration ttl) {
    }

    @Override
    public Optional<MenuItemView> getMenuMetaDetail(long foodId) {
        return Optional.empty();
    }

    @Override
    public void putMenuMetaDetail(long foodId, MenuItemView item, Duration ttl) {
    }

    @Override
    public void evictMenuMetaDetail(long foodId) {
    }

    @Override
    public Optional<Map<Long, Integer>> getAllStock() {
        return Optional.empty();
    }

    @Override
    public void putAllStock(Map<Long, Integer> stockByFoodId, Duration ttl) {
    }

    @Override
    public Optional<Integer> getFoodStock(long foodId) {
        return Optional.empty();
    }

    @Override
    public void putFoodStock(long foodId, int stockQuantity, Duration ttl) {
    }

    @Override
    public void evictStock(List<Long> foodIds) {
    }
}
