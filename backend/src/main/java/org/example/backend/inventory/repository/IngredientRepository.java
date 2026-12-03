package org.example.backend.inventory.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.example.backend.inventory.entity.Ingredient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IngredientRepository extends JpaRepository<Ingredient, Long>, JpaSpecificationExecutor<Ingredient> {

    @Override
    @EntityGraph(attributePaths = "supplier")
    Page<Ingredient> findAll(Specification<Ingredient> spec, Pageable pageable);

    @EntityGraph(attributePaths = "supplier")
    List<Ingredient> findByDeletedAtIsNullOrderByIdAsc();

    @EntityGraph(attributePaths = "supplier")
    Optional<Ingredient> findByIdAndDeletedAtIsNull(Long id);

    /**
     * SELECT ... FOR UPDATE. Every stock change and edit goes through this so two cashiers or
     * managers can never overwrite each other's quantity. (No entity graph: FOR UPDATE cannot
     * be combined with the outer join it would create.)
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Ingredient i where i.id = :id and i.deletedAt is null")
    Optional<Ingredient> findForUpdate(@Param("id") Long id);

    boolean existsBySkuIgnoreCaseAndDeletedAtIsNull(String sku);

    boolean existsBySkuIgnoreCaseAndDeletedAtIsNullAndIdNot(String sku, Long id);

    @Query("select coalesce(sum(i.stockQuantity * i.costPerUnit), 0) from Ingredient i where i.deletedAt is null")
    BigDecimal totalStockValue();
}
