package org.example.backend.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Read-only view of the existing suppliers table (only what the inventory screen needs). */
@Entity
@Table(name = "suppliers")
public class Supplier {
    @Id
    private Long id;
    @Column(name = "name")
    private String name;

    protected Supplier() {}

    public Long getId() { return id; }
    public String getName() { return name; }
}
