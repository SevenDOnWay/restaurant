package org.example.backend.menu;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import java.util.List;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long>, JpaSpecificationExecutor<MenuItem> {

    @Override
    @EntityGraph(attributePaths = "category")
    Page<MenuItem> findAll(Specification<MenuItem> spec, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    List<MenuItem> findByActiveTrueAndAvailableTrueAndDeletedAtIsNullOrderByNameAsc();

    List<MenuItem> findByNameIgnoreCaseAndActiveTrueAndAvailableTrueAndDeletedAtIsNullOrderByIdAsc(String name);

    boolean existsBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCaseAndIdNot(String sku, Long id);
}
