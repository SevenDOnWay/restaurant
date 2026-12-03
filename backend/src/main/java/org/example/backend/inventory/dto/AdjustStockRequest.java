package org.example.backend.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.example.backend.inventory.entity.StockMovementType;

/**
 * RESTOCK / WASTE: quantity is the amount added / removed (> 0).
 * ADJUSTMENT: quantity is the counted amount now on the shelf (>= 0).
 */
public record AdjustStockRequest(
        @NotNull(message = "Movement type is required") StockMovementType type,
        @NotNull(message = "Quantity is required") @DecimalMin(value = "0", message = "Quantity cannot be negative")
        @Digits(integer = 10, fraction = 3, message = "Quantity is invalid") BigDecimal quantity,
        @Size(max = 255, message = "Note is too long") String note) {
}
