package org.example.gatekeeper;

import org.example.gatekeeper.config.GatekeeperProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Edge gateway entrypoint for ByteMe Phase 2.
 */
@SpringBootApplication
@EnableConfigurationProperties(GatekeeperProperties.class)
public class GatekeeperApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatekeeperApplication.class, args);
    }
}
