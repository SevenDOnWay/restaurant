package org.example.backend.menu;

import jakarta.validation.constraints.*;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record MenuItemRequest(
        @NotBlank(message = "SKU is required") @Pattern(regexp = "^\\s*[A-Z]{2,4}-[0-9]{3,4}\\s*$", message = "SKU must look like ABC-001") String sku,
        @NotBlank(message = "Name is required") @Size(max = 100, message = "Name is too long") String name,
        @Size(max = 500, message = "Description is too long") String description,
        @NotNull(message = "Category is required") Long categoryId,
        @NotNull(message = "Price is required") @DecimalMin(value = "0", inclusive = false, message = "Price must be greater than 0")
        @Digits(integer = 10, fraction = 2, message = "Price is invalid") BigDecimal price,
        @NotNull(message = "Cost price is required") @DecimalMin(value = "0", message = "Cost price cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Cost price is invalid") BigDecimal costPrice,
        @NotNull(message = "Preparation time is required") @Min(value = 1, message = "Preparation time must be at least 1 minute")
        @Max(value = 180, message = "Preparation time is too long") Integer preparationTimeMinutes,
        @Min(value = 0, message = "Calories cannot be negative") @Max(value = 5000, message = "Calories cannot exceed 5000") Integer calories,
        boolean vegetarian,
        @Min(value = 0, message = "Spice level is 0 to 5") @Max(value = 5, message = "Spice level is 0 to 5") short spiceLevel,
        boolean available,
        @Size(max = 500, message = "Image URL is too long") String imageUrl) { @AssertTrue(message = "Cost price cannot be higher than price") public boolean isCostWithinPrice() { return price == null || costPrice == null || costPrice.compareTo(price) <= 0; }
}
