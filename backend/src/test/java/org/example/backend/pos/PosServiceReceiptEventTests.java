package org.example.backend.pos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.example.backend.inventory.service.StockGuardService;
import org.example.backend.kitchen.service.KitchenService;
import org.example.backend.notification.NotificationEvents.OrderPaidEvent;
import org.example.backend.order.OrderWorkflow;
import org.example.backend.pos.service.PosService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

/** The real PosService.payOrder must announce the payment, so the receipt email can go out after commit. */
class PosServiceReceiptEventTests {

    private static final Long ORDER_ID = 7L;

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final OrderWorkflow workflow = mock(OrderWorkflow.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private PosService pos;

    @BeforeEach
    void setUp() {
        pos = new PosService(jdbc, mock(KitchenService.class), workflow, mock(StockGuardService.class), events);
    }

    private void givenOrder(String status, String paymentStatus) {
        Map<String, Object> order = new HashMap<>();
        order.put("status", status);
        order.put("payment_status", paymentStatus);
        order.put("total_amount", new BigDecimal("108000.00"));
        order.put("table_id", 3L);
        when(workflow.lockForUpdate(ORDER_ID)).thenReturn(order);
    }

    @Test
    void paidOrderPublishesOrderPaidEvent() {
        givenOrder("SERVED", "UNPAID");

        pos.payOrder(ORDER_ID, "CASH", new BigDecimal("200000"));

        verify(events).publishEvent(new OrderPaidEvent(ORDER_ID));
    }

    @Test
    void typedReceiptEmailTravelsWithTheEvent() {
        givenOrder("SERVED", "UNPAID");

        pos.payOrder(ORDER_ID, "CARD", null, "  walkin@x.com ");

        verify(events).publishEvent(new OrderPaidEvent(ORDER_ID, "walkin@x.com"));
    }

    @Test
    void blankReceiptEmailFallsBackToTheAccountAddress() {
        givenOrder("SERVED", "UNPAID");

        pos.payOrder(ORDER_ID, "CARD", null, "   ");

        verify(events).publishEvent(new OrderPaidEvent(ORDER_ID, null));
    }

    @Test
    void closedOrderPublishesNothing() {
        givenOrder("COMPLETED", "PAID");

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> pos.payOrder(ORDER_ID, "CARD", null));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void underpaymentPublishesNothing() {
        givenOrder("SERVED", "UNPAID");

        assertThrows(ResponseStatusException.class,
                () -> pos.payOrder(ORDER_ID, "CASH", new BigDecimal("1000")));

        verify(events, never()).publishEvent(any(Object.class));
    }
}
