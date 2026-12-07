package org.example.backend.inventory.controller;

import org.example.backend.inventory.dto.InventoryItemDto;
import org.example.backend.inventory.dto.RestockRequest;
import org.example.backend.inventory.service.InventoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Inventory (simple)", description = "Simple stock list and restock used by the inventory screen. ADMIN, MANAGER.")
@RestController
@RequestMapping("/api/inventory")
@CrossOrigin(origins = "*")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @Operation(summary = "Stock list")
    @GetMapping("/items")
    public ResponseEntity<List<InventoryItemDto>> getInventoryItems() {
        return ResponseEntity.ok(inventoryService.getAllItems());
    }

    @Operation(summary = "Restock an item", description = "Adds amount to the stock. Returns the full list.")
    @PostMapping("/items/{id}/restock")
    public ResponseEntity<List<InventoryItemDto>> restockItem(
            @PathVariable Long id,
            @RequestBody RestockRequest request
    ) {
        return ResponseEntity.ok(inventoryService.restockItem(id, request.getAmount()));
    }
}
