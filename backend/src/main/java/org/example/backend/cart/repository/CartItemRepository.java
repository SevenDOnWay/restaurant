package org.example.backend.cart.repository;

import org.example.backend.cart.entity.CartItem;
import org.example.backend.cart.entity.CartItemId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItem, CartItemId> {
}
