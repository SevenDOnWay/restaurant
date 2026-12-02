package org.example.backend.inventory.controller;

import org.example.backend.inventory.dto.InventoryItemDto;
import org.example.backend.inventory.dto.RestockRequest;
import org.example.backend.inventory.service.InventoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
@CrossOrigin(origins = "*")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/items")
    public ResponseEntity<List<InventoryItemDto>> getInventoryItems() {
        return ResponseEntity.ok(inventoryService.getAllItems());
    }

    @PostMapping("/items/{id}/restock")
    public ResponseEntity<List<InventoryItemDto>> restockItem(
            @PathVariable Long id,
            @RequestBody RestockRequest request
    ) {
        return ResponseEntity.ok(inventoryService.restockItem(id, request.getAmount()));
    }
}
