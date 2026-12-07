package org.example.backend.menu;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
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
import org.springframework.util.MultiValueMap;
import java.math.BigDecimal;
import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Access rules are in SecurityConfig. */
@Tag(name = "Menu", description = "Public menu, and dish management for ADMIN and MANAGER.")
@RestController
@RequestMapping("/api")
public class MenuItemController {

    private final MenuItemService service;

    public MenuItemController(MenuItemService service) {
        this.service = service;
    }

    @Operation(summary = "Public menu", description = "Available dishes shown to customers. No login needed.")
    @SecurityRequirements
    @GetMapping("/menu")
    public List<PublicDish> publicMenu() {
        return service.publicMenu();
    }

    @Operation(summary = "List categories", description = "Category options for the dish form.")
    @GetMapping("/categories")
    public List<CategoryOption> categories() {
        return service.categoryOptions();
    }

    @Operation(summary = "Search dishes", description = "Paged, filtered list of dishes (soft-deleted ones excluded). Page size must be 10, 20, 50 or 100; page is zero-based.")
    @Parameter(name = "sort", in = ParameterIn.QUERY, description = "Sort fields: name, sku, price, costPrice, preparationTimeMinutes, createdAt, updatedAt. Format field:asc or field:desc; repeat for several sort keys", array = @ArraySchema(schema = @Schema(type = "string", example = "price:desc")))
    @GetMapping("/menu-items")
    public PageResponse<MenuItemResponse> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Boolean available,
            @RequestParam(required = false) Boolean vegetarian,
            @RequestParam(required = false) Boolean spicy,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        return service.search(keyword, categoryId, minPrice, maxPrice, available, vegetarian, spicy,
                page, size, params.get("sort"));
    }

    @Operation(summary = "Get a dish")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Dish not found")
    @GetMapping("/menu-items/{id}")
    public MenuItemResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Create a dish")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "409", description = "SKU already used")
    @PostMapping("/menu-items")
    @ResponseStatus(HttpStatus.CREATED)
    public MenuItemResponse create(@Valid @RequestBody MenuItemRequest request, Authentication auth) {
        return service.create(request, auth.getName());
    }

    @Operation(summary = "Update a dish")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Dish not found")
    @ApiResponse(responseCode = "409", description = "SKU already used")
    @PutMapping("/menu-items/{id}")
    public MenuItemResponse update(@PathVariable Long id, @Valid @RequestBody MenuItemRequest request, Authentication auth) {
        return service.update(id, request, auth.getName());
    }

    @Operation(summary = "Delete a dish", description = "Soft delete: the dish disappears from lists but stays in order history.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", description = "Dish not found")
    @DeleteMapping("/menu-items/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        service.delete(id, auth.getName());
    }
}
