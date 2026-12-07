package org.example.backend.order;

/** Values of orders.status. COMPLETED and CANCELLED are final. */
public enum OrderStatus {
    PENDING,
    CONFIRMED,
    PREPARING,
    READY,
    SERVED,
    COMPLETED,
    CANCELLED;

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED;
    }

    /** Reads a database value; unknown values are a server error, not a client one. */
    public static OrderStatus from(Object value) {
        if (value == null) {
            throw new IllegalStateException("Order has no status");
        }
        return valueOf(String.valueOf(value).trim().toUpperCase());
    }
}
