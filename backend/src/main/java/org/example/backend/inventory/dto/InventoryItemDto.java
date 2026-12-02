package org.example.backend.inventory.dto;

public class InventoryItemDto {
    private String id;
    private String itemName;
    private String category;
    private double stockQuantity;
    private double reorderLevel;
    private String unit;
    private String supplier;
    private String lastRestocked;

    public InventoryItemDto() {}

    public InventoryItemDto(String id, String itemName, String category, double stockQuantity, double reorderLevel, String unit, String supplier, String lastRestocked) {
        this.id = id;
        this.itemName = itemName;
        this.category = category;
        this.stockQuantity = stockQuantity;
        this.reorderLevel = reorderLevel;
        this.unit = unit;
        this.supplier = supplier;
        this.lastRestocked = lastRestocked;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getItemName() {
        return itemName;
    }

    public void setItemName(String itemName) {
        this.itemName = itemName;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public double getStockQuantity() {
        return stockQuantity;
    }

    public void setStockQuantity(double stockQuantity) {
        this.stockQuantity = stockQuantity;
    }

    public double getReorderLevel() {
        return reorderLevel;
    }

    public void setReorderLevel(double reorderLevel) {
        this.reorderLevel = reorderLevel;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public String getSupplier() {
        return supplier;
    }

    public void setSupplier(String supplier) {
        this.supplier = supplier;
    }

    public String getLastRestocked() {
        return lastRestocked;
    }

    public void setLastRestocked(String lastRestocked) {
        this.lastRestocked = lastRestocked;
    }
}
