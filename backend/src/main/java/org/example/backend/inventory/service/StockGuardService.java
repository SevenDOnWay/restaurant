package org.example.backend.inventory.service;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Serializes recipe stock checks and cooking deductions through ingredient row locks. */
@Service
public class StockGuardService {
    private final JdbcTemplate jdbc;
    public StockGuardService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public void assertAvailable(Map<Long, Integer> menuQuantities) {
        Map<Long, BigDecimal> needed = aggregate(menuQuantities);
        List<Long> ids = needed.keySet().stream().sorted().toList();
        Map<Long, Map<String,Object>> stocks = lock(ids);
        Map<Long, BigDecimal> held = new HashMap<>();
        for (Long id : needed.keySet()) {
            held.put(id, jdbc.queryForObject("""
                SELECT COALESCE(SUM(mii.quantity_required * oi.quantity * %s), 0)
                FROM order_items oi JOIN orders o ON o.id=oi.order_id
                JOIN menu_item_ingredients mii ON mii.menu_item_id=oi.menu_item_id
                JOIN ingredients i ON i.id=mii.ingredient_id
                WHERE mii.ingredient_id=? AND oi.kitchen_status='QUEUED'
                  AND oi.kitchen_status <> 'CANCELLED' AND o.status <> 'CANCELLED'
                """.formatted(unitFactorSql()), BigDecimal.class, id));
        }
        for (Long id : ids) {
            Map<String,Object> s = stocks.get(id);
            BigDecimal available = ((BigDecimal)s.get("stock_quantity")).subtract(held.get(id)).max(BigDecimal.ZERO);
            if (available.compareTo(needed.get(id)) < 0) {
                String dish = jdbc.queryForObject("SELECT name FROM menu_items WHERE id=?", String.class,
                    firstDishUsing(menuQuantities, id));
                throw conflict(s.get("name").toString(), dish, needed.get(id), available, s.get("unit").toString());
            }
        }
    }

    @Transactional
    public void consumeForOrderItem(Long itemId, Long cookId) {
        List<Map<String,Object>> rows = jdbc.queryForList("""
            SELECT oi.id, oi.order_id, oi.menu_item_id, oi.quantity, o.order_code
            FROM order_items oi JOIN orders o ON o.id=oi.order_id WHERE oi.id=?
            """, itemId);
        if (rows.isEmpty()) return;
        Map<String,Object> item = rows.get(0);
        List<Map<String,Object>> recipe = jdbc.queryForList("""
            SELECT i.id, i.name, i.unit, i.stock_quantity, i.is_active, i.deleted_at,
                   mii.quantity_required * ? * %s AS required
            FROM menu_item_ingredients mii JOIN ingredients i ON i.id=mii.ingredient_id
            WHERE mii.menu_item_id=? AND mii.is_optional=false ORDER BY i.id
            """.formatted(unitFactorSql()), item.get("quantity"), item.get("menu_item_id"));
        if (recipe.isEmpty()) return;
        List<Long> ids = recipe.stream().map(r -> ((Number)r.get("id")).longValue()).sorted().toList();
        lock(ids);
        String note = "Order " + item.get("order_code") + " · item " + itemId;
        for (Map<String,Object> r : recipe) {
            BigDecimal required = (BigDecimal)r.get("required");
            BigDecimal before = jdbc.queryForObject("SELECT stock_quantity FROM ingredients WHERE id=?", BigDecimal.class, r.get("id"));
            if (before.compareTo(required) < 0) throw conflict(r.get("name").toString(),
                dishName(((Number)item.get("menu_item_id")).longValue()), required, before, r.get("unit").toString());
            BigDecimal after = before.subtract(required);
            jdbc.update("UPDATE ingredients SET stock_quantity=?, updated_at=NOW(), updated_by=? WHERE id=?", after, cookId, r.get("id"));
            jdbc.update("INSERT INTO inventory_transactions (ingredient_id,type,quantity_change,quantity_after,note,created_at,created_by) VALUES (?,'USAGE',?,?,?,NOW(),?)",
                r.get("id"), required.negate(), after, note, cookId);
        }
    }

    /** Acquire ingredient locks while the order item is still QUEUED, so its reservation
     * cannot disappear before the stock deduction commits. IDs are always locked in order. */
    @Transactional
    public void lockForOrderItem(Long itemId) {
        lockForOrderItems(List.of(itemId));
    }

    @Transactional
    public void lockForOrderItems(List<Long> itemIds) {
        if (itemIds.isEmpty()) return;
        String placeholders = String.join(",", Collections.nCopies(itemIds.size(), "?"));
        List<Long> ingredientIds = jdbc.queryForList("""
                SELECT DISTINCT mii.ingredient_id FROM menu_item_ingredients mii
                JOIN order_items oi ON oi.menu_item_id=mii.menu_item_id
                WHERE oi.id IN (%s) AND mii.is_optional=false ORDER BY mii.ingredient_id
                """.formatted(placeholders), Long.class, itemIds.toArray());
        lock(ingredientIds.stream().sorted().toList());
    }

    private Map<Long,BigDecimal> aggregate(Map<Long,Integer> lines) {
        Map<Long,BigDecimal> totals = new HashMap<>();
        lines.forEach((menuId, qty) -> jdbc.queryForList("""
            SELECT mii.ingredient_id, SUM(mii.quantity_required * %s) quantity_required
            FROM menu_item_ingredients mii JOIN ingredients i ON i.id=mii.ingredient_id
            WHERE mii.menu_item_id=? AND mii.is_optional=false GROUP BY mii.ingredient_id
            """.formatted(unitFactorSql()), menuId).forEach(row -> totals.merge(((Number)row.get("ingredient_id")).longValue(),
                ((BigDecimal)row.get("quantity_required")).multiply(BigDecimal.valueOf(qty)), BigDecimal::add)));
        return totals;
    }
    private Map<Long,Map<String,Object>> lock(List<Long> ids) {
        Map<Long,Map<String,Object>> out = new HashMap<>();
        for (Long id : ids) out.put(id, jdbc.queryForMap("SELECT id,name,unit,stock_quantity FROM ingredients WHERE id=? FOR UPDATE", id));
        return out;
    }
    private Long firstDishUsing(Map<Long,Integer> lines, Long ingredient) {
        return lines.keySet().stream().filter(id -> Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM menu_item_ingredients WHERE menu_item_id=? AND ingredient_id=?)", Boolean.class,id,ingredient))).findFirst().orElseThrow();
    }
    private String dishName(Long id) { return jdbc.queryForObject("SELECT name FROM menu_items WHERE id=?", String.class, id); }
    private String unitFactorSql() {
        return "CASE " +
                "WHEN lower(mii.unit)='g' AND lower(i.unit)='kg' THEN 0.001::numeric " +
                "WHEN lower(mii.unit)='kg' AND lower(i.unit)='g' THEN 1000::numeric " +
                "WHEN lower(mii.unit)='ml' AND lower(i.unit)='l' THEN 0.001::numeric " +
                "WHEN lower(mii.unit)='l' AND lower(i.unit)='ml' THEN 1000::numeric " +
                "ELSE 1::numeric END";
    }
    private ResponseStatusException conflict(String ingredient, String dish, BigDecimal need, BigDecimal have, String unit) {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Not enough " + ingredient + " for \"" + dish + "\" (need " + fmt(need) + " " + unit + ", available " + fmt(have) + " " + unit + ")");
    }
    private String fmt(BigDecimal value) {
        int scale = Math.max(2, value.stripTrailingZeros().scale());
        return value.setScale(scale, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
