package org.example.gatekeeper.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signs forwarded requests with HMAC-SHA256 matching backend ClientIpResolver contract:
 * {@code timestampSeconds:method:path:clientIp}.
 */
public final class GatewayHmacSigner {
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final String sharedSecret;
    private final Clock clock;

    public GatewayHmacSigner(String sharedSecret, Clock clock) {
        this.sharedSecret = sharedSecret == null ? "" : sharedSecret.trim();
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public boolean isConfigured() {
        return !sharedSecret.isEmpty();
    }

    public long currentEpochSeconds() {
        return clock.instant().getEpochSecond();
    }

    public String sign(long timestampSeconds, String method, String path, String clientIp) {
        if (sharedSecret.isEmpty()) {
            return "";
        }
        String canonical = timestampSeconds + ":" + safe(method) + ":" + safe(path) + ":" + safe(clientIp);
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(sharedSecret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot compute gateway HMAC-SHA256 signature", e);
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
