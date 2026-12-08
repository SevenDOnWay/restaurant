package org.example.backend.kitchen;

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

import java.util.List;
import java.util.Map;
import org.example.backend.kitchen.service.KitchenService;
import org.example.backend.kitchen.service.KitchenSseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * The kitchen locks the order row before changing its items, the same lock OrderWorkflow.cancel
 * holds while checking that nothing has started. Pure unit tests, no database.
 */
class KitchenServiceLockingTests {

    private static final Long ITEM_ID = 70L;
    private static final Long ORDER_ID = 7L;

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private KitchenService kitchen;

    @BeforeEach
    void setUp() {
        kitchen = new KitchenService(jdbc, mock(KitchenSseService.class), mock(org.springframework.context.ApplicationEventPublisher.class));
        when(jdbc.queryForList(startsWith("SELECT order_id FROM order_items"), eq(ITEM_ID)))
                .thenReturn(List.of(Map.of("order_id", ORDER_ID)));
    }

    private void givenOrderStatus(String status) {
        when(jdbc.queryForList(startsWith("SELECT status FROM orders WHERE id = ? FOR UPDATE"), eq(String.class), eq(ORDER_ID)))
                .thenReturn(List.of(status));
    }

    private void assertStatus(HttpStatus expected, Runnable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action::run);
        assertEquals(expected, ex.getStatusCode());
    }

    @Test
    void advanceOnCancelledOrderIsRejectedWithoutWrites() {
        givenOrderStatus("CANCELLED");

        assertStatus(HttpStatus.CONFLICT, () -> kitchen.advanceItemStatus(ITEM_ID, null));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void advanceLocksTheOrderBeforeReadingAndChangingTheItem() {
        givenOrderStatus("CONFIRMED");
        when(jdbc.queryForObject(contains("FROM order_items WHERE id = ? FOR UPDATE"), eq(String.class), eq(ITEM_ID)))
                .thenReturn("QUEUED");
        // syncOrderStatus afterwards: one item cooking
        when(jdbc.queryForMap(anyString(), eq(ORDER_ID)))
                .thenReturn(Map.of("pending_cnt", 1L, "started_cnt", 1L, "ready_cnt", 0L));

        kitchen.advanceItemStatus(ITEM_ID, null);

        InOrder order = inOrder(jdbc);
        order.verify(jdbc).queryForList(startsWith("SELECT status FROM orders WHERE id = ? FOR UPDATE"), eq(String.class), eq(ORDER_ID));
        order.verify(jdbc).queryForObject(contains("FROM order_items WHERE id = ? FOR UPDATE"), eq(String.class), eq(ITEM_ID));
        order.verify(jdbc).update(contains("kitchen_status = 'COOKING'"), any(), any(), eq(ITEM_ID));
    }

    @Test
    void bumpOnCancelledOrderIsRejectedWithoutWrites() {
        givenOrderStatus("CANCELLED");

        assertStatus(HttpStatus.CONFLICT, () -> kitchen.bumpTicket(ORDER_ID, null));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void bumpOnUnknownOrderIsNotFound() {
        when(jdbc.queryForList(anyString(), eq(String.class), eq(ORDER_ID))).thenReturn(List.of());

        assertStatus(HttpStatus.NOT_FOUND, () -> kitchen.bumpTicket(ORDER_ID, null));
    }
}
