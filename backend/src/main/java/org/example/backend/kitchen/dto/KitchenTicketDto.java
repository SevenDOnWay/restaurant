package org.example.backend.kitchen.dto;

import java.util.List;

public record KitchenTicketDto(
        String ticketId,
        String orderId,
        String orderCode,
        String tableNumber,
        String orderType,
        String createdAt,
        int elapsedMinutes,
        String urgency,
        String serverName,
        String note,
        String deliveryAddress,
        List<KitchenLineItemDto> items
) {}
