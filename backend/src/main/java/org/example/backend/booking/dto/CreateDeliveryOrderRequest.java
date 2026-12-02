package org.example.backend.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateDeliveryOrderRequest(
        @NotBlank(message = "Customer name is required")
        @Size(max = 120, message = "Customer name must be at most 120 characters")
        String customerName,

        @NotBlank(message = "Phone number is required")
        @Pattern(regexp = "^[0-9+().\\-\\s]{8,25}$", message = "Phone number is invalid")
        String phone,

        @NotBlank(message = "Delivery address is required")
        @Size(max = 500, message = "Delivery address must be at most 500 characters")
        String address,

        @Size(max = 1000, message = "Note must be at most 1000 characters")
        String note,

        @NotEmpty(message = "An order must contain at least one product")
        @Size(max = 30, message = "An order cannot contain more than 30 product lines")
        List<@Valid DeliveryOrderItemRequest> items
) {
}
