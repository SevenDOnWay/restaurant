package org.example.backend.inventory.repository;

import org.example.backend.inventory.entity.InventoryTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryTransactionRepository extends JpaRepository<InventoryTransaction, Long> {
    Page<InventoryTransaction> findByIngredientIdOrderByCreatedAtDescIdDesc(Long ingredientId, Pageable pageable);
}
