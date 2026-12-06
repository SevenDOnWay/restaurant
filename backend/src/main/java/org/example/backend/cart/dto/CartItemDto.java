package org.example.backend.cart.dto;

import java.math.BigDecimal;

public record CartItemDto(
        Long menuItemId,
        String name,
        String imageUrl,
        String category,
        BigDecimal price,
        BigDecimal currentPrice,
        short quantity,
        BigDecimal lineTotal,
        String note,
        boolean isAvailable,
        boolean isActive
) {}
