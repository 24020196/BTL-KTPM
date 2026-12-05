package org.example.gatekeeper.filter;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.UUID;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Strips spoofable internal/forwarding headers from untrusted clients and captures real socket IP
 * plus a fresh correlation ID.
 */
public final class HeaderSanitizationFilter implements GlobalFilter, Ordered {
    public static final int ORDER = -500;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String clientIp = resolveRemoteIp(exchange.getRequest());
        String correlationId = UUID.randomUUID().toString();

        exchange.getAttributes().put(GatekeeperHeaders.ATTR_CLIENT_IP, clientIp);
        exchange.getAttributes().put(GatekeeperHeaders.ATTR_CORRELATION_ID, correlationId);
        exchange.getResponse().getHeaders().set(GatekeeperHeaders.HEADER_CORRELATION_ID, correlationId);

        ServerHttpRequest sanitized = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(GatekeeperHeaders.HEADER_GATEWAY_SIGNATURE);
                    headers.remove(GatekeeperHeaders.HEADER_GATEWAY_TIMESTAMP);
                    headers.remove(GatekeeperHeaders.HEADER_CORRELATION_ID);
                    headers.remove(GatekeeperHeaders.HEADER_REAL_CLIENT_IP);
                    headers.remove(GatekeeperHeaders.HEADER_FORWARDED_FOR);
                    headers.remove(GatekeeperHeaders.HEADER_FORWARDED);
                })
                .build();

        return chain.filter(exchange.mutate().request(sanitized).build());
    }

    private static String resolveRemoteIp(ServerHttpRequest request) {
        InetSocketAddress remote = request.getRemoteAddress();
        if (remote == null) {
            return "unknown";
        }
        InetAddress address = remote.getAddress();
        if (address != null && address.getHostAddress() != null && !address.getHostAddress().isBlank()) {
            return address.getHostAddress();
        }
        String host = remote.getHostString();
        return (host == null || host.isBlank()) ? "unknown" : host.trim();
    }
}
