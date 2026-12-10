package org.example.gatekeeper.filter;

import java.util.Objects;
import java.util.Optional;
import org.example.gatekeeper.security.PublicKeyJwtVerifier;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Verifies RS256 Bearer JWTs at the edge using only {@code public.pem} before protected requests reach backend.
 */
public final class EdgeJwtVerificationFilter implements GlobalFilter, Ordered {
    public static final int ORDER = -200;
    private static final String BEARER_PREFIX = "Bearer ";

    private final PublicKeyJwtVerifier jwtVerifier;
    private final GatekeeperErrorWriter errorWriter;

    public EdgeJwtVerificationFilter(PublicKeyJwtVerifier jwtVerifier, GatekeeperErrorWriter errorWriter) {
        this.jwtVerifier = Objects.requireNonNull(jwtVerifier, "jwtVerifier must not be null");
        this.errorWriter = Objects.requireNonNull(errorWriter, "errorWriter must not be null");
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!jwtVerifier.isEnabled()) {
            return chain.filter(exchange);
        }
        HttpMethod method = exchange.getRequest().getMethod();
        String path = exchange.getRequest().getURI().getRawPath();
        if (isPublicEndpoint(method, path)) {
            return chain.filter(exchange);
        }
        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            return unauthorized(exchange);
        }
        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        Optional<String> role = jwtVerifier.verifyAndExtractRole(token);
        if (role.isEmpty()) {
            return unauthorized(exchange);
        }
        exchange.getAttributes().put(GatekeeperHeaders.ATTR_USER_ROLE, role.get());
        return chain.filter(exchange);
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        HttpHeaders extra = new HttpHeaders();
        extra.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return errorWriter.write(
                exchange,
                HttpStatus.UNAUTHORIZED,
                "UNAUTHENTICATED",
                "Cần token hợp lệ.",
                extra);
    }

    private static boolean isPublicEndpoint(HttpMethod method, String path) {
        if (method == null || path == null) {
            return false;
        }
        if (HttpMethod.POST.equals(method)
                && ("/api/auth/register".equals(path) || "/api/auth/token".equals(path))) {
            return true;
        }
        if (HttpMethod.GET.equals(method)) {
            if ("/api/foods".equals(path) || path.startsWith("/api/foods/")) {
                return true;
            }
            if ("/openapi.yaml".equals(path)
                    || "/swagger-ui.html".equals(path)
                    || path.startsWith("/swagger-ui/")
                    || "/v3/api-docs/swagger-config".equals(path)) {
                return true;
            }
            if ("/actuator/health".equals(path) || path.startsWith("/actuator/health/")) {
                return true;
            }
        }
        return false;
    }
}
