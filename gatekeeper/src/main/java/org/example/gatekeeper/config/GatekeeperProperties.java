package org.example.gatekeeper.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Edge gatekeeper settings. Intentionally holds only public.pem and backend URI (never private.pem or DB_*).
 */
@ConfigurationProperties(prefix = "gatekeeper")
public record GatekeeperProperties(
        String publicKeyFile,
        String backendUri,
        long maxBodyBytes) {

    public GatekeeperProperties {
        if (publicKeyFile == null || publicKeyFile.isBlank()) {
            publicKeyFile = "/run/auth/public.pem";
        }
        if (backendUri == null || backendUri.isBlank()) {
            backendUri = "http://byteme-backend:8080";
        }
        if (maxBodyBytes <= 0) {
            maxBodyBytes = 1_048_576L;
        }
    }
}
