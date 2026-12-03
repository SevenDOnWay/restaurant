package org.example.backend.menu;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record MenuItemResponse(Long id, String sku, String name, String description, Long categoryId, String categoryName,
                               BigDecimal price, BigDecimal costPrice, int preparationTimeMinutes, Integer calories, boolean vegetarian,
                               short spiceLevel, boolean available, String imageUrl, OffsetDateTime updatedAt) {

    static MenuItemResponse from(MenuItem m) {
        return new MenuItemResponse(m.getId(), m.getSku(), m.getName(), m.getDescription(),
                m.getCategory().getId(), m.getCategory().getName(), m.getPrice(), m.getCostPrice(),
                m.getPreparationTimeMinutes(), m.getCalories(), m.isVegetarian(), m.getSpiceLevel(),
                m.isAvailable(), m.getImageUrl(), m.getUpdatedAt());
    }
}
