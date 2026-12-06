package org.example.backend.inventory.controller;

import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import org.example.backend.inventory.dto.AdjustStockRequest;
import org.example.backend.inventory.dto.IngredientOptions;
import org.example.backend.inventory.dto.IngredientRequest;
import org.example.backend.inventory.dto.IngredientResponse;
import org.example.backend.inventory.dto.IngredientStats;
import org.example.backend.inventory.dto.TransactionResponse;
import org.example.backend.inventory.entity.StockStatus;
import org.example.backend.inventory.service.IngredientService;
import org.example.backend.menu.PageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Access rules (ADMIN, MANAGER) are in SecurityConfig. */
@RestController
@RequestMapping("/api/ingredients")
public class IngredientController {

    private final IngredientService service;

    public IngredientController(IngredientService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<IngredientResponse> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) StockStatus stockStatus,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) BigDecimal minStock,
            @RequestParam(required = false) BigDecimal maxStock,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam MultiValueMap<String, String> params) {
        return service.search(keyword, category, supplierId, stockStatus, active, minStock, maxStock,
                page, size, params.get("sort"));
    }

    @GetMapping("/stats")
    public IngredientStats stats() {
        return service.stats();
    }

    @GetMapping("/options")
    public IngredientOptions options() {
        return service.options();
    }

    @GetMapping("/{id}")
    public IngredientResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IngredientResponse create(@Valid @RequestBody IngredientRequest request, Authentication auth) {
        return service.create(request, auth.getName());
    }

    @PutMapping("/{id}")
    public IngredientResponse update(@PathVariable Long id, @Valid @RequestBody IngredientRequest request,
                                     Authentication auth) {
        return service.update(id, request, auth.getName());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        service.delete(id, auth.getName());
    }

    @PostMapping("/{id}/adjust")
    public IngredientResponse adjust(@PathVariable Long id, @Valid @RequestBody AdjustStockRequest request,
                                     Authentication auth) {
        return service.adjust(id, request, auth.getName());
    }

    @GetMapping("/{id}/transactions")
    public PageResponse<TransactionResponse> history(@PathVariable Long id,
                                                     @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.history(id, page, size);
    }
}
