package org.example.backend.inventory.entity;

/** OUT: nothing left. CRITICAL: at most 35% of the reorder level. LOW: below reorder level. OK: at or above it. */
public enum StockStatus {
    OUT, CRITICAL, LOW, OK
}
