package org.example.backend.menu;

import jakarta.persistence.criteria.Predicate;
import org.example.backend.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@Transactional
public class MenuItemService {

    private static final Set<Integer> PAGE_SIZES = Set.of(10, 20, 50, 100);
    private static final Set<String> SORT_FIELDS =
            Set.of("name", "sku", "price", "costPrice", "preparationTimeMinutes", "createdAt", "updatedAt");

    private final MenuItemRepository items;
    private final CategoryRepository categories;
    private final UserRepository users;

    public MenuItemService(MenuItemRepository items, CategoryRepository categories, UserRepository users) {
        this.items = items;
        this.categories = categories;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public PageResponse<MenuItemResponse> search(String keyword, Long categoryId, BigDecimal minPrice, BigDecimal maxPrice,
                                                 Boolean available, Boolean vegetarian, Boolean spicy, int page, int size, List<String> sort) {
        if (page < 0 || !PAGE_SIZES.contains(size)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page size must be 10, 20, 50 or 100");
        }
        Specification<MenuItem> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.isNull(root.get("deletedAt")));
            if (keyword != null && !keyword.isBlank()) {
                String like = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("name")), like), cb.like(cb.lower(root.get("sku")), like)));
            }
            if (categoryId != null) p.add(cb.equal(root.get("category").get("id"), categoryId));
            if (minPrice != null) p.add(cb.greaterThanOrEqualTo(root.<BigDecimal>get("price"), minPrice));
            if (maxPrice != null) p.add(cb.lessThanOrEqualTo(root.<BigDecimal>get("price"), maxPrice));
            if (available != null) p.add(cb.equal(root.get("available"), available));
            if (vegetarian != null) p.add(cb.equal(root.get("vegetarian"), vegetarian));
            if (spicy != null) p.add(cb.equal(root.get("spicy"), spicy));
            return cb.and(p.toArray(Predicate[]::new));
        };
        Page<MenuItem> result = items.findAll(spec, PageRequest.of(page, size, toSort(sort)));
        return new PageResponse<>(result.getContent().stream().map(MenuItemResponse::from).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    /** Each entry looks like "price:desc". Unknown fields are rejected. */
    private Sort toSort(List<String> sort) {
        List<Sort.Order> orders = new ArrayList<>();
        for (String entry : sort == null ? List.<String>of() : sort) {
            String[] parts = entry.split(":");
            if (parts.length == 0 || !SORT_FIELDS.contains(parts[0])) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid sort field");
            }
            boolean desc = parts.length > 1 && parts[1].equalsIgnoreCase("desc");
            orders.add(desc ? Sort.Order.desc(parts[0]) : Sort.Order.asc(parts[0]));
        }
        if (orders.isEmpty()) orders.add(Sort.Order.asc("name"));
        orders.add(Sort.Order.asc("id"));
        return Sort.by(orders);
    }

    @Transactional(readOnly = true)
    public MenuItemResponse get(Long id) {
        return MenuItemResponse.from(find(id));
    }

    public MenuItemResponse create(MenuItemRequest request, String email) {
        if (items.existsBySkuIgnoreCase(request.sku().trim())) throw duplicateSku();
        MenuItem item = new MenuItem();
        apply(item, request);
        OffsetDateTime now = OffsetDateTime.now();
        Long userId = userId(email);
        item.setActive(true);
        item.setCreatedAt(now);
        item.setCreatedBy(userId);
        item.setUpdatedAt(now);
        item.setUpdatedBy(userId);
        return MenuItemResponse.from(items.saveAndFlush(item));
    }

    public MenuItemResponse update(Long id, MenuItemRequest request, String email) {
        MenuItem item = find(id);
        if (items.existsBySkuIgnoreCaseAndIdNot(request.sku().trim(), id)) throw duplicateSku();
        apply(item, request);
        item.setUpdatedAt(OffsetDateTime.now());
        item.setUpdatedBy(userId(email));
        return MenuItemResponse.from(items.saveAndFlush(item));
    }

    /** Soft delete, so old orders and reports can still join to this dish. */
    public void delete(Long id, String email) {
        MenuItem item = find(id);
        OffsetDateTime now = OffsetDateTime.now();
        item.setDeletedAt(now);
        item.setActive(false);
        item.setAvailable(false);
        item.setUpdatedAt(now);
        item.setUpdatedBy(userId(email));
    }

    @Transactional(readOnly = true)
    public List<CategoryOption> categoryOptions() {
        return categories.findByActiveTrueAndDeletedAtIsNullOrderByDisplayOrderAscNameAsc().stream()
                .map(c -> new CategoryOption(c.getId(), c.getName())).toList();
    }

    @Transactional(readOnly = true)
    public List<PublicDish> publicMenu() {
        return items.findByActiveTrueAndAvailableTrueAndDeletedAtIsNullOrderByNameAsc().stream()
                .filter(m -> m.getCategory().isUsable())
                .map(m -> new PublicDish(m.getId(), m.getName(), m.getDescription(), m.getCategory().getName(),
                        m.getPrice(), m.getImageUrl(), m.isVegetarian(), m.getSpiceLevel()))
                .toList();
    }

    private MenuItem find(Long id) {
        return items.findById(id).filter(m -> m.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Menu item not found"));
    }

    private void apply(MenuItem item, MenuItemRequest r) {
        Category category = categories.findById(r.categoryId()).filter(Category::isUsable)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category not found"));
        item.setCategory(category);
        item.setSku(r.sku().trim());
        item.setName(r.name().trim());
        item.setDescription(blankToNull(r.description()));
        item.setPrice(r.price());
        item.setCostPrice(r.costPrice());
        item.setPreparationTimeMinutes(r.preparationTimeMinutes());
        item.setCalories(r.calories());
        item.setVegetarian(r.vegetarian());
        item.setSpiceLevel(r.spiceLevel());
        item.setSpicy(r.spiceLevel() > 0);
        item.setAvailable(r.available());
        item.setImageUrl(blankToNull(r.imageUrl()));
    }

    private Long userId(String email) {
        return users.findByEmail(email).map(u -> u.getId()).orElse(null);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static ResponseStatusException duplicateSku() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "SKU already exists");
    }
}
