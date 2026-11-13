package org.example.backend.booking.dto;

import org.example.backend.booking.entity.BookingStatus;
import org.example.backend.booking.entity.DeliveryOrder;

import java.time.OffsetDateTime;
import java.util.List;

public record DeliveryOrderResponse(
        Long id,
        String type,
        String customerName,
        String phone,
        String address,
        String note,
        List<DeliveryOrderItemResponse> items,
        Long totalAmount,
        String currency,
        BookingStatus status,
        OffsetDateTime createdAt
) {
    public static DeliveryOrderResponse from(DeliveryOrder order) {
        return new DeliveryOrderResponse(
                order.getId(),
                "DELIVERY",
                order.getCustomerName(),
                order.getPhone(),
                order.getAddress(),
                order.getNote(),
                order.getItems().stream().map(DeliveryOrderItemResponse::from).toList(),
                order.getTotalAmount(),
                "VND",
                order.getStatus(),
                order.getCreatedAt()
        );
    }
}
