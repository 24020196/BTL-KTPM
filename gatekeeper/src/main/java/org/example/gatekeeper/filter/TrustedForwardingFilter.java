package org.example.gatekeeper.filter;

import java.util.Objects;
import org.example.gatekeeper.security.GatewayHmacSigner;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Stamps outbound requests to backend with trusted client IP, correlation ID, and HMAC-SHA256 gateway signature.
 */
public final class TrustedForwardingFilter implements GlobalFilter, Ordered {
    public static final int ORDER = -100;

    private final GatewayHmacSigner signer;

    public TrustedForwardingFilter(GatewayHmacSigner signer) {
        this.signer = Objects.requireNonNull(signer, "signer must not be null");
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String clientIp = exchange.getAttributeOrDefault(GatekeeperHeaders.ATTR_CLIENT_IP, "unknown");
        String correlationId = exchange.getAttributeOrDefault(GatekeeperHeaders.ATTR_CORRELATION_ID, "");
        HttpMethod httpMethod = exchange.getRequest().getMethod();
        String method = httpMethod == null ? "" : httpMethod.name();
        String path = exchange.getRequest().getURI().getRawPath();
        long timestamp = signer.currentEpochSeconds();
        String signature = signer.sign(timestamp, method, path, clientIp);

        ServerHttpRequest signed = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.set(GatekeeperHeaders.HEADER_CORRELATION_ID, correlationId);
                    headers.set(GatekeeperHeaders.HEADER_REAL_CLIENT_IP, clientIp);
                    headers.set(GatekeeperHeaders.HEADER_FORWARDED_FOR, clientIp);
                    if (!signature.isEmpty()) {
                        headers.set(GatekeeperHeaders.HEADER_GATEWAY_TIMESTAMP, Long.toString(timestamp));
                        headers.set(GatekeeperHeaders.HEADER_GATEWAY_SIGNATURE, signature);
                    }
                })
                .build();

        return chain.filter(exchange.mutate().request(signed).build());
    }
}
