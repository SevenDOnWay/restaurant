
package org.example.backend.inventory.service;

import org.example.backend.inventory.dto.InventoryItemDto;
import org.example.backend.inventory.dto.IngredientResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Keeps the older /api/inventory/items endpoints
 * (used by the dashboard low-stock widget) working.
 * All real logic now lives in IngredientService.
 */
@Service
public class InventoryService {

    private final IngredientService ingredientService;

    public InventoryService(IngredientService ingredientService) {
        this.ingredientService = ingredientService;
    }

    @Transactional(readOnly = true)
    public List<InventoryItemDto> getAllItems() {
        return ingredientService.listAll()
                .stream()
                .map(this::toInventoryItemDto)
                .toList();
    }

    @Transactional
    public List<InventoryItemDto> restockItem(Long id, double amount) {
        if (!Double.isFinite(amount) || amount <= 0) {
            throw new IllegalArgumentException(
                    "Restock amount must be greater than 0"
            );
        }

        ingredientService.restock(id, BigDecimal.valueOf(amount));

        return getAllItems();
    }

    private InventoryItemDto toInventoryItemDto(IngredientResponse item) {
        return new InventoryItemDto(
                String.valueOf(item.id()),
                item.name(),
                item.category(),
                item.stockQuantity().doubleValue(),
                item.reorderLevel().doubleValue(),
                item.unit(),
                item.supplierName(),
                item.lastRestockedAt() == null
                        ? null
                        : item.lastRestockedAt().toString()
        );
    }
}
