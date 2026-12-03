package org.example.backend.pos.dto;

public record OrderItemDto(
        String name,
        int quantity,
        double price
) {}
