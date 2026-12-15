package org.example.shared.api;

/**
 * Extended HTTP error codes shared across Phase 2 concurrency, rate limiting, and load shedding.
 */
public final class ErrorCodes {
    // 409 Conflict
    public static final String CONFLICT = "CONFLICT";
    public static final String INSUFFICIENT_STOCK = "INSUFFICIENT_STOCK";
    public static final String FOOD_UNAVAILABLE = "FOOD_UNAVAILABLE";
    public static final String CONCURRENT_UPDATE = "CONCURRENT_UPDATE";
    public static final String DB_DEADLOCK = "DB_DEADLOCK";

    // 429 Too Many Requests
    public static final String LOGIN_RATE_LIMITED = "LOGIN_RATE_LIMITED";
    public static final String REGISTER_RATE_LIMITED = "REGISTER_RATE_LIMITED";
    public static final String EDGE_RATE_LIMITED = "EDGE_RATE_LIMITED";

    // 503 Service Unavailable
    public static final String AUTH_BUSY = "AUTH_BUSY";
    public static final String SERVICE_OVERLOADED = "SERVICE_OVERLOADED";
    public static final String DB_LOCK_TIMEOUT = "DB_LOCK_TIMEOUT";
    public static final String DB_QUERY_TIMEOUT = "DB_QUERY_TIMEOUT";
    public static final String DB_POOL_EXHAUSTED = "DB_POOL_EXHAUSTED";
    public static final String DB_TRANSIENT_FAILURE = "DB_TRANSIENT_FAILURE";

    private ErrorCodes() {
    }
}
