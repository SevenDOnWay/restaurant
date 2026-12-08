package org.example.backend.notification;

import org.example.backend.notification.NotificationEvents.BookingConfirmedEvent;
import org.example.backend.notification.NotificationEvents.OrderPaidEvent;
import org.example.backend.notification.NotificationEvents.OrderPlacedEvent;
import org.example.backend.notification.NotificationEvents.OrderReadyEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Runs only after the publishing transaction has committed, so a rolled-back booking, payment or order
 * (for example a 409) never produces an email. The actual work is handed to the async EmailService.
 */
@Component
public class EmailEventListener {

    private static final Logger log = LoggerFactory.getLogger(EmailEventListener.class);

    private final EmailService emailService;

    public EmailEventListener(EmailService emailService) {
        this.emailService = emailService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingConfirmed(BookingConfirmedEvent event) {
        try {
            emailService.sendBookingConfirmation(event.reservationId(), event.toEmail());
        } catch (RuntimeException e) { // e.g. executor queue full: still never fail the request
            log.warn("Could not queue booking confirmation for reservation {}: {}", event.reservationId(), e.toString());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderPaid(OrderPaidEvent event) {
        try {
            emailService.sendOrderReceipt(event.orderId(), event.toEmail());
        } catch (RuntimeException e) {
            log.warn("Could not queue receipt for order {}: {}", event.orderId(), e.toString());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderPlaced(OrderPlacedEvent event) {
        try {
            emailService.sendOrderPlaced(event.orderId());
        } catch (RuntimeException e) {
            log.warn("Could not queue order confirmation for order {}: {}", event.orderId(), e.toString());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderReady(OrderReadyEvent event) {
        try {
            emailService.sendOrderReady(event.orderId());
        } catch (RuntimeException e) {
            log.warn("Could not queue ready notice for order {}: {}", event.orderId(), e.toString());
        }
    }
}
