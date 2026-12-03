package org.example.backend.pos.dto;

public record TableDto(
        String id,
        String tableNumber,
        int capacity,
        String zone,
        String status,
        Integer currentGuests,
        String seatedAt,
        Double currentOrderTotal,
        String unpaidOrderId
) {}
