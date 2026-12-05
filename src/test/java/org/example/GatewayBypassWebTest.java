package org.example;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.example.config.SecurityConfiguration;
import org.example.controller.AuthController;
import org.example.controller.FoodController;
import org.example.controller.OrderController;
import org.example.platform.security.ClientIpResolver;
import org.example.platform.security.LoginRateLimiter;
import org.example.service.FoodService;
import org.example.service.LoginService;
import org.example.service.MenuQueryService;
import org.example.service.OrderService;
import org.example.service.RegisterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({FoodController.class, AuthController.class, OrderController.class})
@ActiveProfiles("test")
@Import({SecurityConfiguration.class, GatewayBypassWebTest.GatewayTestConfig.class})
@TestPropertySource(properties = {
        "byteme.gateway.enforce-internal-auth=true",
        "byteme.gateway.trust-forwarded-headers=true"
})
class GatewayBypassWebTest {

    static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    static final String SECRET = "web-test-gateway-secret";

    @Autowired MockMvc http;
    @MockitoBean FoodService foods;
    @MockitoBean MenuQueryService menu;
    @MockitoBean LoginService loginService;
    @MockitoBean RegisterService registerService;
    @MockitoBean OrderService orderService;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean LoginRateLimiter limiter;

    @TestConfiguration
    static class GatewayTestConfig {
        @Bean
        ClientIpResolver clientIpResolver() {
            return new ClientIpResolver(true, SECRET, 60L, Clock.fixed(NOW, ZoneOffset.UTC));
        }
    }

    @Test
    void securityFilterChainsBlockDirectBypassAndAllowValidGatewaySignature() throws Exception {
        http.perform(get("/api/foods"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        http.perform(post("/api/orders").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        http.perform(post("/api/auth/token").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(menu, orderService, loginService, limiter);

        when(menu.getActiveFoods(null)).thenReturn(List.of());
        long ts = NOW.getEpochSecond();
        String clientIp = "203.0.113.55";
        http.perform(get("/api/foods")
                        .header(ClientIpResolver.HEADER_REAL_CLIENT_IP, clientIp)
                        .header(ClientIpResolver.HEADER_GATEWAY_TIMESTAMP, Long.toString(ts))
                        .header(ClientIpResolver.HEADER_GATEWAY_SIGNATURE,
                                ClientIpResolver.sign(SECRET, ts, "GET", "/api/foods", clientIp)))
                .andExpect(status().isOk());
        verify(menu).getActiveFoods(null);
    }
}
