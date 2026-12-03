package org.example.shared.api;

/**
 * Domain event published when an admin creates, updates, or deactivates a menu item.
 * Cache listeners handle invalidation AFTER_COMMIT.
 */
public record MenuChangedEvent(Long foodId) {
}
