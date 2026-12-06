package org.example.backend.inventory.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import org.example.backend.inventory.entity.Ingredient;
import org.example.backend.inventory.entity.StockStatus;

public record IngredientResponse(
        Long id, String sku, String name, String category, String unit,
        BigDecimal stockQuantity, BigDecimal reorderLevel, BigDecimal costPerUnit,
        Long supplierId, String supplierName, boolean active, StockStatus stockStatus,
        OffsetDateTime lastRestockedAt, OffsetDateTime createdAt, OffsetDateTime updatedAt) {

    /** Call inside a transaction: the supplier is lazy. */
    public static IngredientResponse from(Ingredient i) {
        var supplier = i.getSupplier();
        return new IngredientResponse(i.getId(), i.getSku(), i.getName(), i.getCategory(), i.getUnit(),
                i.getStockQuantity(), i.getReorderLevel(), i.getCostPerUnit(),
                supplier == null ? null : supplier.getId(), supplier == null ? null : supplier.getName(),
                i.isActive(), i.status(), i.getLastRestockedAt(), i.getCreatedAt(), i.getUpdatedAt());
    }
}
