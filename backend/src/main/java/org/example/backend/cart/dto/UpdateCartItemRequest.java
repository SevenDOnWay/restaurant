package org.example.backend.cart.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateCartItemRequest(
        @Min(value = 0, message = "Quantity must be at least 0")
        @Max(value = 100, message = "Quantity cannot exceed 100")
        short quantity,

        @Size(max = 300, message = "Note cannot exceed 300 characters")
        String note
) {}
