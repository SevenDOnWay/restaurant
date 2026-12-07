package org.example.backend.notification;

/** Domain events published inside a transaction; mail is only sent after that transaction commits. */
public final class NotificationEvents {
    private NotificationEvents() {}

    /** @param toEmail address to notify (logged-in user's email or the guest's optional email); may be null */
    public record BookingConfirmedEvent(long reservationId, String toEmail) {}

    public record OrderPaidEvent(long orderId) {}
}
