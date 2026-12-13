package org.example.dto.response;

import org.example.entity.OrderItem;

import java.math.BigDecimal;

public record OrderItemDto(Long foodId, String foodName, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
    public static OrderItemDto fromEntity(OrderItem item) {
        // Line total = price times quantity.
        return new OrderItemDto(item.getFoodId(), item.getFoodName(), item.getUnitPrice(), item.getQuantity(),
                item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
    }
}
