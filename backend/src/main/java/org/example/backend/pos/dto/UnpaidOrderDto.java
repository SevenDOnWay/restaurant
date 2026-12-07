package org.example.backend.pos.dto;

import java.util.List;

public record UnpaidOrderDto(
    String orderId,
    String tableNumber,
    String openedAt,
    List<OrderItemDto> items,
    double subtotal,
    double tax,
    double total,
    String waiterName,
    String status,
    /** True while the kitchen has not started the order (see OrderTransitions). */
    boolean cancellable
) {}
