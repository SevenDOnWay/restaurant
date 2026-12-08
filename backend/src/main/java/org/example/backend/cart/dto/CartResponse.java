package org.example.backend.cart.dto;

import java.math.BigDecimal;
import java.util.List;

public record CartResponse(
        Long cartId,
        String orderType,
        String status,
        String note,
        int lineCount,
        int itemCount,
        BigDecimal estimatedSubtotal,
        BigDecimal estimatedTax,
        BigDecimal estimatedTotal,
        int unavailableLines,
        List<CartItemDto> items
) {}
