package org.example.platform.config;
import java.nio.file.*;
import java.security.*;
import java.security.interfaces.*;
import java.security.spec.*;
import java.time.Clock;
import java.util.Base64;
import com.nimbusds.jose.jwk.RSAKey;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.example.dto.*;
import org.example.repository.AccountRepository;
import org.example.service.*;
import org.example.platform.security.*;
@Configuration
public class AdapterConfiguration {
    @Bean Clock clock() { return Clock.systemUTC(); }
    @Bean PasswordHasher passwordHasher(
            @Value("${auth.bcrypt.max-concurrent:8}") int maxConcurrent,
            @Value("${auth.bcrypt.retry-after-seconds:2}") long retryAfterSeconds,
            ObjectProvider<MeterRegistry> meterRegistryProvider) {
        return new BulkheadPasswordHasher(
                new BCryptPasswordHasher(),
                maxConcurrent,
                retryAfterSeconds,
                meterRegistryProvider.getIfAvailable());
    }
    @Bean RSAKey rsaKey(@Value("${auth.private-key-file}") String privateFile,@Value("${auth.public-key-file}") String publicFile) throws Exception {
        var factory=KeyFactory.getInstance("RSA");
        var pub=(RSAPublicKey)factory.generatePublic(new X509EncodedKeySpec(pem(publicFile)));
        var priv=(RSAPrivateKey)factory.generatePrivate(new PKCS8EncodedKeySpec(pem(privateFile)));
        if(!pub.getModulus().equals(priv.getModulus())) throw new IllegalArgumentException("Cặp khóa RSA không khớp");
        return new RSAKey.Builder(pub).privateKey(priv).build();
    }
    private static byte[] pem(String file) throws Exception {
        return Base64.getDecoder().decode(Files.readString(Path.of(file)).replaceAll("-----[^\\n]+-----","").replaceAll("\\s",""));
    }
    @Bean TokenIssuer tokenIssuer(
            RSAKey key,
            Clock clock,
            @Value("${auth.ttl-seconds}") long ttl,
            @Value("${auth.staff-ttl-seconds:28800}") long staffTtl) {
        return new LocalRsaTokenIssuer(key, clock, ttl, staffTtl);
    }
    @Bean JwtDecoder jwtDecoder(RSAKey key,Clock clock) throws Exception {
        var decoder=NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).signatureAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(jwt->{
            try {
                var issued=jwt.getIssuedAt();var expiry=jwt.getExpiresAt();var now=clock.instant();
                if(issued==null || expiry==null || issued.isAfter(now) || !expiry.isAfter(issued) || !now.isBefore(expiry)
                   || jwt.getSubject()==null || jwt.getSubject().isBlank()
                   || !LocalRsaTokenIssuer.ISSUER.equals(jwt.getClaimAsString("iss"))
                   || !jwt.getAudience().contains(LocalRsaTokenIssuer.AUDIENCE)
                   || (jwt.getNotBefore()!=null && now.isBefore(jwt.getNotBefore()))) throw new IllegalArgumentException();
                org.example.shared.api.Role.valueOf(jwt.getClaimAsString("role"));
                return OAuth2TokenValidatorResult.success();
            } catch(RuntimeException e) { return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token","JWT không hợp lệ",null)); }
        });return decoder;
    }
    @Bean ClientIpResolver clientIpResolver(
            Clock clock,
            @Value("${byteme.gateway.trust-forwarded-headers:false}") boolean trustForwardedHeaders,
            @Value("${byteme.gateway.shared-secret:}") String sharedSecret,
            @Value("${byteme.gateway.signature-max-skew-seconds:60}") long maxSkewSeconds) {
        return new ClientIpResolver(trustForwardedHeaders, sharedSecret, maxSkewSeconds, clock);
    }

    @Bean RateLimitStore rateLimitStore(
            Clock clock,
            @Value("${byteme.rate-limit.redis-enabled:false}") boolean redisEnabled,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        InMemoryRateLimitStore inMemory = new InMemoryRateLimitStore(clock);
        if (redisEnabled) {
            StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
            if (redisTemplate != null) {
                return new RedisRateLimitStore(redisTemplate, inMemory);
            }
        }
        return inMemory;
    }

    @Bean LoginRateLimiter loginRateLimiter(
            RateLimitStore store,
            @Value("${auth.login.email-limit}") int email,
            @Value("${auth.login.ip-limit}") int ip,
            @Value("${auth.register.ip-limit:30}") int registerIp,
            @Value("${auth.login.window-seconds}") long window,
            ObjectProvider<MeterRegistry> meterRegistryProvider) {
        return new LoginRateLimiter(store, email, ip, registerIp, window, meterRegistryProvider.getIfAvailable());
    }
}
