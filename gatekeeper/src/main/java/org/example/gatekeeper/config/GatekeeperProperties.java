package org.example.gatekeeper.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Edge gatekeeper settings. Intentionally holds only public.pem and backend URI (never private.pem or DB_*).
 */
@ConfigurationProperties(prefix = "gatekeeper")
public record GatekeeperProperties(
        String publicKeyFile,
        String backendUri,
        long maxBodyBytes,
        String sharedSecret,
        Jwt jwt,
        RateLimit rateLimit,
        Bulkhead bulkhead) {

    public GatekeeperProperties {
        if (publicKeyFile == null || publicKeyFile.isBlank()) {
            publicKeyFile = "/run/auth/public.pem";
        }
        if (backendUri == null || backendUri.isBlank()) {
            backendUri = "http://byteme-backend:8080";
        }
        if (maxBodyBytes <= 0) {
            maxBodyBytes = 1_048_576L;
        }
        if (sharedSecret == null) {
            sharedSecret = "";
        }
        if (jwt == null) {
            jwt = new Jwt(true, "sa-local-dev", "sa-mock-api");
        }
        if (rateLimit == null) {
            rateLimit = new RateLimit(true, true, 200L, 120, 900L, 40, 900L, 120, 60L);
        }
        if (bulkhead == null) {
            bulkhead = new Bulkhead(true, 24, 20, 50, 2L);
        }
    }

    public record Jwt(
            boolean enabled,
            String issuer,
            String audience) {

        public Jwt {
            if (issuer == null || issuer.isBlank()) {
                issuer = "sa-local-dev";
            }
            if (audience == null || audience.isBlank()) {
                audience = "sa-mock-api";
            }
        }
    }

    public record RateLimit(
            boolean enabled,
            boolean redisEnabled,
            long redisTimeoutMs,
            int loginIpLimit,
            long loginWindowSeconds,
            int registerIpLimit,
            long registerWindowSeconds,
            int searchIpLimit,
            long searchWindowSeconds) {

        public RateLimit {
            if (redisTimeoutMs <= 0) {
                redisTimeoutMs = 200L;
            }
            if (loginIpLimit <= 0) {
                loginIpLimit = 120;
            }
            if (loginWindowSeconds <= 0) {
                loginWindowSeconds = 900L;
            }
            if (registerIpLimit <= 0) {
                registerIpLimit = 40;
            }
            if (registerWindowSeconds <= 0) {
                registerWindowSeconds = 900L;
            }
            if (searchIpLimit <= 0) {
                searchIpLimit = 120;
            }
            if (searchWindowSeconds <= 0) {
                searchWindowSeconds = 60L;
            }
        }
    }

    public record Bulkhead(
            boolean enabled,
            int authMaxInFlight,
            int searchMaxInFlight,
            int customerWriteMaxInFlight,
            long retryAfterSeconds) {

        public Bulkhead {
            if (authMaxInFlight <= 0) {
                authMaxInFlight = 24;
            }
            if (searchMaxInFlight <= 0) {
                searchMaxInFlight = 20;
            }
            if (customerWriteMaxInFlight <= 0) {
                customerWriteMaxInFlight = 50;
            }
            if (retryAfterSeconds <= 0) {
                retryAfterSeconds = 2L;
            }
        }
    }
}
