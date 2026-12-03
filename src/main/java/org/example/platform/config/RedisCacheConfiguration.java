package org.example.platform.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.example.platform.cache.NoOpMenuCacheAdapter;
import org.example.platform.cache.RedisMenuCacheAdapter;
import org.example.platform.resilience.RetryPolicyProperties;
import org.example.service.MenuCachePort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Configures Redis serialization and the MenuCachePort adapter with fail-fast fallback.
 */
@Configuration
@EnableConfigurationProperties(RetryPolicyProperties.class)
public class RedisCacheConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "byteme.cache", name = "enabled", havingValue = "true")
    @ConditionalOnBean(RedisConnectionFactory.class)
    RedisTemplate<String, Object> menuRedisTemplate(RedisConnectionFactory connectionFactory) {
        ObjectMapper redisMapper = new ObjectMapper();
        redisMapper.registerModule(new JavaTimeModule());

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
    @ConditionalOnBean(name = "menuRedisTemplate")
    MenuCachePort redisMenuCachePort(RedisTemplate<String, Object> menuRedisTemplate) {
        ObjectMapper converter = new ObjectMapper();
        converter.registerModule(new JavaTimeModule());
        return new RedisMenuCacheAdapter(menuRedisTemplate, converter);
    }

    @Bean
    @ConditionalOnMissingBean(MenuCachePort.class)
    MenuCachePort noOpMenuCachePort() {
        return new NoOpMenuCacheAdapter();
    }
}
