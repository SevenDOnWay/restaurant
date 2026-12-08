package org.example.backend.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** One row per stock movement. Append-only: rows are never edited or deleted. */
@Entity
@Table(name = "inventory_transactions")
public class InventoryTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private Ingredient ingredient;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private StockMovementType type;

    @Column(name = "quantity_change", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantityChange;
    @Column(name = "quantity_after", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantityAfter;
    @Column(name = "note")
    private String note;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    @Column(name = "created_by")
    private Long createdBy;
    /** Set by the order workflow on USAGE and RETURN rows; written with SQL, never through JPA. */
    @Column(name = "order_item_id", insertable = false, updatable = false)
    private Long orderItemId;

    protected InventoryTransaction() {}

    public InventoryTransaction(Ingredient ingredient, StockMovementType type, BigDecimal quantityChange,
                                BigDecimal quantityAfter, String note, Long createdBy) {
        this.ingredient = ingredient;
        this.type = type;
        this.quantityChange = quantityChange;
        this.quantityAfter = quantityAfter;
        this.note = note;
        this.createdBy = createdBy;
        this.createdAt = OffsetDateTime.now();
    }

    public Long getId() { return id; }
    public Ingredient getIngredient() { return ingredient; }
    public StockMovementType getType() { return type; }
    public BigDecimal getQuantityChange() { return quantityChange; }
    public BigDecimal getQuantityAfter() { return quantityAfter; }
    public String getNote() { return note; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getOrderItemId() { return orderItemId; }
}
