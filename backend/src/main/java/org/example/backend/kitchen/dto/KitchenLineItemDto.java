package org.example.backend.kitchen.dto;

public record KitchenLineItemDto(
        String id,
        String dishName,
        int quantity,
        String modifiers,
        String status,
        String startedAt
) {}
