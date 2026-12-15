package org.example.common;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import org.example.shared.api.ErrorCodes;
import org.example.shared.api.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientConnectionException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

@RestControllerAdvice
public class GlobalErrors {
    private static final Logger log = LoggerFactory.getLogger(GlobalErrors.class);
    private static final int MYSQL_LOCK_WAIT_TIMEOUT = 1205;
    private static final int MYSQL_DEADLOCK = 1213;
    private static final String SQLSTATE_SERIALIZATION_FAILURE = "40001";
    private static final int MAX_CAUSE_DEPTH = 10;
    private static final long DB_RETRY_AFTER_SECONDS = 1L;

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiError> business(BusinessException e, HttpServletRequest r) {
        int status = switch (e.type()) {
            case INVALID -> 400;
            case FORBIDDEN -> 403;
            case NOT_FOUND -> 404;
            case CONFLICT -> 409;
        };
        return error(r, status, e.code(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalid(MethodArgumentNotValidException e, HttpServletRequest r) {
        var fields = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new ApiError.FieldError(f.getField(), f.getDefaultMessage())).toList();
        return ResponseEntity.status(400).cacheControl(CacheControl.noStore())
                .body(new ApiError(400, "VALIDATION_ERROR", "Dữ liệu đầu vào không hợp lệ.", r.getRequestURI(), fields));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    ResponseEntity<ApiError> badRequest(HttpServletRequest r) {
        return error(r, 400, "VALIDATION_ERROR", "JSON hoặc tham số không hợp lệ.");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiError> notFound(HttpServletRequest r) {
        return error(r, 404, "NOT_FOUND", "Không tìm thấy tài nguyên.");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError> method(HttpServletRequest r) {
        return error(r, 405, "METHOD_NOT_ALLOWED", "Method không được hỗ trợ.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> integrity(DataIntegrityViolationException e, HttpServletRequest r) {
        log.warn("Vi phạm ràng buộc dữ liệu tại {}: {}", r.getRequestURI(), e.getMostSpecificCause().getMessage());
        return error(r, 409, ErrorCodes.CONFLICT, "Dữ liệu trùng hoặc vi phạm ràng buộc.");
    }

    // Phân tách rõ tranh chấp khóa, deadlock, timeout DB và cạn pool theo RFC 9110 + JSON code riêng.
    @ExceptionHandler({
            PessimisticLockingFailureException.class,
            PessimisticLockException.class,
            QueryTimeoutException.class,
            jakarta.persistence.QueryTimeoutException.class,
            LockTimeoutException.class,
            TransientDataAccessResourceException.class,
            CannotGetJdbcConnectionException.class,
            CannotCreateTransactionException.class
    })
    ResponseEntity<ApiError> databaseTransientOrOverload(Exception e, HttpServletRequest r) {
        DbErrorMapping mapping = classifyDbError(e);
        if (mapping != null) {
            return toDbErrorResponse(mapping, e, r);
        }
        return internal(e, r);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiError> media(HttpServletRequest r) {
        return error(r, 415, "UNSUPPORTED_MEDIA_TYPE", "Chỉ hỗ trợ application/json.");
    }

    @ExceptionHandler(ServiceUnavailableException.class)
    ResponseEntity<ApiError> serviceUnavailable(ServiceUnavailableException e, HttpServletRequest r) {
        return ResponseEntity.status(503)
                .header("Retry-After", Long.toString(e.retryAfterSeconds()))
                .cacheControl(CacheControl.noStore())
                .body(new ApiError(503, e.code(), e.getMessage(), r.getRequestURI()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> internal(Exception e, HttpServletRequest r) {
        DbErrorMapping mapping = classifyDbError(e);
        if (mapping != null) {
            return toDbErrorResponse(mapping, e, r);
        }
        log.error("Lỗi không xử lý tại {}", r.getRequestURI(), e);
        return error(r, 500, "INTERNAL_ERROR", "Đã xảy ra lỗi hệ thống.");
    }

    public static ResponseEntity<ApiError> error(HttpServletRequest r, int status, String code, String message) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(new ApiError(status, code, message, r.getRequestURI()));
    }

    private ResponseEntity<ApiError> toDbErrorResponse(DbErrorMapping mapping, Throwable e, HttpServletRequest r) {
        log.warn("{} [{}] tại {}: {}", mapping.logLabel(), mapping.code(), r.getRequestURI(), rootCauseSummary(e));
        if (mapping.status() == 503 || mapping.retryAfterSeconds() > 0L) {
            return ResponseEntity.status(mapping.status())
                    .header("Retry-After", Long.toString(mapping.retryAfterSeconds()))
                    .cacheControl(CacheControl.noStore())
                    .body(new ApiError(mapping.status(), mapping.code(), mapping.message(), r.getRequestURI()));
        }
        return error(r, mapping.status(), mapping.code(), mapping.message());
    }

    private static DbErrorMapping classifyDbError(Throwable throwable) {
        boolean deadlock = false;
        boolean lockTimeout = false;
        boolean queryTimeout = false;
        boolean poolExhausted = false;
        boolean transientResource = false;
        boolean pessimisticLock = false;

        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = throwable;
        for (int depth = 0; current != null && depth < MAX_CAUSE_DEPTH && visited.add(current); depth++) {
            if (current instanceof DeadlockLoserDataAccessException) {
                deadlock = true;
            } else if (current instanceof LockTimeoutException) {
                lockTimeout = true;
            } else if (current instanceof QueryTimeoutException
                    || current instanceof jakarta.persistence.QueryTimeoutException
                    || current instanceof SQLTimeoutException) {
                queryTimeout = true;
            } else if (current instanceof CannotGetJdbcConnectionException
                    || current instanceof CannotCreateTransactionException
                    || current instanceof SQLTransientConnectionException) {
                poolExhausted = true;
            } else if (current instanceof TransientDataAccessResourceException) {
                transientResource = true;
            } else if (current instanceof PessimisticLockingFailureException
                    || current instanceof PessimisticLockException) {
                pessimisticLock = true;
            }

            if (current instanceof SQLException sql) {
                int errorCode = sql.getErrorCode();
                if (errorCode == MYSQL_DEADLOCK || SQLSTATE_SERIALIZATION_FAILURE.equals(sql.getSQLState())) {
                    deadlock = true;
                } else if (errorCode == MYSQL_LOCK_WAIT_TIMEOUT) {
                    lockTimeout = true;
                }
            }
            current = current.getCause();
        }

        if (deadlock) {
            return new DbErrorMapping(409, ErrorCodes.DB_DEADLOCK, 0L,
                    "Phát hiện deadlock cơ sở dữ liệu, vui lòng thử lại.", "Deadlock DB");
        }
        if (lockTimeout) {
            return new DbErrorMapping(503, ErrorCodes.DB_LOCK_TIMEOUT, DB_RETRY_AFTER_SECONDS,
                    "Hết thời gian chờ khóa dữ liệu, vui lòng thử lại.", "Hết thời gian chờ khóa DB");
        }
        if (queryTimeout) {
            return new DbErrorMapping(503, ErrorCodes.DB_QUERY_TIMEOUT, DB_RETRY_AFTER_SECONDS,
                    "Hết thời gian thực thi truy vấn cơ sở dữ liệu, vui lòng thử lại.", "Hết thời gian truy vấn DB");
        }
        if (poolExhausted) {
            return new DbErrorMapping(503, ErrorCodes.DB_POOL_EXHAUSTED, DB_RETRY_AFTER_SECONDS,
                    "Hệ thống kết nối cơ sở dữ liệu đang quá tải, vui lòng thử lại.", "Cạn connection pool DB");
        }
        if (transientResource) {
            return new DbErrorMapping(503, ErrorCodes.DB_TRANSIENT_FAILURE, DB_RETRY_AFTER_SECONDS,
                    "Cơ sở dữ liệu tạm thời gián đoạn, vui lòng thử lại.", "Lỗi tài nguyên DB tạm thời");
        }
        if (pessimisticLock) {
            return new DbErrorMapping(409, ErrorCodes.CONCURRENT_UPDATE, 0L,
                    "Dữ liệu đang được cập nhật đồng thời, vui lòng thử lại.", "Tranh chấp khóa");
        }
        return null;
    }

    private static String rootCauseSummary(Throwable throwable) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable root = throwable;
        for (int depth = 0; root.getCause() != null && depth < MAX_CAUSE_DEPTH && visited.add(root); depth++) {
            root = root.getCause();
        }
        return root.getMessage() != null ? root.getMessage() : root.getClass().getSimpleName();
    }

    private record DbErrorMapping(int status, String code, long retryAfterSeconds, String message, String logLabel) {
    }
}
