package org.example.backend.order;

import static org.example.backend.order.OrderStatus.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Pure unit tests of the order state machine. */
class OrderTransitionsTests {

    /** Written out by hand, apart from the production table, so a change to either one shows up. */
    private static final Set<String> ALLOWED = Set.of(
        "PENDING>CONFIRMED", "PENDING>PREPARING", "PENDING>READY", "PENDING>CANCELLED", "PENDING>COMPLETED",
        "CONFIRMED>PREPARING", "CONFIRMED>READY", "CONFIRMED>CANCELLED", "CONFIRMED>COMPLETED",
        "PREPARING>READY", "PREPARING>SERVED", "PREPARING>COMPLETED",
        "READY>PREPARING", "READY>SERVED", "READY>COMPLETED",
        "SERVED>COMPLETED"
    );

    @Test
    void everyPairMatchesTheTable() {
        for (OrderStatus from : OrderStatus.values()) {
            for (OrderStatus to : OrderStatus.values()) {
                boolean expected = ALLOWED.contains(from + ">" + to);
                assertEquals(expected, OrderTransitions.canTransition(from, to, "PAID"), from + " -> " + to);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PENDING", "CONFIRMED"})
    void cancelAllowedBeforeKitchenStarts(OrderStatus from) {
        assertTrue(OrderTransitions.canTransition(from, CANCELLED, "UNPAID"));
        assertDoesNotThrow(() -> OrderTransitions.requireTransition(from, CANCELLED, "UNPAID"));
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PREPARING", "READY", "SERVED", "COMPLETED", "CANCELLED"})
    void cancelRejectedOnceKitchenStarted(OrderStatus from) {
        assertFalse(OrderTransitions.canTransition(from, CANCELLED, "UNPAID"));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
            () -> OrderTransitions.requireTransition(from, CANCELLED, "UNPAID"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PENDING", "CONFIRMED", "PREPARING", "READY", "SERVED"})
    void completeNeedsPayment(OrderStatus from) {
        assertFalse(OrderTransitions.canTransition(from, COMPLETED, "UNPAID"));
        assertFalse(OrderTransitions.canTransition(from, COMPLETED, null));
        assertTrue(OrderTransitions.canTransition(from, COMPLETED, "PAID"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
            () -> OrderTransitions.requireTransition(from, COMPLETED, "UNPAID"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals("Order cannot be completed before it is paid", ex.getReason());
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"COMPLETED", "CANCELLED"})
    void terminalStatusesRejectEverything(OrderStatus from) {
        assertTrue(from.isTerminal());
        for (OrderStatus to : OrderStatus.values()) {
            assertFalse(OrderTransitions.canTransition(from, to, "PAID"), from + " -> " + to);
        }
    }

    @Test
    void nullStatusesAreRejected() {
        assertFalse(OrderTransitions.canTransition(null, CANCELLED, "PAID"));
        assertFalse(OrderTransitions.canTransition(PENDING, null, "PAID"));
    }

    @Test
    void readsDatabaseValues() {
        assertEquals(PREPARING, OrderStatus.from("preparing"));
        assertThrows(IllegalStateException.class, () -> OrderStatus.from(null));
    }
}
