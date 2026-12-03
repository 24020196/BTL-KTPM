package org.example.gatekeeper;

import org.example.gatekeeper.config.GatekeeperProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class GatekeeperApplicationTest {

    @Autowired
    ApplicationContext context;

    @Autowired
    GatekeeperProperties properties;

    @Test
    void contextLoadsWithoutDatabaseOrPrivateKey() {
        assertTrue(properties.publicKeyFile().endsWith("public.pem"));
        assertEquals("http://byteme-backend:8080", properties.backendUri());
        assertEquals(1_048_576L, properties.maxBodyBytes());
        assertFalse(context.containsBean("dataSource"));
        assertTrue(context.getEnvironment().getProperty("spring.datasource.url") == null);
    }
}
