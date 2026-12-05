package org.example.platform.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.example.common.ApiError;
import org.example.shared.api.ErrorCodes;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Enforces IP-based rate limits on {@code POST /api/auth/token} and {@code POST /api/auth/register},
 * resolving the client IP via {@link ClientIpResolver} to prevent {@code X-Forwarded-For} spoofing.
 */
public final class LoginIpFilter extends OncePerRequestFilter {
    private static final String LOGIN_PATH = "/api/auth/token";
    private static final String REGISTER_PATH = "/api/auth/register";

    private final LoginRateLimiter limiter;
    private final ObjectMapper json;
    private final ClientIpResolver ipResolver;

    public LoginIpFilter(LoginRateLimiter limiter, ObjectMapper json) {
        this(limiter, json, ClientIpResolver.untrusted());
    }

    public LoginIpFilter(LoginRateLimiter limiter, ObjectMapper json, ClientIpResolver ipResolver) {
        this.limiter = Objects.requireNonNull(limiter, "limiter must not be null");
        this.json = Objects.requireNonNull(json, "json must not be null");
        this.ipResolver = Objects.requireNonNull(ipResolver, "ipResolver must not be null");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest r) {
        if (!"POST".equals(r.getMethod())) {
            return true;
        }
        String path = r.getServletPath();
        return !LOGIN_PATH.equals(path) && !REGISTER_PATH.equals(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest r, HttpServletResponse s, FilterChain chain)
            throws ServletException, IOException {
        String clientIp = ipResolver.resolve(r);
        try {
            if (REGISTER_PATH.equals(r.getServletPath())) {
                limiter.registerIp(clientIp);
            } else {
                limiter.ip(clientIp);
            }
        } catch (LoginRateLimiter.LimitExceeded e) {
            s.setStatus(429);
            s.setContentType("application/json");
            s.setHeader("Retry-After", Long.toString(e.retryAfter()));
            s.setHeader("Cache-Control", "no-store");
            String message = ErrorCodes.REGISTER_RATE_LIMITED.equals(e.code())
                    ? "Vượt giới hạn đăng ký."
                    : "Vượt giới hạn đăng nhập.";
            json.writeValue(s.getOutputStream(), new ApiError(429, e.code(), message, r.getRequestURI()));
            return;
        }
        chain.doFilter(r, s);
    }
}
