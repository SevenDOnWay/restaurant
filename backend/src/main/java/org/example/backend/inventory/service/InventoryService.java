package org.example.backend.inventory.service;

import org.example.backend.inventory.dto.InventoryItemDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class InventoryService {

    private final JdbcTemplate jdbcTemplate;

    public InventoryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<InventoryItemDto> getAllItems() {
        String sql = """
            SELECT 
                i.id,
                i.name AS item_name,
                i.unit,
                i.stock_quantity,
                i.reorder_level,
                COALESCE(s.name, 'Direct Supplier') AS supplier,
                COALESCE(TO_CHAR(i.last_restocked_at, 'YYYY-MM-DD'), TO_CHAR(NOW(), 'YYYY-MM-DD')) AS last_restocked
            FROM ingredients i
            LEFT JOIN suppliers s ON i.supplier_id = s.id
            WHERE i.deleted_at IS NULL
            ORDER BY i.id ASC
        """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            String id = String.valueOf(rs.getLong("id"));
            String itemName = rs.getString("item_name");
            String unit = rs.getString("unit");
            double stockQuantity = rs.getDouble("stock_quantity");
            double reorderLevel = rs.getDouble("reorder_level");
            String supplier = rs.getString("supplier");
            String lastRestocked = rs.getString("last_restocked");
            String category = deriveCategory(itemName, unit);

            return new InventoryItemDto(
                id,
                itemName,
                category,
                stockQuantity,
                reorderLevel,
                unit,
                supplier,
                lastRestocked
            );
        });
    }

    @Transactional
    public List<InventoryItemDto> restockItem(Long id, double amount) {
        if (amount > 0) {
            String sql = """
                UPDATE ingredients 
                SET stock_quantity = stock_quantity + ?, 
                    last_restocked_at = NOW(), 
                    updated_at = NOW() 
                WHERE id = ?
            """;
            jdbcTemplate.update(sql, amount, id);
        }
        return getAllItems();
    }

    private String deriveCategory(String itemName, String unit) {
        String lower = itemName.toLowerCase();
        if (lower.contains("beef") || lower.contains("pork") || lower.contains("chicken") || lower.contains("thịt") || lower.contains("bò")) {
            return "Meat & Poultry";
        } else if (lower.contains("shrimp") || lower.contains("salmon") || lower.contains("fish") || lower.contains("tôm") || lower.contains("cá")) {
            return "Seafood";
        } else if (lower.contains("noodle") || lower.contains("rice") || lower.contains("bánh") || lower.contains("cơm") || lower.contains("gạo")) {
            return "Grains & Dry Goods";
        } else if (lower.contains("herb") || lower.contains("vegetable") || lower.contains("salad") || lower.contains("rau") || lower.contains("hành")) {
            return "Fresh Produce";
        } else if (lower.contains("sauce") || lower.contains("oil") || lower.contains("vinegar") || lower.contains("nước mắm") || lower.contains("tiêu")) {
            return "Oils & Seasonings";
        } else if (lower.contains("coffee") || lower.contains("milk") || lower.contains("tea") || lower.contains("cà phê") || lower.contains("sữa") || lower.contains("sugarcane") || lower.contains("mía")) {
            return "Beverages & Dairy";
        }
        return "Pantry Essentials";
    }
}
