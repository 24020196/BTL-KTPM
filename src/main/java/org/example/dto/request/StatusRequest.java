package org.example.dto.request;

import jakarta.validation.constraints.NotNull;
import org.example.entity.OrderStatus;

public record StatusRequest(
        @NotNull(message = "status là bắt buộc")
        OrderStatus status) {
}
