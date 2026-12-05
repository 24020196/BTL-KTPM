package org.example.platform.security;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Resolves the effective client IP while enforcing the Gatekeeper trust boundary.
 * Forwarded headers are ignored unless explicitly enabled AND accompanied by a valid
 * HMAC-SHA256 {@code X-Gateway-Signature} + {@code X-Gateway-Timestamp}.
 */
public final class ClientIpResolver {
    public static final String HEADER_REAL_CLIENT_IP = "X-Real-Client-Ip";
    public static final String HEADER_FORWARDED_FOR = "X-Forwarded-For";
    public static final String HEADER_GATEWAY_TIMESTAMP = "X-Gateway-Timestamp";
    public static final String HEADER_GATEWAY_SIGNATURE = "X-Gateway-Signature";

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final boolean trustForwardedHeaders;
    private final String sharedSecret;
    private final long maxSkewSeconds;
    private final Clock clock;

    public ClientIpResolver(boolean trustForwardedHeaders, String sharedSecret, long maxSkewSeconds, Clock clock) {
        this.trustForwardedHeaders = trustForwardedHeaders;
        this.sharedSecret = sharedSecret == null ? "" : sharedSecret.trim();
        this.maxSkewSeconds = Math.max(1L, maxSkewSeconds);
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public static ClientIpResolver untrusted() {
        return new ClientIpResolver(false, "", 60L, Clock.systemUTC());
    }

    public String resolve(HttpServletRequest request) {
        String remoteAddr = normalize(request.getRemoteAddr());
        if (!trustForwardedHeaders) {
            return remoteAddr;
        }
        String candidateIp = verifyAndExtractForwardedIp(request);
        return candidateIp != null ? candidateIp : remoteAddr;
    }

    /**
     * Validates {@code X-Gateway-Signature} + {@code X-Gateway-Timestamp} against the shared secret
     * for {@code timestamp:method:path:clientIp}. Always fails closed when secret or headers are missing/invalid.
     */
    public boolean hasValidGatewaySignature(HttpServletRequest request) {
        return verifyAndExtractForwardedIp(request) != null;
    }

    private String verifyAndExtractForwardedIp(HttpServletRequest request) {
        if (sharedSecret.isEmpty()) {
            return null;
        }
        String candidateIp = extractForwardedIp(request);
        if (candidateIp == null) {
            return null;
        }
        String rawTimestamp = request.getHeader(HEADER_GATEWAY_TIMESTAMP);
        String signature = request.getHeader(HEADER_GATEWAY_SIGNATURE);
        if (rawTimestamp == null || rawTimestamp.isBlank() || signature == null || signature.isBlank()) {
            return null;
        }
        long timestamp;
        try {
            timestamp = Long.parseLong(rawTimestamp.trim());
        } catch (NumberFormatException e) {
            return null;
        }
        long now = clock.instant().getEpochSecond();
        if (Math.abs(now - timestamp) > maxSkewSeconds) {
            return null;
        }
        String path = request.getServletPath();
        if (path == null || path.isBlank()) {
            path = request.getRequestURI();
        }
        String expected = sign(sharedSecret, timestamp, request.getMethod(), path, candidateIp);
        byte[] expectedBytes = expected.getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expectedBytes, actualBytes) ? candidateIp : null;
    }

    /**
     * Computes lowercase hex HMAC-SHA256 over {@code timestamp:method:path:clientIp}.
     */
    public static String sign(String secret, long timestampSeconds, String method, String path, String clientIp) {
        String canonical = timestampSeconds + ":" + safe(method) + ":" + safe(path) + ":" + safe(clientIp);
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Không thể tính chữ ký HMAC-SHA256", e);
        }
    }

    private static String extractForwardedIp(HttpServletRequest request) {
        String realIp = request.getHeader(HEADER_REAL_CLIENT_IP);
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        String forwardedFor = request.getHeader(HEADER_FORWARDED_FOR);
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            int comma = forwardedFor.indexOf(',');
            String first = comma >= 0 ? forwardedFor.substring(0, comma) : forwardedFor;
            if (!first.isBlank()) {
                return first.trim();
            }
        }
        return null;
    }

    private static String normalize(String ip) {
        return (ip == null || ip.isBlank()) ? "unknown" : ip.trim();
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
