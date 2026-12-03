package org.example.shared.api;

/**
 * Extended HTTP error codes shared across Phase 2 concurrency, rate limiting, and load shedding.
 */
public final class ErrorCodes {
    // 409 Conflict
    public static final String INSUFFICIENT_STOCK = "INSUFFICIENT_STOCK";
    public static final String FOOD_UNAVAILABLE = "FOOD_UNAVAILABLE";
    public static final String CONCURRENT_UPDATE = "CONCURRENT_UPDATE";
    public static final String IDEMPOTENCY_CONFLICT = "IDEMPOTENCY_CONFLICT";

    // 429 Too Many Requests
    public static final String LOGIN_RATE_LIMITED = "LOGIN_RATE_LIMITED";
    public static final String REGISTER_RATE_LIMITED = "REGISTER_RATE_LIMITED";
    public static final String EDGE_RATE_LIMITED = "EDGE_RATE_LIMITED";

    // 503 Service Unavailable
    public static final String AUTH_BUSY = "AUTH_BUSY";
    public static final String SERVICE_OVERLOADED = "SERVICE_OVERLOADED";

    private ErrorCodes() {
    }
}
