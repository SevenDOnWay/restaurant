package org.example.backend.inventory.service;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.example.backend.inventory.dto.AdjustStockRequest;
import org.example.backend.inventory.dto.IngredientOptions;
import org.example.backend.inventory.dto.IngredientRequest;
import org.example.backend.inventory.dto.IngredientResponse;
import org.example.backend.inventory.dto.IngredientStats;
import org.example.backend.inventory.dto.TransactionResponse;
import org.example.backend.inventory.entity.Ingredient;
import org.example.backend.inventory.entity.InventoryTransaction;
import org.example.backend.inventory.entity.StockMovementType;
import org.example.backend.inventory.entity.StockStatus;
import org.example.backend.inventory.entity.Supplier;
import org.example.backend.inventory.repository.IngredientRepository;
import org.example.backend.inventory.repository.InventoryTransactionRepository;
import org.example.backend.inventory.repository.SupplierRepository;
import org.example.backend.menu.PageResponse;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class IngredientService {

    public static final List<String> CATEGORIES = List.of("Meat & Poultry", "Seafood", "Grains & Dry Goods",
            "Fresh Produce", "Oils & Seasonings", "Beverages & Dairy", "Pantry Essentials");
    public static final List<String> UNITS = List.of("kg", "g", "l", "ml", "pcs", "pack", "box", "bottle", "can", "bag");

    private static final Set<Integer> PAGE_SIZES = Set.of(10, 20, 50, 100);
    private static final Set<String> SORT_FIELDS = Set.of("name", "sku", "category", "stockQuantity",
            "reorderLevel", "costPerUnit", "lastRestockedAt", "updatedAt");

    private final IngredientRepository ingredients;
    private final SupplierRepository suppliers;
    private final InventoryTransactionRepository transactions;
    private final UserRepository users;

    public IngredientService(IngredientRepository ingredients, SupplierRepository suppliers,
                             InventoryTransactionRepository transactions, UserRepository users) {
        this.ingredients = ingredients;
        this.suppliers = suppliers;
        this.transactions = transactions;
        this.users = users;
    }

    // ------------------------------------------------------------------ read

    @Transactional(readOnly = true)
    public PageResponse<IngredientResponse> search(String keyword, String category, Long supplierId,
                                                   StockStatus stockStatus, Boolean active, BigDecimal minStock, BigDecimal maxStock,
                                                   int page, int size, List<String> sort) {
        if (page < 0 || !PAGE_SIZES.contains(size)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page size must be 10, 20, 50 or 100");
        }
        Specification<Ingredient> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.isNull(root.get("deletedAt")));
            if (keyword != null && !keyword.isBlank()) {
                String like = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                Join<Ingredient, Supplier> supplier = root.join("supplier", JoinType.LEFT);
                p.add(cb.or(cb.like(cb.lower(root.get("name")), like),
                        cb.like(cb.lower(root.get("sku")), like),
                        cb.like(cb.lower(supplier.get("name")), like)));
            }
            if (category != null && !category.isBlank()) p.add(cb.equal(root.get("category"), category));
            if (supplierId != null) p.add(cb.equal(root.get("supplier").get("id"), supplierId));
            if (active != null) p.add(cb.equal(root.get("active"), active));
            if (minStock != null) p.add(cb.greaterThanOrEqualTo(root.<BigDecimal>get("stockQuantity"), minStock));
            if (maxStock != null) p.add(cb.lessThanOrEqualTo(root.<BigDecimal>get("stockQuantity"), maxStock));
            if (stockStatus != null) p.add(statusSpec(stockStatus).toPredicate(root, query, cb));
            return cb.and(p.toArray(Predicate[]::new));
        };
        Page<Ingredient> result = ingredients.findAll(spec, PageRequest.of(page, size, toSort(sort)));
        return new PageResponse<>(result.getContent().stream().map(IngredientResponse::from).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public IngredientResponse get(Long id) {
        return IngredientResponse.from(ingredients.findByIdAndDeletedAtIsNull(id).orElseThrow(IngredientService::notFound));
    }

    /** Every live ingredient, unpaged. Used by the older /api/inventory/items endpoint. */
    @Transactional(readOnly = true)
    public List<IngredientResponse> listAll() {
        return ingredients.findByDeletedAtIsNullOrderByIdAsc().stream().map(IngredientResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public IngredientStats stats() {
        Specification<Ingredient> live = (root, query, cb) -> cb.isNull(root.get("deletedAt"));
        return new IngredientStats(
                ingredients.count(live),
                ingredients.count(live.and(statusSpec(StockStatus.OUT))),
                ingredients.count(live.and(statusSpec(StockStatus.CRITICAL))),
                ingredients.count(live.and(statusSpec(StockStatus.LOW))),
                ingredients.count(live.and(statusSpec(StockStatus.OK))),
                ingredients.totalStockValue());
    }

    @Transactional(readOnly = true)
    public IngredientOptions options() {
        return new IngredientOptions(CATEGORIES, UNITS, suppliers.findAllByOrderByNameAsc().stream()
                .map(s -> new IngredientOptions.SupplierOption(s.getId(), s.getName())).toList());
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> history(Long id, int page, int size) {
        if (page < 0 || !PAGE_SIZES.contains(size)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page size must be 10, 20, 50 or 100");
        }
        ingredients.findByIdAndDeletedAtIsNull(id).orElseThrow(IngredientService::notFound);
        Page<InventoryTransaction> result =
                transactions.findByIngredientIdOrderByCreatedAtDescIdDesc(id, PageRequest.of(page, size));
        return new PageResponse<>(result.getContent().stream().map(TransactionResponse::from).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    // ----------------------------------------------------------------- write

    public IngredientResponse create(IngredientRequest r, String email) {
        String sku = r.sku().trim();
        if (ingredients.existsBySkuIgnoreCaseAndDeletedAtIsNull(sku)) throw duplicateSku();
        Ingredient item = new Ingredient();
        apply(item, r);
        BigDecimal opening = r.stockQuantity() == null ? BigDecimal.ZERO : r.stockQuantity();
        item.setStockQuantity(opening);
        Long userId = userId(email);
        OffsetDateTime now = OffsetDateTime.now();
        item.setCreatedAt(now);
        item.setCreatedBy(userId);
        item.setUpdatedAt(now);
        item.setUpdatedBy(userId);
        if (opening.signum() > 0) item.setLastRestockedAt(now);
        Ingredient saved = ingredients.saveAndFlush(item);
        if (opening.signum() > 0) {
            transactions.save(new InventoryTransaction(saved, StockMovementType.INITIAL, opening, opening,
                    "Opening balance", userId));
        }
        return IngredientResponse.from(saved);
    }

    public IngredientResponse update(Long id, IngredientRequest r, String email) {
        Ingredient item = lock(id);
        if (ingredients.existsBySkuIgnoreCaseAndDeletedAtIsNullAndIdNot(r.sku().trim(), id)) throw duplicateSku();
        apply(item, r); // does not touch stock
        item.setUpdatedAt(OffsetDateTime.now());
        item.setUpdatedBy(userId(email));
        return IngredientResponse.from(ingredients.saveAndFlush(item));
    }

    /** Soft delete: old stock movements and recipes keep pointing at the row. */
    public void delete(Long id, String email) {
        Ingredient item = lock(id);
        OffsetDateTime now = OffsetDateTime.now();
        item.setDeletedAt(now);
        item.setActive(false);
        item.setUpdatedAt(now);
        item.setUpdatedBy(userId(email));
    }

    /** Changes stock under a row lock and writes the matching log entry. Stock can never go below zero. */
    public IngredientResponse adjust(Long id, AdjustStockRequest r, String email) {
        Ingredient item = lock(id);
        BigDecimal before = item.getStockQuantity();
        BigDecimal quantity = r.quantity();
        BigDecimal change;
        switch (r.type()) {
            case RESTOCK -> {
                requirePositive(quantity);
                change = quantity;
            }
            case WASTE -> {
                requirePositive(quantity);
                if (quantity.compareTo(before) > 0) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Cannot remove " + quantity.stripTrailingZeros().toPlainString() + " " + item.getUnit()
                                    + ": only " + before.stripTrailingZeros().toPlainString() + " in stock");
                }
                change = quantity.negate();
            }
            case ADJUSTMENT -> {
                change = quantity.subtract(before);
                if (change.signum() == 0) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Counted quantity is the same as the current stock");
                }
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Movement type " + r.type() + " cannot be entered manually");
        }
        BigDecimal after = before.add(change);
        OffsetDateTime now = OffsetDateTime.now();
        Long userId = userId(email);
        item.setStockQuantity(after);
        if (r.type() == StockMovementType.RESTOCK) item.setLastRestockedAt(now);
        item.setUpdatedAt(now);
        item.setUpdatedBy(userId);
        transactions.save(new InventoryTransaction(item, r.type(), change, after, blankToNull(r.note()), userId));
        return IngredientResponse.from(item);
    }

    /** Shortcut for the older /api/inventory/items/{id}/restock endpoint. */
    public void restock(Long id, BigDecimal amount) {
        adjust(id, new AdjustStockRequest(StockMovementType.RESTOCK, amount, "Quick restock"), null);
    }

    // --------------------------------------------------------------- helpers

    private static Specification<Ingredient> statusSpec(StockStatus status) {
        return (root, query, cb) -> {
            Path<BigDecimal> stock = root.get("stockQuantity");
            Path<BigDecimal> reorder = root.get("reorderLevel");
            Expression<BigDecimal> criticalLine = cb.prod(reorder, Ingredient.CRITICAL_RATIO);
            return switch (status) {
                case OUT -> cb.lessThanOrEqualTo(stock, BigDecimal.ZERO);
                case OK -> cb.and(cb.greaterThan(stock, BigDecimal.ZERO), cb.greaterThanOrEqualTo(stock, reorder));
                case CRITICAL -> cb.and(cb.greaterThan(stock, BigDecimal.ZERO), cb.lessThan(stock, reorder),
                        cb.lessThanOrEqualTo(stock, criticalLine));
                case LOW -> cb.and(cb.lessThan(stock, reorder), cb.greaterThan(stock, criticalLine));
            };
        };
    }

    /** Each entry looks like "stockQuantity:desc". Unknown fields are rejected. */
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

    private void apply(Ingredient item, IngredientRequest r) {
        if (!CATEGORIES.contains(r.category())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown category");
        }
        Supplier supplier = null;
        if (r.supplierId() != null) {
            supplier = suppliers.findById(r.supplierId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supplier not found"));
        }
        item.setSku(r.sku().trim());
        item.setName(r.name().trim());
        item.setCategory(r.category());
        item.setUnit(r.unit().trim());
        item.setReorderLevel(r.reorderLevel());
        item.setCostPerUnit(r.costPerUnit());
        item.setSupplier(supplier);
        item.setActive(r.active());
    }

    private Ingredient lock(Long id) {
        return ingredients.findForUpdate(id).orElseThrow(IngredientService::notFound);
    }

    private Long userId(String email) {
        return email == null ? null : users.findByEmail(email).map(User::getId).orElse(null);
    }

    private static void requirePositive(BigDecimal quantity) {
        if (quantity.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be greater than 0");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ingredient not found");
    }

    private static ResponseStatusException duplicateSku() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "SKU already exists");
    }
}
