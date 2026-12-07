package org.example.backend.pos.service;

import org.example.backend.pos.dto.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.util.*;

@Service
public class PosService {

    private static final BigDecimal TAX_RATE = new BigDecimal("0.08");
    private static final ZoneId RESTAURANT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Set<String> PAYMENT_METHODS = Set.of("CASH", "CARD", "BANK_TRANSFER", "E_WALLET");

    private final JdbcTemplate jdbcTemplate;

    public PosService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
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
                COALESCE(u.full_name, 'Floor Staff') AS waiter_name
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
                    waiterName
            ));
        }

        return results;
    }

    @Transactional
    public PayOrderResponse payOrder(
            Long orderId,
            String method,
            BigDecimal amountReceived
    ) {
        String paymentMethod = method != null
                ? method.toUpperCase()
                : "CASH";

        if (!PAYMENT_METHODS.contains(paymentMethod)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid payment method"
            );
        }

        // Lock the order to prevent duplicate payments.
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, total_amount, table_id, payment_status " +
                        "FROM orders WHERE id = ? FOR UPDATE",
                orderId
        );

        if (rows.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Order not found"
            );
        }

        Map<String, Object> order = rows.get(0);

        if ("PAID".equalsIgnoreCase(
                String.valueOf(order.get("payment_status")))) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Order has already been paid"
            );
        }

        BigDecimal total = order.get("total_amount") != null
                ? new BigDecimal(order.get("total_amount").toString())
                : BigDecimal.ZERO;

        Long tableId = order.get("table_id") != null
                ? ((Number) order.get("table_id")).longValue()
                : null;

        BigDecimal received =
                "CASH".equals(paymentMethod) && amountReceived != null
                        ? amountReceived
                        : total;

        if (received.compareTo(total) < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Amount received is less than the total"
            );
        }

        BigDecimal change = received.subtract(total);

        String paymentCode = "PAY-" +
                UUID.randomUUID().toString()
                        .substring(0, 8).toUpperCase();

        jdbcTemplate.update("""
        INSERT INTO payments (
            payment_code,
            order_id,
            method,
            amount,
            amount_received,
            change_amount,
            status,
            paid_at,
            created_at,
            updated_at
        )
        VALUES (?, ?, ?, ?, ?, ?, 'SUCCESS', NOW(), NOW(), NOW())
        """,
                paymentCode,
                orderId,
                paymentMethod,
                total,
                received,
                change
        );

        jdbcTemplate.update("""
        UPDATE orders
        SET payment_status = 'PAID',
            status = 'COMPLETED',
            completed_at = NOW(),
            updated_at = NOW()
        WHERE id = ?
        """,
                orderId
        );

        if (tableId != null) {
            Integer remainingUnpaid = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM orders
            WHERE table_id = ?
              AND payment_status = 'UNPAID'
              AND id != ?
              AND status NOT IN ('CANCELLED', 'COMPLETED')
            """,
                    Integer.class,
                    tableId,
                    orderId
            );

            if (remainingUnpaid == null || remainingUnpaid == 0) {
                jdbcTemplate.update("""
                UPDATE restaurant_tables
                SET status = 'AVAILABLE',
                    updated_at = NOW()
                WHERE id = ?
                """,
                        tableId
                );
            }
        }

        return new PayOrderResponse(
                getUnpaidOrders(),
                getTables()
        );
    }


    @Transactional
    public TableOrderResponse createOrder(
            CreateOrderRequest request,
            String username
    ) {
        // 1. Check table
        List<Map<String, Object>> tableRows = jdbcTemplate.queryForList(
                """
                SELECT id, table_number, capacity, status
                FROM restaurant_tables
                WHERE id = ? AND is_active = true
                FOR UPDATE
                """,
                request.tableId()
        );

        if (tableRows.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Table not found or inactive"
            );
        }

        Map<String, Object> table = tableRows.get(0);

        int capacity = ((Number) table.get("capacity")).intValue();

        if (request.guestCount() > capacity) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Guest count exceeds table capacity"
            );
        }

        String tableStatus = String.valueOf(table.get("status"));

        if ("OUT_OF_SERVICE".equalsIgnoreCase(tableStatus)
                || "CLEANING".equalsIgnoreCase(tableStatus)
                || "DIRTY".equalsIgnoreCase(tableStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Table is not available"
            );
        }

        // 2. Read menu prices from database
        BigDecimal subtotal = BigDecimal.ZERO;
        List<NewLine> lines = new ArrayList<>();

        for (CreateOrderRequest.Item item : request.items()) {

            List<Map<String, Object>> menuRows =
                    jdbcTemplate.queryForList(
                            """
                            SELECT id, price, is_available, is_active
                            FROM menu_items
                            WHERE id = ?
                            """,
                            item.menuItemId()
                    );

            if (menuRows.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Menu item not found: " + item.menuItemId()
                );
            }

            Map<String, Object> menu = menuRows.get(0);

            if (!Boolean.TRUE.equals(menu.get("is_available"))
                    || !Boolean.TRUE.equals(menu.get("is_active"))) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Menu item is unavailable: " + item.menuItemId()
                );
            }

            BigDecimal unitPrice = new BigDecimal(
                    menu.get("price").toString()
            );

            BigDecimal lineTotal = unitPrice.multiply(
                    BigDecimal.valueOf(item.quantity())
            );

            subtotal = subtotal.add(lineTotal);

            lines.add(new NewLine(
                    item.menuItemId(),
                    item.quantity(),
                    unitPrice,
                    lineTotal
            ));
        }

        // 3. Calculate tax and total
        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);

        BigDecimal tax = subtotal.multiply(TAX_RATE)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal total = subtotal.add(tax)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal discount = BigDecimal.ZERO;

        // 4. Generate order code
        String orderCode = "ORD-" +
                UUID.randomUUID().toString()
                        .substring(0, 8).toUpperCase();

        // 5. Insert order
        Long orderId = jdbcTemplate.queryForObject(
                """
                INSERT INTO orders (
                    order_code,
                    status,
                    payment_status,
                    table_id,
                    guest_count,
                    subtotal,
                    tax_rate,
                    tax_amount,
                    discount_amount,
                    total_amount,
                    ordered_at,
                    created_at,
                    updated_at
                )
                VALUES (
                    ?, 'PENDING', 'UNPAID', ?, ?,
                    ?, ?, ?, ?, ?, NOW(), NOW(), NOW()
                )
                RETURNING id
                """,
                Long.class,
                orderCode,
                request.tableId(),
                request.guestCount(),
                subtotal,
                TAX_RATE,
                tax,
                discount,
                total
        );

        // 6. Insert order items
        for (NewLine line : lines) {
            jdbcTemplate.update(
                    """
                    INSERT INTO order_items (
                        order_id,
                        menu_item_id,
                        quantity,
                        unit_price,
                        line_total,
                        kitchen_status
                    )
                    VALUES (?, ?, ?, ?, ?, 'PENDING')
                    """,
                    orderId,
                    line.menuItemId(),
                    line.quantity(),
                    line.unitPrice(),
                    line.lineTotal()
            );
        }

        // 7. Mark table as occupied
        jdbcTemplate.update(
                """
                UPDATE restaurant_tables
                SET status = 'OCCUPIED',
                    updated_at = NOW()
                WHERE id = ?
                """,
                request.tableId()
        );

        // 8. Return updated POS data
        return new TableOrderResponse(
                String.valueOf(orderId),
                getTables(),
                getUnpaidOrders()
        );
    }

    /** Table and column names are constants from this class, never user input. */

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