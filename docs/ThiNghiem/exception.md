# Hướng dẫn Cập nhật Exception trên Nhánh Phase 1 để Thu nhận Bằng chứng Kiểm thử

> [← Quay lại README chính](../../README.md) | [Ghi chú Thực nghiệm (`note.md`)](./note.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Kịch bản TN1](./tn1-concurrency-retry-spec.md) | [Changelog TV1](../logs/tv1/changelog.md)

Tài liệu này hướng dẫn cập nhật **tầng ánh xạ ngoại lệ (`GlobalErrors` + `ErrorCodes`)** trên nhánh tách từ **Phase 1** (mốc `be5eb8a`) theo đúng quy trình thực chứng tại [note.md](./note.md#L23-L31), bảo đảm kết quả đo `k6` trên Base (Phase 1) và các vòng cải tiến Phase 2 dùng **cùng một chuẩn `(HTTP Status RFC 9110, JSON code)`** để không phán đoán nhầm nguyên nhân gốc.

---

## 1. Nguyên tắc Áp dụng trên Nhánh Phase 1

- **Giữ nguyên 100% logic Base cần kiểm chứng:** Tuyệt đối **không** thêm khóa bi quan (`PESSIMISTIC_WRITE`), Lock Ordering, `TransientRetryExecutor`, Cache-Aside Redis, Bulkhead, Load Shedding hay sửa bất kỳ lớp nào trong `org.example.service` / `org.example.repository` ở nhánh Phase 1.
- **Chỉ cập nhật lớp trình bày lỗi biên REST:** Tạo `ErrorCodes.java` (bản Phase 1) tại `org.example.shared.api` và cập nhật `GlobalErrors.java` tại `org.example.common` + thêm `GlobalErrorsTest.java`.
- **Tuân thủ `ArchitectureTest`:** `org.example.common` và `org.example.shared.api` nằm ngoài `org.example.service`, nên 5 luật ArchUnit trên nhánh Phase 1 vẫn pass 100%.
- **Không dùng `504` ở origin Backend:** Theo chuẩn HTTP **RFC 9110**, origin backend trả `409 Conflict` cho xung đột/ràng buộc/deadlock và `503 Service Unavailable` (kèm `Retry-After: 1`, `Cache-Control: no-store`) cho timeout/cạn kết nối DB; `504 Gateway Timeout` dành riêng cho proxy/gateway (`byteme-gatekeeper`).

---

## 2. Bảng Chuẩn `(HTTP Status, JSON code)` để Phân tích Bằng chứng

| HTTP Status | JSON `code` | Ngoại lệ nhận diện (trực tiếp hoặc cause chain ≤ 10 tầng) | Bằng chứng thu được ở vòng Base (Phase 1) |
| :---: | :--- | :--- | :--- |
| **`409`** | `INSUFFICIENT_STOCK`, `FOOD_UNAVAILABLE`, `INVALID_ORDER_TRANSITION`, `FOOD_NAME_CONFLICT` | `BusinessException` (`CONFLICT`) | Từ chối nghiệp vụ hợp lệ (tách khỏi lỗi kỹ thuật DB) |
| **`409`** | `ACCOUNT_CONFLICT` | `DuplicateAccountException` (`AuthErrors`) | Trùng email/SĐT khi đăng ký |
| **`409`** | **`CONFLICT`** | `DataIntegrityViolationException` | Chạm `UNIQUE`/`FK`, ví dụ tạo giỏ lần đầu trùng `uq_carts_user` khi Base chưa khóa `User → Cart` |
| **`409`** | **`DB_DEADLOCK`** | `DeadlockLoserDataAccessException`, hoặc `SQLException` mã `1213` / SQLState `40001` | Deadlock InnoDB khi các giao dịch khóa chéo nhau |
| **`409`** | **`CONCURRENT_UPDATE`** | `PessimisticLockingFailureException` (không kèm `1213`/`1205`), `jakarta.persistence.PessimisticLockException` | Xung đột khóa bi quan tổng quát |
| **`503`** *(+ `Retry-After: 1`)* | **`DB_LOCK_TIMEOUT`** | `jakarta.persistence.LockTimeoutException`, hoặc `SQLException` mã `1205` | Hết thời gian chờ khóa InnoDB (`innodb_lock_wait_timeout`) |
| **`503`** *(+ `Retry-After: 1`)* | **`DB_QUERY_TIMEOUT`** | Spring/JPA `QueryTimeoutException`, `java.sql.SQLTimeoutException` | Hết giờ truy vấn DB khi đọc/ghi nặng đánh thẳng MySQL |
| **`503`** *(+ `Retry-After: 1`)* | **`DB_POOL_EXHAUSTED`** | `CannotGetJdbcConnectionException`, `CannotCreateTransactionException`, `SQLTransientConnectionException` *(kể cả bọc trong `AccountPersistenceException`)* | Cạn HikariCP connection pool do mọi request đọc/auth đều giữ kết nối DB |
| **`503`** *(+ `Retry-After: 1`)* | **`DB_TRANSIENT_FAILURE`** | `TransientDataAccessResourceException` (khi cause không thuộc 4 nhóm trên) | Lỗi tài nguyên DB tạm thời khác |
| **`500`** | `INTERNAL_ERROR` | Ngoại lệ không thuộc các nhóm trên | Chỉ còn bug/sập ứng dụng thật |

---

## 3. Khác biệt của Nhánh Phase 1 (`be5eb8a`) so với Phase 2

Trên mốc `be5eb8a` (Phase 1), hai lớp Phase 2 dưới đây **chưa tồn tại**, vì vậy bản hướng dẫn bên dưới **không import** chúng:
- Chưa có `org.example.shared.api.ServiceUnavailableException` (không thêm `@ExceptionHandler(ServiceUnavailableException.class)` ở Phase 1).
- Chưa có `org.example.platform.resilience.TransientRetryExecutor` hay các mã Auth Bulkhead/RateLimit Phase 2 (`AUTH_BUSY`, `REGISTER_RATE_LIMITED`, `EDGE_RATE_LIMITED`).
- Đã có sẵn `org.example.service.AccountPersistenceException` (từ `MySqlAccountRepository`) bọc lỗi JDBC/JPA → handler `internal(...)` mới sẽ tự động phân loại xuyên qua wrapper này nhờ duyệt cause chain.

---

## 4. Hướng dẫn Cập nhật Từng File trên Nhánh Phase 1

### Bước 4.1 — `[NEW]` Tạo `src/main/java/org/example/shared/api/ErrorCodes.java`

```java
package org.example.shared.api;

/**
 * Shared HTTP error codes for Phase 1 evidence collection (aligned with Phase 2 RFC 9110 mapping).
 */
public final class ErrorCodes {
    // 409 Conflict
    public static final String CONFLICT = "CONFLICT";
    public static final String INSUFFICIENT_STOCK = "INSUFFICIENT_STOCK";
    public static final String FOOD_UNAVAILABLE = "FOOD_UNAVAILABLE";
    public static final String CONCURRENT_UPDATE = "CONCURRENT_UPDATE";
    public static final String DB_DEADLOCK = "DB_DEADLOCK";

    // 503 Service Unavailable
    public static final String DB_LOCK_TIMEOUT = "DB_LOCK_TIMEOUT";
    public static final String DB_QUERY_TIMEOUT = "DB_QUERY_TIMEOUT";
    public static final String DB_POOL_EXHAUSTED = "DB_POOL_EXHAUSTED";
    public static final String DB_TRANSIENT_FAILURE = "DB_TRANSIENT_FAILURE";

    private ErrorCodes() {
    }
}
```

### Bước 4.2 — `[MODIFY]` Cập nhật `src/main/java/org/example/common/GlobalErrors.java`

Thay toàn bộ nội dung `GlobalErrors.java` trên nhánh Phase 1 bằng bản sau (giữ nguyên mọi handler cũ của `be5eb8a` và bổ sung bộ phân loại cause-chain `classifyDbError`):

```java
package org.example.common;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import org.example.shared.api.ErrorCodes;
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
```

### Bước 4.3 — `[NEW]` Thêm bài test xác minh `src/test/java/org/example/GlobalErrorsTest.java`

Sao chép trực tiếp [GlobalErrorsTest.java](../../src/test/java/org/example/GlobalErrorsTest.java) từ nhánh Phase 2 sang nhánh Phase 1 (file test này chỉ phụ thuộc `GlobalErrors`, `AccountPersistenceException` và `ErrorCodes`, tương thích 100% với `be5eb8a`).

---

## 5. Kiểm chứng & Thu thập Bằng chứng trên Nhánh Phase 1

1. **Xác nhận không sửa nhầm nghiệp vụ Base:**
   ```powershell
   git diff --stat be5eb8a -- src/main/java/org/example/service src/main/java/org/example/repository
   ```
   *(Kỳ vọng: không có bất kỳ dòng diff nào.)*
2. **Chạy test kiểm chứng trên nhánh Phase 1:**
   ```powershell
   .\mvnw.cmd test "-Dtest=ArchitectureTest,GlobalErrorsTest,OrderWebTest,FoodCartSecurityTest"
   ```
   *(Hoặc chạy full `.\mvnw.cmd test` khi Docker đang bật.)*
3. **Đóng gói JAR Phase 1 có gắn bộ phân loại lỗi để đưa lên Kaggle:**
   ```powershell
   .\mvnw.cmd clean package -DskipTests
   ```
4. **Đếm tách bạch theo `(status, body.code)` trong `k6`** để khẳng định nguyên nhân trước khi áp dụng từng design pattern:
   ```javascript
   let errCode = '';
   try { errCode = res.json('code') || ''; } catch (_) {}
   // Ví dụ phân loại: 409:CONFLICT | 409:DB_DEADLOCK | 409:CONCURRENT_UPDATE
   //                   503:DB_LOCK_TIMEOUT | 503:DB_QUERY_TIMEOUT | 503:DB_POOL_EXHAUSTED | 500:INTERNAL_ERROR
   ```
