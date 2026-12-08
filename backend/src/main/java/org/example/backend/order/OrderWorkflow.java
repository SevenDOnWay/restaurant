package org.example.backend.order;

import org.example.backend.inventory.service.StockGuardService;
import org.example.backend.kitchen.service.KitchenService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * Moves orders between statuses, checked against {@link OrderTransitions}.
 * Kitchen-driven moves (PREPARING, READY) stay in KitchenService.syncOrderStatus, reused here.
 */
@Service
public class OrderWorkflow {

    private final JdbcTemplate jdbcTemplate;
    private final KitchenService kitchenService;
    private final StockGuardService stockGuard;

    public OrderWorkflow(JdbcTemplate jdbcTemplate, KitchenService kitchenService, StockGuardService stockGuard) {
        this.jdbcTemplate = jdbcTemplate;
        this.kitchenService = kitchenService;
        this.stockGuard = stockGuard;
    }

    /** Cancels an order the kitchen has not started yet, and frees its table. */
    @Transactional
    public void cancel(Long orderId, Long actorId) {
        Map<String, Object> order = lockForUpdate(orderId);
        OrderStatus current = OrderStatus.from(order.get("status"));
        OrderTransitions.requireTransition(current, OrderStatus.CANCELLED, (String) order.get("payment_status"));

        // The order row can lag behind its items; a started item also means the kitchen has begun.
        Integer started = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM order_items WHERE order_id = ? AND kitchen_status NOT IN ('QUEUED', 'CANCELLED')",
            Integer.class,
            orderId
        );
        if (started != null && started > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Order can no longer be cancelled: the kitchen has started it");
        }

        List<Long> queuedIds = jdbcTemplate.queryForList(
            "SELECT id FROM order_items WHERE order_id = ? AND kitchen_status = 'QUEUED' ORDER BY id",
            Long.class,
            orderId
        );
        jdbcTemplate.update(
            "UPDATE order_items SET kitchen_status = 'CANCELLED', updated_by = ? WHERE order_id = ? AND kitchen_status = 'QUEUED'",
            actorId, orderId
        );
        // Stock was deducted when the items were placed; nothing was cooked, so give it back.
        stockGuard.returnForOrderItems(queuedIds, actorId);
        jdbcTemplate.update(
            // chk_orders_cancel requires cancelled_at whenever status is CANCELLED
            "UPDATE orders SET status = 'CANCELLED', cancelled_at = NOW(), updated_by = ?, updated_at = NOW() WHERE id = ?",
            actorId, orderId
        );
        releaseTableIfFree(order.get("table_id"));
        kitchenService.notifyOrderChangedAfterCommit();
    }

    /** Closes a paid order. Call lockForUpdate first when the table is released in the same transaction. */
    @Transactional
    public void complete(Long orderId) {
        Map<String, Object> order = lockOrder(orderId);
        OrderStatus current = OrderStatus.from(order.get("status"));
        OrderTransitions.requireTransition(current, OrderStatus.COMPLETED, (String) order.get("payment_status"));

        jdbcTemplate.update(
            "UPDATE orders SET status = 'COMPLETED', completed_at = NOW(), updated_at = NOW() WHERE id = ?",
            orderId
        );
    }

    /** Recomputes PREPARING / READY from the order's kitchen items. */
    @Transactional
    public void syncFromKitchen(Long orderId) {
        kitchenService.syncOrderStatus(orderId);
    }

    /** Marks a table AVAILABLE once it has no open unpaid order left. */
    public void releaseTableIfFree(Object tableId) {
        if (tableId == null) {
            return;
        }
        long id = ((Number) tableId).longValue();
        jdbcTemplate.update("""
            UPDATE restaurant_tables SET status = 'AVAILABLE', updated_at = NOW()
            WHERE id = ? AND NOT EXISTS (
                SELECT 1 FROM orders WHERE table_id = ? AND payment_status = 'UNPAID'
                    AND status NOT IN ('CANCELLED', 'COMPLETED')
            )
        """,
            id, id
        );
    }

    /**
     * Locks an order for a change that may also touch its table (cancel, pay), and returns
     * status, payment_status, table_id and total_amount.
     *
     * <p>Lock order used across the app: {@code restaurant_tables -> orders -> order_items}.
     * PosService.createOrder locks the table and then the order, and the kitchen locks the
     * order before its items, so taking the locks in this order cannot deadlock with them.
     * An order never moves to another table, so reading table_id before locking is safe.
     */
    @Transactional
    public Map<String, Object> lockForUpdate(Long orderId) {
        List<Map<String, Object>> peek = jdbcTemplate.queryForList(
            "SELECT table_id FROM orders WHERE id = ?",
            orderId
        );
        if (peek.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }
        Object tableId = peek.get(0).get("table_id");
        if (tableId != null) {
            jdbcTemplate.queryForList("SELECT id FROM restaurant_tables WHERE id = ? FOR UPDATE", tableId);
        }
        return lockOrder(orderId);
    }

    private Map<String, Object> lockOrder(Long orderId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "SELECT status, payment_status, table_id, total_amount FROM orders WHERE id = ? FOR UPDATE",
            orderId
        );
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }
        return rows.get(0);
    }
}
