
package org.example.backend.pos.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CreateOrderRequest(

        @NotNull(message = "Table is required")
        Long tableId,

        @NotNull(message = "Guest count is required")
        @Min(value = 1, message = "At least 1 guest is required")
        Integer guestCount,

        @NotEmpty(message = "Add at least one dish")
        List<@NotNull @Valid Item> items

) {

    /**
     * The price is not accepted from the client.
     * It is read from menu_items in the database.
     */
    public record Item(

            @NotNull(message = "Dish is required")
            Long menuItemId,

            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1")
            @Max(value = 99, message = "Quantity cannot exceed 99")
            Integer quantity

    ) {}
}
