package org.example.platform.resilience;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Azure Retry Pattern policy contract for transient DB conflicts outside @Transactional boundaries.
 */
@ConfigurationProperties(prefix = "byteme.retry")
public class RetryPolicyProperties {
    private int maxAttempts = 3;
    private long baseDelayMs = 50L;
    private long maxDelayMs = 500L;
    private double retryBudgetRatio = 0.20d;
    private boolean jitterEnabled = true;
    private long budgetWindowMs = 10_000L;
    private int minRetriesPerWindow = 10;
    private int opsMinRetriesPerWindow = 10;

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public long getBaseDelayMs() {
        return baseDelayMs;
    }

    public void setBaseDelayMs(long baseDelayMs) {
        this.baseDelayMs = baseDelayMs;
    }

    public long getMaxDelayMs() {
        return maxDelayMs;
    }

    public void setMaxDelayMs(long maxDelayMs) {
        this.maxDelayMs = maxDelayMs;
    }

    public double getRetryBudgetRatio() {
        return retryBudgetRatio;
    }

    public void setRetryBudgetRatio(double retryBudgetRatio) {
        this.retryBudgetRatio = retryBudgetRatio;
    }

    public boolean isJitterEnabled() {
        return jitterEnabled;
    }

    public void setJitterEnabled(boolean jitterEnabled) {
        this.jitterEnabled = jitterEnabled;
    }

    public long getBudgetWindowMs() {
        return budgetWindowMs;
    }

    public void setBudgetWindowMs(long budgetWindowMs) {
        this.budgetWindowMs = budgetWindowMs;
    }

    public int getMinRetriesPerWindow() {
        return minRetriesPerWindow;
    }

    public void setMinRetriesPerWindow(int minRetriesPerWindow) {
        this.minRetriesPerWindow = minRetriesPerWindow;
    }

    public int getOpsMinRetriesPerWindow() {
        return opsMinRetriesPerWindow;
    }

    public void setOpsMinRetriesPerWindow(int opsMinRetriesPerWindow) {
        this.opsMinRetriesPerWindow = opsMinRetriesPerWindow;
    }
}
