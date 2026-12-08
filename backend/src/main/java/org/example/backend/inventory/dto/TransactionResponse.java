package org.example.backend.inventory.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import org.example.backend.inventory.entity.InventoryTransaction;
import org.example.backend.inventory.entity.StockMovementType;

public record TransactionResponse(
        Long id, StockMovementType type, BigDecimal quantityChange, BigDecimal quantityAfter,
        String note, OffsetDateTime createdAt, Long createdBy, Long orderItemId) {

    public static TransactionResponse from(InventoryTransaction t) {
        return new TransactionResponse(t.getId(), t.getType(), t.getQuantityChange(), t.getQuantityAfter(),
                t.getNote(), t.getCreatedAt(), t.getCreatedBy(), t.getOrderItemId());
    }
}
