package org.example.backend.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.example.backend.inventory.service.StockGuardService;
import org.example.backend.kitchen.service.KitchenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

/** Pure unit tests: no Spring context and no database needed. */
class OrderWorkflowTests {

    private static final Long ORDER_ID = 1L;
    private static final Long ACTOR_ID = 9L;

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final KitchenService kitchen = mock(KitchenService.class);
    private final StockGuardService stockGuard = mock(StockGuardService.class);
    private OrderWorkflow workflow;

    @BeforeEach
    void setUp() {
        workflow = new OrderWorkflow(jdbc, kitchen, stockGuard);
    }

    private void givenOrder(String status, String paymentStatus, Long tableId) {
        Map<String, Object> row = new HashMap<>();
        row.put("status", status);
        row.put("payment_status", paymentStatus);
        row.put("table_id", tableId);
        when(jdbc.queryForList(startsWith("SELECT status, payment_status, table_id"), eq(ORDER_ID)))
            .thenReturn(List.of(row));
        // lockForUpdate reads table_id first, to lock the table before the order
        Map<String, Object> peek = new HashMap<>();
        peek.put("table_id", tableId);
        when(jdbc.queryForList(startsWith("SELECT table_id FROM orders"), eq(ORDER_ID))).thenReturn(List.of(peek));
    }

    private void givenStartedItems(int count) {
        when(jdbc.queryForObject(contains("FROM order_items"), eq(Integer.class), eq(ORDER_ID))).thenReturn(count);
    }

    private void assertConflict(Runnable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action::run);
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void cancelPendingOrderCancelsItemsOrderAndFreesTable() {
        givenOrder("PENDING", "UNPAID", 5L);
        givenStartedItems(0);
        when(jdbc.queryForList(contains("kitchen_status = 'QUEUED' ORDER BY id"), eq(Long.class), eq(ORDER_ID)))
            .thenReturn(List.of(11L, 12L));

        workflow.cancel(ORDER_ID, ACTOR_ID);

        verify(jdbc).update(contains("UPDATE order_items SET kitchen_status = 'CANCELLED'"), eq(ACTOR_ID), eq(ORDER_ID));
        // Stock deducted at placement goes back for the cancelled items
        verify(stockGuard).returnForOrderItems(List.of(11L, 12L), ACTOR_ID);
        // chk_orders_cancel: a CANCELLED order must have cancelled_at
        verify(jdbc).update(contains("status = 'CANCELLED', cancelled_at = NOW()"), eq(ACTOR_ID), eq(ORDER_ID));
        verify(jdbc).update(contains("UPDATE restaurant_tables"), eq(5L), eq(5L));
        verify(kitchen).notifyOrderChangedAfterCommit();
    }

    @Test
    void cancelTakeawayOrderSkipsTable() {
        givenOrder("CONFIRMED", "UNPAID", null);
        givenStartedItems(0);

        workflow.cancel(ORDER_ID, ACTOR_ID);

        verify(jdbc).update(contains("UPDATE orders SET status = 'CANCELLED'"), eq(ACTOR_ID), eq(ORDER_ID));
        verify(jdbc, never()).update(contains("UPDATE restaurant_tables"), any(Object[].class));
    }

    @Test
    void cancelPreparingOrderIsRejectedWithoutWrites() {
        givenOrder("PREPARING", "UNPAID", 5L);

        assertConflict(() -> workflow.cancel(ORDER_ID, ACTOR_ID));

        verify(jdbc, never()).update(anyString(), any(Object[].class));
        verify(kitchen, never()).notifyOrderChangedAfterCommit();
        verify(stockGuard, never()).returnForOrderItems(any(), any());
    }

    @Test
    void cancelIsRejectedWhenAnItemIsCookingButOrderRowLags() {
        givenOrder("CONFIRMED", "UNPAID", 5L);
        givenStartedItems(1);

        assertConflict(() -> workflow.cancel(ORDER_ID, ACTOR_ID));

        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void cancelLocksTheTableBeforeTheOrder() {
        // Same order as PosService.createOrder (table, then order), so the two cannot deadlock
        givenOrder("PENDING", "UNPAID", 5L);
        givenStartedItems(0);

        workflow.cancel(ORDER_ID, ACTOR_ID);

        InOrder locks = inOrder(jdbc);
        locks.verify(jdbc).queryForList(contains("FROM restaurant_tables WHERE id = ? FOR UPDATE"), eq(5L));
        locks.verify(jdbc).queryForList(contains("FROM orders WHERE id = ? FOR UPDATE"), eq(ORDER_ID));
        locks.verify(jdbc).queryForObject(contains("FROM order_items"), eq(Integer.class), eq(ORDER_ID));
    }

    @Test
    void lockForUpdateWithoutTableOnlyLocksTheOrder() {
        givenOrder("CONFIRMED", "UNPAID", null);

        workflow.lockForUpdate(ORDER_ID);

        verify(jdbc, never()).queryForList(contains("restaurant_tables"), any(Object[].class));
        verify(jdbc).queryForList(contains("FROM orders WHERE id = ? FOR UPDATE"), eq(ORDER_ID));
    }

    @Test
    void cancelUnknownOrderIsNotFound() {
        when(jdbc.queryForList(anyString(), eq(ORDER_ID))).thenReturn(List.of());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> workflow.cancel(ORDER_ID, ACTOR_ID));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void completeUnpaidOrderIsRejected() {
        givenOrder("SERVED", "UNPAID", 5L);

        assertConflict(() -> workflow.complete(ORDER_ID));

        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void completePaidOrderSetsCompleted() {
        givenOrder("SERVED", "PAID", 5L);

        workflow.complete(ORDER_ID);

        verify(jdbc).update(contains("SET status = 'COMPLETED'"), eq(ORDER_ID));
    }

    @Test
    void completeCancelledOrderIsRejected() {
        givenOrder("CANCELLED", "PAID", 5L);

        assertConflict(() -> workflow.complete(ORDER_ID));
    }

    @Test
    void syncFromKitchenReusesKitchenService() {
        workflow.syncFromKitchen(ORDER_ID);

        verify(kitchen).syncOrderStatus(ORDER_ID);
    }
}
