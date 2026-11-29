package org.example.backend.cart.dto;

import jakarta.validation.constraints.Size;

public record CheckoutCartRequest(
        @Size(max = 100, message = "Recipient name cannot exceed 100 characters")
        String recipientName,

        @Size(max = 15, message = "Recipient phone cannot exceed 15 characters")
        String recipientPhone,

        @Size(max = 255, message = "Delivery address cannot exceed 255 characters")
        String deliveryAddress
) {}
