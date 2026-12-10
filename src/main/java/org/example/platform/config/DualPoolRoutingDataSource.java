package org.example.platform.config;

import com.zaxxer.hikari.HikariDataSource;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Routes JDBC connection acquisition between {@code PUBLIC} (customer/anonymous) and {@code OPS}
 * ({@code EMPLOYEE}/{@code ADMIN}) HikariCP pools so customer bursts cannot exhaust staff DB slots.
 */
public class DualPoolRoutingDataSource extends AbstractRoutingDataSource implements DisposableBean {
    public enum PoolLane {
        PUBLIC,
        OPS
    }

    private final HikariDataSource publicPool;
    private final HikariDataSource opsPool;

    public DualPoolRoutingDataSource(HikariDataSource publicPool, HikariDataSource opsPool) {
        this.publicPool = Objects.requireNonNull(publicPool, "publicPool must not be null");
        this.opsPool = Objects.requireNonNull(opsPool, "opsPool must not be null");
        setTargetDataSources(Map.of(PoolLane.PUBLIC, publicPool, PoolLane.OPS, opsPool));
        setDefaultTargetDataSource(publicPool);
        afterPropertiesSet();
    }

    @Override
    protected Object determineCurrentLookupKey() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getAuthorities() != null) {
            for (GrantedAuthority authority : auth.getAuthorities()) {
                String role = authority.getAuthority();
                if ("ROLE_EMPLOYEE".equals(role) || "ROLE_ADMIN".equals(role)) {
                    return PoolLane.OPS;
                }
            }
        }
        return PoolLane.PUBLIC;
    }

    public HikariDataSource publicPool() {
        return publicPool;
    }

    public HikariDataSource opsPool() {
        return opsPool;
    }

    @Override
    public void destroy() {
        if (!publicPool.isClosed()) {
            publicPool.close();
        }
        if (!opsPool.isClosed()) {
            opsPool.close();
        }
    }
}
