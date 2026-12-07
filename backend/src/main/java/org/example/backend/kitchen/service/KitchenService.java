package org.example.backend.kitchen.service;

import org.example.backend.kitchen.dto.KitchenLineItemDto;
import org.example.backend.kitchen.dto.KitchenTicketDto;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.example.backend.inventory.service.StockGuardService;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class KitchenService {

    private final JdbcTemplate jdbcTemplate;
    private final StockGuardService stockGuard;
    private final KitchenSseService kitchenSseService;

    public KitchenService(JdbcTemplate jdbcTemplate, KitchenSseService kitchenSseService, StockGuardService stockGuard) {
        this.jdbcTemplate = jdbcTemplate;
        this.kitchenSseService = kitchenSseService;
        this.stockGuard = stockGuard;
    }

    @Transactional(readOnly = true)
    public List<KitchenTicketDto> getActiveTickets() {
        String sql = """
            SELECT
                o.id AS order_id,
                o.order_code,
                o.order_type,
                o.note AS order_note,
                COALESCE(t.table_number, CASE WHEN o.order_type = 'DELIVERY' THEN 'Delivery' ELSE 'Takeaway' END) AS table_label,
                TO_CHAR(o.ordered_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'HH24:MI') AS ordered_time,
                GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (NOW() - o.ordered_at)) / 60))::int AS elapsed_minutes,
                COALESCE(od.recipient_name, u.full_name, 'Guest') AS server_name,
                od.delivery_address,
                oi.id AS item_id,
                COALESCE(m.name, 'Dish Item') AS dish_name,
                oi.quantity,
                COALESCE(oi.note, '') AS item_note,
                oi.kitchen_status,
                TO_CHAR(oi.started_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'HH24:MI') AS started_time
            FROM orders o
            JOIN order_items oi ON oi.order_id = o.id
            LEFT JOIN menu_items m ON m.id = oi.menu_item_id
            LEFT JOIN restaurant_tables t ON t.id = o.table_id
            LEFT JOIN order_deliveries od ON od.order_id = o.id
            LEFT JOIN users u ON u.id = COALESCE(o.created_by, o.customer_id)
            WHERE o.status NOT IN ('CANCELLED', 'COMPLETED')
              AND oi.kitchen_status IN ('QUEUED', 'COOKING', 'READY')
            ORDER BY o.ordered_at ASC, oi.id ASC
        """;

        Map<Long, TicketBuilder> grouped = new LinkedHashMap<>();

        jdbcTemplate.query(sql, rs -> {
            Long orderId = rs.getLong("order_id");
            TicketBuilder builder = grouped.computeIfAbsent(orderId, id -> {
                try {
                    int elapsed = rs.getInt("elapsed_minutes");
                    String urgency = elapsed >= 20 ? "RUSH" : (elapsed >= 12 ? "WARN" : "NORMAL");
                    String orderCode = rs.getString("order_code");
                    String shortTicket = orderCode != null && orderCode.contains("-")
                            ? "K-" + orderCode.substring(orderCode.lastIndexOf('-') + 1)
                            : "K-" + id;
                    return new TicketBuilder(
                            shortTicket,
                            String.valueOf(id),
                            orderCode,
                            rs.getString("table_label"),
                            rs.getString("order_type"),
                            rs.getString("ordered_time"),
                            elapsed,
                            urgency,
                            rs.getString("server_name"),
                            rs.getString("order_note"),
                            rs.getString("delivery_address")
                    );
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            builder.items.add(new KitchenLineItemDto(
                    String.valueOf(rs.getLong("item_id")),
                    rs.getString("dish_name"),
                    rs.getInt("quantity"),
                    rs.getString("item_note"),
                    rs.getString("kitchen_status"),
                    rs.getString("started_time")
            ));
        });

        return grouped.values().stream().map(TicketBuilder::build).toList();
    }

    @Transactional
    public List<KitchenTicketDto> advanceItemStatus(Long itemId, String userEmail) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT order_id FROM order_items WHERE id = ?",
                itemId
        );
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Kitchen item not found");
        }

        Long orderId = ((Number) rows.get(0).get("order_id")).longValue();
        // Order lock first (lock order: orders -> order_items), so this waits for a running cancel
        lockOrderForKitchen(orderId);
        String current = jdbcTemplate.queryForObject(
                "SELECT kitchen_status FROM order_items WHERE id = ? FOR UPDATE",
                String.class,
                itemId
        );
        Long cookId = resolveCookId(userEmail);

        if ("QUEUED".equalsIgnoreCase(current)) {
            stockGuard.lockForOrderItem(itemId);
            int changed = jdbcTemplate.update(
                    "UPDATE order_items SET kitchen_status = 'COOKING', started_at = COALESCE(started_at, NOW()), cook_id = COALESCE(cook_id, ?), updated_by = ? WHERE id = ? AND kitchen_status='QUEUED'",
                    cookId, cookId, itemId
            );
            if (changed == 1) stockGuard.consumeForOrderItem(itemId, cookId);
        } else if ("COOKING".equalsIgnoreCase(current)) {
            // chk_order_items_times requires ready_at >= started_at
            jdbcTemplate.update(
                    "UPDATE order_items SET kitchen_status = 'READY', started_at = COALESCE(started_at, NOW()), ready_at = GREATEST(NOW(), COALESCE(started_at, NOW())), cook_id = COALESCE(cook_id, ?), updated_by = ? WHERE id = ?",
                    cookId, cookId, itemId
            );
        }

        syncOrderStatus(orderId);
        List<KitchenTicketDto> updated = getActiveTickets();
        scheduleBroadcastAfterCommit(updated);
        return updated;
    }

    @Transactional
    public List<KitchenTicketDto> bumpTicket(Long orderId, String userEmail) {
        lockOrderForKitchen(orderId);

        Long cookId = resolveCookId(userEmail);
        Integer unreadyCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_items WHERE order_id = ? AND kitchen_status IN ('QUEUED', 'COOKING')",
                Integer.class,
                orderId
        );

        if (unreadyCount != null && unreadyCount > 0) {
            List<Long> queuedIds = jdbcTemplate.queryForList("SELECT id FROM order_items WHERE order_id=? AND kitchen_status='QUEUED' ORDER BY id FOR UPDATE", Long.class, orderId);
            stockGuard.lockForOrderItems(queuedIds);
            for (Long queuedId : queuedIds) {
                int changed = jdbcTemplate.update("UPDATE order_items SET kitchen_status='READY', started_at=COALESCE(started_at,NOW()), ready_at=GREATEST(NOW(),COALESCE(started_at,NOW())), cook_id=COALESCE(cook_id,?), updated_by=? WHERE id=? AND kitchen_status='QUEUED'", cookId, cookId, queuedId);
                if (changed == 1) stockGuard.consumeForOrderItem(queuedId, cookId);
            }
            jdbcTemplate.update(
                    "UPDATE order_items SET kitchen_status = 'READY', started_at = COALESCE(started_at, NOW()), ready_at = GREATEST(NOW(), COALESCE(started_at, NOW())), cook_id = COALESCE(cook_id, ?), updated_by = ? WHERE order_id = ? AND kitchen_status = 'COOKING'",
                    cookId, cookId, orderId
            );
            jdbcTemplate.update(
                    "UPDATE orders SET status = 'READY', updated_by = ? WHERE id = ? AND status NOT IN ('CANCELLED', 'COMPLETED')",
                    cookId, orderId
            );
        } else {
            jdbcTemplate.update(
                    "UPDATE order_items SET kitchen_status = 'SERVED', updated_by = ? WHERE order_id = ? AND kitchen_status = 'READY'",
                    cookId, orderId
            );
            jdbcTemplate.update(
                    "UPDATE orders SET status = 'SERVED', updated_by = ? WHERE id = ? AND status NOT IN ('CANCELLED', 'COMPLETED')",
                    cookId, orderId
            );
        }

        List<KitchenTicketDto> updated = getActiveTickets();
        scheduleBroadcastAfterCommit(updated);
        return updated;
    }

    /**
     * Locks the order row before its items are changed. OrderWorkflow.cancel holds the same lock
     * while it checks that no item has started, so a cook and a cashier cannot both win:
     * whoever comes second waits, then sees the other's result (409 here if it was cancelled).
     */
    private void lockOrderForKitchen(Long orderId) {
        List<String> status = jdbcTemplate.queryForList(
                "SELECT status FROM orders WHERE id = ? FOR UPDATE",
                String.class,
                orderId
        );
        if (status.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }
        if ("CANCELLED".equals(status.get(0))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order was cancelled");
        }
    }

    public void notifyOrderChangedAfterCommit() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    kitchenSseService.broadcast(getActiveTickets());
                }
            });
        } else {
            kitchenSseService.broadcast(getActiveTickets());
        }
    }

    private void scheduleBroadcastAfterCommit(List<KitchenTicketDto> snapshot) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    kitchenSseService.broadcast(snapshot);
                }
            });
        } else {
            kitchenSseService.broadcast(snapshot);
        }
    }

    /**
     * Derives PREPARING / READY from the order's items. The status guards in the SQL below
     * follow the transition table in org.example.backend.order.OrderTransitions.
     */
    public void syncOrderStatus(Long orderId) {
        Map<String, Object> counts = jdbcTemplate.queryForMap("""
            SELECT
                COUNT(*) FILTER (WHERE kitchen_status IN ('QUEUED', 'COOKING')) AS pending_cnt,
                COUNT(*) FILTER (WHERE kitchen_status IN ('COOKING', 'READY', 'SERVED')) AS started_cnt,
                COUNT(*) FILTER (WHERE kitchen_status = 'READY') AS ready_cnt
            FROM order_items
            WHERE order_id = ? AND kitchen_status <> 'CANCELLED'
        """, orderId);

        long pending = ((Number) counts.get("pending_cnt")).longValue();
        long started = ((Number) counts.get("started_cnt")).longValue();
        long ready = ((Number) counts.get("ready_cnt")).longValue();

        if (pending == 0 && ready > 0) {
            jdbcTemplate.update(
                    "UPDATE orders SET status = 'READY' WHERE id = ? AND status IN ('PENDING', 'CONFIRMED', 'PREPARING')",
                    orderId
            );
        } else if (started > 0) {
            jdbcTemplate.update(
                    "UPDATE orders SET status = 'PREPARING' WHERE id = ? AND status IN ('PENDING', 'CONFIRMED', 'READY')",
                    orderId
            );
        }
    }

    private Long resolveCookId(String userEmail) {
        if (userEmail == null || userEmail.isBlank()) return null;
        List<Long> ids = jdbcTemplate.query(
                "SELECT id FROM users WHERE email = ? LIMIT 1",
                (rs, rowNum) -> rs.getLong("id"),
                userEmail
        );
        return ids.isEmpty() ? null : ids.get(0);
    }

    private static final class TicketBuilder {
        final String ticketId;
        final String orderId;
        final String orderCode;
        final String tableNumber;
        final String orderType;
        final String createdAt;
        final int elapsedMinutes;
        final String urgency;
        final String serverName;
        final String note;
        final String deliveryAddress;
        final List<KitchenLineItemDto> items = new ArrayList<>();

        TicketBuilder(String ticketId, String orderId, String orderCode, String tableNumber, String orderType,
                      String createdAt, int elapsedMinutes, String urgency, String serverName,
                      String note, String deliveryAddress) {
            this.ticketId = ticketId;
            this.orderId = orderId;
            this.orderCode = orderCode;
            this.tableNumber = tableNumber;
            this.orderType = orderType;
            this.createdAt = createdAt;
            this.elapsedMinutes = elapsedMinutes;
            this.urgency = urgency;
            this.serverName = serverName;
            this.note = note;
            this.deliveryAddress = deliveryAddress;
        }

        KitchenTicketDto build() {
            return new KitchenTicketDto(
                    ticketId, orderId, orderCode, tableNumber, orderType,
                    createdAt, elapsedMinutes, urgency, serverName, note, deliveryAddress, items
            );
        }
    }
}
