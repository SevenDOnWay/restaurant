package org.example.backend.booking.dto;

import org.example.backend.booking.entity.DeliveryOrderItem;

public record DeliveryOrderItemResponse(
        Long id,
        String productName,
        Integer quantity,
        Long unitPrice,
        Long lineTotal
) {
    public static DeliveryOrderItemResponse from(DeliveryOrderItem item) {
        return new DeliveryOrderItemResponse(
                item.getId(), item.getProductName(), item.getQuantity(),
                item.getUnitPrice(), item.getLineTotal()
        );
    }
}
