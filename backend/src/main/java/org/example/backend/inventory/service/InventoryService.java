package org.example.backend.inventory.service;

import org.example.backend.inventory.dto.InventoryItemDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the older /api/inventory/items endpoints (used by the dashboard low-stock widget)
 * working. All real logic now lives in {@link IngredientService}.
 */
@Service
public class InventoryService {


    }

    public List<InventoryItemDto> getAllItems() {
    }

    @Transactional
    public List<InventoryItemDto> restockItem(Long id, double amount) {
        if (amount > 0) {
        }
        return getAllItems();
    }

    }
}
