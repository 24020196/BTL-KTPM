package org.example.platform.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for role-aware traffic lane bulkheads and dual HikariCP pools.
 */
@ConfigurationProperties(prefix = "byteme.bulkhead")
public class BulkheadProperties {
    private Lanes lanes = new Lanes();
    private DataSource datasource = new DataSource();

    public Lanes getLanes() {
        return lanes;
    }

    public void setLanes(Lanes lanes) {
        this.lanes = lanes != null ? lanes : new Lanes();
    }

    public DataSource getDatasource() {
        return datasource;
    }

    public void setDatasource(DataSource datasource) {
        this.datasource = datasource != null ? datasource : new DataSource();
    }

    public static class Lanes {
        private boolean enabled = true;
        private int searchMaxInFlight = 20;
        private int customerWriteMaxInFlight = 50;
        private long retryAfterSeconds = 2L;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getSearchMaxInFlight() {
            return searchMaxInFlight;
        }

        public void setSearchMaxInFlight(int searchMaxInFlight) {
            this.searchMaxInFlight = searchMaxInFlight;
        }

        public int getCustomerWriteMaxInFlight() {
            return customerWriteMaxInFlight;
        }

        public void setCustomerWriteMaxInFlight(int customerWriteMaxInFlight) {
            this.customerWriteMaxInFlight = customerWriteMaxInFlight;
        }

        public long getRetryAfterSeconds() {
            return retryAfterSeconds;
        }

        public void setRetryAfterSeconds(long retryAfterSeconds) {
            this.retryAfterSeconds = retryAfterSeconds;
        }
    }

    public static class DataSource {
        private boolean dualPoolEnabled = true;
        private int publicMaxPoolSize = 20;
        private int opsMaxPoolSize = 8;
        private long connectionTimeoutMs = 2500L;
        private String publicPoolName = "byteme-public-pool";
        private String opsPoolName = "byteme-ops-pool";

        public boolean isDualPoolEnabled() {
            return dualPoolEnabled;
        }

        public void setDualPoolEnabled(boolean dualPoolEnabled) {
            this.dualPoolEnabled = dualPoolEnabled;
        }

        public int getPublicMaxPoolSize() {
            return publicMaxPoolSize;
        }

        public void setPublicMaxPoolSize(int publicMaxPoolSize) {
            this.publicMaxPoolSize = publicMaxPoolSize;
        }

        public int getOpsMaxPoolSize() {
            return opsMaxPoolSize;
        }

        public void setOpsMaxPoolSize(int opsMaxPoolSize) {
            this.opsMaxPoolSize = opsMaxPoolSize;
        }

        public long getConnectionTimeoutMs() {
            return connectionTimeoutMs;
        }

        public void setConnectionTimeoutMs(long connectionTimeoutMs) {
            this.connectionTimeoutMs = connectionTimeoutMs;
        }

        public String getPublicPoolName() {
            return publicPoolName;
        }

        public void setPublicPoolName(String publicPoolName) {
            this.publicPoolName = publicPoolName;
        }

        public String getOpsPoolName() {
            return opsPoolName;
        }

        public void setOpsPoolName(String opsPoolName) {
            this.opsPoolName = opsPoolName;
        }
    }
}
