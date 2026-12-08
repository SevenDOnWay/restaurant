package org.example.backend.cart.repository;

import org.example.backend.cart.entity.CartItem;
import org.example.backend.cart.entity.CartItemId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartItemRepository extends JpaRepository<CartItem, CartItemId> {

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM CartItem ci WHERE ci.id.cartId = :cartId AND ci.id.menuItemId = :menuItemId")
    void deleteByCartIdAndMenuItemId(@Param("cartId") Long cartId, @Param("menuItemId") Long menuItemId);

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM CartItem ci WHERE ci.id.cartId = :cartId")
    void deleteByCartId(@Param("cartId") Long cartId);
}
