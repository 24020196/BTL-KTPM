package org.example.shared.api;

import java.util.List;

/**
 * Domain event published when food stock changes (checkout reservation, cancellation release, or admin edit).
 * Cache listeners handle stock key eviction AFTER_COMMIT.
 */
public record StockChangedEvent(List<Long> foodIds) {
    public StockChangedEvent {
        foodIds = foodIds == null ? List.of() : List.copyOf(foodIds);
    }
}
