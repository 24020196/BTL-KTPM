package org.example.platform.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.example.common.ApiError;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects direct requests that bypass the edge Gatekeeper when {@code byteme.gateway.enforce-internal-auth=true}.
 * Enforced across all routes including {@code /actuator/health/**}.
 */
public final class InternalGatewayFilter extends OncePerRequestFilter {
    private final boolean enforceInternalAuth;
    private final ClientIpResolver clientIpResolver;
    private final ObjectMapper json;

    public InternalGatewayFilter(
            boolean enforceInternalAuth,
            ClientIpResolver clientIpResolver,
            ObjectMapper json) {
        this.enforceInternalAuth = enforceInternalAuth;
        this.clientIpResolver = Objects.requireNonNull(clientIpResolver, "clientIpResolver must not be null");
        this.json = Objects.requireNonNull(json, "json must not be null");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (!enforceInternalAuth || clientIpResolver.hasValidGatewaySignature(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.setHeader("Cache-Control", "no-store");
        json.writeValue(
                response.getOutputStream(),
                new ApiError(
                        HttpServletResponse.SC_FORBIDDEN,
                        "FORBIDDEN",
                        "Yêu cầu phải đi qua Gatekeeper hợp lệ.",
                        request.getRequestURI()));
    }
}
