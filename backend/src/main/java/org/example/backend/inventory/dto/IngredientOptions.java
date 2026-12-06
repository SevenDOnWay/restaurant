package org.example.backend.inventory.dto;

import java.util.List;

public record IngredientOptions(List<String> categories, List<String> units, List<SupplierOption> suppliers) {
    public record SupplierOption(Long id, String name) {
    }
}
