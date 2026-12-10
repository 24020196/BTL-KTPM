package org.example.gatekeeper.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Verifies RS256 JWTs at the edge using only {@code public.pem}.
 */
public final class PublicKeyJwtVerifier {
    private static final Set<String> ALLOWED_ROLES = Set.of("CUSTOMER", "EMPLOYEE", "ADMIN");

    private final boolean enabled;
    private final RSAPublicKey publicKey;
    private final String issuer;
    private final String audience;
    private final Clock clock;

    private PublicKeyJwtVerifier(boolean enabled, RSAPublicKey publicKey, String issuer, String audience, Clock clock) {
        this.enabled = enabled;
        this.publicKey = publicKey;
        this.issuer = issuer;
        this.audience = audience;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public static PublicKeyJwtVerifier fromPemFile(String publicKeyFile, String issuer, String audience, Clock clock) {
        RSAPublicKey key = loadPublicKey(publicKeyFile);
        return new PublicKeyJwtVerifier(true, key, issuer, audience, clock);
    }

    public static PublicKeyJwtVerifier disabled(Clock clock) {
        return new PublicKeyJwtVerifier(false, null, "", "", clock);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean verify(String token) {
        if (!enabled) {
            return true;
        }
        return verifyAndExtractRole(token).isPresent();
    }

    public Optional<String> verifyAndExtractRole(String token) {
        if (!enabled) {
            return Optional.empty();
        }
        if (token == null || token.isBlank() || publicKey == null) {
            return Optional.empty();
        }
        try {
            Instant now = clock.instant();
            Jws<Claims> jws = Jwts.parser()
                    .verifyWith(publicKey)
                    .clock(() -> Date.from(now))
                    .clockSkewSeconds(0)
                    .build()
                    .parseSignedClaims(token);

            if (!"RS256".equals(jws.getHeader().getAlgorithm())) {
                return Optional.empty();
            }
            Claims claims = jws.getPayload();
            Date issuedAt = claims.getIssuedAt();
            Date expiration = claims.getExpiration();
            Date notBefore = claims.getNotBefore();
            if (issuedAt == null || expiration == null) {
                return Optional.empty();
            }
            Instant issued = issuedAt.toInstant();
            Instant expiry = expiration.toInstant();
            if (issued.isAfter(now) || !expiry.isAfter(issued) || !now.isBefore(expiry)) {
                return Optional.empty();
            }
            if (notBefore != null && now.isBefore(notBefore.toInstant())) {
                return Optional.empty();
            }
            String subject = claims.getSubject();
            if (subject == null || subject.isBlank()) {
                return Optional.empty();
            }
            if (!issuer.equals(claims.getIssuer())) {
                return Optional.empty();
            }
            Set<String> audiences = claims.getAudience();
            if (audiences == null || !audiences.contains(audience)) {
                return Optional.empty();
            }
            Object roleClaim = claims.get("role");
            if (roleClaim instanceof String role && ALLOWED_ROLES.contains(role)) {
                return Optional.of(role);
            }
            return Optional.empty();
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static RSAPublicKey loadPublicKey(String publicKeyFile) {
        try {
            String pem = Files.readString(Path.of(publicKeyFile))
                    .replaceAll("-----[^\\n]+-----", "")
                    .replaceAll("\\s", "");
            byte[] decoded = Base64.getDecoder().decode(pem);
            KeyFactory factory = KeyFactory.getInstance("RSA");
            return (RSAPublicKey) factory.generatePublic(new X509EncodedKeySpec(decoded));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load RSA public key from " + publicKeyFile, e);
        }
    }
}
