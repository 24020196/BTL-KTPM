package org.example.shared.api;

/**
 * Pure Java exception mapped to HTTP 503 Service Unavailable with Retry-After and no-store cache headers.
 */
public class ServiceUnavailableException extends RuntimeException {
    private final String code;
    private final long retryAfterSeconds;

    public ServiceUnavailableException(String code, long retryAfterSeconds, String message) {
        super(message);
        this.code = code;
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
    }

    public String code() {
        return code;
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
