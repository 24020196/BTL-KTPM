package org.example.gatekeeper.ratelimit;

import reactor.core.publisher.Mono;

/**
 * Edge rate-limit counter contract.
 */
public interface EdgeRateLimitStore {

    Mono<RateLimitDecision> checkAndIncrement(String key, int limit, long windowSeconds);

    record RateLimitDecision(boolean allowed, long retryAfterSeconds) {
    }
}
