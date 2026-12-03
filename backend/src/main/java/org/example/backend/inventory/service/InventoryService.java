package org.example.backend.inventory.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.example.backend.inventory.dto.IngredientResponse;
import org.example.backend.inventory.dto.InventoryItemDto;
import org.springframework.stereotype.Service;

/**
 * Keeps the older /api/inventory/items endpoints (used by the dashboard low-stock widget)
 * working. All real logic now lives in {@link IngredientService}.
 */
@Service
public class InventoryService {

    private final IngredientService ingredients;

    public InventoryService(IngredientService ingredients) {
        this.ingredients = ingredients;
    }

    public List<InventoryItemDto> getAllItems() {
        return ingredients.listAll().stream().map(InventoryService::toDto).toList();
    }

    public List<InventoryItemDto> restockItem(Long id, double amount) {
        if (amount > 0) {
            ingredients.restock(id, BigDecimal.valueOf(amount));
        }
        return getAllItems();
    }

    private static InventoryItemDto toDto(IngredientResponse i) {
        String lastRestocked = i.lastRestockedAt() == null
                ? LocalDate.now().toString()
                : i.lastRestockedAt().toLocalDate().toString();
        return new InventoryItemDto(String.valueOf(i.id()), i.name(), i.category(),
                i.stockQuantity().doubleValue(), i.reorderLevel().doubleValue(), i.unit(),
                i.supplierName() == null ? "Direct Supplier" : i.supplierName(), lastRestocked);
    }
}
