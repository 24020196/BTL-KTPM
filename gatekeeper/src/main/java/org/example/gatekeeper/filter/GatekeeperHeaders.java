package org.example.gatekeeper.filter;

/**
 * Shared HTTP header names and exchange attribute keys for the edge gatekeeper.
 */
public final class GatekeeperHeaders {
    public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";
    public static final String HEADER_REAL_CLIENT_IP = "X-Real-Client-Ip";
    public static final String HEADER_FORWARDED_FOR = "X-Forwarded-For";
    public static final String HEADER_FORWARDED = "Forwarded";
    public static final String HEADER_GATEWAY_TIMESTAMP = "X-Gateway-Timestamp";
    public static final String HEADER_GATEWAY_SIGNATURE = "X-Gateway-Signature";
    public static final String HEADER_IDEMPOTENCY_KEY = "Idempotency-Key";

    public static final String ATTR_CLIENT_IP = "byteme.gatekeeper.clientIp";
    public static final String ATTR_CORRELATION_ID = "byteme.gatekeeper.correlationId";
    public static final String ATTR_USER_ROLE = "byteme.gatekeeper.userRole";

    private GatekeeperHeaders() {
    }
}
