package org.example.platform.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.core.instrument.MeterRegistry;
import javax.sql.DataSource;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;

/**
 * Configures two isolated HikariCP pools wrapped behind {@link LazyConnectionDataSourceProxy}
 * so cache hits never borrow JDBC connections and {@code EMPLOYEE}/{@code ADMIN} traffic owns a dedicated pool.
 */
@Configuration
@EnableConfigurationProperties({BulkheadProperties.class, DataSourceProperties.class})
@ConditionalOnProperty(
        name = "byteme.bulkhead.datasource.dual-pool-enabled",
        havingValue = "true",
        matchIfMissing = true)
@Conditional(BulkheadDataSourceConfiguration.HasResolvedDatasourceUrlCondition.class)
public class BulkheadDataSourceConfiguration {

    @Bean
    DualPoolRegistry dualPoolRegistry(
            DataSourceProperties dataSourceProperties,
            BulkheadProperties bulkheadProperties,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            @Value("${spring.datasource.hikari.connection-init-sql:SET time_zone = '+00:00'}") String initSql) {
        BulkheadProperties.DataSource dsProps = bulkheadProperties.getDatasource();
        MeterRegistry meterRegistry = meterRegistryProvider.getIfAvailable();

        HikariDataSource publicPool = buildPool(
                dataSourceProperties,
                dsProps.getPublicPoolName(),
                Math.max(1, dsProps.getPublicMaxPoolSize()),
                Math.max(250L, dsProps.getConnectionTimeoutMs()),
                initSql,
                meterRegistry);

        HikariDataSource opsPool = buildPool(
                dataSourceProperties,
                dsProps.getOpsPoolName(),
                Math.max(1, dsProps.getOpsMaxPoolSize()),
                Math.max(250L, dsProps.getConnectionTimeoutMs()),
                initSql,
                meterRegistry);

        return new DualPoolRegistry(new DualPoolRoutingDataSource(publicPool, opsPool));
    }

    @Bean
    @Primary
    DataSource dataSource(DualPoolRegistry registry) {
        return new LazyConnectionDataSourceProxy(registry.routingDataSource());
    }

    /**
     * Activates dual-pool configuration only when {@code spring.datasource.url} resolves to a non-blank JDBC URL,
     * keeping WebMvcTest slices free of datasource initialization.
     */
    static final class HasResolvedDatasourceUrlCondition implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            try {
                String url = context.getEnvironment().getProperty("spring.datasource.url");
                return url != null && !url.isBlank() && !url.contains("${");
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
    }

    private static HikariDataSource buildPool(
            DataSourceProperties base,
            String poolName,
            int maxPoolSize,
            long connectionTimeoutMs,
            String initSql,
            MeterRegistry meterRegistry) {
        HikariConfig config = new HikariConfig();
        config.setPoolName(poolName);
        config.setJdbcUrl(base.determineUrl());
        config.setUsername(base.determineUsername());
        config.setPassword(base.determinePassword());
        config.setDriverClassName(base.determineDriverClassName());
        config.setMaximumPoolSize(maxPoolSize);
        config.setMinimumIdle(Math.min(2, maxPoolSize));
        config.setConnectionTimeout(connectionTimeoutMs);
        if (initSql != null && !initSql.isBlank()) {
            config.setConnectionInitSql(initSql);
        }
        if (meterRegistry != null) {
            config.setMetricRegistry(meterRegistry);
        }
        return new HikariDataSource(config);
    }

    /**
     * Non-DataSource holder so Spring sees strictly one primary {@link DataSource} bean
     * while managing lifecycle shutdown of both underlying HikariCP pools cleanly.
     */
    public static final class DualPoolRegistry implements DisposableBean {
        private final DualPoolRoutingDataSource routing;

        DualPoolRegistry(DualPoolRoutingDataSource routing) {
            this.routing = routing;
        }

        DualPoolRoutingDataSource routingDataSource() {
            return routing;
        }

        public HikariDataSource publicPool() {
            return routing.publicPool();
        }

        public HikariDataSource opsPool() {
            return routing.opsPool();
        }

        @Override
        public void destroy() {
            routing.destroy();
        }
    }
}
