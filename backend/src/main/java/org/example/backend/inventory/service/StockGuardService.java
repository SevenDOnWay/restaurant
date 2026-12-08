package org.example.backend.inventory.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Moves recipe stock when orders are placed and cancelled.
 *
 * <p>Stock is deducted in the same transaction that creates the order items, so an order only
 * reaches the kitchen if every ingredient was there for it, and orders are served in the order
 * they were placed. The kitchen never touches stock.
 *
 * <p>Lock order: callers lock their order rows first; ingredient rows are always locked last,
 * in id order, in one statement.
 */
@Service
public class StockGuardService {

    /** Stock and movements keep 3 decimals (numeric(14,3)). */
    static final int SCALE = 3;

    private final JdbcTemplate jdbc;

    public StockGuardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Checks and deducts the recipe stock of newly inserted order items, writing one USAGE
     * movement per item and ingredient. Optional recipe lines are not deducted.
     *
     * @throws ResponseStatusException 409 when any ingredient is short; the caller's transaction
     *         then rolls back, so the order is never created
     */
    @Transactional
    public void consumeForOrderItems(List<Long> orderItemIds, Long actorId) {
        if (orderItemIds.isEmpty()) return;
        List<Line> lines = jdbc.query("""
                SELECT oi.id AS order_item_id, o.order_code, m.name AS dish,
                       i.id AS ingredient_id, i.name AS ingredient, i.unit AS stock_unit,
                       mii.unit AS recipe_unit, fn_unit_factor(mii.unit, i.unit) AS factor,
                       mii.quantity_required, oi.quantity
                  FROM order_items oi
                  JOIN orders o ON o.id = oi.order_id
                  JOIN menu_items m ON m.id = oi.menu_item_id
                  JOIN menu_item_ingredients mii ON mii.menu_item_id = oi.menu_item_id AND mii.is_optional = false
                  JOIN ingredients i ON i.id = mii.ingredient_id
                 WHERE oi.id IN (%s)
                 ORDER BY oi.id, i.id
                """.formatted(placeholders(orderItemIds.size())),
                (rs, n) -> {
                    BigDecimal factor = rs.getBigDecimal("factor");
                    if (factor == null) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                "Recipe for \"" + rs.getString("dish") + "\" uses " + rs.getString("recipe_unit")
                                        + " but " + rs.getString("ingredient") + " is stocked in " + rs.getString("stock_unit"));
                    }
                    BigDecimal amount = rs.getBigDecimal("quantity_required").multiply(factor)
                            .multiply(BigDecimal.valueOf(rs.getInt("quantity")))
                            .setScale(SCALE, RoundingMode.HALF_UP);
                    return new Line(rs.getLong("order_item_id"), rs.getString("order_code"), rs.getString("dish"),
                            rs.getLong("ingredient_id"), rs.getString("ingredient"), rs.getString("stock_unit"), amount);
                },
                orderItemIds.toArray());
        if (lines.isEmpty()) return;  // no item has a recipe

        Map<Long, BigDecimal> needed = new LinkedHashMap<>();
        for (Line l : lines) needed.merge(l.ingredientId(), l.amount(), BigDecimal::add);
        Map<Long, BigDecimal> stock = lockStock(needed.keySet());

        for (Line l : lines) {
            BigDecimal need = needed.get(l.ingredientId());
            BigDecimal have = stock.get(l.ingredientId());
            if (have.compareTo(need) < 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Not enough " + l.ingredient()
                        + " for \"" + l.dish() + "\" (need " + fmt(need) + " " + l.unit()
                        + ", available " + fmt(have) + " " + l.unit() + ")");
            }
        }

        writeMovements(lines, stock, "USAGE", actorId, l -> "Order " + l.orderCode() + " · item " + l.orderItemId(), true);
    }

    /**
     * Gives back what these order items still hold: their USAGE movements minus any RETURN
     * already written. Items placed before stock moved at placement hold nothing and are skipped.
     */
    @Transactional
    public void returnForOrderItems(List<Long> orderItemIds, Long actorId) {
        if (orderItemIds.isEmpty()) return;
        List<Line> lines = jdbc.query("""
                SELECT t.order_item_id, o.order_code, i.id AS ingredient_id, i.name AS ingredient, i.unit,
                       -SUM(t.quantity_change) AS held
                  FROM inventory_transactions t
                  JOIN order_items oi ON oi.id = t.order_item_id
                  JOIN orders o ON o.id = oi.order_id
                  JOIN ingredients i ON i.id = t.ingredient_id
                 WHERE t.order_item_id IN (%s) AND t.type IN ('USAGE', 'RETURN')
                 GROUP BY t.order_item_id, o.order_code, i.id, i.name, i.unit
                HAVING SUM(t.quantity_change) < 0
                 ORDER BY t.order_item_id, i.id
                """.formatted(placeholders(orderItemIds.size())),
                (rs, n) -> new Line(rs.getLong("order_item_id"), rs.getString("order_code"), null,
                        rs.getLong("ingredient_id"), rs.getString("ingredient"), rs.getString("unit"),
                        rs.getBigDecimal("held")),
                orderItemIds.toArray());
        if (lines.isEmpty()) return;

        TreeSet<Long> ids = new TreeSet<>();
        lines.forEach(l -> ids.add(l.ingredientId()));
        Map<Long, BigDecimal> stock = lockStock(ids);
        writeMovements(lines, stock, "RETURN", actorId,
                l -> "Cancelled order " + l.orderCode() + " · item " + l.orderItemId(), false);
    }

    /** Locks the ingredient rows in id order and returns their current stock. */
    private Map<Long, BigDecimal> lockStock(java.util.Collection<Long> ingredientIds) {
        List<Long> sorted = new ArrayList<>(new TreeSet<>(ingredientIds));
        Map<Long, BigDecimal> stock = new LinkedHashMap<>();
        jdbc.query("SELECT id, stock_quantity FROM ingredients WHERE id IN (%s) ORDER BY id FOR UPDATE"
                        .formatted(placeholders(sorted.size())),
                rs -> { stock.put(rs.getLong("id"), rs.getBigDecimal("stock_quantity")); },
                sorted.toArray());
        return stock;
    }

    /**
     * Applies the lines to stock in one UPDATE and records them in one INSERT. quantity_after
     * is the running balance, so several items using one ingredient read as a sequence.
     */
    private void writeMovements(List<Line> lines, Map<Long, BigDecimal> stock, String type, Long actorId,
                                java.util.function.Function<Line, String> note, boolean deduct) {
        Map<Long, BigDecimal> balance = new LinkedHashMap<>(stock);
        List<Object> txArgs = new ArrayList<>();
        for (Line l : lines) {
            BigDecimal change = deduct ? l.amount().negate() : l.amount();
            BigDecimal after = balance.get(l.ingredientId()).add(change);
            balance.put(l.ingredientId(), after);
            Collections.addAll(txArgs, l.ingredientId(), type, change, after, note.apply(l), actorId, l.orderItemId());
        }

        List<Object> stockArgs = new ArrayList<>();
        stockArgs.add(actorId);
        balance.forEach((id, after) -> { stockArgs.add(id); stockArgs.add(after); });
        jdbc.update("""
                UPDATE ingredients i SET stock_quantity = v.qty, updated_by = ?
                  FROM (VALUES %s) AS v(id, qty)
                 WHERE i.id = v.id
                """.formatted(rows(balance.size(), "(?::bigint, ?::numeric)")),
                stockArgs.toArray());

        jdbc.update("""
                INSERT INTO inventory_transactions
                       (ingredient_id, type, quantity_change, quantity_after, note, created_by, order_item_id, created_at)
                VALUES %s
                """.formatted(rows(lines.size(), "(?, ?, ?, ?, ?, ?, ?, NOW())")),
                txArgs.toArray());
    }

    private static String placeholders(int n) {
        return String.join(",", Collections.nCopies(n, "?"));
    }

    private static String rows(int n, String row) {
        return String.join(", ", Collections.nCopies(n, row));
    }

    private static String fmt(BigDecimal value) {
        int scale = Math.max(2, value.stripTrailingZeros().scale());
        return value.setScale(scale, RoundingMode.HALF_UP).toPlainString();
    }

    /** One order item's need for one ingredient, in the ingredient's stock unit. */
    private record Line(long orderItemId, String orderCode, String dish, long ingredientId,
                        String ingredient, String unit, BigDecimal amount) {}
}
