package org.example;

import org.example.common.GlobalErrors;
import org.example.dto.response.FoodDto;
import org.example.dto.MenuItemView;
import org.example.entity.Food;
import org.example.platform.cache.NoOpMenuCacheAdapter;
import org.example.platform.resilience.RetryPolicyProperties;
import org.example.shared.api.ErrorCodes;
import org.example.shared.api.MenuChangedEvent;
import org.example.shared.api.RedisKeys;
import org.example.shared.api.ServiceUnavailableException;
import org.example.shared.api.StockChangedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class Phase2ContractsTest {

    @Test
    void redisKeysMatchSharedContract() {
        assertEquals("byteme:menu:meta:version", RedisKeys.MENU_META_VERSION);
        assertEquals("byteme:menu:meta:v4:all", RedisKeys.menuMetaAll(4));
        assertEquals("byteme:menu:meta:v4:cat:2", RedisKeys.menuMetaByCategory(4, 2));
        assertEquals("byteme:menu:meta:v4:detail:15", RedisKeys.menuMetaDetail(4, 15));
        assertEquals("byteme:menu:stock:all", RedisKeys.MENU_STOCK_ALL);
        assertEquals("byteme:menu:stock:15", RedisKeys.menuStock(15));
        assertEquals("byteme:rl:ip:login:127.0.0.1", RedisKeys.rateLimitIp("login", "127.0.0.1"));
        assertEquals("byteme:rl:email:abc123", RedisKeys.rateLimitEmail("abc123"));
        assertThrows(IllegalArgumentException.class, () -> RedisKeys.rateLimitIp(" ", "127.0.0.1"));
        assertThrows(IllegalArgumentException.class, () -> RedisKeys.rateLimitEmail(""));
    }

    @Test
    void domainEventsAndErrorCodesAreImmutableAndComplete() {
        MenuChangedEvent menuEvent = new MenuChangedEvent(7L);
        assertEquals(7L, menuEvent.foodId());

        List<Long> mutableIds = new ArrayList<>(List.of(1L, 2L));
        StockChangedEvent stockEvent = new StockChangedEvent(mutableIds);
        mutableIds.add(3L);
        assertEquals(List.of(1L, 2L), stockEvent.foodIds());
        assertThrows(UnsupportedOperationException.class, () -> stockEvent.foodIds().add(99L));
        assertTrue(new StockChangedEvent(null).foodIds().isEmpty());

        assertEquals("CONFLICT", ErrorCodes.CONFLICT);
        assertEquals("INSUFFICIENT_STOCK", ErrorCodes.INSUFFICIENT_STOCK);
        assertEquals("FOOD_UNAVAILABLE", ErrorCodes.FOOD_UNAVAILABLE);
        assertEquals("CONCURRENT_UPDATE", ErrorCodes.CONCURRENT_UPDATE);
        assertEquals("DB_DEADLOCK", ErrorCodes.DB_DEADLOCK);
        assertEquals("LOGIN_RATE_LIMITED", ErrorCodes.LOGIN_RATE_LIMITED);
        assertEquals("REGISTER_RATE_LIMITED", ErrorCodes.REGISTER_RATE_LIMITED);
        assertEquals("EDGE_RATE_LIMITED", ErrorCodes.EDGE_RATE_LIMITED);
        assertEquals("AUTH_BUSY", ErrorCodes.AUTH_BUSY);
        assertEquals("SERVICE_OVERLOADED", ErrorCodes.SERVICE_OVERLOADED);
        assertEquals("DB_LOCK_TIMEOUT", ErrorCodes.DB_LOCK_TIMEOUT);
        assertEquals("DB_QUERY_TIMEOUT", ErrorCodes.DB_QUERY_TIMEOUT);
        assertEquals("DB_POOL_EXHAUSTED", ErrorCodes.DB_POOL_EXHAUSTED);
        assertEquals("DB_TRANSIENT_FAILURE", ErrorCodes.DB_TRANSIENT_FAILURE);
    }

    @Test
    void retryPolicyPropertiesExposeAzureContractDefaults() {
        RetryPolicyProperties props = new RetryPolicyProperties();
        assertEquals(3, props.getMaxAttempts());
        assertEquals(50L, props.getBaseDelayMs());
        assertEquals(500L, props.getMaxDelayMs());
        assertEquals(0.20d, props.getRetryBudgetRatio(), 1e-9);
        assertTrue(props.isJitterEnabled());
    }

    @Test
    void menuItemViewSeparatesMetadataAndMergesStockIntoFoodDto() {
        Food food = new Food(1L, 2L, "Phở bò", "Mô tả", new BigDecimal("65000.00"), null, 12, "ACTIVE");
        MenuItemView view = MenuItemView.fromEntity(food);
        FoodDto dto = view.toFoodDto(9);

        assertEquals(1L, dto.id());
        assertEquals(2L, dto.categoryId());
        assertEquals("Phở bò", view.name());
        assertEquals(new BigDecimal("65000.00"), dto.price());
        assertEquals(9, dto.stockQuantity());
        assertEquals("ACTIVE", dto.status());
    }

    @Test
    void noOpMenuCacheAdapterReturnsEmptyAndZeroVersion() {
        NoOpMenuCacheAdapter cache = new NoOpMenuCacheAdapter();
        assertEquals(0L, cache.currentMetaVersion());
        assertEquals(0L, cache.incrementMetaVersion());
        assertTrue(cache.getActiveMenuMeta(1L, null).isEmpty());
        assertTrue(cache.getMenuMetaDetail(1L, 1L).isEmpty());
        assertTrue(cache.getAllStock().isEmpty());
        assertTrue(cache.getFoodStock(1L).isEmpty());

        cache.putActiveMenuMeta(1L, 2L, List.of(), Duration.ofSeconds(60));
        cache.putMenuMetaDetail(1L, 1L, new MenuItemView(1L, 2L, "A", null, BigDecimal.ONE, null, "ACTIVE"), Duration.ofSeconds(60));
        cache.putAllStock(Map.of(1L, 5), Duration.ofSeconds(3));
        cache.putFoodStock(1L, 5, Duration.ofSeconds(3));
        cache.evictStock(List.of(1L));
    }

    @Test
    void globalErrorsMapsServiceUnavailableTo503WithRetryAfterAndNoStore() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new DummyOverloadController())
                .setControllerAdvice(new GlobalErrors())
                .build();

        mvc.perform(get("/test/auth-busy"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "2"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.code").value("AUTH_BUSY"));

        mvc.perform(get("/test/overloaded"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.code").value("SERVICE_OVERLOADED"));
    }

    @RestController
    static class DummyOverloadController {
        @GetMapping("/test/auth-busy")
        String authBusy() {
            throw new ServiceUnavailableException(ErrorCodes.AUTH_BUSY, 2, "Hệ thống xác thực đang bận.");
        }

        @GetMapping("/test/overloaded")
        String overloaded() {
            throw new ServiceUnavailableException(ErrorCodes.SERVICE_OVERLOADED, 0, "Hệ thống quá tải.");
        }
    }
}
