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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Access rules (ADMIN, MANAGER) are in SecurityConfig. */
@Tag(name = "Ingredients", description = "Ingredient stock with an audit trail of every movement. ADMIN, MANAGER.")
@RestController
@RequestMapping("/api/ingredients")
public class IngredientController {

    private final IngredientService service;

    public IngredientController(IngredientService service) {
        this.service = service;
    }

    @Operation(summary = "Search ingredients", description = "Paged, filtered list. stockStatus: OUT, CRITICAL, LOW or OK. Page size must be 10, 20, 50 or 100; page is zero-based.")
    @Parameter(name = "sort", in = ParameterIn.QUERY, description = "Sort fields: name, sku, category, stockQuantity, reorderLevel, costPerUnit, lastRestockedAt, updatedAt. Format field:asc or field:desc; repeat for several sort keys", array = @ArraySchema(schema = @Schema(type = "string", example = "stockQuantity:asc")))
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
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        return service.search(keyword, category, supplierId, stockStatus, active, minStock, maxStock,
                page, size, params.get("sort"));
    }

    @Operation(summary = "Stock summary", description = "Counts of ingredients per stock status.")
    @GetMapping("/stats")
    public IngredientStats stats() {
        return service.stats();
    }

    @Operation(summary = "Form options", description = "Categories, units and suppliers for the ingredient form.")
    @GetMapping("/options")
    public IngredientOptions options() {
        return service.options();
    }

    @Operation(summary = "Get an ingredient")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Ingredient not found")
    @GetMapping("/{id}")
    public IngredientResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Create an ingredient")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "409", description = "SKU already used")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IngredientResponse create(@Valid @RequestBody IngredientRequest request, Authentication auth) {
        return service.create(request, auth.getName());
    }

    @Operation(summary = "Update an ingredient", description = "Stock is changed through /adjust, not here.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Ingredient not found")
    @ApiResponse(responseCode = "409", description = "SKU already used")
    @PutMapping("/{id}")
    public IngredientResponse update(@PathVariable Long id, @Valid @RequestBody IngredientRequest request,
                                     Authentication auth) {
        return service.update(id, request, auth.getName());
    }

    @Operation(summary = "Delete an ingredient", description = "Soft delete.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", description = "Ingredient not found")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        service.delete(id, auth.getName());
    }

    @Operation(summary = "Record a stock movement", description = "type: RESTOCK, WASTE or ADJUSTMENT. INITIAL, USAGE and RETURN are written by the system and rejected here. Writes an inventory transaction.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Ingredient not found")
    @ApiResponse(responseCode = "409", description = "Stock would go below zero")
    @PostMapping("/{id}/adjust")
    public IngredientResponse adjust(@PathVariable Long id, @Valid @RequestBody AdjustStockRequest request,
                                     Authentication auth) {
        return service.adjust(id, request, auth.getName());
    }

    @Operation(summary = "Stock movement history", description = "Paged, newest first. Page size must be 10, 20, 50 or 100; page is zero-based.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Ingredient not found")
    @GetMapping("/{id}/transactions")
    public PageResponse<TransactionResponse> history(@PathVariable Long id,
                                                     @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.history(id, page, size);
    }
}
