package org.example.service;

import org.example.dto.MenuItemView;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Pure Java cache port for menu metadata and short-lived stock snapshots.
 * Implementations reside in org.example.platform.cache to preserve ArchUnit boundaries.
 */
public interface MenuCachePort {

    /**
     * Version hiện tại của metadata, hoặc -1 khi không đọc được (bỏ qua cache metadata).
     * Phải đọc version TRƯỚC khi đọc DB, rồi dùng đúng số đó cho get/put.
     */
    long currentMetaVersion();

    long incrementMetaVersion();

    Optional<List<MenuItemView>> getActiveMenuMeta(long version, Long categoryId);

    void putActiveMenuMeta(long version, Long categoryId, List<MenuItemView> items, Duration ttl);

    Optional<MenuItemView> getMenuMetaDetail(long version, long foodId);

    void putMenuMetaDetail(long version, long foodId, MenuItemView item, Duration ttl);

    Optional<Map<Long, Integer>> getAllStock();

    void putAllStock(Map<Long, Integer> stockByFoodId, Duration ttl);

    Optional<Integer> getFoodStock(long foodId);

    void putFoodStock(long foodId, int stockQuantity, Duration ttl);

    void evictStock(List<Long> foodIds);
}
