package org.example.gatekeeper.filter;

import java.util.Objects;
import org.example.gatekeeper.config.GatekeeperProperties;
import org.example.gatekeeper.ratelimit.EdgeRateLimitStore;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Applies edge IP rate limiting on auth and search endpoints using shared key contract {@code byteme:rl:ip:{route}:{ip}}.
 */
public final class EdgeRateLimitFilter implements GlobalFilter, Ordered {
    public static final int ORDER = -300;
    private static final String CODE_EDGE_RATE_LIMITED = "EDGE_RATE_LIMITED";

    private final EdgeRateLimitStore store;
    private final GatekeeperProperties.RateLimit config;
    private final GatekeeperErrorWriter errorWriter;

    public EdgeRateLimitFilter(
            EdgeRateLimitStore store,
            GatekeeperProperties.RateLimit config,
            GatekeeperErrorWriter errorWriter) {
        this.store = Objects.requireNonNull(store, "store must not be null");
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.errorWriter = Objects.requireNonNull(errorWriter, "errorWriter must not be null");
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!config.enabled()) {
            return chain.filter(exchange);
        }
        HttpMethod method = exchange.getRequest().getMethod();
        String path = exchange.getRequest().getURI().getRawPath();
        Rule rule = matchRule(method, path);
        if (rule == null) {
            return chain.filter(exchange);
        }
        String clientIp = exchange.getAttributeOrDefault(GatekeeperHeaders.ATTR_CLIENT_IP, "unknown");
        String redisKey = "byteme:rl:ip:" + rule.route() + ":" + clientIp;
        return store.checkAndIncrement(redisKey, rule.limit(), rule.windowSeconds())
                .flatMap(decision -> {
                    if (decision.allowed()) {
                        return chain.filter(exchange);
                    }
                    HttpHeaders extra = new HttpHeaders();
                    extra.set(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1L, decision.retryAfterSeconds())));
                    return errorWriter.write(
                            exchange,
                            HttpStatus.TOO_MANY_REQUESTS,
                            CODE_EDGE_RATE_LIMITED,
                            "Gửi quá nhiều yêu cầu tới cổng biên, vui lòng thử lại sau.",
                            extra);
                });
    }

    private Rule matchRule(HttpMethod method, String path) {
        if (method == null || path == null) {
            return null;
        }
        if (HttpMethod.POST.equals(method) && "/api/auth/token".equals(path)) {
            return new Rule("edge-login", config.loginIpLimit(), config.loginWindowSeconds());
        }
        if (HttpMethod.POST.equals(method) && "/api/auth/register".equals(path)) {
            return new Rule("edge-register", config.registerIpLimit(), config.registerWindowSeconds());
        }
        if (HttpMethod.GET.equals(method) && "/api/foods/search".equals(path)) {
            return new Rule("edge-search", config.searchIpLimit(), config.searchWindowSeconds());
        }
        return null;
    }

    private record Rule(String route, int limit, long windowSeconds) {
    }
}
