package org.example.backend.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Body of POST/PUT /api/ingredients. stockQuantity is the opening balance and is only read on create:
 * after that, stock changes only through the adjust endpoint so every change is logged.
 */
public record IngredientRequest(
        @NotBlank(message = "SKU is required")
        @Pattern(regexp = "^\\s*[A-Z]{2,4}-[0-9]{3,6}\\s*$", message = "SKU must look like ING-001") String sku,
        @NotBlank(message = "Name is required") @Size(max = 100, message = "Name is too long") String name,
        @NotBlank(message = "Category is required") @Size(max = 50, message = "Category is too long") String category,
        @NotBlank(message = "Unit is required") @Size(max = 30, message = "Unit is too long") String unit,
        @DecimalMin(value = "0", message = "Stock cannot be negative")
        @Digits(integer = 10, fraction = 3, message = "Stock is invalid") BigDecimal stockQuantity,
        @NotNull(message = "Reorder level is required") @DecimalMin(value = "0", message = "Reorder level cannot be negative")
        @Digits(integer = 10, fraction = 3, message = "Reorder level is invalid") BigDecimal reorderLevel,
        @NotNull(message = "Cost per unit is required") @DecimalMin(value = "0", message = "Cost cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Cost is invalid") BigDecimal costPerUnit,
        Long supplierId,
        boolean active) {
}
