package org.example.backend.kitchen;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.example.backend.kitchen.service.KitchenService;
import org.example.backend.kitchen.service.KitchenSseService;
import org.example.backend.notification.NotificationEvents.OrderReadyEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

/** The "order ready" mail is triggered once, when the order really becomes READY. No database. */
class KitchenReadyEventTests {

    private static final Long ORDER_ID = 7L;

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private KitchenService kitchen;

    @BeforeEach
    void setUp() {
        kitchen = new KitchenService(jdbc, mock(KitchenSseService.class), events);
        when(jdbc.queryForList(startsWith("SELECT status FROM orders WHERE id = ? FOR UPDATE"), eq(String.class), eq(ORDER_ID)))
                .thenReturn(List.of("PREPARING"));
    }

    private void givenItemCounts(long pending, long started, long ready) {
        when(jdbc.queryForMap(anyString(), eq(ORDER_ID)))
                .thenReturn(Map.of("pending_cnt", pending, "started_cnt", started, "ready_cnt", ready));
    }

    @Test
    void lastDishReadyPublishesOrderReady() {
        givenItemCounts(0, 2, 2);
        when(jdbc.update(contains("SET status = 'READY' WHERE"), eq(ORDER_ID))).thenReturn(1);

        kitchen.syncOrderStatus(ORDER_ID);

        verify(events).publishEvent(new OrderReadyEvent(ORDER_ID));
    }

    @Test
    void orderAlreadyReadyPublishesNothingAgain() {
        givenItemCounts(0, 2, 2);
        when(jdbc.update(contains("SET status = 'READY' WHERE"), eq(ORDER_ID))).thenReturn(0);

        kitchen.syncOrderStatus(ORDER_ID);

        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void dishesStillCookingPublishNothing() {
        givenItemCounts(1, 2, 1);

        kitchen.syncOrderStatus(ORDER_ID);

        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void bumpingTheWholeTicketPublishesOrderReady() {
        when(jdbc.queryForObject(contains("kitchen_status IN ('QUEUED', 'COOKING')"), eq(Integer.class), eq(ORDER_ID)))
                .thenReturn(2);
        when(jdbc.update(contains("SET status = 'READY', updated_by"), any(), eq(ORDER_ID))).thenReturn(1);

        kitchen.bumpTicket(ORDER_ID, null);

        verify(events).publishEvent(new OrderReadyEvent(ORDER_ID));
    }

    @Test
    void bumpToServedPublishesNothing() {
        when(jdbc.queryForObject(contains("kitchen_status IN ('QUEUED', 'COOKING')"), eq(Integer.class), eq(ORDER_ID)))
                .thenReturn(0);

        kitchen.bumpTicket(ORDER_ID, null);

        verify(events, never()).publishEvent(any(Object.class));
    }
}
