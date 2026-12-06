package org.example.backend.cart.dto;

import java.math.BigDecimal;

public record CheckoutResponse(
        Long orderId,
        String orderCode,
        String orderType,
        String status,
        BigDecimal totalAmount,
        String message
) {}
