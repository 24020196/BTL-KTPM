package org.example.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.example.service.AuthFailure;
import org.example.service.DuplicateAccountException;
import org.example.common.ApiError;
import org.example.common.GlobalErrors;
import org.example.platform.security.AuthenticationCapacityExceeded;
import org.example.platform.security.LoginRateLimiter;
import org.example.shared.api.ErrorCodes;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = AuthController.class)
public class AuthErrors {
    @ExceptionHandler(AuthFailure.class)
    ResponseEntity<ApiError> auth(AuthFailure e, HttpServletRequest r) {
        int status = switch (e.code()) {
            case "INVALID_CREDENTIALS" -> 401;
            case "ACCOUNT_NOT_ACTIVE" -> 403;
            default -> 400;
        };
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
            .body(new ApiError(status, e.code(), e.getMessage(), r.getRequestURI(), e.fields()));
    }

    @ExceptionHandler(DuplicateAccountException.class)
    ResponseEntity<ApiError> duplicate(HttpServletRequest r) {
        return GlobalErrors.error(r, 409, "ACCOUNT_CONFLICT", "Thông tin tài khoản đã được sử dụng.");
    }

    @ExceptionHandler(LoginRateLimiter.LimitExceeded.class)
    ResponseEntity<ApiError> quota(LoginRateLimiter.LimitExceeded e, HttpServletRequest r) {
        String message = ErrorCodes.REGISTER_RATE_LIMITED.equals(e.code())
                ? "Vượt giới hạn đăng ký."
                : "Vượt giới hạn đăng nhập.";
        return ResponseEntity.status(429).header("Retry-After", Long.toString(e.retryAfter())).cacheControl(CacheControl.noStore())
            .body(new ApiError(429, e.code(), message, r.getRequestURI()));
    }

    @ExceptionHandler(AuthenticationCapacityExceeded.class)
    ResponseEntity<ApiError> authBusy(AuthenticationCapacityExceeded e, HttpServletRequest r) {
        return ResponseEntity.status(503)
            .header("Retry-After", Long.toString(e.retryAfterSeconds()))
            .cacheControl(CacheControl.noStore())
            .body(new ApiError(503, e.code(), e.getMessage(), r.getRequestURI()));
    }
}
