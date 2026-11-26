package org.example.backend.menu;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Read-only mapping: menu CRUD only needs to look categories up. */
@Entity
@Table(name = "categories")
public class Category {
    @Id private Long id;
    private String name;
    @Column(name = "display_order") private Integer displayOrder;
    @Column(name = "is_active") private boolean active;
    @Column(name = "deleted_at") private OffsetDateTime deletedAt;

    public Long getId() { return id; }
    public String getName() { return name; }
    public boolean isUsable() { return active && deletedAt == null; }
}
