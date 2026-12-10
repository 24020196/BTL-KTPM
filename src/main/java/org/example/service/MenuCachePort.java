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

    default CacheLookup<List<MenuItemView>> lookupActiveMenuMeta(long version, Long categoryId) {
        return getActiveMenuMeta(version, categoryId)
                .map(CacheLookup::hit)
                .orElseGet(CacheLookup::miss);
    }

    void putActiveMenuMeta(long version, Long categoryId, List<MenuItemView> items, Duration ttl);

    default void putActiveMenuMetaNotFound(long version, long categoryId, Duration ttl) {
    }

    Optional<MenuItemView> getMenuMetaDetail(long version, long foodId);

    default CacheLookup<MenuItemView> lookupMenuMetaDetail(long version, long foodId) {
        return getMenuMetaDetail(version, foodId)
                .map(CacheLookup::hit)
                .orElseGet(CacheLookup::miss);
    }

    void putMenuMetaDetail(long version, long foodId, MenuItemView item, Duration ttl);

    default void putMenuMetaDetailNotFound(long version, long foodId, Duration ttl) {
    }

    Optional<Map<Long, Integer>> getAllStock();

    void putAllStock(Map<Long, Integer> stockByFoodId, Duration ttl);

    Optional<Integer> getFoodStock(long foodId);

    void putFoodStock(long foodId, int stockQuantity, Duration ttl);

    void evictStock(List<Long> foodIds);

    record CacheLookup<T>(State state, T value) {
        public enum State {
            HIT,
            NOT_FOUND,
            MISS
        }

        public static <T> CacheLookup<T> hit(T value) {
            return new CacheLookup<>(State.HIT, value);
        }

        public static <T> CacheLookup<T> notFound() {
            return new CacheLookup<>(State.NOT_FOUND, null);
        }

        public static <T> CacheLookup<T> miss() {
            return new CacheLookup<>(State.MISS, null);
        }

        public boolean isHit() {
            return state == State.HIT;
        }

        public boolean isNotFound() {
            return state == State.NOT_FOUND;
        }

        public boolean isMiss() {
            return state == State.MISS;
        }

        public Optional<T> valueOptional() {
            return isHit() ? Optional.ofNullable(value) : Optional.empty();
        }
    }
}
