package org.example.backend.cart.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateCartMetaRequest(
        @Pattern(regexp = "^(TAKEAWAY|DELIVERY)$", message = "Order type must be TAKEAWAY or DELIVERY")
        String orderType,

        @Size(max = 500, message = "Note cannot exceed 500 characters")
        String note
) {}
