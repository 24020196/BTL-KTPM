package org.example.dto.response;

import java.util.List;

public record CartDto(Long id, Long userId, List<CartItemDto> items) {}
