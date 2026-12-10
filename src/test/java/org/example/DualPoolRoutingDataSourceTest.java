package org.example;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import javax.sql.DataSource;
import org.example.platform.config.BulkheadDataSourceConfiguration;
import org.example.platform.config.BulkheadDataSourceConfiguration.DualPoolRegistry;
import org.example.platform.config.DualPoolRoutingDataSource;
import org.example.platform.config.DualPoolRoutingDataSource.PoolLane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.mock.env.MockEnvironment;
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

    @Test
    void configurationBacksOffWithoutResolvedUrlOrWhenDisabled() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(BulkheadDataSourceConfiguration.class);

        runner.run(ctx -> {
            assertFalse(ctx.containsBean("dualPoolRegistry"));
            assertTrue(ctx.getBeansOfType(DataSource.class).isEmpty());
        });

        runner.withPropertyValues("spring.datasource.url=${DB_URL}")
                .run(ctx -> {
                    assertFalse(ctx.containsBean("dualPoolRegistry"));
                    assertTrue(ctx.getBeansOfType(DataSource.class).isEmpty());
                });

        runner.withPropertyValues(
                        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/starter",
                        "byteme.bulkhead.datasource.dual-pool-enabled=false")
                .run(ctx -> {
                    assertFalse(ctx.containsBean("dualPoolRegistry"));
                    assertTrue(ctx.getBeansOfType(DualPoolRegistry.class).isEmpty());
                });
    }

    @Test
    void datasourceUrlConditionMatchesOnlyResolvedJdbcUrls() throws Exception {
        var ctor = Class.forName(
                        BulkheadDataSourceConfiguration.class.getName() + "$HasResolvedDatasourceUrlCondition")
                .getDeclaredConstructor();
        ctor.setAccessible(true);
        var condition = (org.springframework.context.annotation.Condition) ctor.newInstance();
        AnnotatedTypeMetadata metadata = mock(AnnotatedTypeMetadata.class);

        ConditionContext missingCtx = mock(ConditionContext.class);
        when(missingCtx.getEnvironment()).thenReturn(new MockEnvironment());
        assertFalse(condition.matches(missingCtx, metadata));

        ConditionContext unresolvedCtx = mock(ConditionContext.class);
        when(unresolvedCtx.getEnvironment()).thenReturn(
                new MockEnvironment().withProperty("spring.datasource.url", "${DB_URL}"));
        assertFalse(condition.matches(unresolvedCtx, metadata));

        ConditionContext blankCtx = mock(ConditionContext.class);
        when(blankCtx.getEnvironment()).thenReturn(
                new MockEnvironment().withProperty("spring.datasource.url", "   "));
        assertFalse(condition.matches(blankCtx, metadata));

        ConditionContext validCtx = mock(ConditionContext.class);
        when(validCtx.getEnvironment()).thenReturn(
                new MockEnvironment().withProperty(
                        "spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/starter"));
        assertTrue(condition.matches(validCtx, metadata));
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
