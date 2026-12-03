package org.example.entity;

/**
 * Lifecycle state of an idempotency record.
 */
public enum IdempotencyStatus {
    PROCESSING,
    COMPLETED
}
