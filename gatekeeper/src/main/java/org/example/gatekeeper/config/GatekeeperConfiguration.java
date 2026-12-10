package org.example.gatekeeper.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import org.example.gatekeeper.filter.EdgeBulkheadFilter;
import org.example.gatekeeper.filter.EdgeJwtVerificationFilter;
import org.example.gatekeeper.filter.EdgeRateLimitFilter;
import org.example.gatekeeper.filter.GatekeeperErrorWriter;
import org.example.gatekeeper.filter.HeaderSanitizationFilter;
import org.example.gatekeeper.filter.RequestBodySizeLimitFilter;
import org.example.gatekeeper.filter.TrustedForwardingFilter;
import org.example.gatekeeper.ratelimit.EdgeRateLimitStore;
import org.example.gatekeeper.ratelimit.InMemoryEdgeRateLimitStore;
import org.example.gatekeeper.ratelimit.RedisEdgeRateLimitStore;
import org.example.gatekeeper.security.GatewayHmacSigner;
import org.example.gatekeeper.security.PublicKeyJwtVerifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

/**
 * Wires edge security, rate-limit, sanitization, and trusted-forwarding filters for Gatekeeper.
 */
@Configuration
public class GatekeeperConfiguration {

    @Bean
    Clock gatekeeperClock() {
        return Clock.systemUTC();
    }

    @Bean
    GatekeeperErrorWriter gatekeeperErrorWriter(ObjectMapper objectMapper) {
        return new GatekeeperErrorWriter(objectMapper);
    }

    @Bean
    PublicKeyJwtVerifier publicKeyJwtVerifier(GatekeeperProperties properties, Clock clock) {
        GatekeeperProperties.Jwt jwt = properties.jwt();
        if (!jwt.enabled()) {
            return PublicKeyJwtVerifier.disabled(clock);
        }
        return PublicKeyJwtVerifier.fromPemFile(
                properties.publicKeyFile(),
                jwt.issuer(),
                jwt.audience(),
                clock);
    }

    @Bean
    GatewayHmacSigner gatewayHmacSigner(GatekeeperProperties properties, Clock clock) {
        return new GatewayHmacSigner(properties.sharedSecret(), clock);
    }

    @Bean
    EdgeRateLimitStore edgeRateLimitStore(
            GatekeeperProperties properties,
            Clock clock,
            ObjectProvider<ReactiveStringRedisTemplate> redisTemplateProvider) {
        InMemoryEdgeRateLimitStore inMemory = new InMemoryEdgeRateLimitStore(clock);
        GatekeeperProperties.RateLimit rateLimit = properties.rateLimit();
        if (rateLimit.redisEnabled()) {
            ReactiveStringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
            if (redisTemplate != null) {
                return new RedisEdgeRateLimitStore(
                        redisTemplate,
                        inMemory,
                        Duration.ofMillis(rateLimit.redisTimeoutMs()));
            }
        }
        return inMemory;
    }

    @Bean
    HeaderSanitizationFilter headerSanitizationFilter() {
        return new HeaderSanitizationFilter();
    }

    @Bean
    RequestBodySizeLimitFilter requestBodySizeLimitFilter(
            GatekeeperProperties properties,
            GatekeeperErrorWriter errorWriter) {
        return new RequestBodySizeLimitFilter(properties.maxBodyBytes(), errorWriter);
    }

    @Bean
    EdgeRateLimitFilter edgeRateLimitFilter(
            EdgeRateLimitStore store,
            GatekeeperProperties properties,
            GatekeeperErrorWriter errorWriter) {
        return new EdgeRateLimitFilter(store, properties.rateLimit(), errorWriter);
    }

    @Bean
    EdgeJwtVerificationFilter edgeJwtVerificationFilter(
            PublicKeyJwtVerifier jwtVerifier,
            GatekeeperErrorWriter errorWriter) {
        return new EdgeJwtVerificationFilter(jwtVerifier, errorWriter);
    }

    @Bean
    EdgeBulkheadFilter edgeBulkheadFilter(
            GatekeeperProperties properties,
            GatekeeperErrorWriter errorWriter,
            ObjectProvider<MeterRegistry> meterRegistryProvider) {
        return new EdgeBulkheadFilter(
                properties.bulkhead(),
                errorWriter,
                meterRegistryProvider.getIfAvailable());
    }

    @Bean
    TrustedForwardingFilter trustedForwardingFilter(GatewayHmacSigner signer) {
        return new TrustedForwardingFilter(signer);
    }
}
