package org.example;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;
import org.example.common.GlobalErrors;
import org.example.service.AccountPersistenceException;
import org.example.shared.api.ErrorCodes;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientConnectionException;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalErrorsTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FaultyController())
            .setControllerAdvice(new GlobalErrors())
            .build();

    @Test
    void mapsDeadlockErrorsTo409DbDeadlockWithoutRetryAfter() throws Exception {
        for (String path : new String[]{"/test/deadlock-spring", "/test/deadlock-mysql-1213"}) {
            mvc.perform(get(path))
                    .andExpect(status().isConflict())
                    .andExpect(header().doesNotExist("Retry-After"))
                    .andExpect(header().string("Cache-Control", containsString("no-store")))
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.code").value(ErrorCodes.DB_DEADLOCK));
        }
    }

    @Test
    void mapsLockTimeoutErrorsTo503DbLockTimeoutWithRetryAfter() throws Exception {
        for (String path : new String[]{"/test/lock-timeout-jpa", "/test/lock-timeout-mysql-1205"}) {
            mvc.perform(get(path))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(header().string("Cache-Control", containsString("no-store")))
                    .andExpect(jsonPath("$.status").value(503))
                    .andExpect(jsonPath("$.code").value(ErrorCodes.DB_LOCK_TIMEOUT));
        }
    }

    @Test
    void mapsQueryTimeoutErrorsTo503DbQueryTimeoutWithRetryAfter() throws Exception {
        for (String path : new String[]{"/test/query-timeout-spring", "/test/query-timeout-jpa", "/test/query-timeout-sql"}) {
            mvc.perform(get(path))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(header().string("Cache-Control", containsString("no-store")))
                    .andExpect(jsonPath("$.status").value(503))
                    .andExpect(jsonPath("$.code").value(ErrorCodes.DB_QUERY_TIMEOUT));
        }
    }

    @Test
    void mapsPoolExhaustedErrorsIncludingWrappedCausesTo503DbPoolExhausted() throws Exception {
        for (String path : new String[]{"/test/pool-jdbc", "/test/pool-tx", "/test/pool-transient-hikari", "/test/pool-account-wrapper"}) {
            mvc.perform(get(path))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(header().string("Cache-Control", containsString("no-store")))
                    .andExpect(jsonPath("$.status").value(503))
                    .andExpect(jsonPath("$.code").value(ErrorCodes.DB_POOL_EXHAUSTED));
        }
    }

    @Test
    void mapsPureTransientResourceTo503DbTransientFailure() throws Exception {
        mvc.perform(get("/test/transient-pure"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.code").value(ErrorCodes.DB_TRANSIENT_FAILURE));
    }

    @Test
    void mapsGenericPessimisticLockAndDataIntegrityTo409WithDistinctCodes() throws Exception {
        for (String path : new String[]{"/test/pessimistic-spring", "/test/pessimistic-jpa", "/test/pessimistic-wrapped"}) {
            mvc.perform(get(path))
                    .andExpect(status().isConflict())
                    .andExpect(header().doesNotExist("Retry-After"))
                    .andExpect(header().string("Cache-Control", containsString("no-store")))
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.code").value(ErrorCodes.CONCURRENT_UPDATE));
        }

        mvc.perform(get("/test/integrity"))
                .andExpect(status().isConflict())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value(ErrorCodes.CONFLICT));
    }

    @Test
    void keepsNonDatabaseUnhandledExceptionsAs500InternalError() throws Exception {
        mvc.perform(get("/test/unhandled"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().doesNotExist("Retry-After"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }

    @RestController
    static class FaultyController {
        @GetMapping("/test/deadlock-spring")
        String deadlockSpring() {
            throw new DeadlockLoserDataAccessException("Deadlock found", new SQLException("Deadlock", "40001", 1213));
        }

        @GetMapping("/test/deadlock-mysql-1213")
        String deadlockMysql1213() {
            throw new CannotAcquireLockException("Lock error", new SQLException("Deadlock found when trying to get lock", "40001", 1213));
        }

        @GetMapping("/test/lock-timeout-jpa")
        String lockTimeoutJpa() {
            throw new LockTimeoutException("Lock timeout");
        }

        @GetMapping("/test/lock-timeout-mysql-1205")
        String lockTimeoutMysql1205() {
            throw new PessimisticLockingFailureException("Lock wait", new SQLException("Lock wait timeout exceeded", "HY000", 1205));
        }

        @GetMapping("/test/query-timeout-spring")
        String queryTimeoutSpring() {
            throw new QueryTimeoutException("Query timed out");
        }

        @GetMapping("/test/query-timeout-jpa")
        String queryTimeoutJpa() {
            throw new jakarta.persistence.QueryTimeoutException("JPA query timed out");
        }

        @GetMapping("/test/query-timeout-sql")
        String queryTimeoutSql() {
            throw new RuntimeException("Wrapped timeout", new SQLTimeoutException("Statement cancelled due to timeout"));
        }

        @GetMapping("/test/pool-jdbc")
        String poolJdbc() {
            throw new CannotGetJdbcConnectionException("Failed to obtain JDBC Connection");
        }

        @GetMapping("/test/pool-tx")
        String poolTx() {
            throw new CannotCreateTransactionException("Could not open JPA EntityManager for transaction");
        }

        @GetMapping("/test/pool-transient-hikari")
        String poolTransientHikari() {
            throw new TransientDataAccessResourceException(
                    "Connection acquisition failed",
                    new SQLTransientConnectionException("HikariPool-1 - Connection is not available, request timed out"));
        }

        @GetMapping("/test/pool-account-wrapper")
        String poolAccountWrapper() {
            throw new AccountPersistenceException(
                    new TransientDataAccessResourceException(
                            "Connection acquisition failed",
                            new SQLTransientConnectionException("HikariPool-1 - Connection is not available")));
        }

        @GetMapping("/test/transient-pure")
        String transientPure() {
            throw new TransientDataAccessResourceException("Temporary DB resource failure");
        }

        @GetMapping("/test/pessimistic-spring")
        String pessimisticSpring() {
            throw new PessimisticLockingFailureException("Generic lock conflict");
        }

        @GetMapping("/test/pessimistic-jpa")
        String pessimisticJpa() {
            throw new PessimisticLockException("JPA lock conflict");
        }

        @GetMapping("/test/pessimistic-wrapped")
        String pessimisticWrapped() {
            throw new RuntimeException("Outer", new PessimisticLockException("Wrapped JPA lock conflict"));
        }

        @GetMapping("/test/integrity")
        String integrity() {
            throw new DataIntegrityViolationException("Duplicate entry");
        }

        @GetMapping("/test/unhandled")
        String unhandled() {
            throw new IllegalStateException("Unexpected bug");
        }
    }
}
