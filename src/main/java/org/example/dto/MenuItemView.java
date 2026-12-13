package org.example.dto;

import org.example.dto.response.FoodDto;

import org.example.entity.Food;

import java.math.BigDecimal;

/**
 * Immutable menu item metadata view cached independently of volatile stock quantities.
 */
public record MenuItemView(
        Long id,
        Long categoryId,
        String name,
        String description,
        BigDecimal price,
        String imageUrl,
        String status) {

    public static MenuItemView fromEntity(Food food) {
        return new MenuItemView(
                food.getId(),
                food.getCategoryId(),
                food.getName(),
                food.getDescription(),
                food.getPrice(),
                food.getImageUrl(),
                food.getStatus());
    }

    public FoodDto toFoodDto(Integer stockQuantity) {
        return new FoodDto(id, categoryId, name, description, price, imageUrl, stockQuantity, status);
    }
}
