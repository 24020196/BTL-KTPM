package org.example.platform.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.TimeoutOptions;
import io.micrometer.core.instrument.MeterRegistry;
import org.example.platform.cache.NoOpMenuCacheAdapter;
import org.example.platform.cache.RedisMenuCacheAdapter;
import org.example.platform.resilience.RetryPolicyProperties;
import org.example.service.MenuCachePort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.LettuceClientConfigurationBuilderCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Configures Redis serialization and the MenuCachePort adapter with fail-fast fallback.
 */
@Configuration
@EnableConfigurationProperties(RetryPolicyProperties.class)
public class RedisCacheConfiguration {

    /** Mất kết nối thì báo lỗi ngay thay vì xếp hàng chờ, để cache và rate limit fallback sớm. */
    @Bean
    @Conditional(AnyRedisFeatureEnabled.class)
    LettuceClientConfigurationBuilderCustomizer failFastLettuceOptions() {
        return builder -> builder.clientOptions(ClientOptions.builder()
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                .socketOptions(SocketOptions.builder().connectTimeout(Duration.ofMillis(500)).build())
                .timeoutOptions(TimeoutOptions.enabled())
                .build());
    }

    @Bean
    @ConditionalOnProperty(prefix = "byteme.cache", name = "enabled", havingValue = "true")
    RedisTemplate<String, Object> menuRedisTemplate(RedisConnectionFactory connectionFactory) {
        ObjectMapper redisMapper = new ObjectMapper();
        redisMapper.registerModule(new JavaTimeModule());
        // Không bật thì giá 40000.00 đọc lại từ Redis thành double 40000.0.
        redisMapper.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

        GenericJackson2JsonRedisSerializer valueSerializer = new GenericJackson2JsonRedisSerializer(redisMapper);
        StringRedisSerializer keySerializer = new StringRedisSerializer();

        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();
        return template;
    }

    @Bean
    @ConditionalOnProperty(prefix = "byteme.cache", name = "enabled", havingValue = "true")
    MenuCachePort redisMenuCachePort(RedisTemplate<String, Object> menuRedisTemplate,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            @Value("${byteme.cache.evict-stock-all-on-change:false}") boolean evictStockAllOnChange) {
        ObjectMapper converter = new ObjectMapper();
        converter.registerModule(new JavaTimeModule());
        return new RedisMenuCacheAdapter(
                menuRedisTemplate, converter, meterRegistryProvider.getIfAvailable(), evictStockAllOnChange);
    }

    @Bean
    @ConditionalOnProperty(prefix = "byteme.cache", name = "enabled", havingValue = "false", matchIfMissing = true)
    MenuCachePort noOpMenuCachePort() {
        return new NoOpMenuCacheAdapter();
    }

    static final class AnyRedisFeatureEnabled extends AnyNestedCondition {
        AnyRedisFeatureEnabled() {
            super(ConfigurationPhase.REGISTER_BEAN);
        }

        @ConditionalOnProperty(prefix = "byteme.cache", name = "enabled", havingValue = "true")
        static class MenuCacheEnabled {}

        @ConditionalOnProperty(prefix = "byteme.rate-limit", name = "redis-enabled", havingValue = "true")
        static class RateLimitRedisEnabled {}
    }
}
