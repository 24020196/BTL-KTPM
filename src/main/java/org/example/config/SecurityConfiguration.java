package org.example.config;
import java.util.List;
import org.springframework.http.HttpMethod;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.example.platform.config.BulkheadProperties;
import org.example.platform.security.*;
import org.example.platform.web.LoadSheddingFilter;
import org.example.platform.web.TrafficLaneBulkheadFilter;
import org.example.common.ApiError;
import org.example.shared.api.Role;
import org.example.shared.api.AuthenticatedUser;
@Configuration
public class SecurityConfiguration {
    @Bean @Order(1) SecurityFilterChain publicAuth(
            HttpSecurity http,
            LoginRateLimiter limiter,
            ObjectMapper json,
            ObjectProvider<ClientIpResolver> ipResolverProvider,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            @Value("${byteme.gateway.enforce-internal-auth:false}") boolean enforceInternalAuth,
            @Value("${byteme.load-shedding.auth-max-in-flight:16}") int authMaxInFlight,
            @Value("${byteme.load-shedding.retry-after-seconds:2}") long loadSheddingRetryAfter) throws Exception {
        ClientIpResolver ipResolver = ipResolverProvider.getIfAvailable(ClientIpResolver::untrusted);
        InternalGatewayFilter internalGatewayFilter = new InternalGatewayFilter(enforceInternalAuth, ipResolver, json);
        LoadSheddingFilter loadSheddingFilter = new LoadSheddingFilter(
                authMaxInFlight, loadSheddingRetryAfter, json, meterRegistryProvider.getIfAvailable());
        LoginIpFilter loginIpFilter = new LoginIpFilter(limiter, json, ipResolver);
        return http.securityMatcher("/api/auth/register","/api/auth/token")
          .csrf(csrf->csrf.disable()).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
          .authorizeHttpRequests(auth->auth.anyRequest().permitAll())
          .addFilterBefore(internalGatewayFilter, UsernamePasswordAuthenticationFilter.class)
          .addFilterAfter(loadSheddingFilter, InternalGatewayFilter.class)
          .addFilterAfter(loginIpFilter, LoadSheddingFilter.class).build();
    }
    @Bean @Order(2) SecurityFilterChain protectedApi(
            HttpSecurity http,
            ObjectMapper json,
            ObjectProvider<ClientIpResolver> ipResolverProvider,
            ObjectProvider<BulkheadProperties> bulkheadPropertiesProvider,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            @Value("${byteme.gateway.enforce-internal-auth:false}") boolean enforceInternalAuth) throws Exception {
        ClientIpResolver ipResolver = ipResolverProvider.getIfAvailable(ClientIpResolver::untrusted);
        InternalGatewayFilter internalGatewayFilter = new InternalGatewayFilter(enforceInternalAuth, ipResolver, json);
        BulkheadProperties.Lanes lanes = bulkheadPropertiesProvider.getIfAvailable(BulkheadProperties::new).getLanes();
        TrafficLaneBulkheadFilter trafficLaneBulkheadFilter = new TrafficLaneBulkheadFilter(
                lanes.isEnabled(),
                lanes.getSearchMaxInFlight(),
                lanes.getCustomerWriteMaxInFlight(),
                lanes.getRetryAfterSeconds(),
                json,
                meterRegistryProvider.getIfAvailable());
        return http.csrf(csrf->csrf.disable()).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
          .addFilterBefore(internalGatewayFilter, BearerTokenAuthenticationFilter.class)
          .addFilterAfter(trafficLaneBulkheadFilter, BearerTokenAuthenticationFilter.class)
          .authorizeHttpRequests(auth->auth.requestMatchers("/error", "/openapi.yaml","/swagger-ui.html","/swagger-ui/**", "/v3/api-docs/swagger-config", "/actuator/health", "/actuator/health/**").permitAll()
              .requestMatchers("/actuator/metrics", "/actuator/metrics/**").hasRole("ADMIN")
              .requestMatchers(HttpMethod.GET, "/api/foods", "/api/foods/**").permitAll()
              .requestMatchers(HttpMethod.POST, "/api/foods").hasRole("ADMIN")
              .requestMatchers(HttpMethod.PUT, "/api/foods/*").hasRole("ADMIN")
              .requestMatchers(HttpMethod.DELETE, "/api/foods/*").hasRole("ADMIN")
              .requestMatchers("/api/cart", "/api/cart/**").hasRole("CUSTOMER")
              .requestMatchers(HttpMethod.POST, "/api/orders").hasRole("CUSTOMER")
              .requestMatchers(HttpMethod.DELETE, "/api/orders/*").hasRole("CUSTOMER")
              .requestMatchers(HttpMethod.POST, "/api/orders/*/confirm").hasRole("EMPLOYEE")
              .requestMatchers(HttpMethod.PUT, "/api/orders/*/status").hasRole("EMPLOYEE")
              .requestMatchers(HttpMethod.GET, "/api/orders", "/api/orders/**").hasAnyRole("CUSTOMER", "EMPLOYEE")
              .anyRequest().authenticated())
          .oauth2ResourceServer(resource->resource.jwt(jwt->jwt.jwtAuthenticationConverter(token->{
              Role role=Role.valueOf(token.getClaimAsString("role"));
              return UsernamePasswordAuthenticationToken.authenticated(new AuthenticatedUser(token.getSubject(),role),"",
                  List.of(new SimpleGrantedAuthority("ROLE_"+role.name())));
          })).authenticationEntryPoint((r,s,e)->{
              s.setStatus(401);s.setContentType("application/json");s.setHeader("WWW-Authenticate","Bearer");s.setHeader("Cache-Control","no-store");
              json.writeValue(s.getOutputStream(),new ApiError(401,"UNAUTHENTICATED","Cần token hợp lệ.",r.getRequestURI()));
          }).accessDeniedHandler((r,s,e)->{
              s.setStatus(403);s.setContentType("application/json");s.setHeader("Cache-Control","no-store");
              json.writeValue(s.getOutputStream(),new ApiError(403,"FORBIDDEN","Không có quyền truy cập.",r.getRequestURI()));
          })).build();
    }
}
