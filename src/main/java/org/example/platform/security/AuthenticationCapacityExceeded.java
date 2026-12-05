package org.example.platform.security;

import org.example.shared.api.ErrorCodes;
import org.example.shared.api.ServiceUnavailableException;

/**
 * Raised when the authentication bulkhead has no free permit to run BCrypt hashing/verification.
 */
public class AuthenticationCapacityExceeded extends ServiceUnavailableException {
    public static final long DEFAULT_RETRY_AFTER_SECONDS = 2L;
    private static final String DEFAULT_MESSAGE = "Hệ thống xác thực đang quá tải, vui lòng thử lại sau.";

    public AuthenticationCapacityExceeded() {
        this(DEFAULT_RETRY_AFTER_SECONDS);
    }

    public AuthenticationCapacityExceeded(long retryAfterSeconds) {
        super(ErrorCodes.AUTH_BUSY, retryAfterSeconds, DEFAULT_MESSAGE);
    }
}
