package org.example.backend.pos.service;

import org.example.backend.kitchen.service.KitchenService;
import org.example.backend.inventory.service.StockGuardService;
import org.example.backend.notification.NotificationEvents.OrderPaidEvent;
import org.example.backend.order.OrderStatus;
import org.example.backend.order.OrderTransitions;
import org.example.backend.order.OrderWorkflow;
import org.example.backend.pos.dto.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PosService {

    private static final BigDecimal TAX_RATE = new BigDecimal("0.08");
    private static final ZoneId RESTAURANT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Set<String> PAYMENT_METHODS = Set.of("CASH", "CARD", "BANK_TRANSFER", "E_WALLET");

    private final JdbcTemplate jdbcTemplate;
    private final KitchenService kitchenService;
    private final OrderWorkflow orderWorkflow;
    private final StockGuardService stockGuard;
    private final ApplicationEventPublisher events;

    public PosService(JdbcTemplate jdbcTemplate, KitchenService kitchenService, OrderWorkflow orderWorkflow,
                      StockGuardService stockGuard, ApplicationEventPublisher events) {
        this.jdbcTemplate = jdbcTemplate;
        this.kitchenService = kitchenService;
        this.orderWorkflow = orderWorkflow;
        this.stockGuard = stockGuard;
        this.events = events;
    }

    /** Opens a dine-in order for a table, or adds dishes to the order that is already open. */
    @Transactional
    public TableOrderResponse createOrder(CreateOrderRequest request, String userEmail) {
        // Locking the table row stops two cashiers from opening two orders for one table.
        List<Map<String, Object>> tables = jdbcTemplate.queryForList(
            "SELECT capacity, status FROM restaurant_tables WHERE id = ? AND deleted_at IS NULL AND is_active = true FOR UPDATE",
            request.tableId()
        );
        if (tables.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found");
        }
        String tableStatus = String.valueOf(tables.get(0).get("status")).toUpperCase();
        if (Set.of("OUT_OF_SERVICE", "CLEANING", "DIRTY").contains(tableStatus)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Table is out of service");
        }
        int capacity = ((Number) tables.get(0).get("capacity")).intValue();
        if (request.guestCount() > capacity) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This table seats at most " + capacity + " guests");
        }

        List<NewLine> lines = new ArrayList<>();
        BigDecimal added = BigDecimal.ZERO;
        for (CreateOrderRequest.Item item : request.items()) {
            List<BigDecimal> prices = jdbcTemplate.query(
                "SELECT price FROM menu_items WHERE id = ? AND is_active = true AND is_available = true AND deleted_at IS NULL",
                (rs, rowNum) -> rs.getBigDecimal("price"),
                item.menuItemId()
            );
            if (prices.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "A selected dish is no longer available");
            }
            BigDecimal lineTotal = prices.get(0).multiply(BigDecimal.valueOf(item.quantity()));
            lines.add(new NewLine(item.menuItemId(), item.quantity(), prices.get(0), lineTotal));
            added = added.add(lineTotal);
        }
        // Lock order: table -> order -> ingredients (StockGuardService locks ingredients last).
        List<Long> openOrders = jdbcTemplate.query(
            "SELECT id FROM orders WHERE table_id = ? AND payment_status = 'UNPAID' AND status NOT IN ('CANCELLED', 'COMPLETED') ORDER BY ordered_at ASC LIMIT 1 FOR UPDATE",
            (rs, rowNum) -> rs.getLong("id"),
            request.tableId()
        );
        BigDecimal addedTax = added.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal addedTotal = added.add(addedTax);

        Long userId = findUserId(userEmail);
        Long orderId;
        if (openOrders.isEmpty()) {
            orderId = insertRow("orders", true,
                col("order_code", nextCode("orders", "order_code", "ORD")),
                col("table_id", request.tableId()),
                raw("order_type", "'DINE_IN'"),
                raw("status", "'PENDING'"),
                raw("payment_status", "'UNPAID'"),
                col("guest_count", request.guestCount()),
                col("subtotal", added),
                col("tax_amount", addedTax),
                col("total_amount", addedTotal),
                raw("ordered_at", "NOW()"),
                raw("created_at", "NOW()"),
                raw("updated_at", "NOW()"),
                col("created_by", userId),
                col("updated_by", userId)
            );
        } else {
            orderId = openOrders.get(0);
            // Amounts are added on top, so any discount already on the order is kept.
            updateRow("orders", "id = ?", orderId,
                col("guest_count", request.guestCount()),
                add("subtotal", added),
                add("tax_amount", addedTax),
                add("total_amount", addedTotal),
                raw("updated_at", "NOW()"),
                col("updated_by", userId)
            );
        }

        List<Long> newItemIds = new ArrayList<>();
        for (NewLine line : lines) {
            newItemIds.add(insertRow("order_items", true,
                col("order_id", orderId),
                col("menu_item_id", line.menuItemId()),
                col("quantity", line.quantity()),
                col("unit_price", line.unitPrice()),
                col("line_total", line.lineTotal()),
                raw("created_at", "NOW()"),
                raw("updated_at", "NOW()")
            ));
        }
        // Deduct the recipe stock now, so only orders the pantry can cover reach the kitchen.
        // A shortage throws 409 and rolls back the whole order.
        stockGuard.consumeForOrderItems(newItemIds, userId);

        jdbcTemplate.update(
            "UPDATE restaurant_tables SET status = 'OCCUPIED', updated_at = NOW() WHERE id = ?",
            request.tableId()
        );

        // Notify the kitchen only once the order is really saved.
        kitchenService.notifyOrderChangedAfterCommit();

        return new TableOrderResponse(String.valueOf(orderId), getTables(), getUnpaidOrders());
    }

    public List<TableDto> getTables() {
        String sql = """
            SELECT 
                t.id,
                t.table_number,
                t.capacity,
                t.zone,
                t.status AS raw_status,
                o.id AS unpaid_order_id,
                o.guest_count,
                COALESCE(o.total_amount, 0) AS current_order_total,
                TO_CHAR(o.ordered_at, 'HH24:MI') AS seated_at
            FROM restaurant_tables t
            LEFT JOIN orders o ON o.table_id = t.id 
                AND o.payment_status = 'UNPAID' 
                AND o.status NOT IN ('CANCELLED', 'COMPLETED')
            WHERE (t.deleted_at IS NULL OR t.deleted_at > NOW()) AND t.is_active = true
            ORDER BY t.table_number ASC
        """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            String id = String.valueOf(rs.getLong("id"));
            String tableNumber = rs.getString("table_number");
            int capacity = rs.getInt("capacity");
            String zone = mapZone(rs.getString("zone"));
            String rawStatus = rs.getString("raw_status");

            long orderIdVal = rs.getLong("unpaid_order_id");
            String unpaidOrderId = rs.wasNull() ? null : String.valueOf(orderIdVal);

            int guestCount = rs.getInt("guest_count");
            boolean guestNull = rs.wasNull();
            Integer currentGuests = null;
            if (!guestNull && guestCount > 0) {
                currentGuests = guestCount;
            } else if (unpaidOrderId != null) {
                currentGuests = capacity;
            }

            String seatedAt = rs.getString("seated_at");
            double orderTotal = rs.getDouble("current_order_total");
            Double currentOrderTotal = unpaidOrderId != null ? orderTotal : null;

            String status;
            if (unpaidOrderId != null) {
                status = "OCCUPIED";
            } else if ("RESERVED".equalsIgnoreCase(rawStatus)) {
                status = "RESERVED";
            } else if ("OCCUPIED".equalsIgnoreCase(rawStatus)) {
                status = "OCCUPIED";
            } else if ("OUT_OF_SERVICE".equalsIgnoreCase(rawStatus) || "CLEANING".equalsIgnoreCase(rawStatus) || "DIRTY".equalsIgnoreCase(rawStatus)) {
                status = "OUT_OF_SERVICE";
            } else {
                status = "AVAILABLE";
            }

            return new TableDto(
                id,
                tableNumber,
                capacity,
                zone,
                status,
                currentGuests,
                seatedAt,
                currentOrderTotal,
                unpaidOrderId
            );
        });
    }

    @Transactional
    public List<TableDto> updateTableStatus(Long tableId, String status) {
        String dbStatus = switch (status.toUpperCase()) {
            case "AVAILABLE" -> "AVAILABLE";
            case "OCCUPIED" -> "OCCUPIED";
            case "RESERVED" -> "RESERVED";
            default -> "OUT_OF_SERVICE";
        };

        jdbcTemplate.update(
            "UPDATE restaurant_tables SET status = ?, updated_at = NOW() WHERE id = ?",
            dbStatus,
            tableId
        );
        return getTables();
    }

    public List<ReservationDto> getReservations() {
        String sql = """
            SELECT 
                r.id,
                r.reservation_code,
                r.contact_name,
                r.contact_phone,
                r.party_size,
                TO_CHAR(r.start_time, 'HH24:MI') AS res_time,
                TO_CHAR(r.start_time, 'YYYY-MM-DD') AS res_date,
                r.status AS raw_status,
                t.table_number,
                COALESCE(t.zone, 'INDOOR') AS zone
            FROM reservations r
            LEFT JOIN reservation_tables rt ON r.id = rt.reservation_id
            LEFT JOIN restaurant_tables t ON rt.table_id = t.id
            ORDER BY r.start_time ASC
        """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            String id = String.valueOf(rs.getLong("id"));
            String contactName = rs.getString("contact_name");
            String phone = rs.getString("contact_phone");
            int partySize = rs.getInt("party_size");
            String time = rs.getString("res_time");
            String date = rs.getString("res_date");
            String rawStatus = rs.getString("raw_status");
            String tableNumber = rs.getString("table_number");
            String zone = mapZone(rs.getString("zone"));

            String status = "CONFIRMED";
            if ("SEATED".equalsIgnoreCase(rawStatus) || "COMPLETED".equalsIgnoreCase(rawStatus)) {
                status = "SEATED";
            } else if ("CANCELLED".equalsIgnoreCase(rawStatus) || "NO_SHOW".equalsIgnoreCase(rawStatus)) {
                status = "CANCELLED";
            }

            return new ReservationDto(
                id,
                contactName,
                phone,
                time != null ? time : "12:00",
                date != null ? date : "2026-11-08",
                partySize,
                zone,
                tableNumber,
                status
            );
        });
    }

    @Transactional
    public SeatReservationResponse seatReservation(Long resId, String tableNumber) {
        List<Long> tableIds = jdbcTemplate.query(
            "SELECT id FROM restaurant_tables WHERE table_number = ? LIMIT 1",
            (rs, rowNum) -> rs.getLong("id"),
            tableNumber
        );

        Long tableId = tableIds.isEmpty() ? null : tableIds.get(0);

        if (tableId != null) {
            jdbcTemplate.update("DELETE FROM reservation_tables WHERE reservation_id = ?", resId);
            jdbcTemplate.update("INSERT INTO reservation_tables (reservation_id, table_id, created_at) VALUES (?, ?, NOW())", resId, tableId);
            jdbcTemplate.update("UPDATE restaurant_tables SET status = 'OCCUPIED', updated_at = NOW() WHERE id = ?", tableId);
        }

        jdbcTemplate.update("UPDATE reservations SET status = 'SEATED', updated_at = NOW() WHERE id = ?", resId);

        return new SeatReservationResponse(getReservations(), getTables());
    }

    public List<UnpaidOrderDto> getUnpaidOrders() {
        String orderSql = """
            SELECT 
                o.id,
                o.order_code,
                COALESCE(t.table_number, 'Bar') AS table_number,
                TO_CHAR(o.ordered_at, 'HH24:MI') AS opened_at,
                COALESCE(o.subtotal, 0) AS subtotal,
                COALESCE(o.tax_amount, 0) AS tax_amount,
                COALESCE(o.total_amount, 0) AS total_amount,
                COALESCE(u.full_name, 'Floor Staff') AS waiter_name,
                o.status,
                NOT EXISTS (
                    SELECT 1 FROM order_items si
                    WHERE si.order_id = o.id AND si.kitchen_status NOT IN ('QUEUED', 'CANCELLED')
                ) AS kitchen_not_started
            FROM orders o
            LEFT JOIN restaurant_tables t ON o.table_id = t.id
            LEFT JOIN users u ON o.created_by = u.id
            WHERE o.payment_status = 'UNPAID' AND o.status NOT IN ('CANCELLED', 'COMPLETED')
            ORDER BY o.ordered_at ASC
        """;

        List<UnpaidOrderDto> results = new ArrayList<>();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(orderSql);

        for (Map<String, Object> row : rows) {
            Long orderId = ((Number) row.get("id")).longValue();
            String tableNumber = (String) row.get("table_number");
            String openedAt = (String) row.get("opened_at");
            double subtotal = ((Number) row.get("subtotal")).doubleValue();
            double tax = ((Number) row.get("tax_amount")).doubleValue();
            double total = ((Number) row.get("total_amount")).doubleValue();
            String waiterName = (String) row.get("waiter_name");
            OrderStatus status = OrderStatus.from(row.get("status"));
            boolean cancellable = Boolean.TRUE.equals(row.get("kitchen_not_started"))
                && OrderTransitions.canTransition(status, OrderStatus.CANCELLED, null);

            String itemsSql = """
                SELECT 
                    COALESCE(m.name, 'Dish Item') AS dish_name,
                    oi.quantity,
                    oi.unit_price
                FROM order_items oi
                LEFT JOIN menu_items m ON oi.menu_item_id = m.id
                WHERE oi.order_id = ?
                ORDER BY oi.id ASC
            """;

            List<OrderItemDto> items = jdbcTemplate.query(itemsSql, (rs, rowNum) -> new OrderItemDto(
                rs.getString("dish_name"),
                rs.getInt("quantity"),
                rs.getDouble("unit_price")
            ), orderId);

            results.add(new UnpaidOrderDto(
                String.valueOf(orderId),
                tableNumber,
                openedAt != null ? openedAt : "12:00",
                items,
                subtotal,
                tax,
                total,
                waiterName,
                status.name(),
                cancellable
            ));
        }

        return results;
    }

    @Transactional
    public PayOrderResponse payOrder(Long orderId, String method, BigDecimal amountReceived) {
        return payOrder(orderId, method, amountReceived, null);
    }

    /** @param receiptEmail where to email the receipt; blank means the customer's account address (if any) */
    @Transactional
    public PayOrderResponse payOrder(Long orderId, String method, BigDecimal amountReceived, String receiptEmail) {
        String paymentMethod = method != null ? method.toUpperCase() : "CASH";
        if (!PAYMENT_METHODS.contains(paymentMethod)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment method");
        }

        // Locks the table, then the order (same order as createOrder, so no deadlock).
        // A second payment waits on the lock, then fails the PAID check below.
        Map<String, Object> order = orderWorkflow.lockForUpdate(orderId);
        if (!"UNPAID".equals(String.valueOf(order.get("payment_status")))
                || Set.of("CANCELLED", "COMPLETED").contains(String.valueOf(order.get("status")))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is already closed");
        }

        BigDecimal total = order.get("total_amount") != null ? (BigDecimal) order.get("total_amount") : BigDecimal.ZERO;
        BigDecimal received = "CASH".equals(paymentMethod) && amountReceived != null ? amountReceived : total;
        if (received.compareTo(total) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount received is less than the total");
        }

        String paymentCode = nextCode("payments", "payment_code", "PAY");
        insertRow("payments", false,
            col("payment_code", paymentCode),
            col("order_id", orderId),
            col("method", paymentMethod),
            col("amount", total),
            col("amount_received", received),
            col("change_amount", received.subtract(total)),
            raw("status", "'COMPLETED'"),
            col("transaction_ref", "TX-" + UUID.randomUUID()),
            raw("paid_at", "NOW()"),
            raw("created_at", "NOW()"),
            raw("updated_at", "NOW()")
        );

        jdbcTemplate.update(
            "UPDATE orders SET payment_status = 'PAID', updated_at = NOW() WHERE id = ?",
            orderId
        );
        orderWorkflow.complete(orderId);
        orderWorkflow.releaseTableIfFree(order.get("table_id"));

        // The receipt goes out only after this transaction commits (see EmailEventListener).
        String toEmail = receiptEmail != null && !receiptEmail.isBlank() ? receiptEmail.trim() : null;
        events.publishEvent(new OrderPaidEvent(orderId, toEmail));

        return new PayOrderResponse(getUnpaidOrders(), getTables());
    }

    /** Cancels an order the kitchen has not started yet. */
    @Transactional
    public PayOrderResponse cancelOrder(Long orderId, String userEmail) {
        orderWorkflow.cancel(orderId, findUserId(userEmail));
        return new PayOrderResponse(getUnpaidOrders(), getTables());
    }

    /**
     * Next daily code such as PAY-20261201-0001. The advisory lock is held until the
     * transaction ends, so two requests cannot get the same number.
     * Table and column names are constants from this class, never user input.
     */
    private String nextCode(String table, String column, String type) {
        String prefix = type + "-" + LocalDate.now(RESTAURANT_ZONE).format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        jdbcTemplate.queryForList("SELECT pg_advisory_xact_lock(hashtext(?))", prefix);
        Integer last = jdbcTemplate.queryForObject(
            "SELECT COALESCE(MAX(CAST(SUBSTRING(" + column + " FROM '[0-9]+$') AS INTEGER)), 0) FROM " + table
                + " WHERE " + column + " LIKE ?",
            Integer.class,
            prefix + "%"
        );
        return String.format("%s%04d", prefix, (last == null ? 0 : last) + 1);
    }

    private Long findUserId(String email) {
        List<Long> ids = jdbcTemplate.query(
            "SELECT id FROM users WHERE email = ?",
            (rs, rowNum) -> rs.getLong("id"),
            email
        );
        return ids.isEmpty() ? null : ids.get(0);
    }

    // ---- Generated-column safe writes -------------------------------------------------
    // Columns the database computes itself (GENERATED ALWAYS) cannot be written, so they are skipped.

    private record Col(String name, String expr, Object arg, boolean hasArg) {}

    private static Col col(String name, Object value) { return new Col(name, "?", value, true); }
    private static Col raw(String name, String expr) { return new Col(name, expr, null, false); }
    private static Col add(String name, Object value) { return new Col(name, name + " + ?", value, true); }

    private final Map<String, Set<String>> generatedCache = new java.util.concurrent.ConcurrentHashMap<>();

    private Set<String> generatedColumns(String table) {
        return generatedCache.computeIfAbsent(table, t -> Set.copyOf(jdbcTemplate.queryForList(
            "SELECT column_name FROM information_schema.columns "
                + "WHERE table_schema = current_schema() AND table_name = ? AND is_generated = 'ALWAYS'",
            String.class, t)));
    }

    private List<Col> writable(String table, Col... cols) {
        Set<String> generated = generatedColumns(table);
        List<Col> result = new ArrayList<>();
        for (Col c : cols) {
            if (!generated.contains(c.name())) result.add(c);
        }
        return result;
    }

    /** Table and column names are constants from this class, never user input. */
    private Long insertRow(String table, boolean returnId, Col... cols) {
        List<Col> use = writable(table, cols);
        String names = String.join(", ", use.stream().map(Col::name).toList());
        String exprs = String.join(", ", use.stream().map(Col::expr).toList());
        Object[] args = use.stream().filter(Col::hasArg).map(Col::arg).toArray();
        String sql = "INSERT INTO " + table + " (" + names + ") VALUES (" + exprs + ")";
        if (returnId) {
            return jdbcTemplate.queryForObject(sql + " RETURNING id", Long.class, args);
        }
        jdbcTemplate.update(sql, args);
        return null;
    }

    private void updateRow(String table, String where, Object whereArg, Col... cols) {
        List<Col> use = writable(table, cols);
        String sets = String.join(", ", use.stream().map(c -> c.name() + " = " + c.expr()).toList());
        List<Object> args = new ArrayList<>(use.stream().filter(Col::hasArg).map(Col::arg).toList());
        args.add(whereArg);
        jdbcTemplate.update("UPDATE " + table + " SET " + sets + " WHERE " + where, args.toArray());
    }

    private record NewLine(Long menuItemId, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {}

    private String mapZone(String zone) {
        if (zone == null) return "Indoor Main";
        return switch (zone.toUpperCase()) {
            case "VIP" -> "VIP Room";
            case "OUTDOOR", "ROOFTOP" -> "Terrace";
            default -> "Indoor Main";
        };
    }
}
