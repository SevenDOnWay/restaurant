package org.example.backend.inventory.entity;

public enum StockMovementType {
    /** Opening balance when an ingredient is created with stock. Never entered by hand. */
    INITIAL,
    /** Goods received: adds the quantity. */
    RESTOCK,
    /** Spoiled or thrown away: removes the quantity. */
    WASTE,
    /** Stock count correction: sets stock to the counted quantity. */
    ADJUSTMENT,
    /** Used by an order item, deducted when the order is placed. Reserved for the order workflow. */
    USAGE,
    /** Given back when a placed order is cancelled before cooking. Reserved for the order workflow. */
    RETURN
}
