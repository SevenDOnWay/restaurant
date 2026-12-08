package org.example.backend.notification;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

import org.example.backend.notification.NotificationEvents.BookingConfirmedEvent;
import org.example.backend.notification.NotificationEvents.OrderPaidEvent;
import org.example.backend.notification.NotificationEvents.OrderPlacedEvent;
import org.example.backend.notification.NotificationEvents.OrderReadyEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * Proves the after-commit rule with a tiny context (fake transaction manager, no database):
 * the mail is queued after a commit and never after a rollback.
 */
@SpringJUnitConfig(AfterCommitEmailTests.Config.class)
class AfterCommitEmailTests {

    @Configuration
    @EnableTransactionManagement
    static class Config {
        @Bean
        PlatformTransactionManager transactionManager() {
            return new AbstractPlatformTransactionManager() {
                @Override protected Object doGetTransaction() { return new Object(); }
                @Override protected void doBegin(Object tx, TransactionDefinition def) { }
                @Override protected void doCommit(DefaultTransactionStatus status) { }
                @Override protected void doRollback(DefaultTransactionStatus status) { }
            };
        }

        @Bean EmailService emailService() { return mock(EmailService.class); }
        @Bean EmailEventListener emailEventListener(EmailService emailService) { return new EmailEventListener(emailService); }
        @Bean Publisher publisher(ApplicationEventPublisher events) { return new Publisher(events); }
    }

    /** Stands in for BookingService / PosService: publishes inside a transaction. */
    static class Publisher {
        private final ApplicationEventPublisher events;
        Publisher(ApplicationEventPublisher events) { this.events = events; }

        @Transactional
        public void book(boolean fail) {
            events.publishEvent(new BookingConfirmedEvent(7L, "a@x.com"));
            if (fail) throw new IllegalStateException("409: no table");
        }

        @Transactional
        public void pay(boolean fail) {
            events.publishEvent(new OrderPaidEvent(5L));
            if (fail) throw new IllegalStateException("payment failed");
        }

        @Transactional
        public void payWithEmail() {
            events.publishEvent(new OrderPaidEvent(5L, "walkin@x.com"));
        }

        @Transactional
        public void checkout(boolean fail) {
            events.publishEvent(new OrderPlacedEvent(9L));
            if (fail) throw new IllegalStateException("409: out of stock");
        }

        @Transactional
        public void ready(boolean fail) {
            events.publishEvent(new OrderReadyEvent(9L));
            if (fail) throw new IllegalStateException("order was cancelled");
        }
    }

    @Autowired Publisher publisher;
    @Autowired EmailService emailService;

    @BeforeEach
    void clean() { reset(emailService); }

    @Test
    void committedBookingQueuesConfirmation() {
        publisher.book(false);
        verify(emailService).sendBookingConfirmation(7L, "a@x.com");
    }

    @Test
    void rolledBackBookingSendsNothing() {
        assertThrows(IllegalStateException.class, () -> publisher.book(true));
        verify(emailService, never()).sendBookingConfirmation(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void committedPaymentQueuesReceipt() {
        publisher.pay(false);
        verify(emailService).sendOrderReceipt(5L, null);
    }

    @Test
    void rolledBackPaymentSendsNothing() {
        assertThrows(IllegalStateException.class, () -> publisher.pay(true));
        verify(emailService, never()).sendOrderReceipt(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void queueFailureNeverBreaksTheRequest() {
        doThrow(new IllegalStateException("queue full")).when(emailService).sendOrderReceipt(5L, null);
        publisher.pay(false); // must not throw
    }

    @Test
    void receiptGoesToTheAddressTypedAtTheTill() {
        publisher.payWithEmail();
        verify(emailService).sendOrderReceipt(5L, "walkin@x.com");
    }

    @Test
    void committedCheckoutQueuesOrderConfirmation() {
        publisher.checkout(false);
        verify(emailService).sendOrderPlaced(9L);
    }

    @Test
    void rolledBackCheckoutSendsNothing() {
        assertThrows(IllegalStateException.class, () -> publisher.checkout(true));
        verify(emailService, never()).sendOrderPlaced(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void committedReadyQueuesReadyNotice() {
        publisher.ready(false);
        verify(emailService).sendOrderReady(9L);
    }

    @Test
    void rolledBackReadySendsNothing() {
        assertThrows(IllegalStateException.class, () -> publisher.ready(true));
        verify(emailService, never()).sendOrderReady(org.mockito.ArgumentMatchers.anyLong());
    }
}
