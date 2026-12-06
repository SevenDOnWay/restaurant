package org.example.backend.order;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.example.backend.order.OrderStatus.*;

/**
 * The order state machine: which status may follow which. This is the source of truth;
 * the SQL guards in KitchenService.syncOrderStatus and bumpTicket follow the same table.
 *
 * <ul>
 *   <li>An order can be cancelled only before the kitchen starts it (PENDING, CONFIRMED).</li>
 *   <li>An order can be completed only once it is PAID. Completion is allowed from every open
 *       status, because takeaway orders are paid at the counter before they are cooked.</li>
 *   <li>READY may go back to PREPARING when dishes are added to an open order.</li>
 * </ul>
 */
public final class OrderTransitions {

    public static final String PAID = "PAID";

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED.put(PENDING, EnumSet.of(CONFIRMED, PREPARING, READY, CANCELLED, COMPLETED));
        ALLOWED.put(CONFIRMED, EnumSet.of(PREPARING, READY, CANCELLED, COMPLETED));
        ALLOWED.put(PREPARING, EnumSet.of(READY, SERVED, COMPLETED));
        ALLOWED.put(READY, EnumSet.of(PREPARING, SERVED, COMPLETED));
        ALLOWED.put(SERVED, EnumSet.of(COMPLETED));
        ALLOWED.put(COMPLETED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED.put(CANCELLED, EnumSet.noneOf(OrderStatus.class));
    }

    private OrderTransitions() {
    }

    public static boolean canTransition(OrderStatus from, OrderStatus to, String paymentStatus) {
        if (from == null || to == null || !ALLOWED.get(from).contains(to)) {
            return false;
        }
        return to != COMPLETED || PAID.equalsIgnoreCase(paymentStatus);
    }

    /** Throws 409 Conflict when the move is not allowed. */
    public static void requireTransition(OrderStatus from, OrderStatus to, String paymentStatus) {
        if (canTransition(from, to, paymentStatus)) {
            return;
        }
        String reason;
        if (from != null && from.isTerminal()) {
            reason = "Order is already " + from;
        } else if (to == CANCELLED) {
            reason = "Order can no longer be cancelled: the kitchen has started it";
        } else if (to == COMPLETED && from != null && ALLOWED.get(from).contains(COMPLETED)) {
            reason = "Order cannot be completed before it is paid";
        } else {
            reason = "Cannot move order from " + from + " to " + to;
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }
}
