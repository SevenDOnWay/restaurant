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

/** Access rules are in SecurityConfig. */
@RestController
@RequestMapping("/api")
public class MenuItemController {

    private final MenuItemService service;

    public MenuItemController(MenuItemService service) {
        this.service = service;
    }

    @GetMapping("/menu")
    public List<PublicDish> publicMenu() {
        return service.publicMenu();
    }

    @GetMapping("/categories")
    public List<CategoryOption> categories() {
        return service.categoryOptions();
    }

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
            @RequestParam MultiValueMap<String, String> params) {
        return service.search(keyword, categoryId, minPrice, maxPrice, available, vegetarian, spicy,
                page, size, params.get("sort"));
    }

    @GetMapping("/menu-items/{id}")
    public MenuItemResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/menu-items")
    @ResponseStatus(HttpStatus.CREATED)
    public MenuItemResponse create(@Valid @RequestBody MenuItemRequest request, Authentication auth) {
        return service.create(request, auth.getName());
    }

    @PutMapping("/menu-items/{id}")
    public MenuItemResponse update(@PathVariable Long id, @Valid @RequestBody MenuItemRequest request, Authentication auth) {
        return service.update(id, request, auth.getName());
    }

    @DeleteMapping("/menu-items/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        service.delete(id, auth.getName());
    }
}
