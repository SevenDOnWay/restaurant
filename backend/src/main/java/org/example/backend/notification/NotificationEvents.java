package org.example.backend.notification;

/** Domain events published inside a transaction; mail is only sent after that transaction commits. */
public final class NotificationEvents {
    private NotificationEvents() {}

    /** @param toEmail address to notify (logged-in user's email or the guest's optional email); may be null */
    public record BookingConfirmedEvent(long reservationId, String toEmail) {}

    /** @param toEmail address typed at the till; null means "use the customer's account address" */
    public record OrderPaidEvent(long orderId, String toEmail) {
        public OrderPaidEvent(long orderId) {
            this(orderId, null);
        }
    }

    /** A customer checked out their cart (takeaway or delivery). */
    public record OrderPlacedEvent(long orderId) {}

    /** The kitchen finished every dish of the order. */
    public record OrderReadyEvent(long orderId) {}
}
