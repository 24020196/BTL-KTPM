package org.example.platform.security;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import org.example.shared.api.ErrorCodes;
import org.example.shared.api.RedisKeys;

/**
 * Auth rate limiter covering login (by email and IP) and registration (by IP),
 * backed by either {@link InMemoryRateLimitStore} or {@link RedisRateLimitStore}.
 */
public final class LoginRateLimiter {
    public static final String METRIC_RATE_LIMITED = "auth.rate_limit.429";

    public static final class LimitExceeded extends RuntimeException {
        private final long retry;
        private final String code;

        public LimitExceeded(long retry) {
            this(retry, ErrorCodes.LOGIN_RATE_LIMITED);
        }

        public LimitExceeded(long retry, String code) {
            super(code);
            this.retry = Math.max(1L, retry);
            this.code = Objects.requireNonNull(code, "code must not be null");
        }

        public long retryAfter() {
            return retry;
        }

        public String code() {
            return code;
        }
    }

    private final RateLimitStore store;
    private final int emailLimit;
    private final int ipLimit;
    private final int registerIpLimit;
    private final long window;
    private final Counter loginEmailLimited;
    private final Counter loginIpLimited;
    private final Counter registerIpLimited;

    public LoginRateLimiter(Clock clock, int emailLimit, int ipLimit, long window) {
        this(new InMemoryRateLimitStore(clock), emailLimit, ipLimit, ipLimit, window, null);
    }

    public LoginRateLimiter(RateLimitStore store, int emailLimit, int ipLimit, int registerIpLimit, long window) {
        this(store, emailLimit, ipLimit, registerIpLimit, window, null);
    }

    public LoginRateLimiter(
            RateLimitStore store,
            int emailLimit,
            int ipLimit,
            int registerIpLimit,
            long window,
            MeterRegistry meterRegistry) {
        this.store = Objects.requireNonNull(store, "store must not be null");
        if (emailLimit <= 0 || ipLimit <= 0 || registerIpLimit <= 0 || window <= 0) {
            throw new IllegalArgumentException("Quota phải dương");
        }
        this.emailLimit = emailLimit;
        this.ipLimit = ipLimit;
        this.registerIpLimit = registerIpLimit;
        this.window = window;
        if (meterRegistry != null) {
            this.loginEmailLimited = counter(meterRegistry, "login", "email");
            this.loginIpLimited = counter(meterRegistry, "login", "ip");
            this.registerIpLimited = counter(meterRegistry, "register", "ip");
        } else {
            this.loginEmailLimited = null;
            this.loginIpLimited = null;
            this.registerIpLimited = null;
        }
    }

    public void email(String email) {
        String key = RedisKeys.rateLimitEmail(sha256Hex(normalizeEmail(email)));
        consume(key, emailLimit, ErrorCodes.LOGIN_RATE_LIMITED, loginEmailLimited);
    }

    public void ip(String ip) {
        String key = RedisKeys.rateLimitIp("login", normalizeIp(ip));
        consume(key, ipLimit, ErrorCodes.LOGIN_RATE_LIMITED, loginIpLimited);
    }

    public void registerIp(String ip) {
        String key = RedisKeys.rateLimitIp("register", normalizeIp(ip));
        consume(key, registerIpLimit, ErrorCodes.REGISTER_RATE_LIMITED, registerIpLimited);
    }

    private void consume(String key, int limit, String errorCode, Counter counter) {
        RateLimitStore.Decision decision = store.consume(key, limit, window);
        if (!decision.allowed()) {
            if (counter != null) {
                counter.increment();
            }
            throw new LimitExceeded(decision.retryAfterSeconds(), errorCode);
        }
    }

    private static Counter counter(MeterRegistry registry, String route, String dimension) {
        return Counter.builder(METRIC_RATE_LIMITED)
                .description("Auth requests rejected with 429 due to rate limit quota")
                .tag("route", route)
                .tag("dimension", dimension)
                .register(registry);
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return "unknown";
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return "unknown";
        }
        return ip.trim();
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 không khả dụng", e);
        }
    }
}
