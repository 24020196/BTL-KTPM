package org.example.dto.response;


public record CartItemDto(Long id, FoodDto food, Integer quantity) {}
