package org.example;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.example.common.BusinessException;
import org.example.dto.FoodDto;
import org.example.entity.Food;
import org.example.repository.CategoryRepository;
import org.example.repository.FoodRepository;
import org.example.service.MenuQueryService;
import org.junit.jupiter.api.Test;

class MenuQueryServiceTest {
    private final FoodRepository foods = mock(FoodRepository.class);
    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final MenuQueryService service = new MenuQueryService(foods, categories);

    private static Food food(long id, String status) {
        return Food.builder().id(id).categoryId(1L).name("Phở").price(new BigDecimal("40000.00"))
                .stockQuantity(5).status(status).build();
    }

    private static void assertNotFound(String code, org.junit.jupiter.api.function.Executable action) {
        var error = assertThrows(BusinessException.class, action);
        assertEquals(BusinessException.Type.NOT_FOUND, error.type());
        assertEquals(code, error.code());
    }

    @Test void readsKeepTheFoodDtoContract() {
        var food = food(1, "ACTIVE");
        when(foods.findActive(null)).thenReturn(List.of(food));
        when(foods.findById(1L)).thenReturn(Optional.of(food));

        assertEquals(List.of(FoodDto.fromEntity(food)), service.getActiveFoods(null));
        assertEquals(FoodDto.fromEntity(food), service.getFoodById(1L));
    }

    @Test void unknownCategoryMissingOrInactiveFoodIsNotFound() {
        when(foods.findById(8L)).thenReturn(Optional.of(food(8, "INACTIVE")));

        assertNotFound("CATEGORY_NOT_FOUND", () -> service.getActiveFoods(9L));
        assertNotFound("FOOD_NOT_FOUND", () -> service.getFoodById(9L));
        assertNotFound("FOOD_NOT_FOUND", () -> service.getFoodById(8L));
    }
}
