package org.example;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import org.example.platform.config.DualPoolRoutingDataSource;
import org.example.platform.config.DualPoolRoutingDataSource.PoolLane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class DualPoolRoutingDataSourceTest {

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void routesEmployeeAndAdminToOpsPoolAndOthersToPublicPool() {
        HikariDataSource publicPool = mock(HikariDataSource.class);
        HikariDataSource opsPool = mock(HikariDataSource.class);

        TestableRouting routing = new TestableRouting(publicPool, opsPool);

        SecurityContextHolder.clearContext();
        assertEquals(PoolLane.PUBLIC, routing.lookupKey());

        setRole("ROLE_CUSTOMER");
        assertEquals(PoolLane.PUBLIC, routing.lookupKey());

        setRole("ROLE_EMPLOYEE");
        assertEquals(PoolLane.OPS, routing.lookupKey());

        setRole("ROLE_ADMIN");
        assertEquals(PoolLane.OPS, routing.lookupKey());

        when(publicPool.isClosed()).thenReturn(false);
        when(opsPool.isClosed()).thenReturn(false);
        routing.destroy();
        verify(publicPool).close();
        verify(opsPool).close();
    }

    private static void setRole(String role) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        "user-1", "", List.of(new SimpleGrantedAuthority(role))));
    }

    private static final class TestableRouting extends DualPoolRoutingDataSource {
        TestableRouting(HikariDataSource publicPool, HikariDataSource opsPool) {
            super(publicPool, opsPool);
        }

        Object lookupKey() {
            return determineCurrentLookupKey();
        }
    }
}
