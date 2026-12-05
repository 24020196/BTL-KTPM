package org.example.platform.security;

/**
 * Storage abstraction for fixed-window auth rate limiting (in-memory or Redis shared quota).
 */
public interface RateLimitStore {
    record Decision(boolean allowed, long retryAfterSeconds) {
        public static Decision allow() {
            return new Decision(true, 0L);
        }

        public static Decision deny(long retryAfterSeconds) {
            return new Decision(false, Math.max(1L, retryAfterSeconds));
        }
    }

    Decision consume(String key, int limit, long windowSeconds);
}
